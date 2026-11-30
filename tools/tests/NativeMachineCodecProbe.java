import java.nio.file.*;import java.util.*;import com.google.gson.*;import com.mojang.serialization.*;import net.minecraft.core.*;import net.minecraft.core.registries.*;import net.minecraft.SharedConstants;import net.minecraft.server.Bootstrap;
public class NativeMachineCodecProbe {
 public static void main(String[] a)throws Exception {
 net.neoforged.fml.loading.LoadingModList.of(List.of(),List.of(),List.of(),List.of(),Map.of());net.neoforged.fml.ModList.of(List.of(),List.of());var f=net.neoforged.fml.ModList.class.getDeclaredField("indexedMods");f.setAccessible(true);f.set(net.neoforged.fml.ModList.get(),Map.of());SharedConstants.tryDetectVersion();Bootstrap.bootStrap();var ops=RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY).createSerializationContext(JsonOps.INSTANCE);
 var cls=Class.forName("aztech.modern_industrialization.machines.recipe.MachineRecipe");var type=Class.forName("aztech.modern_industrialization.machines.recipe.MachineRecipeType");var codec=((MapCodec<?>)cls.getMethod("codec",type).invoke(null,new Object[]{null})).codec();int checks=0;
 try(var files=Files.list(Path.of("build/tmp/native-generated"))){for(var p:files.filter(p->p.getFileName().toString().startsWith("MI_")).toList()){var j=JsonParser.parseString(Files.readString(p));var result=codec.parse(ops,j);if(result.error().isPresent())throw new AssertionError(p+": "+result.error().get().message());checks++;}}
 System.out.println("MI_NATIVE_CODEC_PASS "+checks+" machine types");
 }
}
