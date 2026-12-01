package cn.howxu.kubejshandcopy;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;

import java.util.*;

/**
 * Native {@code ae2cs:} recipe data for AE2 Crystal Science 1.21.1.
 *
 * <p>Three machine serializers share NeoForge's flat {@code SizedIngredient} shape:
 * {@code input_a}/{@code input_b}/{@code input_c} (or a single {@code input}), a {@code result}
 * {@code ItemStack} and an optional {@code energy_cost} (defaults 3200 for the circuit etcher and
 * 200 for the other machines). {@code resonating_pattern_upgrade} and {@code resonating_linker_clear}
 * are vanilla-style special crafting recipes with only a {@code category} field, so they are exposed
 * as parameter-only entries.</p>
 *
 * <p>No AE2 or AE2 Crystal Science class is referenced, so the editor stays loadable without them.</p>
 */
final class Ae2csRecipeCompatibility {
    private Ae2csRecipeCompatibility() {
    }

    enum Kind {
        ETCHER,
        AGGREGATOR,
        PULVERIZER,
        PATTERN_UPGRADE,
        LINKER_CLEAR
    }

    record Info(String path, String titleKey, String title, Kind kind, int defaultEnergy) {
        boolean special() {
            return kind == Kind.PATTERN_UPGRADE || kind == Kind.LINKER_CLEAR;
        }

        int inputSlots() {
            return switch (kind) {
                case ETCHER, AGGREGATOR -> 3;
                case PULVERIZER -> 1;
                default -> 0;
            };
        }

        int outputSlots() {
            return special() ? 0 : 1;
        }
    }

    private static final String ENERGY_LABEL = "能量消耗（AE）";
    private static final String CATEGORY_LABEL = "合成分类";
    private static final List<String> INPUT_FIELDS = List.of("input_a", "input_b", "input_c");

    private static final Map<RecipeSnippetGenerator.Type, Info> TYPES =
            new EnumMap<>(RecipeSnippetGenerator.Type.class);

    static {
        add(RecipeSnippetGenerator.Type.AE2CS_CIRCUIT_ETCHER, "circuit_etcher_recipe_serializer",
                "block.ae2cs.circuit_etcher", "电路蚀刻器", Kind.ETCHER, 3200);
        add(RecipeSnippetGenerator.Type.AE2CS_CRYSTAL_AGGREGATOR, "crystal_aggregator_recipe_serializer",
                "block.ae2cs.crystal_aggregator", "晶能聚合器", Kind.AGGREGATOR, 200);
        add(RecipeSnippetGenerator.Type.AE2CS_CRYSTAL_PULVERIZER, "crystal_pulverizer_recipe_serializer",
                "block.ae2cs.crystal_pulverizer", "晶能粉碎机", Kind.PULVERIZER, 200);
        add(RecipeSnippetGenerator.Type.AE2CS_RESONATING_PATTERN_UPGRADE, "resonating_pattern_upgrade",
                "", "谐振样板升级（特殊合成）", Kind.PATTERN_UPGRADE, 0);
        add(RecipeSnippetGenerator.Type.AE2CS_RESONATING_LINKER_CLEAR, "resonating_linker_clear",
                "", "谐振绑定器清除（特殊合成）", Kind.LINKER_CLEAR, 0);
    }

    private static void add(RecipeSnippetGenerator.Type type, String path, String titleKey, String title,
                            Kind kind, int defaultEnergy) {
        TYPES.put(type, new Info(path, titleKey, title, kind, defaultEnergy));
    }

    static Map<RecipeSnippetGenerator.Type, Info> types() {
        return Collections.unmodifiableMap(TYPES);
    }

    static boolean supports(RecipeSnippetGenerator.Type type) {
        return type != null && TYPES.containsKey(type);
    }

    static Info info(RecipeSnippetGenerator.Type type) {
        Info info = type == null ? null : TYPES.get(type);
        if (info == null) throw new IllegalArgumentException(PlayerText.tr("不是 AE2 Crystal Science 配方类型。"));
        return info;
    }

    static boolean special(RecipeSnippetGenerator.Type type) {
        return supports(type) && info(type).special();
    }

