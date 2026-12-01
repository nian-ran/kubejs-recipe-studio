package cn.howxu.kubejshandcopy;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.FluidIngredient;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Arrays;

/** Optional mi add integration. No MMCR classes are linked when the editor runs in other packs. */
public final class MiAddRecipeCompatibility {
    public static final String PREFIX = "MMCR_MI_ADD_";
    public static final int ITEM_SLOTS = 16;
    public static final int FLUID_SLOTS = 16;
    public static final int SLOTS = ITEM_SLOTS + FLUID_SLOTS;
    private static final Map<String, String> MACHINES = loadMachines();

    private MiAddRecipeCompatibility() { }

    private static Map<String, String> loadMachines() {
        try (var stream = MiAddRecipeCompatibility.class.getResourceAsStream(
                "/assets/kubejs_hand_copy/compat/mi_add_machines.json")) {
            if (stream == null) throw new IllegalStateException("Missing mi add machine catalog");
            Map<String, String> machines = new LinkedHashMap<>();
            for (JsonElement entry : JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonArray()) {
                var object = entry.getAsJsonObject();
                machines.put(object.get("id").getAsString(), object.get("name").getAsString());
            }
            return Map.copyOf(machines);
        } catch (Exception error) { throw new IllegalStateException("Cannot read mi add machine catalog", error); }
    }

    public static boolean supports(RecipeSnippetGenerator.Type type) { return type.name().startsWith(PREFIX); }

    public static String machineId(RecipeSnippetGenerator.Type type) {
        if (!supports(type)) throw new IllegalArgumentException("Not a mi add machine");
        String id = type.name().substring(PREFIX.length()).toLowerCase(Locale.ROOT);
        if (!MACHINES.containsKey(id)) throw new IllegalArgumentException("Unknown mi add machine: " + id);
        return "mi_add:" + id;
    }

    public static RecipeSnippetGenerator.Type typeForPool(String pool) {
        if (pool == null || !pool.startsWith("mi_add:") || !MACHINES.containsKey(pool.substring(7))) return null;
        return RecipeSnippetGenerator.Type.valueOf(PREFIX + pool.substring(7).toUpperCase(Locale.ROOT));
    }

    public static String label(RecipeSnippetGenerator.Type type) {
        String path = machineId(type).substring(7);
        return Component.translatableWithFallback("machine.mi_add." + path, MACHINES.get(path)).getString();
    }

    public static String labelForPool(String pool) {
        var type = typeForPool(pool);
        return type == null ? pool : label(type);
    }

    public static String generate(RecipeSnippetGenerator.Type type, List<HoveredIngredient> inputs,
                                  List<HoveredIngredient> outputs, double[] outputChances, double[] inputChances,
                                  String id, int ticks, String[] fields, RegistryAccess registries) {
        JsonObject json = createJson(type, inputs, outputs, outputChances, inputChances, ticks, fields, registries);
        String code = "event.custom(" + new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(json) + ")";
        if (id != null && !id.isBlank()) {
            if (ResourceLocation.tryParse(id.trim()) == null) throw new IllegalArgumentException(PlayerText.tr("配方 ID 格式无效。"));
            code += ".id('" + id.trim() + "')";
        }
        return code;
    }

    public static JsonObject createJson(RecipeSnippetGenerator.Type type, List<HoveredIngredient> inputs,
                                        List<HoveredIngredient> outputs, double[] outputChances, double[] inputChances,
                                        int ticks, String[] fields, RegistryAccess registries) {
        if (ticks < 1) throw new IllegalArgumentException(PlayerText.tr("加工时间需要大于 0 刻。"));
        JsonObject json = new JsonObject();
        json.addProperty("type", "mmcr:machine_recipe");
        json.addProperty("recipe_pool", machineId(type));
        json.addProperty("tick_time", ticks);
        JsonArray requirements = new JsonArray();
        appendSlots(requirements, inputs, inputChances, false, registries);
        appendSlots(requirements, outputs, outputChances, true, registries);
        long energyIn = parameter(fields, 0, 0, "输入 FE/t");
        long energyOut = parameter(fields, 1, 0, "输出 FE/t");
        addEnergy(requirements, "input", energyIn);
        addEnergy(requirements, "output", energyOut);
        if (requirements.isEmpty()) throw new IllegalArgumentException(PlayerText.tr("请至少填写一项物品、流体或能量输入/输出。"));
        long threads = parameter(fields, 2, 1, "并行线程上限");
        if (threads < 1 || threads > Integer.MAX_VALUE) throw new IllegalArgumentException(PlayerText.tr("并行线程上限应为 1 到 2147483647。"));
        json.addProperty("max_threads", threads);
        json.add("requirements", requirements);
        return json;
    }

