package cn.howxu.kubejshandcopy;

import com.google.gson.JsonArray;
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
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;

import java.util.*;

/**
 * Native {@code botania:} recipe data for Botania Revived 1.21.1.
 *
 * <p>Item-based machine recipes use {@code ingredients}/{@code output} (mana infusion, elven trade,
 * petal apothecary, runic altar, terra plate, brewery). Block-conversion flowers use Botania's
 * {@code StateIngredient} codec ({@code block}/{@code tag}); pure daisy outputs a block state and its
 * copying variant an output block ID. Orechid-style flowers add a weight, and marimorphosis adds a
 * biome tag and weight bonus. No Botania class is referenced here.</p>
 */
final class BotaniaRecipeCompatibility {
    private BotaniaRecipeCompatibility() {
    }

    enum Kind {
        MANA_INFUSION,
        ELVEN_TRADE,
        PURE_DAISY,
        COPYING_DAISY,
        BREW,
        PETAL_APOTHECARY,
        RUNIC_ALTAR,
        RUNIC_ALTAR_HEAD,
        TERRA_PLATE,
        ORECHID,
        ORECHID_IGNEM,
        MARIMORPHOSIS,
        ELVEN_TRADE_LEXICON
    }

    record Info(String path, String titleKey, String title, Kind kind) {
        boolean stateType() {
            return kind == Kind.PURE_DAISY || kind == Kind.COPYING_DAISY
                    || kind == Kind.ORECHID || kind == Kind.ORECHID_IGNEM || kind == Kind.MARIMORPHOSIS;
        }

        boolean grid() {
            return inputSlots() >= 6;
        }

        int inputSlots() {
            return switch (kind) {
                case MANA_INFUSION, PURE_DAISY, COPYING_DAISY, ORECHID, ORECHID_IGNEM, MARIMORPHOSIS -> 1;
                case ELVEN_TRADE, BREW -> 6;
                case PETAL_APOTHECARY -> 17;
                case RUNIC_ALTAR, RUNIC_ALTAR_HEAD, TERRA_PLATE -> 16;
                default -> 0;
            };
        }

        int outputSlots() {
            return switch (kind) {
                case ELVEN_TRADE -> 6;
                case BREW, ELVEN_TRADE_LEXICON -> 0;
                default -> 1;
            };
        }
    }

    private static final Map<RecipeSnippetGenerator.Type, Info> TYPES =
            new EnumMap<>(RecipeSnippetGenerator.Type.class);

    static {
        add(RecipeSnippetGenerator.Type.BOTANIA_MANA_INFUSION, "mana_infusion",
                "botania.nei.manaPool", "魔力灌注", Kind.MANA_INFUSION);
        add(RecipeSnippetGenerator.Type.BOTANIA_ELVEN_TRADE, "elven_trade",
                "botania.nei.elvenTrade", "精灵交易", Kind.ELVEN_TRADE);
        add(RecipeSnippetGenerator.Type.BOTANIA_PURE_DAISY, "pure_daisy",
                "botania.nei.pureDaisy", "白雏菊", Kind.PURE_DAISY);
        add(RecipeSnippetGenerator.Type.BOTANIA_STATE_COPYING_DAISY, "state_copying_pure_daisy",
                "botania.nei.pureDaisy", "白雏菊", Kind.COPYING_DAISY);
        add(RecipeSnippetGenerator.Type.BOTANIA_BREW, "brew",
                "botania.nei.brewery", "植物酿造", Kind.BREW);
        add(RecipeSnippetGenerator.Type.BOTANIA_PETAL_APOTHECARY, "petal_apothecary",
                "botania.nei.petalApothecary", "花瓣炼制", Kind.PETAL_APOTHECARY);
        add(RecipeSnippetGenerator.Type.BOTANIA_RUNIC_ALTAR, "runic_altar",
                "botania.nei.runicAltar", "符文祭坛", Kind.RUNIC_ALTAR);
        add(RecipeSnippetGenerator.Type.BOTANIA_RUNIC_ALTAR_HEAD, "runic_altar_head",
                "botania.nei.runicAltar", "符文祭坛", Kind.RUNIC_ALTAR_HEAD);
        add(RecipeSnippetGenerator.Type.BOTANIA_TERRA_PLATE, "terra_plate",
                "botania.nei.terraPlate", "泰拉凝聚板", Kind.TERRA_PLATE);
        add(RecipeSnippetGenerator.Type.BOTANIA_ORECHID, "orechid",
                "botania.nei.orechid", "凝矿兰", Kind.ORECHID);
        add(RecipeSnippetGenerator.Type.BOTANIA_ORECHID_IGNEM, "orechid_ignem",
                "botania.nei.orechidIgnem", "炎矿兰", Kind.ORECHID_IGNEM);
        add(RecipeSnippetGenerator.Type.BOTANIA_MARIMORPHOSIS, "marimorphosis",
                "botania.nei.marimorphosis", "异构花", Kind.MARIMORPHOSIS);
        add(RecipeSnippetGenerator.Type.BOTANIA_ELVEN_TRADE_LEXICON, "elven_trade_lexicon",
                "botania.nei.elvenTrade", "精灵交易", Kind.ELVEN_TRADE_LEXICON);
    }

