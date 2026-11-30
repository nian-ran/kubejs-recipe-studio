package cn.howxu.kubejshandcopy;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.lang.reflect.Field;
import java.util.*;

/**
 * Regression for AE2 Crystal Science 1.21.1 (1.2.1).
 *
 * <p>Required test classpath: build classes, the NeoForge client artifacts, appliedenergistics2,
 * guideme and ae2cs. Generated JSON is parsed by the mod's own serializers, then restored to an
 * editor draft and regenerated to prove the form keeps every value.</p>
 */
public final class Ae2csCompatibilityRegression {
    private static int checks;

    private static void check(boolean pass, String label) {
        checks++;
        if (!pass) throw new AssertionError(label);
    }

    private static List<HoveredIngredient> empty() {
        return new ArrayList<>(Collections.nCopies(81, null));
    }

    private static List<HoveredIngredient> emptyOutputs() {
        return new ArrayList<>(Collections.nCopies(32, null));
    }

    private static Item[] catalog() {
        return new Item[]{
                Items.IRON_INGOT, Items.GOLD_INGOT, Items.COPPER_INGOT, Items.DIAMOND,
                Items.EMERALD, Items.REDSTONE, Items.LAPIS_LAZULI, Items.COAL,
                Items.QUARTZ, Items.DIAMOND_BLOCK, Items.AMETHYST_SHARD, Items.CLAY_BALL};
    }

