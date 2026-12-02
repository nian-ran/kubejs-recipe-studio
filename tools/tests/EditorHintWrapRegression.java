package cn.howxu.kubejshandcopy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * The shaped-crafting helper must stay inside the editor clip in English and Chinese.
 * A line that reaches the old formWidth-16 edge used to cut the final "g." of "tag.".
 */
public final class EditorHintWrapRegression {
    /** Vanilla bitmap advances (glyph plus the 1px gap). CJK and other non-ASCII are 9. */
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
        if (spec.length() != width.length) {
            throw new ExceptionInInitializerError("advance table " + width.length + " != " + spec.length());
        }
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

    static final ToIntFunction<String> FONT = EditorHintWrapRegression::measure;

    static void check(boolean condition, String why) {
        if (!condition) throw new AssertionError(why);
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

    public static void main(String[] args) throws Exception {
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(),
                java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.neoforged.fml.ModList.of(java.util.List.of(), java.util.List.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        String enItems = lang("src/main/resources/assets/kubejs_hand_copy/lang/en_us.json",
                "screen.kubejs_hand_copy.editor.hint.items");
        String enMulti = lang("src/main/resources/assets/kubejs_hand_copy/lang/en_us.json",
                "screen.kubejs_hand_copy.editor.hint.multi");
        String zhItems = lang("src/main/resources/assets/kubejs_hand_copy/lang/zh_cn.json",
                "screen.kubejs_hand_copy.editor.hint.items");
        String zhMulti = lang("src/main/resources/assets/kubejs_hand_copy/lang/zh_cn.json",
                "screen.kubejs_hand_copy.editor.hint.multi");
        check(enMulti.contains("tag."), "English multi hint lost tag.");
        check(zhMulti.contains("标签"), "Chinese multi hint lost 标签");
        check(!enMulti.startsWith(" ") && !zhMulti.startsWith(" "), "multi hint still has a leading space");

        int checks = 0;
        for (int formWidth : new int[]{410, 450, 520, 640, 720, 800}) {
            int limit = RecipeCreatorOverlay.editorHintWidth(formWidth);
            check(limit == Math.max(1, formWidth - RecipeCreatorOverlay.EDITOR_HINT_X
                    - RecipeCreatorOverlay.EDITOR_HINT_RIGHT_GUARD), "hint width formula " + formWidth);
            // The previous wrap used formWidth-32 and drew at x=16, so a full line ended at
            // formWidth-16. "g." is 8px. A line must end at least that far inside the old edge.
            int safeRight = formWidth - 32;
            for (String label : new String[]{"en", "zh"}) {
                String primary = label.equals("en") ? enItems : zhItems;
                String multi = label.equals("en") ? enMulti : zhMulti;
                List<String> lines = new ArrayList<>();
                for (String paragraph : RecipeCreatorOverlay.editorHintParagraphs(primary, multi)) {
                    List<String> wrapped = WorkshopWidgets.wrapped(paragraph, limit, FONT);
                    check(!wrapped.isEmpty(), "empty wrap " + label + " " + formWidth);
                    assertIntact(paragraph, wrapped, label.equals("en"));
                    lines.addAll(wrapped);
                }
                String joined = String.join("\n", lines);
                check(joined.contains(label.equals("en") ? "tag." : "标签"),
                        "helper dropped the tag phrase " + label + " " + formWidth + " " + joined);
                for (String line : lines) {
                    int end = RecipeCreatorOverlay.EDITOR_HINT_X + measure(line);
                    check(measure(line) <= limit, "line wider than wrap width " + label + " " + formWidth
                            + " (" + measure(line) + ">" + limit + ") |" + line + "|");
                    check(end <= safeRight, "line reaches the clip " + label + " " + formWidth
                            + " end " + end + " safe " + safeRight + " |" + line + "|");
                    check(!line.endsWith("tas") && !line.endsWith("ta"), "mid-word clip of tag " + line);
                }
                if (label.equals("en") && formWidth <= 520) {
                    check(!awkwardShiftBreak(lines), "Shift+click still splits from input slots at " + formWidth
                            + " " + lines);
                }
            }
            var layout = CraftingGridLayout.forWidth(formWidth);
            int shapedLines = 0;
            for (String paragraph : RecipeCreatorOverlay.editorHintParagraphs(enItems, enMulti)) {
                shapedLines += WorkshopWidgets.wrapped(paragraph, limit, FONT).size();
            }
            int hintBottom = layout.hintY() + shapedLines * 11;
            check(hintBottom <= 370 - 54, "shaped hint overlaps the footer at " + formWidth
                    + " bottom " + hintBottom);
            checks++;
        }
        System.out.println("EDITOR_HINT_WRAP_PASS " + checks + " form widths");
    }

    static boolean awkwardShiftBreak(List<String> lines) {
        for (int i = 0; i < lines.size() - 1; i++) {
            if (lines.get(i).endsWith("Shift+click") && lines.get(i + 1).startsWith("input")) return true;
        }
        return false;
    }

    static void assertIntact(String paragraph, List<String> lines, boolean english) {
        if (english) {
            check(String.join(" ", lines).equals(paragraph.strip()),
                    "English wrap dropped or split a word: " + lines);
            int cursor = 0;
            String source = paragraph.strip();
            for (String line : lines) {
                int at = source.indexOf(line, cursor);
                check(at >= 0, "line is not in the source |" + line + "|");
                check(at == 0 || source.charAt(at - 1) == ' ', "mid-word start |" + line + "|");
                int end = at + line.length();
                check(end == source.length() || source.charAt(end) == ' ', "mid-word end |" + line + "|");
                cursor = end;
            }
        } else {
            check(String.join("", lines).equals(paragraph.strip()),
                    "Chinese wrap dropped characters: " + lines);
        }
    }
}
