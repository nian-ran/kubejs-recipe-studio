package cn.howxu.kubejshandcopy;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.*;

/**
 * Native {@code ltxi:} recipe data for LTX Industries 1.21.1.
 *
 * <p>LTX recipe serializers are created by LimaCore's {@code LimaRecipeSerializerBuilder}: item
 * ingredients use {@code ingredients}, fluid ingredients use {@code fluid_ingredients}, item results
 * use {@code item_results} and fluid results use {@code fluid_results}. Every entry carries a
 * {@code count}/{@code amount}; inputs may carry {@code consume_chance}, results may carry
 * {@code chance} and {@code priority}. Serializers may also read {@code craft_time} (a per-type
 * default applies when omitted) and {@code mode}, a {@code ltxi:recipe_mode} registry ID.
 * {@code ltxi:fabricating} instead serializes one {@code result}, {@code energy_required} and an
 * optional {@code group}.</p>
 *
 * <p>No LTX or LimaCore class is referenced here, so generated scripts and this editor keep working
 * in packs without the mod.</p>
 */
final class LtxRecipeCompatibility {
    private LtxRecipeCompatibility() {
    }

    private static final int TIME_FIELD = 0;
    private static final int MODE_FIELD = 1;

    /**
     * Codec bounds of one LTX serializer. Item and fluid inputs/results are separate lists, so the
     * editor keeps item slots first and fluid slots after them.
     */
    record Limits(String path, String title, int defaultTime, boolean fabricating,
                  int minItemsIn, int maxItemsIn, int minFluidsIn, int maxFluidsIn,
                  int minItemsOut, int maxItemsOut, int maxFluidsOut) {
        int inputSlots() {
            return maxItemsIn + maxFluidsIn;
        }

        int outputSlots() {
            return maxItemsOut + maxFluidsOut;
        }

        Set<Integer> fluidInSlots() {
            Set<Integer> slots = new LinkedHashSet<>();
            for (int index = 0; index < maxFluidsIn; index++) slots.add(maxItemsIn + index);
            return Collections.unmodifiableSet(slots);
        }

        Set<Integer> fluidOutSlots() {
            Set<Integer> slots = new LinkedHashSet<>();
            for (int index = 0; index < maxFluidsOut; index++) slots.add(maxItemsOut + index);
            return Collections.unmodifiableSet(slots);
        }
    }

    private static final Map<RecipeSnippetGenerator.Type, Limits> TYPES =
            new EnumMap<>(RecipeSnippetGenerator.Type.class);

    static {
        // grind: 1 item -> up to 3 items + 1 fluid; consumes the item
        add(RecipeSnippetGenerator.Type.LTX_GRINDING, "grinding", "研磨", 200, false, 1, 1, 0, 0, 0, 3, 1);
        // fusing: 1..3 items (+1 fluid) -> exactly 1 item
        add(RecipeSnippetGenerator.Type.LTX_MATERIAL_FUSING, "material_fusing", "材料熔合", 200, false, 1, 3, 0, 1, 1, 1, 0);
        // centrifuge: up to 1 item + 1 fluid -> up to 4 items + 2 fluids
        add(RecipeSnippetGenerator.Type.LTX_ELECTRO_CENTRIFUGING, "electro_centrifuging", "电离心", 200, false, 0, 1, 0, 1, 0, 4, 2);
        // mixer: up to 4 items + 2 fluids -> up to 1 item + 1 fluid
        add(RecipeSnippetGenerator.Type.LTX_MIXING, "mixing", "混合", 200, false, 0, 4, 0, 2, 0, 1, 1);
        // energizing: exactly 1 item -> exactly 1 item
        add(RecipeSnippetGenerator.Type.LTX_ENERGIZING, "energizing", "充能", 200, false, 1, 1, 0, 0, 1, 1, 0);
        // chem lab: up to 3 items + 3 fluids -> up to 2 items + 2 fluids
        add(RecipeSnippetGenerator.Type.LTX_CHEMICAL_REACTING, "chemical_reacting", "化学反应", 200, false, 0, 3, 0, 3, 0, 2, 2);
        // assembler: 1..6 items (+1 fluid) -> exactly 1 item
        add(RecipeSnippetGenerator.Type.LTX_ASSEMBLING, "assembling", "装配", 400, false, 1, 6, 0, 1, 1, 1, 0);
        // fabricator: 1..16 items -> result + energy
        add(RecipeSnippetGenerator.Type.LTX_FABRICATING, "fabricating", "制造", 0, true, 1, 16, 0, 0, 1, 1, 0);
        // geo synthesizer: exactly 1 item + exactly 2 fluids -> exactly 1 item
        add(RecipeSnippetGenerator.Type.LTX_GEO_SYNTHESIS, "geo_synthesis", "地质合成", 60, false, 1, 1, 2, 2, 1, 1, 0);
        // digital garden: exactly 1 item (+1 fluid) -> 1..4 items
        add(RecipeSnippetGenerator.Type.LTX_GARDEN_SIMULATING, "garden_simulating", "花园模拟", 600, false, 1, 1, 0, 1, 1, 4, 0);
    }

