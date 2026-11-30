package cn.howxu.kubejshandcopy;

import java.util.*;
import java.nio.file.*;
import com.google.gson.*;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.*;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

public class NativeRecipeJsonRegression {
    static int checks;
    static void check(boolean pass,String why){checks++;if(!pass)throw new AssertionError(why);}
    static Object invoke(String name,Object... args)throws Exception {
        Class<?>[] signature=Arrays.stream(args).map(a->a instanceof Integer?int.class:a instanceof Boolean?boolean.class:a.getClass()).toArray(Class<?>[]::new);
        var m=RecipeCreatorOverlay.class.getDeclaredMethod(name,signature);m.setAccessible(true);return m.invoke(null,args);
    }
    static Object field(String name)throws Exception {var f=RecipeCreatorOverlay.class.getDeclaredField(name);f.setAccessible(true);return f.get(null);}
    public static void main(String[] args)throws Exception {
        net.neoforged.fml.loading.LoadingModList.of(List.of(),List.of(),List.of(),List.of(),Map.of());
        net.neoforged.fml.ModList.of(List.of(),List.of());
        var mods=net.neoforged.fml.ModList.class.getDeclaredField("indexedMods");mods.setAccessible(true);
        Map<String,Object> installed=new HashMap<>();for(String id:List.of("kubejs","create","mekanism","ae2","eidolon_repraised","immersiveengineering","pneumaticcraft","modern_industrialization","lychee","ltxi","ae2cs","botania","extended_industrialization","industrialization_overdrive"))installed.put(id,new Object());
        mods.set(net.neoforged.fml.ModList.get(),installed);
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
        var registries=RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var selected=RecipeCreatorOverlay.class.getDeclaredField("type");selected.setAccessible(true);
        Path folder=Path.of("build/tmp/native-generated");Files.createDirectories(folder);
        int total=0;
        for(var type:RecipeSnippetGenerator.Type.values()) {
            if(!NativeRecipeJson.supports(type))continue;total++;selected.set(null,type);
            check(type.isAvailable(),"visible without recipe addon "+type);
            String[] parameters=new String[24];Arrays.fill(parameters,"");parameters[0]="200";parameters[1]="1000";
            if(RecipeSnippetGenerator.isImmersiveEngineering(type)){invoke("resetIeFields");parameters=((String[])field("ieFields")).clone();}
            if(RecipeSnippetGenerator.isPneumaticCraft(type)){invoke("resetPneumaticFields");parameters=((String[])field("ieFields")).clone();}
            if(RecipeSnippetGenerator.isModernIndustrialization(type)){Arrays.fill(parameters,"");parameters[0]="32";}
            var inputs=new ArrayList<HoveredIngredient>(Collections.nCopies(81,null));var outputs=new ArrayList<HoveredIngredient>(Collections.nCopies(32,null));
            int n=(int)invoke("inputSlotCount"),m=(int)invoke("outputSlotCount");
            for(int i=0;i<n;i++)inputs.set(i,(boolean)invoke("isFluidSlot",false,i)?HoveredIngredient.fluid(new FluidStack(Fluids.WATER,250)):HoveredIngredient.item(new ItemStack(Items.STONE)));
            for(int i=0;i<m;i++)outputs.set(i,(boolean)invoke("isFluidSlot",true,i)?HoveredIngredient.fluid(new FluidStack(Fluids.WATER,100)):HoveredIngredient.item(new ItemStack(Items.COBBLESTONE)));
            if(RecipeSnippetGenerator.isModernIndustrialization(type)) {
                for(int i=0;i<n;i++)if(!(boolean)invoke("isSupportedMiSlot",false,i))inputs.set(i,null);
                for(int i=0;i<m;i++)if(!(boolean)invoke("isSupportedMiSlot",true,i))outputs.set(i,null);
            }
            double[] chances=new double[32],consume=new double[32];Arrays.fill(chances,1);Arrays.fill(consume,1);
            String[] mek={"mekanism:hydrogen","1","mekanism:oxygen","2","mekanism:water_vapor","3","1000"};
            if (AdditionalRecipeCompatibility.supports(type)) {
                AdditionalRecipeCompatibility.reset(type, parameters, mek);
                for (var chem : AdditionalRecipeCompatibility.chemicals(type)) { mek[chem.id()]="mekanism:hydrogen"; mek[chem.amount()]="1"; }
            }
            String[] eidolon={"0","1","false","minecraft:zombie","say test","","","","0","0","0","0"};
            var step=new SequencedAssemblyStep();step.operation(SequencedAssemblyStep.Operation.PRESSING);
            var request=new NativeRecipeJson.Request(type,inputs,outputs,chances,200,0,List.of(step),3,32,mek,eidolon,parameters,consume,registries);
            JsonObject j=NativeRecipeJson.create(request);
            String code=NativeRecipeJson.generate(request,"");
            check(code.startsWith("event.custom("),"custom output "+type);
            check(!code.contains("event.recipes.")&&!code.contains("AE2Recipes")&&!code.contains("ClocheRenderFunctionsJS"),"no addon helper "+type);
            check(!code.contains(".id("),"ID optional "+type);
            check(j.has("type"),"serializer type "+type);
            if (type == RecipeSnippetGenerator.Type.CREATE_MECHANICAL) {
                check(j.has("accept_mirrored") && j.get("accept_mirrored").getAsBoolean(),
                        "mechanical crafting declares Create's required mirror setting");
            }
            if(AdditionalRecipeCompatibility.supports(type)) {
                var draft=AdditionalRecipeRecovery.recover(j,"",registries);
                check(draft!=null&&draft.type().equals(type.name()),"lossless native draft recovery "+type);
                var definition=RecipeDependencyModel.fromJson("audit:test",j.get("type").getAsString(),j);
                if(type==RecipeSnippetGenerator.Type.MEK_SEPARATING)check(definition.outputs().stream().allMatch(mv->mv.kind()==RecipeDependencyModel.Kind.CHEMICAL)&&!definition.outputs().isEmpty(),"electrolysis chemical outputs projected");
                if(type.name().startsWith("APPLIED_"))check(!definition.outputs().isEmpty(),"AE2 additional graph outputs "+type);
            }
            Files.writeString(folder.resolve(type.name()+".json"),new GsonBuilder().setPrettyPrinting().create().toJson(j));
            // Existing validation and the public generation entry point must route to the same native JSON.
            String generated=RecipeSnippetGenerator.generateFragment(type,inputs,outputs,chances,"",200,0,List.of(step),3,32,mek,new String[4],eidolon,parameters,consume,registries);
            check(generated.equals(code),"public generator dispatch "+type);
        }
        check(!RecipeSnippetGenerator.Type.LYCHEE_ITEM_EXPLODING.isAvailable(),"Lychee still requires its addon");
        installed.put("lycheejs",new Object());check(RecipeSnippetGenerator.Type.LYCHEE_ITEM_EXPLODING.isAvailable(),"Lychee addon requirement preserved");
        installed.remove("kubejs");for(var t:RecipeSnippetGenerator.Type.values())if(NativeRecipeJson.supports(t))check(!t.isAvailable(),"KubeJS required "+t);
        check(total==158,"all 158 converted recipe types: "+total);
        System.out.println("NATIVE_RECIPE_JSON_PASS "+total+" types; "+checks+" checks");
    }
}