    private static void add(RecipeSnippetGenerator.Type type, String path, String titleKey, String title, Kind kind) {
        TYPES.put(type, new Info(path, titleKey, title, kind));
    }

    static Map<RecipeSnippetGenerator.Type, Info> types() {
        return Collections.unmodifiableMap(TYPES);
    }

    static boolean supports(RecipeSnippetGenerator.Type type) {
        return type != null && TYPES.containsKey(type);
    }

    static Info info(RecipeSnippetGenerator.Type type) {
        Info info = type == null ? null : TYPES.get(type);
        if (info == null) throw new IllegalArgumentException(PlayerText.tr("不是 Botania Revived 配方类型。"));
        return info;
    }

    static boolean stateType(RecipeSnippetGenerator.Type type) {
        return supports(type) && info(type).stateType();
    }

    static boolean grid(RecipeSnippetGenerator.Type type) {
        return supports(type) && info(type).grid();
    }

    static String label(RecipeSnippetGenerator.Type type) {
        Info info = info(type);
        String base = Component.translatableWithFallback(info.titleKey(), PlayerText.tr(info.title())).getString();
        return base + switch (info.kind()) {
            case COPYING_DAISY -> PlayerText.tr("（复制方块状态）");
            case RUNIC_ALTAR_HEAD -> PlayerText.tr("（头颅）");
            case ELVEN_TRADE_LEXICON -> PlayerText.tr("（辞典）");
            default -> "";
        };
    }

    static List<AdditionalRecipeCompatibility.Parameter> parameters(RecipeSnippetGenerator.Type type) {
        return switch (info(type).kind()) {
            case MANA_INFUSION -> List.of(p("魔力消耗", 0, true, "320"),
                    p("催化剂（可留空）", 1, false, ""),
                    p("分组（可留空）", 2, false, ""));
            case PURE_DAISY, COPYING_DAISY -> List.of(p("转化时间（刻）", 0, true, "150"));
            case BREW -> List.of(p("酿造效果 ID", 0, false, "botania:speed"));
            case RUNIC_ALTAR -> List.of(p("魔力消耗", 0, true, "5200"));
            case RUNIC_ALTAR_HEAD -> List.of(p("魔力消耗", 0, true, "22500"));
            case TERRA_PLATE -> List.of(p("魔力消耗", 0, true, "500000"));
            case ORECHID, ORECHID_IGNEM -> List.of(p("权重", 0, true, "1000"));
            case MARIMORPHOSIS -> List.of(p("权重", 0, true, "1"), p("群系加成", 1, true, "0"),
                    p("加成群系标签", 2, false, "botania:marimorphosis_bonus"));
            default -> List.of();
        };
    }

    private static AdditionalRecipeCompatibility.Parameter p(String label, int index, boolean numeric, String initial) {
        return new AdditionalRecipeCompatibility.Parameter(label, index, numeric, initial);
    }

