package cn.howxu.kubejshandcopy;

import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.styletemplate.Sprites;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Objects;

/**
 * Sequence default-item picker and item-registration dialogs as LDLib2 widgets.
 */
final class WorkshopPickerPanels {
    private final UIElement defaultRoot = new UIElement().setAllowHitTest(false);
    private final UIElement defaultDim = WorkshopWidgets.catchAll(RecipeCreatorOverlay::cancelSequenceDefaultPicker);
    private final UIElement defaultDialog = new UIElement();
    private final Label defaultTitle = new Label();
    private final Label defaultHint = new Label();
    private final UIElement defaultRows = new UIElement().setAllowHitTest(false);

    private final UIElement registerRoot = new UIElement().setAllowHitTest(false);
    private final UIElement registerDim = WorkshopWidgets.catchAll(RecipeCreatorOverlay::cancelSequenceItemRegistration);
    private final UIElement registerDialog = new UIElement();
    private final Label registerTitle = new Label();
    private final Label registerIdLabel = new Label();
    private final Label registerNameLabel = new Label();
    private final Label registerHint = new Label();
    private final TextField idField = new TextField();
    private final TextField nameField = new TextField();
    private final Button registerButton = WorkshopWidgets.button(RecipeCreatorOverlay::confirmSequenceItemRegistration);
    private final Button cancelButton = WorkshopWidgets.button(RecipeCreatorOverlay::cancelSequenceItemRegistration);

    private boolean built;
    private int lastPanelWidth = Integer.MIN_VALUE;
    private int lastPanelHeight = Integer.MIN_VALUE;
    private int lastDefaultCount = Integer.MIN_VALUE;
    private String lastId = "\0";
    private String lastName = "\0";

    void attach(UIElement parent) {
        if (built) return;
        built = true;
        defaultTitle.setAllowHitTest(false);
        defaultHint.setAllowHitTest(false);
        defaultTitle.setText(PlayerText.tr("选择机械动力过渡物品"));
        defaultHint.setText(PlayerText.tr("Esc 取消 · 仍可从 JEI 选择其他物品"));
        defaultHint.textStyle(style -> style.textColor(LdlibUiStyle.SECONDARY).adaptiveWidth(false));
        defaultDialog.style(style -> style.background(Sprites.BORDER));
        defaultDialog.addChild(defaultTitle);
        defaultDialog.addChild(defaultRows);
        defaultDialog.addChild(defaultHint);
        defaultRoot.addChild(defaultDim);
        defaultRoot.addChild(defaultDialog);

        registerTitle.setAllowHitTest(false);
        registerIdLabel.setAllowHitTest(false);
        registerNameLabel.setAllowHitTest(false);
        registerHint.setAllowHitTest(false);
        registerTitle.setText(PlayerText.tr("注册序列组装过渡物品"));
        registerIdLabel.setText(PlayerText.tr("物品 ID"));
        registerNameLabel.setText(PlayerText.tr("显示名称"));
        registerHint.setText(PlayerText.tr("仅支持 kubejs: 命名空间。注册后需重启游戏，再从 JEI 选择它。"));
        registerHint.textStyle(style -> style.textColor(LdlibUiStyle.SECONDARY).adaptiveWidth(false));
        registerButton.setText(PlayerText.tr("注册"));
        cancelButton.setText(PlayerText.tr("取消"));
        idField.setTextResponder(RecipeCreatorOverlay::applySequenceItemId);
        nameField.setTextResponder(RecipeCreatorOverlay::applySequenceItemName);
        WorkshopWidgets.bindFocus(idField, () -> RecipeCreatorOverlay.focusSequenceItemField(true),
                RecipeCreatorOverlay::blurSequenceItemFields);
        WorkshopWidgets.bindFocus(nameField, () -> RecipeCreatorOverlay.focusSequenceItemField(false),
                RecipeCreatorOverlay::blurSequenceItemFields);
        registerDialog.style(style -> style.background(Sprites.BORDER));
        registerDialog.addChild(registerTitle);
        registerDialog.addChild(registerIdLabel);
        registerDialog.addChild(idField);
        registerDialog.addChild(registerNameLabel);
        registerDialog.addChild(nameField);
        registerDialog.addChild(registerHint);
        registerDialog.addChild(registerButton);
        registerDialog.addChild(cancelButton);
        registerRoot.addChild(registerDim);
        registerRoot.addChild(registerDialog);

        parent.addChild(defaultRoot);
        parent.addChild(registerRoot);
    }

