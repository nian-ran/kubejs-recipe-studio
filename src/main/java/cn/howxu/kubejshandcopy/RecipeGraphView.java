package cn.howxu.kubejshandcopy;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;

/** Presentation and hit geometry shared by the graph's compact controls. */
final class RecipeGraphView {
    /**
     * Wide enough that a two-line title can show ordinary names such as
     * "Stripped Mangrove Wood" beside the icon and the collapse control.
     */
    static final int CARD_WIDTH = 134;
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

    /** Wide enough that "99/99" fits inside the badge chrome. */
    static final int PRODUCER_BADGE_WIDTH = 34;

    static Bounds producerBounds(int x, int y) {
        return new Bounds(x + CARD_WIDTH - 6 - PRODUCER_BADGE_WIDTH, y + FOOTER_Y + 2,
                PRODUCER_BADGE_WIDTH, 12);
    }

    static int producerTextWidth() {
        return PRODUCER_BADGE_WIDTH - 4;
    }

    static int quantityTextWidth() {
        return CARD_WIDTH - 41;
    }

    /** Footer text. A producer badge keeps this clear of the count. */
    static int stateTextWidth(boolean producer) {
        return producer ? CARD_WIDTH - 50 : CARD_WIDTH - 16;
    }

    static void drawCard(GuiGraphics graphics, Font font, int x, int y, Card card) {
        LdlibUiStyle.drawPanelBackground(graphics, x, y, CARD_WIDTH, CARD_HEIGHT);
        int face = card.highlighted() ? 0xFF3A3A3A : 0xFF2A2A2A;
        graphics.fill(x + 3, y + 3, x + CARD_WIDTH - 3, y + FOOTER_Y, face);
        graphics.fill(x + 3, y + FOOTER_Y, x + CARD_WIDTH - 3, y + CARD_HEIGHT - 3,
                card.highlighted() ? 0xFF4A4A4A : 0xFF333333);
        // State color lives on the outer edge, away from icons and text.
        graphics.fill(x + 3, y + 5, x + 5, y + CARD_HEIGHT - 5, card.color());
        graphics.fill(x + 6, y + FOOTER_Y, x + CARD_WIDTH - 6, y + FOOTER_Y + 1, LdlibUiStyle.BOTTOM);
        if (card.pinned()) graphics.renderOutline(x + 1, y + 1, CARD_WIDTH - 2, CARD_HEIGHT - 2, LdlibUiStyle.ACCENT);
        if (card.searchMatch()) graphics.renderOutline(x + 1, y + 1, CARD_WIDTH - 2, CARD_HEIGHT - 2,
                card.selectedMatch() ? 0xFFC48A24 : LdlibUiStyle.MATCH);

        List<String> titles = titleLines(font, card.title(), card.expandable());
        int titleTop = y + (titles.size() > 2 ? 5 : titles.size() > 1 ? 7 : 10);
        for (int index = 0; index < titles.size(); index++) {
            graphics.drawString(font, titles.get(index), x + 34, titleTop + index * 9, LdlibUiStyle.TEXT, false);
        }
        int quantityY = y + (titles.size() > 2 ? 32 : 25);
        graphics.drawString(font, clipped(font, card.quantity(), quantityTextWidth()),
                x + 34, quantityY, LdlibUiStyle.SECONDARY, false);
        graphics.drawString(font, clipped(font, card.state(), stateTextWidth(!card.producer().isEmpty())),
                x + 9, y + 47, card.color(), false);
        if (!card.extraOutputs().isEmpty()) {
            int badgeWidth = Math.clamp(font.width(card.extraOutputs()) + 4, 16, 24);
            graphics.fill(x + 9, y + 31, x + 9 + badgeWidth, y + 41, 0xFF3A3A3A);
            graphics.drawString(font, clipped(font, card.extraOutputs(), badgeWidth - 4),
                    x + 11, y + 32, LdlibUiStyle.TEXT, false);
        }
        if (card.expandable()) {
            Bounds bounds = collapseBounds(x, y);
            LdlibUiStyle.drawFlatPanel(graphics, bounds.x(), bounds.y(), bounds.width(), bounds.height());
            graphics.fill(bounds.x() + 4, bounds.y() + 6, bounds.x() + 10, bounds.y() + 7, card.color());
            if (card.collapsed()) graphics.fill(bounds.x() + 6, bounds.y() + 4, bounds.x() + 7, bounds.y() + 10, card.color());
        }
        if (!card.producer().isEmpty()) {
            Bounds bounds = producerBounds(x, y);
            LdlibUiStyle.drawFlatPanel(graphics, bounds.x(), bounds.y(), bounds.width(), bounds.height());
            graphics.fill(bounds.x() + 2, bounds.y() + 2, bounds.x() + bounds.width() - 2,
                    bounds.y() + bounds.height() - 2, LdlibUiStyle.GRID);
            graphics.drawString(font, clipped(font, card.producer(), bounds.width() - 4),
                    bounds.x() + 2, bounds.y() + 2, LdlibUiStyle.TEXT, false);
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
            LdlibUiStyle.drawButtonBackground(graphics, bounds.x(), bounds.y(), bounds.width(), bounds.height(), active || hovered);
            graphics.drawString(font, labels[index], bounds.x() + (bounds.width() - font.width(labels[index])) / 2,
                    bounds.y() + 5, active || hovered ? LdlibUiStyle.ACCENT : LdlibUiStyle.TEXT, false);
            if (active) graphics.fill(bounds.x() + 4, bounds.y() + bounds.height() - 4,
                    bounds.x() + bounds.width() - 4, bounds.y() + bounds.height() - 3, LdlibUiStyle.ACCENT);
        }
    }

