package cn.howxu.kubejshandcopy;

import net.minecraft.resources.ResourceLocation;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * A tag list that fits on one page must not offer a previous or next control.
 * Paging only moves the window; it does not rewrite the tag list that gets applied.
 */
public final class InputTagPagerRegression {
    static void check(boolean condition, String why) {
        if (!condition) throw new AssertionError(why);
    }

    static Object call(String name, Object... args) throws Exception {
        Class<?>[] signature = new Class<?>[args.length];
        for (int i = 0; i < args.length; i++) {
            Object value = args[i];
            if (value instanceof Integer) signature[i] = int.class;
            else if (value instanceof Boolean) signature[i] = boolean.class;
            else signature[i] = value.getClass();
        }
        Method method = RecipeCreatorOverlay.class.getDeclaredMethod(name, signature);
        method.setAccessible(true);
        return method.invoke(null, args);
    }

    static void set(String name, Object value) throws Exception {
        Field field = RecipeCreatorOverlay.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(null, value);
    }

    static Object get(String name) throws Exception {
        Field field = RecipeCreatorOverlay.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(null);
    }

    static List<ResourceLocation> tags(int count) {
        List<ResourceLocation> tags = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            ResourceLocation tag = ResourceLocation.tryParse("minecraft:pager_" + index);
            if (tag == null) throw new AssertionError("tag id");
            tags.add(tag);
        }
        return tags;
    }

    static void show(List<ResourceLocation> tags, int scroll) throws Exception {
        set("inputTagOptions", tags);
        set("inputTagScroll", scroll);
    }

    static boolean visible(boolean next) throws Exception {
        return (boolean) call("inputTagPageButtonVisible", next);
    }

    public static void main(String[] args) throws Exception {
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(),
                java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.neoforged.fml.ModList.of(java.util.List.of(), java.util.List.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();

        List<ResourceLocation> five = tags(5);
        show(five, 0);
        check("1–5/5".equals(call("inputTagPageLabel")), "single page label " + call("inputTagPageLabel"));
        check(!visible(false) && !visible(true), "1–5/5 still shows a paging button");
        call("inputTagPrevPage");
        call("inputTagNextPage");
        check((int) get("inputTagScroll") == 0, "idle paging moved a single page");
        check(get("inputTagOptions") == five, "paging replaced the tag list");

        show(tags(8), 0);
        check("1–8/8".equals(call("inputTagPageLabel")), "full page label " + call("inputTagPageLabel"));
        check(!visible(false) && !visible(true), "a full page of 8 still shows a paging button");

        List<ResourceLocation> twenty = tags(20);
        show(twenty, 0);
        check(visible(true) && !visible(false), "first page of 20 hid Next or showed Previous");
        check("1–8/20".equals(call("inputTagPageLabel")), "first page label " + call("inputTagPageLabel"));
        call("inputTagNextPage");
        check((int) get("inputTagScroll") == 8, "next did not advance a window of 8");
        check(visible(false) && visible(true), "middle page hid a usable button");
        call("inputTagNextPage");
        check((int) get("inputTagScroll") == 12, "second next landed on " + get("inputTagScroll"));
        check("13–20/20".equals(call("inputTagPageLabel")), "last page label " + call("inputTagPageLabel"));
        check(visible(false) && !visible(true), "last page still offers Next");
        call("inputTagNextPage");
        check((int) get("inputTagScroll") == 12, "Next moved past the last page");
        call("inputTagPrevPage");
        check((int) get("inputTagScroll") == 4, "previous did not move back a window");
        check(get("inputTagOptions") == twenty, "paging changed which tags can be applied");
        check(twenty.getFirst().toString().equals("minecraft:pager_0"), "tag order changed");

        System.out.println("INPUT_TAG_PAGER_PASS");
    }
}