    private static void add(RecipeSnippetGenerator.Type type, String path, String title, int defaultTime,
                            boolean fabricating, int minItemsIn, int maxItemsIn, int minFluidsIn,
                            int maxFluidsIn, int minItemsOut, int maxItemsOut, int maxFluidsOut) {
        TYPES.put(type, new Limits(path, title, defaultTime, fabricating, minItemsIn, maxItemsIn,
                minFluidsIn, maxFluidsIn, minItemsOut, maxItemsOut, maxFluidsOut));
    }

    static Map<RecipeSnippetGenerator.Type, Limits> types() {
        return Collections.unmodifiableMap(TYPES);
    }

    static boolean supports(RecipeSnippetGenerator.Type type) {
        return type != null && TYPES.containsKey(type);
    }

    static Limits limits(RecipeSnippetGenerator.Type type) {
        Limits limits = type == null ? null : TYPES.get(type);
        if (limits == null) throw new IllegalArgumentException(PlayerText.tr("不是 LTX Industries 配方类型。"));
        return limits;
    }

    static String label(RecipeSnippetGenerator.Type type) {
        Limits limits = limits(type);
        return Component.translatableWithFallback("recipe_type.ltxi." + limits.path(), PlayerText.tr(limits.title())).getString();
    }

    //#region Layout helpers used by the editor overlay
    static int itemInputColumns(RecipeSnippetGenerator.Type type) {
        int items = limits(type).maxItemsIn();
        return items >= 8 ? 8 : Math.max(1, Math.min(4, items));
    }

    static int itemInputRows(RecipeSnippetGenerator.Type type) {
        int items = limits(type).maxItemsIn();
        return (items + itemInputColumns(type) - 1) / itemInputColumns(type);
    }

    static int inputSlotX(RecipeSnippetGenerator.Type type, int index, int left) {
        int items = limits(type).maxItemsIn();
        int column = index < items ? index % itemInputColumns(type) : (index - items) % 4;
        return left + 24 + column * 34;
    }

    static int inputSlotY(RecipeSnippetGenerator.Type type, int index, int top) {
        int items = limits(type).maxItemsIn();
        if (index < items) return top + 108 + (index / itemInputColumns(type)) * 32;
        return top + 108 + itemInputRows(type) * 32 + 10 + ((index - items) / 4) * 32;
    }
    //#endregion

