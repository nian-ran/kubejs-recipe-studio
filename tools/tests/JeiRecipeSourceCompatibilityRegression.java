package cn.howxu.kubejshandcopy;

import mezz.jei.api.gui.IRecipeLayoutDrawable;
import net.minecraft.resources.ResourceLocation;
import java.lang.reflect.Proxy;
import java.util.List;

public final class JeiRecipeSourceCompatibilityRegression {
    public static final class RecipeWithId {
        public ResourceLocation getId() { return ResourceLocation.fromNamespaceAndPath("audit", "fallback"); }
    }
    public static void main(String[] args) throws Exception {
        boolean hasSources = java.util.Arrays.stream(IRecipeLayoutDrawable.class.getMethods())
                .anyMatch(method -> method.getName().equals("getSourceRecipeIds"));
        Object layout = Proxy.newProxyInstance(IRecipeLayoutDrawable.class.getClassLoader(),
                new Class<?>[]{IRecipeLayoutDrawable.class}, (proxy, method, values) -> switch (method.getName()) {
                    case "getSourceRecipeIds" -> List.of(ResourceLocation.fromNamespaceAndPath("audit", "source"));
                    case "getRecipe" -> new RecipeWithId();
                    default -> null;
                });
        var reader = RecipeCreatorOverlay.class.getDeclaredMethod("recipeSourceIds", IRecipeLayoutDrawable.class);
        reader.setAccessible(true);
        List<?> ids = (List<?>)reader.invoke(null, layout);
        String expected = hasSources ? "audit:source" : "audit:fallback";
        if (ids.size() != 1 || !ids.getFirst().toString().equals(expected)) throw new AssertionError("Unexpected recipe IDs: " + ids);
        System.out.println("JEI_SOURCE_COMPATIBILITY_PASS " + (hasSources ? "source accessor" : "legacy fallback"));
    }
}
