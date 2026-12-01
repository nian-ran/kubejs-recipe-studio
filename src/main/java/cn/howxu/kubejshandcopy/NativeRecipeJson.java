package cn.howxu.kubejshandcopy;

import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import java.util.*;

/** Native recipe data only; optional KubeJS recipe addons are never called by generated scripts. */
public final class NativeRecipeJson {
    private NativeRecipeJson() { }
    public record Request(RecipeSnippetGenerator.Type type, List<HoveredIngredient> in, List<HoveredIngredient> out,
                          double[] chances, int ticks, int heat, List<SequencedAssemblyStep> steps, int loops,
                          double weight, String[] mek, String[] eidolon, String[] fields, double[] consume,
                          RegistryAccess registries) {
        HoveredIngredient input(int n) { return n < in.size() ? in.get(n) : null; }
        HoveredIngredient output(int n) { return n < out.size() ? out.get(n) : null; }
        String field(int n) { return text(fields,n); }
        JsonObject item(HoveredIngredient v) {
            if (v.isTag()) throw new IllegalArgumentException(PlayerText.tr("配方产物必须是具体物品，不能使用物品标签。"));
            return ItemStack.CODEC.encodeStart(registries.createSerializationContext(JsonOps.INSTANCE),v.itemStack()).getOrThrow().getAsJsonObject();
        }
        JsonObject fluid(HoveredIngredient v) { return FluidStack.CODEC.encodeStart(registries.createSerializationContext(JsonOps.INSTANCE),v.fluidStack()).getOrThrow().getAsJsonObject(); }
        JsonElement ing(HoveredIngredient v) {
            if (v.isTag()) return obj("tag", v.itemTag());
            Ingredient i = v.itemStack().getComponentsPatch().isEmpty() ? Ingredient.of(v.itemStack()) : DataComponentIngredient.of(false,v.itemStack());
            return Ingredient.CODEC_NONEMPTY.encodeStart(registries.createSerializationContext(JsonOps.INSTANCE),i).getOrThrow();
        }
        JsonObject sized(HoveredIngredient v, String format) {
            JsonObject j;
            if(format.equals("ie")) j=obj("basePredicate",ing(v),"count",v.itemStack().getCount());
            else if(format.equals("mek")) {j=ing(v).getAsJsonObject().deepCopy();j.addProperty("count",v.itemStack().getCount());}
            else {j=ing(v).getAsJsonObject().deepCopy();j.addProperty("count",v.itemStack().getCount());}
            return j;
        }
        JsonObject fluidIn(HoveredIngredient v) {
            if(!v.fluidStack().getComponentsPatch().isEmpty()) throw new IllegalArgumentException(PlayerText.tr("此机器的流体输入不支持组件条件。"));
            return obj("fluid",BuiltInRegistries.FLUID.getKey(v.fluidStack().getFluid()).toString(),"amount",v.fluidStack().getAmount());
        }
        JsonArray items(List<HoveredIngredient> values, int start,int end, String format) {
            JsonArray a=new JsonArray();for(int i=start;i<Math.min(end,values.size());i++) {var v=values.get(i);if(v!=null)a.add(format.equals("output")?item(v):format.equals("plain")?ing(v):sized(v,format));}return a;
        }
        JsonArray weighted(int start,int end,boolean input) {
            JsonArray a=new JsonArray();for(int i=start;i<end;i++){var v=input?input(i):output(i);if(v!=null)a.add(obj("output",item(v),"chance",chance(chances,i)));}return a;
        }
    }
    public static boolean supports(RecipeSnippetGenerator.Type type) {
        if (AdditionalRecipeCompatibility.supports(type)) return true;
        return type.name().startsWith("CREATE_") || type.name().startsWith("MEK_") || type.name().startsWith("APPLIED_")
                || type.name().startsWith("EIDOLON_") || RecipeSnippetGenerator.isImmersiveEngineering(type)
                || RecipeSnippetGenerator.isPneumaticCraft(type) || RecipeSnippetGenerator.isModernIndustrialization(type);
    }
    public static String generate(Request r,String id) {
        JsonObject json=create(r);
        if (r.type()==RecipeSnippetGenerator.Type.EIDOLON_RITUAL_BRAZIER_LOCATION && id!=null && !id.isBlank()) json.addProperty("id",id.trim());
        String code="event.custom("+new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(json)+")";
        if(id!=null&&!id.isBlank()) {if(ResourceLocation.tryParse(id.trim())==null)throw new IllegalArgumentException(PlayerText.tr("配方 ID 无效。"));code+=".id('"+id.trim()+"')";}
        return code;
    }
    public static JsonObject create(Request r) {
        if (AdditionalRecipeCompatibility.supports(r.type())) return AdditionalRecipeCompatibility.create(r);
        String name=r.type.name();
        if(name.startsWith("CREATE_"))return createRecipe(r);
        if(name.startsWith("MEK_"))return mekanism(r);
        if(name.startsWith("APPLIED_"))return applied(r);
        if(name.startsWith("EIDOLON_"))return NativeSpecialRecipes.eidolon(r);
        if(RecipeSnippetGenerator.isImmersiveEngineering(r.type))return NativeSpecialRecipes.immersive(r);
        if(RecipeSnippetGenerator.isPneumaticCraft(r.type))return NativeSpecialRecipes.pneumatic(r);
        if(RecipeSnippetGenerator.isModernIndustrialization(r.type))return NativeSpecialRecipes.modern(r);
        throw new IllegalArgumentException(PlayerText.tr("不支持的原生配方类型：%s", r.type));
    }
    static JsonObject createRecipe(Request r) {
        String path=suffix(r.type,7);
        if(path.equals("mechanical")) {
            JsonObject recipe = shaped(r,"create:mechanical_crafting",9);
            recipe.addProperty("accept_mirrored", true);
            return recipe;
        }
        if(path.equals("sequenced_assembly")) {
            JsonArray sequence=new JsonArray();
            for(var step:r.steps) {
                String operation=step.operation().name().toLowerCase(Locale.ROOT);
                JsonArray ins=new JsonArray();ins.add(r.ing(r.input(1)));
                if(step.ingredient()!=null)ins.add(step.ingredient().isFluid()?createFluid(r,step.ingredient()):r.ing(step.ingredient()));
                JsonObject entry=obj("type","create:"+operation,"ingredients",ins,"results",array(r.item(r.input(1))));
                sequence.add(entry);
            }
            return obj("type","create:sequenced_assembly","ingredient",r.ing(r.input(0)),"transitional_item",r.item(r.input(1)),
                    "sequence",sequence,"loops",r.loops,"results",processingOutputs(r));
        }
        JsonArray inputs=new JsonArray();int itemCount=0;
        for(var v:r.in)if(v!=null) {
            if(v.isFluid())inputs.add(createFluid(r,v));
            else {itemCount+=v.itemStack().getCount();int limit=path.equals("mixing")||path.equals("compacting")||path.equals("basin")?9:1;if(itemCount>limit)throw new IllegalArgumentException(PlayerText.tr("此 Create 配方物品输入总数最多 %s 个。", limit));for(int i=0;i<v.itemStack().getCount();i++)inputs.add(r.ing(v));}
        }
        JsonObject j=obj("type","create:"+path,"ingredients",inputs,"results",processingOutputs(r));
        if(path.equals("mixing")||path.equals("compacting")||path.equals("basin"))j.addProperty("heat_requirement",new String[]{"none","heated","superheated"}[r.heat]);
        return j;
    }
    static JsonObject createFluid(Request r,HoveredIngredient v) {JsonObject f=r.fluidIn(v);f.addProperty("type","fluid_stack");return f;}
    static JsonArray processingOutputs(Request r) {JsonArray a=new JsonArray();for(int i=0;i<r.out.size();i++){var v=r.output(i);if(v==null)continue;JsonObject j=v.isFluid()?r.fluid(v):r.item(v);if(!v.isFluid()&&chance(r.chances,i)!=1)j.addProperty("chance",chance(r.chances,i));a.add(j);}return a;}
    static JsonObject shaped(Request r,String type,int width) {
        JsonObject keys=new JsonObject();JsonArray rows=new JsonArray();
        int minX=width,minY=width,maxX=-1,maxY=-1;
        for(int i=0;i<Math.min(width*width,r.in.size());i++)if(r.input(i)!=null){minX=Math.min(minX,i%width);maxX=Math.max(maxX,i%width);minY=Math.min(minY,i/width);maxY=Math.max(maxY,i/width);}
        Map<String,Character> symbols=new LinkedHashMap<>();
        for(int y=minY;y<=maxY;y++){StringBuilder row=new StringBuilder();for(int x=minX;x<=maxX;x++){var v=r.input(y*width+x);if(v==null){row.append(' ');continue;}JsonElement ing=r.ing(v);String key=ing.toString();Character symbol=symbols.get(key);if(symbol==null){symbol=(char)('A'+symbols.size());symbols.put(key,symbol);keys.add(symbol.toString(),ing);}row.append(symbol);}rows.add(row.toString());}
        return obj("type",type,"pattern",rows,"key",keys,"result",r.item(r.output(0)));
    }
    static JsonObject mekanism(Request r) {
        String path=suffix(r.type,4);JsonObject j=obj("type","mekanism:"+path);
        switch(r.type) {
            case MEK_CHEMICAL_INFUSING -> {j.add("left_input",chemical(r,0,true));j.add("right_input",chemical(r,2,true));j.add("output",chemical(r,4,false));}
            case MEK_CRYSTALLIZING -> {j.add("input",chemical(r,0,true));j.add("output",r.item(r.output(0)));}
            case MEK_DISSOLUTION -> {j.add("item_input",r.sized(r.input(0),"mek"));j.add("chemical_input",chemical(r,0,true));j.add("output",chemical(r,4,false));}
            case MEK_ENERGY_CONVERSION -> {j.add("input",r.sized(r.input(0),"mek"));j.addProperty("output",Long.parseLong(text(r.mek,6)));}
            case MEK_COMBINING -> {j.add("main_input",r.sized(r.input(0),"mek"));j.add("extra_input",r.sized(r.input(1),"mek"));j.add("output",r.item(r.output(0)));}
            case MEK_COMPRESSING,MEK_PURIFYING,MEK_INJECTING,MEK_METALLURGIC_INFUSING -> {j.add("item_input",r.sized(r.input(0),"mek"));j.add("chemical_input",chemical(r,0,true));j.add("output",r.item(r.output(0)));j.addProperty("per_tick_usage",false);}
            case MEK_SAWING -> {j.add("input",r.sized(r.input(0),"mek"));j.add("main_output",r.item(r.output(0)));if(r.output(1)!=null){j.add("secondary_output",r.item(r.output(1)));j.addProperty("secondary_chance",chance(r.chances,1));}}
            default -> {j.add("input",r.sized(r.input(0),"mek"));j.add("output",r.item(r.output(0)));}
        }
        return j;
    }
    static JsonObject chemical(Request r,int index,boolean input) {return obj(input?"chemical":"id",text(r.mek,index),"amount",Long.parseLong(text(r.mek,index+1)));}
    static JsonObject applied(Request r) {
        JsonObject j;
        switch(r.type) {
            case APPLIED_CHARGER -> j=obj("type","ae2:charger","ingredient",r.ing(r.input(0)),"result",r.item(r.output(0)));
            case APPLIED_INSCRIBER_PRESS,APPLIED_INSCRIBER_INSCRIBE -> {
                JsonObject ins=new JsonObject();boolean press=r.type==RecipeSnippetGenerator.Type.APPLIED_INSCRIBER_PRESS;
                if(r.input(0)!=null)ins.add("top",r.ing(r.input(0)));ins.add("middle",r.ing(r.input(1)));if(!press&&r.input(2)!=null)ins.add("bottom",r.ing(r.input(2)));
                j=obj("type","ae2:inscriber","mode",press?"press":"inscribe","ingredients",ins,"result",r.item(r.output(0)));
            }
            case APPLIED_TRANSFORM_FLUID,APPLIED_TRANSFORM_EXPLOSION -> {
                j=obj("type","ae2:transform","ingredients",r.items(r.in,0,r.type==RecipeSnippetGenerator.Type.APPLIED_TRANSFORM_FLUID?9:9,"plain"),"result",r.item(r.output(0)));
                j.add("circumstance",r.type==RecipeSnippetGenerator.Type.APPLIED_TRANSFORM_FLUID?obj("type","fluid","tag",BuiltInRegistries.FLUID.getKey(r.input(9).fluidStack().getFluid()).toString()):obj("type","explosion"));
            }
            case APPLIED_ENTROPY_HEAT,APPLIED_ENTROPY_COOL -> j=obj("type","ae2:entropy","mode",r.type==RecipeSnippetGenerator.Type.APPLIED_ENTROPY_HEAT?"heat":"cool","input",obj("block",obj("id",blockId(r.input(0)))),"output",obj("block",obj("id",blockId(r.output(0)))));
            case APPLIED_MATTER_CANNON -> j=obj("type","ae2:matter_cannon","ammo",r.ing(r.input(0)),"weight",r.weight);
            default -> throw new IllegalArgumentException("Unknown AE2 type");
        }return j;
    }
    static String blockId(HoveredIngredient v) {if(!(v.itemStack().getItem() instanceof BlockItem b))throw new IllegalArgumentException(PlayerText.tr("此参数需要方块物品。"));return BuiltInRegistries.BLOCK.getKey(b.getBlock()).toString();}
    static String suffix(RecipeSnippetGenerator.Type t,int n){return t.name().substring(n).toLowerCase(Locale.ROOT);}
    static String text(String[] a,int n){return a!=null&&n<a.length&&a[n]!=null?a[n].trim():"";}
    static double chance(double[] a,int n){return a!=null&&n<a.length?a[n]:1;}
    static JsonElement json(Object v){return v instanceof JsonElement j?j:new Gson().toJsonTree(v);}
    static JsonObject obj(Object... values){JsonObject j=new JsonObject();for(int i=0;i<values.length;i+=2)if(values[i+1]!=null)j.add((String)values[i],json(values[i+1]));return j;}
    static JsonArray array(Object... values){JsonArray a=new JsonArray();for(var v:values)a.add(json(v));return a;}
}
