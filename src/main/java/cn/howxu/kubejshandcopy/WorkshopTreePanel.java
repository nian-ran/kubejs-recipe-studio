package cn.howxu.kubejshandcopy;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Recipe tree chrome, search field, tabs, and toolbar as LDLib2 widgets.
 * The graph (and the large root-picker / detail code view) stays a ModularUI
 * paint surface and forwards to CurrentRecipePanel.
 */
final class WorkshopTreePanel {
    record RecordedButton(int x, int y, int width, int height, String text) {}
    record RecordedField(String key, int x, int y, int width, int height, String value, Consumer<String> setter) {}

    private static final List<RecordedButton> recordedButtons = new ArrayList<>();
    private static final List<RecordedField> recordedFields = new ArrayList<>();
    private static boolean recording;

    private final UIElement root = new UIElement().setAllowHitTest(false);
    private final WorkshopWidgets.PaintElement canvas = new WorkshopWidgets.PaintElement();
    private final UIElement hit = new UIElement();
    private final UIElement controls = new UIElement().setAllowHitTest(false);
    private boolean built;
    private boolean fullscreenHost;
    private int lastOffset = Integer.MIN_VALUE;
    private int lastWidth = Integer.MIN_VALUE;
    private int lastHeight = Integer.MIN_VALUE;
    private List<RecordedButton> builtButtons = List.of();
    private List<RecordedField> builtFields = List.of();

    static void recordButton(int x, int y, int width, int height, String text) {
        if (recording) recordedButtons.add(new RecordedButton(x, y, width, height, text == null ? "" : text));
    }

    static void recordField(String key, int x, int y, int width, int height, String value, Consumer<String> setter) {
        if (recording) recordedFields.add(new RecordedField(key, x, y, width, height, value == null ? "" : value, setter));
    }

    WorkshopTreePanel fullscreen(boolean fullscreen) {
        this.fullscreenHost = fullscreen;
        return this;
    }

    void attach(UIElement parent) {
        if (built) return;
        built = true;
        WorkshopWidgets.clip(root);
        WorkshopWidgets.clip(canvas);
        canvas.setAllowHitTest(false);
        hit.setAllowHitTest(true);
        hit.addEventListener(UIEvents.MOUSE_DOWN, event -> {
            click(event.x, event.y, event.button);
            event.stopPropagation();
        });
        hit.addEventListener(UIEvents.MOUSE_WHEEL, event -> {
            RecipeCreatorOverlay.scrollTreeCanvas(localX(event.x), localY(event.y), event.deltaY);
            event.stopPropagation();
        });
        canvas.painter(this::paint);
        root.addChild(canvas);
        root.addChild(hit);
        root.addChild(controls);
        parent.addChild(root);
    }

    void sync(int x, int y, int width, int height, boolean open) {
        root.setDisplay(open);
        if (!open) {
            blurFields();
            return;
        }
        if (lastOffset != x || lastWidth != width || lastHeight != height) {
            lastOffset = x;
            lastWidth = width;
            lastHeight = height;
            WorkshopWidgets.abs(root, x, y, width, height);
            WorkshopWidgets.abs(canvas, 0, 0, width, height);
            int hitTop = fullscreenHost ? 0 : 42;
            WorkshopWidgets.abs(hit, 0, hitTop, width, Math.max(1, height - hitTop));
            WorkshopWidgets.abs(controls, 0, 0, width, height);
        }
        if (!sameButtons(builtButtons, recordedButtons) || !sameFields(builtFields, recordedFields)) {
            rebuildControls(width, height);
        } else {
            syncFieldValues();
        }
    }

    void blurFields() {
        controls.getChildren().forEach(child -> {
            if (child instanceof TextField field && field.isFocused()) field.blur();
        });
    }

    private int localX(float eventX) {
        return fullscreenHost ? Math.round(eventX) : Math.round(eventX - RecipeCreatorOverlay.uiEditorOffsetX());
    }

    private int localY(float eventY) {
        return Math.round(eventY);
    }

    private void click(float eventX, float eventY, int button) {
        RecipeCreatorOverlay.clickTreeCanvas(localX(eventX), localY(eventY), button);
    }

    private void paint(GuiGraphics graphics) {
        recordedButtons.clear();
        recordedFields.clear();
        recording = true;
        try {
            if (fullscreenHost) {
                RecipeCreatorOverlay.paintTreeFullscreen(graphics, WorkshopWidgets.font(),
                        RecipeCreatorOverlay.uiScreenMouseX(), RecipeCreatorOverlay.uiScreenMouseY());
            } else {
                RecipeCreatorOverlay.paintTreeDecorations(graphics, WorkshopWidgets.font(),
                        RecipeCreatorOverlay.uiEditorMouseX(), RecipeCreatorOverlay.uiEditorMouseY());
            }
        } finally {
            recording = false;
        }
    }

    private void rebuildControls(int width, int height) {
        blurFields();
        controls.clearAllChildren();
        builtButtons = List.copyOf(recordedButtons);
        builtFields = List.copyOf(recordedFields);
        int originX = fullscreenHost ? 0 : RecipeCreatorOverlay.uiLeft();
        int originY = fullscreenHost ? 0 : RecipeCreatorOverlay.uiTop();
        for (RecordedButton button : builtButtons) {
            Button widget = WorkshopWidgets.buttonAny(mouseButton ->
                    RecipeCreatorOverlay.clickTreeCanvas(button.x + button.width / 2.0, button.y + button.height / 2.0, mouseButton));
            widget.setText(WorkshopWidgets.clipped(button.text, button.width - 6));
            WorkshopWidgets.abs(widget, button.x - originX, button.y - originY, button.width, button.height);
            controls.addChild(widget);
        }
        for (RecordedField field : builtFields) {
            TextField widget = new TextField();
            LdlibUiStyle.applyTextFieldStyle(widget);
            widget.setText(field.value);
            widget.setTextResponder(value -> {
                if (field.setter != null) field.setter.accept(value);
            });
            WorkshopWidgets.bindFocus(widget, null, null);
            WorkshopWidgets.abs(widget, field.x - originX, field.y - originY, field.width, field.height);
            controls.addChild(widget);
        }
        WorkshopWidgets.abs(controls, 0, 0, width, height);
    }

    private void syncFieldValues() {
        int index = 0;
        for (UIElement child : controls.getChildren()) {
            if (!(child instanceof TextField field)) continue;
            if (index >= builtFields.size()) break;
            RecordedField recorded = builtFields.get(index++);
            if (!Objects.equals(field.getValue(), recorded.value) && !field.isFocused()) {
                field.setText(recorded.value, false);
            }
        }
    }

    private static boolean sameButtons(List<RecordedButton> a, List<RecordedButton> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            RecordedButton left = a.get(i);
            RecordedButton right = b.get(i);
            if (left.x != right.x || left.y != right.y || left.width != right.width || left.height != right.height
                    || !left.text.equals(right.text)) return false;
        }
        return true;
    }

    private static boolean sameFields(List<RecordedField> a, List<RecordedField> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            RecordedField left = a.get(i);
            RecordedField right = b.get(i);
            if (left.x != right.x || left.y != right.y || left.width != right.width || left.height != right.height
                    || !Objects.equals(left.key, right.key)) return false;
        }
        return true;
    }
}