    static String label(RecipeSnippetGenerator.Type type) {
        Info info = info(type);
        String fallback = PlayerText.tr(info.title());
        return info.titleKey().isEmpty() ? fallback
                : Component.translatableWithFallback(info.titleKey(), fallback).getString();
    }

    static List<AdditionalRecipeCompatibility.Parameter> parameters(RecipeSnippetGenerator.Type type) {
        Info info = info(type);
        if (info.special()) {
            return List.of(new AdditionalRecipeCompatibility.Parameter(CATEGORY_LABEL, 0, false, "misc"));
        }
        return List.of(new AdditionalRecipeCompatibility.Parameter(ENERGY_LABEL, 0, true,
                Integer.toString(info.defaultEnergy())));
    }

    static JsonObject create(NativeRecipeJson.Request request) {
        Info info = info(request.type());
        JsonObject json = new JsonObject();
        json.addProperty("type", "ae2cs:" + info.path());
        if (info.special()) {
            json.addProperty("category", category(request.field(0)));
            return json;
        }
        int inputs = 0;
        if (info.kind() == Kind.PULVERIZER) {
            HoveredIngredient input = request.input(0);
            if (input == null) throw new IllegalArgumentException(PlayerText.tr("晶能粉碎机需要一个物品输入。"));
            json.add("input", sized(request, input));
            inputs++;
        } else {
            for (int index = 0; index < info.inputSlots(); index++) {
                HoveredIngredient value = request.input(index);
                if (value == null) continue;
                json.add(INPUT_FIELDS.get(index), sized(request, value));
                inputs++;
            }
            if (inputs == 0) throw new IllegalArgumentException(PlayerText.tr("请至少选择一个物品输入。"));
        }
        HoveredIngredient result = request.output(0);
        if (result == null) throw new IllegalArgumentException(PlayerText.tr("请选择一个物品产物。"));
        if (result.isTag()) throw new IllegalArgumentException(PlayerText.tr("配方产物必须是具体物品，不能使用物品标签。"));
        if (result.itemStack().getCount() > 99) throw new IllegalArgumentException(PlayerText.tr("单个物品产物数量最多 99。"));
        json.add("result", request.item(result));
        json.addProperty("energy_cost", energy(request.field(0), info.defaultEnergy()));
        return json;
    }

    private static JsonObject sized(NativeRecipeJson.Request request, HoveredIngredient value) {
        if (value.isFluid()) throw new IllegalArgumentException(PlayerText.tr("此配方类型的输入必须是物品。"));
        JsonElement encoded = request.ing(value);
        if (!encoded.isJsonObject()) throw new IllegalArgumentException(PlayerText.tr("此输入不能转换为 AE2 Crystal Science 配方。"));
        JsonObject json = encoded.getAsJsonObject().deepCopy();
        json.addProperty("count", Math.max(1, value.itemStack().getCount()));
        return json;
    }

