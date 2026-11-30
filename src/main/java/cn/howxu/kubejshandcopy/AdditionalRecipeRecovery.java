package cn.howxu.kubejshandcopy;

import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.fluids.FluidStack;
import java.util.*;

/** Restores concrete native additions only when re-encoding retains the entire recipe. */
final class AdditionalRecipeRecovery {
    private final RegistryAccess registries;
    private final HoveredIngredient[] inputs=new HoveredIngredient[81],outputs=new HoveredIngredient[32];
    private final double[] chances=new double[32];
    private final String[] fields=new String[24],chemicals=new String[7];
    private final JsonObject j;
    private final RecipeSnippetGenerator.Type type;
    private AdditionalRecipeRecovery(JsonObject j,RegistryAccess registries){
        this.j=j;this.registries=registries;
        var t=AdditionalRecipeCompatibility.typeFor(j.get("type").getAsString());
        if(t==RecipeSnippetGenerator.Type.MEK_ROTARY_TO_CHEMICAL&&j.has("fluid_output"))t=RecipeSnippetGenerator.Type.MEK_ROTARY_TO_FLUID;
        this.type=t;Arrays.fill(chances,1);AdditionalRecipeCompatibility.reset(type,fields,chemicals);
    }
    static RecipeEditorDraft recover(JsonObject j,String id,RegistryAccess registries){
        RecipeSnippetGenerator.Type type=AdditionalRecipeCompatibility.typeFor(j.get("type").getAsString());
        if(LtxRecipeCompatibility.supports(type))return LtxRecipeCompatibility.recover(j,id,registries);
        if(Ae2csRecipeCompatibility.supports(type))return Ae2csRecipeCompatibility.recover(j,id,registries);
        if(BotaniaRecipeCompatibility.supports(type))return BotaniaRecipeCompatibility.recover(j,id,registries);
        try{return new AdditionalRecipeRecovery(j,registries).read(id);}catch(RuntimeException ignored){return null;}
    }
    private RecipeEditorDraft read(String id){
        if(j.get("type").getAsString().startsWith("create:")){
            int index=0;for(var v:j.getAsJsonArray("ingredients"))in(index++,v);
            int item=0;for(var v:j.getAsJsonArray("results")){boolean fluid=v.getAsJsonObject().has("amount");int target=fluid?1:item++;out(target,v);}
            parameter(0,"keep_held_item");
        }else switch(type){
            case MEK_ACTIVATING,MEK_CENTRIFUGING -> {chem(0,"input",true);chem(4,"output",false);}
            case MEK_CHEMICAL_CONVERSION,MEK_OXIDIZING,MEK_PIGMENT_EXTRACTING -> {in(0,j.get("input"));chem(4,"output",false);}
            case MEK_EVAPORATING -> {in(0,j.get("input"));out(0,j.get("output"));}
            case MEK_NUCLEOSYNTHESIZING,MEK_PAINTING -> {in(0,j.get("item_input"));chem(0,"chemical_input",true);out(0,j.get("output"));parameter(0,"duration");parameter(1,"per_tick_usage");}
            case MEK_PIGMENT_MIXING -> {chem(0,"left_input",true);chem(2,"right_input",true);chem(4,"output",false);}
            case MEK_REACTION -> {in(0,j.get("item_input"));in(1,j.get("fluid_input"));chem(0,"chemical_input",true);out(0,j.get("item_output"));chem(4,"chemical_output",false);parameter(0,"duration");parameter(1,"energy_required");}
            case MEK_ROTARY_TO_CHEMICAL -> {in(0,j.get("fluid_input"));chem(4,"chemical_output",false);}
            case MEK_ROTARY_TO_FLUID -> {chem(0,"chemical_input",true);out(0,j.get("fluid_output"));}
            case MEK_SEPARATING -> {in(0,j.get("input"));chem(0,"left_chemical_output",false);chem(2,"right_chemical_output",false);parameter(0,"energy_multiplier");}
            case MEK_WASHING -> {in(0,j.get("fluid_input"));chem(0,"chemical_input",true);chem(4,"output",false);}
            case EXTENDED_ALLOY_SMELTER, EXTENDED_BENDING_MACHINE, EXTENDED_CANNING_MACHINE,
                    EXTENDED_COMPOSTER, EXTENDED_BREWERY, OVERDRIVE_PYROLYSE_OVEN -> readMiAddon();
            case EXTENDED_RAINBOWABLE_DYE -> { }
            case MI_FORGE_HAMMER -> {in(0,j.get("ingredient"));out(0,j.get("result"));}
            case IE_HAMMER_CRUSHING -> {in(0,j.get("input"));out(0,j.get("result"));}
            case IE_THERMOELECTRIC_SOURCE -> {in(0,j.get("singleBlock"));parameter(0,"tempKelvin");}
            case IE_WINDMILL_BIOME -> {parameter(0,"biomeTag");parameter(1,"modifier");}
            case EIDOLON_CHANT_CONVERSION -> {in(0,j.get("input"));out(0,j.get("output"));parameter(0,"min_devotion");}
            case EIDOLON_RITUAL_BRAZIER -> {
                in(0,j.get("reagent"));int i=1;for(var v:j.getAsJsonArray("pedestal_items"))in(i++,v);i=9;for(var v:j.getAsJsonArray("focus_items"))in(i++,v);parameter(0,"ritual");parameter(1,"health_requirement");
                var invariant=new ArrayList<String>();for(var v:j.getAsJsonArray("invariant_items")){JsonObject o=v.getAsJsonObject();if(o.size()!=1)throw new IllegalArgumentException("Advanced invariant ingredient");invariant.add(o.has("tag")?"#"+o.get("tag").getAsString():o.get("item").getAsString());}fields[2]=String.join(",",invariant);
            }
            case EIDOLON_CHANT,EIDOLON_COMMAND_CHANT -> {parameter(0,"id");var signs=new ArrayList<String>();for(var v:j.getAsJsonArray("signs"))signs.add(v.getAsJsonObject().get("sign").getAsString());fields[1]=String.join(",",signs);if(type==RecipeSnippetGenerator.Type.EIDOLON_COMMAND_CHANT){var commands=new ArrayList<String>();for(var v:j.getAsJsonArray("commands"))commands.add(v.getAsString());fields[2]=String.join(";",commands);parameter(3,"mana_cost");}}
            case APPLIED_QUARTZ_CUTTING -> {int i=0;for(var v:j.getAsJsonArray("ingredients"))in(i++,v);out(0,j.get("result"));}
            case APPLIED_CRAFTING_UNIT_TRANSFORM -> {in(0,j.get("upgrade_item"));out(0,j.get("upgraded_block"));}
            case APPLIED_STORAGE_CELL_UPGRADE -> {in(0,j.get("input_cell"));in(1,j.get("input_component"));out(0,j.get("result_cell"));out(1,j.get("result_component"));}
            case APPLIED_STORAGE_CELL_DISASSEMBLY -> {in(0,j.get("cell"));int i=0;for(var v:j.getAsJsonArray("cell_disassembly_items"))out(i++,v);}
            default -> throw new IllegalArgumentException("Unknown native recipe");
        }
        var request=new NativeRecipeJson.Request(type,Arrays.asList(inputs),Arrays.asList(outputs),chances,200,0,List.of(),5,1,
                chemicals,new String[12],fields,new double[32],registries);
        if(!j.equals(AdditionalRecipeCompatibility.create(request)))return null;
        RecipeEditorDraft.IngredientData[] in=new RecipeEditorDraft.IngredientData[81],out=new RecipeEditorDraft.IngredientData[32];
        for(int i=0;i<81;i++)in[i]=RecipeEditorDraft.IngredientData.capture(inputs[i],registries);
        for(int i=0;i<32;i++)out[i]=RecipeEditorDraft.IngredientData.capture(outputs[i],registries);
        return new RecipeEditorDraft(type.name(),id,in,out,chances,"200","5","1",chemicals,new String[4],new String[12],fields,0,
                new RecipeEditorDraft.AssemblyStepData[0],false,new String[0],-1,"",new double[32]);
    }
    private void readMiAddon(){
        int slot=0;
        for(JsonElement value:array("item_inputs"))in(slot++,withAmount(value,"amount","count"));
        Iterator<Integer> fluidInputSlots=AdditionalRecipeCompatibility.spec(type).fluidIn().stream().sorted().iterator();
        for(JsonElement value:array("fluid_inputs")){if(!fluidInputSlots.hasNext())throw new IllegalArgumentException("Too many MI fluid inputs");in(fluidInputSlots.next(),fluidInput(value));}
        slot=0;
        for(JsonElement value:array("item_outputs"))out(slot++,withAmount(value,"amount","count","item","id"));
        Iterator<Integer> fluidOutputSlots=AdditionalRecipeCompatibility.spec(type).fluidOut().stream().sorted().iterator();
        for(JsonElement value:array("fluid_outputs")){if(!fluidOutputSlots.hasNext())throw new IllegalArgumentException("Too many MI fluid outputs");out(fluidOutputSlots.next(),withAmount(value,"fluid","id"));}
        parameter(0,"duration");parameter(1,"eu");
    }
    private JsonArray array(String key){return j.has(key)?j.getAsJsonArray(key):new JsonArray();}
    private static JsonElement withAmount(JsonElement raw,String from,String to){
        JsonObject value=raw.getAsJsonObject().deepCopy();
        if(value.has(from)){JsonElement amount=value.remove(from);value.add(to,amount);}
        return value;
    }
    private static JsonElement fluidInput(JsonElement raw){
        JsonObject value=raw.getAsJsonObject().deepCopy();
        if(value.has("fluid"))value.add("id",value.remove("fluid"));
        return value;
    }
    private static JsonElement withAmount(JsonElement raw,String amountKey,String countKey,String itemKey,String idKey){
        JsonObject value=raw.getAsJsonObject().deepCopy();
        if(value.has(amountKey)){JsonElement amount=value.remove(amountKey);value.add(countKey,amount);}
        if(value.has(itemKey)){JsonElement item=value.remove(itemKey);value.add(idKey,item);}
        return value;
    }
    private void parameter(int index,String key){if(j.has(key))fields[index]=j.get(key).getAsString();}
    private void chem(int index,String key,boolean input){if(!j.has(key))return;JsonObject value=j.getAsJsonObject(key);chemicals[index]=input&&value.has("tag")?"#"+value.get("tag").getAsString():value.get(input?"chemical":"id").getAsString();chemicals[index+1]=value.get("amount").getAsString();}
    private void in(int index,JsonElement value){if(value!=null)inputs[index]=decode(value,AdditionalRecipeCompatibility.spec(type).fluidIn().contains(index),true);}
    private void out(int index,JsonElement value){if(value!=null){outputs[index]=decode(value,AdditionalRecipeCompatibility.spec(type).fluidOut().contains(index),false);if(value.isJsonObject()&&value.getAsJsonObject().has("chance"))chances[index]=value.getAsJsonObject().get("chance").getAsDouble();}}
    private HoveredIngredient decode(JsonElement raw,boolean fluid,boolean input){
        var ops=registries.createSerializationContext(JsonOps.INSTANCE);
        if(raw.isJsonPrimitive())return HoveredIngredient.item(new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(raw.getAsString()))));
        JsonObject value=raw.getAsJsonObject().deepCopy();
        if(fluid){if(input){if(value.has("fluid"))value.add("id",value.remove("fluid"));value.remove("type");}return HoveredIngredient.fluid(FluidStack.CODEC.parse(ops,value).getOrThrow());}
        if(!input)return HoveredIngredient.item(ItemStack.CODEC.parse(ops,value).getOrThrow());
        int count=value.has("count")?value.remove("count").getAsInt():1;
        if(!value.has("item")&&!value.has("type"))throw new IllegalArgumentException("Tags and alternatives remain in the original script");
        ItemStack[] matches=Ingredient.CODEC_NONEMPTY.parse(ops,value).getOrThrow().getItems();
        if(matches.length!=1)throw new IllegalArgumentException("Ambiguous ingredient");return HoveredIngredient.item(matches[0].copyWithCount(count));
    }
}