    static JsonObject create(NativeRecipeJson.Request request) {
        Limits limits = limits(request.type());
        var spec = AdditionalRecipeCompatibility.spec(request.type());
        JsonArray ingredients = new JsonArray();
        JsonArray fluidIngredients = new JsonArray();
        int itemInputs = 0;
        int fluidInputs = 0;
        for (int index = 0; index < spec.inputs(); index++) {
            HoveredIngredient value = request.input(index);
            if (value == null) continue;
            boolean fluid = spec.fluidIn().contains(index);
            if (value.isFluid() != fluid) throw new IllegalArgumentException(PlayerText.tr("物品/流体槽位不匹配。"));
            // Input consume chances use the editor's separate input chance array so they never
            // collide with an output chance that happens to share the same slot number.
            double consumeChance = NativeRecipeJson.chance(request.consume(), index);
            if (!Double.isFinite(consumeChance) || consumeChance < 0 || consumeChance > 1) {
                throw new IllegalArgumentException(PlayerText.tr("输入消耗概率需要介于 0% 和 100% 之间。"));
            }
            if (fluid) {
                fluidIngredients.add(fluidIngredient(value, consumeChance));
                fluidInputs++;
            } else {
                ingredients.add(itemIngredient(request, value, consumeChance));
                itemInputs++;
            }
        }
        requireRange(itemInputs, limits.minItemsIn(), limits.maxItemsIn(), "物品输入");
        requireRange(fluidInputs, limits.minFluidsIn(), limits.maxFluidsIn(), "流体输入");

        JsonArray itemResults = new JsonArray();
        JsonArray fluidResults = new JsonArray();
        int itemOutputs = 0;
        int fluidOutputs = 0;
        boolean itemPrimary = false;
        boolean fluidPrimary = false;
        for (int index = 0; index < spec.outputs(); index++) {
            HoveredIngredient value = request.output(index);
            if (value == null) continue;
            boolean fluid = spec.fluidOut().contains(index);
            if (value.isFluid() != fluid) throw new IllegalArgumentException(PlayerText.tr("物品/流体槽位不匹配。"));
            if (!fluid && value.isTag()) {
                throw new IllegalArgumentException(PlayerText.tr("配方产物必须是具体物品，不能使用物品标签。"));
            }
            double chance = NativeRecipeJson.chance(request.chances(), index);
            if (!Double.isFinite(chance) || chance < 0 || chance > 1) {
                throw new IllegalArgumentException(PlayerText.tr("产出概率需要介于 0% 和 100% 之间。"));
            }
            if (!fluid && value.itemStack().getCount() > 99) {
                throw new IllegalArgumentException(PlayerText.tr("单个物品产物数量最多 99。"));
            }
            JsonObject result = fluid ? request.fluid(value) : request.item(value);
            if (chance != 1) result.addProperty("chance", chance);
            boolean primary = fluid ? !fluidPrimary : !itemPrimary;
            if (fluid) fluidPrimary = true;
            else itemPrimary = true;
            if (!primary) result.addProperty("priority", "secondary");
            if (fluid) {
                fluidResults.add(result);
                fluidOutputs++;
            } else {
                itemResults.add(result);
                itemOutputs++;
            }
        }
        requireRange(itemOutputs, limits.minItemsOut(), limits.maxItemsOut(), "物品产物");
        if (fluidOutputs > limits.maxFluidsOut()) {
            throw new IllegalArgumentException(PlayerText.tr("此配方最多 %s 个流体产物。", limits.maxFluidsOut()));
        }
        if (itemOutputs + fluidOutputs == 0) {
            throw new IllegalArgumentException(PlayerText.tr("请至少选择一个物品或流体产物。"));
        }

        JsonObject json = new JsonObject();
        json.addProperty("type", "ltxi:" + limits.path());
        if (limits.fabricating()) {
            json.add("ingredients", ingredients);
            json.add("result", itemResults.get(0));
            json.addProperty("energy_required", positiveInteger(request.field(TIME_FIELD), "所需能量需要为正整数。"));
            String group = request.field(MODE_FIELD);
            if (!group.isBlank()) json.addProperty("group", group.trim());
            return json;
        }
        if (!ingredients.isEmpty()) json.add("ingredients", ingredients);
        if (!fluidIngredients.isEmpty()) json.add("fluid_ingredients", fluidIngredients);
        if (!itemResults.isEmpty()) json.add("item_results", itemResults);
        if (!fluidResults.isEmpty()) json.add("fluid_results", fluidResults);
        String rawTime = request.field(TIME_FIELD);
        int craftTime = rawTime.isBlank() ? limits.defaultTime() : positiveInteger(rawTime, "加工时间需要为正整数。");
        if (craftTime != limits.defaultTime()) json.addProperty("craft_time", craftTime);
        String mode = request.field(MODE_FIELD);
        if (!mode.isBlank()) json.addProperty("mode", modeId(mode));
        return json;
    }

