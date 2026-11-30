package cn.howxu.kubejshandcopy;
import java.nio.file.*;import java.util.*;import java.util.function.*;import java.lang.reflect.*;import com.google.gson.*;import com.mojang.serialization.*;import net.minecraft.*;import net.minecraft.server.*;import net.minecraft.core.*;import net.minecraft.core.registries.*;import net.minecraft.resources.*;import net.minecraft.world.item.crafting.*;import net.neoforged.neoforge.registries.*;import mekanism.api.MekanismAPI;import mekanism.api.chemical.*;
public class AdditionalNativeCodecRegression {
 public static void main(String[] args)throws Exception {
  args=Arrays.stream(RecipeSnippetGenerator.Type.values()).filter(AdditionalRecipeCompatibility::supports).map(Enum::name).toArray(String[]::new);
  int passed=0;
  net.neoforged.fml.loading.LoadingModList.of(List.of(),List.of(),List.of(),List.of(),Map.of());net.neoforged.fml.ModList.of(List.of(),List.of());var indexed=net.neoforged.fml.ModList.class.getDeclaredField("indexedMods");indexed.setAccessible(true);indexed.set(net.neoforged.fml.ModList.get(),Map.of());SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
  var frozen=MappedRegistry.class.getDeclaredField("frozen");frozen.setAccessible(true);frozen.set(BuiltInRegistries.RECIPE_TYPE,false);
  for(var path:Files.list(Path.of("build/tmp/native-generated")).toList()){var j=JsonParser.parseString(Files.readString(path)).getAsJsonObject();var id=ResourceLocation.parse(j.get("type").getAsString());if(!BuiltInRegistries.RECIPE_TYPE.containsKey(id))Registry.register(BuiltInRegistries.RECIPE_TYPE,id,new RecipeType<>(){});}
  frozen.set(BuiltInRegistries.ITEM,false);var intrusive=MappedRegistry.class.getDeclaredField("unregisteredIntrusiveHolders");intrusive.setAccessible(true);intrusive.set(BuiltInRegistries.ITEM,new IdentityHashMap<>());Registry.register(BuiltInRegistries.ITEM,ResourceLocation.parse("immersiveengineering:hammer"),new net.minecraft.world.item.Item(new net.minecraft.world.item.Item.Properties()));
  Registry.register(MekanismAPI.CHEMICAL_REGISTRY,ResourceLocation.parse("mekanism:hydrogen"),new Chemical(ChemicalBuilder.builder()));
  var registries=new ArrayList<Registry<?>>();for(var entry:BuiltInRegistries.REGISTRY)registries.add(entry);registries.add(MekanismAPI.CHEMICAL_REGISTRY);registries.add(MekanismAPI.CHEMICAL_INGREDIENT_TYPES);var ops=new RegistryAccess.ImmutableRegistryAccess(registries).createSerializationContext(JsonOps.INSTANCE);
  var entriesField=DeferredRegister.class.getDeclaredField("entries");entriesField.setAccessible(true);Map<String,Supplier<?>> all=new LinkedHashMap<>();
  for(String clsName:List.of("mekanism.common.registries.MekanismRecipeSerializersInternal","alexthw.eidolon_repraised.registries.EidolonRecipes","appeng.recipes.AERecipeSerializers")) {
   Class<?> c=Class.forName(clsName);for(Field field:c.getDeclaredFields())if(Modifier.isStatic(field.getModifiers())&&DeferredRegister.class.isAssignableFrom(field.getType())) {field.setAccessible(true);Object register=field.get(null);if(register==null||!((DeferredRegister<?>)register).getRegistryKey().equals(Registries.RECIPE_SERIALIZER))continue;Map<?,?> entries=(Map<?,?>)entriesField.get(register);for(var entry:entries.entrySet()){var holder=(DeferredHolder<?,?>)entry.getKey();all.put(holder.getId().toString(),(Supplier<?>)entry.getValue());}}
  }
  for(String file:args){try {var j=JsonParser.parseString(Files.readString(Path.of("build/tmp/native-generated/"+file+".json"))).getAsJsonObject();String id=j.get("type").getAsString();com.mojang.serialization.MapCodec<?> codec;
    if(id.startsWith("create:")) codec=(id.equals("create:deploying")||id.equals("create:item_application"))?com.simibubi.create.content.kinetics.deployer.ItemApplicationRecipeParams.CODEC:com.simibubi.create.content.processing.recipe.ProcessingRecipeParams.CODEC;
    else if(id.equals("modern_industrialization:forge_hammer"))codec=((RecipeSerializer<?>)Class.forName("aztech.modern_industrialization.blocks.forgehammer.ForgeHammerRecipe$Serializer").getConstructor().newInstance()).codec();
    else if(id.startsWith("immersiveengineering:")){String cls=switch(file){case "IE_HAMMER_CRUSHING"->"HammerCrushingRecipeSerializer";case "IE_THERMOELECTRIC_SOURCE"->"ThermoelectricSourceSerializer";case "IE_WINDMILL_BIOME"->"WindmillBiomeSerializer";default->throw new IllegalArgumentException(file);};codec=((RecipeSerializer<?>)Class.forName("blusunrize.immersiveengineering.common.crafting.serializers."+cls).getConstructor().newInstance()).codec();}
    else {var supplier=all.get(id);if(supplier==null)throw new IllegalStateException("No native serializer "+id);codec=((RecipeSerializer<?>)supplier.get()).codec();}
    var result=codec.codec().parse(ops,j);if(result.error().isPresent())throw new AssertionError(file+": "+result.error().get().message());passed++;}catch(Throwable t){throw new AssertionError(file,t);}}
  if(passed!=32)throw new AssertionError("Missing native recipe checks: "+passed);
  System.out.println("ADDITIONAL_NATIVE_CODEC_PASS "+passed+" recipe entries");
 }
}