    private static int energy(String raw, int fallback) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) return fallback;
        try {
            int parsed = Integer.parseInt(value);
            if (parsed >= 0) return parsed;
        } catch (NumberFormatException ignored) {
            // Fall through to the shared message.
        }
        throw new IllegalArgumentException(PlayerText.tr("能量消耗需要是不小于 0 的整数。"));
    }

    private static String category(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) return CraftingBookCategory.MISC.getSerializedName();
        try {
            return CraftingBookCategory.valueOf(value.toUpperCase(Locale.ROOT)).getSerializedName();
        } catch (IllegalArgumentException ignored) {
            throw new IllegalArgumentException(PlayerText.tr("合成分类只能是 building、redstone、equipment 或 misc。"));
        }
    }

    /** Restores a form draft only when re-generating the identical JSON keeps every value. */
    static RecipeEditorDraft recover(JsonObject json, String id, RegistryAccess registries) {
        try {
            RecipeSnippetGenerator.Type type = AdditionalRecipeCompatibility.typeFor(string(json, "type", ""));
            if (type == null || !supports(type)) return null;
            Info info = info(type);
            Set<String> allowed = info.special()
                    ? Set.of("type", "category")
                    : new HashSet<>(List.of("type", "energy_cost", "result",
                    info.kind() == Kind.PULVERIZER ? "input" : "input_a", "input_b", "input_c"));
            if (info.kind() == Kind.PULVERIZER) {
                allowed.remove("input_a");
                allowed.remove("input_b");
                allowed.remove("input_c");
            } else if (!info.special()) {
                allowed.remove("input");
            }
            for (String key : json.keySet()) if (!allowed.contains(key)) return null;

            var ops = registries.createSerializationContext(JsonOps.INSTANCE);
            HoveredIngredient[] inputs = new HoveredIngredient[81];
            HoveredIngredient[] outputs = new HoveredIngredient[32];
            String[] fields = new String[24];
            Arrays.fill(fields, "");
            if (info.special()) {
                if (json.has("category")) {
                    if (!json.get("category").isJsonPrimitive()) return null;
                    fields[0] = json.get("category").getAsString();
                } else {
                    fields[0] = CraftingBookCategory.MISC.getSerializedName();
                }
            } else {
                if (info.kind() == Kind.PULVERIZER) {
                    if (!json.has("input")) return null;
                    HoveredIngredient input = readSized(json.get("input"), ops, registries);
                    if (input == null) return null;
                    inputs[0] = input;
                } else {
                    int present = 0;
                    for (int index = 0; index < 3; index++) {
                        JsonElement element = json.get(INPUT_FIELDS.get(index));
                        if (element == null) continue;
                        HoveredIngredient value = readSized(element, ops, registries);
                        if (value == null) return null;
                        inputs[index] = value;
                        present++;
                    }
                    if (present == 0) return null;
                }
                if (!json.has("result")) return null;
                ItemStack stack = ItemStack.CODEC.parse(ops, json.get("result")).result().orElse(ItemStack.EMPTY);
                if (stack.isEmpty()) return null;
                outputs[0] = HoveredIngredient.item(stack);
                fields[0] = json.has("energy_cost") && json.get("energy_cost").isJsonPrimitive()
                        && json.get("energy_cost").getAsJsonPrimitive().isNumber()
                        ? json.get("energy_cost").getAsString() : Integer.toString(info.defaultEnergy());
            }

            var chances = new double[32];
            Arrays.fill(chances, 1.0);
            var request = new NativeRecipeJson.Request(type, Arrays.asList(inputs), Arrays.asList(outputs), chances,
                    200, 0, List.of(), 5, 1, new String[7], new String[12], fields, new double[32], registries);
            if (!json.equals(create(request))) return null;

            RecipeEditorDraft.IngredientData[] inputData = new RecipeEditorDraft.IngredientData[81];
            RecipeEditorDraft.IngredientData[] outputData = new RecipeEditorDraft.IngredientData[32];
            for (int index = 0; index < 81; index++) {
                inputData[index] = RecipeEditorDraft.IngredientData.capture(inputs[index], registries);
            }
            for (int index = 0; index < 32; index++) {
                outputData[index] = RecipeEditorDraft.IngredientData.capture(outputs[index], registries);
            }
            double[] miChances = new double[32];
            Arrays.fill(miChances, 1.0);
            return new RecipeEditorDraft(type.name(), id, inputData, outputData, chances, "200", "5", "1.0",
                    new String[]{"", "1", "", "1", "", "1", ""}, new String[4], new String[12], fields, 0,
                    new RecipeEditorDraft.AssemblyStepData[0], false, new String[0], -1, "", miChances);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static HoveredIngredient readSized(JsonElement element, DynamicOps<JsonElement> ops,
                                               RegistryAccess registries) {
        if (element == null || !element.isJsonObject()) return null;
        JsonObject value = element.getAsJsonObject().deepCopy();
        int count = value.has("count") ? value.remove("count").getAsInt() : 1;
        if (count < 1) return null;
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

    private static ItemStack firstTagStack(ResourceLocation tag) {
        return BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM, tag))
                .flatMap(holders -> holders.stream().findFirst())
                .map(holder -> new ItemStack(holder.value())).orElse(ItemStack.EMPTY);
    }

    private static String string(JsonObject json, String key, String fallback) {
        JsonElement value = json.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
                ? value.getAsString() : fallback;
    }
}
