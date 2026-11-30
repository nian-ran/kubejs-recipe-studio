package cn.howxu.kubejshandcopy;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;

public final class RecipeTypeViewConfig {
    public record State(boolean favoritesOnly, Set<String> collapsedGroups, List<String> recentTypes) {
        public State {
            collapsedGroups = Set.copyOf(collapsedGroups);
            recentTypes = List.copyOf(recentTypes);
        }
    }

    private static final String FAVORITES_ONLY = "favorites_only";
    private static final String COLLAPSED_GROUPS = "collapsed_groups";
    private static final String RECENT_TYPES = "recent_types";
    private static final Properties PROPERTIES = new Properties();
    private static Path loadedPath;

    private RecipeTypeViewConfig() {
    }

    public static synchronized State load(Path gameDirectory) {
        Path path = configPath(gameDirectory);
        loadIfNeeded(path);
        Set<String> collapsed = new LinkedHashSet<>();
        String stored = PROPERTIES.getProperty(COLLAPSED_GROUPS, "");
        for (String group : stored.split(",")) {
            String value = group.trim();
            if (!value.isEmpty()) collapsed.add(value);
        }
        List<String> recentTypes = java.util.Arrays.stream(PROPERTIES.getProperty(RECENT_TYPES, "").split(","))
                .map(String::trim).filter(value -> !value.isEmpty()).distinct().limit(6).toList();
        return new State(Boolean.parseBoolean(PROPERTIES.getProperty(FAVORITES_ONLY, "false")), collapsed, recentTypes);
    }

    public static synchronized void saveFavoritesOnly(Path gameDirectory, boolean favoritesOnly) {
        loadIfNeeded(configPath(gameDirectory));
        PROPERTIES.setProperty(FAVORITES_ONLY, Boolean.toString(favoritesOnly));
        save();
    }

    public static synchronized void saveCollapsedGroups(Path gameDirectory, Set<String> collapsedGroups) {
        loadIfNeeded(configPath(gameDirectory));
        String value = collapsedGroups.stream().filter(group -> group != null && !group.isBlank())
                .sorted().collect(Collectors.joining(","));
        if (value.isEmpty()) PROPERTIES.remove(COLLAPSED_GROUPS);
        else PROPERTIES.setProperty(COLLAPSED_GROUPS, value);
        save();
    }

    public static synchronized void saveRecentTypes(Path gameDirectory, List<String> recentTypes) {
        loadIfNeeded(configPath(gameDirectory));
        String value = recentTypes.stream().filter(type -> type != null && !type.isBlank())
                .distinct().limit(6).collect(Collectors.joining(","));
        if (value.isEmpty()) PROPERTIES.remove(RECENT_TYPES);
        else PROPERTIES.setProperty(RECENT_TYPES, value);
        save();
    }

    private static void loadIfNeeded(Path path) {
        if (path.equals(loadedPath)) return;
        PROPERTIES.clear();
        loadedPath = path;
        if (!Files.isRegularFile(path)) return;
        try (InputStream input = Files.newInputStream(path)) {
            PROPERTIES.load(input);
        } catch (IOException | RuntimeException ignored) {
            PROPERTIES.clear();
        }
    }

    private static void save() {
        Path temporary = null;
        try {
            Files.createDirectories(loadedPath.getParent());
            temporary = Files.createTempFile(loadedPath.getParent(), "kjs-hand-copy-types-", ".tmp");
            try (OutputStream output = Files.newOutputStream(temporary)) {
                PROPERTIES.store(output, "KubeJS Recipe Studio recipe type view settings");
            }
            try {
                Files.move(temporary, loadedPath, StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, loadedPath, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException | RuntimeException ignored) {
            // Keep the editor usable when the config directory is read-only.
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException | RuntimeException ignored) {
                    // Leftover temporary files do not affect the saved preferences.
                }
            }
        }
    }

    private static Path configPath(Path gameDirectory) {
        return gameDirectory.toAbsolutePath().normalize().resolve("config")
                .resolve("kubejs_hand_copy_type_view.properties");
    }
}
