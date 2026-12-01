package cn.howxu.kubejshandcopy;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.List;

public final class FloatingCopyMenu {
    private static final int ROW_HEIGHT = 20;
    private static final int PANEL_WIDTH = 270;
    private static final int MAX_ROWS = 8;
    private static final int SCROLLER_HEIGHT = 15;
    private static final int SCROLLER_HIT_WIDTH = 13;
    private static final int TEXT = LdlibUiStyle.TEXT;
    private static final int MUTED_TEXT = LdlibUiStyle.SECONDARY;

    private static List<CopyOption> options = List.of();
    private static Screen owner;
    private static int anchorX;
    private static int anchorY;
    private static int lastMouseX;
    private static int lastMouseY;
    private static int scrollOffset;
    private static int cursorIndex = -1;
    private static int left;
    private static int top;
    private static int width;
    private static int height;
    private static int listTop;
    private static int listBottom;
    private static float uiScale = 1.0F;
    private static boolean scrollerDragging;
    private static int scrollerDragOffset;
    private static boolean keyboardNavigation;

    private FloatingCopyMenu() {
    }

    public static void open(Screen screen, List<CopyOption> copyOptions) {
        if (screen == null || copyOptions.isEmpty()) {
            close();
            return;
        }
        owner = screen;
        options = List.copyOf(copyOptions);
        anchorX = lastMouseX;
        anchorY = lastMouseY;
        scrollOffset = 0;
        cursorIndex = findSelectable(0, 1);
        scrollerDragging = false;
        keyboardNavigation = false;
        layout(screen);
    }

    public static boolean isOpen() {
        return owner != null && !options.isEmpty();
    }

    public static void close() {
        options = List.of();
        owner = null;
        scrollOffset = 0;
        cursorIndex = -1;
        scrollerDragging = false;
        keyboardNavigation = false;
    }

    public static void updatePointer(Screen screen, int mouseX, int mouseY) {
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        if (isOpen() && screen != owner) {
            close();
        }
    }

    public static void render(Screen screen, GuiGraphics graphics, int mouseX, int mouseY) {
        if (!isOpen()) {
            return;
        }
        if (screen != owner) {
            close();
            return;
        }

        layout(screen);
        double scaledMouseX = mouseX / uiScale;
        double scaledMouseY = mouseY / uiScale;
        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, 0.0F, 5000.0F);
        graphics.pose().scale(uiScale, uiScale, 1.0F);
        Font font = Minecraft.getInstance().font;
        LdlibUiStyle.drawPanelBackground(graphics, left, top, width, height);
        graphics.fill(left + 5, top + 35, left + width - 5, top + 36, LdlibUiStyle.BOTTOM);
        graphics.fill(left + 5, top + 36, left + width - 5, top + 37, LdlibUiStyle.GRID);
        String titleText = clipped(font, Component.translatable("screen.kubejs_hand_copy.title").getString(), width - 20);
        String hintText = clipped(font, Component.translatable("screen.kubejs_hand_copy.hint").getString(), width - 20);
        graphics.drawString(font, titleText, left + 10, top + 8, TEXT, false);
        graphics.drawString(font, hintText, left + 10, top + 21, MUTED_TEXT, false);

        int visibleRows = visibleRows();
        scrollOffset = Mth.clamp(scrollOffset, 0, Math.max(0, options.size() - visibleRows));
        CopyOption hoveredOption = null;
        for (int row = 0; row < visibleRows; row++) {
            int index = scrollOffset + row;
            if (index >= options.size()) {
                break;
            }
            CopyOption option = options.get(index);
            int rowTop = listTop + row * ROW_HEIGHT;
            if (option.section()) {
                graphics.drawString(font, option.label(), left + 10, rowTop + 6, MUTED_TEXT, false);
                graphics.fill(left + 8, rowTop + ROW_HEIGHT - 1, left + width - 19,
                        rowTop + ROW_HEIGHT, LdlibUiStyle.BOTTOM);
                continue;
            }

            boolean hovered = inside(scaledMouseX, scaledMouseY, left + 5, rowTop + 1,
                    width - 22, ROW_HEIGHT - 2);
            if (hovered) hoveredOption = option;
            boolean highlighted = hovered || keyboardNavigation && index == cursorIndex;
            LdlibUiStyle.drawButtonBackground(graphics, left + 5, rowTop + 1,
                    width - 22, ROW_HEIGHT - 2, highlighted);
            int labelWidth = Math.min(112, Math.max(80, width / 2 - 14));
            String shownLabel = clipped(font, option.label(), labelWidth - 6);
            graphics.drawString(font, shownLabel, left + 10, rowTop + 6,
                    highlighted ? LdlibUiStyle.BUTTON_HOVER_TEXT : labelColor(option.color()), !highlighted);

            int valueX = left + labelWidth + 14;
            int valueWidth = left + width - 32 - valueX;
            LdlibUiStyle.drawButtonLabel(graphics, font, option.value(), valueX - 2, rowTop + 1,
                    Math.max(24, valueWidth + 4), ROW_HEIGHT - 2, highlighted, true, false);
        }

