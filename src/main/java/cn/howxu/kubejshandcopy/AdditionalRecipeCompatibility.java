package cn.howxu.kubejshandcopy;

import com.google.gson.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import java.util.*;
import static cn.howxu.kubejshandcopy.NativeRecipeJson.*;

/** Audited additions to the native recipe catalog; contains no optional mod class references. */
final class AdditionalRecipeCompatibility {
    record Parameter(String label,int index,boolean numeric,String initial) { }
    record Chemical(String label,int id,int amount) { }
    record Spec(String id,String title,String translation,int inputs,int outputs,Set<Integer> fluidIn,Set<Integer> fluidOut,
                List<Chemical> chemicals,List<Parameter> parameters) { }
    private static final Map<RecipeSnippetGenerator.Type,Spec> TYPES=new EnumMap<>(RecipeSnippetGenerator.Type.class);
    private static final Set<Integer> NONE=Set.of();
    static {
        add("CREATE_DEPLOYING","create:deploying","使用","create.recipe.deploying",2,1,NONE,NONE,List.of(),List.of(p("保留工具（true/false）",0,false,"false")));
        add("CREATE_FILLING","create:filling","注液","create.recipe.spout_filling",2,1,Set.of(1),NONE,List.of(),List.of());
        add("CREATE_EMPTYING","create:emptying","排液","create.recipe.drain_emptying",1,2,NONE,Set.of(1),List.of(),List.of());
        add("CREATE_HAUNTING","create:haunting","缠魂","create.recipe.fan_haunting",1,12,NONE,NONE,List.of(),List.of());
        add("CREATE_SANDPAPER_POLISHING","create:sandpaper_polishing","砂纸打磨","create.recipe.sandpaper_polishing",1,1,NONE,NONE,List.of(),List.of());
        add("CREATE_ITEM_APPLICATION","create:item_application","手动物品使用","create.recipe.item_application",2,1,NONE,NONE,List.of(),List.of(p("保留工具（true/false）",0,false,"false")));
        chemical("MEK_ACTIVATING","activating","太阳能中子活化器","solar_neutron_activator",0,0,NONE,NONE,List.of(c("输入化学品",0),c("输出化学品",4)),List.of());
        chemical("MEK_CENTRIFUGING","centrifuging","同位素离心机","isotopic_centrifuge",0,0,NONE,NONE,List.of(c("输入化学品",0),c("输出化学品",4)),List.of());
        chemical("MEK_CHEMICAL_CONVERSION","chemical_conversion","化学品转化","",1,0,NONE,NONE,List.of(c("输出化学品",4)),List.of());
        chemical("MEK_EVAPORATING","evaporating","热力蒸馏","thermal_evaporation_controller",1,1,Set.of(0),Set.of(0),List.of(),List.of());
        chemical("MEK_NUCLEOSYNTHESIZING","nucleosynthesizing","反质子核合成器","antiprotonic_nucleosynthesizer",1,1,NONE,NONE,List.of(c("输入化学品",0)),List.of(p("加工时间（刻）",0,true,"500"),p("每刻消耗（true/false）",1,false,"false")));
        chemical("MEK_OXIDIZING","oxidizing","化学氧化机","chemical_oxidizer",1,0,NONE,NONE,List.of(c("输出化学品",4)),List.of());
        chemical("MEK_PAINTING","painting","喷涂机","painting_machine",1,1,NONE,NONE,List.of(c("输入颜料",0)),List.of(p("每刻消耗（true/false）",1,false,"false")));
        chemical("MEK_PIGMENT_EXTRACTING","pigment_extracting","颜料提取机","pigment_extractor",1,0,NONE,NONE,List.of(c("输出颜料",4)),List.of());
        chemical("MEK_PIGMENT_MIXING","pigment_mixing","颜料混合机","pigment_mixer",0,0,NONE,NONE,List.of(c("左侧颜料",0),c("右侧颜料",2),c("输出颜料",4)),List.of());
        chemical("MEK_REACTION","reaction","加压反应室","pressurized_reaction_chamber",2,1,Set.of(1),NONE,List.of(c("输入化学品",0),c("输出化学品（可选）",4)),List.of(p("加工时间（刻）",0,true,"100"),p("额外能量（J）",1,true,"0")));
        chemical("MEK_ROTARY_TO_CHEMICAL","rotary","回旋式气液转换机","rotary_condensentrator",1,0,Set.of(0),NONE,List.of(c("输出化学品",4)),List.of());
        chemical("MEK_ROTARY_TO_FLUID","rotary","回旋式气液转换机","rotary_condensentrator",0,1,NONE,Set.of(0),List.of(c("输入化学品",0)),List.of());
        chemical("MEK_SEPARATING","separating","电解分离器","electrolytic_separator",1,0,Set.of(0),NONE,List.of(c("左侧化学品产物",0),c("右侧化学品产物",2)),List.of(p("能耗倍率",0,true,"1")));
        chemical("MEK_WASHING","washing","化学清洗机","chemical_washer",1,0,Set.of(0),NONE,List.of(c("输入化学品",0),c("输出化学品",4)),List.of());
        add("MI_FORGE_HAMMER","modern_industrialization:forge_hammer","锻锤","block.modern_industrialization.forge_hammer",1,1,NONE,NONE,List.of(),List.of());
        add("EXTENDED_ALLOY_SMELTER","extended_industrialization:alloy_smelter","合金熔炉","rei_categories.extended_industrialization.steel_alloy_smelter",2,1,NONE,NONE,List.of(),miFields(200,4));
        add("EXTENDED_BENDING_MACHINE","extended_industrialization:bending_machine","卷板机","rei_categories.extended_industrialization.bronze_bending_machine",1,1,NONE,NONE,List.of(),miFields(50,2));
        add("EXTENDED_CANNING_MACHINE","extended_industrialization:canning_machine","罐装机","rei_categories.extended_industrialization.steel_canning_machine",3,3,Set.of(2),Set.of(2),List.of(),miFields(100,2));
        add("EXTENDED_COMPOSTER","extended_industrialization:composter","堆肥器","rei_categories.extended_industrialization.bronze_composter",3,3,Set.of(2),Set.of(2),List.of(),miFields(100,4));
        add("EXTENDED_BREWERY","extended_industrialization:brewery","酿造厂","rei_categories.extended_industrialization.steel_brewery",3,1,Set.of(2),NONE,List.of(),miFields(100,4));
        add("EXTENDED_RAINBOWABLE_DYE","extended_industrialization:crafting_special_rainbowable_dye","彩虹可染物品染色（特殊配方）","",0,0,NONE,NONE,List.of(),List.of());
        add("OVERDRIVE_PYROLYSE_OVEN","industrialization_overdrive:pyrolyse_oven","热解炉","rei_categories.industrialization_overdrive.pyrolyse_oven",1,2,NONE,Set.of(1),List.of(),miFields(160,8));
        add("IE_HAMMER_CRUSHING","immersiveengineering:hammer_crushing","工程师锤粉碎","",1,1,NONE,NONE,List.of(),List.of());
        add("IE_THERMOELECTRIC_SOURCE","immersiveengineering:thermoelectric_source","热电源","",1,0,NONE,NONE,List.of(),List.of(p("温度（K）",0,true,"300")));
        add("IE_WINDMILL_BIOME","immersiveengineering:windmill_biome","风车群系倍率","",0,0,NONE,NONE,List.of(),List.of(p("生物群系标签",0,false,"minecraft:is_ocean"),p("风力倍率",1,true,"1.15")));
        add("EIDOLON_CHANT_CONVERSION","eidolon_repraised:chant_conversion","祷言转化","",1,1,NONE,NONE,List.of(),List.of(p("最低虔诚度",0,true,"0")));
        add("EIDOLON_RITUAL_BRAZIER","eidolon_repraised:ritual_brazier","火盆（已有仪式）","",17,0,NONE,NONE,List.of(),List.of(p("仪式 ID",0,false,"eidolon_repraised:absorption"),p("生命值要求",1,true,"0"),p("不消耗物品 ID（逗号分隔）",2,false,"")));
        add("EIDOLON_CHANT","eidolon_repraised:chant","祷言定义","",0,0,NONE,NONE,List.of(),List.of(p("祷言 ID",0,false,"kubejs:custom_chant"),p("符号 ID（逗号分隔）",1,false,"eidolon_repraised:wicked")));
        add("EIDOLON_COMMAND_CHANT","eidolon_repraised:command_chant","命令祷言","",0,0,NONE,NONE,List.of(),List.of(p("祷言 ID",0,false,"kubejs:custom_command_chant"),p("符号 ID（逗号分隔）",1,false,"eidolon_repraised:wicked"),p("命令（换条用分号）",2,false,"say hello"),p("魔力消耗",3,true,"0")));
        add("APPLIED_QUARTZ_CUTTING","ae2:quartz_cutting","石英切割","",2,1,NONE,NONE,List.of(),List.of());
        add("APPLIED_CRAFTING_UNIT_TRANSFORM","ae2:crafting_unit_transform","合成单元升级","",1,1,NONE,NONE,List.of(),List.of());
        add("APPLIED_STORAGE_CELL_UPGRADE","ae2:storage_cell_upgrade","存储元件升级","",2,2,NONE,NONE,List.of(),List.of());
        add("APPLIED_STORAGE_CELL_DISASSEMBLY","ae2:storage_cell_disassembly","存储元件拆解","",1,9,NONE,NONE,List.of(),List.of());
        // LTX Industries: every serializer shares the LimaCore recipe shape; fabricating is separate.
        for (var entry : LtxRecipeCompatibility.types().entrySet()) {
            var limits = entry.getValue();
            List<Parameter> parameters = limits.fabricating()
                    ? List.of(p("所需能量（FE）", 0, true, "1000000"), p("分组（可留空）", 1, false, ""))
                    : List.of(p("加工时间（刻）", 0, true, Integer.toString(limits.defaultTime())),
                    p("配方模式（可留空）", 1, false, ""));
            TYPES.put(entry.getKey(), new Spec("ltxi:" + limits.path(), limits.title(),
                    "recipe_type.ltxi." + limits.path(), limits.inputSlots(), limits.outputSlots(),
                    limits.fluidInSlots(), limits.fluidOutSlots(), List.of(), parameters));
        }
        // AE2 Crystal Science: sized machine recipes plus two category-only special recipes.
        for (var entry : Ae2csRecipeCompatibility.types().entrySet()) {
            var info = entry.getValue();
            TYPES.put(entry.getKey(), new Spec("ae2cs:" + info.path(), info.title(), info.titleKey(),
                    info.inputSlots(), info.outputSlots(), NONE, NONE, List.of(),
                    Ae2csRecipeCompatibility.parameters(entry.getKey())));
        }
        // Botania Revived: item machines, block-conversion flowers and two special trades.
        for (var entry : BotaniaRecipeCompatibility.types().entrySet()) {
            var info = entry.getValue();
            TYPES.put(entry.getKey(), new Spec("botania:" + info.path(), info.title(), info.titleKey(),
                    info.inputSlots(), info.outputSlots(), NONE, NONE, List.of(),
                    BotaniaRecipeCompatibility.parameters(entry.getKey())));
        }
    }
    private static Parameter p(String l,int i,boolean n,String d){return new Parameter(l,i,n,d);}
    private static List<Parameter> miFields(int duration,int eu){return List.of(p("加工时间（刻）",0,true,Integer.toString(duration)),p("能耗（EU/t）",1,true,Integer.toString(eu)));}
    private static Chemical c(String l,int i){return new Chemical(l,i,i+1);}
    private static void add(String t,String id,String title,String key,int in,int out,Set<Integer> fi,Set<Integer> fo,List<Chemical> cs,List<Parameter> ps){TYPES.put(RecipeSnippetGenerator.Type.valueOf(t),new Spec(id,title,key,in,out,fi,fo,cs,ps));}
    private static void chemical(String t,String id,String title,String block,int in,int out,Set<Integer> fi,Set<Integer> fo,List<Chemical> cs,List<Parameter> ps){add(t,"mekanism:"+id,title,block.isEmpty()?"":"block.mekanism."+block,in,out,fi,fo,cs,ps);}
    static boolean supports(RecipeSnippetGenerator.Type t){return TYPES.containsKey(t);}
    static Spec spec(RecipeSnippetGenerator.Type t){return TYPES.get(t);}
    static String modId(RecipeSnippetGenerator.Type t){return spec(t).id().split(":")[0];}
    static String label(RecipeSnippetGenerator.Type t){if(BotaniaRecipeCompatibility.supports(t))return BotaniaRecipeCompatibility.label(t);Spec s=spec(t);String fallback=PlayerText.tr(s.title);String title=s.translation.isEmpty()?fallback:Component.translatableWithFallback(s.translation,fallback).getString();if(t.name().startsWith("MEK_ROTARY_"))return title+PlayerText.tr(t.name().endsWith("FLUID")?"：冷凝":"：气化");return title;}
    /** One editor type, or null when the id is unknown or shared by more than one form. */
    static RecipeSnippetGenerator.Type typeFor(String id) {
        List<RecipeSnippetGenerator.Type> found = typesFor(id);
        return found.size() == 1 ? found.get(0) : null;
    }

