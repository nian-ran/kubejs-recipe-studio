package cn.howxu.kubejshandcopy;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.TypeAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.mojang.serialization.JsonOps;
import net.minecraft.client.Minecraft;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.fml.ModList;

import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class CurrentRecipeReader {
    private static final TypeAdapter<JsonElement> JSON_ADAPTER = new Gson().getAdapter(JsonElement.class);

    public record Entry(String id, String type, String outputName, RecipeHolder<?> holder,
                        RegistryAccess registryAccess, MinecraftServer sourceServer, boolean kubeJsOrigin) {
        public boolean serverSource() {
            return sourceServer != null;
        }

        public String sourceLabel() {
            return kubeJsOrigin ? PlayerText.tr("KubeJS 新增或修改的最终生效配方") : PlayerText.tr("JEI 选择的当前生效配方");
        }
    }

    public record EncodedEntry(Entry entry, JsonObject json, String error,
                               RecipeDependencyModel.Definition runtimeDefinition) {
        public EncodedEntry(Entry entry, JsonObject json, String error) { this(entry, json, error, null); }
    }

    private CurrentRecipeReader() {
    }

    public static CompletableFuture<List<Entry>> readAllAsync() {
        Minecraft minecraft = Minecraft.getInstance();
        CompletableFuture<List<Entry>> result = new CompletableFuture<>();
        minecraft.execute(() -> {
            try {
                if (minecraft.getConnection() == null) {
                    throw new IllegalStateException(PlayerText.tr("请先进入世界，再读取当前生效的配方。"));
                }
                if (!ModList.get().isLoaded("kubejs")) {
                    throw new IllegalStateException(PlayerText.tr("未安装 KubeJS，没有可读取的 KubeJS 配方修改记录。"));
                }
                MinecraftServer server = minecraft.getSingleplayerServer();
                if (server != null) {
                    if (server.isStopped()) throw new IllegalStateException(PlayerText.tr("单机服务器已关闭，请重新进入世界。"));
                    completeFrom(server.submit(() -> snapshot(server.getRecipeManager(), server.registryAccess(), server)), result);
                } else {
                    throw new IllegalStateException(PlayerText.tr("远程服务器未提供 KubeJS 修改来源，无法精确筛选。"));
                }
            } catch (RuntimeException exception) {
                result.completeExceptionally(exception);
            }
        });
        return result;
    }

    public static CompletableFuture<JsonObject> serializeAsync(Entry entry) {
        return onSourceThread(entry, () -> encode(entry));
    }

    public static CompletableFuture<Entry> readByIdAsync(ResourceLocation id) {
        Minecraft minecraft = Minecraft.getInstance();
        CompletableFuture<Entry> result = new CompletableFuture<>();
        minecraft.execute(() -> {
            try {
                MinecraftServer server = minecraft.getSingleplayerServer();
                if (server != null) {
                    if (server.isStopped()) throw new IllegalStateException("单机服务器已关闭，请重新进入世界。");
                    completeFrom(server.submit(() -> {
                        RecipeHolder<?> holder = server.getRecipeManager().byKey(id).orElseThrow(
                                () -> new IllegalArgumentException(PlayerText.tr("当前世界找不到配方：%s", id)));
                        return createEntry(holder, server.registryAccess(), server, false);
                    }), result);
                } else if (minecraft.level != null) {
                    RecipeHolder<?> holder = minecraft.level.getRecipeManager().byKey(id).orElseThrow(
                            () -> new IllegalArgumentException(PlayerText.tr("当前世界找不到配方：%s", id)));
                    result.complete(createEntry(holder, minecraft.level.registryAccess(), null, false));
                } else {
                    throw new IllegalStateException(PlayerText.tr("请先进入世界，再选择要编辑的配方。"));
                }
            } catch (RuntimeException exception) {
                result.completeExceptionally(exception);
            }
        });
        return result;
    }

    public static CompletableFuture<List<EncodedEntry>> encodeAllAsync(List<Entry> recipes) {
        List<Entry> snapshot = List.copyOf(recipes);
        if (snapshot.isEmpty()) return CompletableFuture.completedFuture(List.of());
        Entry first = snapshot.getFirst();
        return onSourceThread(first, () -> {
            List<EncodedEntry> encoded = new ArrayList<>();
            RecipeManager manager = first.sourceServer().getRecipeManager();
            Set<String> tracked = trackedIds(manager);
            for (Entry entry : snapshot) {
                try {
                    RecipeHolder<?> current = manager.byKey(ResourceLocation.parse(entry.id())).orElse(null);
                    if (entry.sourceServer() != first.sourceServer() || !tracked.contains(entry.id())
                            || current == null || current.value() != entry.holder().value()) {
                        throw new IllegalStateException(PlayerText.tr("配方已重新加载，请刷新配方图。"));
                    }
                    try {
                        JsonObject json = encode(entry);
                        boolean needInputs = true, needOutputs = true;
                        try {
                            RecipeDependencyModel.Definition projected = RecipeDependencyModel.fromJson(entry.id(), entry.type(), json);
                            needInputs = needsRuntimeMaterials(projected.inputs());
                            needOutputs = needsRuntimeMaterials(projected.outputs());
                        } catch (RuntimeException ignored) { }
                        RecipeDependencyModel.Definition runtimeDefinition = needInputs || needOutputs
                                ? runtimeDefinition(entry, needInputs, needOutputs) : null;
                        encoded.add(new EncodedEntry(entry, json, "", runtimeDefinition));
                    } catch (RuntimeException exception) {
                        encoded.add(new EncodedEntry(entry, null, detail(exception), runtimeDefinition(entry, true, true)));
                    }
                } catch (RuntimeException exception) {
                    encoded.add(new EncodedEntry(entry, null, detail(exception)));
                }
            }
            return List.copyOf(encoded);
        });
    }

    /** Snapshot only on the recipe's source thread, before handing immutable materials to the UI. */
    private static boolean needsRuntimeMaterials(List<RecipeDependencyModel.Material> materials) {
        for (RecipeDependencyModel.Material material : materials) {
            RecipeDependencyModel.Material display = RecipeDependencyModel.displayRepresentative(material);
            if (display != null && display.kind() != RecipeDependencyModel.Kind.UNKNOWN) return false;
        }
        return true;
    }

    private static RecipeDependencyModel.Definition runtimeDefinition(Entry entry, boolean includeInputs, boolean includeOutputs) {
        Recipe<?> recipe = entry.holder().value();
        List<RecipeDependencyModel.Material> inputs = new ArrayList<>();
        List<RecipeDependencyModel.Material> outputs = new ArrayList<>();
        List<String> notes = new ArrayList<>();
        RecipeDependencyModel.Material displayMaterial = null;
        if (includeInputs) try {
            for (var ingredient : recipe.getIngredients()) {
                List<RecipeDependencyModel.Material> choices = new ArrayList<>();
                for (ItemStack stack : ingredient.getItems()) {
                    if (stack != null && !stack.isEmpty()) choices.add(runtimeMaterial(stack, entry.registryAccess()));
                }
                if (choices.size() == 1) inputs.add(choices.getFirst());
                else if (!choices.isEmpty()) {
                    RecipeDependencyModel.Material first = choices.getFirst();
                    inputs.add(new RecipeDependencyModel.Material(RecipeDependencyModel.Kind.ITEM, first.id(),
                            false, 1, 1, choices, ""));
                }
            }
        } catch (RuntimeException exception) {
            notes.add(PlayerText.tr("运行时原料列表不可用：%s", detail(exception)));
        }
        if (includeOutputs) try {
            ItemStack output = recipe.getResultItem(entry.registryAccess());
            if (output != null && !output.isEmpty()) {
                RecipeDependencyModel.Material material = runtimeMaterial(output, entry.registryAccess());
                if (recipe.isSpecial()) displayMaterial = material;
                else outputs.add(material);
            }
        } catch (RuntimeException exception) {
            notes.add(PlayerText.tr("运行时产物不可用：%s", detail(exception)));
        }
        return new RecipeDependencyModel.Definition(entry.id(), entry.type(), inputs, outputs,
                String.join("；", notes), displayMaterial);
    }

    private static RecipeDependencyModel.Material runtimeMaterial(ItemStack stack, RegistryAccess registries) {
        String constraint = "";
        try {
            JsonElement encoded = ItemStack.CODEC.encodeStart(registries.createSerializationContext(JsonOps.INSTANCE), stack)
                    .result().orElse(null);
            if (encoded != null && encoded.isJsonObject() && encoded.getAsJsonObject().has("components")) {
                JsonObject components = new JsonObject();
                components.add("components", encoded.getAsJsonObject().get("components").deepCopy());
                constraint = components.toString();
            }
        } catch (RuntimeException ignored) {
            // The registered item and count remain useful if an individual component codec fails.
        }
        return new RecipeDependencyModel.Material(RecipeDependencyModel.Kind.ITEM,
                BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), false, stack.getCount(), 1, constraint);
    }

    private static JsonObject encode(Entry entry) {
        if (entry.sourceServer() != null) {
            JsonObject captured = KubeJSRecipeOrigins.recipeJson(entry.sourceServer().getRecipeManager(), entry.id()).orElse(null);
            if (captured != null) return captured;
        }
        try {
            JsonElement encoded = Recipe.CODEC.encodeStart(
                    entry.registryAccess().createSerializationContext(JsonOps.INSTANCE), entry.holder().value())
                    .getOrThrow(message -> new IllegalArgumentException(PlayerText.tr("配方无法序列化：%s", message)));
            if (!encoded.isJsonObject()) throw new IllegalArgumentException(PlayerText.tr("配方序列化结果不是 JSON 对象。"));
            return encoded.getAsJsonObject();
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException(PlayerText.tr("无法读取配方 %s：%s", entry.id(), detail(exception)), exception);
        }
    }

    public static CompletableFuture<JsonObject> validateJsonAsync(String text, Entry original) {
        return onSourceThread(original, () -> {
            JsonObject json = parseStrictObject(text);
            try {
                Recipe.CODEC.parse(original.registryAccess().createSerializationContext(JsonOps.INSTANCE), json)
                        .getOrThrow(message -> new IllegalArgumentException(PlayerText.tr("配方格式无效：%s", message)));
            } catch (RuntimeException exception) {
                throw new IllegalArgumentException(PlayerText.tr("配方验证失败：%s", detail(exception)), exception);
            }
            return json;
        });
    }

    private static List<Entry> snapshot(RecipeManager manager, RegistryAccess registries, MinecraftServer server) {
        Set<String> tracked = trackedIds(manager);
        List<Entry> entries = new ArrayList<>();
        for (RecipeHolder<?> holder : manager.getRecipes()) {
            if (!tracked.contains(holder.id().toString())) continue;
            Recipe<?> recipe = holder.value();
            String type;
            try {
                ResourceLocation serializer = BuiltInRegistries.RECIPE_SERIALIZER.getKey(recipe.getSerializer());
                type = serializer == null ? "unknown:recipe_serializer" : serializer.toString();
            } catch (RuntimeException exception) {
                type = "unknown:recipe_serializer";
            }
            String outputName;
            try {
                ItemStack output = recipe.getResultItem(registries);
                outputName = output == null || output.isEmpty() ? "无固定物品输出"
                        : output.getHoverName().getString() + " [" + BuiltInRegistries.ITEM.getKey(output.getItem()) + "]";
            } catch (RuntimeException exception) {
                outputName = "物品输出信息不可用";
            }
            entries.add(new Entry(holder.id().toString(), type, outputName, holder, registries, server, true));
        }
        entries.sort(Comparator.comparing(Entry::id));
        return List.copyOf(entries);
    }

    private static Set<String> trackedIds(RecipeManager manager) {
        var snapshot = KubeJSRecipeOrigins.snapshot(manager);
        if (snapshot.isPresent()) return snapshot.get();

        // KubeJS only creates RecipesKubeEvent when at least one ServerEvents.recipes
        // listener is registered. With no recipe scripts, the missing snapshot means
        // there were no script-origin recipe edits, not that the reader failed.
        if (!hasKubeJsRecipeListeners()) return Set.of();
        throw new IllegalStateException(PlayerText.tr("KubeJS 配方事件已运行，但没有记录到来源信息；请查看日志中的配方来源捕获警告。"));
    }

    private static boolean hasKubeJsRecipeListeners() {
        try {
            Class<?> serverEvents = Class.forName("dev.latvian.mods.kubejs.plugin.builtin.event.ServerEvents");
            Object recipes = serverEvents.getField("RECIPES").get(null);
            Class<?> scriptType = Class.forName("dev.latvian.mods.kubejs.script.ScriptType");
            Object server = scriptType.getField("SERVER").get(null);
            boolean[] found = {false};
            recipes.getClass().getMethod("forEachListener", scriptType, Consumer.class)
                    .invoke(recipes, server, (Consumer<Object>) listener -> found[0] = true);
            return found[0];
        } catch (ReflectiveOperationException | RuntimeException exception) {
            // If KubeJS internals differ, keep the explicit diagnostic instead of
            // silently presenting an empty tree for a pack with modified recipes.
            return true;
        }
    }

    private static <T> CompletableFuture<T> onSourceThread(Entry entry, Supplier<T> task) {
        if (entry == null) return CompletableFuture.failedFuture(new IllegalArgumentException(PlayerText.tr("请先选择一条配方。")));
        Minecraft minecraft = Minecraft.getInstance();
        CompletableFuture<T> result = new CompletableFuture<>();
        minecraft.execute(() -> {
            try {
                MinecraftServer server = entry.sourceServer();
                if (server != null) {
                    if (minecraft.getSingleplayerServer() != server || server.isStopped()) {
                        throw new IllegalStateException(PlayerText.tr("配方所属世界已关闭或切换，请刷新配方列表。"));
                    }
                    completeFrom(server.submit(() -> {
                        RecipeManager manager = server.getRecipeManager();
                        if (entry.kubeJsOrigin() && !trackedIds(manager).contains(entry.id())) {
                            throw new IllegalStateException(PlayerText.tr("此配方不再属于 KubeJS 修改，请刷新配方树。"));
                        }
                        RecipeHolder<?> current = manager.byKey(ResourceLocation.parse(entry.id())).orElse(null);
                        if (current == null || current.value() != entry.holder().value()) {
                            throw new IllegalStateException(PlayerText.tr("配方已重新加载，请刷新配方树后再编辑。"));
                        }
                        return task.get();
                    }), result);
                } else {
                    if (minecraft.level == null) throw new IllegalStateException(PlayerText.tr("配方所属世界已关闭，请重新进入世界。"));
                    RecipeHolder<?> current = minecraft.level.getRecipeManager()
                            .byKey(ResourceLocation.parse(entry.id())).orElse(null);
                    if (current == null || current.value() != entry.holder().value()) {
                        throw new IllegalStateException(PlayerText.tr("配方已重新加载，请重新从 JEI 选择后再编辑。"));
                    }
                    result.complete(task.get());
                }
            } catch (RuntimeException exception) {
                result.completeExceptionally(exception);
            }
        });
        return result;
    }

    private static Entry createEntry(RecipeHolder<?> holder, RegistryAccess registries,
                                     MinecraftServer server, boolean kubeJsOrigin) {
        Recipe<?> recipe = holder.value();
        String type;
        try {
            ResourceLocation serializer = BuiltInRegistries.RECIPE_SERIALIZER.getKey(recipe.getSerializer());
            type = serializer == null ? "unknown:recipe_serializer" : serializer.toString();
        } catch (RuntimeException exception) {
            type = "unknown:recipe_serializer";
        }
        String outputName;
        try {
            ItemStack output = recipe.getResultItem(registries);
            outputName = output == null || output.isEmpty() ? "无固定物品输出"
                    : output.getHoverName().getString() + " [" + BuiltInRegistries.ITEM.getKey(output.getItem()) + "]";
        } catch (RuntimeException exception) {
            outputName = "物品输出信息不可用";
        }
        if (type.equals("mmcr:machine_recipe")) {
            try {
                String pool = recipe.getClass().getMethod("recipePoolId").invoke(recipe).toString();
                if (MiAddRecipeCompatibility.typeForPool(pool) != null) outputName =
                        MiAddRecipeCompatibility.labelForPool(pool) + " · " + outputName;
            } catch (ReflectiveOperationException | RuntimeException ignored) { }
        }
        return new Entry(holder.id().toString(), type, outputName, holder, registries, server, kubeJsOrigin);
    }

    private static <T> void completeFrom(CompletableFuture<T> source, CompletableFuture<T> target) {
        source.whenComplete((value, failure) -> {
            if (failure == null) target.complete(value);
            else target.completeExceptionally(failure);
        });
    }

    private static JsonObject parseStrictObject(String text) {
        if (text == null || text.isBlank()) throw new IllegalArgumentException(PlayerText.tr("配方 JSON 不能为空。"));
        try (JsonReader reader = new JsonReader(new StringReader(text))) {
            reader.setLenient(false);
            JsonElement parsed = JSON_ADAPTER.read(reader);
            if (parsed == null || !parsed.isJsonObject()) throw new IllegalArgumentException(PlayerText.tr("配方必须是 JSON 对象。"));
            if (reader.peek() != JsonToken.END_DOCUMENT) throw new IllegalArgumentException(PlayerText.tr("JSON 对象后还有多余内容。"));
            return parsed.getAsJsonObject();
        } catch (IOException | RuntimeException exception) {
            throw new IllegalArgumentException(PlayerText.tr("JSON 语法无效：%s", detail(exception)), exception);
        }
    }

    private static String detail(Exception exception) {
        return exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage();
    }
}
