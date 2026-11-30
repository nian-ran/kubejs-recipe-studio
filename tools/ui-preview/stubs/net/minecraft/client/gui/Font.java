package net.minecraft.client.gui;

/** Conservative Minecraft-sized advances for offscreen layout checks. */
public final class Font {
    public int width(String value) {
        return value.codePoints().map(code -> code == ' ' ? 4 : code > 0x2FF ? 9 : 6).sum();
    }
    public String plainSubstrByWidth(String value, int maximum) {
        int end = 0, used = 0;
        while (end < value.length()) {
            int code = value.codePointAt(end);
            int advance = width(new String(Character.toChars(code)));
            if (used + advance > maximum) break;
            used += advance;
            end += Character.charCount(code);
        }
        return value.substring(0, end);
    }
}
