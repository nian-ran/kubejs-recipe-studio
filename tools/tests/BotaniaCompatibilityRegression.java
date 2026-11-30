package cn.howxu.kubejshandcopy;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeSerializer;

import java.lang.reflect.Field;
import java.util.*;

/**
 * Regression for Botania Revived 1.21.1 (2.0.4).
 *
 * <p>Required test classpath: build classes, the NeoForge client artifacts and the Botania Revived
 * jar. Generated JSON is parsed by the mod's own serializers (except the brewery recipe, whose codec
 * needs the live brew registry), then restored to an editor draft and regenerated.</p>
 */
public final class BotaniaCompatibilityRegression {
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

    private static Object call(Object target, String name, Object... args) {
        try {
            Class<?>[] types = Arrays.stream(args).map(value -> value instanceof Integer ? int.class
                    : value instanceof Boolean ? boolean.class : value.getClass()).toArray(Class<?>[]::new);
            var method = target.getClass().getMethod(name, types);
            method.setAccessible(true);
            return method.invoke(target, args);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(name, exception);
        }
    }

    private static JsonObject stateIngredient(String block) {
        JsonObject json = new JsonObject();
        json.addProperty("type", "block");
        json.addProperty("block", block);
        return json;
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
        Class<?> botania = Class.forName("velrondevs.botania.registry.BotaniaRecipeTypes");

        Map<String, String> serializerFields = Map.ofEntries(
                Map.entry("mana_infusion", "MANA_INFUSION_SERIALIZER"),
                Map.entry("elven_trade", "ELVEN_TRADE_SERIALIZER"),
                Map.entry("elven_trade_lexicon", "LEXICON_ELVEN_TRADE_SERIALIZER"),
                Map.entry("pure_daisy", "PURE_DAISY_SERIALIZER"),
                Map.entry("state_copying_pure_daisy", "COPYING_PURE_DAISY_SERIALIZER"),
                Map.entry("brew", "BREW_SERIALIZER"),
                Map.entry("petal_apothecary", "PETAL_SERIALIZER"),
                Map.entry("runic_altar", "RUNE_SERIALIZER"),
                Map.entry("runic_altar_head", "RUNE_HEAD_SERIALIZER"),
                Map.entry("terra_plate", "TERRA_PLATE_SERIALIZER"),
                Map.entry("orechid", "ORECHID_SERIALIZER"),
                Map.entry("orechid_ignem", "ORECHID_IGNEM_SERIALIZER"),
                Map.entry("marimorphosis", "MARIMORPHOSIS_SERIALIZER"));
        Set<String> expectedIds = new HashSet<>();
        for (var info : BotaniaRecipeCompatibility.types().values()) expectedIds.add(info.path());
        Set<String> missing = new HashSet<>(expectedIds);
        missing.removeAll(serializerFields.keySet());
        Set<String> extra = new HashSet<>(serializerFields.keySet());
        extra.removeAll(expectedIds);
        check(missing.isEmpty() && extra.isEmpty(), "serializer ids match the editor catalog missing=" + missing + " extra=" + extra);

        int tested = 0;
        for (var entry : BotaniaRecipeCompatibility.types().entrySet()) {
            RecipeSnippetGenerator.Type type = entry.getKey();
            var info = entry.getValue();
            tested++;
            check(AdditionalRecipeCompatibility.supports(type), "additional catalog entry " + type);
            check(AdditionalRecipeCompatibility.typeFor("botania:" + info.path()) == type, "type lookup " + type);
            check(NativeRecipeJson.supports(type), "native routing " + type);
            check(AdditionalRecipeCompatibility.modId(type).equals("botania"), "mod group " + type);
            check(!type.isAvailable(), "hidden when the mod is absent " + type);
            check(!type.label().isBlank(), "label " + type);

            List<HoveredIngredient> inputs = empty();
            List<HoveredIngredient> outputs = emptyOutputs();
            String[] fields = new String[24];
            Arrays.fill(fields, "");
            switch (info.kind()) {
                case MANA_INFUSION -> {
                    inputs.set(0, HoveredIngredient.item(new ItemStack(Items.IRON_INGOT)));
                    outputs.set(0, HoveredIngredient.item(new ItemStack(Items.GOLD_INGOT, 2)));
                    fields[0] = "640";
                    fields[1] = "botania:alchemy_catalyst";
                    fields[2] = "test_group";
                }
                case ELVEN_TRADE -> {
                    inputs.set(0, HoveredIngredient.item(new ItemStack(Items.IRON_INGOT)));
                    inputs.set(1, HoveredIngredient.item(new ItemStack(Items.GOLD_INGOT)));
                    outputs.set(0, HoveredIngredient.item(new ItemStack(Items.DIAMOND, 2)));
                    outputs.set(1, HoveredIngredient.item(new ItemStack(Items.EMERALD)));
                }
                case BREW -> {
                    inputs.set(0, HoveredIngredient.item(new ItemStack(Items.NETHER_WART)));
                    inputs.set(1, HoveredIngredient.item(new ItemStack(Items.FEATHER)));
                    fields[0] = "botania:speed";
                }
                case PETAL_APOTHECARY -> {
                    inputs.set(0, HoveredIngredient.item(new ItemStack(Items.RED_DYE)));
                    inputs.set(1, HoveredIngredient.item(new ItemStack(Items.AZURE_BLUET)));
                    inputs.set(16, HoveredIngredient.item(new ItemStack(Items.WHEAT_SEEDS)));
                    outputs.set(0, HoveredIngredient.item(new ItemStack(Items.POPPY)));
                }
                case RUNIC_ALTAR, RUNIC_ALTAR_HEAD -> {
                    inputs.set(0, HoveredIngredient.item(new ItemStack(Items.REDSTONE)));
                    inputs.set(1, HoveredIngredient.item(new ItemStack(Items.IRON_INGOT)));
                    outputs.set(0, HoveredIngredient.item(new ItemStack(Items.DIAMOND, 2)));
                    fields[0] = "5200";
                }
                case TERRA_PLATE -> {
                    inputs.set(0, HoveredIngredient.item(new ItemStack(Items.IRON_INGOT)));
                    outputs.set(0, HoveredIngredient.item(new ItemStack(Items.NETHERITE_INGOT)));
                    fields[0] = "500000";
                }
                case PURE_DAISY -> {
                    inputs.set(0, HoveredIngredient.item(new ItemStack(Items.STONE)));
                    outputs.set(0, HoveredIngredient.item(new ItemStack(Items.COBBLESTONE)));
                    fields[0] = "150";
                }
                case COPYING_DAISY -> {
                    inputs.set(0, HoveredIngredient.item(new ItemStack(Items.OAK_LOG)));
                    outputs.set(0, HoveredIngredient.item(new ItemStack(Items.COBBLESTONE)));
                    fields[0] = "240";
                }
                case ORECHID, ORECHID_IGNEM -> {
                    inputs.set(0, HoveredIngredient.item(new ItemStack(Items.STONE)));
                    outputs.set(0, HoveredIngredient.item(new ItemStack(Items.DIAMOND_ORE)));
                    fields[0] = "883";
                }
                case MARIMORPHOSIS -> {
                    inputs.set(0, HoveredIngredient.item(new ItemStack(Items.STONE)));
                    outputs.set(0, HoveredIngredient.item(new ItemStack(Items.DEEPSLATE_DIAMOND_ORE)));
                    fields[0] = "1";
                    fields[1] = "11";
                    fields[2] = "botania:marimorphosis_fungal_bonus";
                }
                default -> { }
            }
            double[] chances = new double[32];
            Arrays.fill(chances, 1.0);
            var request = new NativeRecipeJson.Request(type, inputs, outputs, chances, 200, 0, List.of(), 5, 1,
                    new String[7], new String[12], fields, new double[32], registries);
            JsonObject json = BotaniaRecipeCompatibility.create(request);
            check(("botania:" + info.path()).equals(json.get("type").getAsString()), "json type " + type);

            if (info.kind() != BotaniaRecipeCompatibility.Kind.BREW) {
                RecipeSerializer<?> serializer = (RecipeSerializer<?>) botania
                        .getDeclaredField(serializerFields.get(info.path())).get(null);
                Codec<?> codec = serializer.codec().codec();
                var parsed = codec.parse(registries.createSerializationContext(JsonOps.INSTANCE), json);
                if (parsed.error().isPresent()) throw new AssertionError(type + ": " + parsed.error().get().message());
                Object decoded = parsed.result().orElseThrow();
                switch (info.kind()) {
                    case MANA_INFUSION -> {
                        check((int) call(decoded, "getManaToConsume") == 640, "native mana " + type);
                        check(call(decoded, "getRecipeCatalyst") != null, "native catalyst " + type);
                        check("test_group".equals(call(decoded, "getGroup")), "native group " + type);
                    }
                    case ELVEN_TRADE -> check(((List<?>) call(decoded, "getOutputs")).size() == 2, "native outputs " + type);
                    case RUNIC_ALTAR, RUNIC_ALTAR_HEAD -> check((int) call(decoded, "getManaUsage") == 5200,
                            "native mana " + type);
                    case TERRA_PLATE -> check((int) call(decoded, "getMana") == 500000, "native mana " + type);
                    case PURE_DAISY -> {
                        check((int) call(decoded, "getTime") == 150, "native time " + type);
                        check(call(decoded, "getOutputState") != null, "native output state " + type);
                    }
                    case COPYING_DAISY -> check((int) call(decoded, "getTime") == 240, "native time " + type);
                    case ORECHID, ORECHID_IGNEM -> check((int) call(decoded, "getWeight") == 883,
                            "native weight " + type);
                    case MARIMORPHOSIS -> {
                        check((int) call(decoded, "getWeight") == 1, "native weight " + type);
                        check((int) call(decoded, "getWeightBonus") == 11, "native bonus " + type);
                        check(call(decoded, "getBiomes") != null, "native biome tag " + type);
                    }
                    default -> { }
                }
            } else {
                check(json.has("brew") && json.get("brew").getAsString().equals("botania:speed"), "brew id " + type);
                check(json.getAsJsonArray("ingredients").size() == 2, "brew ingredients " + type);
                check(!json.has("output"), "brew has no item output " + type);
            }

            RecipeEditorDraft draft = BotaniaRecipeCompatibility.recover(json, "test:" + info.path(), registries);
            check(draft != null && draft.type().equals(type.name()), "draft recovery " + type);
            var restoredIn = empty();
            var restoredOut = emptyOutputs();
            for (int index = 0; index < 81; index++) {
                if (draft.inputs()[index] != null) restoredIn.set(index, draft.inputs()[index].restore(registries));
            }
            for (int index = 0; index < 32; index++) {
                if (draft.outputs()[index] != null) restoredOut.set(index, draft.outputs()[index].restore(registries));
            }
            JsonObject roundTrip = BotaniaRecipeCompatibility.create(new NativeRecipeJson.Request(type, restoredIn,
                    restoredOut, draft.outputChances(), 200, 0, List.of(), 5, 1, new String[7], new String[12],
                    draft.ieFields(), draft.miInputChances(), registries));
            check(json.equals(roundTrip), "lossless draft round trip " + type);

            var definition = RecipeDependencyModel.fromJson("test:" + info.path(), "botania:" + info.path(), json);
            if (info.stateType()) {
                check(definition.outputs().stream().anyMatch(material -> material.kind() == RecipeDependencyModel.Kind.ITEM),
                        "graph block output " + type);
            }
            if (info.kind() == BotaniaRecipeCompatibility.Kind.MANA_INFUSION) {
                check(definition.note().contains("魔力消耗 640"), "graph mana note " + type);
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
                    "botania:" + info.path(), id, definition, code, registries) != null,
                    "existing draft recovery " + type);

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
        check(tested == 13, "all thirteen Botania Revived recipe types checked");

        // Invalid forms are rejected before staging.
        expectFailure("mana infusion without input", RecipeSnippetGenerator.Type.BOTANIA_MANA_INFUSION,
                inputs -> { }, outputs -> outputs.set(0, HoveredIngredient.item(new ItemStack(Items.IRON_INGOT))),
                fields -> fields[0] = "320", "输入");
        expectFailure("petal apothecary without reagent", RecipeSnippetGenerator.Type.BOTANIA_PETAL_APOTHECARY,
                inputs -> inputs.set(0, HoveredIngredient.item(new ItemStack(Items.RED_DYE))),
                outputs -> outputs.set(0, HoveredIngredient.item(new ItemStack(Items.POPPY))),
                fields -> { }, "试剂");
        expectFailure("pure daisy with a non-block item", RecipeSnippetGenerator.Type.BOTANIA_PURE_DAISY,
                inputs -> inputs.set(0, HoveredIngredient.item(new ItemStack(Items.DIAMOND))),
                outputs -> outputs.set(0, HoveredIngredient.item(new ItemStack(Items.COBBLESTONE))),
                fields -> fields[0] = "150", "方块物品");
        expectFailure("orechid with zero weight", RecipeSnippetGenerator.Type.BOTANIA_ORECHID,
                inputs -> inputs.set(0, HoveredIngredient.item(new ItemStack(Items.STONE))),
                outputs -> outputs.set(0, HoveredIngredient.item(new ItemStack(Items.DIAMOND_ORE))),
                fields -> fields[0] = "0", "权重");
        {
            List<HoveredIngredient> inputs = empty();
            List<HoveredIngredient> outputs = emptyOutputs();
            String[] fields = {"0", "", ""};
            try {
                BotaniaRecipeCompatibility.create(new NativeRecipeJson.Request(
                        RecipeSnippetGenerator.Type.BOTANIA_MANA_INFUSION, inputs, outputs, new double[32], 200, 0,
                        List.of(), 5, 1, new String[7], new String[12], fields, new double[32], registries));
                throw new AssertionError("missing mana infusion input accepted");
            } catch (IllegalArgumentException expected) {
                checks++;
            }
        }

        System.out.println("BOTANIA_COMPATIBILITY_PASS " + tested + " types; " + checks + " checks");
    }

    @FunctionalInterface
    private interface Inputs {
        void apply(List<HoveredIngredient> inputs);
    }

    @FunctionalInterface
    private interface Outputs {
        void apply(List<HoveredIngredient> outputs);
    }

    @FunctionalInterface
    private interface Fields {
        void apply(String[] fields);
    }

    private static void expectFailure(String label, RecipeSnippetGenerator.Type type, Inputs inputs, Outputs outputs,
                                      Fields fields, String messagePart) {
        List<HoveredIngredient> in = empty();
        List<HoveredIngredient> out = emptyOutputs();
        String[] values = new String[24];
        Arrays.fill(values, "");
        inputs.apply(in);
        outputs.apply(out);
        fields.apply(values);
        var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        try {
            BotaniaRecipeCompatibility.create(new NativeRecipeJson.Request(type, in, out, new double[32], 200, 0,
                    List.of(), 5, 1, new String[7], new String[12], values, new double[32], registries));
            throw new AssertionError("accepted invalid form: " + label);
        } catch (IllegalArgumentException expected) {
            checks++;
            check(expected.getMessage() == null || expected.getMessage().contains(messagePart),
                    "validation message: " + label + " -> " + expected.getMessage());
        }
    }
}
