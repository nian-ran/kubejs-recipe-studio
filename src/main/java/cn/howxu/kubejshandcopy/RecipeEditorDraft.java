package cn.howxu.kubejshandcopy;

import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

public record RecipeEditorDraft(
        String type,
        String recipeId,
        IngredientData[] inputs,
        IngredientData[] outputs,
        double[] outputChances,
        String cookingTime,
        String assemblyLoops,
        String matterCannonWeight,
        String[] mekFields,
        String[] lycheeFields,
        String[] eidolonFields,
        String[] ieFields,
        int heatLevel,
        AssemblyStepData[] assemblySteps,
        boolean disableOldRecipe,
        String[] oldRecipeIds,
        int oldRecipeTargetSlot,
        String oldRecipeTargetItemId,
        double[] miInputChances) {

    public RecipeEditorDraft {
        inputs = copy(inputs, IngredientData[]::new);
        outputs = copy(outputs, IngredientData[]::new);
        outputChances = copy(outputChances);
        mekFields = copy(mekFields, String[]::new);
        lycheeFields = copy(lycheeFields, String[]::new);
        eidolonFields = copy(eidolonFields, String[]::new);
        ieFields = copy(ieFields, String[]::new);
        assemblySteps = copy(assemblySteps, AssemblyStepData[]::new);
        oldRecipeIds = copy(oldRecipeIds, String[]::new);
        miInputChances = copy(miInputChances);
    }

    public record IngredientData(String itemId, int itemCount, String itemData, String itemTag,
                                 String fluidId, int fluidAmount, String fluidData) {
        public static IngredientData capture(HoveredIngredient ingredient, RegistryAccess registryAccess) {
            if (ingredient == null) return null;
            if (ingredient.isFluid()) {
                FluidStack fluid = ingredient.fluidStack();
                ResourceLocation id = BuiltInRegistries.FLUID.getKey(fluid.getFluid());
                String data = FluidStack.CODEC.encodeStart(
                                registryAccess.createSerializationContext(NbtOps.INSTANCE), fluid)
                        .result().map(Tag::toString).orElse("");
                return new IngredientData("", 0, "", "", id == null ? "" : id.toString(),
                        fluid.getAmount(), data);
            }
            ItemStack item = ingredient.itemStack();
            if (item.isEmpty()) return null;
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(item.getItem());
            String data = ItemStack.CODEC.encodeStart(
                            registryAccess.createSerializationContext(NbtOps.INSTANCE), item.copyWithCount(1))
                    .result().map(Tag::toString).orElse("");
            return new IngredientData(id == null ? "" : id.toString(), item.getCount(), data,
                    ingredient.itemTag(),
                    "", 0, "");
        }

        public HoveredIngredient restore(RegistryAccess registryAccess) {
            if (fluidId != null && !fluidId.isBlank()) {
                FluidStack fluid = decodeFluid(fluidData, registryAccess);
                if (!fluid.isEmpty()) return HoveredIngredient.fluid(fluid);
                ResourceLocation id = ResourceLocation.tryParse(fluidId);
                if (id != null && BuiltInRegistries.FLUID.containsKey(id)) {
                    return HoveredIngredient.fluid(new FluidStack(
                            BuiltInRegistries.FLUID.get(id), Math.max(1, fluidAmount)));
                }
                return null;
            }

            ItemStack item = decodeItem(itemData, registryAccess);
            if (!item.isEmpty()) {
                item.setCount(Math.max(1, itemCount));
                return itemTag == null || itemTag.isBlank()
                        ? HoveredIngredient.item(item) : HoveredIngredient.tag(item, itemTag);
            }
            ResourceLocation id = ResourceLocation.tryParse(itemId);
            if (id != null && BuiltInRegistries.ITEM.containsKey(id)) {
                return HoveredIngredient.item(new ItemStack(BuiltInRegistries.ITEM.get(id),
                        Math.max(1, itemCount)));
            }
            return null;
        }

        private static ItemStack decodeItem(String encoded, RegistryAccess registryAccess) {
            if (encoded == null || encoded.isBlank()) return ItemStack.EMPTY;
            try {
                Tag tag = TagParser.parseTag(encoded);
                return ItemStack.CODEC.parse(registryAccess.createSerializationContext(NbtOps.INSTANCE), tag)
                        .result().orElse(ItemStack.EMPTY);
            } catch (Exception ignored) {
                return ItemStack.EMPTY;
            }
        }

        private static FluidStack decodeFluid(String encoded, RegistryAccess registryAccess) {
            if (encoded == null || encoded.isBlank()) return FluidStack.EMPTY;
            try {
                Tag tag = TagParser.parseTag(encoded);
                return FluidStack.CODEC.parse(registryAccess.createSerializationContext(NbtOps.INSTANCE), tag)
                        .result().orElse(FluidStack.EMPTY);
            } catch (Exception ignored) {
                return FluidStack.EMPTY;
            }
        }
    }

    public record AssemblyStepData(String operation, IngredientData ingredient) {
    }

    private static <T> T[] copy(T[] values, java.util.function.IntFunction<T[]> factory) {
        return values == null ? factory.apply(0) : values.clone();
    }

    private static double[] copy(double[] values) {
        return values == null ? new double[0] : values.clone();
    }
}
