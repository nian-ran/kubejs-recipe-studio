package cn.howxu.kubejshandcopy;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.fluids.FluidStack;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Reconstructs editor drafts for staged recipes saved before draft snapshots were added. */
public final class RecipeEditorDraftRecovery {
    private RecipeEditorDraftRecovery() {
    }

    public static boolean canRecover(RecipeSnippetGenerator.Type type,
                                     RecipeDependencyModel.Definition definition) {
        return type != null && type != RecipeSnippetGenerator.Type.EXISTING && definition != null;
    }

    public static boolean canRecover(RecipeSnippetGenerator.Type type, String originalRecipeType,
                                     RecipeDependencyModel.Definition definition) {
        if (type == RecipeSnippetGenerator.Type.EXISTING) {
            if ("mmcr:machine_recipe".equals(originalRecipeType) && definition != null
                    && MiAddRecipeCompatibility.typeForPool(definition.type()) != null) return true;
            return definition != null && editorType(originalRecipeType, null) != null;
        }
        return canRecover(type, definition);
    }

    /** True when a staged row can be loaded back into the editor, including script blocks with no graph snapshot. */
    public static boolean canRecover(RecipeSnippetGenerator.Type type, String originalRecipeType,
                                     RecipeDependencyModel.Definition definition, String fragment) {
        if (canRecover(type, originalRecipeType, definition)) return true;
        RegistryAccess registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        JsonObject json = extractCustomRecipe(fragment);
        if (json == null) {
            try {
                return recover(type, originalRecipeType, "", definition, fragment, registries) != null;
            } catch (RuntimeException ignored) {
                return false;
            }
        }
        String jsonType = string(json, "type", "");
        // A type name alone is not enough: the restore button stays off unless the document
        // loads a complete form. Incomplete JSON and fields the editor does not model return null.
        if (AdditionalRecipeCompatibility.typeFor(jsonType, json) != null) {
            return AdditionalRecipeRecovery.recover(json, "", registries) != null;
        }
        if (DieselRecipeCompatibility.editorType(jsonType) != null) {
            return DieselRecipeCompatibility.recover(json, "", registries) != null;
        }
        if ("mmcr:machine_recipe".equals(jsonType)
                && MiAddRecipeCompatibility.typeForPool(string(json, "recipe_pool", "")) != null) {
            return MiAddRecipeCompatibility.recover(json, "", registries) != null;
        }
        if (CoreCustomRecipeRecovery.handles(json)) {
            return CoreCustomRecipeRecovery.recover(json, "", registries) != null;
        }
        try {
            return recover(type, originalRecipeType, "", definition, fragment, registries) != null;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    public static RecipeEditorDraft recover(RecipeSnippetGenerator.Type type, String recipeId,
                                            RecipeDependencyModel.Definition definition, String fragment,
                                            RegistryAccess registryAccess) {
        return recover(type, "", recipeId, definition, fragment, registryAccess);
    }

    public static RecipeEditorDraft recover(RecipeSnippetGenerator.Type stagedType, String originalRecipeType,
                                            String recipeId, RecipeDependencyModel.Definition definition,
                                            String fragment, RegistryAccess registryAccess) {
        JsonObject json = extractCustomRecipe(fragment);
        if (json != null && AdditionalRecipeCompatibility.typeFor(string(json, "type", ""), json) != null)
            return AdditionalRecipeRecovery.recover(json, recipeId, registryAccess);
        if (json != null && DieselRecipeCompatibility.editorType(string(json, "type", "")) != null)
            return DieselRecipeCompatibility.recover(json, recipeId, registryAccess);
        if (json != null && "mmcr:machine_recipe".equals(string(json, "type", ""))) {
            return MiAddRecipeCompatibility.recover(json, recipeId, registryAccess);
        }
        if (json != null && CoreCustomRecipeRecovery.handles(json)) {
            RecipeEditorDraft restored = CoreCustomRecipeRecovery.recover(json, recipeId, registryAccess);
            if (restored != null || definition == null) return restored;
        }
        if (json == null) {
            RecipeEditorDraft helper = recoverVanillaHelper(fragment, recipeId, registryAccess);
            if (helper != null) return helper;
        }
        RecipeSnippetGenerator.Type type = resolveEditorType(stagedType, originalRecipeType, json);
        if (type == null || type == RecipeSnippetGenerator.Type.EXISTING || registryAccess == null) {
            return null;
        }
        // Imported script blocks have no graph snapshot. The recipe JSON is enough to rebuild the editor.
        if (definition == null && json == null) return null;

        List<ItemStack> parsedInputs = extractStacks(fragment, "SizedIngredientWrapper.of", registryAccess, true);
        if (parsedInputs.isEmpty() && type == RecipeSnippetGenerator.Type.LYCHEE_ANVIL_CRAFTING) {
            parsedInputs = extractStacks(fragment, "Ingredient.of", registryAccess, false);
        }
        List<ItemStack> parsedOutputs = extractStacks(fragment, ".dropItem", registryAccess, false);
        if (parsedOutputs.isEmpty() && type == RecipeSnippetGenerator.Type.LYCHEE_ANVIL_CRAFTING) {
            parsedOutputs = extractStacks(fragment, "Item.of", registryAccess, false);
        }

        RecipeEditorDraft.IngredientData[] inputs = new RecipeEditorDraft.IngredientData[81];
        RecipeEditorDraft.IngredientData[] outputs = new RecipeEditorDraft.IngredientData[12];
        double[] chances = new double[12];
        Arrays.fill(chances, 1.0);
        restoreMaterials(definition == null ? List.of() : definition.inputs(), parsedInputs, inputs, registryAccess, chances);
        restoreMaterials(definition == null ? List.of() : definition.outputs(), parsedOutputs, outputs, registryAccess, chances);

        if (json != null && (type == RecipeSnippetGenerator.Type.SHAPED
                || type == RecipeSnippetGenerator.Type.CREATE_MECHANICAL)) {
            restoreShapedPattern(json, type, inputs, registryAccess);
            restoreSingleResult(json, outputs, registryAccess);
        } else if (json != null && type == RecipeSnippetGenerator.Type.EIDOLON_WORKTABLE) {
            restoreWorktablePattern(json, inputs, registryAccess);
            restoreSingleResult(json, outputs, registryAccess);
        } else if (json != null && type == RecipeSnippetGenerator.Type.SHAPELESS) {
            restoreJsonList(json.get("ingredients"), inputs, 0, registryAccess);
            restoreSingleResult(json, outputs, registryAccess);
        } else if (json != null && type == RecipeSnippetGenerator.Type.SMITHING) {
            restoreJsonFields(json, List.of("template", "base", "addition"), inputs, registryAccess);
            restoreSingleResult(json, outputs, registryAccess);
        } else if (json != null && type == RecipeSnippetGenerator.Type.LYCHEE_ITEM_EXPLODING) {
            restoreJsonList(json.get("item_in"), inputs, 0, registryAccess);
            restoreLycheePosts(json.get("post"), outputs, registryAccess);
        } else if (json != null && type == RecipeSnippetGenerator.Type.LYCHEE_ITEM_BURNING) {
            restoreJsonList(json.get("item_in"), inputs, 0, registryAccess);
            restoreLycheePosts(json.get("post"), outputs, registryAccess);
        } else if (json != null && List.of(RecipeSnippetGenerator.Type.SMELTING,
                RecipeSnippetGenerator.Type.BLASTING, RecipeSnippetGenerator.Type.SMOKING,
                RecipeSnippetGenerator.Type.STONECUTTING).contains(type)) {
            restoreJsonList(json.get("ingredient"), inputs, 0, registryAccess);
            restoreSingleResult(json, outputs, registryAccess);
        }
        if (json != null && (type == RecipeSnippetGenerator.Type.LYCHEE_ITEM_EXPLODING
                || type == RecipeSnippetGenerator.Type.LYCHEE_ITEM_BURNING)) {
            restoreJsonList(json.get("item_out"), outputs, 0, registryAccess);
        }

        String[] mekFields = {"", "1", "", "1", "", "1", ""};
        String[] lycheeFields = {"", "", "1", "1"};
        String[] eidolonFields = {"0", "1", "false", "", "", "", "", "", "0", "0", "0", "0"};
        String[] ieFields = new String[8];
        Arrays.fill(ieFields, "");
        double[] miInputChances = new double[13];
        Arrays.fill(miInputChances, 1.0);
        String cookingTime = json == null ? "200" : integerString(json, "cookingtime", integerString(json, "cooking_time", "200"));
        String loops = json == null ? "5" : integerString(json, "loops", "5");
        int heat = json == null ? 0 : switch (string(json, "heat_requirement", "").toLowerCase(java.util.Locale.ROOT)) {
            case "heated" -> 1;
            case "superheated" -> 2;
            default -> 0;
        };
        if (type == RecipeSnippetGenerator.Type.LYCHEE_ANVIL_CRAFTING && json != null) {
            lycheeFields[2] = integerString(json, "level_cost", "1");
            lycheeFields[3] = integerString(json, "material_cost", "1");
        }
        RecipeEditorDraft.AssemblyStepData[] assemblySteps = new RecipeEditorDraft.AssemblyStepData[0];
        if (json != null && type == RecipeSnippetGenerator.Type.CREATE_SEQUENCED_ASSEMBLY) {
            assemblySteps = restoreSequencedAssembly(json, inputs, outputs, chances, registryAccess);
            loops = integerString(json, "loops", loops);
        }
        if (isCreateProcessing(type)) {
            if (json == null || !restoreCreateProcessing(json, type, inputs, outputs, chances, registryAccess)) {
                return null;
            }
        }
        if (definition == null && !hasUsableSlots(inputs, outputs)) return null;
        return new RecipeEditorDraft(type.name(), recipeId, inputs, outputs, chances,
                cookingTime, loops, "1.0", mekFields, lycheeFields, eidolonFields, ieFields,
                heat, assemblySteps, false, new String[0], -1, "", miInputChances);
    }

    private static boolean hasUsableSlots(RecipeEditorDraft.IngredientData[] inputs,
                                          RecipeEditorDraft.IngredientData[] outputs) {
        return hasPresent(inputs) && hasPresent(outputs);
    }

    private static boolean hasPresent(RecipeEditorDraft.IngredientData[] values) {
        if (values == null) return false;
        for (RecipeEditorDraft.IngredientData value : values) {
            if (value != null) return true;
        }
        return false;
    }

    private static RecipeSnippetGenerator.Type resolveEditorType(RecipeSnippetGenerator.Type stagedType,
                                                                 String originalRecipeType, JsonObject json) {
        if (stagedType != null && stagedType != RecipeSnippetGenerator.Type.EXISTING) return stagedType;
        String jsonType = json == null ? "" : string(json, "type", "");
        RecipeSnippetGenerator.Type fromJson = editorType(jsonType, json);
        if (fromJson != null) return fromJson;
        return editorType(originalRecipeType, null);
    }

    /** Create pressing, mixing, crushing, and the other basin or single-item processors. */
    private static boolean isCreateProcessing(RecipeSnippetGenerator.Type type) {
        return switch (type) {
            case CREATE_PRESSING, CREATE_COMPACTING, CREATE_MIXING, CREATE_BASIN, CREATE_CRUSHING,
                    CREATE_CUTTING, CREATE_MILLING, CREATE_SPLASHING -> true;
            default -> false;
        };
    }

    private static boolean createProcessingRestorable(JsonObject json, RecipeSnippetGenerator.Type type) {
        RegistryAccess registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        return restoreCreateProcessing(json, type, new RecipeEditorDraft.IngredientData[81],
                new RecipeEditorDraft.IngredientData[12], new double[12], registries);
    }

    /**
     * Rebuilds editor slots from Create processing JSON. Returns false when the document cannot be
     * represented without dropping or inventing an ingredient, result, chance, or heat value.
     */
    private static boolean restoreCreateProcessing(JsonObject json, RecipeSnippetGenerator.Type type,
                                                   RecipeEditorDraft.IngredientData[] inputs,
                                                   RecipeEditorDraft.IngredientData[] outputs, double[] chances,
                                                   RegistryAccess registryAccess) {
        if (json == null || registryAccess == null || !createProcessingKeys(json, type)) return false;
        if (!(json.get("ingredients") instanceof JsonArray ingredients) || ingredients.isEmpty()) return false;
        if (!(json.get("results") instanceof JsonArray results) || results.isEmpty()) return false;
        boolean basin = isCreateBasin(type);
        List<HoveredIngredient> itemInputs = new ArrayList<>();
        List<HoveredIngredient> fluidInputs = new ArrayList<>();
        for (JsonElement raw : ingredients) {
            JsonElement element = singleChoice(raw);
            if (element == null) return false;
            if (isFluidValue(element, true)) {
                if (!basin) return false;
                HoveredIngredient fluid = decodeProcessingFluid(element.getAsJsonObject());
                if (fluid == null) return false;
                fluidInputs.add(fluid);
            } else {
                HoveredIngredient item = decodeProcessingItem(element, registryAccess, true);
                if (item == null) return false;
                mergeStackedItem(itemInputs, item);
            }
        }
        List<HoveredIngredient> itemOutputs = new ArrayList<>();
        List<HoveredIngredient> fluidOutputs = new ArrayList<>();
        List<Double> itemChances = new ArrayList<>();
        for (JsonElement raw : results) {
            JsonElement element = singleChoice(raw);
            if (element == null || !element.isJsonObject()) return false;
            JsonObject object = element.getAsJsonObject();
            if (isFluidValue(object, false)) {
                if (!basin || object.has("chance")) return false;
                HoveredIngredient fluid = decodeProcessingFluid(object);
                if (fluid == null) return false;
                fluidOutputs.add(fluid);
            } else {
                double chance = 1.0;
                if (object.has("chance")) {
                    JsonElement value = object.get("chance");
                    if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) return false;
                    chance = value.getAsDouble();
                    if (!Double.isFinite(chance) || chance <= 0 || chance > 1) return false;
                }
                HoveredIngredient item = decodeProcessingItem(object, registryAccess, false);
                if (item == null) return false;
                itemOutputs.add(item);
                itemChances.add(chance);
            }
        }
        if (itemInputs.size() > itemInputSlots(type) || fluidInputs.size() > (basin ? 2 : 0)) return false;
        if (itemOutputs.size() > itemOutputSlots(type) || fluidOutputs.size() > (basin ? 2 : 0)) return false;
        if (itemInputs.isEmpty() && fluidInputs.isEmpty()) return false;
        if (itemOutputs.isEmpty() && fluidOutputs.isEmpty()) return false;
        Arrays.fill(inputs, null);
        Arrays.fill(outputs, null);
        Arrays.fill(chances, 1.0);
        for (int index = 0; index < itemInputs.size(); index++) {
            inputs[index] = RecipeEditorDraft.IngredientData.capture(itemInputs.get(index), registryAccess);
        }
        for (int index = 0; index < fluidInputs.size(); index++) {
            inputs[9 + index] = RecipeEditorDraft.IngredientData.capture(fluidInputs.get(index), registryAccess);
        }
        for (int index = 0; index < itemOutputs.size(); index++) {
            outputs[index] = RecipeEditorDraft.IngredientData.capture(itemOutputs.get(index), registryAccess);
            chances[index] = itemChances.get(index);
        }
        for (int index = 0; index < fluidOutputs.size(); index++) {
            outputs[4 + index] = RecipeEditorDraft.IngredientData.capture(fluidOutputs.get(index), registryAccess);
        }
        return true;
    }

    private static boolean createProcessingKeys(JsonObject json, RecipeSnippetGenerator.Type type) {
        for (String key : json.keySet()) {
            if (key.equals("type") || key.equals("ingredients") || key.equals("results")) continue;
            if (isCreateBasin(type) && key.equals("heat_requirement")) {
                String heat = string(json, "heat_requirement", "");
                if (!heat.equals("none") && !heat.equals("heated") && !heat.equals("superheated")) return false;
                continue;
            }
            return false;
        }
        return true;
    }

    private static boolean isCreateBasin(RecipeSnippetGenerator.Type type) {
        return type == RecipeSnippetGenerator.Type.CREATE_COMPACTING
                || type == RecipeSnippetGenerator.Type.CREATE_MIXING
                || type == RecipeSnippetGenerator.Type.CREATE_BASIN;
    }

    private static int itemInputSlots(RecipeSnippetGenerator.Type type) {
        return isCreateBasin(type) ? 9 : 1;
    }

    private static int itemOutputSlots(RecipeSnippetGenerator.Type type) {
        return switch (type) {
            case CREATE_PRESSING -> 2;
            case CREATE_CRUSHING -> 7;
            case CREATE_CUTTING, CREATE_MILLING -> 4;
            case CREATE_SPLASHING -> 12;
            case CREATE_COMPACTING, CREATE_MIXING, CREATE_BASIN -> 4;
            default -> 0;
        };
    }

    private static JsonElement singleChoice(JsonElement element) {
        if (element == null || element.isJsonNull()) return null;
        if (!element.isJsonArray()) return element;
        JsonArray choices = element.getAsJsonArray();
        return choices.size() == 1 ? choices.get(0) : null;
    }

    private static boolean isFluidValue(JsonElement element, boolean ingredient) {
        if (!element.isJsonObject()) return false;
        JsonObject object = element.getAsJsonObject();
        String valueType = string(object, "type", "");
        if (valueType.endsWith("fluid_stack")) return true;
        if (ingredient) return object.has("fluid") && !object.has("item") && !object.has("tag");
        return object.has("amount") && !object.has("item") && !object.has("tag") && !object.has("count");
    }

    private static HoveredIngredient decodeProcessingFluid(JsonObject object) {
        for (String key : object.keySet()) {
            if (!Set.of("type", "fluid", "id", "amount", "components").contains(key)) return null;
        }
        if (object.has("components") && object.get("components").isJsonObject()
                && !object.getAsJsonObject("components").isEmpty()) return null;
        JsonElement idElement = object.has("fluid") ? object.get("fluid") : object.get("id");
        if (idElement == null || !idElement.isJsonPrimitive() || !object.has("amount")
                || !object.get("amount").isJsonPrimitive() || !object.get("amount").getAsJsonPrimitive().isNumber()) {
            return null;
        }
        ResourceLocation id = ResourceLocation.tryParse(idElement.getAsString());
        int amount = object.get("amount").getAsInt();
        if (id == null || amount < 1 || !BuiltInRegistries.FLUID.containsKey(id)) return null;
        return HoveredIngredient.fluid(new FluidStack(BuiltInRegistries.FLUID.get(id), amount));
    }

    private static HoveredIngredient decodeProcessingItem(JsonElement element, RegistryAccess registryAccess,
                                                          boolean ingredient) {
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            ItemStack stack = firstItemStack(element, registryAccess);
            return stack.isEmpty() ? null : HoveredIngredient.item(stack);
        }
        if (!element.isJsonObject()) return null;
        JsonObject object = element.getAsJsonObject();
        if (object.has("tag")) {
            if (object.size() != 1 || !object.get("tag").isJsonPrimitive()) return null;
            String tag = object.get("tag").getAsString();
            ItemStack stack = firstTagStack(tag);
            if (stack.isEmpty()) return null;
            return HoveredIngredient.tag(stack, tag.startsWith("#") ? tag.substring(1) : tag);
        }
        Set<String> allowed = ingredient
                ? Set.of("item", "id", "count", "components")
                : Set.of("item", "id", "count", "components", "chance");
        for (String key : object.keySet()) if (!allowed.contains(key)) return null;
        if (!object.has("item") && !object.has("id")) return null;
        JsonObject copy = object.deepCopy();
        copy.remove("chance");
        ItemStack stack = firstItemStack(copy, registryAccess);
        return stack.isEmpty() ? null : HoveredIngredient.item(stack);
    }

