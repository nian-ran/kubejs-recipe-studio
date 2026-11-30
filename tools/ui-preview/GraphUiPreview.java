package cn.howxu.kubejshandcopy;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;

/** Draws the production card/controls and checks their occupied rectangles. Not an in-game render. */
public final class GraphUiPreview {
    private static int checks;
    private static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
        checks++;
    }
    private static int sourceColor(String source, String name) {
        var matcher = Pattern.compile("\\b" + name + " = (0x[0-9A-Fa-f]+)").matcher(source);
        if (!matcher.find()) throw new IllegalArgumentException(name);
        return (int)Long.parseLong(matcher.group(1).substring(2), 16);
    }
    public static void main(String[] args) throws Exception {
        String source = Files.readString(Path.of("src/main/java/cn/howxu/kubejshandcopy/Ae2UiStyle.java"));
        Ae2UiStyle.load(Path.of("build/tmp/ae2-ui-assets/assets/ae2"), sourceColor(source, "TEXT"),
                sourceColor(source, "SECONDARY"), sourceColor(source, "ACCENT"));
        Font font = new Font();
        List<RecipeGraphView.Card> cards = List.of(
                new RecipeGraphView.Card("动力合成器", "×3", "制作 ×1", Ae2UiStyle.ACCENT, "", "", true, false, false, false, false, false),
                new RecipeGraphView.Card("魔力工作台", "×1", "共用 · 5 处", Ae2UiStyle.ACCENT, "+3", "1/3", true, false, true, true, false, false),
                new RecipeGraphView.Card("橡木原木", "用量见各路需求", "原料", 0xFF465872, "", "", false, false, false, false, false, false),
                new RecipeGraphView.Card("非常长的物品名称与组件", "×100000 mB · 25%", "概率产物", 0xFF6D4E18, "+12345", "12/1234", true, true, false, false, true, true),
                new RecipeGraphView.Card("循环引用的配方", "×1", "循环引用", 0xFF943346, "", "", false, false, false, false, false, false),
                new RecipeGraphView.Card("未识别的复杂材料", "材料待识别", "查看配方定义", 0xFF535568, "", "", false, false, false, false, false, false));
        GuiGraphics preview = new GuiGraphics(472, 282);
        preview.fill(0, 0, 472, 282, 0xFFCBCCD4);
        RecipeGraphView.drawModes(preview, font, 10, 5, 0, -1, -1);
        preview.drawString(font, "配方节点 / 状态 / 共享依赖", 10, 37, Ae2UiStyle.TEXT, false);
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
                    x + RecipeGraphView.ICON_X + 18, y + RecipeGraphView.ICON_Y + 18, 0xFFADB0C4);
            preview.drawString(font, "物", x + RecipeGraphView.ICON_X + 4, y + RecipeGraphView.ICON_Y + 4, Ae2UiStyle.TEXT, false);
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
        preview.drawString(font, "布局预览：占位图标；字体由软件渲染", 10, 252, Ae2UiStyle.SECONDARY, false);
        Path output = Path.of("build/reports/ui/graph-cards.png");
        Files.createDirectories(output.getParent());
        BufferedImage large = new BufferedImage(1416, 846, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = large.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        graphics.drawImage(preview.image, 0, 0, large.getWidth(), large.getHeight(), null);
        graphics.dispose(); ImageIO.write(large, "png", output.toFile());
        System.out.println("GRAPH_UI_PASS " + checks + " checks; preview: " + output);
    }
}