    private static void requireRange(int value, int minimum, int maximum, String label) {
        if (value >= minimum && value <= maximum) return;
        String expected = minimum == maximum ? Integer.toString(minimum)
                : minimum == 0 ? PlayerText.tr("最多 %s", maximum) : PlayerText.tr("%s 到 %s", minimum, maximum);
        throw new IllegalArgumentException(PlayerText.tr("此配方需要 %s 个%s，当前为 %s 个。", expected, PlayerText.tr(label), value));
    }

    private static JsonObject itemIngredient(NativeRecipeJson.Request request, HoveredIngredient value,
                                             double consumeChance) {
        JsonElement encoded = request.ing(value);
        if (!encoded.isJsonObject()) throw new IllegalArgumentException(PlayerText.tr("此输入不能转换为 LTX 物品配方。"));
        JsonObject json = encoded.getAsJsonObject().deepCopy();
        json.addProperty("count", Math.max(1, value.itemStack().getCount()));
        if (consumeChance != 1) json.addProperty("consume_chance", consumeChance);
        return json;
    }

    private static JsonObject fluidIngredient(HoveredIngredient value, double consumeChance) {
        if (!value.fluidStack().getComponentsPatch().isEmpty()) {
            throw new IllegalArgumentException(PlayerText.tr("LTX 流体输入只匹配流体类型，不能保留流体组件条件。"));
        }
        JsonObject json = new JsonObject();
        json.addProperty("fluid", BuiltInRegistries.FLUID.getKey(value.fluidStack().getFluid()).toString());
        json.addProperty("amount", value.fluidStack().getAmount());
        if (consumeChance != 1) json.addProperty("consume_chance", consumeChance);
        return json;
    }

    private static String modeId(String raw) {
        String mode = raw.trim();
        if (!mode.contains(":")) mode = "ltxi:" + mode;
        if (ResourceLocation.tryParse(mode) == null) {
            throw new IllegalArgumentException(PlayerText.tr("配方模式需要是有效 ID，例如 ltxi:foliage。"));
        }
        return mode;
    }

    private static int positiveInteger(String raw, String message) {
        try {
            int value = Integer.parseInt(raw == null ? "" : raw.trim());
            if (value >= 1) return value;
        } catch (NumberFormatException ignored) {
            // Fall through to the shared message.
        }
        throw new IllegalArgumentException(message);
    }

