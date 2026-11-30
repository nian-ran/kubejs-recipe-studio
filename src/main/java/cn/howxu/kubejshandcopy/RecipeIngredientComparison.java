package cn.howxu.kubejshandcopy;

import com.google.gson.*;
import com.mojang.serialization.DynamicOps;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.crafting.Ingredient;
import java.util.*;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/** Resolves equivalent item predicates against the current pack's tags for comparison only. */
final class RecipeIngredientComparison {
    private static final Set<String> INPUTS = Set.of("key", "ingredient", "ingredients", "input", "inputs",
            "item_input", "item_inputs", "input_item", "input_items", "itemInput", "itemInputs", "inputItem", "inputItems",
            "baseIngredient", "base", "addition", "template", "reagent", "reagents");
    private static final Set<String> OPAQUE = Set.of("result", "results", "output", "outputs", "item_output", "item_outputs",
            "output_item", "output_items", "itemOutput", "itemOutputs", "outputItem", "outputItems",
            "fluid_input", "fluid_inputs", "input_fluid", "input_fluids", "fluidInput", "fluidInputs", "inputFluid", "inputFluids",
            "fluid", "fluids", "chemical_input", "chemical_inputs", "chemical", "gas", "gases",
            "components", "nbt", "conditions", "process_conditions", "neoforge:conditions", "kubejs:ingredient_actions");

    static UnaryOperator<JsonObject> normalizer(DynamicOps<JsonElement> ops) {
        Map<JsonElement, JsonElement> cache = new HashMap<>();
        return json -> normalize(json, predicate -> {
            JsonElement cached = cache.get(predicate);
            if (cached != null) return cached;
            JsonElement result = predicate;
            try {
                Ingredient ingredient = Ingredient.CODEC.parse(ops, predicate).result().orElse(null);
                if (ingredient != null && ingredient.isSimple()) {
                    Set<String> items = new TreeSet<>();
                    for (var stack : ingredient.getItems()) if (!stack.isEmpty()) items.add(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
                    if (!items.isEmpty()) {
                        JsonArray array = new JsonArray(); items.forEach(array::add);
                        JsonObject marker = new JsonObject(); marker.add("$recipe_studio:item_set", array);
                        result = marker;
                    }
                }
            } catch (RuntimeException ignored) {
                // Non-simple/component predicates and missing tags must retain their full definition.
            }
            cache.put(predicate.deepCopy(), result.deepCopy());
            return result;
        });
    }

    static JsonObject normalize(JsonObject json, Function<JsonElement, JsonElement> resolver) {
        return walk(json, false, false, resolver).getAsJsonObject();
    }

    private static JsonElement walk(JsonElement value, boolean input, boolean slot, Function<JsonElement, JsonElement> resolver) {
        if (input && predicate(value) && (!value.isJsonArray() || slot)) return resolver.apply(value).deepCopy();
        if (value instanceof JsonArray array) {
            JsonArray result = new JsonArray();
            for (JsonElement child : array) result.add(walk(child, input, true, resolver));
            return result;
        }
        if (value instanceof JsonObject object) {
            JsonObject result = new JsonObject();
            for (var entry : object.entrySet()) {
                String key = entry.getKey();
                if (OPAQUE.contains(key)) result.add(key, entry.getValue().deepCopy());
                else if (key.equals("key") && entry.getValue() instanceof JsonObject mapping) {
                    JsonObject keys = new JsonObject();
                    for (var symbol : mapping.entrySet()) keys.add(symbol.getKey(), walk(symbol.getValue(), true, true, resolver));
                    result.add(key, keys);
                } else {
                    boolean inputs = input || INPUTS.contains(key);
                    boolean one = !key.equals("ingredients") && !key.equals("inputs") && !key.endsWith("_inputs") && !key.endsWith("_items");
                    result.add(key, walk(entry.getValue(), inputs, one, resolver));
                }
            }
            return result;
        }
        return value.deepCopy();
    }

    private static boolean predicate(JsonElement value) {
        if (value instanceof JsonArray array) {
            if (array.isEmpty()) return false;
            for (JsonElement child : array) if (!predicate(child)) return false;
            return true;
        }
        if (!(value instanceof JsonObject object)) return false;
        if (object.size() == 1 && (object.has("item") || object.has("tag"))) return true;
        JsonElement type = object.get("type");
        if (type == null || !type.isJsonPrimitive()) return false;
        return switch (type.getAsString()) {
            case "neoforge:difference" -> object.keySet().equals(Set.of("type", "base", "subtracted"));
            case "neoforge:compound", "neoforge:intersection" -> object.keySet().equals(Set.of("type", "children"));
            default -> false;
        };
    }
}
