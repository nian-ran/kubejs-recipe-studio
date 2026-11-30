package cn.howxu.kubejshandcopy;

import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.Optional;

public final class IngredientResolver {
    private IngredientResolver() {
    }

    public static Optional<HoveredIngredient> underMouse(Minecraft minecraft) {
        Screen screen = minecraft.screen;
        IJeiRuntime jei = JeiCopyPlugin.runtime();
        if (jei != null) {
            Optional<ITypedIngredient<?>> overlay = jei.getIngredientListOverlay().getIngredientUnderMouse();
            Optional<HoveredIngredient> fromOverlay = fromJeiIngredient(overlay);
            if (fromOverlay.isPresent()) {
                return fromOverlay;
            }

            Optional<ItemStack> recipeItem = jei.getRecipesGui().getIngredientUnderMouse(VanillaTypes.ITEM_STACK);
            if (recipeItem.isPresent() && !recipeItem.get().isEmpty()) {
                return Optional.of(HoveredIngredient.item(recipeItem.get()));
            }

            Optional<FluidStack> recipeFluid = jei.getRecipesGui().getIngredientUnderMouse(NeoForgeTypes.FLUID_STACK);
            if (recipeFluid.isPresent() && !recipeFluid.get().isEmpty()) {
                return Optional.of(HoveredIngredient.fluid(recipeFluid.get()));
            }
        }

        if (screen instanceof AbstractContainerScreen<?> containerScreen) {
            Slot slot = containerScreen.getSlotUnderMouse();
            if (slot != null && slot.hasItem()) {
                return Optional.of(HoveredIngredient.item(slot.getItem()));
            }
        }

        if (minecraft.player != null) {
            ItemStack carried = minecraft.player.containerMenu.getCarried();
            if (!carried.isEmpty()) {
                return Optional.of(HoveredIngredient.item(carried));
            }
        }

        return Optional.empty();
    }

    private static Optional<HoveredIngredient> fromJeiIngredient(Optional<ITypedIngredient<?>> typedIngredient) {
        if (typedIngredient.isEmpty()) {
            return Optional.empty();
        }

        Optional<ItemStack> item = typedIngredient.get().getIngredient(VanillaTypes.ITEM_STACK);
        if (item.isPresent() && !item.get().isEmpty()) {
            return Optional.of(HoveredIngredient.item(item.get()));
        }

        Optional<FluidStack> fluid = typedIngredient.get().getIngredient(NeoForgeTypes.FLUID_STACK);
        if (fluid.isPresent() && !fluid.get().isEmpty()) {
            return Optional.of(HoveredIngredient.fluid(fluid.get()));
        }

        return Optional.empty();
    }
}
