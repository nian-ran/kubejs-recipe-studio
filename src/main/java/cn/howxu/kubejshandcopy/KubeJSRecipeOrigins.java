package cn.howxu.kubejshandcopy;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DynamicOps;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.UnaryOperator;

/**
 * Recipe IDs captured from KubeJS's recipe event while it still exposes per-recipe
 * change information. This intentionally uses KubeJS metadata rather than pack,
 * mod ID, or recipe namespace allowlists, so it works across NeoForge 1.21.1 packs.
 */
public final class KubeJSRecipeOrigins {
    private static final Logger LOGGER = LoggerFactory.getLogger(KubeJSRecipeOrigins.class);
    private record Snapshot(Set<String> ids, Map<String, JsonObject> json) { }
    private static final Map<RecipeManager, Snapshot> SNAPSHOTS = new WeakHashMap<>();
    private static final Map<RecipeManager, Map<String, JsonObject>> ORIGINALS = new WeakHashMap<>();

    private static final ClassValue<RecipeAccess> ACCESS = new ClassValue<>() {
        @Override
        protected RecipeAccess computeValue(Class<?> type) {
            try {
                return new RecipeAccess(type.getField("removed"), type.getField("newRecipe"),
                        type.getField("changed"), type.getField("creationError"),
                        type.getMethod("hasChanged"), type.getMethod("getId"));
            } catch (ReflectiveOperationException exception) {
                throw new IllegalStateException("Unsupported KubeJS recipe change metadata", exception);
            }
        }
    };

    private record RecipeAccess(Field removed, Field newRecipe, Field changed, Field creationError,
                                Method hasChanged, Method getId) { }

    private KubeJSRecipeOrigins() { }

    public static synchronized Optional<Set<String>> snapshot(RecipeManager manager) {
        Snapshot snapshot = SNAPSHOTS.get(manager);
        return snapshot == null ? Optional.empty() : Optional.of(snapshot.ids());
    }

    /** Final KubeJS JSON, including event.custom data, isolated from later codec normalization. */
    public static synchronized Optional<JsonObject> recipeJson(RecipeManager manager, String id) {
        Snapshot snapshot = SNAPSHOTS.get(manager);
        JsonObject json = snapshot == null ? null : snapshot.json().get(id);
        return json == null ? Optional.empty() : Optional.of(json.deepCopy());
    }

    public static synchronized void clear(RecipeManager manager) {
        SNAPSHOTS.remove(manager);
        ORIGINALS.remove(manager);
    }

    /** Called before KubeJS discovers or edits recipes. Never retain mutable reload-map values. */
    public static synchronized void begin(RecipeManager manager, Map<?, ?> recipeJson) {
        clear(manager);
        Map<String, JsonObject> original = new HashMap<>();
        for (var entry : recipeJson.entrySet()) {
            if (entry.getValue() instanceof JsonObject json) original.put(entry.getKey().toString(), json.deepCopy());
        }
        ORIGINALS.put(manager, original);
    }