    static JsonObject create(NativeRecipeJson.Request request) {
        Info info = info(request.type());
        switch (info.kind()) {
            case MANA_INFUSION -> {
                JsonObject json = base(info);
                HoveredIngredient output = requireOutput(request, 0, "魔力灌注需要一个物品产物。");
                HoveredIngredient input = requireInput(request, 0, "魔力灌注需要一个物品输入。");
                json.add("output", request.item(output));
                json.add("input", request.ing(input));
                json.addProperty("mana", integer(request.field(0), 1, 1_000_001, "魔力消耗需要是 1 到 1000001 之间的整数。"));
                String group = request.field(2);
                if (!group.isBlank()) json.addProperty("group", group.trim());
                String catalyst = request.field(1);
                if (!catalyst.isBlank()) json.add("catalyst", catalyst(catalyst));
                return json;
            }
            case ELVEN_TRADE -> {
                JsonObject json = base(info);
                JsonArray ingredients = ingredients(request, 6);
                if (ingredients.isEmpty()) throw new IllegalArgumentException(PlayerText.tr("精灵交易需要至少一个物品输入。"));
                JsonArray outputs = new JsonArray();
                for (int index = 0; index < 6; index++) {
                    HoveredIngredient value = request.output(index);
                    if (value == null) continue;
                    if (value.isTag()) throw new IllegalArgumentException(PlayerText.tr("配方产物必须是具体物品，不能使用物品标签。"));
                    outputs.add(request.item(value));
                }
                if (outputs.isEmpty()) throw new IllegalArgumentException(PlayerText.tr("请至少选择一个物品产物。"));
                json.add("ingredients", ingredients);
                json.add("output", outputs.size() == 1 ? outputs.get(0) : outputs);
                return json;
            }
            case BREW -> {
                JsonObject json = base(info);
                JsonArray ingredients = ingredients(request, 6);
                if (ingredients.isEmpty()) throw new IllegalArgumentException(PlayerText.tr("植物酿造需要至少一个物品输入。"));
                json.addProperty("brew", brewId(request.field(0)));
                json.add("ingredients", ingredients);
                return json;
            }
            case PETAL_APOTHECARY -> {
                JsonObject json = base(info);
                HoveredIngredient output = requireOutput(request, 0, "花瓣炼制需要一个物品产物。");
                HoveredIngredient reagent = requireInput(request, 16, "花瓣炼制需要一个试剂输入（第 17 格）。");
                JsonArray ingredients = ingredients(request, 16);
                json.add("output", request.item(output));
                json.add("reagent", request.ing(reagent));
                json.add("ingredients", ingredients);
                return json;
            }
            case RUNIC_ALTAR, RUNIC_ALTAR_HEAD -> {
                JsonObject json = base(info);
                HoveredIngredient output = requireOutput(request, 0, "符文祭坛需要一个物品产物。");
                JsonArray ingredients = ingredients(request, 16);
                if (ingredients.isEmpty()) throw new IllegalArgumentException(PlayerText.tr("符文祭坛需要至少一个物品输入。"));
                json.add("output", request.item(output));
                json.addProperty("mana", integer(request.field(0), 0, Integer.MAX_VALUE, "魔力消耗需要是不小于 0 的整数。"));
                json.add("ingredients", ingredients);
                return json;
            }
            case TERRA_PLATE -> {
                JsonObject json = base(info);
                HoveredIngredient output = requireOutput(request, 0, "泰拉凝聚板需要一个物品产物。");
                JsonArray ingredients = ingredients(request, 16);
                if (ingredients.isEmpty()) throw new IllegalArgumentException(PlayerText.tr("泰拉凝聚板需要至少一个物品输入。"));
                json.addProperty("mana", integer(request.field(0), 0, Integer.MAX_VALUE, "魔力消耗需要是不小于 0 的整数。"));
                json.add("ingredients", ingredients);
                json.add("result", request.item(output));
                return json;
            }
            case PURE_DAISY -> {
                JsonObject json = base(info);
                json.add("input", stateIngredient(requireInput(request, 0, "白雏菊需要一个方块输入。")));
                HoveredIngredient output = requireStateOutput(request, 0, "白雏菊需要一个方块产物。");
                if (output.isTag()) throw new IllegalArgumentException(PlayerText.tr("白雏菊产物必须是具体方块，不能使用方块标签。"));
                json.add("output", blockState(output));
                int time = integer(request.field(0), 0, Integer.MAX_VALUE, "转化时间需要是不小于 0 的整数。");
                if (time != 150) json.addProperty("time", time);
                return json;
            }
            case COPYING_DAISY -> {
                JsonObject json = base(info);
                json.add("input", stateIngredient(requireInput(request, 0, "白雏菊需要一个方块输入。")));
                HoveredIngredient output = requireStateOutput(request, 0, "白雏菊需要一个方块产物。");
                if (output.isTag()) throw new IllegalArgumentException(PlayerText.tr("白雏菊产物必须是具体方块，不能使用方块标签。"));
                json.addProperty("output", blockId(output));
                int time = integer(request.field(0), 0, Integer.MAX_VALUE, "转化时间需要是不小于 0 的整数。");
                if (time != 150) json.addProperty("time", time);
                return json;
            }
            case ORECHID, ORECHID_IGNEM -> {
                JsonObject json = base(info);
                json.add("input", stateIngredient(requireInput(request, 0, "凝矿兰需要一个方块输入。")));
                json.add("output", stateIngredient(requireStateOutput(request, 0, "凝矿兰需要一个方块产物。")));
                json.addProperty("weight", integer(request.field(0), 1, Integer.MAX_VALUE, "权重需要是不小于 1 的整数。"));
                return json;
            }
            case MARIMORPHOSIS -> {
                JsonObject json = base(info);
                json.add("input", stateIngredient(requireInput(request, 0, "异构花需要一个方块输入。")));
                json.add("output", stateIngredient(requireStateOutput(request, 0, "异构花需要一个方块产物。")));
                int weight = integer(request.field(0), 1, Integer.MAX_VALUE, "权重需要是不小于 1 的整数。");
                int bonus = integer(request.field(1), 0, Integer.MAX_VALUE, "群系加成需要是不小于 0 的整数。");
                if (weight + bonus <= 0) throw new IllegalArgumentException(PlayerText.tr("权重与群系加成之和需要大于 0。"));
                json.addProperty("weight", weight);
                if (bonus != 0) json.addProperty("biome_bonus", bonus);
                json.addProperty("biome_bonus_tag", biomeTag(request.field(2)));
                return json;
            }
            case ELVEN_TRADE_LEXICON -> {
                return base(info);
            }
            default -> throw new IllegalArgumentException("Unknown Botania recipe");
        }
    }

