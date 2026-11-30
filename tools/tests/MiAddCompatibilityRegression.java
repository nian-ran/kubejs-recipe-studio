package cn.howxu.kubejshandcopy;

import cn.howxu.mmcr.api.recipe.MachineRecipe;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

public final class MiAddCompatibilityRegression {
    private static int checks;
    private static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
    public static void main(String[] args) throws Exception {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.neoforged.fml.ModList.of(List.of(), List.of());
        try {
            var loaded = net.neoforged.fml.ModList.class.getDeclaredField("indexedMods");
            loaded.setAccessible(true); loaded.set(net.neoforged.fml.ModList.get(), java.util.Map.of());
        } catch (ReflectiveOperationException error) { throw new RuntimeException(error); }
        SharedConstants.tryDetectVersion(); Bootstrap.bootStrap();
        RegistryAccess registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var ops = registries.createSerializationContext(JsonOps.INSTANCE);
        List<HoveredIngredient> inputs = new ArrayList<>(Collections.nCopies(32, null));
        List<HoveredIngredient> outputs = new ArrayList<>(Collections.nCopies(32, null));
        ItemStack componentInput = new ItemStack(Items.IRON_INGOT, 1000);
        componentInput.set(DataComponents.CUSTOM_NAME, Component.literal("Mi Add component test"));
        inputs.set(0, HoveredIngredient.item(componentInput));
        inputs.set(15, HoveredIngredient.item(new ItemStack(Items.DIAMOND, 2)));
        inputs.set(16, HoveredIngredient.fluid(new FluidStack(Fluids.WATER, 1000)));
        inputs.set(31, HoveredIngredient.fluid(new FluidStack(Fluids.LAVA, 500)));
        outputs.set(0, HoveredIngredient.item(new ItemStack(Items.IRON_BLOCK, 1000)));
        outputs.set(15, HoveredIngredient.item(new ItemStack(Items.GOLD_INGOT, 2)));
        outputs.set(16, HoveredIngredient.fluid(new FluidStack(Fluids.WATER, 250)));
        outputs.set(31, HoveredIngredient.fluid(new FluidStack(Fluids.LAVA, 1)));
        double[] inChance = new double[32], outChance = new double[32];
        Arrays.fill(inChance, 1); Arrays.fill(outChance, 1); inChance[0]=0; outChance[0]=0.5; outChance[16]=0.75;
        String[] fields={"128","512","8"};
        int machines=0;
        for (var type : RecipeSnippetGenerator.Type.values()) {
            if (!MiAddRecipeCompatibility.supports(type)) continue;
            machines++;
            String pool=MiAddRecipeCompatibility.machineId(type);
            check(MiAddRecipeCompatibility.typeForPool(pool)==type,"pool/type round trip "+pool);
            JsonObject json=MiAddRecipeCompatibility.createJson(type,inputs,outputs,outChance,inChance,120,fields,registries);
            var nativeRecipe=MachineRecipe.CODEC.codec().parse(ops,json).getOrThrow();
            check(nativeRecipe.recipePoolId().toString().equals(pool),"native codec pool "+pool);
            var graph=RecipeDependencyModel.fromJson("test:recipe","mmcr:machine_recipe",json);
            check(graph.type().equals(pool) && graph.inputs().size()==4 && graph.outputs().size()==4,"graph separates pools and all IO "+pool);
            check(graph.inputs().stream().anyMatch(m->m.id().equals("minecraft:iron_ingot") && m.amount()==1000 && m.chance()==0),"nonconsumed catalyst "+pool);
            var draft=MiAddRecipeCompatibility.recover(json,"test:recipe",registries);
            check(draft!=null && draft.type().equals(type.name()),"draft recovery "+pool);
            List<HoveredIngredient> restoredIn=new ArrayList<>(),restoredOut=new ArrayList<>();
            for(int i=0;i<32;i++) {
                restoredIn.add(draft.inputs()[i]==null?null:draft.inputs()[i].restore(registries));
                restoredOut.add(draft.outputs()[i]==null?null:draft.outputs()[i].restore(registries));
            }
            JsonObject recovered=MiAddRecipeCompatibility.createJson(type,restoredIn,restoredOut,draft.outputChances(),draft.miInputChances(),120,draft.ieFields(),registries);
            check(json.equals(recovered),"counts/components/chances/energy round trip "+pool);
            String fragment=MiAddRecipeCompatibility.generate(type,inputs,outputs,outChance,inChance,"test:"+type.name().toLowerCase(),120,fields,registries);
            check(RecipeScriptBlocks.parse(fragment.lines().toList()).size()==1,"script block recognised "+pool);
        }
        check(machines==71,"all 71 mi add machines");
        JsonObject canonical=MiAddRecipeCompatibility.createJson(RecipeSnippetGenerator.Type.MMCR_MI_ADD_COKE_OVEN,inputs,outputs,outChance,inChance,120,fields,registries);
        var kept=new com.google.gson.JsonArray(); var canonicalOutputs=new com.google.gson.JsonArray();
        for(var raw:canonical.getAsJsonArray("requirements")) {
            var value=raw.getAsJsonObject();
            if(value.get("io").getAsString().equals("output") && !value.get("type").getAsString().equals("neoforge:energy")) {
                var output=value.deepCopy();output.remove("io");output.addProperty("type",value.get("type").getAsString().substring(10));canonicalOutputs.add(output);
            } else kept.add(value);
        }
        canonical.add("requirements",kept);canonical.add("outputs",canonicalOutputs);
        check(MachineRecipe.CODEC.codec().parse(ops,canonical).result().isPresent(),"native canonical output codec");
        check(RecipeDependencyModel.fromJson("test:canonical","mmcr:machine_recipe",canonical).outputs().size()==4,"canonical item/fluid outputs in graph");
        check(MiAddRecipeCompatibility.recover(canonical,"test:canonical",registries)!=null,"canonical output draft recovery");
        var overlay = RecipeCreatorOverlay.class;
        var selected = overlay.getDeclaredField("type"); selected.setAccessible(true);
        selected.set(null, RecipeSnippetGenerator.Type.MMCR_MI_ADD_ASSEMBLY_LINE);
        var inX=overlay.getDeclaredMethod("inputSlotX",int.class); inX.setAccessible(true);
        var inY=overlay.getDeclaredMethod("inputSlotY",int.class); inY.setAccessible(true);
        var outX=overlay.getDeclaredMethod("outputSlotX",int.class); outX.setAccessible(true);
        var outY=overlay.getDeclaredMethod("outputSlotY",int.class); outY.setAccessible(true);
        List<int[]> rectangles=new ArrayList<>();
        for(int i=0;i<32;i++) {
            rectangles.add(new int[]{(int)inX.invoke(null,i),(int)inY.invoke(null,i)});
            rectangles.add(new int[]{(int)outX.invoke(null,i),(int)outY.invoke(null,i)});
        }
        for(int a=0;a<rectangles.size();a++) for(int b=a+1;b<rectangles.size();b++) {
            int[] first=rectangles.get(a), second=rectangles.get(b);
            check(Math.abs(first[0]-second[0])>=20 || Math.abs(first[1]-second[1])>=20,
                    "all 64 item/fluid slot hitboxes are distinct "+a+"/"+b);
        }
        JsonObject advanced=MiAddRecipeCompatibility.createJson(RecipeSnippetGenerator.Type.MMCR_MI_ADD_COKE_OVEN,inputs,outputs,outChance,inChance,120,fields,registries);
        advanced.addProperty("parallelized",true);
        check(MiAddRecipeCompatibility.recover(advanced,"test:advanced",registries)==null,"advanced data stays in full JSON editor");
        System.out.println("MI_ADD_COMPATIBILITY_PASS "+machines+" machines; "+checks+" checks");
    }
}
