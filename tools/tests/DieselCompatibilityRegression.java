package cn.howxu.kubejshandcopy;

import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import com.simibubi.create.content.processing.recipe.ProcessingRecipeParams;
import com.jesz.createdieselgenerators.content.molds.MoldRecipeParams;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import java.util.*;

public final class DieselCompatibilityRegression {
    private static int checks;
    private static void check(boolean pass, String label) { checks++; if (!pass) throw new AssertionError(label); }
    private static List<HoveredIngredient> empty() { return new ArrayList<>(Collections.nCopies(32, null)); }
    private static Object field(Object target, String name) throws Exception {
        var f=ProcessingRecipeParams.class.getDeclaredField(name); f.setAccessible(true); return f.get(target);
    }
    public static void main(String[] args) throws Exception {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.neoforged.fml.ModList.of(List.of(), List.of());
        var loaded=net.neoforged.fml.ModList.class.getDeclaredField("indexedMods"); loaded.setAccessible(true);
        loaded.set(net.neoforged.fml.ModList.get(), Map.of());
        SharedConstants.tryDetectVersion(); Bootstrap.bootStrap();
        var registries=RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var ops=registries.createSerializationContext(JsonOps.INSTANCE);
        int types=0;
        for(var type:RecipeSnippetGenerator.Type.values()) {
            if(!DieselRecipeCompatibility.supports(type)) continue;
            types++;
            var inputs=empty(); var outputs=empty(); double[] chances=new double[32]; Arrays.fill(chances,1);
            int items=DieselRecipeCompatibility.itemInputs(type), fluids=DieselRecipeCompatibility.fluidInputs(type);
            if(items>0) inputs.set(0,HoveredIngredient.item(new ItemStack(Items.IRON_INGOT,DieselRecipeCompatibility.basin(type)?6:1)));
            for(int i=0;i<fluids;i++) inputs.set(items+i,HoveredIngredient.fluid(new FluidStack(i==0?Fluids.WATER:Fluids.LAVA,250+i*100)));
            int outItems=DieselRecipeCompatibility.itemOutputs(type), outFluids=DieselRecipeCompatibility.fluidOutputs(type);
            for(int i=0;i<outItems;i++) { outputs.set(i,HoveredIngredient.item(new ItemStack(Items.GOLD_INGOT,i+1))); chances[i]=i==0?0.25:1; }
            for(int i=0;i<outFluids;i++) outputs.set(outItems+i,HoveredIngredient.fluid(new FluidStack(i%2==0?Fluids.WATER:Fluids.LAVA,100+i*100)));
            String[] fields={"createdieselgenerators:bar"};
            JsonObject json=DieselRecipeCompatibility.createJson(type,inputs,outputs,chances,321,1,fields,registries);
            check(DieselRecipeCompatibility.editorType(json.get("type").getAsString())==type,"type round trip "+type);
            ProcessingRecipeParams params=DieselRecipeCompatibility.mold(type)
                    ? MoldRecipeParams.CODEC.codec().parse(ops,json).getOrThrow()
                    : ProcessingRecipeParams.CODEC.codec().parse(ops,json).getOrThrow();
            check(((List<?>)field(params,"ingredients")).size()==(items>0?(DieselRecipeCompatibility.basin(type)?6:1):0),"native item input counts "+type);
            check(((List<?>)field(params,"fluidIngredients")).size()==fluids,"native fluid input counts "+type);
            check(((List<?>)field(params,"results")).size()==outItems,"native item output counts "+type);
            check(((List<?>)field(params,"fluidResults")).size()==outFluids,"native fluid output counts "+type);
            if(DieselRecipeCompatibility.heat(type)) check((int)field(params,"processingDuration")==321,"native processing_time "+type);
            var draft=DieselRecipeCompatibility.recover(json,"",registries);
            check(draft!=null && draft.type().equals(type.name()),"draft recovery "+type);
            var restoredIn=empty();var restoredOut=empty();
            for(int i=0;i<32;i++) {
                if(draft.inputs()[i]!=null) restoredIn.set(i,draft.inputs()[i].restore(registries));
                if(draft.outputs()[i]!=null) restoredOut.set(i,draft.outputs()[i].restore(registries));
            }
            JsonObject roundTrip=DieselRecipeCompatibility.createJson(type,restoredIn,restoredOut,draft.outputChances(),321,1,draft.ieFields(),registries);
            check(json.equals(roundTrip),"lossless JSON recovery "+type);
            String code=RecipeSnippetGenerator.generateFragment(type,inputs,outputs,chances,"",321,1,List.of(),5,1,new String[7],new String[4],new String[12],fields,registries);
            check(code.startsWith("event.custom(") && !code.contains(".id("),"native custom and no forced id "+type);
            var graph=RecipeDependencyModel.fromJson("test:diesel",DieselRecipeCompatibility.recipeType(type),json);
            check(graph.outputs().stream().filter(m->m.kind()==RecipeDependencyModel.Kind.FLUID).count()==Math.min(2,outFluids),"graph distinct fluid outputs "+type);
            check(graph.outputs().stream().filter(m->m.kind()==RecipeDependencyModel.Kind.FLUID).mapToDouble(RecipeDependencyModel.Material::amount).sum()==100*outFluids*(outFluids+1)/2,"graph fluid amounts "+type);
            if(DieselRecipeCompatibility.mold(type)) check(graph.inputs().stream().anyMatch(m->m.id().equals("createdieselgenerators:mold")),"graph real mold item "+type);
            check(!type.isAvailable(),"optional integration hidden when mod absent "+type);
            // The same geometry methods drive drawing and click targets.
            var overlay=RecipeCreatorOverlay.class;var selected=overlay.getDeclaredField("type");selected.setAccessible(true);selected.set(null,type);
            var inCount=overlay.getDeclaredMethod("inputSlotCount");inCount.setAccessible(true);
            var outCount=overlay.getDeclaredMethod("outputSlotCount");outCount.setAccessible(true);
            check((int)inCount.invoke(null)==DieselRecipeCompatibility.slots(type,false),"UI input count "+type);
            check((int)outCount.invoke(null)==DieselRecipeCompatibility.slots(type,true),"UI output count "+type);
            var x=overlay.getDeclaredMethod("inputSlotX",int.class);x.setAccessible(true);
            var y=overlay.getDeclaredMethod("inputSlotY",int.class);y.setAccessible(true);
            Set<String> points=new HashSet<>();
            for(int i=0;i<DieselRecipeCompatibility.slots(type,false);i++)check(points.add(x.invoke(null,i)+":"+y.invoke(null,i)),"UI unique input hitbox "+type);
        }
        check(types==7,"all seven native recipe serializers");
        var in=empty();var out=empty();in.set(0,HoveredIngredient.item(new ItemStack(Items.IRON_INGOT,10)));out.set(0,HoveredIngredient.item(new ItemStack(Items.GOLD_INGOT)));
        try {DieselRecipeCompatibility.createJson(RecipeSnippetGenerator.Type.DIESEL_BASIN_FERMENTING,in,out,null,200,0,null,registries);throw new AssertionError("ten inputs accepted");}
        catch(IllegalArgumentException expected){check(expected.getMessage().contains("最多"),"total item limit");}
        System.out.println("DIESEL_COMPATIBILITY_PASS "+types+" types; "+checks+" checks");
    }
}
