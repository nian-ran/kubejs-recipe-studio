package cn.howxu.kubejshandcopy;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The manage-blocks header used to limit the selected block title to
 * max(40, width - 410). At the default editor width of 410 that left 40px,
 * so a recipe id such as minecraft:oak_planks was cut even though the row
 * continues until the Back to insert button.
 */
public final class InsertBlockTitleFitRegression {
    static void check(boolean condition, String why) {
        if (!condition) throw new AssertionError(why);
    }

    public static void main(String[] args) throws Exception {
        String source = Files.readString(Path.of(
                "src/main/java/cn/howxu/kubejshandcopy/RecipeScriptInsertPanel.java"));
        check(!source.contains("width - 410"), "selected block title still uses width - 410");
        check(source.contains("selectedBlockRowWidth(width)"), "selected block line does not use the row width");

        int defaultWidth = 410;
        int row = selectedBlockRowWidth(source, defaultWidth);
        check(row == defaultWidth - 150, "default row width " + row);

        // Back to insert is drawn at left + width - 126 and is 112 wide.
        int textStart = 14;
        int backButtonLeft = defaultWidth - 126;
        int textEnd = textStart + row;
        check(textEnd <= backButtonLeft - 8,
                "title row reaches the Back button: end " + textEnd + " button " + backButtonLeft);

        String prefix = "Block 1 / 12 · ";
        String title = "minecraft:stripped_oak_wood";
        int prefixWidth = measure(prefix);
        int titleWidth = measure(title);
        check(prefixWidth + titleWidth <= row,
                "stripped oak wood title does not fit at default width: "
                        + (prefixWidth + titleWidth) + " > " + row);

        int oldBudget = Math.max(40, defaultWidth - 410);
        check(titleWidth > oldBudget, "old 40px budget was not the clipping case");

        System.out.println("INSERT_BLOCK_TITLE_FIT_PASS row=" + row
                + " title=" + titleWidth + " prefix=" + prefixWidth);
    }


    static final int[] ASCII = new int[128];
    static {
        String spec = ""
                + " !\"#$%&'()*+,-./0123456789:;<=>?@ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]^_`abcdefghijklmnopqrstuvwxyz{|}~";
        int[] width = {
                4, 2, 4, 6, 6, 6, 6, 2, 4, 4, 4, 6, 2, 6, 2, 6,
                6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 2, 2, 5, 6, 5, 6, 7,
                6, 6, 6, 6, 6, 6, 6, 6, 4, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6,
                4, 6, 4, 6, 6, 3,
                6, 6, 6, 6, 6, 5, 6, 6, 2, 6, 5, 3, 6, 6, 6, 6, 6, 6, 6, 4, 6, 6, 6, 6, 6, 6,
                4, 2, 4, 7
        };
        for (int i = 0; i < spec.length(); i++) ASCII[spec.charAt(i)] = width[i];
    }

    static int measure(String text) {
        int total = 0;
        for (int i = 0; i < text.length(); ) {
            int code = text.codePointAt(i);
            total += code < 128 && ASCII[code] > 0 ? ASCII[code] : 9;
            i += Character.charCount(code);
        }
        return total;
    }

    private static int selectedBlockRowWidth(String source, int width) {
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile(
                "static int selectedBlockRowWidth\\(int width\\) \\{\\s*return Math\\.max\\(40, width - (\\d+)\\);")
                .matcher(source);
        check(matcher.find(), "missing selectedBlockRowWidth");
        return Math.max(40, width - Integer.parseInt(matcher.group(1)));
    }
}
