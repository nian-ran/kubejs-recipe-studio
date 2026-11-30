package net.minecraft.client.gui;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/** Software target for the production graph-card drawing calls, without launching Minecraft. */
public final class GuiGraphics {
    public record Rect(int x, int y, int width, int height) {
        public boolean overlaps(Rect other) {
            return x < other.x + other.width && x + width > other.x
                    && y < other.y + other.height && y + height > other.y;
        }
    }
    public record Label(String text, Rect bounds, int color) { }
    public record Fill(Rect bounds, int color) { }
    public final List<Label> labels = new ArrayList<>();
    public final List<Fill> fills = new ArrayList<>();
    public final BufferedImage image;
    private final Graphics2D graphics;

    public GuiGraphics(int width, int height) {
        image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        graphics = image.createGraphics();
        graphics.setFont(new java.awt.Font("Microsoft YaHei", java.awt.Font.PLAIN, 9));
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
    }
    public void fill(int x1, int y1, int x2, int y2, int color) {
        fills.add(new Fill(new Rect(x1, y1, x2 - x1, y2 - y1), color));
        graphics.setColor(new Color(color, true));
        graphics.fillRect(x1, y1, x2 - x1, y2 - y1);
    }
    public void renderOutline(int x, int y, int width, int height, int color) {
        fill(x, y, x + width, y + 1, color);
        fill(x, y + height - 1, x + width, y + height, color);
        fill(x, y, x + 1, y + height, color);
        fill(x + width - 1, y, x + width, y + height, color);
    }
    public int drawString(Font font, String value, int x, int y, int color, boolean shadow) {
        labels.add(new Label(value, new Rect(x, y, font.width(value), 9), color));
        graphics.setColor(new Color(color, true));
        int cursor = x;
        for (int index = 0; index < value.length();) {
            int code = value.codePointAt(index);
            String glyph = new String(Character.toChars(code));
            graphics.drawString(glyph, cursor, y + 8);
            cursor += font.width(glyph);
            index += Character.charCount(code);
        }
        return cursor;
    }
    public void blit(BufferedImage texture, int x, int y, int width, int height,
                     int sourceX, int sourceY, int sourceWidth, int sourceHeight) {
        graphics.drawImage(texture, x, y, x + width, y + height,
                sourceX, sourceY, sourceX + sourceWidth, sourceY + sourceHeight, null);
    }
}