    /**
     * Resolves an editor type from recipe JSON. {@code mekanism:rotary} is shared by gasifying and
     * condensing, so the id alone is not enough; the JSON fields choose the form, and an ambiguous
     * document stays unresolved.
     */
    static RecipeSnippetGenerator.Type typeFor(String id, JsonObject json) {
        List<RecipeSnippetGenerator.Type> found = typesFor(id);
        if (found.size() == 1) return found.get(0);
        if (found.isEmpty() || json == null || !"mekanism:rotary".equals(id)) return null;
        boolean condensing = json.has("fluid_output") || json.has("chemical_input");
        boolean gasifying = json.has("fluid_input") || json.has("chemical_output");
        if (condensing == gasifying) return null;
        return condensing ? RecipeSnippetGenerator.Type.MEK_ROTARY_TO_FLUID
                : RecipeSnippetGenerator.Type.MEK_ROTARY_TO_CHEMICAL;
    }

    private static List<RecipeSnippetGenerator.Type> typesFor(String id) {
        if (id == null || id.isEmpty()) return List.of();
        List<RecipeSnippetGenerator.Type> found = new ArrayList<>();
        for (var entry : TYPES.entrySet()) if (entry.getValue().id.equals(id)) found.add(entry.getKey());
        return found;
    }
    static List<Parameter> parameters(RecipeSnippetGenerator.Type t){return spec(t).parameters;}
    static List<Chemical> chemicals(RecipeSnippetGenerator.Type t){return spec(t).chemicals;}
    static void reset(RecipeSnippetGenerator.Type t,String[] fields,String[] chemicals){Arrays.fill(fields,"");Arrays.fill(chemicals,"");for(Parameter p:parameters(t))fields[p.index]=p.initial;for(Chemical c:chemicals(t))chemicals[c.amount]="1";}
    static int fieldTop(RecipeSnippetGenerator.Type t){return LtxRecipeCompatibility.supports(t) ? 236 : t==RecipeSnippetGenerator.Type.EIDOLON_RITUAL_BRAZIER?284:chemicals(t).isEmpty()?208:188+chemicals(t).size()*25+18;}
    static int hintTop(RecipeSnippetGenerator.Type t){return Math.max(220,fieldTop(t)+(parameters(t).size()+1)/2*44+14);}
    static int minimumHeight(RecipeSnippetGenerator.Type t){return Math.max(370,hintTop(t)+100);}
    static JsonObject create(Request r) {
        if (LtxRecipeCompatibility.supports(r.type())) return LtxRecipeCompatibility.create(r);
        if (Ae2csRecipeCompatibility.supports(r.type())) return Ae2csRecipeCompatibility.create(r);
        if (BotaniaRecipeCompatibility.supports(r.type())) return BotaniaRecipeCompatibility.create(r);
        Spec s=spec(r.type());validateSlots(r,s);JsonObject j=obj("type",s.id);
        if(s.id.startsWith("create:"))createProcessing(r,j);
        else if(s.id.startsWith("mekanism:"))mekanism(r,j);
        else switch(r.type()) {
            case EXTENDED_ALLOY_SMELTER, EXTENDED_BENDING_MACHINE, EXTENDED_CANNING_MACHINE,
                    EXTENDED_COMPOSTER, EXTENDED_BREWERY, OVERDRIVE_PYROLYSE_OVEN -> miAddonProcessing(r,j);
            case EXTENDED_RAINBOWABLE_DYE -> j.addProperty("category","misc");
            case MI_FORGE_HAMMER -> {j.add("ingredient",r.ing(r.input(0)));j.add("result",r.item(r.output(0)));}
            case IE_HAMMER_CRUSHING -> {j.add("input",r.ing(r.input(0)));j.add("result",r.item(r.output(0)));}
            case IE_THERMOELECTRIC_SOURCE -> {j.addProperty("singleBlock",blockId(r.input(0)));j.addProperty("tempKelvin",integer(r,0,0));}
            case IE_WINDMILL_BIOME -> {j.addProperty("biomeTag",id(r.field(0).replaceFirst("^#","")));j.addProperty("modifier",decimal(r,1,0));}
            case EIDOLON_CHANT_CONVERSION -> {j.add("input",r.ing(r.input(0)));j.add("output",r.item(r.output(0)));j.addProperty("min_devotion",decimal(r,0,0));}
            case EIDOLON_RITUAL_BRAZIER -> {
                j.add("reagent",r.ing(r.input(0)));j.add("pedestal_items",r.items(r.in(),1,9,"plain"));j.add("focus_items",r.items(r.in(),9,17,"plain"));j.addProperty("ritual",id(r.field(0)));j.addProperty("health_requirement",decimal(r,1,0));
                JsonArray invariant=new JsonArray();for(String v:r.field(2).split("[,;\\s]+"))if(!v.isBlank())invariant.add(obj(v.startsWith("#")?"tag":"item",id(v.replaceFirst("^#",""))));j.add("invariant_items",invariant);
            }
            case EIDOLON_CHANT,EIDOLON_COMMAND_CHANT -> {
                j.addProperty("id",id(r.field(0)));JsonArray signs=new JsonArray();for(String v:r.field(1).split("[,;\\s]+"))if(!v.isBlank())signs.add(obj("sign",id(v)));if(signs.isEmpty())throw new IllegalArgumentException(PlayerText.tr("至少填写一个祷言符号。"));j.add("signs",signs);
                if(r.type()==RecipeSnippetGenerator.Type.EIDOLON_COMMAND_CHANT){JsonArray commands=new JsonArray();for(String v:r.field(2).split("[;\\r\\n]+"))if(!v.isBlank())commands.add(v.trim());if(commands.isEmpty())throw new IllegalArgumentException(PlayerText.tr("至少填写一条命令。"));j.add("commands",commands);j.addProperty("mana_cost",integer(r,3,0));}
            }
            case APPLIED_QUARTZ_CUTTING -> {j.add("ingredients",array(r.ing(r.input(0)),r.ing(r.input(1))));j.add("result",r.item(r.output(0)));}
            case APPLIED_CRAFTING_UNIT_TRANSFORM -> {j.addProperty("upgrade_item",itemId(r.input(0)));j.addProperty("upgraded_block",blockId(r.output(0)));}
            case APPLIED_STORAGE_CELL_UPGRADE -> {j.addProperty("input_cell",itemId(r.input(0)));j.addProperty("input_component",itemId(r.input(1)));j.addProperty("result_cell",itemId(r.output(0)));j.addProperty("result_component",itemId(r.output(1)));}
            case APPLIED_STORAGE_CELL_DISASSEMBLY -> {j.addProperty("cell",itemId(r.input(0)));j.add("cell_disassembly_items",r.items(r.out(),0,9,"output"));}
            default -> throw new IllegalArgumentException("Unknown additional recipe");
        }
        return j;
    }
    private static void miAddonProcessing(Request r,JsonObject j){
        Spec s=spec(r.type());
        JsonArray itemInputs=new JsonArray(),fluidInputs=new JsonArray(),itemOutputs=new JsonArray(),fluidOutputs=new JsonArray();
        for(int i=0;i<s.inputs();i++){
            HoveredIngredient value=r.input(i);if(value==null)continue;
            if(s.fluidIn().contains(i))fluidInputs.add(miFluidInput(r,value));
            else itemInputs.add(miItemInput(r,value));
        }
        for(int i=0;i<s.outputs();i++){
            HoveredIngredient value=r.output(i);if(value==null)continue;
            if(s.fluidOut().contains(i))fluidOutputs.add(miFluidOutput(r,value));
            else itemOutputs.add(miItemOutput(r,value));
        }
        switch(r.type()){
            case EXTENDED_ALLOY_SMELTER -> {if(itemInputs.size()<2)throw new IllegalArgumentException(PlayerText.tr("合金熔炉需要两个物品输入。"));require(itemOutputs,"合金熔炉需要物品输出。");}
            case EXTENDED_BENDING_MACHINE -> {require(itemInputs,"卷板机需要物品输入。");require(itemOutputs,"卷板机需要物品输出。");}
            case EXTENDED_CANNING_MACHINE -> {require(itemInputs,"罐装机需要物品输入。");if(itemOutputs.isEmpty()&&fluidOutputs.isEmpty())throw new IllegalArgumentException(PlayerText.tr("罐装机需要至少一种产物。"));}
            case EXTENDED_COMPOSTER -> {require(itemInputs,"堆肥器需要物品输入。");if(itemOutputs.isEmpty()&&fluidOutputs.isEmpty())throw new IllegalArgumentException(PlayerText.tr("堆肥器需要至少一种产物。"));}
            case EXTENDED_BREWERY -> {if(itemInputs.size()<2)throw new IllegalArgumentException(PlayerText.tr("酿造厂需要两个物品输入。"));require(fluidInputs,"酿造厂需要流体输入。");require(itemOutputs,"酿造厂需要物品输出。");}
            case OVERDRIVE_PYROLYSE_OVEN -> {require(itemInputs,"热解炉需要物品输入。");require(itemOutputs,"热解炉需要物品输出。");require(fluidOutputs,"热解炉需要流体输出。");}
            default -> throw new IllegalArgumentException("Unknown MI addon recipe");
        }
        j.addProperty("duration",integer(r,0,1));j.addProperty("eu",integer(r,1,1));
        addIfNotEmpty(j,"item_inputs",itemInputs);addIfNotEmpty(j,"fluid_inputs",fluidInputs);
        addIfNotEmpty(j,"item_outputs",itemOutputs);addIfNotEmpty(j,"fluid_outputs",fluidOutputs);
    }
    private static JsonObject miItemInput(Request r,HoveredIngredient value){
        JsonElement encoded=r.ing(value);if(!encoded.isJsonObject())throw new IllegalArgumentException(PlayerText.tr("此输入不能转换为 MI 物品配方。"));
        JsonObject result=encoded.getAsJsonObject().deepCopy();result.addProperty("amount",value.itemStack().getCount());return result;
    }
    private static JsonObject miItemOutput(Request r,HoveredIngredient value){
        JsonObject encoded=r.item(value);JsonObject result=obj("item",encoded.get("id"),"amount",value.itemStack().getCount());
        if(encoded.has("components"))result.add("components",encoded.get("components").deepCopy());return result;
    }
    private static JsonObject miFluidInput(Request r,HoveredIngredient value){
        JsonObject encoded=r.fluid(value);JsonObject result=obj("fluid",fluidId(value),"amount",value.fluidStack().getAmount());
        if(encoded.has("components"))result.add("components",encoded.get("components").deepCopy());return result;
    }
    private static JsonObject miFluidOutput(Request r,HoveredIngredient value){
        JsonObject encoded=r.fluid(value);JsonObject result=obj("fluid",fluidId(value),"amount",value.fluidStack().getAmount());
        if(encoded.has("components"))result.add("components",encoded.get("components").deepCopy());return result;
    }
    private static String fluidId(HoveredIngredient value){return net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(value.fluidStack().getFluid()).toString();}
    private static void require(JsonArray values,String message){if(values.isEmpty())throw new IllegalArgumentException(PlayerText.tr(message));}
    private static void addIfNotEmpty(JsonObject target,String key,JsonArray values){if(!values.isEmpty())target.add(key,values);}
    private static void createProcessing(Request r,JsonObject j){
        JsonArray inputs=new JsonArray(),outputs=new JsonArray();for(var v:r.in())if(v!=null){if(v.isFluid())inputs.add(createFluid(r,v));else {if(v.itemStack().getCount()!=1)throw new IllegalArgumentException(PlayerText.tr("此 Create 配方每个输入格只能消耗一个物品。"));inputs.add(r.ing(v));}}
        for(int i=0;i<r.out().size();i++){var v=r.output(i);if(v==null)continue;JsonObject out=v.isFluid()?r.fluid(v):r.item(v);if(!v.isFluid()&&chance(r.chances(),i)!=1)out.addProperty("chance",chance(r.chances(),i));outputs.add(out);}
        j.add("ingredients",inputs);j.add("results",outputs);if(r.type()==RecipeSnippetGenerator.Type.CREATE_DEPLOYING||r.type()==RecipeSnippetGenerator.Type.CREATE_ITEM_APPLICATION)j.addProperty("keep_held_item",bool(r,0));
    }
    private static void mekanism(Request r,JsonObject j) {
        switch(r.type()) {
            case MEK_ACTIVATING,MEK_CENTRIFUGING -> {j.add("input",chem(r,0,true));j.add("output",chem(r,4,false));}
            case MEK_CHEMICAL_CONVERSION,MEK_OXIDIZING,MEK_PIGMENT_EXTRACTING -> {j.add("input",r.sized(r.input(0),"mek"));j.add("output",chem(r,4,false));}
            case MEK_EVAPORATING -> {j.add("input",r.fluidIn(r.input(0)));j.add("output",r.fluid(r.output(0)));}
            case MEK_NUCLEOSYNTHESIZING,MEK_PAINTING -> {j.add("item_input",r.sized(r.input(0),"mek"));j.add("chemical_input",chem(r,0,true));j.add("output",r.item(r.output(0)));j.addProperty("per_tick_usage",bool(r,1));if(r.type()==RecipeSnippetGenerator.Type.MEK_NUCLEOSYNTHESIZING)j.addProperty("duration",integer(r,0,1));}
            case MEK_PIGMENT_MIXING -> {j.add("left_input",chem(r,0,true));j.add("right_input",chem(r,2,true));j.add("output",chem(r,4,false));}
            case MEK_REACTION -> {j.add("item_input",r.sized(r.input(0),"mek"));j.add("fluid_input",r.fluidIn(r.input(1)));j.add("chemical_input",chem(r,0,true));j.addProperty("duration",integer(r,0,1));j.addProperty("energy_required",integer(r,1,0));if(r.output(0)!=null)j.add("item_output",r.item(r.output(0)));if(!text(r.mek(),4).isBlank())j.add("chemical_output",chem(r,4,false));if(!j.has("item_output")&&!j.has("chemical_output"))throw new IllegalArgumentException(PlayerText.tr("至少填写一种产物。"));}
            case MEK_ROTARY_TO_CHEMICAL -> {j.add("fluid_input",r.fluidIn(r.input(0)));j.add("chemical_output",chem(r,4,false));}
            case MEK_ROTARY_TO_FLUID -> {j.add("chemical_input",chem(r,0,true));j.add("fluid_output",r.fluid(r.output(0)));}
            case MEK_SEPARATING -> {j.add("input",r.fluidIn(r.input(0)));j.add("left_chemical_output",chem(r,0,false));j.add("right_chemical_output",chem(r,2,false));j.addProperty("energy_multiplier",integer(r,0,1));}
            case MEK_WASHING -> {j.add("fluid_input",r.fluidIn(r.input(0)));j.add("chemical_input",chem(r,0,true));j.add("output",chem(r,4,false));}
            default -> throw new IllegalArgumentException("Unknown Mekanism recipe");
        }
    }
    private static void validateSlots(Request r,Spec s){
        for(boolean out:new boolean[]{false,true}){
            var values=out?r.out():r.in();int count=0;
            for(int i=0;i<values.size();i++){var v=values.get(i);if(v==null)continue;if(i>=(out?s.outputs:s.inputs)||v.isFluid()!=(out?s.fluidOut:s.fluidIn).contains(i))throw new IllegalArgumentException(PlayerText.tr("物品/流体槽位不匹配。"));if(out){double p=chance(r.chances(),i);if(!Double.isFinite(p)||p<=0||p>1)throw new IllegalArgumentException(PlayerText.tr("产出概率必须大于 0% 且不超过 100%。"));if(p!=1&&(!s.id.startsWith("create:")||v.isFluid()))throw new IllegalArgumentException(PlayerText.tr("此配方不支持概率产物。"));}count++;}
            if(!out&&s.inputs>0){if(s.inputs<=2&&count<s.inputs)throw new IllegalArgumentException(PlayerText.tr("请填全输入槽。"));if(r.type()==RecipeSnippetGenerator.Type.EIDOLON_RITUAL_BRAZIER&&r.input(0)==null)throw new IllegalArgumentException(PlayerText.tr("请选择仪式试剂。"));}
            if(out&&s.outputs>0&&count==0&&r.type()!=RecipeSnippetGenerator.Type.MEK_REACTION)throw new IllegalArgumentException(PlayerText.tr("至少选择一个产物。"));
        }
        if(r.type()==RecipeSnippetGenerator.Type.APPLIED_STORAGE_CELL_UPGRADE&&(r.output(0)==null||r.output(1)==null))throw new IllegalArgumentException(PlayerText.tr("请填全两个返回物品。"));
        if(r.type()==RecipeSnippetGenerator.Type.CREATE_EMPTYING&&r.output(1)==null)throw new IllegalArgumentException(PlayerText.tr("排液配方需要选择流体产物。"));
        if(r.type()==RecipeSnippetGenerator.Type.CREATE_ITEM_APPLICATION){blockId(r.input(0));blockId(r.output(0));}
    }
    private static JsonObject chem(Request r,int index,boolean in){String raw=text(r.mek(),index);long amount;try{amount=Long.parseLong(text(r.mek(),index+1));}catch(Exception e){throw new IllegalArgumentException(PlayerText.tr("化学品数量需要为正整数。"));}if(amount<1)throw new IllegalArgumentException(PlayerText.tr("化学品数量需要为正整数。"));boolean tag=in&&raw.startsWith("#");return obj(in?(tag?"tag":"chemical"):"id",id(tag?raw.substring(1):raw),"amount",amount);}
    private static String itemId(HoveredIngredient v){if(v==null||v.isFluid()||!v.itemStack().getComponentsPatch().isEmpty())throw new IllegalArgumentException(PlayerText.tr("此参数需要不带组件条件的物品类型。"));return NativeSpecialRecipes.resourceId(v);}
    private static String id(String value){if(ResourceLocation.tryParse(value)==null)throw new IllegalArgumentException(PlayerText.tr("注册 ID 格式无效：%s", value));return value;}
    private static long integer(Request r,int i,long min){try{long v=Long.parseLong(r.field(i));if(v>=min)return v;}catch(Exception ignored){}throw new IllegalArgumentException(PlayerText.tr("数值必须为不小于 %s 的整数。", min));}
    private static double decimal(Request r,int i,double min){try{double v=Double.parseDouble(r.field(i));if(Double.isFinite(v)&&v>=min)return v;}catch(Exception ignored){}throw new IllegalArgumentException(PlayerText.tr("数值格式无效。"));}
    private static boolean bool(Request r,int i){String v=r.field(i);if(v.isEmpty())return false;if(!v.equals("true")&&!v.equals("false"))throw new IllegalArgumentException(PlayerText.tr("开关参数请填写 true 或 false。"));return Boolean.parseBoolean(v);}
}