    /** Restores a form draft only when re-generating the identical JSON keeps every value. */
    static RecipeEditorDraft recover(JsonObject json, String id, RegistryAccess registries) {
        try {
            RecipeSnippetGenerator.Type type = AdditionalRecipeCompatibility.typeFor(string(json, "type", ""));
            if (type == null || !supports(type)) return null;
            Limits limits = limits(type);
            var spec = AdditionalRecipeCompatibility.spec(type);
            Set<String> allowed = limits.fabricating()
                    ? Set.of("type", "ingredients", "result", "energy_required", "group")
                    : Set.of("type", "ingredients", "fluid_ingredients", "item_results", "fluid_results",
                    "craft_time", "mode");
            for (String key : json.keySet()) if (!allowed.contains(key)) return null;

            var ops = registries.createSerializationContext(JsonOps.INSTANCE);
            HoveredIngredient[] inputs = new HoveredIngredient[81];
            HoveredIngredient[] outputs = new HoveredIngredient[32];
            double[] outputChances = new double[32];
            double[] inputChances = new double[32];
            Arrays.fill(outputChances, 1.0);
            Arrays.fill(inputChances, 1.0);
            int itemSlot = 0;
            int fluidSlot = limits.maxItemsIn();
            if (limits.fabricating()) {
                if (!json.has("ingredients") || !json.has("result") || !json.has("energy_required")) return null;
                for (JsonElement element : json.getAsJsonArray("ingredients")) {
                    if (itemSlot >= limits.maxItemsIn()) return null;
                    HoveredIngredient value = readItemIngredient(element, ops, inputChances, itemSlot, registries);
                    if (value == null) return null;
                    inputs[itemSlot++] = value;
                }
                HoveredIngredient result = readItemResult(json.get("result"), ops, outputChances, 0, true);
                if (result == null) return null;
                outputs[0] = result;
            } else {
                for (JsonElement element : optionalArray(json, "ingredients")) {
                    if (itemSlot >= limits.maxItemsIn()) return null;
                    HoveredIngredient value = readItemIngredient(element, ops, inputChances, itemSlot, registries);
                    if (value == null) return null;
                    inputs[itemSlot++] = value;
                }
                for (JsonElement element : optionalArray(json, "fluid_ingredients")) {
                    if (fluidSlot >= limits.maxItemsIn() + limits.maxFluidsIn()) return null;
                    HoveredIngredient value = readFluidIngredient(element, inputChances, fluidSlot, registries);
                    if (value == null) return null;
                    inputs[fluidSlot++] = value;
                }
                int itemOut = 0;
                int fluidOut = limits.maxItemsOut();
                for (JsonElement element : optionalArray(json, "item_results")) {
                    if (itemOut >= limits.maxItemsOut()) return null;
                    HoveredIngredient value = readItemResult(element, ops, outputChances, itemOut, itemOut == 0);
                    if (value == null) return null;
                    outputs[itemOut++] = value;
                }
                for (JsonElement element : optionalArray(json, "fluid_results")) {
                    if (fluidOut >= limits.maxItemsOut() + limits.maxFluidsOut()) return null;
                    HoveredIngredient value = readFluidResult(element, ops, outputChances, fluidOut,
                            fluidOut == limits.maxItemsOut());
                    if (value == null) return null;
                    outputs[fluidOut++] = value;
                }
            }

            String[] fields = new String[24];
            Arrays.fill(fields, "");
            if (limits.fabricating()) {
                if (!json.get("energy_required").isJsonPrimitive()
                        || !json.get("energy_required").getAsJsonPrimitive().isNumber()) return null;
                fields[TIME_FIELD] = json.get("energy_required").getAsString();
                if (json.has("group")) {
                    if (!json.get("group").isJsonPrimitive()) return null;
                    fields[MODE_FIELD] = json.get("group").getAsString();
                }
            } else {
                fields[TIME_FIELD] = json.has("craft_time")
                        ? integerText(json.get("craft_time"), limits.defaultTime()) : Integer.toString(limits.defaultTime());
                if (json.has("mode")) {
                    if (!json.get("mode").isJsonPrimitive()) return null;
                    fields[MODE_FIELD] = json.get("mode").getAsString();
                }
            }

            var request = new NativeRecipeJson.Request(type, Arrays.asList(inputs), Arrays.asList(outputs), outputChances,
                    limits.defaultTime(), 0, List.of(), 5, 1, new String[7], new String[12], fields,
                    inputChances, registries);
            if (!json.equals(create(request))) return null;

            RecipeEditorDraft.IngredientData[] inputData = new RecipeEditorDraft.IngredientData[81];
            RecipeEditorDraft.IngredientData[] outputData = new RecipeEditorDraft.IngredientData[32];
            for (int index = 0; index < 81; index++) {
                inputData[index] = RecipeEditorDraft.IngredientData.capture(inputs[index], registries);
            }
            for (int index = 0; index < 32; index++) {
                outputData[index] = RecipeEditorDraft.IngredientData.capture(outputs[index], registries);
            }
            return new RecipeEditorDraft(type.name(), id, inputData, outputData, outputChances, "200", "5", "1.0",
                    new String[]{"", "1", "", "1", "", "1", ""}, new String[4], new String[12], fields, 0,
                    new RecipeEditorDraft.AssemblyStepData[0], false, new String[0], -1, "", inputChances);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static HoveredIngredient readItemIngredient(JsonElement element, com.mojang.serialization.DynamicOps<JsonElement> ops,
                                                        double[] chances, int slot, RegistryAccess registries) {
        if (element == null || !element.isJsonObject()) return null;
        JsonObject value = element.getAsJsonObject().deepCopy();
        int count = value.has("count") ? value.remove("count").getAsInt() : 1;
        if (count < 1) return null;
        chances[slot] = value.has("consume_chance") ? value.remove("consume_chance").getAsDouble() : 1;
        if (value.size() == 1 && value.has("tag")) {
            String tag = value.get("tag").getAsString();
            ResourceLocation id = ResourceLocation.tryParse(tag);
            if (id == null) return null;
            ItemStack preview = firstTagStack(id);
            return preview.isEmpty() ? null : HoveredIngredient.tag(preview.copyWithCount(count), tag);
        }
        if (value.size() == 1 && value.has("item")) {
            ResourceLocation id = ResourceLocation.tryParse(value.get("item").getAsString());
            if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) return null;
            return HoveredIngredient.item(new ItemStack(BuiltInRegistries.ITEM.get(id), count));
        }
        ItemStack[] matches = Ingredient.CODEC_NONEMPTY.parse(ops, value).result().map(Ingredient::getItems).orElse(null);
        if (matches == null || matches.length != 1) return null;
        return HoveredIngredient.item(matches[0].copyWithCount(count));
    }

    private static HoveredIngredient readFluidIngredient(JsonElement element, double[] chances, int slot,
                                                         RegistryAccess registries) {
        if (element == null || !element.isJsonObject()) return null;
        JsonObject value = element.getAsJsonObject().deepCopy();
        if (!value.has("amount")) return null;
        int amount = value.remove("amount").getAsInt();
        if (amount < 1) return null;
        chances[slot] = value.has("consume_chance") ? value.remove("consume_chance").getAsDouble() : 1;
        if (value.size() != 1 || !value.has("fluid")) return null;
        ResourceLocation id = ResourceLocation.tryParse(value.get("fluid").getAsString());
        if (id == null || !BuiltInRegistries.FLUID.containsKey(id)) return null;
        return HoveredIngredient.fluid(new FluidStack(BuiltInRegistries.FLUID.get(id), amount));
    }

    private static HoveredIngredient readItemResult(JsonElement element, com.mojang.serialization.DynamicOps<JsonElement> ops,
                                                    double[] chances, int slot, boolean primary) {
        if (element == null || !element.isJsonObject()) return null;
        JsonObject value = element.getAsJsonObject().deepCopy();
        if (value.has("chance")) chances[slot] = value.remove("chance").getAsDouble();
        if (!readPriority(value, primary)) return null;
        ItemStack stack = ItemStack.CODEC.parse(ops, value).result().orElse(ItemStack.EMPTY);
        return stack.isEmpty() ? null : HoveredIngredient.item(stack);
    }

    private static HoveredIngredient readFluidResult(JsonElement element, com.mojang.serialization.DynamicOps<JsonElement> ops,
                                                     double[] chances, int slot, boolean primary) {
        if (element == null || !element.isJsonObject()) return null;
        JsonObject value = element.getAsJsonObject().deepCopy();
        if (value.has("chance")) chances[slot] = value.remove("chance").getAsDouble();
        if (!readPriority(value, primary)) return null;
        FluidStack stack = FluidStack.CODEC.parse(ops, value).result().orElse(FluidStack.EMPTY);
        return stack.isEmpty() ? null : HoveredIngredient.fluid(stack);
    }

    private static boolean readPriority(JsonObject value, boolean primary) {
        if (!value.has("priority")) return primary;
        String priority = value.get("priority").getAsString();
        value.remove("priority");
        return primary ? priority.equals("primary") : priority.equals("secondary");
    }

    private static JsonArray optionalArray(JsonObject json, String key) {
        JsonElement value = json.get(key);
        if (value == null || !value.isJsonArray()) return new JsonArray();
        return value.getAsJsonArray();
    }

    private static ItemStack firstTagStack(ResourceLocation tag) {
        return BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM, tag))
                .flatMap(holders -> holders.stream().findFirst())
                .map(holder -> new ItemStack(holder.value())).orElse(ItemStack.EMPTY);
    }

    private static String integerText(JsonElement value, int fallback) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            return Integer.toString(fallback);
        }
        return Integer.toString(value.getAsInt());
    }

    private static String string(JsonObject json, String key, String fallback) {
        JsonElement value = json.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
                ? value.getAsString() : fallback;
    }
}