    private static void mergeStackedItem(List<HoveredIngredient> items, HoveredIngredient next) {
        if (!items.isEmpty()) {
            HoveredIngredient last = items.get(items.size() - 1);
            if (sameStackedItem(last, next)) {
                ItemStack grown = last.itemStack().copy();
                grown.setCount(last.itemStack().getCount() + next.itemStack().getCount());
                items.set(items.size() - 1, last.isTag()
                        ? HoveredIngredient.tag(grown, last.itemTag()) : HoveredIngredient.item(grown));
                return;
            }
        }
        items.add(next);
    }

    private static boolean sameStackedItem(HoveredIngredient left, HoveredIngredient right) {
        if (left.isTag() != right.isTag()) return false;
        if (left.isTag() && !left.itemTag().equals(right.itemTag())) return false;
        if (!BuiltInRegistries.ITEM.getKey(left.itemStack().getItem())
                .equals(BuiltInRegistries.ITEM.getKey(right.itemStack().getItem()))) return false;
        return left.itemStack().getComponents().equals(right.itemStack().getComponents());
    }

    /** Restores Create sequenced assembly from native {@code event.custom} JSON, including every step. */
    private static RecipeEditorDraft.AssemblyStepData[] restoreSequencedAssembly(
            JsonObject json, RecipeEditorDraft.IngredientData[] inputs,
            RecipeEditorDraft.IngredientData[] outputs, double[] chances, RegistryAccess registryAccess) {
        Arrays.fill(inputs, null);
        ItemStack ingredient = firstItemStack(json.get("ingredient"), registryAccess);
        if (!ingredient.isEmpty()) inputs[0] = RecipeEditorDraft.IngredientData.capture(
                HoveredIngredient.item(ingredient), registryAccess);
        ItemStack transitional = firstItemStack(json.get("transitional_item"), registryAccess);
        if (!transitional.isEmpty()) inputs[1] = RecipeEditorDraft.IngredientData.capture(
                HoveredIngredient.item(transitional), registryAccess);
        if (json.get("results") instanceof JsonArray results) {
            Arrays.fill(outputs, null);
            Arrays.fill(chances, 1.0);
            int slot = 0;
            for (JsonElement result : results) {
                if (slot >= outputs.length) break;
                ItemStack stack = firstItemStack(result, registryAccess);
                if (stack.isEmpty()) continue;
                outputs[slot] = RecipeEditorDraft.IngredientData.capture(
                        HoveredIngredient.item(stack), registryAccess);
                if (result.isJsonObject() && result.getAsJsonObject().has("chance")
                        && result.getAsJsonObject().get("chance").isJsonPrimitive()) {
                    chances[slot] = result.getAsJsonObject().get("chance").getAsDouble();
                }
                slot++;
            }
        }
        if (!(json.get("sequence") instanceof JsonArray sequence)) {
            return new RecipeEditorDraft.AssemblyStepData[0];
        }
        List<RecipeEditorDraft.AssemblyStepData> steps = new ArrayList<>();
        for (JsonElement raw : sequence) {
            if (!raw.isJsonObject()) continue;
            JsonObject step = raw.getAsJsonObject();
            String stepType = string(step, "type", "");
            if (!stepType.startsWith("create:")) continue;
            String operation = stepType.substring("create:".length()).toUpperCase(java.util.Locale.ROOT);
            try {
                SequencedAssemblyStep.Operation.valueOf(operation);
            } catch (IllegalArgumentException ignored) {
                continue;
            }
            RecipeEditorDraft.IngredientData stepIngredient = null;
            if (step.get("ingredients") instanceof JsonArray ingredients && ingredients.size() > 1) {
                JsonElement extra = ingredients.get(1);
                if ("FILLING".equals(operation)) {
                    FluidStack fluid = firstFluid(extra);
                    if (!fluid.isEmpty()) stepIngredient = RecipeEditorDraft.IngredientData.capture(
                            HoveredIngredient.fluid(fluid), registryAccess);
                } else {
                    ItemStack stack = firstItemStack(extra, registryAccess);
                    if (!stack.isEmpty()) stepIngredient = RecipeEditorDraft.IngredientData.capture(
                            HoveredIngredient.item(stack), registryAccess);
                }
            }
            steps.add(new RecipeEditorDraft.AssemblyStepData(operation, stepIngredient));
        }
        return steps.toArray(RecipeEditorDraft.AssemblyStepData[]::new);
    }

