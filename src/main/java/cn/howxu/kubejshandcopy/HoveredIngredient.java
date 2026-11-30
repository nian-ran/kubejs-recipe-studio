package cn.howxu.kubejshandcopy;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

public record HoveredIngredient(ItemStack itemStack, FluidStack fluidStack, String itemTag) {
    public HoveredIngredient(ItemStack itemStack, FluidStack fluidStack) {
        this(itemStack, fluidStack, "");
    }

    public static HoveredIngredient item(ItemStack stack) {
        return new HoveredIngredient(stack.copy(), FluidStack.EMPTY, "");
    }

    public static HoveredIngredient tag(ItemStack preview, String tag) {
        return new HoveredIngredient(preview.copy(), FluidStack.EMPTY, tag == null ? "" : tag);
    }

    public static HoveredIngredient fluid(FluidStack stack) {
        return new HoveredIngredient(ItemStack.EMPTY, stack.copy(), "");
    }

    public boolean isFluid() {
        return !fluidStack.isEmpty();
    }

    public boolean isTag() {
        return itemTag != null && !itemTag.isBlank();
    }
}
