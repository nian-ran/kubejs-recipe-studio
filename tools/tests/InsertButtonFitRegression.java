package cn.howxu.kubejshandcopy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Insert-page buttons that used to clip their English labels:
 * Delete block, Reload scripts and recipes, Insert at the selected position.
 */
public final class InsertButtonFitRegression {
    static void check(boolean condition, String why) {
        if (!condition) throw new AssertionError(why);
    }

    public static void main(String[] args) throws Exception {
        String delete = EditorHintWrapRegression.lang(
                "src/main/resources/assets/kubejs_hand_copy/lang/en_us.json",
                "screen.kubejs_hand_copy.insert.delete_block");
        String reload = EditorHintWrapRegression.lang(
                "src/main/resources/assets/kubejs_hand_copy/lang/en_us.json",
                "screen.kubejs_hand_copy.t.3919542456");
        String insert = EditorHintWrapRegression.lang(
                "src/main/resources/assets/kubejs_hand_copy/lang/en_us.json",
                "screen.kubejs_hand_copy.t.128352135");
        check(delete.equals("Delete block"), "English delete-block label changed: " + delete);
        check(reload.equals("Reload scripts and recipes"), "English reload label changed: " + reload);
        check(insert.equals("Insert at the selected position"), "English insert label changed: " + insert);

        String source = Files.readString(Path.of("src/main/java/cn/howxu/kubejshandcopy/RecipeScriptInsertPanel.java"));
        int reloadWidth = constant(source, "INSERT_FOOTER_RELOAD_WIDTH");
        int actionWidth = constant(source, "INSERT_FOOTER_ACTION_WIDTH");
        int deleteWidth = constant(source, "MANAGE_DELETE_WIDTH");
        int rightMargin = constant(source, "INSERT_FOOTER_RIGHT_MARGIN");
        int gap = constant(source, "INSERT_FOOTER_GAP");
        int deleteX = constant(source, "MANAGE_DELETE_X");
        int jeiX = constant(source, "MANAGE_JEI_DELETE_X");
        int jeiWidth = constant(source, "MANAGE_JEI_DELETE_WIDTH");
        int stageX = constant(source, "MANAGE_STAGE_X");
        int stageWidth = constant(source, "MANAGE_STAGE_WIDTH");

        int inset = 6;
        check(EditorHintWrapRegression.measure(delete) <= deleteWidth - inset,
                "Delete block still clipped " + EditorHintWrapRegression.measure(delete) + " > " + (deleteWidth - inset));
        check(EditorHintWrapRegression.measure(reload) <= reloadWidth - inset,
                "Reload scripts and recipes still clipped " + EditorHintWrapRegression.measure(reload) + " > " + (reloadWidth - inset));
        check(EditorHintWrapRegression.measure(insert) <= actionWidth - inset,
                "Insert at the selected position still clipped " + EditorHintWrapRegression.measure(insert) + " > " + (actionWidth - inset));

        int form = 410;
        int actionX = form - rightMargin - actionWidth;
        int reloadX = actionX - gap - reloadWidth;
        check(reloadX >= 14, "reload button crosses the left inset " + reloadX);
        check(actionX + actionWidth == form - rightMargin, "action button lost its right margin");

        int editEnd = 70 + 62;
        check(deleteX >= editEnd + 4, "delete overlaps edit");
        check(jeiX >= deleteX + deleteWidth + 4, "JEI delete overlaps delete");
        check(stageX >= jeiX + jeiWidth + 4, "stage overlaps JEI delete");
        check(stageX + stageWidth <= form - 8, "stage button crosses the form edge " + (stageX + stageWidth));

        check(source.contains("insertFooterReloadX(left, width)"), "reload draw/click does not use shared x");
        check(source.contains("insertFooterActionX(left, width)"), "action draw/click does not use shared x");
        check(!source.contains("left + width - 294"), "old reload x remains");
        System.out.println("INSERT_BUTTON_FIT_PASS");
    }

    private static int constant(String source, String name) {
        Matcher matcher = Pattern.compile("static final int " + name + " = (\\d+);").matcher(source);
        check(matcher.find(), "missing constant " + name);
        return Integer.parseInt(matcher.group(1));
    }
}
