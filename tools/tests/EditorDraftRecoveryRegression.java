package cn.howxu.kubejshandcopy;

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

        System.out.println("EDITOR_DRAFT_RECOVERY_PASS " + checks + " checks");
    }
}