    private static FluidStack firstFluid(JsonElement element) {
        if (element == null || !element.isJsonObject()) return FluidStack.EMPTY;
        JsonObject object = element.getAsJsonObject();
        JsonElement idElement = object.has("fluid") ? object.get("fluid") : object.get("id");
        if (idElement == null || !idElement.isJsonPrimitive()) return FluidStack.EMPTY;
        ResourceLocation id = ResourceLocation.tryParse(idElement.getAsString());
        if (id == null || !BuiltInRegistries.FLUID.containsKey(id)) return FluidStack.EMPTY;
        int amount = 1000;
        if (object.has("amount") && object.get("amount").isJsonPrimitive() && object.get("amount").getAsJsonPrimitive().isNumber()) {
            amount = Math.max(1, object.get("amount").getAsInt());
        }
        return new FluidStack(BuiltInRegistries.FLUID.get(id), amount);
    }

    private static RecipeSnippetGenerator.Type editorType(String recipeType, JsonObject json) {
        if (recipeType == null) return null;
        var additionalType = AdditionalRecipeCompatibility.typeFor(recipeType, json);
        if (additionalType != null) return additionalType;
        var dieselType = DieselRecipeCompatibility.editorType(recipeType);
        if (dieselType != null) return dieselType;
        return switch (recipeType) {
            case "minecraft:crafting_shaped" -> RecipeSnippetGenerator.Type.SHAPED;
            case "minecraft:crafting_shapeless" -> RecipeSnippetGenerator.Type.SHAPELESS;
            case "minecraft:smelting" -> RecipeSnippetGenerator.Type.SMELTING;
            case "minecraft:blasting" -> RecipeSnippetGenerator.Type.BLASTING;
            case "minecraft:smoking" -> RecipeSnippetGenerator.Type.SMOKING;
            case "minecraft:stonecutting" -> RecipeSnippetGenerator.Type.STONECUTTING;
            case "minecraft:smithing_transform" -> RecipeSnippetGenerator.Type.SMITHING;
            case "create:pressing" -> RecipeSnippetGenerator.Type.CREATE_PRESSING;
            case "create:sequenced_assembly" -> RecipeSnippetGenerator.Type.CREATE_SEQUENCED_ASSEMBLY;
            case "create:compacting" -> RecipeSnippetGenerator.Type.CREATE_COMPACTING;
            case "create:mechanical_crafting" -> RecipeSnippetGenerator.Type.CREATE_MECHANICAL;
            case "create:mixing" -> RecipeSnippetGenerator.Type.CREATE_MIXING;
            case "create:basin" -> RecipeSnippetGenerator.Type.CREATE_BASIN;
            case "create:crushing" -> RecipeSnippetGenerator.Type.CREATE_CRUSHING;
            case "create:cutting" -> RecipeSnippetGenerator.Type.CREATE_CUTTING;
            case "create:milling" -> RecipeSnippetGenerator.Type.CREATE_MILLING;
            case "create:splashing" -> RecipeSnippetGenerator.Type.CREATE_SPLASHING;
            case "mekanism:crushing" -> RecipeSnippetGenerator.Type.MEK_CRUSHING;
            case "mekanism:enriching" -> RecipeSnippetGenerator.Type.MEK_ENRICHING;
            case "mekanism:smelting" -> RecipeSnippetGenerator.Type.MEK_SMELTING;
            case "mekanism:combining" -> RecipeSnippetGenerator.Type.MEK_COMBINING;
            case "immersiveengineering:alloy" -> RecipeSnippetGenerator.Type.IE_ALLOY;
            case "lychee:item_exploding" -> RecipeSnippetGenerator.Type.LYCHEE_ITEM_EXPLODING;
            case "lychee:item_burning" -> RecipeSnippetGenerator.Type.LYCHEE_ITEM_BURNING;
            case "lychee:anvil_crafting" -> RecipeSnippetGenerator.Type.LYCHEE_ANVIL_CRAFTING;
            case "eidolon_repraised:worktable" -> RecipeSnippetGenerator.Type.EIDOLON_WORKTABLE;
            default -> null;
        };
    }