    private static JsonObject base(Info info) {
        JsonObject json = new JsonObject();
        json.addProperty("type", "botania:" + info.path());
        return json;
    }

    private static HoveredIngredient requireInput(NativeRecipeJson.Request request, int index, String message) {
        HoveredIngredient value = request.input(index);
        if (value == null) throw new IllegalArgumentException(PlayerText.tr(message));
        if (value.isFluid()) throw new IllegalArgumentException(PlayerText.tr("此配方类型的输入必须是物品或方块。"));
        return value;
    }

    private static HoveredIngredient requireOutput(NativeRecipeJson.Request request, int index, String message) {
        HoveredIngredient value = request.output(index);
        if (value == null) throw new IllegalArgumentException(PlayerText.tr(message));
        if (value.isFluid()) throw new IllegalArgumentException(PlayerText.tr("此配方类型的产物必须是物品或方块。"));
        if (value.isTag()) throw new IllegalArgumentException(PlayerText.tr("配方产物必须是具体物品，不能使用物品标签。"));
        return value;
    }

    private static HoveredIngredient requireStateOutput(NativeRecipeJson.Request request, int index, String message) {
        HoveredIngredient value = request.output(index);
        if (value == null) throw new IllegalArgumentException(PlayerText.tr(message));
        if (value.isFluid()) throw new IllegalArgumentException(PlayerText.tr("此配方类型的产物必须是方块。"));
        return value;
    }

    private static JsonArray ingredients(NativeRecipeJson.Request request, int slots) {
        JsonArray array = new JsonArray();
        for (int index = 0; index < slots; index++) {
            HoveredIngredient value = request.input(index);
            if (value == null) continue;
            if (value.isFluid()) throw new IllegalArgumentException(PlayerText.tr("此配方类型的输入必须是物品。"));
            array.add(request.ing(value));
        }
        return array;
    }

    private static JsonObject stateIngredient(HoveredIngredient value) {
        JsonObject json = new JsonObject();
        if (value.isTag()) {
            json.addProperty("type", "tag");
            json.addProperty("tag", resourceId(value.itemTag(), "方块标签"));
            return json;
        }
        json.addProperty("type", "block");
        json.addProperty("block", blockId(value));
        return json;
    }

    private static JsonObject blockState(HoveredIngredient value) {
        JsonObject json = new JsonObject();
        json.addProperty("name", blockId(value));
        return json;
    }

    private static String blockId(HoveredIngredient value) {
        if (!(value.itemStack().getItem() instanceof BlockItem blockItem)) {
            throw new IllegalArgumentException(PlayerText.tr("此槽位需要方块物品，例如 minecraft:stone。"));
        }
        return BuiltInRegistries.BLOCK.getKey(blockItem.getBlock()).toString();
    }

