package cn.howxu.kubejshandcopy;

import com.google.gson.JsonObject;
import java.util.*;
import java.util.function.UnaryOperator;

/** Builds serializer-specific indexes only for types that KubeJS actually edits or adds. */
final class OriginalRecipeContentIndex {
    private final Map<String, List<JsonObject>> originals = new HashMap<>();
    private final Map<String, Set<JsonObject>> raw = new HashMap<>();
    private final Map<String, Set<JsonObject>> serialized = new HashMap<>();
    private final UnaryOperator<JsonObject> roundTrip;
    private final UnaryOperator<JsonObject> ingredients;

    OriginalRecipeContentIndex(Collection<JsonObject> definitions, UnaryOperator<JsonObject> roundTrip,
                               UnaryOperator<JsonObject> ingredients) {
        this.roundTrip = roundTrip;
        this.ingredients = ingredients;
        for (JsonObject recipe : definitions) originals.computeIfAbsent(type(recipe), ignored -> new ArrayList<>()).add(recipe);
    }

    boolean contains(JsonObject recipe) {
        String type = type(recipe);
        List<JsonObject> candidates = originals.get(type);
        if (candidates == null) return false;
        Set<JsonObject> rawIndex = raw.computeIfAbsent(type, ignored -> {
            Set<JsonObject> index = new HashSet<>();
            for (JsonObject original : candidates) index.add(RecipeContentComparison.normalize(ingredients.apply(original)));
            return index;
        });
        if (rawIndex.contains(RecipeContentComparison.normalize(ingredients.apply(recipe)))) return true;
        JsonObject signature = RecipeContentComparison.fingerprint(recipe, roundTrip, ingredients);
        if (signature == null) return false;
        Set<JsonObject> signatures = serialized.computeIfAbsent(type, ignored -> {
            Set<JsonObject> index = new HashSet<>();
            for (JsonObject original : candidates) {
                JsonObject value = RecipeContentComparison.fingerprint(original, roundTrip, ingredients);
                if (value != null) index.add(value);
            }
            return index;
        });
        return signatures.contains(signature);
    }

    private static String type(JsonObject recipe) {
        String type = recipe.has("type") && recipe.get("type").isJsonPrimitive() ? recipe.get("type").getAsString() : "";
        return !type.isEmpty() && !type.contains(":") ? "minecraft:" + type : type;
    }
}