    public static void capture(RecipeManager manager, Object event, Map<?, ?> finalJson) {
        try {
            Map<String, JsonObject> original;
            synchronized (KubeJSRecipeOrigins.class) {
                original = ORIGINALS.remove(manager);
            }
            Map<String, JsonObject> discoveredOriginals = originalRecipeJson(event, original == null ? Set.of() : original.keySet());
            if (original == null) original = discoveredOriginals;
            else discoveredOriginals.forEach(original::putIfAbsent);
            Set<String> modified = new HashSet<>(classifyEvent(event));
            Set<String> finalIds = new HashSet<>();
            for (Object id : finalJson.keySet()) finalIds.add(id.toString());
            modified.retainAll(finalIds);
            Map<String, JsonObject> modifiedJson = new HashMap<>();
            DynamicOps<JsonElement> ops = recipeOps(event);
            UnaryOperator<JsonObject> roundTrip = ops == null ? null : json -> Recipe.CODEC.parse(ops, json).result()
                    .flatMap(recipe -> Recipe.CODEC.encodeStart(ops, recipe).result())
                    .filter(JsonElement::isJsonObject).map(JsonElement::getAsJsonObject).orElse(null);
            UnaryOperator<JsonObject> ingredients = ops == null ? UnaryOperator.identity() : RecipeIngredientComparison.normalizer(ops);
            OriginalRecipeContentIndex originalContents = new OriginalRecipeContentIndex(original.values(), roundTrip, ingredients);
            int unchanged = 0;
            for (var entry : finalJson.entrySet()) {
                String id = entry.getKey().toString();
                if (modified.contains(id) && entry.getValue() instanceof JsonElement json && json.isJsonObject()) {
                    JsonObject after = json.getAsJsonObject();
                    JsonObject before = original.get(id);
                    boolean identical = before != null && RecipeContentComparison.equivalent(before, after, roundTrip, ingredients);
                    if (!identical) identical = originalContents.contains(after);
                    if (identical) {
                        modified.remove(id);
                        unchanged++;
                    } else modifiedJson.put(id, after.deepCopy());
                }
            }
            synchronized (KubeJSRecipeOrigins.class) {
                SNAPSHOTS.put(manager, new Snapshot(Set.copyOf(modified), Map.copyOf(modifiedJson)));
            }
            LOGGER.info("Recipe tree: {} effective KubeJS recipes; {} recipes matching original content excluded", modified.size(), unchanged);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            clear(manager);
            LOGGER.warn("Could not record KubeJS recipe origins; the recipe tree will not guess recipe sources", exception);
        }
    }

    private static Map<String, JsonObject> originalRecipeJson(Object event, Set<String> capturedIds) throws ReflectiveOperationException {
        Map<String, JsonObject> result = new HashMap<>();
        Object values = event.getClass().getField("originalRecipes").get(event);
        if (!(values instanceof Map<?, ?> recipes)) return result;
        for (var entry : recipes.entrySet()) {
            if (capturedIds.contains(entry.getKey().toString())) continue;
            if (entry.getValue() == null) continue;
            try {
                Object json = entry.getValue().getClass().getField("originalJson").get(entry.getValue());
                if (json instanceof JsonObject object) result.put(entry.getKey().toString(), object.deepCopy());
            } catch (NoSuchFieldException ignored) {
                // Older integrations without original JSON still use explicit origin flags.
            }
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private static DynamicOps<JsonElement> recipeOps(Object event) {
        try {
            Object container = event.getClass().getField("ops").get(event);
            Object value = container.getClass().getMethod("json").invoke(container);
            if (!(value instanceof DynamicOps<?>)) return null;
            return (DynamicOps<JsonElement>) value;
        } catch (ReflectiveOperationException | RuntimeException exception) {
            return null;
        }
    }

    static Set<String> classifyEvent(Object event) throws ReflectiveOperationException {
        Object original = event.getClass().getField("originalRecipes").get(event);
        Object added = event.getClass().getField("addedRecipes").get(event);
        if (!(original instanceof Map<?, ?> originalRecipes) || !(added instanceof Collection<?> addedRecipes)) {
            throw new IllegalStateException("Unsupported KubeJS recipe collections");
        }
        Set<String> modified = new HashSet<>();
        for (Object recipe : originalRecipes.values()) collect(recipe, false, modified);
        for (Object recipe : addedRecipes) collect(recipe, true, modified);
        return Set.copyOf(modified);
    }

    private static void collect(Object recipe, boolean added, Set<String> modified) throws ReflectiveOperationException {
        if (recipe == null) return;
        RecipeAccess access = ACCESS.get(recipe.getClass());
        if (access.removed().getBoolean(recipe) || access.creationError().getBoolean(recipe)) return;
        // Provenance is decided first; full-content comparison then removes no-op edits.
        // Schema normalization alone must never make an untouched recipe a candidate.
        boolean changed = added || access.newRecipe().getBoolean(recipe) || access.changed().getBoolean(recipe);
        if (!changed) {
            try {
                changed = Boolean.TRUE.equals(access.hasChanged().invoke(recipe));
            } catch (InvocationTargetException exception) {
                // KubeJS can leave an untouched recipe's component map uninitialized.
                if (!(exception.getCause() instanceof NullPointerException)) throw exception;
            }
        }
        if (changed) {
            Object id = access.getId().invoke(recipe);
            if (id != null && !id.toString().isBlank()) modified.add(id.toString());
        }
    }
}
