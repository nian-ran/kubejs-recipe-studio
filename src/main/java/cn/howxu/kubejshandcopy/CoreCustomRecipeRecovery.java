package cn.howxu.kubejshandcopy;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Restores editor forms from {@code event.custom} JSON for the Mekanism, AE2, and Immersive
 * Engineering recipes this editor writes itself. A document is restored only when reading it
 * back and generating it again produces the same JSON, so incomplete documents and fields the
 * form does not model stay unrestorable.
 */
final class CoreCustomRecipeRecovery {
    private static final Set<String> MEKANISM = Set.of(
            "crushing", "enriching", "smelting", "combining", "compressing", "purifying", "injecting",
            "metallurgic_infusing", "sawing", "chemical_infusing", "crystallizing", "dissolution",
            "energy_conversion");
    private static final Set<String> ENGINEERING = Set.of(
            "alloy", "arc_furnace", "blast_furnace_fuel", "blast_furnace", "blueprint", "bottling_machine",
            "cloche", "coke_oven", "crusher", "fermenter", "fertilizer", "generator_fuel", "metal_press",
            "mineral_mix", "mixer", "refinery", "sawmill", "squeezer");
    private static final Set<String> APPLIED = Set.of(
            "ae2:charger", "ae2:inscriber", "ae2:transform", "ae2:entropy", "ae2:matter_cannon");

    private CoreCustomRecipeRecovery() {
    }

    static boolean handles(JsonObject json) {
        String id = typeId(json);
        if (id.startsWith("mekanism:")) return MEKANISM.contains(id.substring("mekanism:".length()));
        if (id.startsWith("immersiveengineering:")) {
            return ENGINEERING.contains(id.substring("immersiveengineering:".length()));
        }
        return APPLIED.contains(id);
    }

