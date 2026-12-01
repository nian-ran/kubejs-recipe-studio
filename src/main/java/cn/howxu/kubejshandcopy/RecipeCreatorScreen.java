package cn.howxu.kubejshandcopy;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class RecipeCreatorScreen extends Screen {
    private final Screen parent;

    public RecipeCreatorScreen(Screen parent) {
        super(Component.translatable("screen.kubejs_hand_copy.creator_title"));
        this.parent = parent;
    }

    public Screen parentScreen() {
        return parent;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        RecipeCreatorOverlay.render(this, graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        if (RecipeCreatorOverlay.isOpen()) {
            RecipeCreatorOverlay.close();
        } else {
            Minecraft.getInstance().setScreen(parent);
        }
    }
}
