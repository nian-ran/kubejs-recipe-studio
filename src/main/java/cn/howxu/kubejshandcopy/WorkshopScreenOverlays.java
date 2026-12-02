package cn.howxu.kubejshandcopy;

import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import org.appliedenergistics.yoga.YogaPositionType;

import java.util.List;
import java.util.Objects;

/**
 * Unscaled screen-space ModularUI hosts for the input-tag picker, JEI selection
 * hint, and recipe-tree fullscreen canvas. These never call setScreen or
 * addRenderableWidget.
 */
final class WorkshopScreenOverlays {
    private ModularUI tagUi;
    private UIElement tagWindow;
    private UIElement tagDim;
    private UIElement tagPanel;
    private Label tagTitle = new Label();
    private Label tagCount = new Label();
    private UIElement tagRows = new UIElement().setAllowHitTest(false);
    private Label tagPage = new Label();
    private Button tagPrev = WorkshopWidgets.button(RecipeCreatorOverlay::inputTagPrevPage);
    private Button tagNext = WorkshopWidgets.button(RecipeCreatorOverlay::inputTagNextPage);
    private int lastTagScreenW;
    private int lastTagScreenH;
    private int lastTagWidth;
    private int lastTagHeight;
    private int lastTagScroll = Integer.MIN_VALUE;
    private int lastTagSize = Integer.MIN_VALUE;

    private ModularUI hintUi;
    private UIElement hintRoot;
    private UIElement hintPanel;
    private Label hintTitle = new Label();
    private Label hintCount = new Label();
    private Label hintPrompt = new Label();
    private WorkshopWidgets.PaintElement hintOutline = new WorkshopWidgets.PaintElement();
    private int lastHintScreenW;
    private int lastHintScreenH;
    private int lastHintWidth;
    private String lastHintTitle = "\0";
    private String lastHintCount = "\0";
    private String lastHintPrompt = "\0";

    private ModularUI treeUi;
    private UIElement treeRoot;
    private WorkshopTreePanel tree = new WorkshopTreePanel().fullscreen(true);
    private int lastTreeScreenW;
    private int lastTreeScreenH;

