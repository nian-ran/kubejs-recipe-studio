package cn.howxu.kubejshandcopy;

import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.TextWrap;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import net.minecraft.network.chat.Component;

/** Staging column drawn with LDLib2 ModularUI widgets in the workshop overlay. */
final class WorkshopStagingPanel {
    private final UIElement root = new UIElement().setAllowHitTest(false);
    private final UIElement body = WorkshopWidgets.catchAll(null);
    private final Label countLabel = new Label();
    private final Button wrapperButton = WorkshopWidgets.button(RecipeCreatorOverlay::stageToggleWrapper);
    private final Button filterButton = WorkshopWidgets.button(RecipeCreatorOverlay::stageCycleFilter);
    private final Button openFileButton = WorkshopWidgets.button(RecipeCreatorOverlay::stageOpenFile);
    private final Button insertButton = WorkshopWidgets.button(RecipeCreatorOverlay::stageOpenInsert);
    private final Button reloadButton = WorkshopWidgets.button(RecipeCreatorOverlay::stageReload);
    private final Button copyButton = WorkshopWidgets.button(RecipeCreatorOverlay::stageCopyFiltered);
    private final Button organizeButton = WorkshopWidgets.button(RecipeCreatorOverlay::stageOrganize);
    private final Button undoButton = WorkshopWidgets.button(RecipeCreatorOverlay::stageUndo);
    private final Button manageButton = WorkshopWidgets.button(RecipeCreatorOverlay::stageToggleManage);
    private final Button clearButton = WorkshopWidgets.button(RecipeCreatorOverlay::stageClearAll);
    private final TextField searchField = new TextField();
    private final WorkshopWidgets.PaintElement preview = new WorkshopWidgets.PaintElement();
    private final UIElement divider = new UIElement();
    private boolean built;

    UIElement root() { return root; }

    void attach(UIElement parent) {
        if (built) return;
        built = true;
        countLabel.setAllowHitTest(false);
        filterButton.style(style -> style.tooltips(Component.translatable("screen.kubejs_hand_copy.stage.filter_tooltip")));
        copyButton.style(style -> style.tooltips(Component.translatable("screen.kubejs_hand_copy.stage.copy_tooltip")));
        organizeButton.style(style -> style.tooltips(Component.translatable("screen.kubejs_hand_copy.stage.organize_tooltip")));
        reloadButton.style(style -> style.tooltips(Component.translatable("screen.kubejs_hand_copy.stage.reload_tooltip")));
        LdlibUiStyle.applyTextFieldStyle(searchField);
        searchField.setTextResponder(RecipeCreatorOverlay::applyStageSearch);
        searchField.addEventListener(UIEvents.FOCUS, event -> RecipeCreatorOverlay.stageSetSearchFocused(true));
        searchField.addEventListener(UIEvents.BLUR, event -> RecipeCreatorOverlay.stageSetSearchFocused(false));
        preview.clickable(button -> {});
        preview.addEventListener(UIEvents.MOUSE_DOWN, event -> {
            RecipeCreatorOverlay.clickStagePreview(event.x - RecipeCreatorOverlay.uiStageLeft(),
                    event.y - RecipeCreatorOverlay.uiTop(), event.button);
            event.stopPropagation();
        });
        preview.addEventListener(UIEvents.MOUSE_WHEEL, event -> {
            RecipeCreatorOverlay.stageScrollPreview(event.deltaY);
            event.stopPropagation();
        });
        preview.painter(graphics -> {
            graphics.pose().pushPose();
            graphics.pose().translate(-RecipeCreatorOverlay.uiStageLeft() - RecipeCreatorOverlay.uiLeft(),
                    -RecipeCreatorOverlay.stagePreviewTopUi() - RecipeCreatorOverlay.uiTop(), 0);
            RecipeCreatorOverlay.paintStagePreview(graphics, WorkshopWidgets.font());
            graphics.pose().popPose();
        });
        divider.style(style -> style.background(new ColorRectTexture(LdlibUiStyle.BOTTOM)));
        divider.addEventListener(UIEvents.MOUSE_DOWN, event -> {
            if (event.button == 0) RecipeCreatorOverlay.stageBeginDividerDrag(event.x);
            event.stopPropagation();
        });
        divider.style(style -> style.tooltips(Component.translatable("screen.kubejs_hand_copy.stage.resize_tooltip")));
        body.addChild(countLabel);
        body.addChild(wrapperButton);
        body.addChild(filterButton);
        body.addChild(openFileButton);
        body.addChild(insertButton);
        body.addChild(reloadButton);
        body.addChild(preview);
        body.addChild(searchField);
        body.addChild(copyButton);
        body.addChild(organizeButton);
        body.addChild(undoButton);
        body.addChild(manageButton);
        body.addChild(clearButton);
        root.addChild(body);
        root.addChild(divider);
        parent.addChild(root);
    }

