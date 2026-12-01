package cn.howxu.kubejshandcopy;

import net.minecraft.network.chat.Component;

import java.util.Locale;

/**
 * Player-facing text. The Chinese pattern is the wording Chinese clients already had, and the
 * fallback when a language file is not loaded. English clients resolve the same key from en_us.
 */
final class PlayerText {
    private PlayerText() {
    }

    static String tr(String pattern, Object... args) {
        String key = "screen.kubejs_hand_copy.t." + Integer.toUnsignedString(pattern.hashCode());
        String translated = Component.translatableWithFallback(key, pattern).getString();
        if (args == null || args.length == 0) return translated;
        String format = translated.replace("%", "%%").replace("%%s", "%s");
        return String.format(Locale.ROOT, format, args);
    }
}
