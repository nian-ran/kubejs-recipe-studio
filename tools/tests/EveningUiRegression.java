package cn.howxu.kubejshandcopy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Fullscreen empty-canvas copy, staging status wrap, and Chinese workshop sides.
 * The afternoon wrap helpers stay on their own breaks; this only checks the evening cases.
 */
public final class EveningUiRegression {
    static void check(boolean condition, String why) {
        if (!condition) throw new AssertionError(why);
    }

    public static void main(String[] args) throws Exception {
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(),
                java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.neoforged.fml.ModList.of(java.util.List.of(), java.util.List.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();

        checkEmptySubtitle();
        checkStageStatus();
        checkChineseSides();
        System.out.println("EVENING_UI_PASS");
    }

    private static void checkEmptySubtitle() throws Exception {
        String root = "从上方选择根配方，或搜索目标物品。";
        String roots = "调整搜索条件，或切换配方来源。";
        String fullRoot = "按 Esc 退出全屏后，再选择根配方或搜索目标物品。";
        String fullRoots = "按 Esc 退出全屏后，再调整搜索条件或切换配方来源。";

        check(AeRecipeGraphCanvas.emptySubtitle(false, false).equals(root),
                "non-fullscreen empty subtitle changed");
        check(AeRecipeGraphCanvas.emptySubtitle(false, true).equals(roots),
                "non-fullscreen all-roots subtitle changed");

        String fullscreen = AeRecipeGraphCanvas.emptySubtitle(true, false);
        check(fullscreen.equals(fullRoot), "fullscreen empty subtitle " + fullscreen);
        check(fullscreen.contains("Esc"), "fullscreen subtitle does not mention Esc");
        check(!fullscreen.contains("从上方"), "fullscreen subtitle still points at the root selector");

        String fullscreenRoots = AeRecipeGraphCanvas.emptySubtitle(true, true);
        check(fullscreenRoots.equals(fullRoots), "fullscreen all-roots subtitle " + fullscreenRoots);
        check(fullscreenRoots.contains("Esc"), "fullscreen all-roots subtitle does not mention Esc");
        check(!fullscreenRoots.contains("从上方"), "fullscreen all-roots subtitle points above");

        String en = "src/main/resources/assets/kubejs_hand_copy/lang/en_us.json";
        String zh = "src/main/resources/assets/kubejs_hand_copy/lang/zh_cn.json";
        check(GraphLabelFitRegression.lang(en, root).equals(
                "Choose a root recipe above, or search for an item."), "English non-fullscreen subtitle changed");
        check(GraphLabelFitRegression.lang(zh, root).equals(root), "Chinese non-fullscreen subtitle changed");
        check(GraphLabelFitRegression.lang(en, roots).equals(
                "Change the search, or switch the recipe source."), "English all-roots subtitle changed");
        check(GraphLabelFitRegression.lang(zh, roots).equals(roots), "Chinese all-roots subtitle changed");
        check(GraphLabelFitRegression.lang(en, fullRoot).equals(
                "Press Esc to leave full screen, then choose a root recipe or search for an item."),
                "English fullscreen subtitle");
        check(GraphLabelFitRegression.lang(zh, fullRoot).equals(fullRoot), "Chinese fullscreen subtitle");
        check(GraphLabelFitRegression.lang(en, fullRoots).equals(
                "Press Esc to leave full screen, then change the search or switch the recipe source."),
                "English fullscreen all-roots subtitle");
        check(GraphLabelFitRegression.lang(zh, fullRoots).equals(fullRoots), "Chinese fullscreen all-roots subtitle");
        String shown = GraphLabelFitRegression.lang(en, fullRoot).toLowerCase();
        check(shown.contains("esc") && !shown.contains("above"),
                "English fullscreen subtitle still points above " + shown);
        check(GraphLabelFitRegression.lang(en, "Esc 退出全屏").equals("Esc exits full screen"),
                "corner Esc hint changed");
    }

    private static void checkStageStatus() throws Exception {
        String enCount = EditorHintWrapRegression.lang(
                "src/main/resources/assets/kubejs_hand_copy/lang/en_us.json",
                "screen.kubejs_hand_copy.stage.count");
        String enMessage = EditorHintWrapRegression.lang(
                "src/main/resources/assets/kubejs_hand_copy/lang/en_us.json",
                "screen.kubejs_hand_copy.editor.status.draft_restored_stage");
        String zhCount = EditorHintWrapRegression.lang(
                "src/main/resources/assets/kubejs_hand_copy/lang/zh_cn.json",
                "screen.kubejs_hand_copy.stage.count");
        String zhMessage = EditorHintWrapRegression.lang(
                "src/main/resources/assets/kubejs_hand_copy/lang/zh_cn.json",
                "screen.kubejs_hand_copy.editor.status.draft_restored_stage");
        check(enCount.equals("Staged %s · %s"), "English stage count pattern changed");
        check(zhCount.equals("已暂存 %s 条 · %s"), "Chinese stage count pattern changed");
        check(enMessage.equals("Unfinished recipe draft restored"), "English draft status changed");
        check(zhMessage.equals("未完成的配方草稿已恢复"), "Chinese draft status changed");

        String en = fill(enCount, "0", enMessage);
        String zh = fill(zhCount, "0", zhMessage);
        int width = RecipeCreatorOverlay.stageCountLabelWidth(240);
        check(width == 220, "status label width at the default column");
        int phrase = EditorHintWrapRegression.measure(enMessage);
        check(phrase <= width && EditorHintWrapRegression.measure(en) > width,
                "the draft phrase should fit after a break at the middle dot, and the full line should not");

        List<String> lines = WorkshopWidgets.stageStatusLines(en, width, EditorHintWrapRegression::measure);
        check(lines.equals(List.of("Staged 0 ·", "Unfinished recipe draft restored")),
                "draft status still leaves restored alone " + lines);
        check(lines.stream().noneMatch(line -> line.strip().equals("restored")),
                "restored is its own line " + lines);
        List<String> greedy = WorkshopWidgets.wrapped(en, width, EditorHintWrapRegression::measure);
        check(greedy.stream().anyMatch(line -> line.strip().equals("restored")),
                "ordinary wrap no longer shows the old split " + greedy);

        List<String> chinese = WorkshopWidgets.stageStatusLines(zh, width, EditorHintWrapRegression::measure);
        check(chinese.equals(List.of(zh)), "Chinese status was split even though it fits " + chinese);
        check(EditorHintWrapRegression.measure(zh) <= width, "Chinese status no longer fits the default label");

        for (int stage = 180; stage <= 420; stage += 10) {
            int label = RecipeCreatorOverlay.stageCountLabelWidth(stage);
            assertStatus(en, enMessage, WorkshopWidgets.stageStatusLines(en, label, EditorHintWrapRegression::measure),
                    label, "en " + stage);
            List<String> zhLines = WorkshopWidgets.stageStatusLines(zh, label, EditorHintWrapRegression::measure);
            assertStatus(zh, zhMessage, zhLines, label, "zh " + stage);
            if (EditorHintWrapRegression.measure(zh) <= label) {
                check(zhLines.equals(List.of(zh)), "Chinese status split while it fits at " + stage + " " + zhLines);
            }
        }
    }

    private static void assertStatus(String text, String phrase, List<String> lines, int width, String why) {
        check(!lines.isEmpty(), "empty status " + why);
        for (String line : lines) {
            check(EditorHintWrapRegression.measure(line) <= width, "status line too wide " + why + " |" + line + "|");
            check(!line.isBlank(), "blank status line " + why);
        }
        int separator = text.indexOf(" · ");
        check(separator > 0, "status has no middle dot " + why);
        int headWidth = EditorHintWrapRegression.measure(text.substring(0, separator) + " ·");
        if (EditorHintWrapRegression.measure(text) > width
                && headWidth <= width
                && EditorHintWrapRegression.measure(phrase) <= width) {
            check(lines.stream().anyMatch(line -> line.contains(phrase)),
                    "status phrase split " + why + " " + lines);
            check(lines.stream().noneMatch(line -> line.strip().equals("restored")),
                    "restored is alone " + why + " " + lines);
            check(lines.getFirst().endsWith(" ·"), "break is not at the middle dot " + why + " " + lines);
        }
    }

    private static String fill(String pattern, String count, String message) {
        return pattern.replaceFirst("%s", count).replaceFirst("%s", message);
    }

    private static void checkChineseSides() throws Exception {
        String zh = "src/main/resources/assets/kubejs_hand_copy/lang/zh_cn.json";
        String en = "src/main/resources/assets/kubejs_hand_copy/lang/en_us.json";
        check(EditorHintWrapRegression.lang(zh, "screen.kubejs_hand_copy.stage.restore_editor")
                .equals("还原到编辑器；Shift+R 复制为新配方"), "restore tooltip still names the wrong side");
        check(EditorHintWrapRegression.lang(zh, "screen.kubejs_hand_copy.stage.restore_existing_unsupported")
                .equals("此配方类型暂不支持转换到编辑器；原脚本仍可复制"), "unsupported restore still says 左侧");
        check(EditorHintWrapRegression.lang(zh, "screen.kubejs_hand_copy.editor.remove.outcome")
                .equals("配方删除语句会自动加入左侧暂存区，无需填写配方 ID。"), "remove outcome still says 右侧暂存区");
        String sourcePattern = "已还原到左侧加工区；再次生成会更新这条暂存配方";
        check(GraphLabelFitRegression.lang(zh, sourcePattern).equals("已还原到编辑器；再次生成会更新这条暂存配方"),
                "restored-into-editor Chinese still names the left workshop");
        check(GraphLabelFitRegression.lang(en, sourcePattern).equals(
                "Restored into the editor. Generating again updates this staged recipe."),
                "English restored-into-editor text changed");
        String java = Files.readString(Path.of("src/main/java/cn/howxu/kubejshandcopy/RecipeCreatorOverlay.java"));
        check(java.contains("PlayerText.tr(\"" + sourcePattern + "\")"),
                "PlayerText source string changed, so its lang key would move");
        check(EditorHintWrapRegression.lang(en, "screen.kubejs_hand_copy.stage.restore_editor")
                .equals("Restore into the editor; Shift+R duplicates as a new recipe"),
                "English restore tooltip changed");
        check(EditorHintWrapRegression.lang(en, "screen.kubejs_hand_copy.editor.remove.outcome")
                .equals("The removal statement is staged automatically. You do not need to type a recipe ID."),
                "English remove outcome changed");
        check(GraphLabelFitRegression.lang(en, "编辑后保存到左侧暂存区；原脚本文件保持不变。")
                .equals("After editing, save into the staging area on the left. The original script file stays unchanged."),
                "English left staging area hint changed");
        check(EditorHintWrapRegression.lang(zh, "screen.kubejs_hand_copy.editor.remove.step2")
                .contains("右侧 JEI"), "JEI side hint was changed");
        check(java.contains("STAGE_ON_LEFT = true"), "staging column is no longer on the left");
    }
}