    private static JsonObject extractCustomRecipe(String fragment) {
        if (fragment == null) return null;
        int call = fragment.indexOf("event.custom(");
        if (call < 0) return null;
        int open = fragment.indexOf('(', call);
        int close = matchingParen(fragment, open);
        if (close < 0) return null;
        try {
            JsonElement parsed = JsonParser.parseString(fragment.substring(open + 1, close).trim());
            return parsed.isJsonObject() ? parsed.getAsJsonObject() : null;
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static void restoreSingleResult(JsonObject json, RecipeEditorDraft.IngredientData[] outputs,
                                            RegistryAccess registryAccess) {
        if (outputs.length == 0) return;
        ItemStack result = firstItemStack(json.get("result"), registryAccess);
        if (result.isEmpty()) return;
        outputs[0] = RecipeEditorDraft.IngredientData.capture(HoveredIngredient.item(result), registryAccess);
    }

    private static void restoreShapedPattern(JsonObject json, RecipeSnippetGenerator.Type type,
                                             RecipeEditorDraft.IngredientData[] target,
                                             RegistryAccess registryAccess) {
        if (!(json.get("pattern") instanceof JsonArray pattern) || !(json.get("key") instanceof JsonObject keys)) return;
        int grid = type == RecipeSnippetGenerator.Type.CREATE_MECHANICAL ? 9 : 3;
        java.util.Arrays.fill(target, null);
        for (int row = 0; row < Math.min(grid, pattern.size()); row++) {
            if (!pattern.get(row).isJsonPrimitive()) continue;
            String line = pattern.get(row).getAsString();
            for (int column = 0; column < Math.min(grid, line.length()); column++) {
                JsonElement ingredient = keys.get(String.valueOf(line.charAt(column)));
                HoveredIngredient value = ingredientFromJson(ingredient, registryAccess);
                if (value != null) target[row * grid + column] = RecipeEditorDraft.IngredientData.capture(
                        value, registryAccess);
            }
        }
    }

    private static void restoreWorktablePattern(JsonObject json, RecipeEditorDraft.IngredientData[] target,
                                                RegistryAccess registryAccess) {
        if (!(json.get("pattern") instanceof JsonArray pattern) || !(json.get("key") instanceof JsonObject keys)) return;
        java.util.Arrays.fill(target, null);
        for (int row = 0; row < Math.min(3, pattern.size()); row++) {
            if (!pattern.get(row).isJsonPrimitive()) continue;
            String line = pattern.get(row).getAsString();
            for (int column = 0; column < Math.min(3, line.length()); column++) {
                JsonElement ingredient = keys.get(String.valueOf(line.charAt(column)));
                HoveredIngredient value = ingredientFromJson(ingredient, registryAccess);
                if (value != null) target[row * 3 + column] = RecipeEditorDraft.IngredientData.capture(
                        value, registryAccess);
            }
        }
        JsonElement reagentsValue = json.get("reagents");
        if (reagentsValue instanceof JsonArray reagents) {
            int index = 0;
            for (JsonElement row : reagents) {
                if (!row.isJsonPrimitive()) continue;
                String symbols = row.getAsString();
                for (int column = 0; column < symbols.length() && index < 4; column++) {
                    char symbol = symbols.charAt(column);
                    if (symbol != ' ') {
                        HoveredIngredient value = ingredientFromJson(keys.get(String.valueOf(symbol)), registryAccess);
                        if (value != null) target[9 + index] = RecipeEditorDraft.IngredientData.capture(
                                value, registryAccess);
                    }
                    index++;
                }
                if (index >= 4) break;
            }
        }
    }

    private static void restoreJsonFields(JsonObject json, List<String> fields,
                                          RecipeEditorDraft.IngredientData[] target,
                                          RegistryAccess registryAccess) {
        java.util.Arrays.fill(target, null);
        int index = 0;
        for (String field : fields) {
            if (index >= target.length) break;
            if (json.has(field)) {
                HoveredIngredient value = ingredientFromJson(json.get(field), registryAccess);
                if (value != null) target[index] = RecipeEditorDraft.IngredientData.capture(value, registryAccess);
            }
            index++;
        }
    }

    private static void restoreJsonList(JsonElement value, RecipeEditorDraft.IngredientData[] target,
                                        int firstSlot, RegistryAccess registryAccess) {
        if (value == null || value.isJsonNull()) return;
        java.util.Arrays.fill(target, null);
        List<JsonElement> elements = value.isJsonArray() ? value.getAsJsonArray().asList() : List.of(value);
        int slot = firstSlot;
        for (JsonElement element : elements) {
            if (slot >= target.length) break;
            HoveredIngredient ingredient = ingredientFromJson(element, registryAccess);
            if (ingredient != null) target[slot] = RecipeEditorDraft.IngredientData.capture(ingredient, registryAccess);
            slot++;
        }
    }

    private static void restoreLycheePosts(JsonElement value, RecipeEditorDraft.IngredientData[] target,
                                          RegistryAccess registryAccess) {
        List<JsonElement> items = new ArrayList<>();
        collectLycheePostItems(value, items);
        if (items.isEmpty()) return;
        java.util.Arrays.fill(target, null);
        for (int slot = 0; slot < Math.min(target.length, items.size()); slot++) {
            ItemStack stack = firstItemStack(items.get(slot), registryAccess);
            if (!stack.isEmpty()) target[slot] = RecipeEditorDraft.IngredientData.capture(
                    HoveredIngredient.item(stack), registryAccess);
        }
    }

    private static void collectLycheePostItems(JsonElement value, List<JsonElement> target) {
        if (value == null || value.isJsonNull()) return;
        if (value.isJsonArray()) {
            for (JsonElement child : value.getAsJsonArray()) collectLycheePostItems(child, target);
            return;
        }
        if (!value.isJsonObject()) return;
        JsonObject object = value.getAsJsonObject();
        String actionType = string(object, "type", "");
        if (actionType.endsWith("drop_item") || actionType.equals("drop_item")) {
            JsonElement item = object.has("item") ? object.get("item")
                    : object.has("stack") ? object.get("stack") : object.get("output");
            if (item != null) target.add(item);
            return;
        }
        for (String key : List.of("post", "actions", "children")) {
            if (object.has(key)) collectLycheePostItems(object.get(key), target);
        }
    }

    private static final List<String> VANILLA_HELPERS = List.of(
            "shaped", "shapeless", "smelting", "blasting", "smoking", "stonecutting", "smithing");

    private static RecipeEditorDraft recoverVanillaHelper(String fragment, String recipeId,
                                                          RegistryAccess registryAccess) {
        if (fragment == null || registryAccess == null) return null;
        String method = null;
        int found = -1;
        for (String name : VANILLA_HELPERS) {
            String token = "event." + name + "(";
            int at = fragment.indexOf(token);
            if (at >= 0 && (found < 0 || at < found)) {
                found = at;
                method = name;
            }
        }
        if (method == null) return null;
        int open = fragment.indexOf('(', found);
        int close = matchingParen(fragment, open);
        if (close < 0) return null;
        List<String> args = splitArguments(fragment.substring(open + 1, close));
        Chain chain = readChain(fragment, close + 1);
        String id = recipeId == null || recipeId.isBlank() ? chain.id() : recipeId;
        RecipeEditorDraft.IngredientData[] inputs = new RecipeEditorDraft.IngredientData[81];
        RecipeEditorDraft.IngredientData[] outputs = new RecipeEditorDraft.IngredientData[12];
        double[] chances = new double[12];
        Arrays.fill(chances, 1.0);
        RecipeSnippetGenerator.Type type;
        String cookingTime = chain.cookingTime() == null ? "200" : chain.cookingTime();
        switch (method) {
            case "shaped" -> {
                if (args.size() < 3) return null;
                if (!storeIngredient(outputs, 0, ingredientFromExpression(args.get(0), registryAccess), registryAccess)) {
                    return null;
                }
                if (!restoreHelperShaped(args.get(1), args.get(2), inputs, registryAccess) || !hasPresent(inputs)) {
                    return null;
                }
                type = RecipeSnippetGenerator.Type.SHAPED;
            }
            case "shapeless" -> {
                if (args.size() < 2) return null;
                if (!storeIngredient(outputs, 0, ingredientFromExpression(args.get(0), registryAccess), registryAccess)) {
                    return null;
                }
                List<String> ingredients = parseJsArray(args.get(1));
                int slot = 0;
                for (String ingredient : ingredients) {
                    if (slot >= 9) break;
                    if (storeIngredient(inputs, slot, ingredientFromExpression(ingredient, registryAccess), registryAccess)) {
                        slot++;
                    }
                }
                if (slot == 0) return null;
                type = RecipeSnippetGenerator.Type.SHAPELESS;
            }
            case "smelting", "blasting", "smoking", "stonecutting" -> {
                if (args.size() < 2) return null;
                if (!storeIngredient(outputs, 0, ingredientFromExpression(args.get(0), registryAccess), registryAccess)
                        || !storeIngredient(inputs, 0, ingredientFromExpression(args.get(1), registryAccess), registryAccess)) {
                    return null;
                }
                type = switch (method) {
                    case "smelting" -> RecipeSnippetGenerator.Type.SMELTING;
                    case "blasting" -> RecipeSnippetGenerator.Type.BLASTING;
                    case "smoking" -> RecipeSnippetGenerator.Type.SMOKING;
                    default -> RecipeSnippetGenerator.Type.STONECUTTING;
                };
            }
            case "smithing" -> {
                if (args.size() < 4) return null;
                if (!storeIngredient(outputs, 0, ingredientFromExpression(args.get(0), registryAccess), registryAccess)) {
                    return null;
                }
                for (int index = 0; index < 3; index++) {
                    if (!storeIngredient(inputs, index, ingredientFromExpression(args.get(index + 1), registryAccess), registryAccess)) {
                        return null;
                    }
                }
                type = RecipeSnippetGenerator.Type.SMITHING;
            }
            default -> {
                return null;
            }
        }
        String[] mekFields = {"", "1", "", "1", "", "1", ""};
        String[] lycheeFields = {"", "", "1", "1"};
        String[] eidolonFields = {"0", "1", "false", "", "", "", "", "", "0", "0", "0", "0"};
        String[] ieFields = new String[8];
        Arrays.fill(ieFields, "");
        double[] miInputChances = new double[13];
        Arrays.fill(miInputChances, 1.0);
        return new RecipeEditorDraft(type.name(), id, inputs, outputs, chances,
                cookingTime, "5", "1.0", mekFields, lycheeFields, eidolonFields, ieFields,
                0, new RecipeEditorDraft.AssemblyStepData[0], false, new String[0], -1, "", miInputChances);
    }

    private static boolean restoreHelperShaped(String rowsRaw, String keysRaw,
                                               RecipeEditorDraft.IngredientData[] target,
                                               RegistryAccess registryAccess) {
        List<String> rows = parseJsArray(rowsRaw);
        Map<String, String> keys = parseJsObject(keysRaw);
        if (rows.isEmpty() || keys.isEmpty()) return false;
        Arrays.fill(target, null);
        for (int row = 0; row < Math.min(3, rows.size()); row++) {
            String rawRow = rows.get(row).trim();
            String line = stringLiteral(rawRow);
            if (line == null) line = rawRow;
            for (int column = 0; column < Math.min(3, line.length()); column++) {
                String symbol = String.valueOf(line.charAt(column));
                if (symbol.isBlank() || !keys.containsKey(symbol)) continue;
                storeIngredient(target, row * 3 + column,
                        ingredientFromExpression(keys.get(symbol), registryAccess), registryAccess);
            }
        }
        return true;
    }

    private static boolean storeIngredient(RecipeEditorDraft.IngredientData[] target, int slot,
                                           HoveredIngredient value, RegistryAccess registryAccess) {
        if (value == null || slot < 0 || slot >= target.length) return false;
        RecipeEditorDraft.IngredientData captured = RecipeEditorDraft.IngredientData.capture(value, registryAccess);
        if (captured == null) return false;
        target[slot] = captured;
        return true;
    }

    private static List<String> parseJsArray(String raw) {
        if (raw == null) return List.of();
        String body = raw.trim();
        if (body.startsWith("[") && body.endsWith("]") && body.length() >= 2) {
            body = body.substring(1, body.length() - 1);
        }
        List<String> values = new ArrayList<>();
        for (String part : splitArguments(body)) {
            if (!part.isBlank()) values.add(part);
        }
        return values;
    }

    private static Map<String, String> parseJsObject(String raw) {
        Map<String, String> values = new LinkedHashMap<>();
        if (raw == null) return values;
        String body = raw.trim();
        if (body.startsWith("{") && body.endsWith("}") && body.length() >= 2) {
            body = body.substring(1, body.length() - 1);
        }
        for (String part : splitArguments(body)) {
            int colon = topLevelColon(part);
            if (colon < 0) continue;
            String key = part.substring(0, colon).trim();
            String value = part.substring(colon + 1).trim();
            String literal = stringLiteral(key);
            if (literal != null) key = literal;
            if (!key.isEmpty()) values.put(key, value);
        }
        return values;
    }

    private static int topLevelColon(String text) {
        char quote = 0;
        boolean escaped = false;
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            if (quote != 0) {
                if (escaped) escaped = false;
                else if (character == '\\') escaped = true;
                else if (character == quote) quote = 0;
                continue;
            }
            if (character == '\'' || character == '"' || character == '`') quote = character;
            else if (character == ':') return index;
        }
        return -1;
    }

    private static Chain readChain(String fragment, int start) {
        String id = "";
        String cookingTime = null;
        int index = start;
        while (index < fragment.length()) {
            char character = fragment.charAt(index);
            if (Character.isWhitespace(character) || character == ';') {
                index++;
                continue;
            }
            if (character != '.') break;
            int nameStart = index + 1;
            int nameEnd = nameStart;
            while (nameEnd < fragment.length() && Character.isJavaIdentifierPart(fragment.charAt(nameEnd))) nameEnd++;
            if (nameEnd == nameStart) break;
            int open = fragment.indexOf('(', nameEnd);
            if (open < 0) break;
            int close = matchingParen(fragment, open);
            if (close < 0) break;
            String name = fragment.substring(nameStart, nameEnd);
            List<String> args = splitArguments(fragment.substring(open + 1, close));
            if ("id".equals(name) && !args.isEmpty()) {
                String literal = stringLiteral(args.getFirst().trim());
                if (literal != null) id = literal;
            } else if ("cookingTime".equals(name) && !args.isEmpty()) {
                try {
                    cookingTime = Integer.toString(Math.max(1, Integer.parseInt(args.getFirst().trim())));
                } catch (NumberFormatException ignored) {
                }
            }
            index = close + 1;
        }
        return new Chain(id, cookingTime);
    }

    private static HoveredIngredient ingredientFromJson(JsonElement element, RegistryAccess registryAccess) {
        if (element == null || element.isJsonNull()) return null;
        if (element.isJsonArray()) {
            for (JsonElement choice : element.getAsJsonArray()) {
                HoveredIngredient value = ingredientFromJson(choice, registryAccess);
                if (value != null) return value;
            }
            return null;
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            String value = element.getAsString();
            if (value.startsWith("#")) return tagIngredient(value);
            ItemStack stack = firstItemStack(element, registryAccess);
            return stack.isEmpty() ? null : HoveredIngredient.item(stack);
        }
        if (element.isJsonObject()) {
            JsonElement tag = element.getAsJsonObject().get("tag");
            if (tag != null && tag.isJsonPrimitive() && tag.getAsJsonPrimitive().isString()
                    && !element.getAsJsonObject().has("item") && !element.getAsJsonObject().has("id")) {
                return tagIngredient(tag.getAsString());
            }
        }
        ItemStack stack = firstItemStack(element, registryAccess);
        return stack.isEmpty() ? null : HoveredIngredient.item(stack);
    }

    private static HoveredIngredient ingredientFromExpression(String raw, RegistryAccess registryAccess) {
        if (raw == null) return null;
        String value = raw.trim();
        if (value.isEmpty()) return null;
        String unquoted = stringLiteral(value);
        if (unquoted != null && unquoted.startsWith("#")) return tagIngredient(unquoted);
        ItemExpression expression = itemExpression(value);
        if (expression != null) {
            String item = expression.value();
            if (item.startsWith("#")) return tagIngredient(item);
            ItemStack stack = parseKubeJsItem(item, registryAccess);
            if (stack.isEmpty()) {
                ResourceLocation id = ResourceLocation.tryParse(item);
                if (id != null && BuiltInRegistries.ITEM.containsKey(id)) {
                    stack = new ItemStack(BuiltInRegistries.ITEM.get(id));
                }
            }
            if (stack.isEmpty()) return null;
            if (expression.count() != null && !hasCountPrefix(item)) stack.setCount(expression.count());
            return HoveredIngredient.item(stack);
        }
        try {
            return ingredientFromJson(JsonParser.parseString(value), registryAccess);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static HoveredIngredient tagIngredient(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String tag = raw.startsWith("#") ? raw.substring(1) : raw;
        if (ResourceLocation.tryParse(tag) == null) return null;
        ItemStack stack = firstTagStack(tag);
        if (stack.isEmpty()) stack = new ItemStack(Items.STONE);
        return HoveredIngredient.tag(stack, tag);
    }

    private record Chain(String id, String cookingTime) {
    }

        private static ItemStack firstItemStack(JsonElement element, RegistryAccess registryAccess) {
        if (element == null || element.isJsonNull()) return ItemStack.EMPTY;
        if (element.isJsonArray()) {
            for (JsonElement choice : element.getAsJsonArray()) {
                ItemStack stack = firstItemStack(choice, registryAccess);
                if (!stack.isEmpty()) return stack;
            }
            return ItemStack.EMPTY;
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            String value = element.getAsString();
            if (value.startsWith("#")) return firstTagStack(value.substring(1));
            ItemStack parsed = parseKubeJsItem(value, registryAccess);
            if (!parsed.isEmpty()) return parsed;
            ResourceLocation id = ResourceLocation.tryParse(value);
            return id != null && BuiltInRegistries.ITEM.containsKey(id)
                    ? new ItemStack(BuiltInRegistries.ITEM.get(id)) : ItemStack.EMPTY;
        }
        if (!element.isJsonObject()) return ItemStack.EMPTY;
        JsonObject object = element.getAsJsonObject();
        if (object.has("item") && object.get("item").isJsonPrimitive()
                && object.get("item").getAsJsonPrimitive().isString()) {
            JsonObject normalized = object.deepCopy();
            normalized.add("id", normalized.get("item").deepCopy());
            normalized.remove("item");
            try {
                ItemStack decoded = ItemStack.CODEC.parse(
                        registryAccess.createSerializationContext(JsonOps.INSTANCE), normalized)
                        .result().orElse(ItemStack.EMPTY);
                if (!decoded.isEmpty()) return decoded;
            } catch (RuntimeException ignored) {
            }
        }
        try {
            ItemStack decoded = ItemStack.CODEC.parse(registryAccess.createSerializationContext(JsonOps.INSTANCE), object)
                    .result().orElse(ItemStack.EMPTY);
            if (!decoded.isEmpty()) return decoded;
        } catch (RuntimeException ignored) {
        }
        for (String key : List.of("ingredient", "base_ingredient", "baseIngredient", "stack", "item", "items", "id", "name")) {
            if (!object.has(key)) continue;
            ItemStack stack = firstItemStack(object.get(key), registryAccess);
            if (stack.isEmpty()) continue;
            int count = Math.max(1, object.has("count") ? object.get("count").getAsInt()
                    : object.has("amount") ? object.get("amount").getAsInt() : stack.getCount());
            stack.setCount(count);
            return stack;
        }
        JsonElement tag = object.get("tag");
        return tag != null && tag.isJsonPrimitive() && tag.getAsJsonPrimitive().isString()
                ? firstTagStack(tag.getAsString()) : ItemStack.EMPTY;
    }

    private static ItemStack firstTagStack(String value) {
        ResourceLocation id = ResourceLocation.tryParse(value.startsWith("#") ? value.substring(1) : value);
        if (id == null) return ItemStack.EMPTY;
        var holders = BuiltInRegistries.ITEM.getTag(net.minecraft.tags.TagKey.create(
                net.minecraft.core.registries.Registries.ITEM, id));
        return holders.flatMap(set -> set.stream().findFirst())
                .map(holder -> new ItemStack(holder.value())).orElse(ItemStack.EMPTY);
    }

    private static String integerString(JsonObject json, String key, String fallback) {
        JsonElement value = json.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()
                ? Integer.toString(Math.max(1, value.getAsInt())) : fallback;
    }

    private static String string(JsonObject json, String key, String fallback) {
        JsonElement value = json.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
                ? value.getAsString() : fallback;
    }

    private static void restoreMaterials(List<RecipeDependencyModel.Material> materials, List<ItemStack> parsed,
                                        RecipeEditorDraft.IngredientData[] target, RegistryAccess registryAccess,
                                        double[] chances) {
        int parsedIndex = 0;
        for (RecipeDependencyModel.Material material : materials) {
            if (target.length == 0) return;
            RecipeEditorDraft.IngredientData restored = null;
            if (material.kind() == RecipeDependencyModel.Kind.ITEM && !material.tag()) {
                ItemStack stack = parsedIndex < parsed.size() ? parsed.get(parsedIndex) : ItemStack.EMPTY;
                if (stack.isEmpty() || !BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals(material.id())) {
                    stack = findItem(parsed, material.id());
                }
                if (!stack.isEmpty()) {
                    restored = RecipeEditorDraft.IngredientData.capture(HoveredIngredient.item(stack), registryAccess);
                    parsedIndex++;
                } else {
                    ResourceLocation id = ResourceLocation.tryParse(material.id());
                    if (id != null && BuiltInRegistries.ITEM.containsKey(id)) {
                        ItemStack fallback = new ItemStack(BuiltInRegistries.ITEM.get(id), positiveInt(material.amount()));
                        restored = RecipeEditorDraft.IngredientData.capture(
                                HoveredIngredient.item(fallback), registryAccess);
                    }
                }
            } else if (material.kind() == RecipeDependencyModel.Kind.FLUID && !material.tag()) {
                ResourceLocation id = ResourceLocation.tryParse(material.id());
                if (id != null && BuiltInRegistries.FLUID.containsKey(id)) {
                    FluidStack fluid = new FluidStack(BuiltInRegistries.FLUID.get(id), positiveInt(material.amount()));
                    restored = RecipeEditorDraft.IngredientData.capture(
                            HoveredIngredient.fluid(fluid), registryAccess);
                }
            }
            if (restored != null) {
                int slot = firstEmpty(target);
                if (slot < 0) return;
                target[slot] = restored;
                if (slot < chances.length) chances[slot] = material.chance();
            }
        }
    }

    private static ItemStack findItem(List<ItemStack> stacks, String id) {
        for (ItemStack stack : stacks) {
            if (!stack.isEmpty() && BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals(id)) return stack;
        }
        return ItemStack.EMPTY;
    }

    private static int firstEmpty(RecipeEditorDraft.IngredientData[] values) {
        for (int index = 0; index < values.length; index++) if (values[index] == null) return index;
        return -1;
    }

    private static int positiveInt(double value) {
        if (!Double.isFinite(value) || value < 1) return 1;
        return (int) Math.clamp(Math.round(value), 1L, 2_000_000_000L);
    }

    private static List<ItemStack> extractStacks(String source, String callName,
                                                 RegistryAccess registryAccess, boolean useExplicitCount) {
        List<ItemStack> result = new ArrayList<>();
        if (source == null || source.isBlank()) return result;
        int searchFrom = 0;
        while (searchFrom < source.length()) {
            int callStart = source.indexOf(callName, searchFrom);
            if (callStart < 0) break;
            int open = source.indexOf('(', callStart + callName.length());
            if (open < 0) break;
            int close = matchingParen(source, open);
            if (close < 0) break;
            searchFrom = close + 1;

            List<String> args = splitArguments(source.substring(open + 1, close));
            if (args.isEmpty()) continue;
            ItemExpression expression = itemExpression(args.getFirst());
            if (expression == null) continue;
            ItemStack stack = parseKubeJsItem(expression.value(), registryAccess);
            if (stack.isEmpty()) continue;

            if (useExplicitCount && expression.count() == null && args.size() > 1) {
                try {
                    stack.setCount(positiveInt(Double.parseDouble(args.get(1).trim())));
                } catch (NumberFormatException ignored) {
                    // Keep the count encoded in the KubeJS item string.
                }
            } else if (expression.count() != null && !hasCountPrefix(expression.value())) {
                stack.setCount(expression.count());
            }
            result.add(stack);
        }
        return result;
    }

    private static ItemExpression itemExpression(String expression) {
        String value = expression.trim();
        Integer count = null;
        boolean unwrapped = false;
        while (value.startsWith("Item.of(") || value.startsWith("Ingredient.of(")) {
            int open = value.indexOf('(');
            int close = matchingParen(value, open);
            if (close < 0) return null;
            List<String> nested = splitArguments(value.substring(open + 1, close));
            if (nested.isEmpty()) return null;
            String literal = stringLiteral(nested.getFirst().trim());
            if (literal == null) return null;
            if (value.startsWith("Item.of(") && nested.size() > 1) {
                try {
                    count = positiveInt(Double.parseDouble(nested.get(1).trim()));
                } catch (NumberFormatException ignored) {
                    // The item string can include its own count.
                }
            }
            value = literal;
            unwrapped = true;
        }
        if (!unwrapped) {
            String literal = stringLiteral(value);
            if (literal == null) return null;
            value = literal;
        }
        return new ItemExpression(value, count);
    }

    static ItemStack parseKubeJsItem(String value, RegistryAccess registryAccess) {
        Object context = null;
        Class<?> contextClass = null;
        try {
            contextClass = Class.forName("dev.latvian.mods.rhino.Context");
            context = contextClass.getMethod("enter").invoke(null);
            Class<?> itemWrapper = Class.forName("dev.latvian.mods.kubejs.plugin.builtin.wrapper.ItemWrapper");
            Method parseString = itemWrapper.getMethod("parseString", contextClass, DynamicOps.class, String.class);
            Object result = parseString.invoke(null, context,
                    registryAccess.createSerializationContext(NbtOps.INSTANCE), value);
            Object optionalValue = result.getClass().getMethod("result").invoke(result);
            if (optionalValue instanceof Optional<?> optional && optional.orElse(null) instanceof ItemStack stack) {
                return stack.copy();
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            // Older saved recipes can still restore their item IDs and counts from the graph definition.
        } finally {
            if (context != null && contextClass != null) {
                try {
                    contextClass.getMethod("exit").invoke(null);
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                }
            }
        }
        return ItemStack.EMPTY;
    }

    private static List<String> splitArguments(String text) {
        List<String> parts = new ArrayList<>();
        int start = 0;
        int parentheses = 0;
        int brackets = 0;
        int braces = 0;
        char quote = 0;
        boolean escaped = false;
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            if (quote != 0) {
                if (escaped) escaped = false;
                else if (character == '\\') escaped = true;
                else if (character == quote) quote = 0;
                continue;
            }
            if (character == '\'' || character == '"' || character == '`') quote = character;
            else if (character == '(') parentheses++;
            else if (character == ')') parentheses--;
            else if (character == '[') brackets++;
            else if (character == ']') brackets--;
            else if (character == '{') braces++;
            else if (character == '}') braces--;
            else if (character == ',' && parentheses == 0 && brackets == 0 && braces == 0) {
                parts.add(text.substring(start, index).trim());
                start = index + 1;
            }
        }
        String last = text.substring(start).trim();
        if (!last.isEmpty()) parts.add(last);
        return parts;
    }

    private static int matchingParen(String text, int open) {
        int depth = 0;
        char quote = 0;
        boolean escaped = false;
        for (int index = open; index < text.length(); index++) {
            char character = text.charAt(index);
            if (quote != 0) {
                if (escaped) escaped = false;
                else if (character == '\\') escaped = true;
                else if (character == quote) quote = 0;
            } else if (character == '\'' || character == '"' || character == '`') {
                quote = character;
            } else if (character == '(') {
                depth++;
            } else if (character == ')' && --depth == 0) {
                return index;
            }
        }
        return -1;
    }

    private static String stringLiteral(String value) {
        if (value.length() < 2) return null;
        char quote = value.charAt(0);
        if ((quote != '\'' && quote != '"') || value.charAt(value.length() - 1) != quote) return null;
        StringBuilder result = new StringBuilder(value.length() - 2);
        boolean escaped = false;
        for (int index = 1; index < value.length() - 1; index++) {
            char character = value.charAt(index);
            if (escaped) {
                result.append(switch (character) {
                    case 'n' -> '\n';
                    case 'r' -> '\r';
                    case 't' -> '\t';
                    default -> character;
                });
                escaped = false;
            } else if (character == '\\') {
                escaped = true;
            } else {
                result.append(character);
            }
        }
        if (escaped) result.append('\\');
        return result.toString();
    }

    private static boolean hasCountPrefix(String value) {
        int separator = value.indexOf('x');
        if (separator < 1) return false;
        return value.substring(0, separator).trim().chars().allMatch(Character::isDigit);
    }

    private record ItemExpression(String value, Integer count) {
    }
}
