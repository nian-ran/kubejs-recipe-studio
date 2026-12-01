package cn.howxu.kubejshandcopy;

import net.minecraft.client.gui.GuiGraphics;

/** Preview stand-in for the production LDLib2 workshop style (no AE2 textures). */
public final class LdlibUiStyle {
    public static final int FRAME = 0xFF313638;
    public static final int GRID = 0xFF444444;
    public static final int FACE = 0xFF222222;
    public static final int TEXT = 0xFFE6E6E6;
    public static final int SECONDARY = 0xFFAAAAAA;
    public static final int ACCENT = 0xFF337777;
    public static final int BOTTOM = 0xFF666666;
    public static final int BUTTON = 0xFF444444;
    public static final int HOVER = 0xFF00FFFF;
    public static final int LINK = 0xFF337777;
    public static final int LINK_MUTED = 0xFF666666;
    public static final int LINK_HOVER = 0xFF44AAFF;
    public static final int NODE_INNER = 0xFF222222;
    public static final int FLUID_FILL = 0xFF337777;
    public static final int FLUID_TEXT = 0xFF44AAFF;
    public static final int MATCH = 0xFF44AAFF;
    public static final int SELECTED_GOLD = 0xFFFFC857;
    public static final int VIEWPORT_FILL = 0x66337777;

    private LdlibUiStyle() {
    }

    public static void drawPanelBackground(GuiGraphics graphics, int x, int y, int width, int height) {
        drawFlatPanel(graphics, x, y, width, height);
    }

    public static void drawFlatPanel(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.fill(x, y, x + width, y + height, FRAME);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, GRID);
        graphics.fill(x + 2, y + 2, x + width - 2, y + height - 2, FACE);
    }

    public static void drawButtonBackground(GuiGraphics graphics, int x, int y, int width, int height, boolean hovered) {
        graphics.fill(x, y, x + width, y + height, FRAME);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, hovered ? 0xFF3A3A3A : BUTTON);
    }
}
