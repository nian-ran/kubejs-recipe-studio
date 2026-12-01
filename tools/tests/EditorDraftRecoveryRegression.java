package cn.howxu.kubejshandcopy;

import com.google.gson.JsonObject;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Restoring a staged script block used to fail when the row had no graph snapshot, and sequenced
 * assembly came back with an empty step list. Both have to round-trip through native JSON.
 */
public final class EditorDraftRecoveryRegression {
    private static int checks;

    private static void check(boolean pass, String label) {
        checks++;
        if (!pass) throw new AssertionError(label);
    }

    public static void main(String[] args) throws Exception {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.neoforged.fml.ModList.of(List.of(), List.of());
        var indexed = net.neoforged.fml.ModList.class.getDeclaredField("indexedMods");
        indexed.setAccessible(true);
        Map<String, Object> installed = new HashMap<>();
        installed.put("create", new Object());
        indexed.set(net.neoforged.fml.ModList.get(), installed);
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        RegistryAccess registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);

        String shaped = """
                event.custom({
                  "type": "minecraft:crafting_shaped",
                  "pattern": ["A"],
                  "key": {"A": {"item": "minecraft:stone"}},
                  "result": {"id": "minecraft:cobblestone", "count": 1}
                }).id('example:cobble')
                """;
        check(!RecipeEditorDraftRecovery.canRecover(RecipeSnippetGenerator.Type.EXISTING,
                "脚本文件代码块", null), "script block without JSON stays unrestorable");
        check(!RecipeEditorDraftRecovery.canRecover(RecipeSnippetGenerator.Type.EXISTING,
                "脚本文件代码块", null, "event.custom({\"type\":\"create:pressing\"})"),
                "pressing JSON without a snapshot is not offered as a full restore");
        check(RecipeEditorDraftRecovery.canRecover(RecipeSnippetGenerator.Type.EXISTING,
                "脚本文件代码块", null, shaped), "shaped script block can be restored");
        RecipeEditorDraft shapedDraft = RecipeEditorDraftRecovery.recover(
                RecipeSnippetGenerator.Type.EXISTING, "脚本文件代码块", "example:cobble", null, shaped, registries);
        check(shapedDraft != null && "SHAPED".equals(shapedDraft.type()), "shaped type comes from the JSON");
        check(shapedDraft.inputs()[0] != null && "minecraft:stone".equals(shapedDraft.inputs()[0].itemId()),
                "shaped input restored: " + (shapedDraft.inputs()[0] == null ? "null" : shapedDraft.inputs()[0].itemId()));
        check(shapedDraft.outputs()[0] != null && "minecraft:cobblestone".equals(shapedDraft.outputs()[0].itemId()),
                "shaped output restored");

