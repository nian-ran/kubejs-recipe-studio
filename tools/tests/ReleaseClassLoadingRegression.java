package cn.howxu.kubejshandcopy;

import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarFile;

/** Run with the release jar first on the classpath; no development output directories. */
public final class ReleaseClassLoadingRegression {
    public static void main(String[] args) throws Exception {
        int loaded = 0;
        try (JarFile jar = new JarFile(args[0])) {
            for (var entry : jar.stream().filter(value -> value.getName().endsWith(".class")).toList()) {
                String name = entry.getName().replace('/', '.').replaceFirst("\\.class$", "");
                Class.forName(name, false, ReleaseClassLoadingRegression.class.getClassLoader());
                loaded++;
            }
        }
        var definition = RecipeDependencyModel.fromMaterials("audit:recipe", "minecraft:crafting_shapeless",
                List.of(new RecipeDependencyModel.Material(RecipeDependencyModel.Kind.ITEM, "minecraft:oak_log", false, 1, 1)),
                List.of(new RecipeDependencyModel.Material(RecipeDependencyModel.Kind.ITEM, "minecraft:oak_planks", false, 4, 1)));
        if (!RecipeEditorDraftRecovery.canRecover(RecipeSnippetGenerator.Type.SHAPELESS, definition)) {
            throw new AssertionError("staging recovery path unavailable");
        }
        if (RecipeEditorDraftRecovery.canRecover(RecipeSnippetGenerator.Type.EXISTING, "unknown:recipe", null)) {
            throw new AssertionError("unknown staged recipe incorrectly recoverable");
        }
        Path actual = Path.of(RecipeEditorDraftRecovery.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        if (!actual.toAbsolutePath().equals(Path.of(args[0]).toAbsolutePath())) {
            throw new AssertionError("recovery class came from development output instead of release jar: " + actual);
        }
        System.out.println("RELEASE_CLASS_LOADING_PASS " + loaded + " classes; staging recovery available from release jar");
    }
}
