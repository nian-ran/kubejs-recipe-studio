package cn.howxu.kubejshandcopy;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.imageio.ImageIO;

/** Draws the production card/controls and checks their occupied rectangles. Not an in-game render. */
public final class GraphUiPreview {
    private static int checks;
    private static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
        checks++;
    }
    public static void main(String[] args) throws Exception {
        Font font = new Font();
        List<RecipeGraphView.Card> cards = List.of(
                new RecipeGraphView.Card("动力合成器", "×3", "制作 ×1", LdlibUiStyle.ACCENT, "", "", true, false, false, false, false, false),
                new RecipeGraphView.Card("魔力工作台", "×1", "共用 · 5 处", LdlibUiStyle.ACCENT, "+3", "1/3", true, false, true, true, false, false),
                new RecipeGraphView.Card("橡木原木", "用量见各路需求", "原料", 0xFF465872, "", "", false, false, false, false, false, false),
                new RecipeGraphView.Card("非常长的物品名称与组件", "×100000 mB · 25%", "概率产物", 0xFF6D4E18, "+12345", "12/1234", true, true, false, false, true, true),
                new RecipeGraphView.Card("循环引用的配方", "×1", "循环引用", 0xFF943346, "", "", false, false, false, false, false, false),
                new RecipeGraphView.Card("未识别的复杂材料", "材料待识别", "查看配方定义", 0xFF535568, "", "", false, false, false, false, false, false));
        GuiGraphics preview = new GuiGraphics(472, 282);
        preview.fill(0, 0, 472, 282, LdlibUiStyle.FACE);
        RecipeGraphView.drawModes(preview, font, 10, 5, 0, -1, -1);
        preview.drawString(font, "配方节点 / 状态 / 共享依赖", 10, 37, LdlibUiStyle.TEXT, false);
        for (int index = 0; index < cards.size(); index++) {
            GuiGraphics card = new GuiGraphics(RecipeGraphView.CARD_WIDTH, RecipeGraphView.CARD_HEIGHT);
            RecipeGraphView.drawCard(card, font, 0, 0, cards.get(index));
            var icon = new GuiGraphics.Rect(RecipeGraphView.ICON_X, RecipeGraphView.ICON_Y, 18, 18);
            for (var label : card.labels) {
                check(!label.bounds().overlaps(icon), "text crosses item icon: " + label.text());
                check(label.bounds().x() >= 6 && label.bounds().y() >= 5
                        && label.bounds().x() + label.bounds().width() <= RecipeGraphView.CARD_WIDTH - 5
                        && label.bounds().y() + 9 <= RecipeGraphView.CARD_HEIGHT - 3, "text outside card: " + label.text());
            }
            for (int first = 0; first < card.labels.size(); first++) for (int second = first + 1; second < card.labels.size(); second++)
                check(!card.labels.get(first).bounds().overlaps(card.labels.get(second).bounds()), "card labels overlap");
            check(card.fills.stream().noneMatch(fill -> fill.bounds().height() <= 2 && fill.bounds().overlaps(icon)),
                    "decorative line crosses icon");
            if (cards.get(index).expandable()) check(!card.labels.getFirst().bounds().overlaps(
                    new GuiGraphics.Rect(RecipeGraphView.collapseBounds(0, 0).x(), 5, 14, 14)), "title crosses collapse button");
            int x = 10 + index % 3 * 157, y = 60 + index / 3 * 86;
            preview.blit(card.image, x, y, RecipeGraphView.CARD_WIDTH, RecipeGraphView.CARD_HEIGHT,
                    0, 0, RecipeGraphView.CARD_WIDTH, RecipeGraphView.CARD_HEIGHT);
            preview.fill(x + RecipeGraphView.ICON_X, y + RecipeGraphView.ICON_Y,
                    x + RecipeGraphView.ICON_X + 18, y + RecipeGraphView.ICON_Y + 18, 0xFF3A3A3A);
            preview.drawString(font, "物", x + RecipeGraphView.ICON_X + 4, y + RecipeGraphView.ICON_Y + 4, LdlibUiStyle.TEXT, false);
        }
        for (int width : new int[]{180, 360, 640, 1280}) for (int height : new int[]{130, 280, 720}) {
            var expanded = RecipeGraphView.miniMapBounds(0, 0, width, height, false);
            var collapsed = RecipeGraphView.miniMapBounds(0, 0, width, height, true);
            check(expanded.x() >= 0 && expanded.y() >= 0 && expanded.x() + expanded.width() < width
                    && expanded.y() + expanded.height() < height, "map outside viewport");
            check(collapsed.x() == expanded.x() && collapsed.y() + collapsed.height() == expanded.y() + expanded.height(), "collapse must keep bottom-right anchor");
            check(collapsed.height() == 18 && collapsed.height() < expanded.height(), "collapse reduces obstruction");
        }
        for (int index = 0; index < 3; index++) {
            var bounds = RecipeGraphView.modeBounds(10, 5, index);
            check(RecipeGraphView.modeAt(10, 5, bounds.x() + bounds.width() / 2., bounds.y() + 8) == index,
                    "mode click does not select its visible button");
        }
        check(RecipeGraphView.modeAt(10, 5, -1, -1) == -1, "outside click selects mode");
        checkOrdinaryTitles(font);
        preview.drawString(font, "布局预览：占位图标；字体由软件渲染", 10, 252, LdlibUiStyle.SECONDARY, false);
        Path output = Path.of("build/reports/ui/graph-cards.png");
        Files.createDirectories(output.getParent());
        BufferedImage large = new BufferedImage(1416, 846, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = large.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        graphics.drawImage(preview.image, 0, 0, large.getWidth(), large.getHeight(), null);
        graphics.dispose(); ImageIO.write(large, "png", output.toFile());
        System.out.println("GRAPH_UI_PASS " + checks + " checks; preview: " + output);
    }

    /**
     * Cards are drawn at native size, which is what the canvas shows at the default zoom of 1.
     * Ordinary names have to be complete, inside the card, and clear of the icon, collapse control and quantity.
     */
    private static void checkOrdinaryTitles(Font font) {
        String[] names = {
                "Oak Log",
                "Stripped Oak Wood",
                "Stripped Spruce Wood",
                "Stripped Birch Wood",
                "Stripped Jungle Wood",
                "Stripped Acacia Wood",
                "Stripped Dark Oak Wood",
                "Stripped Mangrove Wood",
                "Stripped Cherry Wood",
                "Stripped Pale Oak Wood",
                "Stripped Bamboo Block",
                "Enchanted Golden Apple",
                "Block of Stripped Oak",
                "Light Blue Stained Glass Pane",
                "Light Gray Stained Glass Pane",
                "Magenta Stained Glass Pane",
                "White Stained Glass Pane",
                "Pink Stained Glass Pane",
                "Purple Stained Glass Pane",
                "Orange Stained Glass Pane",
                "Yellow Stained Glass Pane",
                "Black Stained Glass Pane",
                "Brown Stained Glass Pane",
                "Green Stained Glass Pane",
                "Lime Stained Glass Pane",
                "Blue Stained Glass Pane",
                "Red Stained Glass Pane",
                "Gray Stained Glass Pane",
                "Cyan Stained Glass Pane"
        };
        var icon = new GuiGraphics.Rect(RecipeGraphView.ICON_X, RecipeGraphView.ICON_Y, 18, 18);
        for (String name : names) {
            for (boolean expandable : new boolean[]{true, false}) {
                GuiGraphics card = new GuiGraphics(RecipeGraphView.CARD_WIDTH, RecipeGraphView.CARD_HEIGHT);
                RecipeGraphView.drawCard(card, font, 0, 0, new RecipeGraphView.Card(
                        name, "×1", "Raw", 0xFF465872, "", "", expandable, false, false, false, false, false));
                List<String> lines = RecipeGraphView.titleLines(font, name, expandable);
                check(!lines.isEmpty(), "missing title lines for " + name);
                check(String.join(" ", lines).equals(name),
                        "title not fully visible at default zoom: " + lines + " vs " + name);
                for (String line : lines) check(line.indexOf('…') < 0, "title still clipped: " + lines);
                check(card.labels.size() >= lines.size() + 2, "title, quantity or state was not drawn for " + name);
                int[] rowY = switch (lines.size()) {
                    case 1 -> new int[]{10};
                    case 2 -> new int[]{7, 16};
                    case 3 -> new int[]{5, 14, 23};
                    default -> throw new AssertionError("title grew past three lines: " + name + " " + lines);
                };
                var quantity = card.labels.get(lines.size());
                check(quantity.text().equals("×1"), "quantity changed: " + quantity.text());
                int quantityY = lines.size() > 2 ? 32 : 25;
                check(quantity.bounds().y() == quantityY, "quantity row moved: " + name + " " + quantity.bounds());
                for (int index = 0; index < lines.size(); index++) {
                    var label = card.labels.get(index);
                    check(label.text().equals(lines.get(index)), "drawn title differs for " + name);
                    var bounds = label.bounds();
                    check(bounds.y() == rowY[index], "title row moved: " + name + " " + bounds);
                    check(!bounds.overlaps(icon), "title crosses the icon: " + name);
                    check(bounds.x() >= 34 && bounds.y() >= 5
                            && bounds.x() + bounds.width() <= RecipeGraphView.CARD_WIDTH - (expandable ? 20 : 5)
                            && bounds.y() + bounds.height() <= quantityY, "title escapes its row: " + name + " " + bounds);
                    if (expandable) {
                        var collapse = RecipeGraphView.collapseBounds(0, 0);
                        check(!bounds.overlaps(new GuiGraphics.Rect(collapse.x(), collapse.y(), collapse.width(), collapse.height())),
                                "title crosses collapse: " + name);
                    }
                    check(!quantity.bounds().overlaps(bounds), "title overlaps quantity: " + name);
                }
                var state = card.labels.get(lines.size() + 1);
                check(state.text().equals("Raw"), "state footer missing");
                check(state.bounds().y() == 47, "state footer moved: " + name);
                check(!quantity.bounds().overlaps(state.bounds()), "quantity overlaps the footer: " + name);
            }
        }
        checkOverflowKeepsFooter(font);
        checkProducerCountFits(font);
    }

    /** A name that cannot fit three lines still ellipsizes, and the footer stays put. */
    private static void checkOverflowKeepsFooter(Font font) {
        String name = "Stained Stained Stained Stained Stained Stained";
        GuiGraphics card = new GuiGraphics(RecipeGraphView.CARD_WIDTH, RecipeGraphView.CARD_HEIGHT);
        RecipeGraphView.drawCard(card, font, 0, 0, new RecipeGraphView.Card(
                name, "×1", "Raw", 0xFF465872, "+2", "99/99", true, false, false, false, false, false));
        List<String> lines = RecipeGraphView.titleLines(font, name, true);
        check(lines.size() == 3, "overflow title did not stay on three lines: " + lines);
        check(lines.get(2).indexOf('…') >= 0, "overflow title dropped the ellipsis: " + lines);
        check(card.labels.get(2).text().equals(lines.get(2)), "drawn overflow title differs");
        var quantity = card.labels.get(3);
        check(quantity.bounds().y() == 32, "overflow quantity left its row");
        check(card.labels.get(4).text().equals("Raw") && card.labels.get(4).bounds().y() == 47,
                "overflow moved the state footer");
        for (int index = 0; index < 3; index++) {
            check(!card.labels.get(index).bounds().overlaps(quantity.bounds()), "overflow title covers quantity");
        }
        var badge = RecipeGraphView.producerBounds(0, 0);
        var producer = card.labels.stream().filter(label -> label.text().equals("99/99")).findFirst().orElseThrow();
        check(producer.text().indexOf('…') < 0, "two-digit producer count still clipped: " + producer.text());
        check(!producer.bounds().overlaps(card.labels.get(4).bounds()), "producer count covers the state");
        check(producer.bounds().x() >= badge.x() && producer.bounds().x() + producer.bounds().width() <= badge.x() + badge.width(),
                "producer count leaves its badge");
        var extra = card.labels.stream().filter(label -> label.text().startsWith("+")).findFirst().orElseThrow();
        check(!extra.bounds().overlaps(quantity.bounds()), "extra-output badge covers the lowered quantity");
    }

    private static void checkProducerCountFits(Font font) {
        check(font.width("99/99") <= RecipeGraphView.producerTextWidth(),
                "producer badge cannot hold a two-digit count");
        check(font.width("9/9") <= RecipeGraphView.producerTextWidth(), "single-digit producer count no longer fits");
    }
}
