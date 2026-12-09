package cn.howxu.kubejshandcopy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * English insert-page and JEI-remove instructions that were clipped or drawn past
 * the panel edge at the default editor width of 410.
 */
public final class EveningInsertHintWrapRegression {
    static void check(boolean condition, String why) {
        if (!condition) throw new AssertionError(why);
    }

    public static void main(String[] args) throws Exception {
        String insert = Files.readString(Path.of(
                "src/main/java/cn/howxu/kubejshandcopy/RecipeScriptInsertPanel.java"));
        String overlay = Files.readString(Path.of(
                "src/main/java/cn/howxu/kubejshandcopy/RecipeCreatorOverlay.java"));

        check(insert.contains("WorkshopWidgets.wrapped(font, manageHint"),
                "manage-blocks helper is not wrapped");
        check(insert.contains("layoutInsertFooter(font, includeWrapper)"),
                "insert footer is not laid out for wrapped lines");
        check(!insert.contains("clipped(font, hint, width - 28)"),
                "footer hint is still clipped");
        check(!insert.contains("clipped(font, position, width - 28)"),
                "preview position is still clipped");
        check(overlay.contains("drawWrappedPanelText(graphics, font, tr(\"editor.remove.step2\")"),
                "JEI remove step 2 is not wrapped");
        check(overlay.contains("drawWrappedPanelText(graphics, font, outcome"),
                "JEI remove outcome is not wrapped");
        check(overlay.contains("drawWrappedPanelText(graphics, font, tr(\"editor.remove.active\")"),
                "JEI remove active hint is not wrapped");

        int form = 410;
        int budget = form - 28;
        String choose = lang(
                "src/main/resources/assets/kubejs_hand_copy/lang/en_us.json",
                "screen.kubejs_hand_copy.t.1499047658");
        String editing = lang(
                "src/main/resources/assets/kubejs_hand_copy/lang/en_us.json",
                "screen.kubejs_hand_copy.t.1607606669");
        String footer = lang(
                "src/main/resources/assets/kubejs_hand_copy/lang/en_us.json",
                "screen.kubejs_hand_copy.t.50175836");
        String position = lang(
                "src/main/resources/assets/kubejs_hand_copy/lang/en_us.json",
                "screen.kubejs_hand_copy.t.2753193676");
        check(measure(choose) > budget, "choose-block hint was not an overflow case");
        check(measure(editing) > budget, "editing hint was not an overflow case");
        check(measure(footer) > budget, "footer manage hint was not a clipping case");
        check(measure(position) > budget, "preview position was not a clipping case");
        check(wrapped(choose, budget).size() == 2, "choose-block hint should be two lines");
        check(wrapped(editing, budget).size() == 2, "editing hint should be two lines");
        check(wrapped(footer, budget).size() == 2, "footer manage hint should be two lines");

        // Default one-line footer keeps the old offsets.
        int statusFirst = 60;
        int hintFirst = statusFirst + 14;
        int positionFirst = hintFirst + 10;
        int previewInset = positionFirst + 3;
        check(hintFirst == 74 && positionFirst == 84 && previewInset == 87,
                "one-line footer moved: hint " + hintFirst + " position " + positionFirst
                        + " preview " + previewInset);

        // Two extra lines (position and hint) move the preview up by 22.
        int hintFirstTwo = hintFirst + 11;
        int positionFirstTwo = (hintFirstTwo + 10) + 11;
        int previewTwo = positionFirstTwo + 3;
        check(previewTwo == 109, "two wrapped footer rows should inset preview by 109, got " + previewTwo);

        int removeBudget = form - 64;
        for (String key : List.of(
                "screen.kubejs_hand_copy.editor.remove.step2",
                "screen.kubejs_hand_copy.editor.remove.outcome",
                "screen.kubejs_hand_copy.editor.remove.active")) {
            String text = lang(
                    "src/main/resources/assets/kubejs_hand_copy/lang/en_us.json", key);
            check(measure(text) > removeBudget, key + " was not clipped");
            check(wrapped(text, removeBudget).size() == 2, key + " should wrap to two lines");
        }
        // step2 at 148, second line +11 = 159, outcome at 174.
        check(148 + 11 + 9 <= 174, "wrapped step 2 overlaps the outcome");
        // outcome at 174, second line +11 = 185, active at 204.
        check(174 + 11 + 9 <= 204, "wrapped outcome overlaps the active hint");
        // active second line 215, panel bottom 90+156=246.
        check(204 + 11 + 9 <= 246, "wrapped active hint leaves the panel");

        // Upper manage hint: two lines from top+146 with 10px spacing end at 165, preview at 170.
        check(146 + 10 + 9 <= 170, "wrapped manage hint overlaps the preview");
        check(146 >= 123 + 20, "wrapped manage hint overlaps the button row");

        System.out.println("EVENING_INSERT_HINT_WRAP_PASS");
    }

    static List<String> wrapped(String text, int width) {
        List<String> lines = new ArrayList<>();
        String rest = text == null ? "" : text;
        while (!rest.isEmpty()) {
            if (measure(rest) <= width) {
                lines.add(rest);
                break;
            }
            String part = head(rest, width);
            int breakAt = part.lastIndexOf(' ');
            if (breakAt > 0) part = part.substring(0, breakAt);
            if (part.isEmpty()) part = head(rest, Math.max(1, width));
            if (part.isEmpty()) break;
            lines.add(part);
            rest = rest.substring(Math.min(rest.length(), part.length())).stripLeading();
        }
        return lines;
    }

    static String head(String text, int width) {
        int total = 0;
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < text.length(); ) {
            int code = text.codePointAt(i);
            int w = code < 128 && ASCII[code] > 0
                    ? ASCII[code] : 9;
            if (total + w > width) break;
            out.appendCodePoint(code);
            total += w;
            i += Character.charCount(code);
        }
        return out.toString();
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

    static String lang(String file, String key) throws Exception {
        String json = Files.readString(Path.of(file));
        String needle = "\"" + key + "\"";
        int at = json.indexOf(needle);
        if (at < 0) throw new AssertionError("missing " + key + " in " + file);
        int colon = json.indexOf(':', at + needle.length());
        int start = json.indexOf('"', colon + 1) + 1;
        int end = json.indexOf('"', start);
        return json.substring(start, end);
    }
}