    private static void appendSlots(JsonArray requirements, List<HoveredIngredient> slots, double[] chances,
                                    boolean output, RegistryAccess registries) {
        for (int i = 0; i < slots.size(); i++) {
            var value = slots.get(i);
            if (value == null || value.itemStack().isEmpty() && value.fluidStack().isEmpty()) continue;
            if (i >= SLOTS) throw new IllegalArgumentException(PlayerText.tr("mi add 编辑器每侧最多支持 16 个物品和 16 个流体槽。"));
            if (value.isFluid() != (i >= ITEM_SLOTS)) throw new IllegalArgumentException(PlayerText.tr("物品槽和流体槽的材料类型不符。"));
            double chance = chances != null && i < chances.length ? chances[i] : 1;
            if (!Double.isFinite(chance) || chance < 0 || chance > 1 || output && chance == 0) {
                throw new IllegalArgumentException(PlayerText.tr("输入消耗概率应为 0% 到 100%，产出概率应大于 0%。"));
            }
            JsonObject requirement = new JsonObject();
            requirement.addProperty("type", value.isFluid() ? "minecraft:fluid" : "minecraft:item");
            requirement.addProperty("io", output ? "output" : "input");
            requirement.addProperty(output ? "chance" : "consume_chance", chance);
            if (value.isFluid()) {
                FluidStack stack = value.fluidStack();
                if (output) requirement.add("stack", FluidStack.CODEC.encodeStart(registries.createSerializationContext(JsonOps.INSTANCE), stack).getOrThrow());
                else {
                    requirement.add("fluid", FluidIngredient.CODEC.encodeStart(registries.createSerializationContext(JsonOps.INSTANCE), FluidIngredient.of(stack.getFluid())).getOrThrow());
                    requirement.addProperty("amount", stack.getAmount());
                }
            } else {
                ItemStack stack = value.itemStack();
                JsonObject encoded = ItemStack.CODEC.encodeStart(registries.createSerializationContext(JsonOps.INSTANCE), stack.copyWithCount(1)).getOrThrow().getAsJsonObject();
                encoded.addProperty("count", stack.getCount());
                if (output) requirement.add("stack", encoded);
                else {
                    JsonObject ingredient = new JsonObject();
                    ingredient.addProperty(value.isTag() ? "tag" : "item",
                            value.isTag() ? value.itemTag() : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
                    requirement.add("item", ingredient);
                    requirement.addProperty("count", stack.getCount());
                    if (encoded.get("components") instanceof JsonObject components && !components.isEmpty()) {
                        JsonObject predicates = new JsonObject();
                        components.entrySet().forEach(entry -> {
                            if (entry.getKey().startsWith("!")) throw new IllegalArgumentException(PlayerText.tr("组件移除条件请在完整 JSON 编辑器中设置。"));
                            JsonObject exact = new JsonObject();
                            exact.addProperty("type", "exact");
                            exact.add("value", entry.getValue().deepCopy());
                            predicates.add(entry.getKey(), exact);
                        });
                        requirement.add("components", predicates);
                    }
                }
            }
            requirements.add(requirement);
        }
    }

    private static void addEnergy(JsonArray requirements, String io, long value) {
        if (value == 0) return;
        JsonObject energy = new JsonObject();
        energy.addProperty("type", "neoforge:energy"); energy.addProperty("io", io);
        energy.addProperty("fe_per_tick", value); requirements.add(energy);
    }

    private static long parameter(String[] fields, int index, long fallback, String label) {
        String value = fields == null || fields.length <= index || fields[index] == null ? "" : fields[index].trim();
        if (value.isEmpty()) return fallback;
        try { long result = Long.parseLong(value); if (result >= 0) return result; } catch (NumberFormatException ignored) { }
        throw new IllegalArgumentException(PlayerText.tr("%s必须为非负整数。", PlayerText.tr(label)));
    }

    /** Recover representable recipes; advanced predicates retain the full JSON editing path. */
    public static RecipeEditorDraft recover(JsonObject json, String id, RegistryAccess registries) {
        try {
            var type = typeForPool(json.get("recipe_pool").getAsString());
            if (type == null) return null;
            for (String key : List.of("modifiers", "required_host_ids")) {
                if (json.has(key) && !json.getAsJsonArray(key).isEmpty()) return null;
            }
            for (String key : List.of("parallelized", "allow_partial_outputs", "cancelIfPerTickFails")) {
                if (json.has(key) && json.get(key).getAsBoolean()) return null;
            }
            if (json.has("priority") && json.get("priority").getAsInt() != 0) return null;
            var inputs = new RecipeEditorDraft.IngredientData[81];
            var outputs = new RecipeEditorDraft.IngredientData[SLOTS];
            double[] outputChances = new double[SLOTS], inputChances = new double[SLOTS];
            Arrays.fill(outputChances, 1); Arrays.fill(inputChances, 1);
            String[] fields = new String[24]; Arrays.fill(fields, "");
            fields[0] = "0"; fields[1] = "0";
            fields[2] = json.has("max_threads") ? json.get("max_threads").getAsString() : "1";
            JsonArray values = json.getAsJsonArray("requirements").deepCopy();
            if (json.get("outputs") instanceof JsonArray extra) for (JsonElement raw : extra) {
                JsonObject value = raw.getAsJsonObject().deepCopy(); value.addProperty("io", "output");
                String outputType = value.get("type").getAsString();
                if (outputType.equals("item") || outputType.equals("fluid")) value.addProperty("type", "minecraft:" + outputType);
                if (!values.contains(value)) values.add(value);
            }
            int[] next = {0, 16, 0, 16};
            for (JsonElement raw : values) {
                JsonObject value = raw.getAsJsonObject();
                if (value.has("tags") && !value.getAsJsonArray("tags").isEmpty()) return null;
                String kind = value.get("type").getAsString();
                boolean output = value.has("io") && value.get("io").getAsString().equals("output");
                if (output && value.get("components") instanceof JsonObject predicates && !predicates.isEmpty()) return null;
                if (kind.equals("neoforge:energy")) {
                    fields[output ? 1 : 0] = value.get("fe_per_tick").getAsString(); continue;
                }
                boolean fluid = kind.equals("minecraft:fluid");
                if (!fluid && !kind.equals("minecraft:item")) return null;
                int group = (output ? 2 : 0) + (fluid ? 1 : 0);
                int slot = next[group]++;
                if (slot >= (fluid ? 32 : 16)) return null;
                HoveredIngredient material;
                if (fluid) {
                    FluidStack stack;
                    if (output) stack = FluidStack.CODEC.parse(registries.createSerializationContext(JsonOps.INSTANCE), value.get("stack")).getOrThrow();
                    else {
                        JsonElement ingredient = value.get("fluid");
                        String fluidId = ingredient.isJsonPrimitive() ? ingredient.getAsString() :
                                ingredient.getAsJsonObject().has("fluid") ? ingredient.getAsJsonObject().get("fluid").getAsString() :
                                        ingredient.getAsJsonObject().get("fluids").getAsString();
                        ResourceLocation key = ResourceLocation.parse(fluidId);
                        if (!BuiltInRegistries.FLUID.containsKey(key)) return null;
                        stack = new FluidStack(BuiltInRegistries.FLUID.get(key), value.get("amount").getAsInt());
                    }
                    material = HoveredIngredient.fluid(stack);
                } else {
                    JsonObject encoded;
                    int count;
                    if (output) {
                        encoded = value.getAsJsonObject("stack").deepCopy();
                        count = encoded.has("count") ? encoded.get("count").getAsInt() : 1;
                    } else {
                        JsonObject ingredient = value.getAsJsonObject("item");
                        if (ingredient.size() != 1 || !ingredient.has("item")) return null;
                        encoded = new JsonObject(); encoded.add("id", ingredient.get("item").deepCopy());
                        count = value.get("count").getAsInt();
                        if (value.get("components") instanceof JsonObject predicates) {
                            JsonObject components = new JsonObject();
                            for (var entry : predicates.entrySet()) {
                                JsonObject predicate = entry.getValue().getAsJsonObject();
                                if (!predicate.get("type").getAsString().equals("exact")) return null;
                                components.add(entry.getKey(), predicate.get("value").deepCopy());
                            }
                            encoded.add("components", components);
                        }
                    }
                    encoded.addProperty("count", 1);
                    ItemStack stack = ItemStack.CODEC.parse(registries.createSerializationContext(JsonOps.INSTANCE), encoded).getOrThrow();
                    stack.setCount(count); material = HoveredIngredient.item(stack);
                }
                (output ? outputs : inputs)[slot] = RecipeEditorDraft.IngredientData.capture(material, registries);
                String chanceKey = output ? "chance" : "consume_chance";
                (output ? outputChances : inputChances)[slot] = value.has(chanceKey) ? value.get(chanceKey).getAsDouble() : 1;
            }
            return new RecipeEditorDraft(type.name(), id, inputs, outputs, outputChances,
                    json.get("tick_time").getAsString(), "5", "1.0", new String[7], new String[4],
                    new String[12], fields, 0, new RecipeEditorDraft.AssemblyStepData[0], false,
                    new String[0], -1, "", inputChances);
        } catch (RuntimeException error) { return null; }
    }
}