        drawScroller(graphics);
        if (hoveredOption != null) {
            LdlibUiStyle.drawTooltip(graphics, font,
                    Component.literal(hoveredOption.label() + ": " + hoveredOption.value()),
                    (int) scaledMouseX, (int) scaledMouseY, left, top, width, height);
        }

        if (options.size() > visibleRows) {
            String page = (scrollOffset + 1) + "-" + Math.min(options.size(), scrollOffset + visibleRows) + "/" + options.size();
            graphics.drawString(font, page, left + width - font.width(page) - 9, top + height - 14, MUTED_TEXT, false);
        }
        graphics.pose().popPose();
    }

    public static boolean mouseClicked(Screen screen, double mouseX, double mouseY, int button) {
        if (!isOpen()) {
            return false;
        }
        if (screen != owner) {
            close();
            return false;
        }
        layout(screen);
        mouseX /= uiScale;
        mouseY /= uiScale;
        if (mouseX < left || mouseX >= left + width || mouseY < top || mouseY >= top + height) {
            close();
            return false;
        }
        if (button != 0) {
            return true;
        }
        if (handleScrollerClick(mouseX, mouseY)) {
            keyboardNavigation = false;
            return true;
        }

        if (mouseY >= listTop && mouseY < listBottom) {
            int row = (int) ((mouseY - listTop) / ROW_HEIGHT);
            int index = scrollOffset + row;
            if (index >= 0 && index < options.size()) {
                CopyOption option = options.get(index);
                if (!option.section()) {
                    copyOption(option);
                    return true;
                }
            }
        }
        return true;
    }

    public static boolean scroll(Screen screen, double mouseX, double mouseY, double deltaY) {
        if (!isOpen()) {
            return false;
        }
        if (screen != owner) {
            close();
            return false;
        }
        layout(screen);
        mouseX /= uiScale;
        mouseY /= uiScale;
        if (mouseX < left || mouseX >= left + width || mouseY < top || mouseY >= top + height) {
            return false;
        }
        keyboardNavigation = false;
        scrollOffset = Mth.clamp(scrollOffset - (int) Math.signum(deltaY), 0, Math.max(0, options.size() - visibleRows()));
        return true;
    }

    public static boolean keyPressed(Screen screen, int key) {
        if (!isOpen() || screen != owner) return false;
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        if (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN) {
            moveCursor(key == GLFW.GLFW_KEY_UP ? -1 : 1);
            return true;
        }
        if (key == GLFW.GLFW_KEY_PAGE_UP || key == GLFW.GLFW_KEY_PAGE_DOWN) {
            int direction = key == GLFW.GLFW_KEY_PAGE_UP ? -1 : 1;
            for (int step = 0; step < Math.max(1, visibleRows() - 1); step++) moveCursor(direction);
            return true;
        }
        if (key == GLFW.GLFW_KEY_HOME || key == GLFW.GLFW_KEY_END) {
            cursorIndex = findSelectable(key == GLFW.GLFW_KEY_HOME ? 0 : options.size() - 1,
                    key == GLFW.GLFW_KEY_HOME ? 1 : -1);
            keyboardNavigation = true;
            keepCursorVisible();
            return true;
        }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            if (!keyboardNavigation || cursorIndex < 0) cursorIndex = findSelectable(scrollOffset, 1);
            if (cursorIndex >= 0) copyOption(options.get(cursorIndex));
            return true;
        }
        return false;
    }

    private static void moveCursor(int direction) {
        if (!keyboardNavigation) {
            int firstVisible = scrollOffset;
            int lastVisible = Math.min(options.size() - 1, scrollOffset + visibleRows() - 1);
            cursorIndex = findSelectable(direction < 0 ? lastVisible : firstVisible, direction);
            if (cursorIndex >= 0) {
                keyboardNavigation = true;
                keepCursorVisible();
            }
            return;
        }
        int start = cursorIndex < 0 ? (direction < 0 ? options.size() : -1) : cursorIndex;
        int next = findSelectable(start + direction, direction);
        if (next < 0) return;
        cursorIndex = next;
        keyboardNavigation = true;
        keepCursorVisible();
    }

    private static int findSelectable(int start, int direction) {
        for (int index = start; index >= 0 && index < options.size(); index += direction) {
            if (!options.get(index).section()) return index;
        }
        return -1;
    }

    private static void keepCursorVisible() {
        if (cursorIndex < 0) return;
        if (cursorIndex < scrollOffset) scrollOffset = cursorIndex;
        else if (cursorIndex >= scrollOffset + visibleRows()) scrollOffset = cursorIndex - visibleRows() + 1;
        scrollOffset = Mth.clamp(scrollOffset, 0, Math.max(0, options.size() - visibleRows()));
    }

    private static void copyOption(CopyOption option) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.keyboardHandler.setClipboard(option.value());
        if (minecraft.player != null) {
            minecraft.player.displayClientMessage(
                    Component.translatable("screen.kubejs_hand_copy.copied", option.label()), true);
        }
        close();
    }

    public static boolean mouseDragged(Screen screen, double mouseY, int button) {
        if (!isOpen() || screen != owner || button != 0 || !scrollerDragging) return false;
        keyboardNavigation = false;
        moveScroller(mouseY / uiScale);
        return true;
    }

    public static boolean mouseReleased(int button) {
        if (button != 0 || !scrollerDragging) return false;
        scrollerDragging = false;
        return true;
    }

    private static void drawScroller(GuiGraphics graphics) {
        int maxScroll = Math.max(0, options.size() - visibleRows());
        int trackHeight = Math.max(SCROLLER_HEIGHT, listBottom - listTop);
        int travel = trackHeight - SCROLLER_HEIGHT;
        int handleY = listTop;
        if (maxScroll > 0 && travel > 0) {
            handleY += Math.round(travel * (Mth.clamp(scrollOffset, 0, maxScroll) / (float) maxScroll));
        }
        LdlibUiStyle.drawSmallScroller(graphics, scrollerX(), handleY, maxScroll > 0);
    }

    private static boolean handleScrollerClick(double mouseX, double mouseY) {
        int maxScroll = Math.max(0, options.size() - visibleRows());
        if (maxScroll <= 0) return false;
        int trackHeight = Math.max(SCROLLER_HEIGHT, listBottom - listTop);
        if (!inside(mouseX, mouseY, scrollerX() - 3, listTop, SCROLLER_HIT_WIDTH, trackHeight)) return false;

        int travel = trackHeight - SCROLLER_HEIGHT;
        int handleY = listTop + (travel <= 0 ? 0
                : Math.round(travel * (Mth.clamp(scrollOffset, 0, maxScroll) / (float) maxScroll)));
        if (mouseY >= handleY && mouseY < handleY + SCROLLER_HEIGHT) {
            scrollerDragging = true;
            scrollerDragOffset = (int) mouseY - handleY;
        } else {
            int pageStep = Math.max(1, visibleRows() - 1);
            scrollOffset = Mth.clamp(scrollOffset + (mouseY < handleY ? -pageStep : pageStep), 0, maxScroll);
        }
        return true;
    }

    private static void moveScroller(double mouseY) {
        int maxScroll = Math.max(0, options.size() - visibleRows());
        int trackHeight = Math.max(SCROLLER_HEIGHT, listBottom - listTop);
        int travel = trackHeight - SCROLLER_HEIGHT;
        if (maxScroll <= 0 || travel <= 0) {
            scrollOffset = 0;
            return;
        }
        double offset = Mth.clamp(mouseY - scrollerDragOffset - listTop, 0, travel);
        scrollOffset = Mth.clamp((int) Math.round(offset / travel * maxScroll), 0, maxScroll);
    }

    private static int scrollerX() {
        return left + width - 15;
    }

    private static void layout(Screen screen) {
        float fitWidth = Math.max(1.0F, screen.width) / 192.0F;
        float fitHeight = Math.max(1.0F, screen.height) / (74.0F + ROW_HEIGHT);
        uiScale = Math.max(0.01F, Math.min(UiScaleConfig.zoom(), Math.min(fitWidth, fitHeight)));
        int screenWidth = Math.max(1, (int) Math.floor(screen.width / uiScale));
        int screenHeight = Math.max(1, (int) Math.floor(screen.height / uiScale));
        width = Math.min(PANEL_WIDTH, Math.max(1, screenWidth - 12));
        int rows = Math.min(MAX_ROWS, options.size());
        height = Math.min(Math.max(1, screenHeight - 12), 46 + rows * ROW_HEIGHT + 16);
        int panelRows = visibleRows();
        int panelContentHeight = panelRows * ROW_HEIGHT;
        height = Math.min(Math.max(1, screenHeight - 12), 46 + panelContentHeight + 16);

        int scaledAnchorX = Math.round(anchorX / uiScale);
        int scaledAnchorY = Math.round(anchorY / uiScale);
        left = scaledAnchorX + 18;
        if (left + width > screenWidth - 5) {
            left = scaledAnchorX - width - 18;
        }
        left = Mth.clamp(left, 5, Math.max(5, screenWidth - width - 5));

        top = scaledAnchorY - 8;
        if (top + height > screenHeight - 5) {
            top = screenHeight - height - 5;
        }
        top = Mth.clamp(top, 5, Math.max(5, screenHeight - height - 5));
        listTop = top + 38;
        listBottom = Math.min(top + height - 16, listTop + panelContentHeight);
    }

    private static int visibleRows() {
        int max = Math.min(MAX_ROWS, options.size());
        return Math.max(1, Math.min(max, Math.max(1, (height - 62) / ROW_HEIGHT)));
    }

    private static int labelColor(int original) {
        return switch (original) {
            case 0xFF55FF55 -> 0xFF275C3C;
            case 0xFFFFFF55 -> 0xFF74551E;
            case 0xFF55FFFF -> 0xFF285E70;
            case 0xFFFF55FF -> 0xFF6D416E;
            default -> TEXT;
        };
    }

    private static String clipped(Font font, String value, int maxWidth) {
        if (font.width(value) <= maxWidth) {
            return value;
        }
        return font.plainSubstrByWidth(value, Math.max(0, maxWidth - font.width("…"))) + "…";
    }

    private static boolean inside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }
}
