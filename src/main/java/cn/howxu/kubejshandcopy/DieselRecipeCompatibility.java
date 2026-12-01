package cn.howxu.kubejshandcopy;

import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.*;

/** Uses CDG's native Create processing codecs without linking optional mod classes. */
public final class DieselRecipeCompatibility {
    private DieselRecipeCompatibility() { }
    public static boolean supports(RecipeSnippetGenerator.Type type) { return type.name().startsWith("DIESEL_"); }
    public static String path(RecipeSnippetGenerator.Type type) { return type.name().substring(7).toLowerCase(Locale.ROOT); }
    public static String recipeType(RecipeSnippetGenerator.Type type) { return "createdieselgenerators:" + path(type); }
    public static RecipeSnippetGenerator.Type editorType(String id) {
        if (id == null || !id.startsWith("createdieselgenerators:")) return null;
        try { return RecipeSnippetGenerator.Type.valueOf("DIESEL_" + id.substring(23).toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException ignored) { return null; }
    }
    public static String label(RecipeSnippetGenerator.Type type) {
        String fallback = switch (type) {
            case DIESEL_BASIN_FERMENTING -> PlayerText.tr("发酵");
            case DIESEL_BULK_FERMENTING -> PlayerText.tr("批量发酵");
            case DIESEL_DISTILLATION -> PlayerText.tr("分馏");
            case DIESEL_CASTING -> PlayerText.tr("铸造");
            case DIESEL_COMPRESSION_MOLDING -> PlayerText.tr("铸模冲压");
            case DIESEL_HAMMERING -> PlayerText.tr("锤击");
            case DIESEL_WIRE_CUTTING -> PlayerText.tr("剪线");
            default -> throw new IllegalArgumentException("Not a diesel recipe");
        };
        return Component.translatableWithFallback("createdieselgenerators.recipe." + path(type), fallback).getString();
    }
    public static boolean basin(RecipeSnippetGenerator.Type type) {
        return type == RecipeSnippetGenerator.Type.DIESEL_BASIN_FERMENTING
                || type == RecipeSnippetGenerator.Type.DIESEL_BULK_FERMENTING
                || type == RecipeSnippetGenerator.Type.DIESEL_COMPRESSION_MOLDING;
    }
    public static boolean mold(RecipeSnippetGenerator.Type type) {
        return type == RecipeSnippetGenerator.Type.DIESEL_CASTING || type == RecipeSnippetGenerator.Type.DIESEL_COMPRESSION_MOLDING;
    }
    public static boolean heat(RecipeSnippetGenerator.Type type) {
        return basin(type) || type == RecipeSnippetGenerator.Type.DIESEL_DISTILLATION;
    }
    public static int itemInputs(RecipeSnippetGenerator.Type type) {
        return basin(type) ? 9 : type == RecipeSnippetGenerator.Type.DIESEL_CASTING
                || type == RecipeSnippetGenerator.Type.DIESEL_DISTILLATION ? 0 : 1;
    }
    public static int fluidInputs(RecipeSnippetGenerator.Type type) { return basin(type) ? 2 : itemInputs(type) == 0 ? 1 : 0; }
    public static int itemOutputs(RecipeSnippetGenerator.Type type) { return basin(type) ? 4 : type == RecipeSnippetGenerator.Type.DIESEL_DISTILLATION ? 0 : 1; }
    public static int fluidOutputs(RecipeSnippetGenerator.Type type) { return basin(type) ? 2 : type == RecipeSnippetGenerator.Type.DIESEL_DISTILLATION ? 6 : 0; }
    public static int slots(RecipeSnippetGenerator.Type type, boolean output) {
        return output ? itemOutputs(type) + fluidOutputs(type) : itemInputs(type) + fluidInputs(type);
    }
    public static boolean fluidSlot(RecipeSnippetGenerator.Type type, boolean output, int index) {
        return index >= (output ? itemOutputs(type) : itemInputs(type));
    }
    public static String generate(RecipeSnippetGenerator.Type type, List<HoveredIngredient> inputs,
                                  List<HoveredIngredient> outputs, double[] chances, String id, int ticks,
                                  int heat, String[] fields, RegistryAccess registries) {
        String code = "event.custom(" + new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()
                .toJson(createJson(type, inputs, outputs, chances, ticks, heat, fields, registries)) + ")";
        if (id != null && !id.isBlank()) {
            if (ResourceLocation.tryParse(id.trim()) == null) throw new IllegalArgumentException(PlayerText.tr("配方 ID 格式无效。"));
            code += ".id('" + id.trim() + "')";
        }
        return code;
    }
    public static JsonObject createJson(RecipeSnippetGenerator.Type type, List<HoveredIngredient> inputs,
                                        List<HoveredIngredient> outputs, double[] chances, int ticks,
                                        int heat, String[] fields, RegistryAccess registries) {
        JsonObject json = new JsonObject();
        json.addProperty("type", recipeType(type));
        var ops = registries.createSerializationContext(JsonOps.INSTANCE);
        JsonArray ingredients = new JsonArray(), results = new JsonArray();
        int itemCount = 0;
        for (int side = 0; side < 2; side++) {
            boolean output = side == 1;
            List<HoveredIngredient> values = output ? outputs : inputs;
            for (int index = 0; index < values.size(); index++) {
                var value = values.get(index);
                if (value == null || value.itemStack().isEmpty() && value.fluidStack().isEmpty()) continue;
                if (index >= slots(type, output) || value.isFluid() != fluidSlot(type, output, index))
                    throw new IllegalArgumentException(PlayerText.tr("柴油动力配方的物品/流体槽位不匹配。"));
                JsonObject encoded;
                if (value.isFluid()) {
                    if (output) {
                        if (chances != null && index < chances.length && chances[index] != 1)
                            throw new IllegalArgumentException(PlayerText.tr("柴油动力流体产物不支持概率输出。"));
                        encoded = FluidStack.CODEC.encodeStart(ops, value.fluidStack()).getOrThrow().getAsJsonObject();
                    }
                    else {
                        encoded = new JsonObject(); encoded.addProperty("type", "fluid_stack");
                        encoded.addProperty("fluid", BuiltInRegistries.FLUID.getKey(value.fluidStack().getFluid()).toString());
                        encoded.addProperty("amount", value.fluidStack().getAmount());
                        if (!value.fluidStack().getComponentsPatch().isEmpty())
                            throw new IllegalArgumentException(PlayerText.tr("Create 流体输入只匹配流体类型，不能保留流体组件条件。"));
                    }
                } else if (output) {
                    encoded = ItemStack.CODEC.encodeStart(ops, value.itemStack()).getOrThrow().getAsJsonObject();
                    double chance = chances == null || index >= chances.length ? 1 : chances[index];
                    if (!Double.isFinite(chance) || chance <= 0 || chance > 1) throw new IllegalArgumentException(PlayerText.tr("产出概率需要大于 0% 且不超过 100%。"));
                    if (chance != 1) encoded.addProperty("chance", chance);
                } else {
                    if (value.isTag()) {
                        encoded = new JsonObject();
                        encoded.addProperty("tag", value.itemTag());
                    } else {
                        Ingredient ingredient = value.itemStack().getComponentsPatch().isEmpty()
                                ? Ingredient.of(value.itemStack()) : DataComponentIngredient.of(false, value.itemStack());
                        encoded = Ingredient.CODEC_NONEMPTY.encodeStart(ops, ingredient).getOrThrow().getAsJsonObject();
                    }
                    int count = value.itemStack().getCount();
                    itemCount += count;
                    if (itemCount > itemInputs(type)) throw new IllegalArgumentException(PlayerText.tr("此配方物品输入总数最多 %s 个；数量也计入上限。", itemInputs(type)));
                    for (int n = 0; n < count; n++) ingredients.add(encoded.deepCopy());
                    continue;
                }
                (output ? results : ingredients).add(encoded);
            }
        }
        if (ingredients.isEmpty() || results.isEmpty()) throw new IllegalArgumentException(PlayerText.tr("请填写配方的输入和输出。"));
        json.add("ingredients", ingredients); json.add("results", results);
        if (heat(type)) {
            if (ticks <= 0) throw new IllegalArgumentException(PlayerText.tr("加工时间需要大于 0 刻。"));
            if (heat < 0 || heat > 2) throw new IllegalArgumentException(PlayerText.tr("加热条件无效。"));
            json.addProperty("processing_time", ticks);
            json.addProperty("heat_requirement", new String[]{"none", "heated", "superheated"}[heat]);
        }
        if (mold(type)) {
            String mold = fields == null || fields.length == 0 || fields[0] == null ? "" : fields[0].trim();
            if (!mold.contains(":")) mold = "createdieselgenerators:" + mold;
            if (ResourceLocation.tryParse(mold) == null) throw new IllegalArgumentException(PlayerText.tr("请填写有效模具 ID，例如 createdieselgenerators:bar。"));
            json.addProperty("mold", mold);
        }
        return json;
    }

    /** Only recover lossless concrete ingredients. Tags/alternatives stay available as full JSON. */
    public static RecipeEditorDraft recover(JsonObject json, String id, RegistryAccess registries) {
        try {
            var type = editorType(json.get("type").getAsString());
            if (type == null || registries == null) return null;
            for (String key : json.keySet()) if (!Set.of("type", "ingredients", "results", "mold", "processing_time", "heat_requirement").contains(key)) return null;
            if (!heat(type) && (json.has("processing_time") && json.get("processing_time").getAsInt() != 0
                    || json.has("heat_requirement") && !json.get("heat_requirement").getAsString().equals("none"))) return null;
            var inputs = new RecipeEditorDraft.IngredientData[81];
            var outputs = new RecipeEditorDraft.IngredientData[32];
            double[] chances = new double[32]; Arrays.fill(chances, 1);
            var ops = registries.createSerializationContext(JsonOps.INSTANCE);
            for (int side = 0; side < 2; side++) {
                boolean output = side == 1; int item = 0, fluid = output ? itemOutputs(type) : itemInputs(type);
                for (var raw : json.getAsJsonArray(output ? "results" : "ingredients")) {
                    JsonObject value = raw.getAsJsonObject();
                    boolean isFluid = output ? value.has("amount") : "fluid_stack".equals(value.has("type") ? value.get("type").getAsString() : "");
                    HoveredIngredient ingredient; int index;
                    if (isFluid) {
                        JsonObject stack = value.deepCopy();
                        if (!output) { stack.add("id", stack.remove("fluid")); stack.remove("type"); }
                        ingredient = HoveredIngredient.fluid(FluidStack.CODEC.parse(ops, stack).getOrThrow()); index = fluid++;
                    } else {
                        ItemStack stack;
                        if (output) stack = ItemStack.CODEC.parse(ops, value).getOrThrow();
                        else if (value.size() == 1 && value.has("item")) {
                            var itemId = ResourceLocation.parse(value.get("item").getAsString());
                            if (!BuiltInRegistries.ITEM.containsKey(itemId)) return null;
                            stack = new ItemStack(BuiltInRegistries.ITEM.get(itemId));
                        } else if (value.has("type") && value.get("type").getAsString().equals("neoforge:components")) {
                            if (value.has("strict") && value.get("strict").getAsBoolean()) return null;
                            var parsed = Ingredient.CODEC_NONEMPTY.parse(ops, value).getOrThrow();
                            if (parsed.getItems().length != 1) return null;
                            stack = parsed.getItems()[0].copy();
                        } else return null;
                        ingredient = HoveredIngredient.item(stack); index = item++;
                    }
                    if (index >= slots(type, output) || isFluid != fluidSlot(type, output, index)) return null;
                    (output ? outputs : inputs)[index] = RecipeEditorDraft.IngredientData.capture(ingredient, registries);
                    if (output && value.has("chance")) chances[index] = value.get("chance").getAsDouble();
                }
            }
            String[] fields = new String[24]; Arrays.fill(fields, "");
            if (json.has("mold")) fields[0] = json.get("mold").getAsString();
            int heat = json.has("heat_requirement") ? switch (json.get("heat_requirement").getAsString()) { case "heated" -> 1; case "superheated" -> 2; default -> 0; } : 0;
            int ticks = json.has("processing_time") ? json.get("processing_time").getAsInt() : 200;
            List<HoveredIngredient> restoredIn = new ArrayList<>(Collections.nCopies(inputs.length, null));
            List<HoveredIngredient> restoredOut = new ArrayList<>(Collections.nCopies(outputs.length, null));
            for (int index = 0; index < inputs.length; index++) {
                if (inputs[index] != null) restoredIn.set(index, inputs[index].restore(registries));
            }
            for (int index = 0; index < outputs.length; index++) {
                if (outputs[index] != null) restoredOut.set(index, outputs[index].restore(registries));
            }
            if (!json.equals(createJson(type, restoredIn, restoredOut, chances, ticks, heat, fields, registries))) return null;
            return new RecipeEditorDraft(type.name(), id, inputs, outputs, chances,
                    json.has("processing_time") ? json.get("processing_time").getAsString() : "200", "5", "1",
                    new String[7], new String[4], new String[12], fields, heat,
                    new RecipeEditorDraft.AssemblyStepData[0], false, new String[0], -1, "", new double[32]);
        } catch (RuntimeException ignored) { return null; }
    }
}