    void sync(int panelWidth, int panelHeight) {
        boolean choosing = RecipeCreatorOverlay.uiChoosingSequenceDefault();
        boolean registering = RecipeCreatorOverlay.uiRegisteringSequenceItem();
        defaultRoot.setDisplay(choosing);
        registerRoot.setDisplay(registering);
        if (!choosing && !registering) return;

        boolean sizeChanged = lastPanelWidth != panelWidth || lastPanelHeight != panelHeight;
        lastPanelWidth = panelWidth;
        lastPanelHeight = panelHeight;
        if (sizeChanged) {
            WorkshopWidgets.abs(defaultRoot, 0, 0, panelWidth, panelHeight);
            WorkshopWidgets.abs(defaultDim, 0, 0, panelWidth, panelHeight);
            defaultDim.style(style -> style.background(new ColorRectTexture(0x88000000)));
            WorkshopWidgets.abs(registerRoot, 0, 0, panelWidth, panelHeight);
            WorkshopWidgets.abs(registerDim, 0, 0, panelWidth, panelHeight);
            registerDim.style(style -> style.background(new ColorRectTexture(0x88000000)));
        }
        if (choosing) {
            int x = RecipeCreatorOverlay.sequenceDefaultPickerX();
            int y = RecipeCreatorOverlay.sequenceDefaultPickerY();
            WorkshopWidgets.abs(defaultDialog, x, y, 280, 130);
            WorkshopWidgets.abs(defaultTitle, 8, 10, 264, 12);
            WorkshopWidgets.abs(defaultHint, 8, 111, 264, 12);
            WorkshopWidgets.abs(defaultRows, 10, 28, 260, 80);
            List<ItemStack> items = RecipeCreatorOverlay.sequenceDefaultItems();
            if (lastDefaultCount != items.size() || sizeChanged) {
                lastDefaultCount = items.size();
                defaultRows.clearAllChildren();
                if (items.isEmpty()) {
                    Label empty = new Label();
                    empty.setAllowHitTest(false);
                    empty.setText(PlayerText.tr("未找到机械动力默认物品"));
                    empty.textStyle(style -> style.textColor(LdlibUiStyle.SECONDARY).adaptiveWidth(false));
                    WorkshopWidgets.abs(empty, 4, 14, 252, 12);
                    defaultRows.addChild(empty);
                }
                for (int i = 0; i < items.size(); i++) {
                    int index = i;
                    int rowY = i * 26;
                    WorkshopWidgets.PaintElement row = new WorkshopWidgets.PaintElement();
                    row.clickable(button -> RecipeCreatorOverlay.pickSequenceDefaultItem(index, button));
                    row.painter(graphics -> paintDefaultRow(graphics, items.get(index), 0, 0, 260, 23));
                    WorkshopWidgets.abs(row, 0, rowY, 260, 23);
                    defaultRows.addChild(row);
                }
            }
        }
        if (registering) {
            int x = RecipeCreatorOverlay.sequenceItemRegistrationX();
            int y = RecipeCreatorOverlay.sequenceItemRegistrationY();
            WorkshopWidgets.abs(registerDialog, x, y, 336, 158);
            WorkshopWidgets.abs(registerTitle, 8, 11, 320, 12);
            WorkshopWidgets.abs(registerIdLabel, 14, 43, 60, 12);
            WorkshopWidgets.abs(idField, 75, 35, 246, 20);
            WorkshopWidgets.abs(registerNameLabel, 14, 72, 60, 12);
            WorkshopWidgets.abs(nameField, 75, 64, 246, 20);
            WorkshopWidgets.abs(registerHint, 14, 96, 308, 20);
            WorkshopWidgets.abs(registerButton, 78, 122, 104, 22);
            WorkshopWidgets.abs(cancelButton, 192, 122, 68, 22);
            String id = RecipeCreatorOverlay.sequenceItemIdValue();
            String name = RecipeCreatorOverlay.sequenceItemNameValue();
            if (!idField.isFocused() && !Objects.equals(idField.getValue(), id)) idField.setText(id, false);
            if (!nameField.isFocused() && !Objects.equals(nameField.getValue(), name)) nameField.setText(name, false);
            lastId = id;
            lastName = name;
        }
    }

    void blurFields() {
        if (idField.isFocused()) idField.blur();
        if (nameField.isFocused()) nameField.blur();
    }

    private static void paintDefaultRow(GuiGraphics graphics, ItemStack item, int x, int y, int width, int height) {
        LdlibUiStyle.drawButtonBackground(graphics, x, y, width, height, false);
        graphics.renderItem(item, x + 4, y + 3);
        graphics.drawString(WorkshopWidgets.font(),
                WorkshopWidgets.clipped(item.getHoverName().getString(), width - 40),
                x + 26, y + 7, LdlibUiStyle.TEXT, false);
    }
}
