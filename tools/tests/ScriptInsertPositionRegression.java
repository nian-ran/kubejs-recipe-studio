package cn.howxu.kubejshandcopy;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Regression for script insertion positions. Inserting staged recipes before the closing line of an
 * existing multi-line {@code event.custom({...})} nests the new statements inside that object literal
 * and KubeJS reports "missing } after property list" on the whole file.
 */
public final class ScriptInsertPositionRegression {
    private static int checks;

    private static void check(boolean pass, String label) {
        checks++;
        if (!pass) throw new AssertionError(label);
    }

    public static void main(String[] args) throws Exception {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.neoforged.fml.ModList.of(List.of(), List.of());
        var indexed = net.neoforged.fml.ModList.class.getDeclaredField("indexedMods");
        indexed.setAccessible(true);
        indexed.set(net.neoforged.fml.ModList.get(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();

        List<String> single = List.of(
                "ServerEvents.recipes(event => {",
                "event.custom({",
                "  \"type\": \"minecraft:crafting_shaped\"",
                "})",
                "})");
        check(RecipeScriptFiles.safeInsertLine(single, 1) == 1, "before wrapper body keeps line 1");
        check(RecipeScriptFiles.safeInsertLine(single, 2) == 2, "before recipe start is valid");
        check(RecipeScriptFiles.safeInsertLine(single, 3) == 5, "inside recipe moves after block");
        check(RecipeScriptFiles.safeInsertLine(single, 4) == 5, "closing line moves after block");
        check(RecipeScriptFiles.safeInsertLine(single, 5) == 5, "wrapper close is outside the recipe");
        check(RecipeScriptFiles.safeInsertLine(single, 6) == 6, "end of file unchanged");

        List<String> twoRecipes = List.of(
                "ServerEvents.recipes(event => {",
                "event.custom({",
                "  \"type\": \"minecraft:crafting_shaped\"",
                "})",
                "event.remove({ id: 'x:y' })",
                "event.custom({",
                "  \"type\": \"minecraft:smelting\"",
                "})",
                "})");
        check(RecipeScriptFiles.safeInsertLine(twoRecipes, 5) == 5, "single-line recipe closing line is valid");
        check(RecipeScriptFiles.safeInsertLine(twoRecipes, 7) == 9, "second recipe interior moves after block");

        Path temp = Files.createTempFile("kjs-insert-position-", ".js");
        try {
            Files.writeString(temp, String.join("\n", single) + "\n", StandardCharsets.UTF_8);
            RecipeScriptFiles.Document document = RecipeScriptFiles.read(temp);
            int line = RecipeScriptFiles.safeInsertLine(document.lines(), 4);
            check(line == 5, "adjusted line for closing brace");
            RecipeScriptFiles.InsertResult result = RecipeScriptFiles.insert(document, line,
                    "event.remove({ id: 'ltxi:shaped_recipes/t1_circuit' })");
            List<String> updated = result.document().lines();
            check(updated.get(4).startsWith("event.remove("), "inserted after the recipe block: " + updated.get(4));
            check(updated.get(3).equals("})"), "recipe block still closed before insertion");
            check(updated.get(5).equals("})"), "wrapper still closes after insertion");
        } finally {
            Files.deleteIfExists(temp);
        }

        System.out.println("SCRIPT_INSERT_POSITION_PASS " + checks + " checks");
    }
}
