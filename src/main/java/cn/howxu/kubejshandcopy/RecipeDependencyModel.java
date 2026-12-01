package cn.howxu.kubejshandcopy;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiPredicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A read-only material projection; it never rewrites executable recipe JSON. */
public final class RecipeDependencyModel {
    private static final Pattern STACK_COUNT_PREFIX = Pattern.compile("^\\s*(\\d+)\\s*x\\s+(.+?)\\s*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern RESOURCE_ID_IN_JSON = Pattern.compile("(?<![a-z0-9_.-])[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final Map<String, Material> DISPLAY_REPRESENTATIVES = new ConcurrentHashMap<>();
    private static final Set<String> REPRESENTATIVE_METADATA_KEYS = Set.of(
            "type", "count", "amount", "chance", "weight", "probability", "components", "nbt", "strict",
            "min", "max", "properties", "potion_contents", "entity_data", "block_entity_data");

    public enum Kind { ITEM, FLUID, CHEMICAL, UNKNOWN }
    public enum State { RECIPE, RAW, CYCLE, LIMIT, PROBABILISTIC, UNKNOWN }

    public record Material(Kind kind, String id, boolean tag, double amount, double chance,
                           List<Material> alternatives, String constraint) {
        public Material {
            kind = Objects.requireNonNullElse(kind, Kind.UNKNOWN);
            id = Objects.requireNonNullElse(id, "");
            amount = finitePositive(amount, 1);
            chance = Double.isFinite(chance) ? Math.clamp(chance, 0, 1) : 1;
            alternatives = List.copyOf(alternatives == null ? List.of() : alternatives);
            constraint = Objects.requireNonNullElse(constraint, "");
        }

        public Material(Kind kind, String id, boolean tag, double amount, double chance) {
            this(kind, id, tag, amount, chance, List.of(), "");
        }

        public Material(Kind kind, String id, boolean tag, double amount, double chance, String constraint) {
            this(kind, id, tag, amount, chance, List.of(), constraint);
        }

        public String label() {
            if (!alternatives.isEmpty()) return PlayerText.tr("任一：%s", String.join(" / ", alternatives.stream().map(Material::label).toList()));
            return (tag ? "#" : "") + (id.isBlank() ? PlayerText.tr("未知材料") : id);
        }

        public String key() {
            String choices = alternatives.isEmpty() ? "" : alternatives.stream().map(Material::key).sorted()
                    .reduce((a, b) -> a + "|" + b).orElse("");
            return kind + ":" + (tag ? "#" : "") + id + ":" + constraint + ":(" + choices + ")";
        }

        public boolean probabilistic() { return chance < 1 || constraint.startsWith("未建模条件:"); }
        public Material withAmount(double value) { return new Material(kind, id, tag, value, chance, alternatives, constraint); }
    }

    public record Definition(String id, String type, List<Material> inputs, List<Material> outputs, String note,
                             Material displayMaterial) {
        public Definition(String id, String type, List<Material> inputs, List<Material> outputs, String note) {
            this(id, type, inputs, outputs, note, null);
        }

        public Definition {
            id = Objects.requireNonNullElse(id, "");
            type = Objects.requireNonNullElse(type, "unknown:recipe");
            inputs = List.copyOf(inputs == null ? List.of() : inputs);
            outputs = List.copyOf(outputs == null ? List.of() : outputs);
            note = Objects.requireNonNullElse(note, "");
        }
    }

    public record Node(String path, Material material, Definition recipe, long batches, State state,
                       List<String> producerIds, int selectedProducer, List<Node> children) {
        public Node {
            producerIds = List.copyOf(producerIds);
            children = List.copyOf(children);
        }
    }

    private RecipeDependencyModel() { }

    public static Definition fromMaterials(String id, String type, List<Material> inputs, List<Material> outputs) {
        return new Definition(id, type, merge(inputs), merge(outputs), "");
    }

    public static Definition fromJson(String id, String suppliedType, JsonObject json) {
        if (json == null) return new Definition(id, suppliedType, List.of(), List.of(), "没有可读取的配方定义");
        String type = string(json, "type", suppliedType == null ? "unknown:recipe" : suppliedType);
        List<Material> inputs = new ArrayList<>();
        List<Material> outputs = new ArrayList<>();
        List<String> notes = new ArrayList<>();
        try {
            boolean shaped = json.has("pattern") && json.has("key");
            if (shaped) {
                appendPattern(json, "pattern", inputs);
                if (type.equals("eidolon_repraised:worktable")) appendPattern(json, "reagents", inputs);
            }
            if (type.equals("mmcr:machine_recipe")) {
                if (json.get("requirements") instanceof JsonArray requirements) {
                    for (JsonElement requirement : requirements) {
                        if (!requirement.isJsonObject()) continue;
                        JsonObject object = requirement.getAsJsonObject();
                        String requirementType = string(object, "type", "");
                        String io = string(object, "io", "input").toLowerCase(Locale.ROOT);
                        boolean input = io.equals("input");
                        if (!input && !io.equals("output")) continue;
                        Kind hint = requirementType.contains("fluid") ? Kind.FLUID
                                : requirementType.contains("chemical") ? Kind.CHEMICAL
                                : requirementType.equals("minecraft:item") ? Kind.ITEM : Kind.UNKNOWN;
                        if (hint == Kind.UNKNOWN) {
                            notes.add(requirementType.contains("energy") ? (input ? "输入 " : "输出 ") + number(object, "fe_per_tick", 0) + " FE/t" : PlayerText.tr("其他机器条件请看完整 JSON"));
                            continue;
                        }
                        Material value = material(object, hint, input);
                        if (input && object.has("consume_chance")) value = new Material(value.kind(), value.id(),
                                value.tag(), value.amount(), number(object, "consume_chance", 1), value.alternatives(), value.constraint());
                        (input ? inputs : outputs).add(value);
                    }
                }
                if (json.get("outputs") instanceof JsonArray machineOutputs) {
                    for (JsonElement output : machineOutputs) {
                        if (!(output instanceof JsonObject object)) continue;
                        String outputType = string(object, "type", "");
                        Kind hint = outputType.contains("fluid") ? Kind.FLUID
                                : outputType.equals("item") || outputType.endsWith(":item") ? Kind.ITEM : Kind.UNKNOWN;
                        if (hint == Kind.UNKNOWN) { notes.add(PlayerText.tr("其他机器产出请看完整 JSON")); continue; }
                        Material value = material(object, hint, false);
                        if (!outputs.contains(value)) outputs.add(value);
                    }
                }
                String pool = string(json, "recipe_pool", "");
                if (pool.startsWith("mi_add:")) notes.add("mi add · " + MiAddRecipeCompatibility.labelForPool(pool));
                notes.add(PlayerText.tr("耗时 %s 刻", number(json, "tick_time", 0)));
            } else if (DieselRecipeCompatibility.editorType(type) != null) {
                appendIngredients(json.get("ingredients"), inputs);
                if (json.get("results") instanceof JsonArray results) for (JsonElement result : results) {
                    outputs.add(material(result, result.isJsonObject() && result.getAsJsonObject().has("amount")
                            ? Kind.FLUID : Kind.ITEM, false));
                }
                if (json.has("mold")) inputs.add(new Material(Kind.ITEM, "createdieselgenerators:mold", false,
                        1, 0, "条件物品:模具 " + json.get("mold").getAsString()));
                if (json.has("processing_time")) notes.add(PlayerText.tr("耗时 %s 刻", json.get("processing_time").getAsString()));
                if (json.has("heat_requirement")) notes.add(PlayerText.tr("加热条件 %s", json.get("heat_requirement").getAsString()));
            } else if (type.startsWith("ltxi:")) {
                // LTX Industries: LimaCore's sized ingredient/result lists.
                if (json.get("ingredients") instanceof JsonArray ingredients) {
                    for (JsonElement ingredient : ingredients) {
                        inputs.add(withConsumeChance(ingredient, material(ingredient, Kind.ITEM, true)));
                    }
                }
                if (json.get("fluid_ingredients") instanceof JsonArray fluids) {
                    for (JsonElement fluid : fluids) {
                        inputs.add(withConsumeChance(fluid, material(fluid, Kind.FLUID, true)));
                    }
                }
                for (String field : List.of("item_results", "fluid_results")) {
                    if (!(json.get(field) instanceof JsonArray results)) continue;
                    Kind hint = field.equals("fluid_results") ? Kind.FLUID : Kind.ITEM;
                    for (JsonElement result : results) outputs.add(material(result, hint, false));
                }
                if (json.has("result")) outputs.add(material(json.get("result"), Kind.ITEM, false));
                RecipeSnippetGenerator.Type editorType = AdditionalRecipeCompatibility.typeFor(type);
                boolean fabricating = LtxRecipeCompatibility.supports(editorType)
                        && LtxRecipeCompatibility.limits(editorType).fabricating();
                if (json.has("craft_time")) {
                    notes.add(PlayerText.tr("耗时 %s 刻", json.get("craft_time").getAsString()));
                } else if (!fabricating && LtxRecipeCompatibility.supports(editorType)) {
                    notes.add(PlayerText.tr("耗时 %s 刻（默认）", LtxRecipeCompatibility.limits(editorType).defaultTime()));
                }
                if (json.has("energy_required")) notes.add(PlayerText.tr("所需能量 %s FE", json.get("energy_required").getAsString()));
                if (json.has("mode")) notes.add(PlayerText.tr("配方模式 %s", json.get("mode").getAsString()));
                if (json.has("group")) notes.add(PlayerText.tr("分组 %s", json.get("group").getAsString()));
            } else if (type.startsWith("ae2cs:")) {
                // AE2 Crystal Science: flat sized inputs with a single item result.
                for (String field : List.of("input_a", "input_b", "input_c", "input")) {
                    append(json, field, inputs, Kind.ITEM, true);
                }
                append(json, "result", outputs, Kind.ITEM, false);
                if (json.has("energy_cost")) notes.add(PlayerText.tr("能量消耗 %s AE", json.get("energy_cost").getAsString()));
                if (json.has("category")) notes.add(PlayerText.tr("合成分类 %s", json.get("category").getAsString()));
                if (!json.has("input_a") && !json.has("input") && !json.has("result")) {
                    notes.add(PlayerText.tr("固定特殊合成：作用由模组定义"));
                }
            } else if (type.startsWith("botania:")) {
                // Botania Revived: item lists, or StateIngredient block predicates for flowers.
                if (json.get("ingredients") instanceof JsonArray ingredients) {
                    for (JsonElement ingredient : ingredients) inputs.add(material(ingredient, Kind.ITEM, true));
                }
                append(json, "reagent", inputs, Kind.ITEM, true);
                if (json.get("input") instanceof JsonObject input && input.has("type")) {
                    appendBotaniaState(input, inputs);
                } else {
                    append(json, "input", inputs, Kind.ITEM, true);
                }
                if (json.get("output") instanceof JsonObject output && output.has("type")) {
                    appendBotaniaState(output, outputs);
                } else {
                    append(json, "output", outputs, Kind.ITEM, false);
                }
                append(json, "result", outputs, Kind.ITEM, false);
                if (json.has("mana")) notes.add(PlayerText.tr("魔力消耗 %s", json.get("mana").getAsString()));
                if (json.has("time")) notes.add(PlayerText.tr("转化时间 %s 刻", json.get("time").getAsString()));
                if (json.has("weight")) notes.add(PlayerText.tr("权重 %s", json.get("weight").getAsString()));
                if (json.has("biome_bonus_tag")) {
                    notes.add(PlayerText.tr("加成群系 %s%s", json.get("biome_bonus_tag").getAsString(), (json.has("biome_bonus") ? "（+" + json.get("biome_bonus").getAsString() + "）" : "")));
                }
                if (json.has("brew")) notes.add(PlayerText.tr("酿造效果 %s", json.get("brew").getAsString()));
                if (json.has("group")) notes.add(PlayerText.tr("分组 %s", json.get("group").getAsString()));
                if (json.has("catalyst")) notes.add(PlayerText.tr("催化剂 %s", json.get("catalyst")));
                if (type.equals("botania:elven_trade_lexicon")) notes.add(PlayerText.tr("固定特殊合成：精灵交易辞典"));
            } else if (type.startsWith("lychee:")) {
                append(json, "item_in", inputs, Kind.ITEM, true);
                append(json, "item_out", outputs, Kind.ITEM, false);
                for (String field : List.of("block_in", "falling_block")) {
                    List<Material> blocks = new ArrayList<>();
                    append(json, field, blocks, Kind.ITEM, true);
                    for (Material block : blocks) inputs.add(new Material(block.kind(), block.id(), block.tag(),
                            block.amount(), block.chance(), block.alternatives(),
                            combineConstraints("条件物品:世界中的方块", block.constraint())));
                }
                append(json, "fluid_in", inputs, Kind.FLUID, true);
                appendLycheePost(json.get("post"), outputs);
                notes.add(PlayerText.tr("世界交互的方块谓词和后置操作请查看完整 JSON"));
            } else if (type.equals("immersiveengineering:mineral_mix")) {
                append(json, "ores", outputs, Kind.ITEM, false);
                append(json, "spoils", outputs, Kind.ITEM, false);
                notes.add(PlayerText.tr("矿脉权重不是稳定加工产量"));
            } else {
                if (!shaped) appendIngredients(json.get("ingredients"), inputs);
                append(json, "ingredient", inputs, Kind.ITEM, true);
                append(json, "input", inputs, inputHint(type, "input"), true);
                append(json, "inputs", inputs, Kind.ITEM, true);
                for (String field : List.of("item_input", "item_inputs", "itemInput", "itemInputs",
                        "input_item", "input_items", "inputItem", "inputItems")) append(json, field, inputs, Kind.ITEM, true);
                append(json, "main_input", inputs, Kind.ITEM, true);
                append(json, "extra_input", inputs, Kind.ITEM, true);
                append(json, "chemical_input", inputs, Kind.CHEMICAL, true);
                append(json, "gas_input", inputs, Kind.CHEMICAL, true);
                append(json, "infusion_input", inputs, Kind.CHEMICAL, true);
                for (String field : List.of("fluid_input", "fluid_inputs", "fluidInput", "fluidInputs",
                        "input_fluid", "input_fluids", "inputFluid", "inputFluids")) append(json, field, inputs, Kind.FLUID, true);
                append(json, "left_input", inputs, inputHint(type, "left_input"), true);
                append(json, "right_input", inputs, inputHint(type, "right_input"), true);
                for (String field : List.of("input0", "input1", "input2", "input_0", "input_1", "input_2")) {
                    append(json, field, inputs, inputHint(type, field), true);
                }
                for (String field : List.of("base", "addition", "template", "additives", "seed", "reagent", "pedestal_items", "ammo")) {
                    append(json, field, inputs, Kind.ITEM, true);
                }
                for (String field : List.of("soil", "mold", "catalyst", "focus_items", "invariant_items")) {
                    List<Material> conditions = new ArrayList<>();
                    append(json, field, conditions, Kind.ITEM, true);
                    for (Material condition : conditions) inputs.add(new Material(condition.kind(), condition.id(), condition.tag(),
                            condition.amount(), condition.chance(), condition.alternatives(), "条件物品:" + condition.constraint()));
                }
                if (type.equals("eidolon_repraised:crucible") && json.get("steps") instanceof JsonArray steps) {
                    for (JsonElement step : steps) if (step.isJsonObject()) append(step.getAsJsonObject(), "items", inputs, Kind.ITEM, true);
                }
                if (type.equals("eidolon_repraised:athame_foraging")) append(json, "block", inputs, Kind.ITEM, true);

                boolean nonItemRitual = type.startsWith("eidolon_repraised:ritual_brazier")
                        && !type.equals("eidolon_repraised:ritual_brazier_crafting");
                if (!nonItemRitual) {
                    for (String field : List.of("result", "results", "output", "outputs")) {
                        append(json, field, outputs, outputHint(type, field, json.get(field)), false);
                    }
                } else notes.add(PlayerText.tr("此仪式没有固定物品产出"));
                for (String field : List.of("item_output", "item_outputs", "itemOutput", "itemOutputs",
                        "output_item", "output_items", "outputItem", "outputItems", "main_output", "secondary_outputs", "secondaries",
                        "stripped", "stripping_secondaries", "strippingSecondaries", "secondaryOutputs", "slag")) {
                    append(json, field, outputs, Kind.ITEM, false);
                }
                if (json.has("secondary_output")) {
                    Material secondary = material(json.get("secondary_output"), Kind.ITEM, false);
                    outputs.add(new Material(secondary.kind(), secondary.id(), secondary.tag(), secondary.amount(),
                            number(json, "secondary_chance", secondary.chance()), secondary.alternatives(), secondary.constraint()));
                }
                for (String field : List.of("chemical_output", "left_output", "right_output", "left_chemical_output", "right_chemical_output")) append(json, field, outputs, Kind.CHEMICAL, false);
                for (String field : List.of("fluid_output", "fluid_outputs", "fluidOutput", "fluidOutputs",
                        "output_fluid", "output_fluids", "outputFluid", "outputFluids")) append(json, field, outputs, Kind.FLUID, false);

                if (type.equals("immersiveengineering:fermenter") || type.equals("immersiveengineering:squeezer")) {
                    append(json, "fluid", outputs, Kind.FLUID, false);
                } else if (type.equals("immersiveengineering:bottling_machine") || type.equals("immersiveengineering:cloche")
                        || type.equals("immersiveengineering:mixer")) append(json, "fluid", inputs, Kind.FLUID, true);
                if (type.equals("immersiveengineering:coke_oven") && json.has("creosote")) {
                    outputs.add(new Material(Kind.FLUID, "immersiveengineering:creosote", false, number(json, "creosote", 1), 1));
                }
                if (type.equals("immersiveengineering:generator_fuel")) {
                    append(json, "fluidList", inputs, Kind.FLUID, true);
                    if (json.has("fluidTag")) inputs.add(new Material(Kind.FLUID, json.get("fluidTag").getAsString(), true, 1, 1));
                    notes.add(PlayerText.tr("燃料类别不产出物品"));
                }
                if (type.equals("create:sequenced_assembly")) appendSequence(json, inputs, outputs, notes);
                if (type.equals("ae2:crafting_unit_transform")) {
                    append(json, "upgrade_item", inputs, Kind.ITEM, true);
                    append(json, "upgraded_block", outputs, Kind.ITEM, false);
                }
                if (type.equals("ae2:storage_cell_upgrade")) {
                    append(json, "input_cell", inputs, Kind.ITEM, true); append(json, "input_component", inputs, Kind.ITEM, true);
                    append(json, "result_cell", outputs, Kind.ITEM, false); append(json, "result_component", outputs, Kind.ITEM, false);
                }
                if (type.equals("ae2:storage_cell_disassembly")) {
                    append(json, "cell", inputs, Kind.ITEM, true); append(json, "cell_disassembly_items", outputs, Kind.ITEM, false);
                }
                if (type.equals("immersiveengineering:thermoelectric_source")) {
                    append(json, "singleBlock", inputs, Kind.ITEM, true); notes.add(PlayerText.tr("热电源属性，不产生物品"));
                }
            }
        } catch (RuntimeException exception) {
            notes.add(PlayerText.tr("部分结构无法投影，请查看完整 JSON"));
        }
        if (inputs.stream().anyMatch(m -> m.kind() == Kind.UNKNOWN) || outputs.stream().anyMatch(m -> m.kind() == Kind.UNKNOWN)) {
            notes.add(PlayerText.tr("复杂或未知的材料谓词保留为条件节点"));
        }
        Material displayMaterial = null;
        if (outputs.isEmpty()) {
            notes.add(PlayerText.tr("未提取到固定物品或流体产出"));
            if (inputs.stream().noneMatch(material -> material.kind() != Kind.UNKNOWN)) {
                Material sample = findNestedRepresentative(json, Kind.UNKNOWN, 1, 1, 0);
                if (sample.kind() != Kind.UNKNOWN && isResolvableRepresentative(sample)) displayMaterial = sample;
            }
        }
        String displayType = type.equals("mmcr:machine_recipe")
                && string(json, "recipe_pool", "").startsWith("mi_add:") ? string(json, "recipe_pool", type) : type;
        return new Definition(id, displayType, merge(inputs), merge(outputs), String.join("；", notes), displayMaterial);
    }

    private static void appendPattern(JsonObject json, String field, List<Material> target) {
        if (!(json.get(field) instanceof JsonArray rows) || !(json.get("key") instanceof JsonObject keys)) return;
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (JsonElement row : rows) if (row.isJsonPrimitive()) {
            String text = row.getAsString();
            for (int index = 0; index < text.length(); index++) {
                String symbol = text.substring(index, index + 1);
                if (!symbol.equals(" ")) counts.merge(symbol, 1, Integer::sum);
            }
        }
        for (var count : counts.entrySet()) {
            if (!keys.has(count.getKey())) continue;
            Material value = material(keys.get(count.getKey()), Kind.ITEM, true);
            target.add(value.withAmount(multiply(value.amount(), count.getValue())));
        }
    }

    private static void appendSequence(JsonObject json, List<Material> inputs, List<Material> outputs, List<String> notes) {
        double loops = Math.max(1, number(json, "loops", 1));
        if (json.get("sequence") instanceof JsonArray sequence) {
            for (JsonElement rawStep : sequence) {
                if (!rawStep.isJsonObject()) continue;
                JsonObject step = rawStep.getAsJsonObject();
                String stepType = string(step, "type", "");
                if (!List.of("create:deploying", "create:filling", "create:pressing", "create:cutting").contains(stepType)) {
                    notes.add(PlayerText.tr("未知组装步骤材料请查看 JSON"));
                    continue;
                }
                if (!(step.get("ingredients") instanceof JsonArray ingredients)) continue;
                boolean keepHeld = step.has("keep_held_item") && step.get("keep_held_item").getAsBoolean();
                for (int index = 1; index < ingredients.size(); index++) {
                    Material value = material(ingredients.get(index), Kind.ITEM, true);
                    inputs.add(new Material(value.kind(), value.id(), value.tag(),
                            multiply(value.amount(), keepHeld ? 1 : loops), value.chance(), value.alternatives(),
                            keepHeld ? "条件物品:" + value.constraint() : value.constraint()));
                }
            }
        }
        if (json.get("results") instanceof JsonArray results && !results.isEmpty()) {
            double weight = 0;
            for (JsonElement result : results) weight += result.isJsonObject() ? Math.max(0, number(result.getAsJsonObject(), "chance", 1)) : 1;
            if (weight > 0) {
                outputs.clear();
                for (JsonElement result : results) {
                    Material material = material(result, Kind.ITEM, false);
                    double ownWeight = result.isJsonObject() ? Math.max(0, number(result.getAsJsonObject(), "chance", 1)) : 1;
                    outputs.add(new Material(material.kind(), material.id(), material.tag(), material.amount(), ownWeight / weight,
                            material.alternatives(), material.constraint()));
                }
            }
        }
        notes.add(PlayerText.tr("步骤额外材料按 %s 轮计算；中间件不重复消耗；最终产物按权重归一化", (long) loops));
    }

    private static void appendIngredients(JsonElement value, List<Material> target) {
        if (value == null || value.isJsonNull()) return;
        if (value.isJsonArray()) {
            for (JsonElement element : value.getAsJsonArray()) target.add(material(element, Kind.ITEM, true));
        } else if (value.isJsonObject()) {
            JsonObject object = value.getAsJsonObject();
            if (isMaterial(object)) target.add(material(object, Kind.ITEM, true));
            else for (JsonElement slot : object.asMap().values()) target.add(material(slot, Kind.ITEM, true));
        } else target.add(material(value, Kind.ITEM, true));
    }

    /** LTX input catalyzers consume less often than once; keep that as the material's probability. */
    private static Material withConsumeChance(JsonElement element, Material material) {        if (element == null || !element.isJsonObject()) return material;
        double consume = number(element.getAsJsonObject(), "consume_chance", 1);
        if (consume >= 1) return material;
        return new Material(material.kind(), material.id(), material.tag(), material.amount(), consume,
                material.alternatives(), combineConstraints(material.constraint(),
                consume <= 0 ? PlayerText.tr("输入不消耗") : PlayerText.tr("输入消耗概率 %s%", Math.round(consume * 100))));
    }

    /** Botania's StateIngredient wrapper: a block or block-tag predicate. */
    private static void appendBotaniaState(JsonObject ingredient, List<Material> target) {
        String stateType = string(ingredient, "type", "");
        if (stateType.equals("tag") && ingredient.has("tag")) {
            target.add(new Material(Kind.ITEM, ingredient.get("tag").getAsString(), true, 1, 1));
        } else if (stateType.equals("block") && ingredient.has("block")) {
            target.add(new Material(Kind.ITEM, ingredient.get("block").getAsString(), false, 1, 1));
        } else if (ingredient.has("name")) {
            target.add(new Material(Kind.ITEM, ingredient.get("name").getAsString(), false, 1, 1));
        }
    }

    private static void append(JsonObject object, String field, List<Material> target, Kind hint, boolean input) {
        JsonElement value = object.get(field);
        if (value == null || value.isJsonNull()) return;
        if (value.isJsonArray()) {
            for (JsonElement element : value.getAsJsonArray()) if (!absent(element) && (input || !zeroChance(element)))
                target.add(material(element, hint, input));
        } else if (!absent(value) && (input || !zeroChance(value))) target.add(material(value, hint, input));
    }

    private static boolean zeroChance(JsonElement element) {
        return element.isJsonObject() && number(element.getAsJsonObject(), "chance",
                number(element.getAsJsonObject(), "probability", 1)) <= 0;
    }

    private static Material material(JsonElement element, Kind hint, boolean input) {
        if (element == null || element.isJsonNull()) return unknown("空材料", "");
        if (element.isJsonPrimitive()) {
            if (!element.getAsJsonPrimitive().isString()) return unknown("未知数值", canonical(element));
            String value = element.getAsString();
            Material stack = parseStackString(value, hint, 1, 1, "", false);
            return stack != null ? stack : representative(element, hint, 1, 1, "复杂材料代表:");
        }
        if (element.isJsonArray()) {
            List<Material> choices = new ArrayList<>();
            for (JsonElement child : element.getAsJsonArray()) choices.add(material(child, hint, input));
            return alternatives(choices, 1, 1, "");
        }
        JsonObject object = element.getAsJsonObject();
        double amount = number(object, "count", number(object, "amount", 1));
        double chance = number(object, "chance", number(object, "probability", 1));
        String type = string(object, "type", "");
        Kind kind = object.has("fluid") || type.contains("fluid") ? Kind.FLUID
                : object.has("chemical") || object.has("gas") ? Kind.CHEMICAL
                : object.has("item") || object.has("items") ? Kind.ITEM
                : hint;
        if (object.has("amount") && (type.equals("neoforge:tag") || type.equals("neoforge:single"))) kind = Kind.FLUID;
        if (type.equals("neoforge:intersection") || type.equals("neoforge:difference")) {
            Material sample = representative(object, kind, amount, chance, "复合谓词代表:");
            return sample.kind() == Kind.UNKNOWN ? unknown("复合谓词", canonical(object)) : sample;
        }
        if (type.equals("neoforge:compound") && object.has("children")) {
            Material result = material(object.get("children"), kind, input);
            return new Material(result.kind(), result.id(), result.tag(), amount, chance, result.alternatives(),
                    combineConstraints(result.constraint(), "复杂材料代表:" + canonical(object)));
        }
        String constraint = constraints(object);
        for (String wrapped : List.of("ingredient", "base_ingredient", "baseIngredient", "stack", "output", "result")) {
            if (object.has(wrapped)) {
                Material child = material(object.get(wrapped), kind, input);
                return new Material(child.kind(), child.id(), child.tag(), multiply(child.amount(), amount),
                        child.chance() * chance, child.alternatives(), combineConstraints(child.constraint(), constraint));
            }
        }
        for (String wrapped : List.of("item", "fluid", "chemical", "gas")) {
            if (object.get(wrapped) instanceof JsonObject nested) {
                Material child = material(nested, kind, input);
                return new Material(child.kind(), child.id(), child.tag(), multiply(child.amount(), amount),
                        child.chance() * chance, child.alternatives(), combineConstraints(child.constraint(), constraint));
            }
        }
        if (object.has("items")) {
            Material items = material(object.get("items"), Kind.ITEM, input);
            return new Material(items.kind(), items.id(), items.tag(), amount, chance, items.alternatives(),
                    combineConstraints(items.constraint(), constraint));
        }
        for (String key : List.of("item", "fluid", "fluid_tag", "chemical", "gas", "id", "tag")) {
            if (object.has(key) && object.get(key).isJsonPrimitive() && object.get(key).getAsJsonPrimitive().isString()) {
                String id = object.get(key).getAsString();
                Material stack = parseStackString(id, kind, amount, chance, constraint, key.equals("tag") || key.equals("fluid_tag"));
                if (stack != null) return stack;
            }
        }
        if (object.get("tag") instanceof JsonObject nestedTag) {
            String id = string(nestedTag, "id", string(nestedTag, "value", ""));
            if (validId(id)) return new Material(resolveRegisteredKind(kind, id, true), id, true, amount, chance, constraint);
        }
        Material sample = representative(object, kind, amount, chance, "复杂材料代表:");
        return sample.kind() == Kind.UNKNOWN ? unknown(type.isBlank() ? "复杂材料" : type, canonical(object)) : sample;
    }

    private static Material representative(JsonElement element, Kind hint, double amount, double chance, String marker) {
        if (element == null || element.isJsonNull()) return unknown("未知材料", "");
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            Material parsed = parseStackString(element.getAsString(), hint, amount, chance, "", false);
            return parsed == null ? unknown("未知材料", canonical(element))
                    : new Material(parsed.kind(), parsed.id(), parsed.tag(), parsed.amount(), parsed.chance(),
                    parsed.alternatives(), combineConstraints(parsed.constraint(), marker + canonical(element)));
        }
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) {
                Material parsed = representative(child, hint, amount, chance, marker);
                if (parsed.kind() != Kind.UNKNOWN) return parsed;
            }
            return unknown("未知材料", canonical(element));
        }
        JsonObject object = element.getAsJsonObject();
        double nestedAmount = multiply(amount, number(object, "count", number(object, "amount", 1)));
        double nestedChance = chance * number(object, "chance", 1);
        String type = string(object, "type", "");
        Kind nestedHint = object.has("fluid") || type.contains("fluid") ? Kind.FLUID
                : object.has("chemical") || object.has("gas") ? Kind.CHEMICAL
                : hint;
        List<String> keys = type.equals("neoforge:difference")
                ? List.of("base", "base_ingredient", "ingredient", "item", "stack", "id")
                : List.of("item", "base", "base_ingredient", "ingredient", "stack", "children",
                "ingredients", "items", "output", "id", "fluid", "chemical", "gas");
        for (String key : keys) {
            JsonElement child = object.get(key);
            if (child == null || child.isJsonNull()) continue;
            Material parsed = representative(child, nestedHint, nestedAmount, nestedChance, marker);
            if (parsed.kind() != Kind.UNKNOWN) {
                return new Material(parsed.kind(), parsed.id(), parsed.tag(), parsed.amount(), parsed.chance(),
                        parsed.alternatives(), combineConstraints(parsed.constraint(), marker + canonical(element)));
            }
        }
        Material nested = findNestedRepresentative(object, nestedHint, nestedAmount, nestedChance, 0);
        if (nested.kind() != Kind.UNKNOWN) {
            return new Material(nested.kind(), nested.id(), nested.tag(), nested.amount(), nested.chance(),
                    nested.alternatives(), combineConstraints(nested.constraint(), marker + canonical(element)));
        }
        return unknown("未知材料", canonical(element));
    }

    /** Finds a concrete resource ID in an unfamiliar modded predicate/ingredient wrapper. */
    private static Material findNestedRepresentative(JsonElement element, Kind hint, double amount,
                                                     double chance, int depth) {
        if (element == null || element.isJsonNull() || depth > 64) return unknown("未知材料", canonical(element));
        if (element.isJsonPrimitive()) {
            if (!element.getAsJsonPrimitive().isString()) return unknown("未知材料", canonical(element));
            Material parsed = parseStackString(element.getAsString(), hint, amount, chance, "", false);
            if (parsed != null && !isResolvableRepresentative(parsed) && hint != Kind.UNKNOWN) {
                parsed = parseStackString(element.getAsString(), Kind.UNKNOWN, amount, chance, "", false);
            }
            return parsed == null || !isResolvableRepresentative(parsed)
                    ? unknown("未知材料", canonical(element)) : parsed;
        }
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) {
                Material parsed = findNestedRepresentative(child, hint, amount, chance, depth + 1);
                if (parsed.kind() != Kind.UNKNOWN) return parsed;
            }
            return unknown("未知材料", canonical(element));
        }

        JsonObject object = element.getAsJsonObject();
        double nestedAmount = multiply(amount, number(object, "count", number(object, "amount", 1)));
        double nestedChance = chance * number(object, "chance", 1);
        String type = string(object, "type", "");
        Kind nestedHint = object.has("fluid") || type.contains("fluid") ? Kind.FLUID
                : object.has("chemical") || object.has("gas") ? Kind.CHEMICAL
                : object.has("item") || object.has("items") ? Kind.ITEM : hint;
        for (var entry : object.entrySet()) {
            String key = entry.getKey().toLowerCase(Locale.ROOT);
            if (REPRESENTATIVE_METADATA_KEYS.contains(key) || key.endsWith("_type")) continue;
            if (key.equals("tag")) {
                JsonElement rawTag = entry.getValue();
                String tagId = rawTag.isJsonPrimitive() && rawTag.getAsJsonPrimitive().isString()
                        ? rawTag.getAsString()
                        : rawTag.isJsonObject() ? string(rawTag.getAsJsonObject(), "id",
                        string(rawTag.getAsJsonObject(), "value", "")) : "";
                Material tagMaterial = parseStackString(tagId, nestedHint, nestedAmount, nestedChance, "", true);
                if (tagMaterial != null && tagMaterial.kind() != Kind.UNKNOWN
                        && isResolvableRepresentative(tagMaterial)) return tagMaterial;
                continue;
            }
            Material parsed = findNestedRepresentative(entry.getValue(), nestedHint, nestedAmount,
                    nestedChance, depth + 1);
            if (parsed.kind() != Kind.UNKNOWN) {
                if (key.equals("tag") && !parsed.tag()) {
                    parsed = new Material(parsed.kind(), parsed.id(), true, parsed.amount(), parsed.chance(),
                            parsed.alternatives(), parsed.constraint());
                }
                return parsed;
            }
        }
        // A few modded codecs encode the ingredient ID as an object key instead of a value.
        for (String rawKey : object.keySet()) {
            Material parsed = parseStackString(rawKey, nestedHint, nestedAmount, nestedChance, "", false);
            if (parsed != null && isResolvableRepresentative(parsed)) return parsed;
        }
        return unknown("未知材料", canonical(element));
    }

    private static boolean isResolvableRepresentative(Material material) {
        ResourceLocation id = ResourceLocation.tryParse(material.id());
        if (id == null) return false;
        if (id.toString().equals("minecraft:air") || id.toString().equals("minecraft:empty")) return false;
        return switch (material.kind()) {
            case ITEM -> material.tag() ? BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM, id))
                    .map(values -> values.size() > 0).orElse(false) : BuiltInRegistries.ITEM.containsKey(id);
            case FLUID -> material.tag() ? BuiltInRegistries.FLUID.getTag(TagKey.create(Registries.FLUID, id))
                    .map(values -> values.size() > 0).orElse(false) : BuiltInRegistries.FLUID.containsKey(id);
            case CHEMICAL -> true;
            case UNKNOWN -> BuiltInRegistries.ITEM.containsKey(id) || BuiltInRegistries.FLUID.containsKey(id);
        };
    }

    private static void appendLycheePost(JsonElement value, List<Material> outputs) {
        if (value == null || value.isJsonNull()) return;
        if (value.isJsonArray()) {
            for (JsonElement child : value.getAsJsonArray()) appendLycheePost(child, outputs);
            return;
        }
        if (!value.isJsonObject()) return;
        JsonObject object = value.getAsJsonObject();
        String actionType = string(object, "type", "");
        if (actionType.endsWith("drop_item") || actionType.equals("drop_item")) {
            Material result = material(object, Kind.ITEM, false);
            if (object.has("contextual")) {
                double probability = contextualChance(object.get("contextual"));
                result = new Material(result.kind(), result.id(), result.tag(), result.amount(),
                        probability >= 0 ? probability : result.chance(), result.alternatives(),
                        probability >= 0 ? result.constraint() : combineConstraints(result.constraint(),
                                "未建模条件:" + canonical(object.get("contextual"))));
            }
            outputs.add(result);
            return;
        }
        for (String key : List.of("post", "actions", "children")) {
            if (object.has(key)) appendLycheePost(object.get(key), outputs);
        }
    }

    private static Material alternatives(List<Material> choices, double amount, double chance, String constraint) {
        if (choices.isEmpty()) return unknown("空材料选项", constraint);
        if (choices.size() == 1) {
            Material only = choices.getFirst();
            return new Material(only.kind(), only.id(), only.tag(), multiply(only.amount(), amount),
                    only.chance() * chance, only.alternatives(), combineConstraints(only.constraint(), constraint));
        }
        Material first = choices.getFirst();
        Kind kind = choices.stream().allMatch(value -> value.kind() == first.kind()) ? first.kind() : Kind.UNKNOWN;
        return new Material(kind, first.id(), first.tag(), amount, chance, choices, constraint);
    }

    private static Material parseStackString(String value, Kind kind, double amount, double chance,
                                             String constraint, boolean forceTag) {
        Matcher matcher = STACK_COUNT_PREFIX.matcher(value);
        if (matcher.matches()) {
            try {
                int count = Integer.parseInt(matcher.group(1));
                if (count < 1) return null;
                amount = multiply(amount, count);
                value = matcher.group(2);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        int componentStart = value.indexOf('[');
        if (componentStart > 0 && value.endsWith("]")) {
            constraint = combineConstraints(constraint, "物品组件:" + value.substring(componentStart));
            value = value.substring(0, componentStart);
        }
        boolean tag = forceTag || value.startsWith("#");
        String id = value.startsWith("#") ? value.substring(1) : value;
        if (!validId(id)) return null;
        return new Material(resolveRegisteredKind(kind, id, tag), id, tag, amount, chance, constraint);
    }

    /** Resolve generic KubeJS/modded ingredient wrappers against the active 1.21.1 registries. */
    private static Kind resolveRegisteredKind(Kind hint, String id, boolean tag) {
        if (hint != null && hint != Kind.UNKNOWN) return hint;
        ResourceLocation key = ResourceLocation.tryParse(id);
        if (key == null) return Kind.UNKNOWN;
        try {
            if (tag) {
                if (BuiltInRegistries.ITEM.getTag(net.minecraft.tags.TagKey.create(
                        net.minecraft.core.registries.Registries.ITEM, key)).isPresent()) return Kind.ITEM;
                if (BuiltInRegistries.FLUID.getTag(net.minecraft.tags.TagKey.create(
                        net.minecraft.core.registries.Registries.FLUID, key)).isPresent()) return Kind.FLUID;
            } else {
                if (BuiltInRegistries.ITEM.containsKey(key)) return Kind.ITEM;
                if (BuiltInRegistries.FLUID.containsKey(key)) return Kind.FLUID;
            }
        } catch (RuntimeException ignored) {
            // Registries may not have completed tag binding while a recipe snapshot is being built.
        }
        return Kind.UNKNOWN;
    }

    private static boolean isMaterial(JsonObject object) {
        return object.has("item") || object.has("items") || object.has("tag") || object.has("id")
                || object.has("fluid") || object.has("chemical") || object.has("ingredient") || object.has("type");
    }

    private static String constraints(JsonObject object) {
        JsonObject selected = new JsonObject();
        for (String key : List.of("components", "nbt", "strict", "predicate", "predicates")) {
            if (object.has(key)) selected.add(key, object.get(key).deepCopy());
        }
        return selected.isEmpty() ? "" : canonical(selected);
    }

    private static String combineConstraints(String first, String second) {
        if (first.isBlank()) return second;
        if (second.isBlank() || first.equals(second)) return first;
        return first + " & " + second;
    }

    private static double contextualChance(JsonElement element) {
        List<JsonElement> conditions = element.isJsonArray() ? element.getAsJsonArray().asList() : List.of(element);
        double chance = 1;
        for (JsonElement condition : conditions) {
            if (!condition.isJsonObject()) return -1;
            JsonObject object = condition.getAsJsonObject();
            String type = string(object, "type", "");
            if (!type.equals("chance") && !type.equals("lychee:chance")) return -1;
            chance *= number(object, "chance", 1);
        }
        return Math.clamp(chance, 0, 1);
    }

    private static Kind inputHint(String type, String field) {
        if (type.equals("immersiveengineering:refinery") && (field.startsWith("input"))) return Kind.FLUID;
        if (type.startsWith("mekanism:") && (field.equals("left_input") || field.equals("right_input"))) return Kind.CHEMICAL;
        return Kind.ITEM;
    }

    private static Kind outputHint(String type, String field, JsonElement value) {
        if (type.equals("immersiveengineering:mixer") || type.equals("immersiveengineering:refinery")) return Kind.FLUID;
        if (type.startsWith("mekanism:")) {
            if (type.equals("mekanism:evaporating")) return Kind.FLUID;
            if (value != null && value.isJsonObject() && value.getAsJsonObject().has("amount")
                    && !value.getAsJsonObject().has("count")) return Kind.CHEMICAL;
        }
        return Kind.ITEM;
    }

    private static List<Material> merge(List<Material> values) {
        Map<String, Material> combined = new LinkedHashMap<>();
        List<Material> chanceOutputs = new ArrayList<>();
        for (Material value : values) {
            if (value.probabilistic()) { chanceOutputs.add(value); continue; }
            combined.merge(value.key(), value, (a, b) -> a.withAmount(add(a.amount(), b.amount())));
        }
        List<Material> result = new ArrayList<>(combined.values());
        result.addAll(chanceOutputs);
        return List.copyOf(result);
    }

    public static boolean matches(Material need, Material output) {
        return compatible(need, output, (a, b) -> a.tag() == b.tag() && a.id().equals(b.id()));
    }

    /** Translate internal constraint tokens for display only; matching still uses the raw string. */
    public static String displayConstraint(String constraint) {
        if (constraint == null || constraint.isBlank()) return "";
        String text = constraint;
        String[][] tokens = {
                {"无固定产出代表:", PlayerText.tr("无固定产出代表:")},
                {"复合谓词代表:", PlayerText.tr("复合谓词代表:")},
                {"复杂材料代表:", PlayerText.tr("复杂材料代表:")},
                {"配方材料未识别:", PlayerText.tr("配方材料未识别:")},
                {"未建模条件:", PlayerText.tr("未建模条件:")},
                {"条件物品:", PlayerText.tr("条件物品:")},
                {"物品组件:", PlayerText.tr("物品组件:")},
                {"从配方材料提取的示意图标，不代表实际产物。", PlayerText.tr("从配方材料提取的示意图标，不代表实际产物。")},
                {"按配方 ID 找到同 ID 物品；仅作图标，不代表配方产物。", PlayerText.tr("按配方 ID 找到同 ID 物品；仅作图标，不代表配方产物。")},
                {"按配方 ID 找到同 ID 流体；仅作图标，不代表配方产物。", PlayerText.tr("按配方 ID 找到同 ID 流体；仅作图标，不代表配方产物。")},
                {"尚未提取到具体材料，请查看此配方的完整定义。", PlayerText.tr("尚未提取到具体材料，请查看此配方的完整定义。")}
        };
        for (String[] token : tokens) {
            int at = 0;
            while ((at = text.indexOf(token[0], at)) >= 0) {
                text = text.substring(0, at) + token[1] + text.substring(at + token[0].length());
                at += token[1].length();
            }
        }
        return text;
    }

    /** Returns a registered item/fluid icon for display without changing recipe matching semantics. */
    public static Material displayRepresentative(Material material) {
        if (material == null) return null;
        Material cached = DISPLAY_REPRESENTATIVES.get(material.key());
        if (cached != null) return cached;
        Material result = resolveDisplayRepresentative(material);
        DISPLAY_REPRESENTATIVES.putIfAbsent(material.key(), result);
        return result;
    }

    private static Material resolveDisplayRepresentative(Material material) {
        if (!material.alternatives().isEmpty()) {
            for (Material choice : material.alternatives()) {
                Material candidate = displayRepresentative(choice);
                if (candidate != null && candidate.kind() != Kind.UNKNOWN) return candidate;
            }
        }
        if (material.kind() != Kind.UNKNOWN && !material.id().isBlank()) return material;

        Matcher ids = RESOURCE_ID_IN_JSON.matcher(material.constraint());
        while (ids.find()) {
            Material candidate = parseStackString(ids.group(), Kind.UNKNOWN, material.amount(), material.chance(),
                    "", false);
            if (candidate != null && candidate.kind() != Kind.UNKNOWN && isResolvableRepresentative(candidate)) {
                return new Material(candidate.kind(), candidate.id(), candidate.tag(), material.amount(),
                        material.chance(), candidate.alternatives(), combineConstraints(candidate.constraint(),
                        "复杂材料代表:" + material.constraint()));
            }
        }
        Material candidate = parseStackString(material.id(), Kind.UNKNOWN, material.amount(), material.chance(),
                "", false);
        if (candidate != null && candidate.kind() != Kind.UNKNOWN && isResolvableRepresentative(candidate)) {
            return new Material(candidate.kind(), candidate.id(), candidate.tag(), material.amount(),
                    material.chance(), candidate.alternatives(), combineConstraints(candidate.constraint(),
                    "复杂材料代表:" + material.constraint()));
        }
        return material;
    }

    private static boolean compatible(Material need, Material output, BiPredicate<Material, Material> matcher) {
        if (!need.alternatives().isEmpty()) {
            return need.alternatives().stream().anyMatch(choice -> compatible(choice, output, matcher));
        }
        if (!output.alternatives().isEmpty()) {
            return output.alternatives().stream().allMatch(choice -> compatible(need, choice, matcher));
        }
        if (need.kind() == Kind.UNKNOWN || need.kind() != output.kind()) return false;
        String required = need.constraint();
        if (!required.isBlank() && !required.equals(output.constraint())) return false;
        if (output.tag() && !need.tag()) return false;
        return matcher.test(need, output);
    }

    public static Node buildTree(Definition root, List<Definition> definitions, Map<String, String> choices) {
        return buildTree(root, definitions, choices, RecipeDependencyModel::matches, 10, 256);
    }

    public static Node buildTree(Definition root, List<Definition> definitions, Map<String, String> choices,
                                 BiPredicate<Material, Material> matcher, int maxDepth, int maxNodes) {
        Objects.requireNonNull(root);
        Map<String, Definition> unique = new LinkedHashMap<>();
        for (Definition definition : definitions) if (definition != null) unique.put(definition.id(), definition);
        List<Definition> ordered = unique.values().stream().sorted(Comparator.comparing(Definition::id)).toList();
        return buildTree(root, new ProducerIndex(ordered), choices, matcher, maxDepth, maxNodes);
    }

    static ProducerIndex index(List<Definition> definitions) {
        Map<String, Definition> unique = new LinkedHashMap<>();
        for (Definition definition : definitions) if (definition != null) unique.put(definition.id(), definition);
        List<Definition> ordered = unique.values().stream().sorted(Comparator.comparing(Definition::id)).toList();
        return new ProducerIndex(ordered);
    }

    static Node buildTree(Definition root, ProducerIndex index, Map<String, String> choices,
                         BiPredicate<Material, Material> matcher, int maxDepth, int maxNodes) {
        Objects.requireNonNull(root);
        Build build = new Build(index, choices == null ? Map.of() : choices, matcher,
                Math.max(0, maxDepth), Math.max(1, maxNodes));
        boolean inferredProduct = root.outputs().isEmpty();
        Material product = inferredProduct ? rootRepresentative(root) : root.outputs().getFirst();
        build.remaining--;
        Set<String> ancestors = new HashSet<>();
        ancestors.add(root.id());
        List<Node> children = build.inputs(root, 1, "root", 0, ancestors);
        return new Node("root", product, root, 1, build.limited ? State.LIMIT
                : inferredProduct || product.kind() == Kind.UNKNOWN ? State.UNKNOWN : State.RECIPE,
                List.of(root.id()), 0, children);
    }

    private static Material rootRepresentative(Definition root) {
        Material display = root.displayMaterial() == null ? null : firstConcreteMaterial(root.displayMaterial());
        if (display != null) {
            return new Material(display.kind(), display.id(), display.tag(), 1, display.chance(),
                    display.alternatives(), combineConstraints(display.constraint(),
                    "无固定产出代表:从配方材料提取的示意图标，不代表实际产物。"));
        }
        for (Material input : root.inputs()) {
            Material sample = firstConcreteMaterial(input);
            if (sample != null) return new Material(sample.kind(), sample.id(), sample.tag(), 1, sample.chance(),
                    sample.alternatives(), combineConstraints(sample.constraint(), "无固定产出代表:" + root.note()));
        }
        ResourceLocation recipeId = ResourceLocation.tryParse(root.id());
        if (recipeId != null && BuiltInRegistries.ITEM.containsKey(recipeId)) {
            return new Material(Kind.ITEM, recipeId.toString(), false, 1, 1,
                    "无固定产出代表:按配方 ID 找到同 ID 物品；仅作图标，不代表配方产物。");
        }
        if (recipeId != null && BuiltInRegistries.FLUID.containsKey(recipeId)) {
            return new Material(Kind.FLUID, recipeId.toString(), false, 1, 1,
                    "无固定产出代表:按配方 ID 找到同 ID 流体；仅作图标，不代表配方产物。");
        }
        return new Material(Kind.UNKNOWN, root.id(), false, 1, 1,
                "配方材料未识别:尚未提取到具体材料，请查看此配方的完整定义。 " + root.note());
    }

    private static Material firstConcreteMaterial(Material material) {
        Material representative = displayRepresentative(material);
        if (representative != null && representative.kind() != Kind.UNKNOWN && !representative.id().isBlank()) {
            return representative;
        }
        if (material.kind() != Kind.UNKNOWN && !material.id().isBlank()) return material;
        for (Material alternative : material.alternatives()) {
            Material sample = firstConcreteMaterial(alternative);
            if (sample != null) return sample;
        }
        return null;
    }

    private record ProducerKey(Kind kind, String id, boolean tag) { }

    static final class ProducerIndex {
        private final Map<ProducerKey, List<Definition>> producers = new HashMap<>();
        private final Map<ProducerKey, List<Definition>> tagCandidates = new HashMap<>();

        private ProducerIndex(List<Definition> definitions) {
            for (Definition definition : definitions) {
                for (Material output : definition.outputs()) indexOutput(definition, output);
            }
        }

        private void indexOutput(Definition definition, Material output) {
            if (!output.alternatives().isEmpty()) {
                for (Material alternative : output.alternatives()) indexOutput(definition, alternative);
                return;
            }
            if (output.kind() == Kind.UNKNOWN || output.id().isBlank()) return;
            producers.computeIfAbsent(new ProducerKey(output.kind(), output.id(), output.tag()), ignored -> new ArrayList<>())
                    .add(definition);
        }

        private List<Definition> candidates(Material need) {
            TreeMap<String, Definition> result = new TreeMap<>();
            collectCandidates(need, result);
            return List.copyOf(result.values());
        }

        private void collectCandidates(Material need, Map<String, Definition> result) {
            if (!need.alternatives().isEmpty()) {
                for (Material alternative : need.alternatives()) collectCandidates(alternative, result);
                return;
            }
            if (need.kind() == Kind.UNKNOWN || need.id().isBlank()) return;
            if (need.tag()) {
                for (Definition definition : producersForTag(need)) result.put(definition.id(), definition);
            } else {
                add(producers.get(new ProducerKey(need.kind(), need.id(), false)), result);
            }
        }

        private List<Definition> producersForTag(Material need) {
            ProducerKey key = new ProducerKey(need.kind(), need.id(), true);
            return tagCandidates.computeIfAbsent(key, ignored -> {
                TreeMap<String, Definition> result = new TreeMap<>();
                add(producers.get(key), result);
                ResourceLocation tagId = ResourceLocation.tryParse(need.id());
                if (tagId == null) return List.copyOf(result.values());
                if (need.kind() == Kind.ITEM) {
                    BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM, tagId)).ifPresent(values ->
                            values.forEach(holder -> add(producers.get(new ProducerKey(Kind.ITEM,
                                    BuiltInRegistries.ITEM.getKey(holder.value()).toString(), false)), result)));
                } else if (need.kind() == Kind.FLUID) {
                    BuiltInRegistries.FLUID.getTag(TagKey.create(Registries.FLUID, tagId)).ifPresent(values ->
                            values.forEach(holder -> add(producers.get(new ProducerKey(Kind.FLUID,
                                    BuiltInRegistries.FLUID.getKey(holder.value()).toString(), false)), result)));
                }
                return List.copyOf(result.values());
            });
        }

        private static void add(List<Definition> source, Map<String, Definition> target) {
            if (source == null) return;
            for (Definition definition : source) target.put(definition.id(), definition);
        }
    }

    private static final class Build {
        private final ProducerIndex index;
        private final Map<String, String> choices;
        private final BiPredicate<Material, Material> matcher;
        private final int maxDepth;
        private int remaining;
        private boolean limited;

        private Build(ProducerIndex index, Map<String, String> choices,
                      BiPredicate<Material, Material> matcher, int maxDepth, int remaining) {
            this.index = index;
            this.choices = choices;
            this.matcher = Objects.requireNonNullElse(matcher, RecipeDependencyModel::matches);
            this.maxDepth = maxDepth;
            this.remaining = remaining;
        }

        private List<Node> inputs(Definition recipe, long batches, String path, int depth, Set<String> ancestors) {
            List<Node> result = new ArrayList<>();
            for (int index = 0; index < recipe.inputs().size(); index++) {
                Material input = recipe.inputs().get(index);
                double factor = input.constraint().startsWith("条件物品:") ? 1 : batches;
                Material demand = input.withAmount(multiply(input.amount(), factor));
                if (remaining <= 0) {
                    limited = true;
                    break;
                }
                result.add(expand(demand, path + "/" + index, depth + 1, ancestors));
            }
            return List.copyOf(result);
        }

        private Node expand(Material need, String path, int depth, Set<String> ancestors) {
            remaining--;
            if (need.kind() == Kind.UNKNOWN) return leaf(path, need, null, State.UNKNOWN, List.of(), -1);
            List<Definition> candidates = index.candidates(need).stream().filter(recipe -> recipe.outputs().stream()
                    .anyMatch(output -> compatible(need, output, matcher))).toList();
            List<String> ids = candidates.stream().map(Definition::id).toList();
            if (candidates.isEmpty()) return leaf(path, need, null, State.RAW, ids, -1);
            String selectedId = choices.get(need.key());
            int selected = selectedId == null ? -1 : ids.indexOf(selectedId);
            if (selected < 0) {
                selected = 0;
                for (int i = 0; i < candidates.size(); i++) {
                    if (stableOutput(candidates.get(i), need) != null && !ancestors.contains(candidates.get(i).id())) { selected = i; break; }
                }
            }
            Definition producer = candidates.get(selected);
            Material produced = stableOutput(producer, need);
            if (produced == null) return leaf(path, need, producer, State.PROBABILISTIC, ids, selected);
            if (ancestors.contains(producer.id())) return leaf(path, need, producer, State.CYCLE, ids, selected);
            if (depth >= maxDepth || remaining <= 0) {
                limited = true;
                return leaf(path, need, producer, State.LIMIT, ids, selected);
            }
            long batches = batchCount(need.amount(), produced.amount());
            Set<String> branch = new HashSet<>(ancestors);
            branch.add(producer.id());
            return new Node(path, need, producer, batches, State.RECIPE, ids, selected,
                    inputs(producer, batches, path, depth, branch));
        }

        private Material stableOutput(Definition recipe, Material need) {
            if (recipe.type().equals("immersiveengineering:mineral_mix")) return null;
            return recipe.outputs().stream().filter(output -> !output.probabilistic() && compatible(need, output, matcher))
                    .findFirst().orElse(null);
        }

        private static Node leaf(String path, Material need, Definition producer, State state, List<String> ids, int selected) {
            return new Node(path, need, producer, 0, state, ids, selected, List.of());
        }
    }

    private static Material unknown(String label, String detail) {
        return new Material(Kind.UNKNOWN, label, false, 1, 1, detail);
    }

    private static boolean absent(JsonElement element) {
        if (element == null || element.isJsonNull()) return true;
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            if (object.isEmpty() || object.has("count") && number(object, "count", 1) <= 0
                    || object.has("amount") && number(object, "amount", 1) <= 0) return true;
            String id = string(object, "id", string(object, "item", ""));
            return id.equals("minecraft:air") || id.equals("minecraft:empty");
        }
        return element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()
                && (element.getAsString().equals("minecraft:air") || element.getAsString().equals("minecraft:empty"));
    }

    private static long batchCount(double demand, double yield) {
        double result = Math.ceil(demand / yield);
        return !Double.isFinite(result) || result >= Long.MAX_VALUE ? Long.MAX_VALUE : Math.max(1, (long) result);
    }

    private static double finitePositive(double value, double fallback) {
        return Double.isFinite(value) && value > 0 ? value : fallback;
    }

    private static double multiply(double first, double second) {
        double value = first * second;
        return Double.isFinite(value) ? Math.min(value, 9.0E18) : 9.0E18;
    }

    private static double add(double first, double second) { return Math.min(first + second, 9.0E18); }

    private static double number(JsonObject object, String key, double fallback) {
        JsonElement value = object.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) return fallback;
        double number = value.getAsDouble();
        return Double.isFinite(number) ? number : fallback;
    }

    private static String string(JsonObject object, String key, String fallback) {
        JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() ? value.getAsString() : fallback;
    }

    private static boolean validId(String value) { return value.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"); }

    private static String canonical(JsonElement element) {
        if (element == null || element.isJsonNull()) return "null";
        if (element.isJsonObject()) {
            JsonObject sorted = new JsonObject();
            element.getAsJsonObject().entrySet().stream().sorted(Map.Entry.comparingByKey())
                    .forEach(entry -> sorted.add(entry.getKey(), canonicalElement(entry.getValue())));
            return sorted.toString();
        }
        return canonicalElement(element).toString();
    }

    private static JsonElement canonicalElement(JsonElement element) {
        if (element.isJsonObject()) {
            JsonObject sorted = new JsonObject();
            element.getAsJsonObject().entrySet().stream().sorted(Map.Entry.comparingByKey())
                    .forEach(entry -> sorted.add(entry.getKey(), canonicalElement(entry.getValue())));
            return sorted;
        }
        if (element.isJsonArray()) {
            JsonArray array = new JsonArray();
            for (JsonElement child : element.getAsJsonArray()) array.add(canonicalElement(child));
            return array;
        }
        return element.deepCopy();
    }
}
