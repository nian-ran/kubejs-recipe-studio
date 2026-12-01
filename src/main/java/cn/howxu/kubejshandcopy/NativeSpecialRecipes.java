package cn.howxu.kubejshandcopy;

import com.google.gson.*;
import net.minecraft.core.registries.BuiltInRegistries;
import static cn.howxu.kubejshandcopy.NativeRecipeJson.*;

final class NativeSpecialRecipes {
    private NativeSpecialRecipes() { }
    static JsonObject immersive(Request r) {
        String path=suffix(r.type(),3);JsonObject j=obj("type","immersiveengineering:"+path);
        switch(r.type()) {
            case IE_ALLOY -> {j.add("result",r.item(r.output(0)));j.add("input0",r.sized(r.input(0),"ie"));j.add("input1",r.sized(r.input(1),"ie"));j.addProperty("time",integer(r,0));}
            case IE_ARC_FURNACE -> {j.add("results",r.items(r.out(),0,4,"output"));j.add("input",r.sized(r.input(0),"ie"));j.add("additives",r.items(r.in(),1,7,"ie"));j.add("secondaries",r.weighted(5,9,false));if(r.output(4)!=null)j.add("slag",r.item(r.output(4)));j.addProperty("time",integer(r,0));j.addProperty("energy",integer(r,1));}
            case IE_BLAST_FURNACE_FUEL -> {j.add("input",r.ing(r.input(0)));j.addProperty("time",integer(r,0));}
            case IE_BLAST_FURNACE -> {j.add("input",r.sized(r.input(0),"ie"));j.add("result",r.item(r.output(0)));if(r.output(1)!=null)j.add("slag",r.item(r.output(1)));j.addProperty("time",integer(r,0));}
            case IE_BLUEPRINT -> {j.addProperty("category",r.field(2));j.add("result",r.item(r.output(0)));j.add("inputs",r.items(r.in(),0,9,"ie"));}
            case IE_BOTTLING_MACHINE -> {j.add("results",r.items(r.out(),0,4,"output"));j.add("inputs",r.items(r.in(),0,4,"ie"));j.add("fluid",r.fluidIn(r.input(4)));}
            case IE_CLOCHE -> {
                j.add("results",r.weighted(0,6,false));j.add("input",r.ing(r.input(0)));j.add("soil",r.ing(r.input(1)));j.addProperty("time",integer(r,0));
                if(r.input(2)!=null)j.add("fluid",r.fluidIn(r.input(2)));
                j.add("render",render(r.field(2)));
            }
            case IE_COKE_OVEN -> {j.add("input",r.sized(r.input(0),"ie"));j.add("result",r.item(r.output(0)));j.addProperty("time",integer(r,0));j.addProperty("creosote",integer(r,1));}
            case IE_CRUSHER -> {j.add("input",r.ing(r.input(0)));j.add("result",r.item(r.output(0)));j.addProperty("energy",integer(r,0));j.add("secondaries",r.weighted(1,5,false));}
            case IE_FERMENTER,IE_SQUEEZER -> {j.add("input",r.sized(r.input(0),"ie"));j.addProperty("energy",integer(r,0));j.add("fluid",r.fluid(r.output(1)));j.add("result",r.item(r.output(0)));}
            case IE_FERTILIZER -> {j.add("input",r.ing(r.input(0)));j.addProperty("growthModifier",Double.parseDouble(r.field(0)));}
            case IE_GENERATOR_FUEL -> {j.addProperty("burnTime",integer(r,0));if(!r.field(2).isBlank())j.addProperty("fluidTag",r.field(2).replaceFirst("^#",""));else {JsonArray fluids=new JsonArray();for(var v:r.in())if(v!=null)fluids.add(BuiltInRegistries.FLUID.getKey(v.fluidStack().getFluid()).toString());j.add("fluidList",fluids);}}
            case IE_METAL_PRESS -> {j.add("input",r.sized(r.input(0),"ie"));j.add("result",r.item(r.output(0)));j.addProperty("energy",integer(r,0));j.addProperty("mold",BuiltInRegistries.ITEM.getKey(r.input(1).itemStack().getItem()).toString());}
            case IE_MINERAL_MIX -> {
                j.add("ores",r.weighted(0,6,true));j.add("spoils",r.weighted(6,12,true));j.addProperty("weight",integer(r,0));j.addProperty("fail_chance",Double.parseDouble(r.field(1)));
                JsonArray biomes=new JsonArray();for(String id:r.field(2).split("[,;\\s]+"))if(!id.isBlank())biomes.add(array(id));j.add("biome_predicates",biomes);
                if(!r.field(3).isBlank())j.addProperty("sample_background",blockExpression(r.field(3)));
            }
            case IE_MIXER -> {j.add("result",r.fluid(r.output(0)));j.add("fluid",r.fluidIn(r.input(0)));j.add("inputs",r.items(r.in(),1,7,"ie"));j.addProperty("energy",integer(r,0));}
            case IE_REFINERY -> {j.add("result",r.fluid(r.output(0)));j.add("input0",r.fluidIn(r.input(0)));if(r.input(2)!=null)j.add("input1",r.fluidIn(r.input(2)));if(r.input(1)!=null)j.add("catalyst",r.ing(r.input(1)));j.addProperty("energy",integer(r,0));}
            case IE_SAWMILL -> {j.add("input",r.ing(r.input(0)));j.add("result",r.item(r.output(0)));j.addProperty("energy",integer(r,0));if(r.output(1)!=null)j.add("stripped",r.item(r.output(1)));j.add("strippingSecondaries",r.items(r.out(),2,6,"output"));j.add("secondaryOutputs",r.items(r.out(),6,10,"output"));}
            default -> throw new IllegalArgumentException("Unknown IE type "+r.type());
        }return j;
    }
    static JsonObject render(String value) {
        if(value.isBlank())throw new IllegalArgumentException(PlayerText.tr("请填写园艺玻璃罩渲染 JSON（type 和 block）。"));
        if(value.startsWith("{"))return JsonParser.parseString(value).getAsJsonObject();
        var matcher=java.util.regex.Pattern.compile("ClocheRenderFunctionsJS\\.of(\\w+)\\((.+)\\)").matcher(value);
        if(!matcher.matches())throw new IllegalArgumentException(PlayerText.tr("渲染条件请填写 JSON，例如 {\"type\":\"immersiveengineering:crop\",\"block\":\"minecraft:wheat\"}。"));
        String kind=matcher.group(1).toLowerCase(java.util.Locale.ROOT);
        return obj("type","immersiveengineering:"+kind,"block",blockExpression(matcher.group(2)));
    }
    static String blockExpression(String value) {
        value=value.trim();if(value.startsWith("Blocks."))return "minecraft:"+value.substring(7).toLowerCase(java.util.Locale.ROOT);
        if((value.startsWith("'")&&value.endsWith("'"))||(value.startsWith("\"")&&value.endsWith("\"")))value=value.substring(1,value.length()-1);
        if(net.minecraft.resources.ResourceLocation.tryParse(value)==null)throw new IllegalArgumentException(PlayerText.tr("方块 ID 格式无效：%s", value));return value;
    }
    static JsonObject eidolon(Request r) {
        String path=suffix(r.type(),8);JsonObject j=obj("type","eidolon_repraised:"+path);
        switch(r.type()) {
            case EIDOLON_CRUCIBLE -> {
                JsonArray steps=new JsonArray();for(int i=0;i<4;i++){JsonArray items=r.items(r.in(),i*3,i*3+3,"plain");if(!items.isEmpty())steps.add(obj("items",items,"stirs",Integer.parseInt(text(r.eidolon(),8+i))));}
                j.add("steps",steps);j.add("result",r.item(r.output(0)));
            }
            case EIDOLON_ATHAME_FORAGING -> {j.add("block",r.ing(r.input(0)));j.add("output",r.item(r.output(0)));}
            case EIDOLON_WORKTABLE -> {
                j=obj("type","eidolon_repraised:worktable");JsonArray pattern=new JsonArray();JsonObject keys=new JsonObject();
                for(int row=0;row<3;row++){StringBuilder line=new StringBuilder();for(int col=0;col<3;col++){int i=row*3+col;var v=r.input(i);char c=(char)('A'+i);line.append(v==null?' ':c);if(v!=null)keys.add(""+c,r.ing(v));}pattern.add(line.toString());}
                StringBuilder reagents=new StringBuilder();for(int i=9;i<13;i++){var v=r.input(i);char c=(char)('A'+i);reagents.append(v==null?' ':c);if(v!=null)keys.add(""+c,r.ing(v));}
                j.add("pattern",pattern);j.add("reagents",array(reagents.toString()));j.add("key",keys);j.add("result",r.item(r.output(0)));
            }
            default -> {
                j.add("reagent",r.ing(r.input(0)));j.add("pedestal_items",r.items(r.in(),1,5,"plain"));j.add("focus_items",r.items(r.in(),5,9,"plain"));j.addProperty("health_requirement",Double.parseDouble(text(r.eidolon(),0)));
                switch(r.type()) {
                    case EIDOLON_RITUAL_BRAZIER_COMMAND -> {JsonArray cmds=new JsonArray();for(int i=4;i<8;i++)if(!text(r.eidolon(),i).isBlank())cmds.add(text(r.eidolon(),i));j.add("commands",cmds);}
                    case EIDOLON_RITUAL_BRAZIER_CRAFTING -> {j.add("result",r.item(r.output(0)));j.addProperty("keep_nbt_of_reagent",Boolean.parseBoolean(text(r.eidolon(),2)));}
                    case EIDOLON_RITUAL_BRAZIER_LOCATION -> {
                        j.addProperty("structure",text(r.eidolon(),3));
                        j.addProperty("id","kubejs_hand_copy:location/"+java.util.UUID.nameUUIDFromBytes(j.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
                    }
                    case EIDOLON_RITUAL_BRAZIER_SUMMONING -> {j.addProperty("output",text(r.eidolon(),3));j.addProperty("count",Integer.parseInt(text(r.eidolon(),1)));}
                    default -> throw new IllegalArgumentException("Unknown ritual");
                }
            }
        }return j;
    }
    static JsonObject pneumatic(Request r) {
        JsonObject j=obj("type","pneumaticcraft:"+suffix(r.type(),10));
        switch(r.type()) {
            case PNEUMATIC_PRESSURE_CHAMBER -> {j.add("inputs",r.items(r.in(),0,9,"pnc"));j.add("results",r.items(r.out(),0,9,"output"));j.addProperty("pressure",decimal(r,0,"2.5"));}
            case PNEUMATIC_EXPLOSION_CRAFTING -> {j.add("input",r.sized(r.input(0),"pnc"));j.add("results",r.items(r.out(),0,9,"output"));j.addProperty("loss_rate",(int)decimal(r,1,"20"));}
            case PNEUMATIC_ASSEMBLY_DRILL,PNEUMATIC_ASSEMBLY_LASER -> {j.add("input",r.sized(r.input(0),"pnc"));j.add("result",r.item(r.output(0)));j.addProperty("program",r.type()==RecipeSnippetGenerator.Type.PNEUMATIC_ASSEMBLY_DRILL?"drill":"laser");}
            case PNEUMATIC_FLUID_MIXER -> {j.add("input1",r.fluidIn(r.input(0)));j.add("input2",r.fluidIn(r.input(1)));if(r.output(0)!=null)j.add("item_output",r.item(r.output(0)));if(r.output(1)!=null)j.add("fluid_output",r.fluid(r.output(1)));j.addProperty("pressure",decimal(r,0,"2.0"));j.addProperty("time",(int)decimal(r,2,"300"));}
            case PNEUMATIC_REFINERY -> {j.add("input",r.fluidIn(r.input(0)));JsonArray fluids=new JsonArray();for(var v:r.out())if(v!=null)fluids.add(r.fluid(v));j.add("outputs",fluids);j.add("temperature",temperature(r));}
            case PNEUMATIC_THERMO_PLANT -> {JsonObject in=new JsonObject(),out=new JsonObject();if(r.input(0)!=null)in.add("fluid",r.fluidIn(r.input(0)));if(r.input(1)!=null)in.add("item",r.sized(r.input(1),"pnc"));if(r.output(0)!=null)out.add("fluid_output",r.fluid(r.output(0)));if(r.output(1)!=null)out.add("item_output",r.item(r.output(1)));j.add("inputs",in);j.add("outputs",out);JsonObject temp=temperature(r);if(!temp.isEmpty())j.add("temperature",temp);optional(j,r,0,"pressure",false);optional(j,r,6,"speed",false);optional(j,r,7,"air_use_multiplier",false);optional(j,r,8,"exothermic",true);}
            case PNEUMATIC_HEAT_FRAME_COOLING -> {j.add("input",r.input(0).isFluid()?obj("fluid",r.fluid(r.input(0))):r.ing(r.input(0)));j.add("output",r.item(r.output(0)));j.addProperty("temperature",(int)decimal(r,5,"273"));}
            case PNEUMATIC_AMADRON -> {String offer=r.field(9);if(offer.isBlank())offer="kubejs_hand_copy:amadron/"+resourceId(r.input(0)).replace(':','_')+"_to_"+resourceId(r.output(0)).replace(':','_');j.addProperty("offer_id",offer);j.add("input",obj("resource",resource(r,r.input(0))));j.add("output",obj("resource",resource(r,r.output(0))));optional(j,r,10,"level",false);optional(j,r,11,"static",true);optional(j,r,12,"villager_trade",true);optional(j,r,13,"maxStock",false);optional(j,r,14,"inStock",false);}
            case PNEUMATIC_FUEL_QUALITY -> {j.add("fluid",obj("fluid",resourceId(r.input(0))));j.addProperty("air_per_bucket",(long)decimal(r,15,"500000"));optional(j,r,16,"burn_rate",false);}
            case PNEUMATIC_HEAT_PROPERTIES -> {j.addProperty("block",blockId(r.input(0)));j.addProperty("temperature",(int)decimal(r,5,"900"));optional(j,r,17,"thermalResistance",false);optional(j,r,18,"heatCapacity",false);if(!r.field(19).isBlank())j.add("transforms",JsonParser.parseString(r.field(19)));if(!r.field(20).isBlank())j.add("predicates",JsonParser.parseString(r.field(20)));if(!r.field(21).isBlank())j.addProperty("description",r.field(21));}
            default -> throw new IllegalArgumentException("Unknown PNC type");
        }return j;
    }
    static JsonObject temperature(Request r){JsonObject j=new JsonObject();optional(j,r,3,"min",false);optional(j,r,4,"max",false);return j;}
    static JsonElement resource(Request r,HoveredIngredient v){return v.isFluid()?r.fluid(v):r.item(v);}
    static String resourceId(HoveredIngredient v){return v.isFluid()?BuiltInRegistries.FLUID.getKey(v.fluidStack().getFluid()).toString():BuiltInRegistries.ITEM.getKey(v.itemStack().getItem()).toString();}
    static void optional(JsonObject j,Request r,int index,String key,boolean bool){if(!r.field(index).isBlank())j.add(key,bool?json(Boolean.parseBoolean(r.field(index))):JsonParser.parseString(r.field(index)));}
    static int integer(Request r,int index){return Integer.parseInt(r.field(index));}
    static double decimal(Request r,int index,String fallback){return Double.parseDouble(r.field(index).isBlank()?fallback:r.field(index));}
    static JsonObject modern(Request r) {
        JsonObject j=obj("type","modern_industrialization:"+suffix(r.type(),3),"eu",integer(r,0),"duration",r.ticks());
        for(int side=0;side<2;side++)for(int kind=0;kind<2;kind++) {
            JsonArray a=new JsonArray();boolean output=side==1;
            for(int index=kind==0?0:9;index<(kind==0?9:13);index++) {
                var v=output?r.output(index):r.input(index);if(v==null)continue;
                JsonObject entry=kind==0&&!output?r.ing(v).getAsJsonObject().deepCopy():obj(kind==0?"item":"fluid",resourceId(v));
                entry.addProperty("amount",kind==0?v.itemStack().getCount():v.fluidStack().getAmount());
                if(kind==0&&output&&!v.itemStack().getComponentsPatch().isEmpty()) {
                    JsonObject stack=r.item(HoveredIngredient.item(v.itemStack().copyWithCount(1)));
                    if(stack.has("components"))entry.add("components",stack.get("components").deepCopy());
                }
                if(kind==1&&!v.fluidStack().getComponentsPatch().isEmpty())throw new IllegalArgumentException(PlayerText.tr("MI 流体配方不支持组件条件。"));
                double probability=chance(output?r.chances():r.consume(),index);if(probability!=1)entry.addProperty("probability",probability);a.add(entry);
            }
            if(!a.isEmpty())j.add((kind==0?"item_":"fluid_")+(output?"outputs":"inputs"),a);
        }
        JsonArray conditions=new JsonArray();if(!r.field(1).isBlank())conditions.add(obj("type","modern_industrialization:dimension","dimension",r.field(1)));
        if(!r.field(2).isBlank())conditions.add(obj("type","modern_industrialization:biome","biome",r.field(2)));
        if(!r.field(3).isBlank())conditions.add(obj("type","modern_industrialization:biome","tag",r.field(3).replaceFirst("^#","")));
        if(!r.field(4).isBlank())conditions.add(obj("type","modern_industrialization:adjacent_block","block",r.field(4),"position",r.field(5).isBlank()?"below":r.field(5)));
        if(!conditions.isEmpty())j.add("process_conditions",conditions);return j;
    }
}
