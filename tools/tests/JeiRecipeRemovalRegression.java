package cn.howxu.kubejshandcopy;

import mezz.jei.api.gui.IRecipeLayoutDrawable;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;

import java.lang.reflect.Proxy;
import java.util.List;

/**
 * Regression for JEI recipe-ID extraction used by "从 JEI 删除配方" on JEI 19.64, which has no
 * {@code IRecipeLayoutDrawable#getSourceRecipeIds}. The recipe object is a {@link RecipeHolder}, so the
 * removal flow must read {@code id()} instead of relying on JEI's newer source-ID accessor.
 */
public final class JeiRecipeRemovalRegression {
    private static int checks;

    private static void check(boolean pass, String label) {
        checks++;
        if (!pass) throw new AssertionError(label);
    }

    private static Object defaultValue(Class<?> type) {
        if (!type.isPrimitive()) return null;
        if (type == boolean.class) return false;
        if (type == char.class) return (char) 0;
        if (type == byte.class) return (byte) 0;
        if (type == short.class) return (short) 0;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == float.class) return 0F;
        if (type == double.class) return 0D;
        return null;
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, java.util.function.BiFunction<Object, java.lang.reflect.Method, Object> handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            if (method.getName().equals("toString")) return type.getSimpleName() + "Proxy";
            if (method.getName().equals("hashCode")) return System.identityHashCode(proxy);
            if (method.getName().equals("equals")) return proxy == args[0];
            Object result = handler.apply(proxy, method);
            return result != null ? result : defaultValue(method.getReturnType());
        });
    }

    @SuppressWarnings("unchecked")
    private static List<ResourceLocation> idsFor(IRecipeLayoutDrawable<?> layout) throws Exception {
        var method = RecipeCreatorOverlay.class.getDeclaredMethod("recipeSourceIds", IRecipeLayoutDrawable.class);
        method.setAccessible(true);
        return (List<ResourceLocation>) method.invoke(null, layout);
    }

    public static void main(String[] args) throws Exception {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.neoforged.fml.ModList.of(List.of(), List.of());
        var indexed = net.neoforged.fml.ModList.class.getDeclaredField("indexedMods");
        indexed.setAccessible(true);
        indexed.set(net.neoforged.fml.ModList.get(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();

        ResourceLocation recipeId = ResourceLocation.parse("ltxi:test_recipe");
        Recipe<RecipeInput> recipe = proxy(Recipe.class, (proxy, method) -> null);
        RecipeHolder<Recipe<RecipeInput>> holder = new RecipeHolder<>(recipeId, recipe);
        IRecipeLayoutDrawable<RecipeHolder<Recipe<RecipeInput>>> holderLayout =
                proxy(IRecipeLayoutDrawable.class, (proxy, method) ->
                        method.getName().equals("getRecipe") ? holder : null);
        List<ResourceLocation> holderIds = idsFor(holderLayout);
        check(holderIds.size() == 1 && holderIds.get(0).equals(recipeId),
                "RecipeHolder.id() is used on JEI versions without source IDs: " + holderIds);

        ResourceLocation legacyId = ResourceLocation.parse("kubejs_hand_copy:legacy");
        Object legacyRecipe = new Object() {
            @SuppressWarnings("unused")
            public ResourceLocation getId() {
                return legacyId;
            }
        };
        IRecipeLayoutDrawable<Object> legacyLayout =
                proxy(IRecipeLayoutDrawable.class, (proxy, method) ->
                        method.getName().equals("getRecipe") ? legacyRecipe : null);
        List<ResourceLocation> legacyIds = idsFor(legacyLayout);
        check(legacyIds.size() == 1 && legacyIds.get(0).equals(legacyId), "getId fallback: " + legacyIds);

        IRecipeLayoutDrawable<Object> emptyLayout =
                proxy(IRecipeLayoutDrawable.class, (proxy, method) -> null);
        check(idsFor(emptyLayout).isEmpty(), "null recipe yields no IDs");

        System.out.println("JEI_RECIPE_REMOVAL_PASS " + checks + " checks");
    }
}