    static RecipeEditorDraft recover(JsonObject json, String recipeId, RegistryAccess registries) {
        if (!handles(json) || registries == null) return null;
        try {
            return read(json, recipeId == null ? "" : recipeId, registries);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static RecipeEditorDraft read(JsonObject json, String recipeId, RegistryAccess registries) {
        String id = typeId(json);
        if (id.startsWith("mekanism:")) return readMekanism(json, id.substring("mekanism:".length()), recipeId, registries);
        if (id.startsWith("immersiveengineering:")) {
            return readEngineering(json, id.substring("immersiveengineering:".length()), recipeId, registries);
        }
        return readApplied(json, id, recipeId, registries);
    }

    private static RecipeEditorDraft readMekanism(JsonObject json, String path, String recipeId,
                                                  RegistryAccess registries) {
        RecipeSnippetGenerator.Type type = RecipeSnippetGenerator.Type.valueOf("MEK_" + path.toUpperCase(Locale.ROOT));
        HoveredIngredient[] inputs = new HoveredIngredient[81];
        HoveredIngredient[] outputs = new HoveredIngredient[32];
        double[] chances = ones();
        String[] chemicals = {"", "1", "", "1", "", "1", ""};
        switch (type) {
            case MEK_CRUSHING, MEK_ENRICHING, MEK_SMELTING -> {
                allow(json, Set.of("type", "input", "output"), Set.of());
                inputs[0] = sized(json.get("input"), registries);
                outputs[0] = itemResult(json.get("output"), registries);
            }
            case MEK_COMBINING -> {
                allow(json, Set.of("type", "main_input", "extra_input", "output"), Set.of());
                inputs[0] = sized(json.get("main_input"), registries);
                inputs[1] = sized(json.get("extra_input"), registries);
                outputs[0] = itemResult(json.get("output"), registries);
            }
            case MEK_COMPRESSING, MEK_PURIFYING, MEK_INJECTING, MEK_METALLURGIC_INFUSING -> {
                allow(json, Set.of("type", "item_input", "chemical_input", "output", "per_tick_usage"), Set.of());
                if (json.get("per_tick_usage").getAsBoolean()) throw new IllegalArgumentException("per_tick_usage");
                inputs[0] = sized(json.get("item_input"), registries);
                chemical(json, "chemical_input", 0, true, chemicals);
                outputs[0] = itemResult(json.get("output"), registries);
            }
            case MEK_SAWING -> {
                allow(json, Set.of("type", "input", "main_output"), Set.of("secondary_output", "secondary_chance"));
                if (json.has("secondary_output") != json.has("secondary_chance")) {
                    throw new IllegalArgumentException("secondary");
                }
                inputs[0] = sized(json.get("input"), registries);
                outputs[0] = itemResult(json.get("main_output"), registries);
                if (json.has("secondary_output")) {
                    outputs[1] = itemResult(json.get("secondary_output"), registries);
                    chances[1] = chance(json.get("secondary_chance"));
                }
            }
            case MEK_CHEMICAL_INFUSING -> {
                allow(json, Set.of("type", "left_input", "right_input", "output"), Set.of());
                chemical(json, "left_input", 0, true, chemicals);
                chemical(json, "right_input", 2, true, chemicals);
                chemical(json, "output", 4, false, chemicals);
            }
            case MEK_CRYSTALLIZING -> {
                allow(json, Set.of("type", "input", "output"), Set.of());
                chemical(json, "input", 0, true, chemicals);
                outputs[0] = itemResult(json.get("output"), registries);
            }
            case MEK_DISSOLUTION -> {
                allow(json, Set.of("type", "item_input", "chemical_input", "output"), Set.of());
                inputs[0] = sized(json.get("item_input"), registries);
                chemical(json, "chemical_input", 0, true, chemicals);
                chemical(json, "output", 4, false, chemicals);
            }
            case MEK_ENERGY_CONVERSION -> {
                allow(json, Set.of("type", "input", "output"), Set.of());
                inputs[0] = sized(json.get("input"), registries);
                long energy = json.get("output").getAsLong();
                if (energy < 1) throw new IllegalArgumentException("energy");
                chemicals[6] = Long.toString(energy);
            }
            default -> throw new IllegalArgumentException("mek");
        }
        return finish(type, recipeId, inputs, outputs, chances, chemicals, blanks(), "1.0", json, registries);
    }

    private static RecipeEditorDraft readApplied(JsonObject json, String id, String recipeId,
                                                 RegistryAccess registries) {
        HoveredIngredient[] inputs = new HoveredIngredient[81];
        HoveredIngredient[] outputs = new HoveredIngredient[32];
        double[] chances = ones();
        RecipeSnippetGenerator.Type type;
        String weight = "1.0";
        switch (id) {
            case "ae2:charger" -> {
                allow(json, Set.of("type", "ingredient", "result"), Set.of());
                type = RecipeSnippetGenerator.Type.APPLIED_CHARGER;
                inputs[0] = ingredient(json.get("ingredient"), registries);
                outputs[0] = itemResult(json.get("result"), registries);
            }
            case "ae2:inscriber" -> {
                allow(json, Set.of("type", "mode", "ingredients", "result"), Set.of());
                String mode = json.get("mode").getAsString();
                type = switch (mode) {
                    case "press" -> RecipeSnippetGenerator.Type.APPLIED_INSCRIBER_PRESS;
                    case "inscribe" -> RecipeSnippetGenerator.Type.APPLIED_INSCRIBER_INSCRIBE;
                    default -> throw new IllegalArgumentException("mode");
                };
                JsonObject slots = json.getAsJsonObject("ingredients");
                allow(slots, Set.of("middle"), type == RecipeSnippetGenerator.Type.APPLIED_INSCRIBER_PRESS
                        ? Set.of("top") : Set.of("top", "bottom"));
                if (slots.has("top")) inputs[0] = ingredient(slots.get("top"), registries);
                inputs[1] = ingredient(slots.get("middle"), registries);
                if (slots.has("bottom")) inputs[2] = ingredient(slots.get("bottom"), registries);
                outputs[0] = itemResult(json.get("result"), registries);
            }
            case "ae2:transform" -> {
                allow(json, Set.of("type", "ingredients", "result", "circumstance"), Set.of());
                JsonObject circumstance = json.getAsJsonObject("circumstance");
                String kind = circumstance.get("type").getAsString();
                if ("fluid".equals(kind)) {
                    allow(circumstance, Set.of("type", "tag"), Set.of());
                    type = RecipeSnippetGenerator.Type.APPLIED_TRANSFORM_FLUID;
                    inputs[9] = fluid(circumstance.get("tag").getAsString(), 1000);
                } else if ("explosion".equals(kind)) {
                    allow(circumstance, Set.of("type"), Set.of());
                    type = RecipeSnippetGenerator.Type.APPLIED_TRANSFORM_EXPLOSION;
                } else {
                    throw new IllegalArgumentException("circumstance");
                }
                int slot = 0;
                for (JsonElement element : json.getAsJsonArray("ingredients")) {
                    if (slot >= 9) throw new IllegalArgumentException("ingredients");
                    inputs[slot++] = ingredient(element, registries);
                }
                if (slot == 0) throw new IllegalArgumentException("ingredients");
                outputs[0] = itemResult(json.get("result"), registries);
            }
            case "ae2:entropy" -> {
                allow(json, Set.of("type", "mode", "input", "output"), Set.of());
                type = switch (json.get("mode").getAsString()) {
                    case "heat" -> RecipeSnippetGenerator.Type.APPLIED_ENTROPY_HEAT;
                    case "cool" -> RecipeSnippetGenerator.Type.APPLIED_ENTROPY_COOL;
                    default -> throw new IllegalArgumentException("mode");
                };
                inputs[0] = blockItem(json.getAsJsonObject("input"));
                outputs[0] = blockItem(json.getAsJsonObject("output"));
            }
            case "ae2:matter_cannon" -> {
                allow(json, Set.of("type", "ammo", "weight"), Set.of());
                type = RecipeSnippetGenerator.Type.APPLIED_MATTER_CANNON;
                inputs[0] = ingredient(json.get("ammo"), registries);
                double value = json.get("weight").getAsDouble();
                if (!Double.isFinite(value) || value <= 0) throw new IllegalArgumentException("weight");
                weight = json.get("weight").getAsString();
            }
            default -> throw new IllegalArgumentException("ae2");
        }
        return finish(type, recipeId, inputs, outputs, chances, new String[]{"", "1", "", "1", "", "1", ""},
                blanks(), weight, json, registries);
    }

    private static RecipeEditorDraft readEngineering(JsonObject json, String path, String recipeId,
                                                     RegistryAccess registries) {
        RecipeSnippetGenerator.Type type = RecipeSnippetGenerator.Type.valueOf("IE_" + path.toUpperCase(Locale.ROOT));
        HoveredIngredient[] inputs = new HoveredIngredient[81];
        HoveredIngredient[] outputs = new HoveredIngredient[32];
        double[] chances = ones();
        String[] fields = blanks();
        switch (type) {
            case IE_ALLOY -> {
                allow(json, Set.of("type", "result", "input0", "input1", "time"), Set.of());
                outputs[0] = itemResult(json.get("result"), registries);
                inputs[0] = ieSized(json.get("input0"), registries);
                inputs[1] = ieSized(json.get("input1"), registries);
                fields[0] = integer(json.get("time"));
            }
            case IE_ARC_FURNACE -> {
                allow(json, Set.of("type", "results", "input", "additives", "secondaries", "time", "energy"), Set.of("slag"));
                readPacked(json.getAsJsonArray("results"), outputs, chances, 0, 4, false, registries);
                inputs[0] = ieSized(json.get("input"), registries);
                readPacked(json.getAsJsonArray("additives"), inputs, chances, 1, 7, true, registries);
                if (json.has("slag")) outputs[4] = itemResult(json.get("slag"), registries);
                readWeighted(json.getAsJsonArray("secondaries"), outputs, chances, 5, 9, registries);
                fields[0] = integer(json.get("time"));
                fields[1] = integer(json.get("energy"));
            }
            case IE_BLAST_FURNACE_FUEL -> {
                allow(json, Set.of("type", "input", "time"), Set.of());
                inputs[0] = ingredient(json.get("input"), registries);
                fields[0] = integer(json.get("time"));
            }
            case IE_BLAST_FURNACE -> {
                allow(json, Set.of("type", "input", "result", "time"), Set.of("slag"));
                inputs[0] = ieSized(json.get("input"), registries);
                outputs[0] = itemResult(json.get("result"), registries);
                if (json.has("slag")) outputs[1] = itemResult(json.get("slag"), registries);
                fields[0] = integer(json.get("time"));
            }
            case IE_BLUEPRINT -> {
                allow(json, Set.of("type", "category", "result", "inputs"), Set.of());
                fields[2] = json.get("category").getAsString();
                if (fields[2].isBlank()) throw new IllegalArgumentException("category");
                outputs[0] = itemResult(json.get("result"), registries);
                readPacked(json.getAsJsonArray("inputs"), inputs, chances, 0, 9, true, registries);
            }
            case IE_BOTTLING_MACHINE -> {
                allow(json, Set.of("type", "results", "inputs", "fluid"), Set.of());
                readPacked(json.getAsJsonArray("results"), outputs, chances, 0, 4, false, registries);
                readPacked(json.getAsJsonArray("inputs"), inputs, chances, 0, 4, true, registries);
                inputs[4] = fluidIn(json.get("fluid"));
            }
            case IE_CLOCHE -> {
                allow(json, Set.of("type", "results", "input", "soil", "time", "render"), Set.of("fluid"));
                readWeighted(json.getAsJsonArray("results"), outputs, chances, 0, 6, registries);
                inputs[0] = ingredient(json.get("input"), registries);
                inputs[1] = ingredient(json.get("soil"), registries);
                fields[0] = integer(json.get("time"));
                if (json.has("fluid")) inputs[2] = fluidIn(json.get("fluid"));
                fields[2] = json.get("render").toString();
            }
            case IE_COKE_OVEN -> {
                allow(json, Set.of("type", "input", "result", "time", "creosote"), Set.of());
                inputs[0] = ieSized(json.get("input"), registries);
                outputs[0] = itemResult(json.get("result"), registries);
                fields[0] = integer(json.get("time"));
                fields[1] = integer(json.get("creosote"));
            }
            case IE_CRUSHER -> {
                allow(json, Set.of("type", "input", "result", "energy", "secondaries"), Set.of());
                inputs[0] = ingredient(json.get("input"), registries);
                outputs[0] = itemResult(json.get("result"), registries);
                fields[0] = integer(json.get("energy"));
                readWeighted(json.getAsJsonArray("secondaries"), outputs, chances, 1, 5, registries);
            }
            case IE_FERMENTER, IE_SQUEEZER -> {
                allow(json, Set.of("type", "input", "energy", "fluid", "result"), Set.of());
                inputs[0] = ieSized(json.get("input"), registries);
                fields[0] = integer(json.get("energy"));
                outputs[1] = fluidResult(json.get("fluid"), registries);
                outputs[0] = itemResult(json.get("result"), registries);
            }
            case IE_FERTILIZER -> {
                allow(json, Set.of("type", "input", "growthModifier"), Set.of());
                inputs[0] = ingredient(json.get("input"), registries);
                fields[0] = decimal(json.get("growthModifier"));
            }
            case IE_GENERATOR_FUEL -> {
                allow(json, Set.of("type", "burnTime"), Set.of("fluidTag", "fluidList"));
                if (json.has("fluidTag") == json.has("fluidList")) throw new IllegalArgumentException("fuel");
                fields[0] = integer(json.get("burnTime"));
                if (json.has("fluidTag")) {
                    fields[2] = json.get("fluidTag").getAsString().replaceFirst("^#", "");
                    if (ResourceLocation.tryParse(fields[2]) == null) throw new IllegalArgumentException("tag");
                } else {
                    int slot = 0;
                    for (JsonElement element : json.getAsJsonArray("fluidList")) {
                        if (slot >= 4) throw new IllegalArgumentException("fluids");
                        inputs[slot++] = fluid(element.getAsString(), 1000);
                    }
                    if (slot == 0) throw new IllegalArgumentException("fluids");
                }
            }
            case IE_METAL_PRESS -> {
                allow(json, Set.of("type", "input", "result", "energy", "mold"), Set.of());
                inputs[0] = ieSized(json.get("input"), registries);
                outputs[0] = itemResult(json.get("result"), registries);
                fields[0] = integer(json.get("energy"));
                inputs[1] = simpleItem(json.get("mold").getAsString());
            }
            case IE_MINERAL_MIX -> {
                allow(json, Set.of("type", "ores", "spoils", "weight", "fail_chance", "biome_predicates"),
                        Set.of("sample_background"));
                readWeighted(json.getAsJsonArray("ores"), inputs, chances, 0, 6, registries);
                readWeighted(json.getAsJsonArray("spoils"), inputs, chances, 6, 12, registries);
                fields[0] = integer(json.get("weight"));
                fields[1] = decimal(json.get("fail_chance"));
                fields[2] = biomeList(json.getAsJsonArray("biome_predicates"));
                if (json.has("sample_background")) fields[3] = json.get("sample_background").getAsString();
            }
            case IE_MIXER -> {
                allow(json, Set.of("type", "result", "fluid", "inputs", "energy"), Set.of());
                outputs[0] = fluidResult(json.get("result"), registries);
                inputs[0] = fluidIn(json.get("fluid"));
                readPacked(json.getAsJsonArray("inputs"), inputs, chances, 1, 7, true, registries);
                fields[0] = integer(json.get("energy"));
            }
            case IE_REFINERY -> {
                allow(json, Set.of("type", "result", "input0", "energy"), Set.of("input1", "catalyst"));
                outputs[0] = fluidResult(json.get("result"), registries);
                inputs[0] = fluidIn(json.get("input0"));
                if (json.has("input1")) inputs[2] = fluidIn(json.get("input1"));
                if (json.has("catalyst")) inputs[1] = ingredient(json.get("catalyst"), registries);
                fields[0] = integer(json.get("energy"));
            }
            case IE_SAWMILL -> {
                allow(json, Set.of("type", "input", "result", "energy", "strippingSecondaries", "secondaryOutputs"),
                        Set.of("stripped"));
                inputs[0] = ingredient(json.get("input"), registries);
                outputs[0] = itemResult(json.get("result"), registries);
                fields[0] = integer(json.get("energy"));
                if (json.has("stripped")) outputs[1] = itemResult(json.get("stripped"), registries);
                readPacked(json.getAsJsonArray("strippingSecondaries"), outputs, chances, 2, 6, false, registries);
                readPacked(json.getAsJsonArray("secondaryOutputs"), outputs, chances, 6, 10, false, registries);
            }
            default -> throw new IllegalArgumentException("ie");
        }
        return finish(type, recipeId, inputs, outputs, chances, new String[]{"", "1", "", "1", "", "1", ""},
                fields, "1.0", json, registries);
    }

    private static RecipeEditorDraft finish(RecipeSnippetGenerator.Type type, String recipeId,
                                            HoveredIngredient[] inputs, HoveredIngredient[] outputs,
                                            double[] chances, String[] chemicals, String[] fields,
                                            String weight, JsonObject original, RegistryAccess registries) {
        if (!hasContent(type, inputs, outputs, chemicals, fields)) return null;
        double parsedWeight = Double.parseDouble(weight);
        var request = new NativeRecipeJson.Request(type, Arrays.asList(inputs), Arrays.asList(outputs), chances,
                200, 0, List.of(), 5, parsedWeight, chemicals, new String[12], fields, ones(), registries);
        if (!original.equals(NativeRecipeJson.create(request))) return null;
        RecipeEditorDraft.IngredientData[] savedIn = new RecipeEditorDraft.IngredientData[inputs.length];
        RecipeEditorDraft.IngredientData[] savedOut = new RecipeEditorDraft.IngredientData[outputs.length];
        for (int index = 0; index < inputs.length; index++) {
            savedIn[index] = RecipeEditorDraft.IngredientData.capture(inputs[index], registries);
        }
        for (int index = 0; index < outputs.length; index++) {
            savedOut[index] = RecipeEditorDraft.IngredientData.capture(outputs[index], registries);
        }
        return new RecipeEditorDraft(type.name(), recipeId, savedIn, savedOut, chances, "200", "5", weight,
                chemicals, new String[4], new String[12], fields, 0, new RecipeEditorDraft.AssemblyStepData[0],
                false, new String[0], -1, "", ones());
    }

    private static boolean hasContent(RecipeSnippetGenerator.Type type, HoveredIngredient[] inputs,
                                      HoveredIngredient[] outputs, String[] chemicals, String[] fields) {
        for (HoveredIngredient value : inputs) if (value != null) return true;
        for (HoveredIngredient value : outputs) if (value != null) return true;
        if (chemicals[0] != null && !chemicals[0].isBlank()) return true;
        if (chemicals[2] != null && !chemicals[2].isBlank()) return true;
        if (chemicals[4] != null && !chemicals[4].isBlank()) return true;
        if (type == RecipeSnippetGenerator.Type.MEK_ENERGY_CONVERSION && !chemicals[6].isBlank()) return true;
        return type == RecipeSnippetGenerator.Type.IE_GENERATOR_FUEL && fields[2] != null && !fields[2].isBlank();
    }

    private static void allow(JsonObject json, Set<String> required, Set<String> optional) {
        for (String key : required) if (!json.has(key)) throw new IllegalArgumentException(key);
        for (String key : json.keySet()) {
            if (!required.contains(key) && !optional.contains(key)) throw new IllegalArgumentException(key);
        }
    }

    private static void readPacked(JsonArray array, HoveredIngredient[] slots, double[] chances, int start,
                                   int end, boolean sized, RegistryAccess registries) {
        int slot = start;
        for (JsonElement element : array) {
            if (slot >= end) throw new IllegalArgumentException("packed");
            slots[slot] = sized ? ieSized(element, registries) : itemResult(element, registries);
            if (slots[slot] == null) throw new IllegalArgumentException("packed");
            chances[slot] = 1;
            slot++;
        }
    }

    private static void readWeighted(JsonArray array, HoveredIngredient[] slots, double[] chances, int start,
                                     int end, RegistryAccess registries) {
        int slot = start;
        for (JsonElement element : array) {
            if (slot >= end || !element.isJsonObject()) throw new IllegalArgumentException("weighted");
            JsonObject object = element.getAsJsonObject();
            allow(object, Set.of("output", "chance"), Set.of());
            slots[slot] = itemResult(object.get("output"), registries);
            if (slots[slot] == null) throw new IllegalArgumentException("weighted");
            chances[slot] = chance(object.get("chance"));
            slot++;
        }
    }

    private static void chemical(JsonObject json, String key, int index, boolean input, String[] chemicals) {
        JsonObject value = json.getAsJsonObject(key);
        String idKey = input ? "chemical" : "id";
        allow(value, Set.of(idKey, "amount"), Set.of());
        String id = value.get(idKey).getAsString();
        if (ResourceLocation.tryParse(id) == null) throw new IllegalArgumentException(key);
        long amount = value.get("amount").getAsLong();
        if (amount < 1) throw new IllegalArgumentException(key);
        chemicals[index] = id;
        chemicals[index + 1] = Long.toString(amount);
    }

    private static HoveredIngredient sized(JsonElement element, RegistryAccess registries) {
        return ingredient(element, registries);
    }

    private static HoveredIngredient ieSized(JsonElement element, RegistryAccess registries) {
        if (element == null || !element.isJsonObject()) return null;
        JsonObject object = element.getAsJsonObject();
        allow(object, Set.of("basePredicate", "count"), Set.of());
        HoveredIngredient value = ingredient(object.get("basePredicate"), registries);
        if (value == null) return null;
        int count = object.get("count").getAsInt();
        if (count < 1) return null;
        ItemStack stack = value.itemStack().copyWithCount(count);
        return value.isTag() ? HoveredIngredient.tag(stack, value.itemTag()) : HoveredIngredient.item(stack);
    }

    private static HoveredIngredient ingredient(JsonElement element, RegistryAccess registries) {
        if (element == null || !element.isJsonObject()) return null;
        JsonObject object = element.getAsJsonObject().deepCopy();
        int count = 1;
        if (object.has("count")) {
            JsonElement raw = object.remove("count");
            if (!raw.isJsonPrimitive() || !raw.getAsJsonPrimitive().isNumber()) return null;
            count = raw.getAsInt();
            if (count < 1) return null;
        }
        if (object.size() == 1 && object.has("tag") && object.get("tag").isJsonPrimitive()) {
            String tag = object.get("tag").getAsString();
            if (tag.startsWith("#")) tag = tag.substring(1);
            ItemStack preview = tagPreview(tag);
            if (preview.isEmpty()) return null;
            preview.setCount(count);
            return HoveredIngredient.tag(preview, tag);
        }
        var parsed = Ingredient.CODEC_NONEMPTY.parse(registries.createSerializationContext(JsonOps.INSTANCE), object);
        if (parsed.result().isEmpty()) return null;
        ItemStack[] matches = parsed.result().get().getItems();
        if (matches.length != 1) return null;
        return HoveredIngredient.item(matches[0].copyWithCount(count));
    }

    private static HoveredIngredient itemResult(JsonElement element, RegistryAccess registries) {
        if (element == null || !element.isJsonObject()) return null;
        ItemStack stack = ItemStack.CODEC.parse(registries.createSerializationContext(JsonOps.INSTANCE), element)
                .result().orElse(ItemStack.EMPTY);
        return stack.isEmpty() ? null : HoveredIngredient.item(stack);
    }

    private static HoveredIngredient fluidResult(JsonElement element, RegistryAccess registries) {
        if (element == null || !element.isJsonObject()) return null;
        FluidStack stack = FluidStack.CODEC.parse(registries.createSerializationContext(JsonOps.INSTANCE), element)
                .result().orElse(FluidStack.EMPTY);
        return stack.isEmpty() ? null : HoveredIngredient.fluid(stack);
    }

    private static HoveredIngredient fluidIn(JsonElement element) {
        if (element == null || !element.isJsonObject()) return null;
        JsonObject object = element.getAsJsonObject();
        allow(object, Set.of("fluid", "amount"), Set.of("type"));
        if (object.has("type") && !"fluid_stack".equals(object.get("type").getAsString())
                && !object.get("type").getAsString().endsWith("fluid_stack")) {
            throw new IllegalArgumentException("fluid");
        }
        return fluid(object.get("fluid").getAsString(), object.get("amount").getAsInt());
    }

    private static HoveredIngredient fluid(String id, int amount) {
        ResourceLocation parsed = ResourceLocation.tryParse(id);
        if (parsed == null || amount < 1 || !BuiltInRegistries.FLUID.containsKey(parsed)) return null;
        return HoveredIngredient.fluid(new FluidStack(BuiltInRegistries.FLUID.get(parsed), amount));
    }

    private static HoveredIngredient simpleItem(String id) {
        ResourceLocation parsed = ResourceLocation.tryParse(id);
        if (parsed == null || !BuiltInRegistries.ITEM.containsKey(parsed)) return null;
        return HoveredIngredient.item(new ItemStack(BuiltInRegistries.ITEM.get(parsed)));
    }

    private static HoveredIngredient blockItem(JsonObject wrapper) {
        allow(wrapper, Set.of("block"), Set.of());
        JsonObject block = wrapper.getAsJsonObject("block");
        allow(block, Set.of("id"), Set.of());
        ResourceLocation id = ResourceLocation.tryParse(block.get("id").getAsString());
        if (id == null || !BuiltInRegistries.BLOCK.containsKey(id)) return null;
        Item item = BuiltInRegistries.BLOCK.get(id).asItem();
        if (item == Items.AIR) return null;
        return HoveredIngredient.item(new ItemStack(item));
    }

    private static ItemStack tagPreview(String tag) {
        ResourceLocation id = ResourceLocation.tryParse(tag);
        if (id == null) return ItemStack.EMPTY;
        return BuiltInRegistries.ITEM.getTag(TagKey.create(net.minecraft.core.registries.Registries.ITEM, id))
                .flatMap(set -> set.stream().findFirst())
                .map(holder -> new ItemStack(holder.value()))
                .orElse(ItemStack.EMPTY);
    }

    private static String integer(JsonElement element) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("integer");
        }
        int value = element.getAsInt();
        if (value < 0) throw new IllegalArgumentException("integer");
        return Integer.toString(value);
    }

