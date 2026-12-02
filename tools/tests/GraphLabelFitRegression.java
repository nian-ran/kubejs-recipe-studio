package cn.howxu.kubejshandcopy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * English graph chrome that used to be ellipsized at the sizes the workshop actually opens.
 * The navigator count has to fit the minimum map, and the mode tooltip has to keep every word.
 */
public final class GraphLabelFitRegression {
    static void check(boolean condition, String why) {
        if (!condition) throw new AssertionError(why);
    }

    static String key(String pattern) {
        return "screen.kubejs_hand_copy.t." + Integer.toUnsignedString(pattern.hashCode());
    }

    static String lang(String file, String pattern) throws Exception {
        String json = Files.readString(Path.of(file));
        String needle = "\"" + key(pattern) + "\"";
        int at = json.indexOf(needle);
        if (at < 0) throw new AssertionError("missing " + pattern + " in " + file);
        int colon = json.indexOf(':', at + needle.length());
        int start = json.indexOf('"', colon + 1) + 1;
        int end = start;
        while (end < json.length()) {
            char character = json.charAt(end);
            if (character == '\\') {
                end += 2;
                continue;
            }
            if (character == '"') break;
            end++;
        }
        return json.substring(start, end);
    }

    /** The wrapped lines must be the original sentence, only broken so each line fits. */
    static void assertWrapped(String text, int width, String why) {
        List<String> lines = WorkshopWidgets.wrapped(text, width, EditorHintWrapRegression::measure);
        check(!lines.isEmpty(), "empty wrap " + why);
        String rest = text;
        for (String line : lines) {
            if (!rest.startsWith(line)) rest = rest.stripLeading();
            check(rest.startsWith(line), "wrap dropped text " + why + " |" + line + "| rest |" + rest + "|");
            check(EditorHintWrapRegression.measure(line) <= width, "line wider than tooltip " + why + " |" + line + "|");
            check(line.indexOf('…') < 0, "tooltip still ellipsized " + why + " |" + line + "|");
            rest = rest.substring(line.length()).stripLeading();
        }
        check(rest.isEmpty(), "wrap left unread text " + why + " |" + rest + "|");
    }

    public static void main(String[] args) throws Exception {
        String navigator = lang("src/main/resources/assets/kubejs_hand_copy/lang/en_us.json", "导航 · ");
        String crowded = navigator + "12000";
        int navigatorWidth = EditorHintWrapRegression.measure(crowded);
        for (int canvas : new int[]{180, 382, 452, 640, 1280}) {
            var map = RecipeGraphView.miniMapBounds(0, 0, canvas, 360, false);
            int budget = RecipeGraphView.miniMapLabelBudget(map);
            check(navigatorWidth <= budget, "navigator label clips at canvas " + canvas
                    + " (" + navigatorWidth + ">" + budget + ") |" + crowded + "|");
            check(map.x() >= 0 && map.x() + map.width() < canvas, "wider navigator map leaves the canvas " + canvas);
        }

        String[] patterns = {
                "聚焦：仅显示当前节点的相邻依赖",
                "主线：显示主要分支，悬停查看共享依赖",
                "全部：显示所有连接；大型配方树放大后查看更清晰",
                "全部：远景自动简化为主线；放大到 52% 后显示全部连接，悬停可查看共享原料"
        };
        for (int formWidth : new int[]{410, 450, 520, 640, 800}) {
            int canvasWidth = formWidth - 28;
            int textWidth = AeRecipeGraphCanvas.connectionTooltipTextWidth(canvasWidth);
            for (String file : new String[]{
                    "src/main/resources/assets/kubejs_hand_copy/lang/en_us.json",
                    "src/main/resources/assets/kubejs_hand_copy/lang/zh_cn.json"}) {
                for (String pattern : patterns) {
                    assertWrapped(lang(file, pattern), textWidth, file + " form " + formWidth);
                }
            }
        }
        assertCardChrome();
        System.out.println("GRAPH_LABEL_FIT_PASS");
    }

    /**
     * Quantity, state, and the alternate-recipe count are single rows. English used to be
     * longer than those rows, so the card drew an ellipsis through the status.
     */
    private static void assertCardChrome() throws Exception {
        String[] files = {
                "src/main/resources/assets/kubejs_hand_copy/lang/en_us.json",
                "src/main/resources/assets/kubejs_hand_copy/lang/zh_cn.json"
        };
        int quantityBudget = RecipeGraphView.quantityTextWidth();
        int stateBudget = RecipeGraphView.stateTextWidth(true);
        for (String file : files) {
            for (String pattern : new String[]{"用量见各路需求", "材料待识别", "产物未确定"}) {
                assertFits(lang(file, pattern), quantityBudget, "quantity " + file + " " + pattern);
            }
            for (String pattern : new String[]{
                    "查看配方定义", "代表物品", "示意图标", "概率产物", "展开上限", "循环引用", "未识别", "原料"}) {
                assertFits(lang(file, pattern), stateBudget, "state " + file + " " + pattern);
            }
            String shared = lang(file, "共用 · ") + String.format(java.util.Locale.ROOT, lang(file, "%s 处"), "99999");
            assertFits(shared, stateBudget, "shared count " + file);
            assertFits(lang(file, "制作 ×") + "99999", stateBudget, "craft batches " + file);
        }
        check(EditorHintWrapRegression.measure("99/99") <= RecipeGraphView.producerTextWidth(),
                "two-digit producer count does not fit the badge");
        check(RecipeGraphView.CARD_HEIGHT == 60, "card height changed, so edge routing would move");
    }

    private static void assertFits(String text, int budget, String why) {
        int width = EditorHintWrapRegression.measure(text);
        check(width <= budget, why + " clips (" + width + ">" + budget + ") |" + text + "|");
        check(text.indexOf('…') < 0, why + " contains an ellipsis |" + text + "|");
    }
}
