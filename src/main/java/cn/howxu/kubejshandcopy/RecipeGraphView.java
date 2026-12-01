package cn.howxu.kubejshandcopy;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** Presentation and hit geometry shared by the graph's compact controls. */
final class RecipeGraphView {
    static final int CARD_WIDTH = 128;
    static final int CARD_HEIGHT = 60;
    static final int ICON_X = 9;
    static final int ICON_Y = 12;
    static final int FOOTER_Y = 42;
    static final int MODE_WIDTH = 34;
    static final int MODE_GAP = 2;
    static final int MODE_HEIGHT = 18;

    record Bounds(int x, int y, int width, int height) {
        boolean contains(double px, double py) {
            return px >= x && px < x + width && py >= y && py < y + height;
        }
    }

    record Card(String title, String quantity, String state, int color, String extraOutputs,
                String producer, boolean expandable, boolean collapsed, boolean highlighted,
                boolean pinned, boolean searchMatch, boolean selectedMatch) { }

    private RecipeGraphView() { }

    static Bounds collapseBounds(int x, int y) {
        return new Bounds(x + CARD_WIDTH - 20, y + 5, 14, 14);
    }

    static Bounds producerBounds(int x, int y) {
        return new Bounds(x + CARD_WIDTH - 38, y + FOOTER_Y + 2, 32, 12);
    }

    static void drawCard(GuiGraphics graphics, Font font, int x, int y, Card card) {
        Ae2UiStyle.drawFlatPanel(graphics, x, y, CARD_WIDTH, CARD_HEIGHT);
        int face = card.highlighted() ? 0xFFD8E7F1 : 0xFFD4D7E1;
        graphics.fill(x + 3, y + 3, x + CARD_WIDTH - 3, y + FOOTER_Y, face);
        graphics.fill(x + 3, y + FOOTER_Y, x + CARD_WIDTH - 3, y + CARD_HEIGHT - 3,
                card.highlighted() ? 0xFFCADDEB : 0xFFCDD2DE);
        // State color lives on the outer edge, away from icons and text.
        graphics.fill(x + 3, y + 5, x + 5, y + CARD_HEIGHT - 5, card.color());
        graphics.fill(x + 6, y + FOOTER_Y, x + CARD_WIDTH - 6, y + FOOTER_Y + 1, 0xFFA7AFC1);
        if (card.pinned()) graphics.renderOutline(x + 1, y + 1, CARD_WIDTH - 2, CARD_HEIGHT - 2, Ae2UiStyle.ACCENT);
        if (card.searchMatch()) graphics.renderOutline(x + 1, y + 1, CARD_WIDTH - 2, CARD_HEIGHT - 2,
                card.selectedMatch() ? 0xFFC48A24 : 0xFF3786B9);

        int titleWidth = CARD_WIDTH - 34 - (card.expandable() ? 24 : 7);
        graphics.drawString(font, clipped(font, card.title(), titleWidth), x + 34, y + 10, Ae2UiStyle.TEXT, false);
        graphics.drawString(font, clipped(font, card.quantity(), CARD_WIDTH - 41),
                x + 34, y + 25, Ae2UiStyle.SECONDARY, false);
        int stateWidth = card.producer().isEmpty() ? CARD_WIDTH - 16 : CARD_WIDTH - 50;
        graphics.drawString(font, clipped(font, card.state(), stateWidth), x + 9, y + 47, card.color(), false);
        if (!card.extraOutputs().isEmpty()) {
            int badgeWidth = Math.clamp(font.width(card.extraOutputs()) + 4, 16, 24);
            graphics.fill(x + 9, y + 31, x + 9 + badgeWidth, y + 41, 0xFFB6BFD0);
            graphics.drawString(font, clipped(font, card.extraOutputs(), badgeWidth - 4),
                    x + 11, y + 32, Ae2UiStyle.TEXT, false);
        }
        if (card.expandable()) {
            Bounds bounds = collapseBounds(x, y);
            Ae2UiStyle.drawFlatPanel(graphics, bounds.x(), bounds.y(), bounds.width(), bounds.height());
            graphics.fill(bounds.x() + 4, bounds.y() + 6, bounds.x() + 10, bounds.y() + 7, card.color());
            if (card.collapsed()) graphics.fill(bounds.x() + 6, bounds.y() + 4, bounds.x() + 7, bounds.y() + 10, card.color());
        }
        if (!card.producer().isEmpty()) {
            Bounds bounds = producerBounds(x, y);
            Ae2UiStyle.drawFlatPanel(graphics, bounds.x(), bounds.y(), bounds.width(), bounds.height());
            graphics.fill(bounds.x() + 2, bounds.y() + 2, bounds.x() + bounds.width() - 2,
                    bounds.y() + bounds.height() - 2, 0xFFDFE7F0);
            graphics.drawString(font, clipped(font, card.producer(), bounds.width() - 4),
                    bounds.x() + 2, bounds.y() + 2, Ae2UiStyle.TEXT, false);
        }
    }

    static Bounds modeBounds(int canvasX, int canvasY, int index) {
        return new Bounds(canvasX + 6 + index * (MODE_WIDTH + MODE_GAP), canvasY + 5, MODE_WIDTH, MODE_HEIGHT);
    }

    static int modeAt(int canvasX, int canvasY, double mouseX, double mouseY) {
        for (int index = 0; index < 3; index++) if (modeBounds(canvasX, canvasY, index).contains(mouseX, mouseY)) return index;
        return -1;
    }

    static void drawModes(GuiGraphics graphics, Font font, int x, int y, int selected, double mouseX, double mouseY) {
        String[] labels = {PlayerText.tr("聚焦"), PlayerText.tr("主线"), PlayerText.tr("全部")};
        for (int index = 0; index < labels.length; index++) {
            Bounds bounds = modeBounds(x, y, index);
            boolean active = selected == index;
            boolean hovered = bounds.contains(mouseX, mouseY);
            Ae2UiStyle.drawButtonBackground(graphics, bounds.x(), bounds.y(), bounds.width(), bounds.height(), active || hovered);
            graphics.drawString(font, labels[index], bounds.x() + (bounds.width() - font.width(labels[index])) / 2,
                    bounds.y() + 5, active || hovered ? Ae2UiStyle.ACCENT : Ae2UiStyle.TEXT, false);
            if (active) graphics.fill(bounds.x() + 4, bounds.y() + bounds.height() - 4,
                    bounds.x() + bounds.width() - 4, bounds.y() + bounds.height() - 3, Ae2UiStyle.ACCENT);
        }
    }

    static Bounds miniMapBounds(int x, int y, int width, int height, boolean collapsed) {
        int mapWidth = Math.clamp(width / 5, 96, 128);
        int mapHeight = collapsed ? 18 : Math.clamp(height / 4, 64, 88);
        return new Bounds(x + width - mapWidth - 8, y + height - mapHeight - 8, mapWidth, mapHeight);
    }

    private static String clipped(Font font, String text, int width) {
        return font.width(text) <= width ? text
                : font.plainSubstrByWidth(text, Math.max(0, width - font.width("…"))) + "…";
    }
}