    public static void main(String[] args) throws Exception {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.neoforged.fml.ModList.of(List.of(), List.of());
        var indexed = net.neoforged.fml.ModList.class.getDeclaredField("indexedMods");
        indexed.setAccessible(true);
        indexed.set(net.neoforged.fml.ModList.get(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        RegistryAccess registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        Item[] items = catalog();

        Map<String, RecipeSerializer<?>> serializers = ae2csSerializers();
        Set<String> expectedIds = new HashSet<>();
        for (var info : Ae2csRecipeCompatibility.types().values()) expectedIds.add("ae2cs:" + info.path());
        check(serializers.size() == 5, "AE2 Crystal Science exposes five recipe serializers");
        check(serializers.keySet().equals(expectedIds), "serializer ids match the editor catalog");

        int tested = 0;
        for (var entry : Ae2csRecipeCompatibility.types().entrySet()) {
            RecipeSnippetGenerator.Type type = entry.getKey();
            var info = entry.getValue();
            tested++;
            check(AdditionalRecipeCompatibility.supports(type), "additional catalog entry " + type);
            check(AdditionalRecipeCompatibility.typeFor("ae2cs:" + info.path()) == type, "type lookup " + type);
            check(NativeRecipeJson.supports(type), "native routing " + type);
            check(AdditionalRecipeCompatibility.modId(type).equals("ae2cs"), "mod group " + type);
            check(!type.isAvailable(), "hidden when the mod is absent " + type);
            check(!type.label().isBlank(), "label " + type);

            List<HoveredIngredient> inputs = empty();
            List<HoveredIngredient> outputs = emptyOutputs();
            for (int index = 0; index < info.inputSlots(); index++) {
                inputs.set(index, HoveredIngredient.item(new ItemStack(items[index % items.length], index + 1)));
            }
            if (info.outputSlots() > 0) {
                outputs.set(0, HoveredIngredient.item(new ItemStack(items[6 % items.length], 3)));
            }
            String[] fields = new String[24];
            Arrays.fill(fields, "");
            if (info.special()) {
                fields[0] = type == RecipeSnippetGenerator.Type.AE2CS_RESONATING_PATTERN_UPGRADE ? "equipment" : "redstone";
            } else {
                fields[0] = Integer.toString(1234 + info.defaultEnergy());
            }
            double[] chances = new double[32];
            Arrays.fill(chances, 1.0);
            var request = new NativeRecipeJson.Request(type, inputs, outputs, chances, 200, 0, List.of(), 5, 1,
                    new String[7], new String[12], fields, new double[32], registries);
            JsonObject json = Ae2csRecipeCompatibility.create(request);
            check(("ae2cs:" + info.path()).equals(json.get("type").getAsString()), "json type " + type);
            if (info.special()) {
                check(json.has("category") && json.get("category").getAsString().equals(fields[0]), "category " + type);
                check(json.size() == 2, "special recipe has only type and category " + type);
            } else {
                check(json.has("energy_cost") && json.get("energy_cost").getAsInt() == 1234 + info.defaultEnergy(),
                        "energy " + type);
                check(json.has("result"), "result present " + type);
                if (info.inputSlots() == 1) {
                    check(json.has("input"), "single input " + type);
                } else {
                    for (int index = 0; index < info.inputSlots(); index++) {
                        check(json.has("input_" + (char) ('a' + index)), "input field " + index + " " + type);
                    }
                }
            }

            RecipeSerializer<?> serializer = serializers.get("ae2cs:" + info.path());
            Codec<?> codec = serializer.codec().codec();
            var parsed = codec.parse(registries.createSerializationContext(JsonOps.INSTANCE), json);
            if (parsed.error().isPresent()) throw new AssertionError(type + ": " + parsed.error().get().message());
            Object decoded = parsed.result().orElseThrow();
            if (info.special()) {
                Object category = decoded.getClass().getMethod("category").invoke(decoded);
                String name = (String) category.getClass().getMethod("getSerializedName").invoke(category);
                check(name.equals(fields[0]), "native category " + type);
            } else {
                int energy = (int) decoded.getClass().getMethod("energyCost").invoke(decoded);
                check(energy == 1234 + info.defaultEnergy(), "native energy " + type);
                Object result = decoded.getClass().getMethod("result").invoke(decoded);
                check(((ItemStack) result).getCount() == 3, "native result count " + type);
                if (info.inputSlots() == 1) {
                    Object input = decoded.getClass().getMethod("input").invoke(decoded);
                    check((int) input.getClass().getMethod("count").invoke(input) == 1, "native input count " + type);
                } else {
                    for (int index = 0; index < info.inputSlots(); index++) {
                        Object input = decoded.getClass().getMethod("input" + (char) ('A' + index)).invoke(decoded);
                        check((int) input.getClass().getMethod("count").invoke(input) == index + 1,
                                "native input count " + type + " #" + index);
                    }
                }
            }

            RecipeEditorDraft draft = Ae2csRecipeCompatibility.recover(json, "test:" + info.path(), registries);
            check(draft != null && draft.type().equals(type.name()), "draft recovery " + type);
            var restoredIn = empty();
            var restoredOut = emptyOutputs();
            for (int index = 0; index < 81; index++) {
                if (draft.inputs()[index] != null) restoredIn.set(index, draft.inputs()[index].restore(registries));
            }
            for (int index = 0; index < 32; index++) {
                if (draft.outputs()[index] != null) restoredOut.set(index, draft.outputs()[index].restore(registries));
            }
            JsonObject roundTrip = Ae2csRecipeCompatibility.create(new NativeRecipeJson.Request(type, restoredIn,
                    restoredOut, draft.outputChances(), 200, 0, List.of(), 5, 1, new String[7], new String[12],
                    draft.ieFields(), draft.miInputChances(), registries));
            check(json.equals(roundTrip), "lossless draft round trip " + type);

            var definition = RecipeDependencyModel.fromJson("test:" + info.path(), "ae2cs:" + info.path(), json);
            if (info.special()) {
                check(definition.note().contains("合成分类 " + fields[0]), "graph category note " + type);
            } else {
                check(definition.outputs().size() == 1, "graph output " + type);
                check(definition.note().contains("能量消耗 " + (1234 + info.defaultEnergy()) + " AE"),
                        "graph energy note " + type);
            }

            String id = "kubejs_hand_copy:test_" + info.path();
            String code = RecipeSnippetGenerator.generateFragment(type, inputs, outputs, chances, id, 200, 0,
                    List.of(), 5, 1.0, new String[7], new String[4], new String[12], fields, new double[32], registries);
            check(code.startsWith("event.custom(") && code.contains(".id('" + id + "')"), "custom code " + type);
            JsonObject staged = JsonParser.parseString(code.substring("event.custom(".length(),
                    code.indexOf(")")).trim()).getAsJsonObject();
            check(json.equals(staged), "staged code keeps JSON " + type);
            check(RecipeEditorDraftRecovery.recover(type, "", id, null, code, registries) != null,
                    "staged draft recovery " + type);
            check(RecipeEditorDraftRecovery.recover(RecipeSnippetGenerator.Type.EXISTING,
                    "ae2cs:" + info.path(), id, definition, code, registries) != null,
                    "existing draft recovery " + type);
            String unpublished = RecipeSnippetGenerator.generateFragment(type, inputs, outputs, chances, "", 200, 0,
                    List.of(), 5, 1.0, new String[7], new String[4], new String[12], fields, new double[32], registries);
            check(unpublished.startsWith("event.custom(") && !unpublished.contains(".id("), "optional id " + type);

            var overlay = RecipeCreatorOverlay.class;
            var selected = overlay.getDeclaredField("type");
            selected.setAccessible(true);
            selected.set(null, type);
            var inCount = overlay.getDeclaredMethod("inputSlotCount");
            inCount.setAccessible(true);
            var outCount = overlay.getDeclaredMethod("outputSlotCount");
            outCount.setAccessible(true);
            var inX = overlay.getDeclaredMethod("inputSlotX", int.class);
            inX.setAccessible(true);
            var inY = overlay.getDeclaredMethod("inputSlotY", int.class);
            inY.setAccessible(true);
            var outX = overlay.getDeclaredMethod("outputSlotX", int.class);
            outX.setAccessible(true);
            var outY = overlay.getDeclaredMethod("outputSlotY", int.class);
            outY.setAccessible(true);
            var inSize = overlay.getDeclaredMethod("inputSlotSize");
            inSize.setAccessible(true);
            var outSize = overlay.getDeclaredMethod("outputSlotSize");
            outSize.setAccessible(true);
            var leftField = overlay.getDeclaredField("left");
            leftField.setAccessible(true);
            var topField = overlay.getDeclaredField("top");
            topField.setAccessible(true);
            var stageField = overlay.getDeclaredField("stageWidth");
            stageField.setAccessible(true);
            var panelField = overlay.getDeclaredField("panelWidth");
            panelField.setAccessible(true);
            leftField.set(null, 0);
            topField.set(null, 0);
            int fieldTop = AdditionalRecipeCompatibility.fieldTop(type);
            check(AdditionalRecipeCompatibility.minimumHeight(type) - 54
                    > AdditionalRecipeCompatibility.hintTop(type) + 37, "hint clears the footer " + type);
            check((int) inCount.invoke(null) == info.inputSlots(), "UI input count " + type);
            check((int) outCount.invoke(null) == info.outputSlots(), "UI output count " + type);
            for (int width : new int[]{410, 450, 520, 640, 800}) {
                stageField.set(null, 240);
                panelField.set(null, width + 240);
                List<int[]> rects = new ArrayList<>();
                for (boolean output : new boolean[]{false, true}) {
                    int count = output ? info.outputSlots() : info.inputSlots();
                    int size = (int) (output ? outSize.invoke(null) : inSize.invoke(null));
                    for (int index = 0; index < count; index++) {
                        int x = (int) (output ? outX.invoke(null, index) : inX.invoke(null, index));
                        int y = (int) (output ? outY.invoke(null, index) : inY.invoke(null, index));
                        check(x >= 0 && x + size <= width, "slot inside form " + type + " width " + width);
                        check(y >= 0 && y + size <= fieldTop - 6, "slot above parameters " + type + " width " + width);
                        for (int[] previous : rects) {
                            check(!(x < previous[0] + previous[2] && x + size > previous[0]
                                            && y < previous[1] + previous[3] && y + size > previous[1]),
                                    "slot overlap " + type + " width " + width + " " + (output ? "out" : "in") + index);
                        }
                        rects.add(new int[]{x, y, size, size});
                    }
                }
            }
        }
        check(tested == 5, "all five AE2 Crystal Science recipe types checked");

        // Codec bounds from 1.2.1 confirm the required fields. (An unknown category silently falls back
        // to misc in the vanilla serializer, so the editor validates it instead of relying on the codec.)
        expectCodecFailure(serializers, registries, "ae2cs:crystal_pulverizer_recipe_serializer",
                "pulverizer without input", "{\"type\":\"ae2cs:crystal_pulverizer_recipe_serializer\","
                        + "\"result\":{\"id\":\"minecraft:stone\",\"count\":1}}");

        // Invalid forms are rejected before staging.
        expectFailure("etcher without inputs", RecipeSnippetGenerator.Type.AE2CS_CIRCUIT_ETCHER,
                inputs -> { }, outputs -> outputs.set(0, HoveredIngredient.item(new ItemStack(Items.IRON_INGOT))),
                "输入");
        expectFailure("aggregator without output", RecipeSnippetGenerator.Type.AE2CS_CRYSTAL_AGGREGATOR,
                inputs -> inputs.set(0, HoveredIngredient.item(new ItemStack(Items.IRON_INGOT))), outputs -> { },
                "产物");
        expectFailure("pulverizer without input", RecipeSnippetGenerator.Type.AE2CS_CRYSTAL_PULVERIZER,
                inputs -> { }, outputs -> outputs.set(0, HoveredIngredient.item(new ItemStack(Items.IRON_INGOT))),
                "输入");
        {
            List<HoveredIngredient> inputs = empty();
            List<HoveredIngredient> outputs = emptyOutputs();
            inputs.set(0, HoveredIngredient.item(new ItemStack(Items.IRON_INGOT)));
            outputs.set(0, HoveredIngredient.item(new ItemStack(Items.IRON_INGOT)));
            String[] fields = {"-5", ""};
            try {
                Ae2csRecipeCompatibility.create(new NativeRecipeJson.Request(
                        RecipeSnippetGenerator.Type.AE2CS_CIRCUIT_ETCHER, inputs, outputs, new double[32], 200, 0,
                        List.of(), 5, 1, new String[7], new String[12], fields, new double[32], registries));
                throw new AssertionError("negative energy accepted");
            } catch (IllegalArgumentException expected) {
                checks++;
                check(expected.getMessage().contains("能量"), "energy validation");
            }
        }
        {
            String[] fields = {"nope", ""};
            try {
                Ae2csRecipeCompatibility.create(new NativeRecipeJson.Request(
                        RecipeSnippetGenerator.Type.AE2CS_RESONATING_PATTERN_UPGRADE, empty(), emptyOutputs(),
                        new double[32], 200, 0, List.of(), 5, 1, new String[7], new String[12], fields,
                        new double[32], registries));
                throw new AssertionError("invalid category accepted");
            } catch (IllegalArgumentException expected) {
                checks++;
                check(expected.getMessage().contains("合成分类"), "category validation");
            }
        }

        System.out.println("AE2CS_COMPATIBILITY_PASS " + tested + " types; " + checks + " checks");
    }

    @FunctionalInterface
    private interface Inputs {
        void apply(List<HoveredIngredient> inputs);
    }

    @FunctionalInterface
    private interface Outputs {
        void apply(List<HoveredIngredient> outputs);
    }

    private static void expectFailure(String label, RecipeSnippetGenerator.Type type, Inputs inputs, Outputs outputs,
                                      String messagePart) throws Exception {
        List<HoveredIngredient> in = empty();
        List<HoveredIngredient> out = emptyOutputs();
        inputs.apply(in);
        outputs.apply(out);
        var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        String[] fields = {"200", ""};
        try {
            Ae2csRecipeCompatibility.create(new NativeRecipeJson.Request(type, in, out, new double[32], 200, 0,
                    List.of(), 5, 1, new String[7], new String[12], fields, new double[32], registries));
            throw new AssertionError("accepted invalid form: " + label);
        } catch (IllegalArgumentException expected) {
            checks++;
            check(expected.getMessage() == null || expected.getMessage().contains(messagePart),
                    "validation message: " + label + " -> " + expected.getMessage());
        }
    }

    private static void expectCodecFailure(Map<String, RecipeSerializer<?>> serializers, RegistryAccess registries,
                                           String id, String label, String json) {
        RecipeSerializer<?> serializer = serializers.get(id);
        if (serializer == null) throw new AssertionError("missing serializer " + id);
        var parsed = serializer.codec().codec().parse(registries.createSerializationContext(JsonOps.INSTANCE),
                JsonParser.parseString(json));
        checks++;
        if (parsed.result().isPresent()) throw new AssertionError("accepted invalid native form: " + label);
    }

    private static Map<String, RecipeSerializer<?>> ae2csSerializers() throws Exception {
        Class<?> serializers = Class.forName("io.github.lounode.ae2cs.common.init.AECSRecipeSerializers");
        Field field = serializers.getDeclaredField("RECIPE_SERIALIZERS");
        field.setAccessible(true);
        Object register = field.get(null);
        Field entries = DeferredRegister.class.getDeclaredField("entries");
        entries.setAccessible(true);
        Map<?, ?> map = (Map<?, ?>) entries.get(register);
        Map<String, RecipeSerializer<?>> result = new LinkedHashMap<>();
        for (var entry : map.entrySet()) {
            String id = ((DeferredHolder<?, ?>) entry.getKey()).getId().toString();
            result.put(id, (RecipeSerializer<?>) ((java.util.function.Supplier<?>) entry.getValue()).get());
        }
        return result;
    }
}