    /** English "Navigator · " plus a five-digit count is 95px, and the label keeps 26px for the fold control. */
    static final int MINI_MAP_MIN_WIDTH = 122;
    static final int MINI_MAP_LABEL_GUTTER = 26;

    static Bounds miniMapBounds(int x, int y, int width, int height, boolean collapsed) {
        int mapWidth = Math.clamp(width / 5, MINI_MAP_MIN_WIDTH, 128);
        int mapHeight = collapsed ? 18 : Math.clamp(height / 4, 64, 88);
        return new Bounds(x + width - mapWidth - 8, y + height - mapHeight - 8, mapWidth, mapHeight);
    }

    static int miniMapLabelBudget(Bounds map) {
        return map.width() - MINI_MAP_LABEL_GUTTER;
    }

    /** Width left for the title after the icon and, when present, the collapse control. */
    static int titleWidth(boolean expandable) {
        return CARD_WIDTH - 34 - (expandable ? 24 : 7);
    }

    /**
     * One line when the name fits, otherwise a second line, and a third when an ordinary
     * name such as "Light Blue Stained Glass Pane" still needs it. Anything past the third
     * line keeps an ellipsis. One- and two-line cards leave the quantity where it is; a
     * third line moves that row down, still above the footer.
     */
    static List<String> titleLines(Font font, String title, boolean expandable) {
        int width = Math.max(1, titleWidth(expandable));
        String text = title == null ? "" : title;
        if (font.width(text) <= width) return List.of(text);
        String first = wrappedLine(font, text, width);
        String rest = text.substring(Math.min(text.length(), first.length())).stripLeading();
        if (rest.isEmpty()) return List.of(clipped(font, text, width));
        if (font.width(rest) <= width) return List.of(first, rest);
        String second = wrappedLine(font, rest, width);
        String tail = rest.substring(Math.min(rest.length(), second.length())).stripLeading();
        if (tail.isEmpty()) return List.of(first, clipped(font, rest, width));
        return List.of(first, second, clipped(font, tail, width));
    }

    private static String wrappedLine(Font font, String text, int width) {
        String line = font.plainSubstrByWidth(text, width);
        if (line.isEmpty() && !text.isEmpty()) line = text.substring(0, text.offsetByCodePoints(0, 1));
        int space = line.lastIndexOf(' ');
        if (space > 0) line = line.substring(0, space);
        return line;
    }

    private static String clipped(Font font, String text, int width) {
        return font.width(text) <= width ? text
                : font.plainSubstrByWidth(text, Math.max(0, width - font.width("…"))) + "…";
    }
}
