package cn.howxu.kubejshandcopy;

import com.lowdragmc.lowdraglib2.gui.ColorPattern;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ItemSlot;
import com.lowdragmc.lowdraglib2.gui.ui.styletemplate.Sprites;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;

/**
 * Workshop paint helpers using official LDLib2 ModularUI textures and ColorPattern.
 * Used by overlay canvases that still custom-paint (slot grids, graphs, large editors).
 * This is not the Applied Energistics GUI style.
 */
public final class LdlibUiStyle {
    public static final int FRAME = ColorPattern.SEAL_BLACK.color;
    public static final int GRID = ColorPattern.DARK_GRAY.color;
    public static final int FACE = ColorPattern.BLACK.color;
    public static final int FIELD = 0xFF1A1A1A;
    public static final int SLOT = 0xFFBBBBBB;
    public static final int BUTTON = ColorPattern.DARK_GRAY.color;
    public static final int HOVER = ColorPattern.BRIGHT_CYAN.color;
    public static final int BOTTOM = ColorPattern.GRAY.color;
    public static final int TEXT = 0xFFE6E6E6;
    public static final int SECONDARY = ColorPattern.LIGHT_GRAY.color;
    public static final int TEXT_FIELD_TEXT = 0xFFE6E6E6;
    public static final int TEXT_FIELD_PLACEHOLDER = ColorPattern.LIGHT_GRAY.color;
    public static final int BUTTON_TEXT = 0xFFE6E6E6;
    public static final int BUTTON_HOVER_TEXT = ColorPattern.WHITE.color;
    public static final int ACCENT = ColorPattern.CYAN.color;
    public static final int ACTIVE = ColorPattern.BRIGHT_CYAN.color;
    private static final int SLOT_HIGHLIGHT_BORDER = ColorPattern.BRIGHT_CYAN.color;
    private static final int SLOT_HIGHLIGHT_FILL = 0x6600FFFF;

    private LdlibUiStyle() {
    }

    public static void blit(IGuiTexture texture, GuiGraphics graphics, int x, int y, int width, int height) {
        texture.draw(graphics, 0.0F, 0.0F, x, y, width, height, 0.0F);
    }

    public static void drawButtonBackground(GuiGraphics graphics, int x, int y, int width, int height,
                                            boolean hovered) {
        drawButtonBackground(graphics, x, y, width, height, hovered, true);
    }

    public static void drawButtonBackground(GuiGraphics graphics, int x, int y, int width, int height,
                                            boolean hovered, boolean enabled) {
        IGuiTexture texture = !enabled ? Sprites.RECT_RD_DARK
                : hovered ? Sprites.RECT_RD_LIGHT : Sprites.RECT_RD;
        blit(texture, graphics, x, y, width, height);
    }

    public static void drawButtonText(GuiGraphics graphics, Font font, String text,
                                      int x, int y, int width, int height,
                                      boolean hovered, boolean enabled) {
        drawButtonLabel(graphics, font, text, x, y, width, height, hovered, enabled, true);
    }

    public static void drawButtonLabel(GuiGraphics graphics, Font font, String text,
                                       int x, int y, int width, int height,
                                       boolean hovered, boolean enabled, boolean centered) {
        int maxTextWidth = Math.max(0, width - 4);
        String label = font.width(text) <= maxTextWidth ? text
                : font.plainSubstrByWidth(text, Math.max(0, maxTextWidth - font.width("…"))) + "…";
        int color = !enabled ? SECONDARY : hovered ? BUTTON_HOVER_TEXT : BUTTON_TEXT;
        int textY = y + (height - 9) / 2 + 1;
        int textX = centered ? x + (width - font.width(label)) / 2 : x + 2;
        graphics.drawString(font, label, textX, textY, color, false);
    }

    public static void drawTextFieldBackground(GuiGraphics graphics, int x, int y, int width, int height,
                                               boolean focused) {
        blit(focused ? Sprites.RECT_RD_LIGHT : Sprites.RECT_RD_DARK, graphics, x, y, width, height);
        if (focused && width > 2 && height > 2) {
            graphics.renderOutline(x, y, width, height, ACCENT);
        }
    }

    public static void positionTextField(EditBox box, int x, int y, int width, int height) {
        int fontPad = Minecraft.getInstance().font.width("_");
        int fieldY = y + Math.max(0, (height - 12) / 2);
        box.setX(x + 2);
        box.setY(fieldY);
        box.setWidth(Math.max(1, width - 4 - fontPad));
        box.setHeight(12);
    }

    public static Component textFieldHint(String text) {
        return Component.literal(text).withStyle(style -> style.withColor(TEXT_FIELD_PLACEHOLDER));
    }

    public static void drawPanelBackground(GuiGraphics graphics, int x, int y, int width, int height) {
        blit(Sprites.BORDER, graphics, x, y, width, height);
    }

    public static void drawTextAreaBackground(GuiGraphics graphics, int x, int y, int width, int height,
                                              boolean focused) {
        blit(Sprites.BORDER_DARK, graphics, x, y, width, height);
        if (focused && width > 2 && height > 2) {
            graphics.renderOutline(x + 1, y + 1, width - 2, height - 2, HOVER);
        }
    }

    /** Batched panel chrome for canvases containing hundreds of cards. */
    public static void drawFlatPanel(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.fill(x, y, x + width, y + height, FRAME);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, GRID);
        graphics.fill(x + 2, y + 2, x + width - 2, y + height - 2, FACE);
    }

    public static void drawTooltip(GuiGraphics graphics, Font font, Component text, int mouseX, int mouseY,
                                   int boundsX, int boundsY, int boundsWidth, int boundsHeight) {
        graphics.renderTooltip(font, text, mouseX, mouseY);
    }

    public static void drawSlotBackground(GuiGraphics graphics, int x, int y, int width, int height,
                                          boolean active) {
        blit(ItemSlot.ITEM_SLOT_TEXTURE, graphics, x, y, width, height);
        if (active) drawSlotHighlight(graphics, x, y, width, height);
    }

    public static void drawSlotHighlight(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.hLine(x, x + width, y - 1, SLOT_HIGHLIGHT_BORDER);
        graphics.hLine(x - 1, x + width, y + height, SLOT_HIGHLIGHT_BORDER);
        graphics.vLine(x - 1, y - 2, y + height, SLOT_HIGHLIGHT_BORDER);
        graphics.vLine(x + width, y - 2, y + height, SLOT_HIGHLIGHT_BORDER);
        graphics.fillGradient(RenderType.guiOverlay(), x, y, x + width, y + height,
                SLOT_HIGHLIGHT_FILL, SLOT_HIGHLIGHT_FILL, 0);
    }

    public static void drawCheckbox(GuiGraphics graphics, int x, int y, boolean checked, boolean hovered) {
        blit(hovered ? Sprites.RECT_RD_LIGHT : Sprites.RECT_RD_DARK, graphics, x, y, 12, 12);
        if (checked) {
            graphics.drawString(Minecraft.getInstance().font, "✓", x + 2, y + 1, TEXT, false);
        }
    }

    public static void drawSmallScroller(GuiGraphics graphics, int x, int y, boolean enabled) {
        blit(enabled ? Sprites.RECT_RD_SOLID : Sprites.RECT_RD_DARK, graphics, x, y, 7, 15);
    }
}