        double[] chances = new double[32];
        Arrays.fill(chances, 1.0);
        double[] consume = new double[32];
        Arrays.fill(consume, 1.0);
        String[] mek = {"", "1", "", "1", "", "1", ""};
        String[] fields = new String[24];
        Arrays.fill(fields, "");
        List<HoveredIngredient> assemblyInputs = new ArrayList<>(Collections.nCopies(81, null));
        assemblyInputs.set(0, HoveredIngredient.item(new ItemStack(Items.IRON_INGOT)));
        assemblyInputs.set(1, HoveredIngredient.item(new ItemStack(Items.IRON_NUGGET)));
        List<HoveredIngredient> assemblyOutputs = new ArrayList<>(Collections.nCopies(12, null));
        assemblyOutputs.set(0, HoveredIngredient.item(new ItemStack(Items.IRON_BLOCK)));
        SequencedAssemblyStep pressing = new SequencedAssemblyStep();
        pressing.operation(SequencedAssemblyStep.Operation.PRESSING);
        SequencedAssemblyStep filling = new SequencedAssemblyStep();
        filling.operation(SequencedAssemblyStep.Operation.FILLING);
        filling.ingredient(HoveredIngredient.fluid(new FluidStack(Fluids.WATER, 250)));
        SequencedAssemblyStep deploying = new SequencedAssemblyStep();
        deploying.operation(SequencedAssemblyStep.Operation.DEPLOYING);
        deploying.ingredient(HoveredIngredient.item(new ItemStack(Items.STICK)));
        String assembly = NativeRecipeJson.generate(new NativeRecipeJson.Request(
                RecipeSnippetGenerator.Type.CREATE_SEQUENCED_ASSEMBLY, assemblyInputs, assemblyOutputs, chances,
                200, 0, List.of(pressing, filling, deploying), 4, 1, mek, new String[12], fields, consume, registries),
                "example:assembly");
        check(RecipeEditorDraftRecovery.canRecover(RecipeSnippetGenerator.Type.EXISTING,
                "脚本文件代码块", null, assembly), "sequenced assembly script block can be restored");
        RecipeEditorDraft assemblyDraft = RecipeEditorDraftRecovery.recover(
                RecipeSnippetGenerator.Type.CREATE_SEQUENCED_ASSEMBLY, "", "example:assembly", null, assembly, registries);
        check(assemblyDraft != null && "CREATE_SEQUENCED_ASSEMBLY".equals(assemblyDraft.type()), "assembly type kept");
        check("4".equals(assemblyDraft.assemblyLoops()), "loops restored: " + assemblyDraft.assemblyLoops());
        check(assemblyDraft.inputs()[0] != null && "minecraft:iron_ingot".equals(assemblyDraft.inputs()[0].itemId()),
                "assembly ingredient restored");
        check(assemblyDraft.inputs()[1] != null && "minecraft:iron_nugget".equals(assemblyDraft.inputs()[1].itemId()),
                "transitional item restored");
        check(assemblyDraft.outputs()[0] != null && "minecraft:iron_block".equals(assemblyDraft.outputs()[0].itemId()),
                "assembly result restored");
        RecipeEditorDraft.AssemblyStepData[] steps = assemblyDraft.assemblySteps();
        check(steps.length == 3, "all assembly steps restored: " + steps.length);
        check("PRESSING".equals(steps[0].operation()) && steps[0].ingredient() == null, "pressing has no extra input");
        check("FILLING".equals(steps[1].operation()) && steps[1].ingredient() != null
                && "minecraft:water".equals(steps[1].ingredient().fluidId())
                && steps[1].ingredient().fluidAmount() == 250, "filling fluid restored");
        check("DEPLOYING".equals(steps[2].operation()) && steps[2].ingredient() != null
                && "minecraft:stick".equals(steps[2].ingredient().itemId()), "deploying item restored");

        checkCreateProcessing(registries);
        checkRotaryRouting(registries);
        checkCoreCustomRecipes(registries);

