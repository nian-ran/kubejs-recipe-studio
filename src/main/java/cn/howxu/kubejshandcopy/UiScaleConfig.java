package cn.howxu.kubejshandcopy;

import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;

public final class UiScaleConfig {
    private static final int MIN_STEP = 7;
    private static final int MAX_STEP = 18;
    private static final int DEFAULT_STEP = 10;
    public static final int MIN_STAGE_WIDTH = 180;
    public static final int MAX_STAGE_WIDTH = 420;
    private static final int DEFAULT_STAGE_WIDTH = 240;
    public static final float MIN_ZOOM = MIN_STEP / 10.0F;
    public static final float MAX_ZOOM = MAX_STEP / 10.0F;
    private static final String ZOOM_KEY = "zoom_step";
    private static final String STAGE_WIDTH_KEY = "stage_width";
    private static final Properties properties = new Properties();
    private static boolean loaded;
    private static int step = DEFAULT_STEP;
    private static int stageWidth = DEFAULT_STAGE_WIDTH;

    private UiScaleConfig() {
    }

    public static synchronized float zoom() {
        loadOnce();
        return step / 10.0F;
    }

    public static synchronized int stageWidth() {
        loadOnce();
        return stageWidth;
    }

    public static synchronized void setStageWidth(int width) {
        loadOnce();
        int clamped = Math.clamp(width, MIN_STAGE_WIDTH, MAX_STAGE_WIDTH);
        if (stageWidth == clamped) return;
        stageWidth = clamped;
        properties.setProperty(STAGE_WIDTH_KEY, Integer.toString(stageWidth));
        save();
    }

    public static synchronized void adjust(int direction) {
        loadOnce();
        if (direction == 0) return;
        setStep(step + Integer.signum(direction));
    }

    public static synchronized void setZoom(float zoom) {
        loadOnce();
        if (!Float.isFinite(zoom)) return;
        setStep(Math.round(Math.clamp(zoom, MIN_ZOOM, MAX_ZOOM) * 10.0F));
    }

    public static synchronized void reset() {
        loadOnce();
        setStep(DEFAULT_STEP);
    }

    private static void loadOnce() {
        if (loaded) return;
        loaded = true;
        try {
            Path path = configPath();
            if (Files.isRegularFile(path)) {
                try (InputStream input = Files.newInputStream(path)) {
                    properties.load(input);
                }
                String stored = properties.getProperty(ZOOM_KEY);
                if (stored != null) step = Math.clamp(Integer.parseInt(stored.trim()), MIN_STEP, MAX_STEP);
                String storedStageWidth = properties.getProperty(STAGE_WIDTH_KEY);
                if (storedStageWidth != null) {
                    stageWidth = Math.clamp(Integer.parseInt(storedStageWidth.trim()),
                            MIN_STAGE_WIDTH, MAX_STAGE_WIDTH);
                }
            }
        } catch (IOException | RuntimeException ignored) {
            step = DEFAULT_STEP;
            stageWidth = DEFAULT_STAGE_WIDTH;
        }
    }

    private static void setStep(int value) {
        step = Math.clamp(value, MIN_STEP, MAX_STEP);
        properties.setProperty(ZOOM_KEY, Integer.toString(step));
        save();
    }

    private static void save() {
        Path temporary = null;
        try {
            Path path = configPath();
            Files.createDirectories(path.getParent());
            temporary = Files.createTempFile(path.getParent(), "kubejs-hand-copy-ui-", ".tmp");
            try (OutputStream output = Files.newOutputStream(temporary)) {
                properties.store(output, "KubeJS Recipe Studio UI settings");
            }
            try {
                Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException | RuntimeException ignored) {
            // A read-only config folder must not interrupt the editor.
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException | RuntimeException ignored) {
                    // The game can continue even if a temporary file cannot be removed.
                }
            }
        }
    }

    private static Path configPath() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("kubejs_hand_copy_ui.properties");
    }
}
