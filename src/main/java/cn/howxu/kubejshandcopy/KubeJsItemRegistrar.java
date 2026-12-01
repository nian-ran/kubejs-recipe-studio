package cn.howxu.kubejshandcopy;

import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** Writes small, self-contained KubeJS startup item registrations for recipe-editor helpers. */
public final class KubeJsItemRegistrar {
    private static final String FILE_NAME = "kubejs_recipe_studio_items.js";
    private static final String MARKER = "// KubeJS Recipe Studio registered item: ";

    public record Registration(String id, Path file, boolean alreadyPresent) { }

    private KubeJsItemRegistrar() { }

    /**
     * Registers a simple KubeJS item. KubeJS registry events only run while the game starts,
     * so callers must tell the player to restart after this succeeds.
     */
    public static Registration register(Path gameDirectory, String requestedId, String displayName) throws IOException {
        ResourceLocation id = normalizeId(requestedId);
        String path = id.getPath();
        String name = displayName == null || displayName.isBlank() ? PlayerText.tr("未完成构件") : displayName.trim();
        Path file = gameDirectory.resolve("kubejs").resolve("startup_scripts").resolve(FILE_NAME);
        Files.createDirectories(file.getParent());

        String existing = Files.isRegularFile(file) ? Files.readString(file, StandardCharsets.UTF_8) : "";
        String marker = MARKER + id;
        if (existing.contains(marker)) return new Registration(id.toString(), file, true);

        String entry = (existing.isBlank() ? "" : "\n\n")
                + marker + "\n"
                + "StartupEvents.registry('item', event => {\n"
                + "    event.create('" + escape(path) + "').displayName('" + escape(name) + "')\n"
                + "})\n";
        Files.writeString(file, entry, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.APPEND);
        return new Registration(id.toString(), file, false);
    }

    private static ResourceLocation normalizeId(String raw) {
        String candidate = raw == null ? "" : raw.trim();
        if (candidate.isEmpty()) throw new IllegalArgumentException(PlayerText.tr("请填写物品 ID，例如 kubejs:incomplete_widget。"));
        if (!candidate.contains(":")) candidate = "kubejs:" + candidate;
        ResourceLocation id = ResourceLocation.tryParse(candidate);
        if (id == null || !id.getNamespace().equals("kubejs")) {
            throw new IllegalArgumentException(PlayerText.tr("注册物品只能使用 kubejs 命名空间，例如 kubejs:incomplete_widget。"));
        }
        return id;
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("'", "\\'");
    }
}
