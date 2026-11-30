package cn.howxu.kubejshandcopy;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;

/** Shared colors and widgets sampled from AE2's native GUI resources. */
public final class Ae2UiStyle {
    public static final int FRAME = 0xFF413F54;
    public static final int GRID = 0xFFF2F2F2;
    public static final int FACE = 0xFFCBCCD4;
    public static final int FIELD = 0xFFE3E4EB;
    public static final int SLOT = 0xFFADB0C4;
    public static final int BUTTON = 0xFF9A9FB4;
    public static final int HOVER = 0xFFACE9FF;
    public static final int BOTTOM = 0xFF878FA5;
    public static final int TEXT = 0xFF413F54;
    public static final int SECONDARY = 0xFF555D70;
    public static final int TEXT_FIELD_TEXT = 0xFFF2F2F2;
    public static final int TEXT_FIELD_PLACEHOLDER = 0xFFDEDFE3;
    public static final int BUTTON_TEXT = 0xFFF2F2F2;
    public static final int BUTTON_HOVER_TEXT = 0xFF517497;
    public static final int ACCENT = 0xFF355C87;
    public static final int ACTIVE = 0xFFACE9FF;

    private static final ResourceLocation BUTTON_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            "ae2", "textures/gui/sprites/button.png");
    private static final ResourceLocation BUTTON_HIGHLIGHTED_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            "ae2", "textures/gui/sprites/button_highlighted.png");
    private static final ResourceLocation BUTTON_DISABLED_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            "ae2", "textures/gui/sprites/button_disabled.png");
    private static final ResourceLocation PANEL_BACKGROUND = ResourceLocation.fromNamespaceAndPath(
            "ae2", "textures/guis/background.png");
    private static final ResourceLocation STATES = ResourceLocation.fromNamespaceAndPath(
            "ae2", "textures/guis/states.png");
    private static final ResourceLocation TEXT_FIELD = ResourceLocation.fromNamespaceAndPath(
            "ae2", "textures/guis/text_field.png");
    private static final ResourceLocation CHECKBOX = ResourceLocation.fromNamespaceAndPath(
            "ae2", "textures/guis/checkbox.png");
    private static final ResourceLocation SMALL_SCROLLER = ResourceLocation.fromNamespaceAndPath(
            "ae2", "small_scroller");
    private static final ResourceLocation SMALL_SCROLLER_DISABLED = ResourceLocation.fromNamespaceAndPath(
            "ae2", "small_scroller_disabled");
    private static final boolean AE2_LOADED = ModList.get().isLoaded("ae2");
    private static final int AE2_SLOT_SIZE = 18;
    private static final int SLOT_HIGHLIGHT_BORDER = 0xFFDAFFFF;
    private static final int SLOT_HIGHLIGHT_FILL = 0x669CD3FF;

    private Ae2UiStyle() {
    }

    public static void drawButtonBackground(GuiGraphics graphics, int x, int y, int width, int height,
                                            boolean hovered) {
        drawButtonBackground(graphics, x, y, width, height, hovered, true);
    }

    public static void drawButtonBackground(GuiGraphics graphics, int x, int y, int width, int height,
                                            boolean hovered, boolean enabled) {
        if (AE2_LOADED) {
            ResourceLocation texture = !enabled ? BUTTON_DISABLED_TEXTURE
                    : hovered ? BUTTON_HIGHLIGHTED_TEXTURE : BUTTON_TEXTURE;
            drawButtonTexture(graphics, texture, x, y, width, height);
            return;
        }
        graphics.fill(x, y, x + width, y + height, FRAME);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1,
                !enabled ? FACE : hovered ? HOVER : BUTTON);
        graphics.fill(x + 1, y + 1, x + width - 1, y + 2, GRID);
        graphics.fill(x + 1, y + height - 2, x + width - 1, y + height - 1, BOTTOM);
    }

    /** Renders AE2's 200x20 button without stretching its bottom bevel into the center. */
    private static void drawButtonTexture(GuiGraphics graphics, ResourceLocation texture,
                                          int x, int y, int width, int height) {
        final int textureWidth = 200;
        final int textureHeight = 20;
        final int sideBorder = 3;
        final int topBorder = 3;
        // The AE2 sprite's bottom bevel starts at source row 15, although its
        // nine-slice metadata declares a symmetric 3px border. Keep the full
        // bevel fixed so it never gets stretched through the widget center.
        final int bottomBorder = 5;
        if (width <= sideBorder * 2 || height <= topBorder + bottomBorder) {
            graphics.blit(texture, x, y, width, height,
                    0.0F, 0.0F, textureWidth, textureHeight, textureWidth, textureHeight);
            return;
        }

        int middleWidth = width - sideBorder * 2;
        int middleHeight = height - topBorder - bottomBorder;
        int sourceMiddleWidth = textureWidth - sideBorder * 2;
        int sourceMiddleHeight = textureHeight - topBorder - bottomBorder;

        // Corners retain their original pixels; the plain center stretches once,
        // while the five-pixel bottom bevel stays anchored to the widget bottom.
        graphics.blit(texture, x, y, sideBorder, topBorder,
                0.0F, 0.0F, sideBorder, topBorder, textureWidth, textureHeight);
        graphics.blit(texture, x + sideBorder, y, middleWidth, topBorder,
                sideBorder, 0.0F, sourceMiddleWidth, topBorder, textureWidth, textureHeight);
        graphics.blit(texture, x + width - sideBorder, y, sideBorder, topBorder,
                textureWidth - sideBorder, 0.0F, sideBorder, topBorder, textureWidth, textureHeight);

        graphics.blit(texture, x, y + topBorder, sideBorder, middleHeight,
                0.0F, topBorder, sideBorder, sourceMiddleHeight, textureWidth, textureHeight);
        graphics.blit(texture, x + sideBorder, y + topBorder, middleWidth, middleHeight,
                sideBorder, topBorder, sourceMiddleWidth, sourceMiddleHeight, textureWidth, textureHeight);
        graphics.blit(texture, x + width - sideBorder, y + topBorder, sideBorder, middleHeight,
                textureWidth - sideBorder, topBorder, sideBorder, sourceMiddleHeight, textureWidth, textureHeight);

        graphics.blit(texture, x, y + height - bottomBorder, sideBorder, bottomBorder,
                0.0F, textureHeight - bottomBorder, sideBorder, bottomBorder, textureWidth, textureHeight);
        graphics.blit(texture, x + sideBorder, y + height - bottomBorder, middleWidth, bottomBorder,
                sideBorder, textureHeight - bottomBorder, sourceMiddleWidth, bottomBorder, textureWidth, textureHeight);
        graphics.blit(texture, x + width - sideBorder, y + height - bottomBorder, sideBorder, bottomBorder,
                textureWidth - sideBorder, textureHeight - bottomBorder, sideBorder, bottomBorder, textureWidth, textureHeight);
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
        int color = !enabled ? TEXT : hovered ? BUTTON_HOVER_TEXT : BUTTON_TEXT;
        int textY = y + (height - 9) / 2 + 1;
        int textX = centered ? x + (width - font.width(label)) / 2 : x + 2;
        graphics.drawString(font, label, textX,
                textY, color, !hovered);
    }

    public static void drawTextFieldBackground(GuiGraphics graphics, int x, int y, int width, int height,
                                               boolean focused) {
        if (AE2_LOADED) {
            int fieldWidth = width;
            int fieldY = y + Math.max(0, (height - 12) / 2);
            float textureRow = focused ? 24 : 0;
            int fieldHeight = 12;
            graphics.blit(TEXT_FIELD, x, fieldY, 1, fieldHeight,
                    0, textureRow, 1, fieldHeight, 128, 128);
            if (fieldWidth > 2) {
                int centerWidth = fieldWidth - 2;
                int sourceWidth = Math.min(126, centerWidth);
                graphics.blit(TEXT_FIELD, x + 1, fieldY, centerWidth, fieldHeight,
                        1, textureRow, sourceWidth, fieldHeight, 128, 128);
                graphics.blit(TEXT_FIELD, x + fieldWidth - 1, fieldY, 1, fieldHeight,
                        127, textureRow, 1, fieldHeight, 128, 128);
            }
            return;
        }
        graphics.fill(x, y, x + width, y + height, focused ? ACCENT : FRAME);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, GRID);
        graphics.fill(x + 2, y + 2, x + width - 2, y + height - 2,
                focused ? 0xFFFFFFFF : FIELD);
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
        if (AE2_LOADED) {
            if (width < 3 || height < 3) {
                graphics.blit(PANEL_BACKGROUND, x, y, width, height,
                        0.0F, 0.0F, 256, 256, 256, 256);
                return;
            }
            graphics.blit(PANEL_BACKGROUND, x, y, 1, 1, 0.0F, 0.0F, 1, 1, 256, 256);
            graphics.blit(PANEL_BACKGROUND, x + 1, y, width - 2, 1,
                    1.0F, 0.0F, 254, 1, 256, 256);
            graphics.blit(PANEL_BACKGROUND, x + width - 1, y, 1, 1,
                    255.0F, 0.0F, 1, 1, 256, 256);
            graphics.blit(PANEL_BACKGROUND, x, y + 1, 1, height - 2,
                    0.0F, 1.0F, 1, 254, 256, 256);
            graphics.blit(PANEL_BACKGROUND, x + 1, y + 1, width - 2, height - 2,
                    1.0F, 1.0F, 254, 254, 256, 256);
            graphics.blit(PANEL_BACKGROUND, x + width - 1, y + 1, 1, height - 2,
                    255.0F, 1.0F, 1, 254, 256, 256);
            graphics.blit(PANEL_BACKGROUND, x, y + height - 1, 1, 1,
                    0.0F, 255.0F, 1, 1, 256, 256);
            graphics.blit(PANEL_BACKGROUND, x + 1, y + height - 1, width - 2, 1,
                    1.0F, 255.0F, 254, 1, 256, 256);
            graphics.blit(PANEL_BACKGROUND, x + width - 1, y + height - 1, 1, 1,
                    255.0F, 255.0F, 1, 1, 256, 256);
            return;
        }
        graphics.fill(x, y, x + width, y + height, FRAME);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, GRID);
        graphics.fill(x + 2, y + 2, x + width - 2, y + height - 2, FACE);
        graphics.fill(x + 1, y + height - 2, x + width - 1, y + height - 1, BOTTOM);
        graphics.fill(x, y + height - 1, x + width, y + height, FRAME);
    }

    public static void drawTextAreaBackground(GuiGraphics graphics, int x, int y, int width, int height,
                                              boolean focused) {
        drawPanelBackground(graphics, x, y, width, height);
        if (focused && width > 2 && height > 2) {
            graphics.renderOutline(x + 1, y + 1, width - 2, height - 2, HOVER);
        }
    }

    /** Batched panel chrome for canvases containing hundreds of cards. */
    public static void drawFlatPanel(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.fill(x, y, x + width, y + height, FRAME);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, GRID);
        graphics.fill(x + 2, y + 2, x + width - 2, y + height - 2, FACE);
        graphics.fill(x + 1, y + height - 2, x + width - 1, y + height - 1, BOTTOM);
    }

    public static void drawTooltip(GuiGraphics graphics, Font font, Component text, int mouseX, int mouseY,
                                   int boundsX, int boundsY, int boundsWidth, int boundsHeight) {
        graphics.renderTooltip(font, text, mouseX, mouseY);
    }

    public static void drawSlotBackground(GuiGraphics graphics, int x, int y, int width, int height,
                                          boolean active) {
        if (AE2_LOADED) {
            drawAe2SlotBackground(graphics, x, y, width, height);
            if (active) drawAe2SlotHighlight(graphics, x, y, width, height);
            return;
        }
        graphics.fill(x, y, x + width, y + height, GRID);
        graphics.fill(x + 1, y + 1, x + width, y + height, FACE);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, active ? ACTIVE : SLOT);
        graphics.fill(x + 1, y + 1, x + width - 1, y + 2, BUTTON);
        if (active) graphics.renderOutline(x + 1, y + 1, width - 2, height - 2, ACCENT);
    }

    private static void drawAe2SlotBackground(GuiGraphics graphics, int x, int y, int width, int height) {
        if (width == AE2_SLOT_SIZE && height == AE2_SLOT_SIZE) {
            graphics.blit(STATES, x, y, width, height,
                    192.0F, 192.0F, AE2_SLOT_SIZE, AE2_SLOT_SIZE, 256, 256);
            return;
        }
        if (width < 3 || height < 3) {
            graphics.blit(STATES, x, y, width, height, 192.0F, 192.0F, 18, 18, 256, 256);
            return;
        }

        int centerWidth = width - 2;
        int centerHeight = height - 2;
        graphics.blit(STATES, x, y, 1, 1, 192.0F, 192.0F, 1, 1, 256, 256);
        graphics.blit(STATES, x + 1, y, centerWidth, 1,
                193.0F, 192.0F, 16, 1, 256, 256);
        graphics.blit(STATES, x + width - 1, y, 1, 1,
                209.0F, 192.0F, 1, 1, 256, 256);
        graphics.blit(STATES, x, y + 1, 1, centerHeight,
                192.0F, 193.0F, 1, 16, 256, 256);
        graphics.blit(STATES, x + 1, y + 1, centerWidth, centerHeight,
                193.0F, 193.0F, 16, 16, 256, 256);
        graphics.blit(STATES, x + width - 1, y + 1, 1, centerHeight,
                209.0F, 193.0F, 1, 16, 256, 256);
        graphics.blit(STATES, x, y + height - 1, 1, 1,
                192.0F, 209.0F, 1, 1, 256, 256);
        graphics.blit(STATES, x + 1, y + height - 1, centerWidth, 1,
                193.0F, 209.0F, 16, 1, 256, 256);
        graphics.blit(STATES, x + width - 1, y + height - 1, 1, 1,
                209.0F, 209.0F, 1, 1, 256, 256);
    }

    public static void drawAe2SlotHighlight(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.hLine(x, x + width, y - 1, SLOT_HIGHLIGHT_BORDER);
        graphics.hLine(x - 1, x + width, y + height, SLOT_HIGHLIGHT_BORDER);
        graphics.vLine(x - 1, y - 2, y + height, SLOT_HIGHLIGHT_BORDER);
        graphics.vLine(x + width, y - 2, y + height, SLOT_HIGHLIGHT_BORDER);
        graphics.fillGradient(RenderType.guiOverlay(), x, y, x + width, y + height,
                SLOT_HIGHLIGHT_FILL, SLOT_HIGHLIGHT_FILL, 0);
    }

    public static void drawCheckbox(GuiGraphics graphics, int x, int y, boolean checked, boolean hovered) {
        if (AE2_LOADED) {
            graphics.blit(CHECKBOX, x, y, 0, hovered ? 22 : 0, checked ? 40 : 28,
                    22, 12, 64, 64);
            return;
        }
        graphics.fill(x, y, x + 12, y + 12, FRAME);
        graphics.fill(x + 1, y + 1, x + 11, y + 11, hovered ? HOVER : BUTTON);
        if (checked) {
            graphics.drawString(net.minecraft.client.Minecraft.getInstance().font, "✓", x + 2, y + 1,
                    TEXT, false);
        }
    }

    public static void drawSmallScroller(GuiGraphics graphics, int x, int y, boolean enabled) {
        if (AE2_LOADED) {
            graphics.blitSprite(enabled ? SMALL_SCROLLER : SMALL_SCROLLER_DISABLED, x, y, 7, 15);
            return;
        }
        graphics.fill(x, y, x + 7, y + 15, FRAME);
        graphics.fill(x + 1, y + 1, x + 6, y + 14, enabled ? BUTTON : FACE);
        graphics.fill(x + 1, y + 1, x + 6, y + 2, GRID);
    }
}
