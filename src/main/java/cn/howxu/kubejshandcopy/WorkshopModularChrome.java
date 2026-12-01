package cn.howxu.kubejshandcopy;

import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.appliedenergistics.yoga.YogaPositionType;

/**
 * Draws the workshop window chrome with LDLib2 ModularUI widgets over the existing
 * inventory / JEI / recipe-GUI host screen. The UI is rendered inside
 * {@link RecipeCreatorOverlay}'s {@code ScreenEvent.Render.Post} pose and never
 * calls {@code setScreen} or {@code addRenderableWidget}.
 */
final class WorkshopModularChrome {
    private static final int HEADER_Y = 8;
    private static final int HEADER_HEIGHT = 26;
    private static final int TREE_WIDTH = 86;
    private static final int BACK_WIDTH = 76;
    private static final int CLOSE_WIDTH = 28;
    private static final int CLEAR_WIDTH = 42;
    private static final int ZOOM_WIDTH = 32;
    private static final int ZOOM_RESET_WIDTH = 50;
    private static final int SEPARATOR_Y = 40;

    private ModularUI modularUI;
    private UIElement window;
    private UIElement separator;
    private Label title;
    private Button treeButton;
    private Button backButton;
    private Button mbd2Button;
    private Button clearButton;
    private Button fullscreenButton;
    private Button zoomOutButton;
    private Button zoomResetButton;
    private Button zoomInButton;
    private Button closeButton;
    private WorkshopTypeListPanel typeList = new WorkshopTypeListPanel();
    private WorkshopToastPanel toast = new WorkshopToastPanel();
    private WorkshopStagingPanel staging = new WorkshopStagingPanel();
    private WorkshopEditorPanel editor = new WorkshopEditorPanel();
    private WorkshopInsertPanel insert = new WorkshopInsertPanel();
    private WorkshopTreePanel treePanel = new WorkshopTreePanel();
    private WorkshopPickerPanels pickers = new WorkshopPickerPanels();
    private int lastScreenWidth;
    private int lastScreenHeight;
    private int lastPanelWidth;
    private int lastPanelHeight;
    private String lastTitle = "";
    private String lastZoom = "";
    private String lastBack = "";
    private int lastTreeX = Integer.MIN_VALUE;
    private int lastBackX = Integer.MIN_VALUE;
    private int lastClearX = Integer.MIN_VALUE;
    private int lastFullscreenX = Integer.MIN_VALUE;
    private int lastFullscreenW = Integer.MIN_VALUE;
    private int lastZoomOutX = Integer.MIN_VALUE;
    private int lastZoomResetX = Integer.MIN_VALUE;
    private int lastZoomInX = Integer.MIN_VALUE;
    private int lastCloseX = Integer.MIN_VALUE;

    void render(GuiGraphics graphics, int screenMouseX, int screenMouseY, float partialTick,
                int scaledScreenWidth, int scaledScreenHeight, int panelWidth, int panelHeight) {
        ensureUi(scaledScreenWidth, scaledScreenHeight, panelWidth, panelHeight);
        if (modularUI == null) {
            return;
        }
        syncWidgets(panelWidth, panelHeight);
        modularUI.setTickWhileRending(true);
        modularUI.getWidget().render(graphics, screenMouseX, screenMouseY, partialTick);
    }

    boolean mouseClickedLocal(double localX, double localY, int button) {
        if (modularUI == null) {
            return false;
        }
        modularUI.refreshHoveredElement((float) localX, (float) localY);
        return modularUI.getWidget().mouseClicked(localX, localY, button);
    }

    boolean mouseReleasedLocal(double localX, double localY, int button) {
        if (modularUI == null) {
            return false;
        }
        modularUI.refreshHoveredElement((float) localX, (float) localY);
        return modularUI.getWidget().mouseReleased(localX, localY, button);
    }

    boolean mouseDraggedLocal(double localX, double localY, int button, double dragX, double dragY) {
        if (modularUI == null) {
            return false;
        }
        modularUI.refreshHoveredElement((float) localX, (float) localY);
        return modularUI.getWidget().mouseDragged(localX, localY, button, dragX, dragY);
    }

    boolean mouseScrolledLocal(double localX, double localY, double deltaY) {
        if (modularUI == null) {
            return false;
        }
        modularUI.refreshHoveredElement((float) localX, (float) localY);
        return modularUI.getWidget().mouseScrolled(localX, localY, 0.0, deltaY);
    }

    boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return modularUI != null && modularUI.getWidget().keyPressed(keyCode, scanCode, modifiers);
    }

    boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        return modularUI != null && modularUI.getWidget().keyReleased(keyCode, scanCode, modifiers);
    }

    boolean charTyped(char codePoint, int modifiers) {
        return modularUI != null && modularUI.getWidget().charTyped(codePoint, modifiers);
    }

    void blurTypeSearch() {
        typeList.blurSearch();
    }

    void focusTypeSearch() {
        typeList.focusSearch();
    }

    void blurEditorFields() {
        editor.blurFields();
        insert.blurFields();
        treePanel.blurFields();
        pickers.blurFields();
    }

    void release() {
        if (modularUI != null) {
            modularUI.onRemoved();
        }
        modularUI = null;
        window = null;
        separator = null;
        title = null;
        treeButton = null;
        backButton = null;
        mbd2Button = null;
        clearButton = null;
        fullscreenButton = null;
        zoomOutButton = null;
        zoomResetButton = null;
        zoomInButton = null;
        closeButton = null;
        resetLayoutCaches();
        // onRemoved() releases each widget's visual layer. Reusing the same
        // panel instances (and their `built` flag) left the next window empty
        // because attach() skipped re-parenting into the new tree.
        typeList = new WorkshopTypeListPanel();
        toast = new WorkshopToastPanel();
        staging = new WorkshopStagingPanel();
        editor = new WorkshopEditorPanel();
        insert = new WorkshopInsertPanel();
        treePanel = new WorkshopTreePanel();
        pickers = new WorkshopPickerPanels();
        RecipeCreatorOverlay.resetLdlibFocus();
    }

    private void resetLayoutCaches() {
        lastScreenWidth = 0;
        lastScreenHeight = 0;
        lastPanelWidth = 0;
        lastPanelHeight = 0;
        lastTitle = "";
        lastZoom = "";
        lastBack = "";
        lastTreeX = Integer.MIN_VALUE;
        lastBackX = Integer.MIN_VALUE;
        lastClearX = Integer.MIN_VALUE;
        lastFullscreenX = Integer.MIN_VALUE;
        lastFullscreenW = Integer.MIN_VALUE;
        lastZoomOutX = Integer.MIN_VALUE;
        lastZoomResetX = Integer.MIN_VALUE;
        lastZoomInX = Integer.MIN_VALUE;
        lastCloseX = Integer.MIN_VALUE;
    }

    private void ensureUi(int scaledScreenWidth, int scaledScreenHeight, int panelWidth, int panelHeight) {
        if (modularUI == null) {
            build();
        }
        if (modularUI == null) {
            return;
        }
        if (lastScreenWidth != scaledScreenWidth || lastScreenHeight != scaledScreenHeight
                || lastPanelWidth != panelWidth || lastPanelHeight != panelHeight) {
            lastScreenWidth = scaledScreenWidth;
            lastScreenHeight = scaledScreenHeight;
            lastPanelWidth = panelWidth;
            lastPanelHeight = panelHeight;
            window.layout(layout -> layout
                    .positionType(YogaPositionType.ABSOLUTE)
                    .left(0)
                    .top(0)
                    .width(panelWidth)
                    .height(panelHeight));
            modularUI.init(scaledScreenWidth, scaledScreenHeight);
        }
    }

    private void build() {
        window = new UIElement()
                .setAllowHitTest(false)
                .layout(layout -> layout
                        .positionType(YogaPositionType.ABSOLUTE)
                        .left(0)
                        .top(0)
                        .width(100)
                        .height(100))
                .style(style -> style.background(LdlibUiStyle.windowTexture()));

        separator = new UIElement()
                .setAllowHitTest(false)
                .layout(layout -> layout
                        .positionType(YogaPositionType.ABSOLUTE)
                        .left(8)
                        .top(SEPARATOR_Y)
                        .width(84)
                        .height(1))
                .style(style -> style.background(new ColorRectTexture(0xFF3A3A3A)));
        window.addChild(separator);

        title = new Label();
        title.setAllowHitTest(false);
        window.addChild(title);

        treeButton = headerButton(TREE_WIDTH, this::onTree);
        backButton = headerButton(BACK_WIDTH, RecipeCreatorOverlay::chromeGoBack);
        mbd2Button = headerButton(BACK_WIDTH, RecipeCreatorOverlay::chromeOpenMbd2);
        mbd2Button.setText("MBD2");
        clearButton = headerButton(CLEAR_WIDTH, RecipeCreatorOverlay::chromeClear);
        clearButton.setText(RecipeCreatorOverlay.chromeText("header.clear"));
        fullscreenButton = headerButton(90, RecipeCreatorOverlay::chromeToggleFullscreen);
        fullscreenButton.setText(RecipeCreatorOverlay.chromeText("header.fullscreen_canvas"));
        zoomOutButton = headerButton(ZOOM_WIDTH, RecipeCreatorOverlay::chromeZoomOut);
        zoomOutButton.setText("−");
        zoomResetButton = headerButton(ZOOM_RESET_WIDTH, RecipeCreatorOverlay::chromeZoomReset);
        zoomInButton = headerButton(ZOOM_WIDTH, RecipeCreatorOverlay::chromeZoomIn);
        zoomInButton.setText("+");
        closeButton = headerButton(CLOSE_WIDTH, RecipeCreatorOverlay::chromeClose);
        closeButton.setText("×");

        window.addChild(treeButton);
        window.addChild(backButton);
        window.addChild(mbd2Button);
        window.addChild(clearButton);
        window.addChild(fullscreenButton);
        window.addChild(zoomOutButton);
        window.addChild(zoomResetButton);
        window.addChild(zoomInButton);
        window.addChild(closeButton);
        typeList.attach(window);
        staging.attach(window);
        editor.attach(window);
        insert.attach(window);
        treePanel.attach(window);
        toast.attach(window);
        pickers.attach(window);

        UIElement root = new UIElement()
                .setAllowHitTest(false)
                .layout(layout -> layout.widthPercent(100).heightPercent(100));
        root.addChild(window);
        modularUI = ModularUI.of(UI.of(root));
    }

    private Button headerButton(int width, Runnable action) {
        Button button = new Button();
        LdlibUiStyle.applyButtonStyle(button);
        button.layout(layout -> layout
                .positionType(YogaPositionType.ABSOLUTE)
                .top(HEADER_Y)
                .width(width)
                .height(HEADER_HEIGHT));
        button.addEventListener(UIEvents.MOUSE_DOWN, event -> {
            if (event.button == 0) {
                action.run();
            }
            event.stopPropagation();
        });
        return button;
    }

    private void onTree() {
        RecipeCreatorOverlay.chromeOpenRecipeTree();
    }

    private void syncWidgets(int panelWidth, int panelHeight) {
        boolean showBack = RecipeCreatorOverlay.chromeShowBack();
        boolean showMbd2 = RecipeCreatorOverlay.chromeShowMbd2();
        boolean showClear = RecipeCreatorOverlay.chromeShowClear();
        boolean showFullscreen = RecipeCreatorOverlay.chromeShowFullscreen();
        int closeX = RecipeCreatorOverlay.chromeCloseX();
        int clearX = RecipeCreatorOverlay.chromeClearX();
        int fullscreenX = RecipeCreatorOverlay.chromeFullscreenX();
        int fullscreenW = RecipeCreatorOverlay.chromeFullscreenWidth();
        int zoomOutX = RecipeCreatorOverlay.chromeZoomOutX();
        int zoomResetX = RecipeCreatorOverlay.chromeZoomResetX();
        int zoomInX = RecipeCreatorOverlay.chromeZoomInX();
        int treeX = RecipeCreatorOverlay.chromeTreeX();
        int backX = RecipeCreatorOverlay.chromeBackX();
        int titleX = RecipeCreatorOverlay.chromeTitleX();
        int titleWidth = RecipeCreatorOverlay.chromeTitleWidth();

        separator.layout(layout -> layout
                .positionType(YogaPositionType.ABSOLUTE)
                .left(8)
                .top(SEPARATOR_Y)
                .width(Math.max(1, panelWidth - 16))
                .height(1));

        place(treeButton, treeX, TREE_WIDTH, lastTreeX, TREE_WIDTH);
        lastTreeX = treeX;
        place(backButton, backX, BACK_WIDTH, lastBackX, BACK_WIDTH);
        place(mbd2Button, backX, BACK_WIDTH, lastBackX, BACK_WIDTH);
        lastBackX = backX;
        place(clearButton, clearX, CLEAR_WIDTH, lastClearX, CLEAR_WIDTH);
        lastClearX = clearX;
        place(fullscreenButton, fullscreenX, fullscreenW, lastFullscreenX, lastFullscreenW);
        lastFullscreenX = fullscreenX;
        lastFullscreenW = fullscreenW;
        place(zoomOutButton, zoomOutX, ZOOM_WIDTH, lastZoomOutX, ZOOM_WIDTH);
        lastZoomOutX = zoomOutX;
        place(zoomResetButton, zoomResetX, ZOOM_RESET_WIDTH, lastZoomResetX, ZOOM_RESET_WIDTH);
        lastZoomResetX = zoomResetX;
        place(zoomInButton, zoomInX, ZOOM_WIDTH, lastZoomInX, ZOOM_WIDTH);
        lastZoomInX = zoomInX;
        place(closeButton, closeX, CLOSE_WIDTH, lastCloseX, CLOSE_WIDTH);
        lastCloseX = closeX;

        treeButton.setDisplay(true);
        treeButton.setText(RecipeCreatorOverlay.chromeText("header.recipe_tree"));
        backButton.setDisplay(showBack);
        mbd2Button.setDisplay(showMbd2);
        clearButton.setDisplay(showClear);
        fullscreenButton.setDisplay(showFullscreen);
        zoomOutButton.setDisplay(true);
        zoomResetButton.setDisplay(true);
        zoomInButton.setDisplay(true);
        closeButton.setDisplay(true);

        String backLabel = RecipeCreatorOverlay.chromeBackLabel();
        if (!backLabel.equals(lastBack)) {
            lastBack = backLabel;
            backButton.setText(backLabel);
        }

        String zoom = RecipeCreatorOverlay.chromeZoomLabel();
        if (!zoom.equals(lastZoom)) {
            lastZoom = zoom;
            zoomResetButton.setText(zoom);
            zoomOutButton.style(style -> style.tooltips(Component.translatable(
                    "screen.kubejs_hand_copy.ui.scale_down", zoom)));
            zoomInButton.style(style -> style.tooltips(Component.translatable(
                    "screen.kubejs_hand_copy.ui.scale_up", zoom)));
        }

        zoomResetButton.style(style -> style.tooltips(Component.translatable(
                "screen.kubejs_hand_copy.ui.scale_reset")));
        fullscreenButton.style(style -> style.tooltips(Component.translatable(
                "screen.kubejs_hand_copy.recipe_tree.fullscreen")));
        mbd2Button.style(style -> style.tooltips(Component.translatable(
                "screen.kubejs_hand_copy.header.mbd2_tooltip")));
        closeButton.style(style -> style.tooltips(Component.translatable(
                "screen.kubejs_hand_copy.header.close_tooltip",
                RecipeCreatorOverlay.chromeCloseShortcut())));

        String titleText = RecipeCreatorOverlay.chromeTitle();
        if (!titleText.equals(lastTitle)) {
            lastTitle = titleText;
            title.setText(titleText);
        }
        title.layout(layout -> layout
                .positionType(YogaPositionType.ABSOLUTE)
                .left(titleX)
                .top(17)
                .width(Math.max(1, titleWidth))
                .height(9));
        typeList.sync(RecipeCreatorOverlay.uiTypeSelectOpen(), RecipeCreatorOverlay.uiEditorOffsetX(), panelHeight);
        editor.sync(RecipeCreatorOverlay.uiEditorOffsetX(), RecipeCreatorOverlay.uiFormWidth(), panelHeight);
        insert.sync(RecipeCreatorOverlay.uiEditorOffsetX(), RecipeCreatorOverlay.uiFormWidth(), panelHeight);
        treePanel.sync(RecipeCreatorOverlay.uiEditorOffsetX(), 0, RecipeCreatorOverlay.uiFormWidth(), panelHeight,
                RecipeCreatorOverlay.uiTreeOpen());
        pickers.sync(panelWidth, panelHeight);
        toast.sync(RecipeCreatorOverlay.uiToastText(), RecipeCreatorOverlay.uiToastSuccess(), panelWidth);
        staging.sync(panelHeight);
    }

    private static void place(Button button, int x, int width, int previousX, int previousWidth) {
        if (button == null || (x == previousX && width == previousWidth)) {
            return;
        }
        button.layout(layout -> layout
                .positionType(YogaPositionType.ABSOLUTE)
                .left(x)
                .top(HEADER_Y)
                .width(width)
                .height(HEADER_HEIGHT));
    }
}
