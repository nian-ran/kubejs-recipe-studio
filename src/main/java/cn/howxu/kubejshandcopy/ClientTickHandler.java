package cn.howxu.kubejshandcopy;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import mezz.jei.api.runtime.IJeiRuntime;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.List;
import java.util.Optional;

public final class ClientTickHandler {
    private ClientTickHandler() {
    }

    public static void clientTick(ClientTickEvent.Post event) {
        RecipeCreatorOverlay.tick();
        while (ClientKeyRegistration.OPEN_RECIPE_CREATOR.consumeClick()) {
            if (RecipeCreatorOverlay.isOpen()) {
                if (!RecipeCreatorOverlay.shouldIgnoreToggleKey()) {
                    RecipeCreatorOverlay.close();
                }
            } else {
                openRecipeCreator();
            }
        }
        JeiBookmarkPinning.tick(RecipeCreatorOverlay.isOpen()
                && Minecraft.getInstance().screen instanceof RecipeCreatorScreen);
    }

    public static boolean openSelector() {
        Minecraft minecraft = Minecraft.getInstance();
        Screen currentScreen = minecraft.screen;
        if (minecraft.player == null || minecraft.level == null || currentScreen == null
                || currentScreen instanceof ChatScreen || FloatingCopyMenu.isOpen() || RecipeCreatorOverlay.isOpen()) {
            return false;
        }

        IJeiRuntime jei = JeiCopyPlugin.runtime();
        if (jei != null && jei.getIngredientListOverlay().hasKeyboardFocus()) {
            return false;
        }

        Optional<HoveredIngredient> hovered = IngredientResolver.underMouse(minecraft);
        if (hovered.isEmpty()) {
            // Do not consume the default I key when nothing can be copied; that key also closes inventory.
            return false;
        }

        List<CopyOption> options = CopyOptionsFactory.create(hovered.get(), minecraft.level.registryAccess());
        if (options.isEmpty()) {
            minecraft.player.displayClientMessage(Component.translatable("screen.kubejs_hand_copy.empty"), true);
            return true;
        }

        FloatingCopyMenu.open(currentScreen, options);
        return true;
    }

    public static boolean openRecipeCreator() {
        Minecraft minecraft = Minecraft.getInstance();
        Screen currentScreen = minecraft.screen;
        if (minecraft.player == null || minecraft.level == null
                || currentScreen instanceof ChatScreen || RecipeCreatorOverlay.isOpen()) {
            return false;
        }

        FloatingCopyMenu.close();
        HoveredIngredient hovered = IngredientResolver.underMouse(minecraft).orElse(null);

        RecipeCreatorScreen creator = new RecipeCreatorScreen(currentScreen);
        minecraft.setScreen(creator);
        Screen activeScreen = minecraft.screen;
        if (!(activeScreen instanceof RecipeCreatorScreen)) {
            return false;
        }
        RecipeCreatorOverlay.open(activeScreen, hovered);
        return true;
    }
}