        System.out.println("EDITOR_DRAFT_RECOVERY_PASS " + checks + " checks");
    }

    /** Mekanism, AE2, and Immersive Engineering event.custom documents the editor itself writes. */
    private static void checkCoreCustomRecipes(RegistryAccess registries) throws Exception {
        check(!RecipeEditorDraftRecovery.canRecover(RecipeSnippetGenerator.Type.EXISTING,
                "脚本文件代码块", null, "event.custom({\"type\":\"mekanism:crushing\"})"),
                "crushing JSON without an input stays unrestorable");
        check(!RecipeEditorDraftRecovery.canRecover(RecipeSnippetGenerator.Type.EXISTING,
                "脚本文件代码块", null, "event.custom({\"type\":\"mekanism:crushing\",\"input\":{\"item\":\"minecraft:stone\",\"count\":1},"
                        + "\"output\":{\"id\":\"minecraft:cobblestone\",\"count\":1},\"extra\":true})"),
                "crushing JSON with an unmodeled field stays unrestorable");
        check(!RecipeEditorDraftRecovery.canRecover(RecipeSnippetGenerator.Type.EXISTING,
                "脚本文件代码块", null, "event.custom({\"type\":\"ae2:inscriber\",\"mode\":\"press\"})"),
                "inscriber JSON without ingredients stays unrestorable");
        check(!RecipeEditorDraftRecovery.canRecover(RecipeSnippetGenerator.Type.EXISTING,
                "脚本文件代码块", null, "event.custom({\"type\":\"mekanism:activating\"})"),
                "incomplete activating JSON does not offer restore");
        check(!RecipeEditorDraftRecovery.canRecover(RecipeSnippetGenerator.Type.EXISTING,
                "脚本文件代码块", null,
                "event.custom({\"type\":\"createdieselgenerators:hammering\",\"ingredients\":[],\"results\":[]})"),
                "empty diesel JSON does not open a blank form");

        List<HoveredIngredient> hammerIn = new ArrayList<>(Collections.nCopies(81, null));
        List<HoveredIngredient> hammerOut = new ArrayList<>(Collections.nCopies(32, null));
        hammerIn.set(0, HoveredIngredient.item(new ItemStack(Items.IRON_INGOT)));
        hammerOut.set(0, HoveredIngredient.item(new ItemStack(Items.IRON_NUGGET)));
        double[] hammerChances = new double[32];
        Arrays.fill(hammerChances, 1);
        String[] hammerFields = new String[8];
        Arrays.fill(hammerFields, "");
        com.google.gson.JsonObject hammer = DieselRecipeCompatibility.createJson(
                RecipeSnippetGenerator.Type.DIESEL_HAMMERING, hammerIn, hammerOut, hammerChances, 200, 0,
                hammerFields, registries);
        String hammerCode = "event.custom(" + hammer + ")";
        check(RecipeEditorDraftRecovery.canRecover(RecipeSnippetGenerator.Type.EXISTING,
                "脚本文件代码块", null, hammerCode), "complete diesel hammering can be restored");
        RecipeEditorDraft hammerDraft = RecipeEditorDraftRecovery.recover(RecipeSnippetGenerator.Type.EXISTING,
                "脚本文件代码块", "example:hammer", null, hammerCode, registries);
        check(hammerDraft != null && "DIESEL_HAMMERING".equals(hammerDraft.type())
                && hammerDraft.inputs()[0] != null && "minecraft:iron_ingot".equals(hammerDraft.inputs()[0].itemId()),
                "diesel hammering input restored");

        var overlay = RecipeCreatorOverlay.class;
        var selected = overlay.getDeclaredField("type");
        selected.setAccessible(true);
        var inputCount = overlay.getDeclaredMethod("inputSlotCount");
        inputCount.setAccessible(true);
        var outputCount = overlay.getDeclaredMethod("outputSlotCount");
        outputCount.setAccessible(true);
        var fluidSlot = overlay.getDeclaredMethod("isFluidSlot", boolean.class, int.class);
        fluidSlot.setAccessible(true);
        var resetFields = overlay.getDeclaredMethod("resetIeFields");
        resetFields.setAccessible(true);
        String[] chemicals = {"mekanism:hydrogen", "1", "mekanism:oxygen", "2", "mekanism:water_vapor", "3", "1000"};
        for (RecipeSnippetGenerator.Type type : RecipeSnippetGenerator.Type.values()) {
            boolean coreMek = type.name().startsWith("MEK_") && !AdditionalRecipeCompatibility.supports(type);
            boolean coreAe2 = type.name().startsWith("APPLIED_") && !AdditionalRecipeCompatibility.supports(type);
            boolean coreIe = RecipeSnippetGenerator.isImmersiveEngineering(type)
                    && !AdditionalRecipeCompatibility.supports(type);
            if (!coreMek && !coreAe2 && !coreIe) continue;
            selected.set(null, type);
            if (coreIe) resetFields.invoke(null);
            int inputsN = (int) inputCount.invoke(null);
            int outputsN = (int) outputCount.invoke(null);
            List<HoveredIngredient> inputs = new ArrayList<>(Collections.nCopies(81, null));
            List<HoveredIngredient> outputs = new ArrayList<>(Collections.nCopies(32, null));
            for (int index = 0; index < inputsN; index++) {
                inputs.set(index, (boolean) fluidSlot.invoke(null, false, index)
                        ? HoveredIngredient.fluid(new FluidStack(Fluids.WATER, 250))
                        : HoveredIngredient.item(new ItemStack(Items.STONE, 3)));
            }
            for (int index = 0; index < outputsN; index++) {
                outputs.set(index, (boolean) fluidSlot.invoke(null, true, index)
                        ? HoveredIngredient.fluid(new FluidStack(Fluids.LAVA, 100))
                        : HoveredIngredient.item(new ItemStack(Items.COBBLESTONE, 2)));
            }
            double[] chances = new double[32];
            Arrays.fill(chances, 1);
            chances[1] = 0.4;
            String[] fields = new String[24];
            Arrays.fill(fields, "");
            if (coreIe) {
                var ieFields = overlay.getDeclaredField("ieFields");
                ieFields.setAccessible(true);
                fields = ((String[]) ieFields.get(null)).clone();
            }
            var request = new NativeRecipeJson.Request(type, inputs, outputs, chances, 200, 0, List.of(), 5, 32,
                    chemicals.clone(), new String[12], fields, chances, registries);
            com.google.gson.JsonObject original = NativeRecipeJson.create(request);
            String code = NativeRecipeJson.generate(request, "example:" + type.name().toLowerCase(Locale.ROOT));
            check(RecipeEditorDraftRecovery.canRecover(RecipeSnippetGenerator.Type.EXISTING,
                    "脚本文件代码块", null, code), type + " custom JSON can be restored");
            RecipeEditorDraft draft = RecipeEditorDraftRecovery.recover(RecipeSnippetGenerator.Type.EXISTING,
                    "脚本文件代码块", "example:" + type.name().toLowerCase(Locale.ROOT), null, code, registries);
            check(draft != null && type.name().equals(draft.type()), type + " editor type");
            List<HoveredIngredient> restoredIn = new ArrayList<>(Collections.nCopies(81, null));
            List<HoveredIngredient> restoredOut = new ArrayList<>(Collections.nCopies(32, null));
            for (int index = 0; index < draft.inputs().length && index < restoredIn.size(); index++) {
                if (draft.inputs()[index] != null) restoredIn.set(index, draft.inputs()[index].restore(registries));
            }
            for (int index = 0; index < draft.outputs().length && index < restoredOut.size(); index++) {
                if (draft.outputs()[index] != null) restoredOut.set(index, draft.outputs()[index].restore(registries));
            }
            double[] restoredChances = new double[32];
            Arrays.fill(restoredChances, 1);
            System.arraycopy(draft.outputChances(), 0, restoredChances, 0,
                    Math.min(draft.outputChances().length, restoredChances.length));
            com.google.gson.JsonObject again = NativeRecipeJson.create(new NativeRecipeJson.Request(type, restoredIn,
                    restoredOut, restoredChances, 200, 0, List.of(), 5,
                    type == RecipeSnippetGenerator.Type.APPLIED_MATTER_CANNON
                            ? Double.parseDouble(draft.matterCannonWeight()) : 32,
                    draft.mekFields(), new String[12], draft.ieFields(), chances, registries));
            check(original.equals(again), type + " JSON round trip\n" + original + "\n" + again);
            if (type == RecipeSnippetGenerator.Type.MEK_CRUSHING) {
                check(draft.inputs()[0] != null && draft.inputs()[0].itemCount() == 3, "crushing input count");
                check(draft.outputs()[0] != null && draft.outputs()[0].itemCount() == 2, "crushing output count");
            }
            if (type == RecipeSnippetGenerator.Type.MEK_SAWING) {
                check(Math.abs(draft.outputChances()[1] - 0.4) < 0.0001, "sawing secondary chance");
            }
            if (type == RecipeSnippetGenerator.Type.MEK_ENERGY_CONVERSION) {
                check("1000".equals(draft.mekFields()[6]), "energy output joules: " + Arrays.toString(draft.mekFields()));
            }
            if (type == RecipeSnippetGenerator.Type.MEK_METALLURGIC_INFUSING) {
                check("mekanism:hydrogen".equals(draft.mekFields()[0]), "infusion type restored");
            }
            if (type == RecipeSnippetGenerator.Type.APPLIED_ENTROPY_HEAT) {
                check(draft.inputs()[0] != null && "minecraft:stone".equals(draft.inputs()[0].itemId()),
                        "entropy block input");
            }
            if (type == RecipeSnippetGenerator.Type.IE_MIXER) {
                check(draft.inputs()[0] != null && draft.inputs()[0].fluidAmount() == 250, "mixer fluid amount");
            }
        }
    }

    private static void checkCreateProcessing(RegistryAccess registries) {
        check(!RecipeEditorDraftRecovery.canRecover(RecipeSnippetGenerator.Type.EXISTING,
                "脚本文件代码块", null, "event.custom({\"type\":\"create:pressing\"})"),
                "pressing JSON without ingredients is not a full restore");
        check(!RecipeEditorDraftRecovery.canRecover(RecipeSnippetGenerator.Type.EXISTING,
                "脚本文件代码块", null, "event.recipes.create.pressing('minecraft:iron_nugget', 'minecraft:iron_ingot')"),
                "builder-style pressing without JSON stays unrestorable");
        String extra = "event.custom({\"type\":\"create:pressing\",\"ingredients\":[{\"item\":\"minecraft:stone\"}],"
                + "\"results\":[{\"id\":\"minecraft:cobblestone\",\"count\":1}],\"processing_time\":20})";
        check(!RecipeEditorDraftRecovery.canRecover(RecipeSnippetGenerator.Type.EXISTING,
                "脚本文件代码块", null, extra),
                "pressing JSON with an unmodeled field stays unrestorable");

        roundTripProcessing(registries, RecipeSnippetGenerator.Type.CREATE_PRESSING, 0, false, false, 0.5);
        roundTripProcessing(registries, RecipeSnippetGenerator.Type.CREATE_CRUSHING, 0, false, false, 0.25);
        roundTripProcessing(registries, RecipeSnippetGenerator.Type.CREATE_CUTTING, 0, false, false, 1);
        roundTripProcessing(registries, RecipeSnippetGenerator.Type.CREATE_MILLING, 0, false, false, 1);
        roundTripProcessing(registries, RecipeSnippetGenerator.Type.CREATE_SPLASHING, 0, false, false, 1);
        roundTripProcessing(registries, RecipeSnippetGenerator.Type.CREATE_MIXING, 2, true, true, 1);
        roundTripProcessing(registries, RecipeSnippetGenerator.Type.CREATE_COMPACTING, 1, true, false, 0.75);
        roundTripProcessing(registries, RecipeSnippetGenerator.Type.CREATE_BASIN, 0, true, true, 1);
    }

    private static void roundTripProcessing(RegistryAccess registries, RecipeSnippetGenerator.Type type,
                                            int heat, boolean basin, boolean fluidOutput, double chance) {
        double[] chances = new double[32];
        Arrays.fill(chances, 1.0);
        chances[0] = chance;
        double[] consume = new double[32];
        Arrays.fill(consume, 1.0);
        List<HoveredIngredient> inputs = new ArrayList<>(Collections.nCopies(81, null));
        List<HoveredIngredient> outputs = new ArrayList<>(Collections.nCopies(12, null));
        inputs.set(0, HoveredIngredient.item(new ItemStack(Items.COBBLESTONE, basin ? 2 : 1)));
        if (basin) inputs.set(9, HoveredIngredient.fluid(new FluidStack(Fluids.WATER, 250)));
        outputs.set(0, HoveredIngredient.item(new ItemStack(Items.GRAVEL)));
        if (type == RecipeSnippetGenerator.Type.CREATE_PRESSING || type == RecipeSnippetGenerator.Type.CREATE_CRUSHING) {
            outputs.set(1, HoveredIngredient.item(new ItemStack(Items.FLINT)));
        }
        if (fluidOutput) outputs.set(4, HoveredIngredient.fluid(new FluidStack(Fluids.LAVA, 100)));
        String[] mek = {"", "1", "", "1", "", "1", ""};
        String[] fields = new String[24];
        Arrays.fill(fields, "");
        var request = new NativeRecipeJson.Request(type, inputs, outputs, chances, 200, heat, List.of(), 5, 1,
                mek, new String[12], fields, consume, registries);
        JsonObject original = NativeRecipeJson.create(request);
        String code = NativeRecipeJson.generate(request, "example:" + type.name().toLowerCase(java.util.Locale.ROOT));
        check(RecipeEditorDraftRecovery.canRecover(RecipeSnippetGenerator.Type.EXISTING,
                "脚本文件代码块", null, code), type + " script JSON can be restored");
        RecipeEditorDraft draft = RecipeEditorDraftRecovery.recover(RecipeSnippetGenerator.Type.EXISTING,
                "脚本文件代码块", "example:" + type.name().toLowerCase(java.util.Locale.ROOT), null, code, registries);
        check(draft != null && type.name().equals(draft.type()), type + " editor type");
        check(draft.heatLevel() == heat, type + " heat restored: " + (draft == null ? "null" : draft.heatLevel()));
        check(draft.inputs()[0] != null && "minecraft:cobblestone".equals(draft.inputs()[0].itemId())
                && draft.inputs()[0].itemCount() == (basin ? 2 : 1), type + " item input count");
        if (basin) {
            check(draft.inputs()[9] != null && "minecraft:water".equals(draft.inputs()[9].fluidId())
                    && draft.inputs()[9].fluidAmount() == 250, type + " fluid input");
        }
        check(draft.outputs()[0] != null && "minecraft:gravel".equals(draft.outputs()[0].itemId()), type + " item output");
        check(Math.abs(draft.outputChances()[0] - chance) < 0.0001, type + " output chance");
        if (type == RecipeSnippetGenerator.Type.CREATE_PRESSING || type == RecipeSnippetGenerator.Type.CREATE_CRUSHING) {
            check(draft.outputs()[1] != null && "minecraft:flint".equals(draft.outputs()[1].itemId()),
                    type + " second output");
        }
        if (fluidOutput) {
            check(draft.outputs()[4] != null && "minecraft:lava".equals(draft.outputs()[4].fluidId())
                    && draft.outputs()[4].fluidAmount() == 100, type + " fluid output");
        }
        List<HoveredIngredient> restoredIn = new ArrayList<>(Collections.nCopies(81, null));
        List<HoveredIngredient> restoredOut = new ArrayList<>(Collections.nCopies(12, null));
        for (int index = 0; index < draft.inputs().length; index++) {
            if (draft.inputs()[index] != null) restoredIn.set(index, draft.inputs()[index].restore(registries));
        }
        for (int index = 0; index < draft.outputs().length; index++) {
            if (draft.outputs()[index] != null) restoredOut.set(index, draft.outputs()[index].restore(registries));
        }
        double[] restoredChances = new double[32];
        Arrays.fill(restoredChances, 1.0);
        System.arraycopy(draft.outputChances(), 0, restoredChances, 0,
                Math.min(draft.outputChances().length, restoredChances.length));
        JsonObject again = NativeRecipeJson.create(new NativeRecipeJson.Request(type, restoredIn, restoredOut,
                restoredChances, 200, draft.heatLevel(), List.of(), 5, 1, mek, new String[12], fields, consume,
                registries));
        check(original.equals(again), type + " JSON round trip\n" + original + "\n" + again);
    }

    private static void checkRotaryRouting(RegistryAccess registries) {
        check(AdditionalRecipeCompatibility.typeFor("mekanism:rotary") == null,
                "rotary id alone must not pick an editor");
        check(AdditionalRecipeCompatibility.typeFor("create:deploying")
                == RecipeSnippetGenerator.Type.CREATE_DEPLOYING, "unique ids still resolve");
        JsonObject empty = new JsonObject();
        empty.addProperty("type", "mekanism:rotary");
        check(AdditionalRecipeCompatibility.typeFor("mekanism:rotary", empty) == null,
                "rotary JSON without a direction stays unresolved");
        var definition = new RecipeDependencyModel.Definition("example:rotary", "mekanism:rotary",
                List.of(), List.of(), "");
        check(!RecipeEditorDraftRecovery.canRecover(RecipeSnippetGenerator.Type.EXISTING,
                "mekanism:rotary", definition),
                "rotary type string without JSON is not offered as a restore");

        String chemical = rotaryScript(registries, RecipeSnippetGenerator.Type.MEK_ROTARY_TO_CHEMICAL);
        String fluid = rotaryScript(registries, RecipeSnippetGenerator.Type.MEK_ROTARY_TO_FLUID);
        check(RecipeEditorDraftRecovery.canRecover(RecipeSnippetGenerator.Type.EXISTING,
                "脚本文件代码块", null, chemical), "gasifying rotary JSON can be restored");
        check(RecipeEditorDraftRecovery.canRecover(RecipeSnippetGenerator.Type.EXISTING,
                "脚本文件代码块", null, fluid), "condensing rotary JSON can be restored");
        RecipeEditorDraft gas = RecipeEditorDraftRecovery.recover(RecipeSnippetGenerator.Type.EXISTING,
                "脚本文件代码块", "example:gas", null, chemical, registries);
        RecipeEditorDraft condensing = RecipeEditorDraftRecovery.recover(RecipeSnippetGenerator.Type.EXISTING,
                "脚本文件代码块", "example:condense", null, fluid, registries);
        check(gas != null && "MEK_ROTARY_TO_CHEMICAL".equals(gas.type()), "gasifying form opened");
        check(condensing != null && "MEK_ROTARY_TO_FLUID".equals(condensing.type()), "condensing form opened");
        check(gas.inputs()[0] != null && "minecraft:water".equals(gas.inputs()[0].fluidId()),
                "gasifying fluid input");
        check("mekanism:oxygen".equals(gas.mekFields()[4]), "gasifying chemical output: " + Arrays.toString(gas.mekFields()));
        check("mekanism:hydrogen".equals(condensing.mekFields()[0]), "condensing chemical input");
        check(condensing.outputs()[0] != null && "minecraft:lava".equals(condensing.outputs()[0].fluidId()),
                "condensing fluid output");
    }

    private static String rotaryScript(RegistryAccess registries, RecipeSnippetGenerator.Type type) {
        List<HoveredIngredient> inputs = new ArrayList<>(Collections.nCopies(81, null));
        List<HoveredIngredient> outputs = new ArrayList<>(Collections.nCopies(12, null));
        String[] chemicals = new String[7];
        Arrays.fill(chemicals, "");
        String[] fields = new String[24];
        Arrays.fill(fields, "");
        AdditionalRecipeCompatibility.reset(type, fields, chemicals);
        if (type == RecipeSnippetGenerator.Type.MEK_ROTARY_TO_CHEMICAL) {
            inputs.set(0, HoveredIngredient.fluid(new FluidStack(Fluids.WATER, 1000)));
            chemicals[4] = "mekanism:oxygen";
            chemicals[5] = "5";
        } else {
            outputs.set(0, HoveredIngredient.fluid(new FluidStack(Fluids.LAVA, 500)));
            chemicals[0] = "mekanism:hydrogen";
            chemicals[1] = "5";
        }
        double[] chances = new double[32];
        Arrays.fill(chances, 1.0);
        return NativeRecipeJson.generate(new NativeRecipeJson.Request(type, inputs, outputs, chances, 200, 0,
                List.of(), 5, 1, chemicals, new String[12], fields, chances, registries), "example:rotary");
    }
}