    void sync(int panelHeight) {
        if (!built) return;
        int width = RecipeCreatorOverlay.uiStageWidth();
        int height = Math.max(1, panelHeight - 42);
        WorkshopWidgets.abs(root, RecipeCreatorOverlay.uiStageLeft(), 42, width, height);
        WorkshopWidgets.abs(body, 0, 0, width, height);
        int labelWidth = RecipeCreatorOverlay.stageCountLabelWidth(width);
        // Font.split honors '\n', so the status phrase stays together instead of wrapping at the last space.
        String countText = String.join("\n", WorkshopWidgets.stageStatusLines(
                RecipeCreatorOverlay.stageCountText(), labelWidth, WorkshopWidgets.font()::width));
        countLabel.setText(Component.literal(countText));
        countLabel.textStyle(style -> style.textColor(WorkshopWidgets.LABEL_ON_DARK)
                .adaptiveWidth(false).textWrap(TextWrap.WRAP).fontSize(9));
        WorkshopWidgets.abs(countLabel, 10, 4, labelWidth, 24);
        wrapperButton.setText(RecipeCreatorOverlay.stageWrapperLabel());
        WorkshopWidgets.abs(wrapperButton, 10, 32, Math.max(1, width - 20), 22);
        filterButton.setText(RecipeCreatorOverlay.stageFilterLabel());
        WorkshopWidgets.abs(filterButton, 10, 58, Math.max(1, width - 20), 22);
        boolean showFileActions = !RecipeCreatorOverlay.stageInsertOpen();
        openFileButton.setDisplay(showFileActions);
        insertButton.setDisplay(showFileActions);
        reloadButton.setDisplay(showFileActions);
        if (showFileActions) {
            int actionW = Math.max(1, width - 20);
            openFileButton.setText(Component.translatable("screen.kubejs_hand_copy.stage.open_recipe_file").getString());
            insertButton.setText(Component.translatable("screen.kubejs_hand_copy.stage.insert_recipe_file").getString());
            reloadButton.setText(RecipeCreatorOverlay.chromeText("stage.reload"));
            WorkshopWidgets.abs(openFileButton, 10, 85, actionW, 22);
            WorkshopWidgets.abs(insertButton, 10, 111, actionW, 22);
            WorkshopWidgets.abs(reloadButton, 10, 137, actionW, 22);
        }
        int previewTop = RecipeCreatorOverlay.stagePreviewTopUi() - 42;
        int previewBottom = RecipeCreatorOverlay.stagePreviewBottomUi() - 42;
        WorkshopWidgets.abs(preview, 0, previewTop, Math.max(1, width), Math.max(1, previewBottom - previewTop));
        boolean manage = RecipeCreatorOverlay.stageRemoveMode();
        searchField.setDisplay(manage);
        if (manage) {
            if (!searchField.isFocused() && !searchField.getValue().equals(RecipeCreatorOverlay.stageSearchValue())) {
                searchField.setText(RecipeCreatorOverlay.stageSearchValue(), false);
            }
            WorkshopWidgets.abs(searchField, 11, previewTop + 2, Math.max(1, width - 22), 18);
        }
        int fw = RecipeCreatorOverlay.stageFooterActionW();
        int aw = RecipeCreatorOverlay.stageActionW();
        copyButton.setText(WorkshopWidgets.clipped(RecipeCreatorOverlay.stageCopyLabel(), Math.max(1, fw - 4)));
        organizeButton.setText(WorkshopWidgets.clipped(RecipeCreatorOverlay.stageOrganizeLabel(), Math.max(1, fw - 4)));
        undoButton.setText(WorkshopWidgets.clipped(RecipeCreatorOverlay.stageUndoLabel(), Math.max(1, aw - 4)));
        manageButton.setText(WorkshopWidgets.clipped(RecipeCreatorOverlay.chromeText("stage.manage"), Math.max(1, aw - 4)));
        clearButton.setText(WorkshopWidgets.clipped(RecipeCreatorOverlay.chromeText("stage.clear"), Math.max(1, aw - 4)));
        // Body is at y=42, so height-70 is window y = panelHeight-70 (same as the original footer).
        WorkshopWidgets.abs(copyButton, RecipeCreatorOverlay.stageFooterActionXUi(0), height - 70, fw, 22);
        WorkshopWidgets.abs(organizeButton, RecipeCreatorOverlay.stageFooterActionXUi(1), height - 70, fw, 22);
        WorkshopWidgets.abs(undoButton, RecipeCreatorOverlay.stageActionXUi(0), height - 42, aw, 22);
        WorkshopWidgets.abs(manageButton, RecipeCreatorOverlay.stageActionXUi(1), height - 42, aw, 22);
        WorkshopWidgets.abs(clearButton, RecipeCreatorOverlay.stageActionXUi(2), height - 42, aw, 22);
        undoButton.style(style -> style.tooltips(Component.literal(RecipeCreatorOverlay.stageHasDeleted()
                ? RecipeCreatorOverlay.chromeText("stage.restore_tooltip")
                : RecipeCreatorOverlay.chromeText("stage.undo_tooltip"))));
        manageButton.style(style -> style.tooltips(Component.literal(manage
                ? RecipeCreatorOverlay.chromeText("stage.manage_open_tooltip")
                : RecipeCreatorOverlay.chromeText("stage.manage_tooltip"))));
        boolean left = RecipeCreatorOverlay.stageDividerOnLeft();
        WorkshopWidgets.abs(divider, left ? width - 1 : -1, 0, 8, height);
    }
}
