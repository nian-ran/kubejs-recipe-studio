package cn.howxu.kubejshandcopy;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import liedge.limacore.recipe.LimaCustomRecipe;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.lang.reflect.Field;
import java.util.*;

/**
 * Regression for LTX Industries 1.21.1 (0.30.1) native recipe support.
 *
 * <p>Required test classpath: build classes, the NeoForge client artifacts, LimaCore 1.18.0 and LTX
 * Industries 0.30.1. Generated JSON is parsed by the mod's own serializers, then restored to an editor
 * draft and regenerated to prove the form keeps every value.</p>
 */
public final class LtxCompatibilityRegression {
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

    private static int materialKeys(List<HoveredIngredient> values) {
        Set<String> keys = new HashSet<>();
        for (HoveredIngredient value : values) {
            if (value == null) continue;
            if (value.isFluid()) {
                keys.add("F:" + BuiltInRegistries.FLUID.getKey(value.fluidStack().getFluid()));
            } else if (value.isTag()) {
                keys.add("T:" + value.itemTag());
            } else {
                keys.add("I:" + BuiltInRegistries.ITEM.getKey(value.itemStack().getItem()));
            }
        }
        return keys.size();
    }

    private static Item[] catalog() {
        return new Item[]{
                Items.IRON_INGOT, Items.GOLD_INGOT, Items.COPPER_INGOT, Items.DIAMOND,
                Items.EMERALD, Items.REDSTONE, Items.LAPIS_LAZULI, Items.COAL,
                Items.QUARTZ, Items.GLOWSTONE_DUST, Items.BLAZE_POWDER, Items.GUNPOWDER,
                Items.SLIME_BALL, Items.CLAY_BALL, Items.BRICK, Items.NETHERITE_SCRAP};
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

        Map<String, RecipeSerializer<?>> serializers = ltxSerializers();
        Set<String> expectedIds = new HashSet<>();
        for (var limits : LtxRecipeCompatibility.types().values()) expectedIds.add("ltxi:" + limits.path());
        check(serializers.size() == 10, "LTX 1.21.1 exposes ten recipe serializers");
        check(serializers.keySet().equals(expectedIds), "serializer ids match the editor catalog");

        int tested = 0;
        for (var entry : LtxRecipeCompatibility.types().entrySet()) {
            RecipeSnippetGenerator.Type type = entry.getKey();
            var limits = entry.getValue();
            tested++;
            check(AdditionalRecipeCompatibility.supports(type), "additional catalog entry " + type);
            check(AdditionalRecipeCompatibility.typeFor("ltxi:" + limits.path()) == type, "type reverse lookup " + type);
            check(NativeRecipeJson.supports(type), "native routing " + type);
            check(AdditionalRecipeCompatibility.modId(type).equals("ltxi"), "mod group " + type);
            check(!type.isAvailable(), "hidden when LTX is absent " + type);
            check(!type.label().isBlank(), "label " + type);

            List<HoveredIngredient> inputs = empty();
            List<HoveredIngredient> outputs = emptyOutputs();
            double[] outputChances = new double[32];
            double[] inputChances = new double[32];
            Arrays.fill(outputChances, 1.0);
            Arrays.fill(inputChances, 1.0);
            for (int index = 0; index < limits.maxItemsIn(); index++) {
                inputs.set(index, HoveredIngredient.item(new ItemStack(items[index % items.length], 1 + index % 3)));
            }
            for (int index = 0; index < limits.maxFluidsIn(); index++) {
                inputs.set(limits.maxItemsIn() + index, HoveredIngredient.fluid(new FluidStack(
                        index % 2 == 0 ? Fluids.WATER : Fluids.LAVA, 500 + index * 250)));
            }
            for (int index = 0; index < limits.maxItemsOut(); index++) {
                outputs.set(index, HoveredIngredient.item(new ItemStack(items[(index + 5) % items.length], 1 + index % 2)));
            }
            for (int index = 0; index < limits.maxFluidsOut(); index++) {
                outputs.set(limits.maxItemsOut() + index, HoveredIngredient.fluid(new FluidStack(Fluids.WATER, 100 + index * 100)));
            }
            if (type == RecipeSnippetGenerator.Type.LTX_GRINDING) {
                outputChances[1] = 0.25;
                inputChances[0] = 0.0;
            }
            String[] fields = new String[24];
            Arrays.fill(fields, "");
            if (limits.fabricating()) {
                fields[0] = "1234567";
                fields[1] = "test_group";
            } else {
                fields[0] = Integer.toString(limits.defaultTime());
                fields[1] = "";
            }

            var request = new NativeRecipeJson.Request(type, inputs, outputs, outputChances, limits.defaultTime(),
                    0, List.of(), 5, 1, new String[7], new String[12], fields, inputChances, registries);
            JsonObject json = LtxRecipeCompatibility.create(request);
            check(("ltxi:" + limits.path()).equals(json.get("type").getAsString()), "json type " + type);
            if (limits.fabricating()) {
                check(json.has("energy_required") && json.get("energy_required").getAsInt() == 1234567, "energy " + type);
                check(json.has("group") && json.get("group").getAsString().equals("test_group"), "group " + type);
                check(!json.has("craft_time") && !json.has("mode"), "fabricating has no craft fields " + type);
            } else {
                check(!json.has("craft_time"), "default craft time omitted " + type);
                check(!json.has("mode"), "empty mode omitted " + type);
                if (limits.maxItemsIn() == 0) check(!json.has("ingredients"), "empty item list omitted " + type);
                if (limits.maxFluidsIn() == 0) check(!json.has("fluid_ingredients"), "empty fluid list omitted " + type);
                if (limits.maxFluidsOut() == 0) check(!json.has("fluid_results"), "empty result list omitted " + type);
            }
            if (type == RecipeSnippetGenerator.Type.LTX_GRINDING) {
                check(json.getAsJsonArray("ingredients").get(0).getAsJsonObject().get("consume_chance").getAsDouble() == 0.0,
                        "input consume chance");
                check(json.getAsJsonArray("item_results").get(1).getAsJsonObject().get("chance").getAsDouble() == 0.25,
                        "output chance");
                check(json.getAsJsonArray("item_results").get(1).getAsJsonObject().get("priority").getAsString()
                        .equals("secondary"), "secondary result priority");
            }

            RecipeSerializer<?> serializer = serializers.get("ltxi:" + limits.path());
            Codec<?> codec = serializer.codec().codec();
            var parsed = codec.parse(registries.createSerializationContext(JsonOps.INSTANCE), json);
            if (parsed.error().isPresent()) throw new AssertionError(type + ": " + parsed.error().get().message());
            Object decoded = parsed.result().orElseThrow();
            LimaCustomRecipe<?> recipe = (LimaCustomRecipe<?>) decoded;
            check(recipe.getItemIngredients().size() == limits.maxItemsIn(), "native item inputs " + type);
            check(recipe.getFluidIngredients().size() == limits.maxFluidsIn(), "native fluid inputs " + type);
            check(recipe.getItemResults().size() == limits.maxItemsOut(), "native item results " + type);
            check(recipe.getFluidResults().size() == limits.maxFluidsOut(), "native fluid results " + type);
            if (!limits.fabricating()) {
                int craftTime = (int) decoded.getClass().getMethod("getCraftTime").invoke(decoded);
                check(craftTime == limits.defaultTime(), "native default craft time " + type);
                check(decoded.getClass().getMethod("getMode").invoke(decoded) == null, "no recipe mode " + type);
            } else {
                int energy = (int) decoded.getClass().getMethod("getEnergyRequired").invoke(decoded);
                check(energy == 1234567, "native energy " + type);
            }
            if (type == RecipeSnippetGenerator.Type.LTX_GRINDING) {
                check(recipe.getItemIngredients().get(0).getConsumeChance() == 0.0f, "native consume chance");
                check(recipe.getItemResults().get(1).getChance() == 0.25f, "native output chance");
                check(recipe.getItemResults().get(1).getPriority().name().equals("SECONDARY"), "native priority");
            }

            // Lossless form recovery: restore the draft and regenerate the exact same JSON.
            RecipeEditorDraft draft = LtxRecipeCompatibility.recover(json, "test:" + limits.path(), registries);
            check(draft != null && draft.type().equals(type.name()), "draft recovery " + type);
            var restoredIn = empty();
            var restoredOut = emptyOutputs();
            for (int index = 0; index < 81; index++) {
                if (draft.inputs().length > index && draft.inputs()[index] != null)
                    restoredIn.set(index, draft.inputs()[index].restore(registries));
            }
            for (int index = 0; index < 32; index++) {
                if (draft.outputs().length > index && draft.outputs()[index] != null)
                    restoredOut.set(index, draft.outputs()[index].restore(registries));
            }
            JsonObject roundTrip = LtxRecipeCompatibility.create(new NativeRecipeJson.Request(type, restoredIn,
                    restoredOut, draft.outputChances(), 200, 0, List.of(), 5, 1, new String[7], new String[12],
                    draft.ieFields(), draft.miInputChances(), registries));
            check(json.equals(roundTrip), "lossless draft round trip " + type);

            // The graph projection reads the same native JSON the game stores. Repeated materials are merged.
            var definition = RecipeDependencyModel.fromJson("test:" + limits.path(), "ltxi:" + limits.path(), json);
            check(definition.inputs().size() == materialKeys(inputs), "graph inputs " + type);
            check(definition.outputs().size() == materialKeys(outputs), "graph outputs " + type);
            if (!limits.fabricating()) {
                check(definition.note().contains("耗时 " + limits.defaultTime() + " 刻"), "graph duration note " + type);
            }
            if (type == RecipeSnippetGenerator.Type.LTX_GRINDING) {
                var catalyst = definition.inputs().stream().filter(m -> m.chance() == 0).findFirst().orElse(null);
                check(catalyst != null && catalyst.constraint().contains("输入不消耗"), "graph consume chance");
            }

            String id = "kubejs_hand_copy:test_" + limits.path();
            String code = RecipeSnippetGenerator.generateFragment(type, inputs, outputs, outputChances, id,
                    limits.defaultTime(), 0, List.of(), 5, 1.0, new String[7], new String[4], new String[12],
                    fields, inputChances, registries);
            check(code.startsWith("event.custom(") && code.contains(".id('" + id + "')"), "custom code " + type);
            JsonObject staged = JsonParser.parseString(code.substring("event.custom(".length(),
                    code.indexOf(")")).trim()).getAsJsonObject();
            check(json.equals(staged), "staged code keeps the JSON " + type);
            RecipeEditorDraft stagedDraft = RecipeEditorDraftRecovery.recover(type, "", id, null, code, registries);
            check(stagedDraft != null && stagedDraft.type().equals(type.name()), "staged draft recovery " + type);
            check(RecipeEditorDraftRecovery.canRecover(RecipeSnippetGenerator.Type.EXISTING,
                    "ltxi:" + limits.path(), definition), "existing recipe recoverable " + type);
            RecipeEditorDraft existingDraft = RecipeEditorDraftRecovery.recover(RecipeSnippetGenerator.Type.EXISTING,
                    "ltxi:" + limits.path(), id, definition, code, registries);
            check(existingDraft != null && existingDraft.type().equals(type.name()), "existing draft recovery " + type);
            String unpublished = RecipeSnippetGenerator.generateFragment(type, inputs, outputs, outputChances, "",
                    limits.defaultTime(), 0, List.of(), 5, 1.0, new String[7], new String[4], new String[12],
                    fields, inputChances, registries);
            check(unpublished.startsWith("event.custom(") && !unpublished.contains(".id("), "optional id " + type);

            // UI geometry: the same hitboxes drive clicks and drawing.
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
            var formWidth = overlay.getDeclaredMethod("formWidth");
            formWidth.setAccessible(true);
            check((int) inCount.invoke(null) == limits.inputSlots(), "UI input count " + type);
            check((int) outCount.invoke(null) == limits.outputSlots(), "UI output count " + type);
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
            for (int width : new int[]{410, 450, 520, 640, 800}) {
                stageField.set(null, 240);
                panelField.set(null, width + 240);
                List<int[]> rects = new ArrayList<>();
                for (boolean output : new boolean[]{false, true}) {
                    int count = output ? limits.outputSlots() : limits.inputSlots();
                    int size = (int) (output ? outSize.invoke(null) : inSize.invoke(null));
                    for (int index = 0; index < count; index++) {
                        int x = (int) (output ? outX.invoke(null, index) : inX.invoke(null, index));
                        int y = (int) (output ? outY.invoke(null, index) : inY.invoke(null, index));
                        check(x >= 0 && x + size <= width, "slot inside form " + type + " width " + width
                                + " " + (output ? "out" : "in") + index);
                        check(y >= 0 && y + size <= fieldTop - 6, "slot above parameter fields " + type + " width " + width
                                + " " + (output ? "out" : "in") + index);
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
        check(tested == 10, "all ten LTX recipe types checked");

        // 0.30.1's own codecs confirm the editor's minimum and maximum list bounds.
        expectCodecFailure(serializers, registries, "ltxi:grinding", "grinder without ingredients",
                "{\"type\":\"ltxi:grinding\",\"item_results\":[{\"id\":\"minecraft:stone\",\"count\":1}]}");
        expectCodecFailure(serializers, registries, "ltxi:assembling", "seven assembler items",
                "{\"type\":\"ltxi:assembling\",\"ingredients\":["
                        + "{\"item\":\"minecraft:stone\",\"count\":1},{\"item\":\"minecraft:stone\",\"count\":1},"
                        + "{\"item\":\"minecraft:stone\",\"count\":1},{\"item\":\"minecraft:stone\",\"count\":1},"
                        + "{\"item\":\"minecraft:stone\",\"count\":1},{\"item\":\"minecraft:stone\",\"count\":1},"
                        + "{\"item\":\"minecraft:stone\",\"count\":1}],"
                        + "\"item_results\":[{\"id\":\"minecraft:stone\",\"count\":1}]}");
        expectCodecFailure(serializers, registries, "ltxi:geo_synthesis", "one geo fluid",
                "{\"type\":\"ltxi:geo_synthesis\",\"ingredients\":[{\"item\":\"minecraft:stone\",\"count\":1}],"
                        + "\"fluid_ingredients\":[{\"fluid\":\"minecraft:water\",\"amount\":1000}],"
                        + "\"item_results\":[{\"id\":\"minecraft:stone\",\"count\":1}]}");
        expectCodecFailure(serializers, registries, "ltxi:material_fusing", "two fusing results",
                "{\"type\":\"ltxi:material_fusing\",\"ingredients\":[{\"item\":\"minecraft:stone\",\"count\":1}],"
                        + "\"item_results\":[{\"id\":\"minecraft:stone\",\"count\":1},"
                        + "{\"id\":\"minecraft:stone\",\"count\":1}]}");

        // Custom craft time and recipe mode survive generation, parsing and recovery.
        {
            RecipeSnippetGenerator.Type type = RecipeSnippetGenerator.Type.LTX_GRINDING;
            List<HoveredIngredient> inputs = empty();
            List<HoveredIngredient> outputs = emptyOutputs();
            double[] chances = new double[32];
            double[] inputChances = new double[32];
            Arrays.fill(chances, 1.0);
            Arrays.fill(inputChances, 1.0);
            inputs.set(0, HoveredIngredient.item(new ItemStack(Items.IRON_ORE)));
            outputs.set(0, HoveredIngredient.item(new ItemStack(Items.REDSTONE, 2)));
            String[] fields = {"321", "dye_extraction"};
            JsonObject json = LtxRecipeCompatibility.create(new NativeRecipeJson.Request(type, inputs, outputs,
                    chances, 200, 0, List.of(), 5, 1, new String[7], new String[12], fields, inputChances, registries));
            check(json.get("craft_time").getAsInt() == 321, "custom craft time");
            check(json.get("mode").getAsString().equals("ltxi:dye_extraction"), "mode default namespace");
            RecipeEditorDraft draft = LtxRecipeCompatibility.recover(json, "test:mode", registries);
            check(draft != null, "mode draft recovery");
            check(draft.ieFields()[0].equals("321") && draft.ieFields()[1].equals("ltxi:dye_extraction"), "mode fields");
            var restoredIn = empty();
            var restoredOut = emptyOutputs();
            for (int index = 0; index < 32; index++) {
                if (draft.outputs()[index] != null) restoredOut.set(index, draft.outputs()[index].restore(registries));
            }
            for (int index = 0; index < 81; index++) {
                if (draft.inputs()[index] != null) restoredIn.set(index, draft.inputs()[index].restore(registries));
            }
            JsonObject again = LtxRecipeCompatibility.create(new NativeRecipeJson.Request(type, restoredIn,
                    restoredOut, draft.outputChances(), 200, 0, List.of(), 5, 1, new String[7], new String[12],
                    draft.ieFields(), draft.miInputChances(), registries));
            check(json.equals(again), "mode lossless round trip");
        }

        // Item tags stay editable; tag members need datapack loading, so recovery is checked when bound.
        {
            RecipeSnippetGenerator.Type type = RecipeSnippetGenerator.Type.LTX_MATERIAL_FUSING;
            List<HoveredIngredient> inputs = empty();
            List<HoveredIngredient> outputs = emptyOutputs();
            double[] chances = new double[32];
            double[] inputChances = new double[32];
            Arrays.fill(chances, 1.0);
            Arrays.fill(inputChances, 1.0);
            inputs.set(0, HoveredIngredient.tag(new ItemStack(Items.IRON_INGOT, 2), "c:ingots/iron"));
            inputs.set(1, HoveredIngredient.item(new ItemStack(Items.GOLD_INGOT)));
            outputs.set(0, HoveredIngredient.item(new ItemStack(Items.DIAMOND)));
            String[] fields = {"200", ""};
            JsonObject json = LtxRecipeCompatibility.create(new NativeRecipeJson.Request(type, inputs, outputs,
                    chances, 200, 0, List.of(), 5, 1, new String[7], new String[12], fields, inputChances, registries));
            check(json.getAsJsonArray("ingredients").get(0).getAsJsonObject().get("tag").getAsString()
                    .equals("c:ingots/iron"), "tag ingredient");
            check(json.getAsJsonArray("ingredients").get(0).getAsJsonObject().get("count").getAsInt() == 2, "tag count");
            var tagKey = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM,
                    net.minecraft.resources.ResourceLocation.parse("c:ingots/iron"));
            boolean bound = BuiltInRegistries.ITEM.getTag(tagKey).map(set -> set.size() > 0).orElse(false);
            if (bound) {
                RecipeEditorDraft draft = LtxRecipeCompatibility.recover(json, "test:tag", registries);
                check(draft != null, "tag draft recovery");
                check(draft.inputs()[0] != null && draft.inputs()[0].itemTag().equals("c:ingots/iron"), "tag restored");
                var restoredIn = empty();
                var restoredOut = emptyOutputs();
                for (int index = 0; index < 81; index++) {
                    if (draft.inputs()[index] != null) restoredIn.set(index, draft.inputs()[index].restore(registries));
                }
                for (int index = 0; index < 32; index++) {
                    if (draft.outputs()[index] != null) restoredOut.set(index, draft.outputs()[index].restore(registries));
                }
                JsonObject again = LtxRecipeCompatibility.create(new NativeRecipeJson.Request(type, restoredIn,
                        restoredOut, draft.outputChances(), 200, 0, List.of(), 5, 1, new String[7], new String[12],
                        draft.ieFields(), draft.miInputChances(), registries));
                check(json.equals(again), "tag lossless round trip");
            }
        }

        // Invalid forms are rejected before staging.
        expectFailure("missing grinder input",
                RecipeSnippetGenerator.Type.LTX_GRINDING, inputs -> { },
                outputs -> outputs.set(0, HoveredIngredient.item(new ItemStack(Items.IRON_INGOT))), "物品输入");
        expectFailure("one fluid on the geo synthesizer",
                RecipeSnippetGenerator.Type.LTX_GEO_SYNTHESIS, inputs -> {
                    inputs.set(0, HoveredIngredient.item(new ItemStack(Items.STONE)));
                    inputs.set(1, HoveredIngredient.fluid(new FluidStack(Fluids.WATER, 1000)));
                }, outputs -> outputs.set(0, HoveredIngredient.item(new ItemStack(Items.STONE))), "流体输入");
        expectFailure("no result",
                RecipeSnippetGenerator.Type.LTX_ENERGIZING, inputs -> inputs.set(0,
                        HoveredIngredient.item(new ItemStack(Items.IRON_INGOT))), outputs -> { }, "产物");
        expectFailure("fluid in an item slot",
                RecipeSnippetGenerator.Type.LTX_GRINDING, inputs -> inputs.set(0,
                        HoveredIngredient.fluid(new FluidStack(Fluids.WATER, 1000))),
                outputs -> outputs.set(0, HoveredIngredient.item(new ItemStack(Items.IRON_INGOT))), "槽位");
        expectFailure("missing fusing output",
                RecipeSnippetGenerator.Type.LTX_MATERIAL_FUSING, inputs -> inputs.set(0,
                        HoveredIngredient.item(new ItemStack(Items.IRON_INGOT))), outputs -> { }, "物品产物");
        {
            List<HoveredIngredient> inputs = empty();
            List<HoveredIngredient> outputs = emptyOutputs();
            inputs.set(0, HoveredIngredient.item(new ItemStack(Items.IRON_INGOT)));
            outputs.set(0, HoveredIngredient.item(new ItemStack(Items.IRON_INGOT)));
            String[] fields = {"0", ""};
            try {
                LtxRecipeCompatibility.create(new NativeRecipeJson.Request(RecipeSnippetGenerator.Type.LTX_FABRICATING,
                        inputs, outputs, new double[32], 200, 0, List.of(), 5, 1, new String[7], new String[12],
                        fields, new double[32], registries));
                throw new AssertionError("zero fabricating energy accepted");
            } catch (IllegalArgumentException expected) {
                checks++;
                check(expected.getMessage().contains("能量"), "fabricating energy validation");
            }
        }

        System.out.println("LTX_COMPATIBILITY_PASS " + tested + " types; " + checks + " checks");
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
        double[] chances = new double[32];
        double[] inputChances = new double[32];
        Arrays.fill(chances, 1.0);
        Arrays.fill(inputChances, 1.0);
        inputs.apply(in);
        outputs.apply(out);
        var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        String[] fields = {"200", ""};
        try {
            LtxRecipeCompatibility.create(new NativeRecipeJson.Request(type, in, out, chances, 200, 0, List.of(),
                    5, 1, new String[7], new String[12], fields, inputChances, registries));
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

    private static Map<String, RecipeSerializer<?>> ltxSerializers() throws Exception {
        Class<?> serializers = Class.forName("liedge.ltxindustries.registry.game.LTXIRecipeSerializers");
        Field field = serializers.getDeclaredField("SERIALIZERS");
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
