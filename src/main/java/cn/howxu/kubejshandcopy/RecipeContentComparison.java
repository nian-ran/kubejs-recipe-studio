package cn.howxu.kubejshandcopy;

import com.google.gson.*;
import java.util.*;
import java.util.function.UnaryOperator;

/** Compares full recipe definitions, without reducing them to the graph's material projection. */
final class RecipeContentComparison {
    private static final Set<String> VANILLA_CRAFTING = Set.of("minecraft:crafting_shaped", "minecraft:crafting_shapeless");

    static boolean equivalent(JsonObject before, JsonObject after, UnaryOperator<JsonObject> roundTrip) {
        return equivalent(before, after, roundTrip, UnaryOperator.identity());
    }

    static boolean equivalent(JsonObject before, JsonObject after, UnaryOperator<JsonObject> roundTrip,
                              UnaryOperator<JsonObject> ingredients) {
        JsonObject first = normalize(ingredients.apply(before));
        JsonObject second = normalize(ingredients.apply(after));
        if (first.equals(second)) return true;
        if (roundTrip == null || !Objects.equals(first.get("type"), second.get("type"))) return false;
        try {
            JsonObject encodedFirst = roundTrip.apply(clean(before));
            JsonObject encodedSecond = roundTrip.apply(clean(after));
            if (encodedFirst == null || encodedSecond == null) return false;
            // Preserve data that the serializer does not own, including KubeJS actions and conditions.
            if (!extras(first, encodedFirst, encodedSecond).equals(extras(second, encodedFirst, encodedSecond))) return false;
            return normalize(ingredients.apply(encodedFirst)).equals(normalize(ingredients.apply(encodedSecond)));
        } catch (RuntimeException exception) {
            // Unknown or unparseable recipes must remain visible, rather than guessing their semantics.
            return false;
        }
    }

    private static JsonObject extras(JsonObject raw, JsonObject first, JsonObject second) {
        JsonObject extras = new JsonObject();
        for (var entry : raw.entrySet()) {
            if (!first.has(entry.getKey()) && !second.has(entry.getKey())) extras.add(entry.getKey(), entry.getValue());
        }
        return extras;
    }

    static JsonObject fingerprint(JsonObject recipe, UnaryOperator<JsonObject> roundTrip,
                                  UnaryOperator<JsonObject> ingredients) {
        if (roundTrip == null) return null;
        try {
            JsonObject encoded = roundTrip.apply(clean(recipe));
            if (encoded == null) return null;
            JsonObject result = new JsonObject();
            result.add("recipe", normalize(ingredients.apply(encoded)));
            result.add("extras", extras(normalize(ingredients.apply(recipe)), encoded, encoded));
            return result;
        } catch (RuntimeException exception) {
            return null;
        }
    }

    static JsonObject clean(JsonObject json) {
        JsonObject copy = json.deepCopy();
        copy.remove("_kubejs_changed_marker");
        return copy;
    }

    static JsonObject normalize(JsonObject json) {
        JsonObject result = clean(json);
        String type = result.has("type") && result.get("type").isJsonPrimitive() ? result.get("type").getAsString() : "";
        if (!VANILLA_CRAFTING.contains(type)) return result;
        result.remove("group");
        result.remove("category");
        result.remove("show_notification");
        if (result.has("result")) result.add("result", stack(result.get("result")));
        if (type.equals("minecraft:crafting_shapeless") && result.get("ingredients") instanceof JsonArray array) {
            List<JsonElement> ingredients = new ArrayList<>();
            for (JsonElement ingredient : array) ingredients.add(ingredient(ingredient));
            result.add("ingredients", sorted(ingredients));
        } else if (type.equals("minecraft:crafting_shaped") && result.get("pattern") instanceof JsonArray pattern
                && result.get("key") instanceof JsonObject keys) {
            List<String> rows = new ArrayList<>();
            for (JsonElement row : pattern) {
                if (!row.isJsonPrimitive() || !row.getAsJsonPrimitive().isString()) return result;
                rows.add(row.getAsString());
            }
            while (!rows.isEmpty() && rows.getFirst().isBlank()) rows.removeFirst();
            while (!rows.isEmpty() && rows.getLast().isBlank()) rows.removeLast();
            int left = Integer.MAX_VALUE, right = -1;
            for (String row : rows) for (int x = 0; x < row.length(); x++) if (row.charAt(x) != ' ') {
                left = Math.min(left, x); right = Math.max(right, x);
            }
            if (right < left) return result;
            JsonArray grid = new JsonArray();
            JsonArray mirrored = new JsonArray();
            for (String row : rows) {
                List<JsonElement> cells = new ArrayList<>();
                for (int x = left; x <= right; x++) {
                    String symbol = x < row.length() ? row.substring(x, x + 1) : " ";
                    if (!symbol.equals(" ") && !keys.has(symbol)) return result;
                    cells.add(symbol.equals(" ") ? JsonNull.INSTANCE : ingredient(keys.get(symbol)));
                }
                JsonArray line = new JsonArray(); cells.forEach(line::add); grid.add(line);
                Collections.reverse(cells);
                JsonArray reverse = new JsonArray(); cells.forEach(reverse::add); mirrored.add(reverse);
            }
            result.remove("key");
            result.remove("pattern");
            // Vanilla permits horizontal mirroring, but not rotations or vertical mirroring.
            result.add("pattern", stable(grid).compareTo(stable(mirrored)) <= 0 ? grid : mirrored);
        }
        return result;
    }

    private static JsonElement stack(JsonElement value) {
        if (!value.isJsonObject()) return value;
        JsonObject stack = value.getAsJsonObject().deepCopy();
        if (stack.has("count") && stack.get("count").isJsonPrimitive()
                && stack.getAsJsonPrimitive("count").isNumber() && stack.get("count").getAsDouble() == 1) stack.remove("count");
        if (stack.get("components") instanceof JsonObject components && components.isEmpty()) stack.remove("components");
        return stack;
    }

    private static JsonElement ingredient(JsonElement value) {
        if (value instanceof JsonArray array) {
            List<JsonElement> values = new ArrayList<>();
            for (JsonElement child : array) values.add(ingredient(child));
            return values.size() == 1 ? values.getFirst() : sorted(values);
        }
        return value;
    }

    private static JsonArray sorted(List<JsonElement> values) {
        values.sort(Comparator.comparing(RecipeContentComparison::stable));
        JsonArray result = new JsonArray(); values.forEach(result::add); return result;
    }

    private static String stable(JsonElement value) {
        if (value instanceof JsonObject object) {
            StringBuilder text = new StringBuilder("{");
            for (String key : new TreeSet<>(object.keySet())) text.append(new JsonPrimitive(key)).append(':').append(stable(object.get(key))).append(',');
            return text.append('}').toString();
        }
        if (value instanceof JsonArray array) {
            StringBuilder text = new StringBuilder("[");
            for (JsonElement child : array) text.append(stable(child)).append(',');
            return text.append(']').toString();
        }
        return value.toString();
    }
}