    private static String decimal(JsonElement element) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("decimal");
        }
        double value = element.getAsDouble();
        if (!Double.isFinite(value)) throw new IllegalArgumentException("decimal");
        return element.getAsString();
    }

    private static double chance(JsonElement element) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("chance");
        }
        double value = element.getAsDouble();
        if (!Double.isFinite(value) || value <= 0 || value > 1) throw new IllegalArgumentException("chance");
        return value;
    }

    private static String biomeList(JsonArray array) {
        List<String> ids = new ArrayList<>();
        for (JsonElement element : array) {
            if (!element.isJsonArray() || element.getAsJsonArray().size() != 1) {
                throw new IllegalArgumentException("biome");
            }
            JsonElement id = element.getAsJsonArray().get(0);
            if (!id.isJsonPrimitive() || ResourceLocation.tryParse(id.getAsString()) == null) {
                throw new IllegalArgumentException("biome");
            }
            ids.add(id.getAsString());
        }
        return String.join(",", ids);
    }

    private static String typeId(JsonObject json) {
        if (json == null || !json.has("type") || !json.get("type").isJsonPrimitive()) return "";
        return json.get("type").getAsString();
    }

    private static double[] ones() {
        double[] values = new double[32];
        Arrays.fill(values, 1);
        return values;
    }

    private static String[] blanks() {
        String[] values = new String[24];
        Arrays.fill(values, "");
        return values;
    }
}
