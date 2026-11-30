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
        Optional<HoveredIngredient> fromJei = fromJeiOverlays(jei);
        if (fromJei.isPresent()) {
            return fromJei;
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

    public static Optional<HoveredIngredient> fromJeiOverlays(IJeiRuntime jei) {
        if (jei == null) {
            return Optional.empty();
        }

        Optional<HoveredIngredient> fromList = fromJeiIngredient(jei.getIngredientListOverlay().getIngredientUnderMouse());
        if (fromList.isPresent()) {
            return fromList;
        }

        try {
            Optional<HoveredIngredient> fromBookmarks = fromJeiIngredient(jei.getBookmarkOverlay().getIngredientUnderMouse());
            if (fromBookmarks.isPresent()) {
                return fromBookmarks;
            }
        } catch (RuntimeException | LinkageError ignored) {
            // Older JEI versions may not expose the bookmark overlay the same way.
        }

        Optional<ItemStack> recipeItem = jei.getRecipesGui().getIngredientUnderMouse(VanillaTypes.ITEM_STACK);
        if (recipeItem.isPresent() && !recipeItem.get().isEmpty()) {
            return Optional.of(HoveredIngredient.item(recipeItem.get()));
        }

        Optional<FluidStack> recipeFluid = jei.getRecipesGui().getIngredientUnderMouse(NeoForgeTypes.FLUID_STACK);
        if (recipeFluid.isPresent() && !recipeFluid.get().isEmpty()) {
            return Optional.of(HoveredIngredient.fluid(recipeFluid.get()));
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
