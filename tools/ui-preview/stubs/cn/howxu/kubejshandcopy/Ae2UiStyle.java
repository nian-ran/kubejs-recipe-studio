package cn.howxu.kubejshandcopy;

import net.minecraft.client.gui.GuiGraphics;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** Native AE2 texture slices for the preview; colors are supplied from the production source. */
public final class Ae2UiStyle {
    public static int TEXT, SECONDARY, ACCENT;
    private static BufferedImage panel, button, highlighted;
    public static void load(Path root, int text, int secondary, int accent) throws Exception {
        TEXT = text; SECONDARY = secondary; ACCENT = accent;
        panel = ImageIO.read(root.resolve("textures/guis/background.png").toFile());
        button = ImageIO.read(root.resolve("textures/gui/sprites/button.png").toFile());
        highlighted = ImageIO.read(root.resolve("textures/gui/sprites/button_highlighted.png").toFile());
    }
    public static void drawPanelBackground(GuiGraphics graphics, int x, int y, int width, int height) {
        slices(graphics, panel, x, y, width, height, 1, 1, 1);
    }
    public static void drawFlatPanel(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.fill(x, y, x + width, y + height, 0xFF413F54);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, 0xFFF2F2F2);
        graphics.fill(x + 2, y + 2, x + width - 2, y + height - 2, 0xFFCBCCD4);
        graphics.fill(x + 1, y + height - 2, x + width - 1, y + height - 1, 0xFF878FA5);
    }
    public static void drawButtonBackground(GuiGraphics graphics, int x, int y, int width, int height, boolean hovered) {
        slices(graphics, hovered ? highlighted : button, x, y, width, height, 3, 3, 5);
    }
    private static void slices(GuiGraphics graphics, BufferedImage texture, int x, int y, int width, int height,
                               int side, int top, int bottom) {
        int[] dx = {x, x + side, x + width - side, x + width};
        int[] dy = {y, y + top, y + height - bottom, y + height};
        int[] sx = {0, side, texture.getWidth() - side, texture.getWidth()};
        int[] sy = {0, top, texture.getHeight() - bottom, texture.getHeight()};
        for (int row = 0; row < 3; row++) for (int col = 0; col < 3; col++) {
            graphics.blit(texture, dx[col], dy[row], dx[col + 1] - dx[col], dy[row + 1] - dy[row],
                    sx[col], sy[row], sx[col + 1] - sx[col], sy[row + 1] - sy[row]);
        }
    }
}