    void renderTagPicker(Screen screen, GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int width = RecipeCreatorOverlay.inputTagPickerWidth(screen);
        int height = RecipeCreatorOverlay.inputTagPickerHeight();
        int screenW = RecipeCreatorOverlay.uiScreenWidth(screen);
        int screenH = RecipeCreatorOverlay.uiScreenHeight(screen);
        ensureTag(screenW, screenH, width, height);
        if (tagUi == null) return;
        syncTag(screen, width, height);
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 7000);
        tagUi.setTickWhileRending(true);
        tagUi.getWidget().render(graphics, mouseX, mouseY, partialTick);
        graphics.pose().popPose();
    }

    void renderJeiHint(Screen screen, GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int boxWidth = Math.min(190, Math.max(1, RecipeCreatorOverlay.uiScreenWidth(screen) - 16));
        int screenW = RecipeCreatorOverlay.uiScreenWidth(screen);
        int screenH = RecipeCreatorOverlay.uiScreenHeight(screen);
        ensureHint(screenW, screenH, boxWidth);
        if (hintUi == null) return;
        syncHint(screen, boxWidth, mouseX, mouseY);
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 6000);
        hintUi.setTickWhileRending(true);
        hintUi.getWidget().render(graphics, mouseX, mouseY, partialTick);
        graphics.pose().popPose();
    }

    void renderTreeFullscreen(Screen screen, GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int screenW = RecipeCreatorOverlay.uiScreenWidth(screen);
        int screenH = RecipeCreatorOverlay.uiScreenHeight(screen);
        ensureTree(screenW, screenH);
        if (treeUi == null) return;
        tree.sync(0, 0, screenW, screenH, true);
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 5000);
        treeUi.setTickWhileRending(true);
        treeUi.getWidget().render(graphics, mouseX, mouseY, partialTick);
        graphics.pose().popPose();
    }

    boolean mouseClickedTag(Screen screen, double mouseX, double mouseY, int button) {
        if (tagUi == null) {
            return RecipeCreatorOverlay.handleInputTagPickerClick(screen, mouseX, mouseY, button);
        }
        tagUi.refreshHoveredElement((float) mouseX, (float) mouseY);
        if (tagUi.getWidget().mouseClicked(mouseX, mouseY, button)) return true;
        return RecipeCreatorOverlay.handleInputTagPickerClick(screen, mouseX, mouseY, button);
    }

    boolean mouseClickedTree(double mouseX, double mouseY, int button) {
        if (treeUi == null) {
            RecipeCreatorOverlay.clickTreeCanvas(mouseX, mouseY, button);
            return true;
        }
        treeUi.refreshHoveredElement((float) mouseX, (float) mouseY);
        if (treeUi.getWidget().mouseClicked(mouseX, mouseY, button)) return true;
        return RecipeCreatorOverlay.clickTreeCanvas(mouseX, mouseY, button);
    }

    boolean mouseScrolledTree(double mouseX, double mouseY, double deltaY) {
        if (treeUi != null) {
            treeUi.refreshHoveredElement((float) mouseX, (float) mouseY);
            if (treeUi.getWidget().mouseScrolled(mouseX, mouseY, 0.0, deltaY)) return true;
        }
        RecipeCreatorOverlay.scrollTreeCanvas(mouseX, mouseY, deltaY);
        return true;
    }

    void release() {
        if (tagUi != null) tagUi.onRemoved();
        if (hintUi != null) hintUi.onRemoved();
        if (treeUi != null) treeUi.onRemoved();
        tagUi = hintUi = treeUi = null;
        tagWindow = tagDim = tagPanel = hintRoot = hintPanel = treeRoot = null;
        lastTagScreenW = lastTagScreenH = lastHintScreenW = lastHintScreenH = 0;
        lastTreeScreenW = lastTreeScreenH = 0;
        lastTagWidth = lastTagHeight = lastHintWidth = 0;
        lastTagScroll = lastTagSize = Integer.MIN_VALUE;
        lastHintTitle = lastHintCount = lastHintPrompt = "\0";
        // Visual layers were released; build fresh widgets on the next open.
        tagTitle = new Label();
        tagCount = new Label();
        tagRows = new UIElement().setAllowHitTest(false);
        tagPage = new Label();
        tagPrev = WorkshopWidgets.button(RecipeCreatorOverlay::inputTagPrevPage);
        tagNext = WorkshopWidgets.button(RecipeCreatorOverlay::inputTagNextPage);
        hintTitle = new Label();
        hintCount = new Label();
        hintPrompt = new Label();
        hintOutline = new WorkshopWidgets.PaintElement();
        tree = new WorkshopTreePanel().fullscreen(true);
    }

    private void ensureTag(int screenW, int screenH, int width, int height) {
        if (tagUi == null) {
            tagDim = WorkshopWidgets.catchAll(RecipeCreatorOverlay::cancelInputTagPicker);
            tagPanel = new UIElement().style(style -> style.background(LdlibUiStyle.windowTexture()));
            tagTitle.setAllowHitTest(false);
            tagCount.setAllowHitTest(false);
            tagPage.setAllowHitTest(false);
            tagTitle.setText(PlayerText.tr("选择输入物品标签"));
            tagPrev.setText(PlayerText.tr("← 上页"));
            tagNext.setText(PlayerText.tr("下页 →"));
            tagPanel.addChild(tagTitle);
            tagPanel.addChild(tagCount);
            tagPanel.addChild(tagRows);
            tagPanel.addChild(tagPrev);
            tagPanel.addChild(tagPage);
            tagPanel.addChild(tagNext);
            tagWindow = new UIElement().setAllowHitTest(false);
            tagWindow.addChild(tagDim);
            tagWindow.addChild(tagPanel);
            UIElement root = new UIElement().setAllowHitTest(false)
                    .layout(layout -> layout.widthPercent(100).heightPercent(100));
            root.addChild(tagWindow);
            tagUi = ModularUI.of(UI.of(root));
        }
        if (lastTagScreenW != screenW || lastTagScreenH != screenH) {
            lastTagScreenW = screenW;
            lastTagScreenH = screenH;
            tagWindow.layout(layout -> layout
                    .positionType(YogaPositionType.ABSOLUTE)
                    .left(0).top(0).width(screenW).height(screenH));
            WorkshopWidgets.abs(tagDim, 0, 0, screenW, screenH);
            tagUi.init(screenW, screenH);
        }
        if (lastTagWidth != width || lastTagHeight != height) {
            lastTagWidth = width;
            lastTagHeight = height;
            WorkshopWidgets.abs(tagPanel, 8, 48, width, height);
            WorkshopWidgets.abs(tagTitle, 7, 7, Math.max(1, width - 80), 12);
            WorkshopWidgets.abs(tagCount, width - 70, 7, 63, 12);
            WorkshopWidgets.abs(tagRows, 5, 31, width - 10, Math.max(1, height - 55));
            int footerY = height - 20;
            WorkshopWidgets.abs(tagPrev, 5, footerY, 54, 17);
            WorkshopWidgets.abs(tagPage, 62, footerY, Math.max(1, width - 124), 17);
            WorkshopWidgets.abs(tagNext, width - 59, footerY, 54, 17);
        }
    }

    private void syncTag(Screen screen, int width, int height) {
        List<ResourceLocation> options = RecipeCreatorOverlay.inputTagOptions();
        int scroll = RecipeCreatorOverlay.inputTagScroll();
        int rows = RecipeCreatorOverlay.inputTagVisibleRows();
        tagCount.setText(PlayerText.tr("%s 个标签", options.size()));
        tagPage.setText(RecipeCreatorOverlay.inputTagPageLabel());
        tagPrev.setDisplay(RecipeCreatorOverlay.inputTagPageButtonVisible(false));
        tagNext.setDisplay(RecipeCreatorOverlay.inputTagPageButtonVisible(true));
        if (lastTagScroll != scroll || lastTagSize != options.size() || tagRows.getChildren().isEmpty()) {
            lastTagScroll = scroll;
            lastTagSize = options.size();
            tagRows.clearAllChildren();
            for (int visible = 0; visible < rows; visible++) {
                int index = scroll + visible;
                if (index >= options.size()) break;
                ResourceLocation tag = options.get(index);
                int rowY = visible * 20;
                Button row = WorkshopWidgets.button(() -> RecipeCreatorOverlay.applyInputTag(tag));
                row.setText(WorkshopWidgets.clipped("#" + tag, width - 25));
                WorkshopWidgets.abs(row, 0, rowY, width - 10, 19);
                tagRows.addChild(row);
            }
        }
    }

    private void ensureHint(int screenW, int screenH, int boxWidth) {
        if (hintUi == null) {
            hintOutline.setAllowHitTest(false);
            hintTitle.setAllowHitTest(false);
            hintCount.setAllowHitTest(false);
            hintPrompt.setAllowHitTest(false);
            hintPanel = new UIElement().setAllowHitTest(false)
                    .style(style -> style.background(LdlibUiStyle.windowTexture()));
            hintPanel.addChild(hintTitle);
            hintPanel.addChild(hintCount);
            hintPanel.addChild(hintPrompt);
            hintRoot = new UIElement().setAllowHitTest(false);
            hintRoot.addChild(hintOutline);
            hintRoot.addChild(hintPanel);
            UIElement root = new UIElement().setAllowHitTest(false)
                    .layout(layout -> layout.widthPercent(100).heightPercent(100));
            root.addChild(hintRoot);
            hintUi = ModularUI.of(UI.of(root));
        }
        if (lastHintScreenW != screenW || lastHintScreenH != screenH) {
            lastHintScreenW = screenW;
            lastHintScreenH = screenH;
            hintRoot.layout(layout -> layout
                    .positionType(YogaPositionType.ABSOLUTE)
                    .left(0).top(0).width(screenW).height(screenH));
            WorkshopWidgets.abs(hintOutline, 0, 0, screenW, screenH);
            hintUi.init(screenW, screenH);
        }
        if (lastHintWidth != boxWidth) {
            lastHintWidth = boxWidth;
            WorkshopWidgets.abs(hintPanel, 8, 8, boxWidth, 32);
            WorkshopWidgets.abs(hintTitle, 7, 5, Math.max(1, boxWidth - 50), 9);
            WorkshopWidgets.abs(hintCount, boxWidth - 50, 5, 43, 9);
            WorkshopWidgets.abs(hintPrompt, 7, 21, Math.max(1, boxWidth - 14), 9);
        }
    }

    private void syncHint(Screen screen, int boxWidth, int mouseX, int mouseY) {
        String title = RecipeCreatorOverlay.jeiHintTitle();
        String count = RecipeCreatorOverlay.jeiHintCount();
        String prompt = RecipeCreatorOverlay.jeiHintPrompt();
        if (!Objects.equals(title, lastHintTitle)) {
            lastHintTitle = title;
            hintTitle.setText(title);
        }
        if (!Objects.equals(count, lastHintCount)) {
            lastHintCount = count;
            hintCount.setText(count);
        }
        if (!Objects.equals(prompt, lastHintPrompt)) {
            lastHintPrompt = prompt;
            hintPrompt.setText(WorkshopWidgets.clipped(prompt, boxWidth - 14));
        }
        hintOutline.painter(graphics -> RecipeCreatorOverlay.paintJeiHintOutline(screen, graphics, mouseX, mouseY));
    }

    private void ensureTree(int screenW, int screenH) {
        if (treeUi == null) {
            treeRoot = new UIElement().setAllowHitTest(false);
            tree.attach(treeRoot);
            UIElement root = new UIElement().setAllowHitTest(false)
                    .layout(layout -> layout.widthPercent(100).heightPercent(100));
            root.addChild(treeRoot);
            treeUi = ModularUI.of(UI.of(root));
        }
        if (lastTreeScreenW != screenW || lastTreeScreenH != screenH) {
            lastTreeScreenW = screenW;
            lastTreeScreenH = screenH;
            treeRoot.layout(layout -> layout
                    .positionType(YogaPositionType.ABSOLUTE)
                    .left(0).top(0).width(screenW).height(screenH));
            treeUi.init(screenW, screenH);
        }
    }
}
