package cn.howxu.kubejshandcopy;

import com.mojang.blaze3d.platform.InputConstants;
import net.neoforged.neoforge.client.event.ScreenEvent;

public final class FloatingMenuEvents {
    private FloatingMenuEvents() {
    }

    public static void render(ScreenEvent.Render.Post event) {
        // RecipeCreatorScreen renders the editor itself; other editor pages are drawn over their owner screen.
        if (RecipeCreatorOverlay.isOpen()) {
            if (!(event.getScreen() instanceof RecipeCreatorScreen)) {
                RecipeCreatorOverlay.render(event.getScreen(), event.getGuiGraphics(), event.getMouseX(), event.getMouseY(), event.getPartialTick());
            }
            return;
        }
        if (event.getScreen() instanceof RecipeCreatorScreen) return;
        FloatingCopyMenu.updatePointer(event.getScreen(), event.getMouseX(), event.getMouseY());
        FloatingCopyMenu.render(event.getScreen(), event.getGuiGraphics(), event.getMouseX(), event.getMouseY());
        RecipeCreatorOverlay.render(event.getScreen(), event.getGuiGraphics(), event.getMouseX(), event.getMouseY(), event.getPartialTick());
    }

    public static void mousePressed(ScreenEvent.MouseButtonPressed.Pre event) {
        if (RecipeCreatorOverlay.mouseClicked(event.getScreen(), event.getMouseX(), event.getMouseY(), event.getButton())) {
            event.setCanceled(true);
            return;
        }
        if (FloatingCopyMenu.mouseClicked(event.getScreen(), event.getMouseX(), event.getMouseY(), event.getButton())) {
            event.setCanceled(true);
        }
    }

    public static void mouseDragged(ScreenEvent.MouseDragged.Pre event) {
        if (RecipeCreatorOverlay.mouseDragged(event.getScreen(), event.getMouseX(), event.getMouseY(),
                event.getMouseButton(), event.getDragX(), event.getDragY())) event.setCanceled(true);
        else if (FloatingCopyMenu.mouseDragged(event.getScreen(), event.getMouseY(), event.getMouseButton())) {
            event.setCanceled(true);
        }
    }

    public static void mouseReleased(ScreenEvent.MouseButtonReleased.Pre event) {
        if (RecipeCreatorOverlay.mouseReleased(event.getScreen(), event.getMouseX(), event.getMouseY(), event.getButton())
                || FloatingCopyMenu.mouseReleased(event.getButton())) event.setCanceled(true);
    }

    public static void mouseScrolled(ScreenEvent.MouseScrolled.Pre event) {
        if (RecipeCreatorOverlay.mouseScrolled(event.getScreen(), event.getMouseX(), event.getMouseY(), event.getScrollDeltaY())) {
            event.setCanceled(true);
            return;
        }
        if (FloatingCopyMenu.scroll(event.getScreen(), event.getMouseX(), event.getMouseY(), event.getScrollDeltaY())) {
            event.setCanceled(true);
        }
    }

    public static void jeiBookmarkKeyPressed(ScreenEvent.KeyPressed.Pre event) {
        if (RecipeCreatorOverlay.jeiBookmarkKeyPressed(event)) event.setCanceled(true);
    }

    public static void keyPressed(ScreenEvent.KeyPressed.Pre event) {
        if (RecipeCreatorOverlay.keyPressed(event)) {
            event.setCanceled(true);
            return;
        }
        if (FloatingCopyMenu.keyPressed(event.getScreen(), event.getKeyCode())) {
            event.setCanceled(true);
            return;
        }

        if (ClientKeyRegistration.OPEN_RECIPE_CREATOR.isActiveAndMatches(
                InputConstants.getKey(event.getKeyCode(), event.getScanCode()))) {
            // consumeClick() is not recorded when a screen already handles K (creative
            // search, JEI, containers). Handle it here so inventory+K still opens the workshop.
            if (RecipeCreatorOverlay.isOpen()) {
                if (!RecipeCreatorOverlay.shouldIgnoreToggleKey()) {
                    RecipeCreatorOverlay.close();
                    event.setCanceled(true);
                }
                return;
            }
            if (ClientTickHandler.openRecipeCreator()) {
                event.setCanceled(true);
            }
            return;
        }

        if (ClientKeyRegistration.OPEN_SELECTOR.isActiveAndMatches(
                InputConstants.getKey(event.getKeyCode(), event.getScanCode()))) {
            if (ClientTickHandler.openSelector()) {
                event.setCanceled(true);
                return;
            }
        }

    }

    public static void charTyped(ScreenEvent.CharacterTyped.Pre event) {
        if (RecipeCreatorOverlay.charTyped(event)) {
            event.setCanceled(true);
        }
    }
}
