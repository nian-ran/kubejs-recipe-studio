package cn.howxu.kubejshandcopy;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.fluids.FluidStack;
import net.minecraft.world.level.material.Fluids;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Clicking a slot and then Shift-clicking another must fill both.
 * The status count has to match the slots that were actually written.
 */
public final class MultiSlotFillRegression {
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

    static void clearSlots() throws Exception {
        HoveredIngredient[] inputs = (HoveredIngredient[]) get("inputs");
        HoveredIngredient[] outputs = (HoveredIngredient[]) get("outputs");
        for (int i = 0; i < inputs.length; i++) inputs[i] = null;
        for (int i = 0; i < outputs.length; i++) outputs[i] = null;
        ((Set<?>) get("multiSelectedInputs")).clear();
        ((Set<?>) get("multiSelectedOutputs")).clear();
        set("pickingInput", -1);
        set("pickingOutput", -1);
        set("status", "");
    }

    static int reportedCount(String status) {
        Matcher matcher = Pattern.compile("(\\d+)").matcher(status);
        check(matcher.find(), "status has no fill count: " + status);
        return Integer.parseInt(matcher.group(1));
    }

    static int filled(HoveredIngredient[] slots, int count) {
        int written = 0;
        for (int i = 0; i < count; i++) {
            if (slots[i] != null) written++;
        }
        return written;
    }

    public static void main(String[] args) throws Exception {
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(),
                java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.neoforged.fml.ModList.of(java.util.List.of(), java.util.List.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();

        set("type", RecipeSnippetGenerator.Type.SHAPED);
        clearSlots();
        set("pickingInput", 0);
        call("toggleMultiSlotSelection", false, 1);
        @SuppressWarnings("unchecked")
        Set<Integer> selected = (Set<Integer>) get("multiSelectedInputs");
        check(selected.contains(0) && selected.contains(1), "shift did not keep the first input: " + selected);
        check((int) get("pickingInput") == -1, "picking input was not cleared after shift");
        ItemStack oak = new ItemStack(Items.OAK_PLANKS);
        call("applyMultiSlotIngredient", Optional.of(oak), Optional.empty());
        HoveredIngredient[] inputs = (HoveredIngredient[]) get("inputs");
        check(inputs[0] != null && inputs[0].itemStack().is(Items.OAK_PLANKS), "input 0 was not filled");
        check(inputs[1] != null && inputs[1].itemStack().is(Items.OAK_PLANKS), "input 1 was not filled");
        check(inputs[0].itemStack().getCount() == 1 && inputs[1].itemStack().getCount() == 1, "input count was not 1");
        int written = filled(inputs, 9);
        check(written == 2, "wrote " + written + " input slots, expected 2");
        String status = (String) get("status");
        check(reportedCount(status) == written, "status " + status + " does not match " + written + " written slots");
        for (int i = 2; i < 9; i++) check(inputs[i] == null, "unexpected input " + i);
        check(filled((HoveredIngredient[]) get("outputs"), 1) == 0, "shaped output was filled");

        clearSlots();
        set("pickingOutput", 0);
        call("toggleMultiSlotSelection", true, 0);
        call("applyMultiSlotIngredient", Optional.of(oak), Optional.empty());
        HoveredIngredient[] outputs = (HoveredIngredient[]) get("outputs");
        check(outputs[0] != null && outputs[0].itemStack().is(Items.OAK_PLANKS), "shift on the picked output dropped it");
        check(filled(outputs, 1) == 1, "output fill count");
        check(reportedCount((String) get("status")) == 1, "output status " + get("status"));

        set("type", RecipeSnippetGenerator.Type.CREATE_MIXING);
        clearSlots();
        set("pickingOutput", 0);
        call("toggleMultiSlotSelection", true, 1);
        call("applyMultiSlotIngredient", Optional.of(oak), Optional.empty());
        outputs = (HoveredIngredient[]) get("outputs");
        check(outputs[0] != null && outputs[1] != null, "output shift dropped the first slot");
        check(filled(outputs, 6) == 2, "mixing outputs written " + filled(outputs, 6));
        check(reportedCount((String) get("status")) == 2, "mixing output status " + get("status"));
        check(filled((HoveredIngredient[]) get("inputs"), 11) == 0, "mixing inputs were filled");

        clearSlots();
        set("pickingInput", 0);
        call("toggleMultiSlotSelection", false, 9);
        check((int) get("pickingInput") == 0, "item/fluid conflict cleared the original pick");
        check(((Set<?>) get("multiSelectedInputs")).isEmpty(), "conflict still selected a slot");
        String conflict = (String) get("status");
        check(conflict.contains("物品") && conflict.contains("流体"), "conflict status missing: " + conflict);
        check(filled((HoveredIngredient[]) get("inputs"), 11) == 0, "conflict filled a slot");

        clearSlots();
        set("pickingInput", 9);
        call("toggleMultiSlotSelection", false, 10);
        FluidStack water = new FluidStack(Fluids.WATER, 1000);
        call("applyMultiSlotIngredient", Optional.empty(), Optional.of(water));
        inputs = (HoveredIngredient[]) get("inputs");
        check(inputs[9] != null && inputs[9].isFluid() && inputs[9].fluidStack().getFluid() == Fluids.WATER,
                "fluid input 9 missing");
        check(inputs[10] != null && inputs[10].isFluid(), "fluid input 10 missing");
        check(filled(inputs, 11) == 2, "fluid fill wrote " + filled(inputs, 11));
        check(reportedCount((String) get("status")) == 2, "fluid status " + get("status"));

        System.out.println("MULTI_SLOT_FILL_PASS");
    }
}