    private static JsonObject catalyst(String raw) {
        String text = raw.trim();
        boolean tag = text.startsWith("#");
        String id = resourceId(tag ? text.substring(1) : text, "催化剂");
        JsonObject json = new JsonObject();
        json.addProperty("type", tag ? "tag" : "block");
        json.addProperty(tag ? "tag" : "block", id);
        return json;
    }

    private static String brewId(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) throw new IllegalArgumentException(PlayerText.tr("请填写酿造效果 ID，例如 botania:speed。"));
        if (!value.contains(":")) value = "botania:" + value;
        return resourceId(value, "酿造效果");
    }

    private static String biomeTag(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.startsWith("#")) value = value.substring(1);
        if (value.isEmpty()) throw new IllegalArgumentException(PlayerText.tr("请填写群系标签，例如 botania:marimorphosis_bonus。"));
        return resourceId(value, "群系标签");
    }

    private static String resourceId(String raw, String label) {
        String value = raw == null ? "" : raw.trim();
        if (ResourceLocation.tryParse(value) == null) {
            throw new IllegalArgumentException(PlayerText.tr("%s需要是有效 ID，例如 minecraft:stone。", PlayerText.tr(label)));
        }
        return value;
    }

    private static int integer(String raw, int minimum, int maximum, String message) {
        try {
            int value = Integer.parseInt(raw == null ? "" : raw.trim());
            if (value >= minimum && value <= maximum) return value;
        } catch (NumberFormatException ignored) {
            // Fall through to the shared message.
        }
        throw new IllegalArgumentException(PlayerText.tr(message));
    }

    /** Restores a form draft only when re-generating the identical JSON keeps every value. */
    static RecipeEditorDraft recover(JsonObject json, String id, RegistryAccess registries) {
        try {
            RecipeSnippetGenerator.Type type = AdditionalRecipeCompatibility.typeFor(string(json, "type", ""));
            if (type == null || !supports(type)) return null;
            Info info = info(type);
            Set<String> allowed = allowedKeys(info.kind());
            for (String key : json.keySet()) if (!allowed.contains(key)) return null;

            var ops = registries.createSerializationContext(JsonOps.INSTANCE);
            HoveredIngredient[] inputs = new HoveredIngredient[81];
            HoveredIngredient[] outputs = new HoveredIngredient[32];
            String[] fields = new String[24];
            Arrays.fill(fields, "");
            switch (info.kind()) {
                case MANA_INFUSION -> {
                    HoveredIngredient output = readItem(json.get("output"), ops);
                    HoveredIngredient input = readIngredient(json.get("input"), ops, registries);
                    if (output == null || input == null) return null;
                    outputs[0] = output;
                    inputs[0] = input;
                    if (!json.has("mana") || !json.get("mana").isJsonPrimitive()) return null;
                    fields[0] = json.get("mana").getAsString();
                    if (json.has("group")) fields[2] = json.get("group").getAsString();
                    if (json.has("catalyst")) {
                        String catalyst = readCatalyst(json.get("catalyst"));
                        if (catalyst == null) return null;
                        fields[1] = catalyst;
                    }
                }
                case ELVEN_TRADE -> {
                    int count = readIngredients(json.get("ingredients"), inputs, 0, 6, ops, registries);
                    if (count < 1) return null;
                    JsonElement output = json.get("output");
                    List<JsonElement> values = output != null && output.isJsonArray()
                            ? output.getAsJsonArray().asList() : List.of(output);
                    int index = 0;
                    for (JsonElement value : values) {
                        if (index >= 6) return null;
                        HoveredIngredient ingredient = readItem(value, ops);
                        if (ingredient == null) return null;
                        outputs[index++] = ingredient;
                    }
                }
                case BREW -> {
                    if (!json.has("brew") || !json.get("brew").isJsonPrimitive()) return null;
                    fields[0] = json.get("brew").getAsString();
                    if (readIngredients(json.get("ingredients"), inputs, 0, 6, ops, registries) < 1) return null;
                }
                case PETAL_APOTHECARY -> {
                    if (!json.has("reagent")) return null;
                    HoveredIngredient reagent = readIngredient(json.get("reagent"), ops, registries);
                    HoveredIngredient output = readItem(json.get("output"), ops);
                    if (reagent == null || output == null) return null;
                    if (readIngredients(json.get("ingredients"), inputs, 0, 16, ops, registries) < 0) return null;
                    inputs[16] = reagent;
                    outputs[0] = output;
                }
                case RUNIC_ALTAR, RUNIC_ALTAR_HEAD -> {
                    HoveredIngredient output = readItem(json.get("output"), ops);
                    if (output == null) return null;
                    if (readIngredients(json.get("ingredients"), inputs, 0, 16, ops, registries) < 1) return null;
                    outputs[0] = output;
                    if (!json.has("mana") || !json.get("mana").isJsonPrimitive()) return null;
                    fields[0] = json.get("mana").getAsString();
                }
                case TERRA_PLATE -> {
                    HoveredIngredient output = readItem(json.get("result"), ops);
                    if (output == null) return null;
                    if (readIngredients(json.get("ingredients"), inputs, 0, 16, ops, registries) < 1) return null;
                    outputs[0] = output;
                    if (!json.has("mana") || !json.get("mana").isJsonPrimitive()) return null;
                    fields[0] = json.get("mana").getAsString();
                }
                case PURE_DAISY -> {
                    HoveredIngredient input = readStateIngredient(json.get("input"), registries);
                    HoveredIngredient output = readBlockState(json.get("output"), registries);
                    if (input == null || output == null) return null;
                    inputs[0] = input;
                    outputs[0] = output;
                    fields[0] = json.has("time") ? json.get("time").getAsString() : "150";
                }
                case COPYING_DAISY -> {
                    HoveredIngredient input = readStateIngredient(json.get("input"), registries);
                    if (!json.has("output") || !json.get("output").isJsonPrimitive()
                            || !json.get("output").getAsJsonPrimitive().isString()) return null;
                    HoveredIngredient output = readBlockId(json.get("output").getAsString(), registries);
                    if (input == null || output == null) return null;
                    inputs[0] = input;
                    outputs[0] = output;
                    fields[0] = json.has("time") ? json.get("time").getAsString() : "150";
                }
                case ORECHID, ORECHID_IGNEM -> {
                    HoveredIngredient input = readStateIngredient(json.get("input"), registries);
                    HoveredIngredient output = readStateIngredient(json.get("output"), registries);
                    if (input == null || output == null) return null;
                    inputs[0] = input;
                    outputs[0] = output;
                    if (!json.has("weight") || !json.get("weight").isJsonPrimitive()) return null;
                    fields[0] = json.get("weight").getAsString();
                }
                case MARIMORPHOSIS -> {
                    HoveredIngredient input = readStateIngredient(json.get("input"), registries);
                    HoveredIngredient output = readStateIngredient(json.get("output"), registries);
                    if (input == null || output == null) return null;
                    inputs[0] = input;
                    outputs[0] = output;
                    if (!json.has("weight") || !json.get("weight").isJsonPrimitive()) return null;
                    fields[0] = json.get("weight").getAsString();
                    fields[1] = json.has("biome_bonus") ? json.get("biome_bonus").getAsString() : "0";
                    if (!json.has("biome_bonus_tag") || !json.get("biome_bonus_tag").isJsonPrimitive()) return null;
                    fields[2] = json.get("biome_bonus_tag").getAsString();
                }
                case ELVEN_TRADE_LEXICON -> { }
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

    private static Set<String> allowedKeys(Kind kind) {
        return switch (kind) {
            case MANA_INFUSION -> Set.of("type", "output", "input", "mana", "group", "catalyst");
            case ELVEN_TRADE -> Set.of("type", "output", "ingredients");
            case BREW -> Set.of("type", "brew", "ingredients");
            case PETAL_APOTHECARY -> Set.of("type", "output", "reagent", "ingredients");
            case RUNIC_ALTAR, RUNIC_ALTAR_HEAD -> Set.of("type", "output", "mana", "ingredients");
            case TERRA_PLATE -> Set.of("type", "mana", "ingredients", "result");
            case PURE_DAISY -> Set.of("type", "input", "output", "time");
            case COPYING_DAISY -> Set.of("type", "input", "output", "time");
            case ORECHID, ORECHID_IGNEM -> Set.of("type", "input", "output", "weight");
            case MARIMORPHOSIS -> Set.of("type", "input", "output", "weight", "biome_bonus", "biome_bonus_tag");
            case ELVEN_TRADE_LEXICON -> Set.of("type");
        };
    }

    /** Returns the number of ingredients read, or -1 when an entry cannot be represented. */
    private static int readIngredients(JsonElement element, HoveredIngredient[] target, int firstSlot, int limit,
                                       DynamicOps<JsonElement> ops, RegistryAccess registries) {
        if (element == null || element.isJsonNull()) return 0;
        if (!element.isJsonArray()) return -1;
        int slot = firstSlot;
        for (JsonElement value : element.getAsJsonArray()) {
            if (slot >= firstSlot + limit) return -1;
            HoveredIngredient ingredient = readIngredient(value, ops, registries);
            if (ingredient == null) return -1;
            target[slot++] = ingredient;
        }
        return slot - firstSlot;
    }

    private static HoveredIngredient readIngredient(JsonElement element, DynamicOps<JsonElement> ops,
                                                    RegistryAccess registries) {
        if (element == null || !element.isJsonObject()) return null;
        JsonObject value = element.getAsJsonObject().deepCopy();
        if (value.size() == 1 && value.has("tag")) {
            ResourceLocation tag = ResourceLocation.tryParse(value.get("tag").getAsString());
            if (tag == null) return null;
            ItemStack preview = firstTagStack(tag);
            return preview.isEmpty() ? null : HoveredIngredient.tag(preview, tag.toString());
        }
        if (value.size() == 1 && value.has("item")) {
            ResourceLocation id = ResourceLocation.tryParse(value.get("item").getAsString());
            if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) return null;
            return HoveredIngredient.item(new ItemStack(BuiltInRegistries.ITEM.get(id)));
        }
        ItemStack[] matches = Ingredient.CODEC_NONEMPTY.parse(ops, value).result().map(Ingredient::getItems).orElse(null);
        if (matches == null || matches.length != 1) return null;
        return HoveredIngredient.item(matches[0].copy());
    }

    private static HoveredIngredient readItem(JsonElement element, DynamicOps<JsonElement> ops) {
        if (element == null || !element.isJsonObject()) return null;
        ItemStack stack = ItemStack.CODEC.parse(ops, element).result().orElse(ItemStack.EMPTY);
        return stack.isEmpty() ? null : HoveredIngredient.item(stack);
    }

    private static HoveredIngredient readStateIngredient(JsonElement element, RegistryAccess registries) {
        if (element == null || !element.isJsonObject()) return null;
        JsonObject value = element.getAsJsonObject();
        String stateType = string(value, "type", "");
        if (stateType.equals("tag")) {
            ResourceLocation tag = ResourceLocation.tryParse(string(value, "tag", ""));
            if (tag == null) return null;
            ItemStack preview = firstTagStack(tag);
            return preview.isEmpty() ? null : HoveredIngredient.tag(preview, tag.toString());
        }
        if (stateType.equals("block")) {
            return readBlockId(string(value, "block", ""), registries);
        }
        return null;
    }

    private static HoveredIngredient readBlockState(JsonElement element, RegistryAccess registries) {
        if (element == null || !element.isJsonObject()) return null;
        JsonObject value = element.getAsJsonObject();
        if (!value.has("name") || !value.get("name").isJsonPrimitive()) return null;
        JsonElement properties = value.get("properties");
        if (properties != null && properties.isJsonObject() && !properties.getAsJsonObject().isEmpty()) return null;
        return readBlockId(value.get("name").getAsString(), registries);
    }

    private static HoveredIngredient readBlockId(String id, RegistryAccess registries) {
        ResourceLocation location = ResourceLocation.tryParse(id);
        if (location == null || !BuiltInRegistries.BLOCK.containsKey(location)) return null;
        Block block = BuiltInRegistries.BLOCK.get(location);
        Item item = block.asItem();
        return item == Items.AIR ? null : HoveredIngredient.item(new ItemStack(item));
    }

    private static String readCatalyst(JsonElement element) {
        if (element == null || !element.isJsonObject()) return null;
        JsonObject value = element.getAsJsonObject();
        String stateType = string(value, "type", "");
        if (stateType.equals("tag")) {
            String tag = string(value, "tag", "");
            return tag.isBlank() ? null : "#" + tag;
        }
        if (stateType.equals("block")) {
            String block = string(value, "block", "");
            return block.isBlank() ? null : block;
        }
        return null;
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
