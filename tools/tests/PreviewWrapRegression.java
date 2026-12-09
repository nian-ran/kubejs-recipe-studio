package cn.howxu.kubejshandcopy;

import java.util.ArrayList;
import java.util.List;

/**
 * Staging hint, recipe-type footer, and staged-script preview must wrap on phrase
 * boundaries. The shared word wrapper stays on spaces so editor hints do not move.
 */
public final class PreviewWrapRegression {
    static void check(boolean condition, String why) {
        if (!condition) throw new AssertionError(why);
    }

    public static void main(String[] args) throws Exception {
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(),
                java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.neoforged.fml.ModList.of(java.util.List.of(), java.util.List.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();

        checkStagingHint();
        checkTypeFooter();
        checkScriptPreview();
        System.out.println("PREVIEW_WRAP_PASS");
    }

    private static void checkStagingHint() throws Exception {
        String en = EditorHintWrapRegression.lang(
                "src/main/resources/assets/kubejs_hand_copy/lang/en_us.json",
                "screen.kubejs_hand_copy.stage.empty_hint1");
        String en2 = EditorHintWrapRegression.lang(
                "src/main/resources/assets/kubejs_hand_copy/lang/en_us.json",
                "screen.kubejs_hand_copy.stage.empty_hint2");
        String zh = EditorHintWrapRegression.lang(
                "src/main/resources/assets/kubejs_hand_copy/lang/zh_cn.json",
                "screen.kubejs_hand_copy.stage.empty_hint1");
        String zh2 = EditorHintWrapRegression.lang(
                "src/main/resources/assets/kubejs_hand_copy/lang/zh_cn.json",
                "screen.kubejs_hand_copy.stage.empty_hint2");
        check(en.contains("Generate & Stage"), "English staging hint lost the button name");
        check(zh.contains("生成并暂存"), "Chinese staging hint lost 生成并暂存");

        int screenshot = RecipeCreatorOverlay.stageEmptyHintWidth(240);
        check(screenshot == 208, "empty hint width at the default column");
        List<String> shown = WorkshopWidgets.wrappedKeepingAmpersand(en, screenshot, EditorHintWrapRegression::measure);
        check(shown.equals(List.of(
                "Fill a recipe, then click",
                "Generate & Stage or press Ctrl+Enter")), "default column still splits the button name " + shown);
        List<String> old = WorkshopWidgets.wrapped(en, screenshot, EditorHintWrapRegression::measure);
        check(old.stream().anyMatch(line -> line.endsWith("&")),
                "shared wrapper changed; editor hints may move " + old);

        for (int stage = 180; stage <= 420; stage += 10) {
            int width = RecipeCreatorOverlay.stageEmptyHintWidth(stage);
            List<String> lines = WorkshopWidgets.wrappedKeepingAmpersand(en, width, EditorHintWrapRegression::measure);
            assertSpaceWrap(en, lines, width, "hint1 " + stage);
            check(lines.stream().anyMatch(line -> line.contains("Generate & Stage")),
                    "Generate & Stage split at column " + stage + " " + lines);
            check(lines.stream().noneMatch(line -> line.endsWith("&") || line.endsWith("Generate")),
                    "button name still dangling at column " + stage + " " + lines);
            List<String> second = WorkshopWidgets.wrappedKeepingAmpersand(en2, width, EditorHintWrapRegression::measure);
            check(second.equals(WorkshopWidgets.wrapped(en2, width, EditorHintWrapRegression::measure)),
                    "second English hint changed at " + stage);
            check(WorkshopWidgets.wrappedKeepingAmpersand(zh, width, EditorHintWrapRegression::measure)
                            .equals(WorkshopWidgets.wrapped(zh, width, EditorHintWrapRegression::measure)),
                    "Chinese hint1 changed at " + stage);
            check(WorkshopWidgets.wrappedKeepingAmpersand(zh2, width, EditorHintWrapRegression::measure)
                            .equals(WorkshopWidgets.wrapped(zh2, width, EditorHintWrapRegression::measure)),
                    "Chinese hint2 changed at " + stage);
            check(String.join("", WorkshopWidgets.wrapped(zh, width, EditorHintWrapRegression::measure)).contains("生成并暂存"),
                    "Chinese button name split at " + stage);
        }
    }

    private static void checkTypeFooter() throws Exception {
        String en = EditorHintWrapRegression.lang(
                "src/main/resources/assets/kubejs_hand_copy/lang/en_us.json",
                "screen.kubejs_hand_copy.type.help");
        String zh = EditorHintWrapRegression.lang(
                "src/main/resources/assets/kubejs_hand_copy/lang/zh_cn.json",
                "screen.kubejs_hand_copy.type.help");
        String enCollapsed = EditorHintWrapRegression.lang(
                "src/main/resources/assets/kubejs_hand_copy/lang/en_us.json",
                "screen.kubejs_hand_copy.type.help_collapsed");
        String zhCollapsed = EditorHintWrapRegression.lang(
                "src/main/resources/assets/kubejs_hand_copy/lang/zh_cn.json",
                "screen.kubejs_hand_copy.type.help_collapsed");
        String enCount = EditorHintWrapRegression.lang(
                "src/main/resources/assets/kubejs_hand_copy/lang/en_us.json",
                "screen.kubejs_hand_copy.type.count");
        String zhCount = EditorHintWrapRegression.lang(
                "src/main/resources/assets/kubejs_hand_copy/lang/zh_cn.json",
                "screen.kubejs_hand_copy.type.count");
        String[] enPhrases = {"Ctrl+F search", "Scroll/arrows browse", "Enter select", "Space favorite"};
        String[] zhPhrases = {"Ctrl+F 搜索", "滚轮/方向键浏览", "Enter选择", "Space收藏"};
        String[] enCollapsedPhrases = {"Categories are collapsed", "Click + to expand", "Ctrl+F to search"};
        String[] zhCollapsedPhrases = {"分类已收起", "点击 + 展开配方类型", "Ctrl+F 搜索"};

        for (int form : new int[]{410, 420, 430, 450, 480, 520, 640, 800}) {
            for (int[] count : new int[][]{{3, 8}, {12, 158}, {1, 1}, {20, 229}}) {
                assertFooter(en, enPhrases, helpWidth(form, enCount, count[0], count[1]), "en " + form);
                assertFooter(zh, zhPhrases, helpWidth(form, zhCount, count[0], count[1]), "zh " + form);
                assertFooter(enCollapsed, enCollapsedPhrases, helpWidth(form, enCount, count[0], count[1]),
                        "en collapsed " + form);
                assertFooter(zhCollapsed, zhCollapsedPhrases, helpWidth(form, zhCount, count[0], count[1]),
                        "zh collapsed " + form);
            }
        }

        int bugWidth = WorkshopTypeListPanel.footerHelpWidth(430,
                EditorHintWrapRegression.measure(fillCount(enCount, 3, 8)));
        List<String> bug = WorkshopWidgets.wrappedAtSeparators(en, bugWidth, EditorHintWrapRegression::measure);
        check(bug.equals(List.of(
                "Ctrl+F search · Scroll/arrows browse",
                "Enter select · Space favorite")), "Enter select still splits " + bug + " width " + bugWidth);
        List<String> old = WorkshopWidgets.wrapped(en, bugWidth, EditorHintWrapRegression::measure);
        check(old.stream().anyMatch(line -> line.endsWith("Enter")),
                "shared wrapper no longer shows the old footer split " + old);
    }

    private static int helpWidth(int formWidth, String countPattern, int categories, int types) {
        return WorkshopTypeListPanel.footerHelpWidth(formWidth,
                EditorHintWrapRegression.measure(fillCount(countPattern, categories, types)));
    }

    private static String fillCount(String pattern, int categories, int types) {
        return pattern.replaceFirst("%s", Integer.toString(categories)).replaceFirst("%s", Integer.toString(types));
    }

    private static void assertFooter(String text, String[] phrases, int width, String why) {
        List<String> lines = WorkshopWidgets.wrappedAtSeparators(text, width, EditorHintWrapRegression::measure);
        check(!lines.isEmpty(), "empty footer " + why);
        check(lines.size() <= 2, "footer taller than two lines " + why + " " + lines);
        for (String line : lines) {
            check(EditorHintWrapRegression.measure(line) <= width, "footer line too wide " + why + " |" + line + "|");
            check(!line.startsWith("·") && !line.endsWith("·"), "separator left dangling " + why + " |" + line + "|");
        }
        for (String phrase : phrases) {
            check(lines.stream().anyMatch(line -> line.contains(phrase)),
                    "phrase split " + phrase + " " + why + " " + lines);
        }
        assertSeparatorCoverage(text, lines, why);
    }

    private static void assertSeparatorCoverage(String text, List<String> lines, String why) {
        int cursor = 0;
        for (String line : lines) {
            if (text.startsWith(" · ", cursor)) cursor += 3;
            check(text.startsWith(line, cursor), "footer dropped text " + why + " |" + line + "|");
            cursor += line.length();
        }
        check(cursor == text.length(), "footer left unread text " + why);
    }

    private static void checkScriptPreview() {
        String shaped = "    event.shaped(Item.of('minecraft:stripped_oak_wood'), ['AA'], { 'A': Item.of('minecraft:stripped_oak_wood'), })";
        String script = "ServerEvents.recipes(event => {\n" + shaped + "\n})";
        int screenshot = RecipeCreatorOverlay.stageScriptPreviewWidth(240);
        check(screenshot == 198, "script preview width at the default column");

        for (int stage = 180; stage <= 420; stage += 10) {
            int width = RecipeCreatorOverlay.stageScriptPreviewWidth(stage);
            List<String> lines = WorkshopWidgets.wrappedScript(script, width, EditorHintWrapRegression::measure);
            assertScriptRestored(script, lines, width, "stage " + stage);
            assertNotSplit(lines, "minecraft", "stage " + stage);
            assertNotSplit(lines, "stripped_oak_wood", "stage " + stage);
            check(lines.stream().noneMatch(line -> line.isBlank() && !line.isEmpty()),
                    "preview kept a whitespace-only line at " + stage + " " + lines);
        }

        List<String> shown = WorkshopWidgets.wrappedScript(script, screenshot, EditorHintWrapRegression::measure);
        boolean colonBreak = false;
        for (int index = 0; index < shown.size() - 1; index++) {
            if (shown.get(index).endsWith("minecraft:") && shown.get(index + 1).startsWith("stripped_oak_wood")) {
                colonBreak = true;
            }
        }
        check(colonBreak, "resource id still hard-wrapped " + shown);

        String path = "oak_".repeat(40) + "wood";
        check(EditorHintWrapRegression.measure(path) > screenshot, "long path should exceed the preview");
        String longLine = "Item.of('minecraft:" + path + "')";
        List<String> longLines = WorkshopWidgets.wrappedScriptLine(longLine, screenshot, EditorHintWrapRegression::measure);
        assertScriptRestored(longLine, longLines, screenshot, "long path");
        assertNotSplit(longLines, "minecraft", "long path");
        check(longLines.stream().anyMatch(line -> line.endsWith("minecraft:")),
                "long path did not break after the namespace " + longLines);
        check(longLines.size() > 2, "a path wider than the preview should hard-break " + longLines.size());

        String block = "Z".repeat(80);
        List<String> hard = WorkshopWidgets.wrappedScriptLine(block, 50, EditorHintWrapRegression::measure);
        check(String.join("", hard).equals(block), "hard break dropped characters");
        check(hard.size() > 1, "hard break did not wrap a token wider than the preview");
        check(hard.stream().allMatch(line -> EditorHintWrapRegression.measure(line) <= 50),
                "hard break exceeded the width " + hard);

        String mapping = "{ 'A': Item.of('minecraft:stone'), }";
        List<String> keys = WorkshopWidgets.wrappedScriptLine(mapping, screenshot, EditorHintWrapRegression::measure);
        assertScriptRestored(mapping, keys, screenshot, "mapping");
        for (int index = 0; index < keys.size() - 1; index++) {
            check(!(keys.get(index).endsWith("'A'") && keys.get(index + 1).startsWith(":")),
                    "mapping key split from its colon " + keys);
        }

        List<String> blank = WorkshopWidgets.wrappedScript("ServerEvents.recipes(event => {\n\n})",
                screenshot, EditorHintWrapRegression::measure);
        check(blank.equals(List.of("ServerEvents.recipes(event => {", "", "})")),
                "blank source line was dropped " + blank);
    }

    private static void assertScriptRestored(String script, List<String> lines, int width, String why) {
        List<String> expected = new ArrayList<>();
        for (String source : script.split("\\R", -1)) {
            if (source.isEmpty()) {
                expected.add("");
                continue;
            }
            List<String> parts = WorkshopWidgets.wrappedScriptLine(source, width, EditorHintWrapRegression::measure);
            check(String.join("", parts).equals(source), "script characters changed " + why + " " + parts);
            expected.addAll(parts);
        }
        check(lines.equals(expected), "script line structure changed " + why + " " + lines);
        for (String line : lines) {
            check(line.isEmpty() || EditorHintWrapRegression.measure(line) <= width,
                    "script line wider than the preview " + why + " (" + EditorHintWrapRegression.measure(line)
                            + ">" + width + ") |" + line + "|");
        }
    }

    private static void assertNotSplit(List<String> lines, String token, String why) {
        for (int index = 0; index < lines.size(); index++) {
            String line = lines.get(index);
            for (int length = 1; length < token.length(); length++) {
                if (!line.endsWith(token.substring(0, length))) continue;
                String next = index + 1 < lines.size() ? lines.get(index + 1) : "";
                check(!next.startsWith(token.substring(length)),
                        token + " split " + why + " |" + line + "| / |" + next + "|");
            }
        }
    }

    private static void assertSpaceWrap(String text, List<String> lines, int width, String why) {
        check(String.join(" ", lines).equals(text), "wrap dropped words " + why + " " + lines);
        int cursor = 0;
        for (String line : lines) {
            int at = text.indexOf(line, cursor);
            check(at == cursor, "wrap skipped text " + why + " |" + line + "|");
            check(EditorHintWrapRegression.measure(line) <= width, "line too wide " + why + " |" + line + "|");
            cursor = at + line.length();
            if (cursor < text.length()) {
                check(text.charAt(cursor) == ' ', "broke mid-word " + why + " |" + line + "|");
                cursor++;
            }
        }
        check(cursor == text.length(), "wrap left text " + why);
    }
}
