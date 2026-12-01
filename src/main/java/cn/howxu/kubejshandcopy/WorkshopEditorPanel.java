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
 * Editor form drawn with LDLib2 widgets over the host screen. The type-specific
 * slot grid stays a ModularUI paint surface; surrounding controls are widgets.
 */
final class WorkshopEditorPanel {
    record RecordedButton(int x, int y, int width, int height, String text, boolean primary) {}
    record RecordedField(String key, int x, int y, int width, int height, String value, Consumer<String> setter) {}

    private static final List<RecordedButton> recordedButtons = new ArrayList<>();
    private static final List<RecordedField> recordedFields = new ArrayList<>();
    private static boolean recording;

    private final UIElement root = new UIElement().setAllowHitTest(false);
    private final WorkshopWidgets.PaintElement canvas = new WorkshopWidgets.PaintElement();
    private final UIElement hit = new UIElement();
    private final UIElement controls = new UIElement().setAllowHitTest(false);
    private boolean built;
    private int lastOffset = Integer.MIN_VALUE;
    private int lastWidth = Integer.MIN_VALUE;
    private int lastHeight = Integer.MIN_VALUE;
    private List<RecordedButton> builtButtons = List.of();
    private List<RecordedField> builtFields = List.of();

    static void recordButton(int x, int y, int width, int height, String text, boolean primary) {
        if (recording) {
            recordedButtons.add(new RecordedButton(x, y, width, height, text == null ? "" : text, primary));
        }
    }

    static void recordField(String key, int x, int y, int width, int height, String value, Consumer<String> setter) {
        if (recording) {
            recordedFields.add(new RecordedField(key, x, y, width, height, value == null ? "" : value, setter));
        }
    }

    void attach(UIElement parent) {
        if (built) return;
        built = true;
        WorkshopWidgets.clip(root);
        WorkshopWidgets.clip(canvas);
        canvas.setAllowHitTest(false);
        // Keep paint in the full form (including y=0) but do not steal header Clear/zoom/close clicks.
        hit.setAllowHitTest(true);
        hit.addEventListener(UIEvents.MOUSE_DOWN, event -> {
            RecipeCreatorOverlay.clickEditorForm(
                    event.x - RecipeCreatorOverlay.uiEditorOffsetX(),
                    event.y, event.button);
            event.stopPropagation();
        });
        canvas.painter(this::paint);
        root.addChild(canvas);
        root.addChild(hit);
        root.addChild(controls);
        parent.addChild(root);
    }

    void sync(int editorOffset, int formWidth, int panelHeight) {
        boolean open = RecipeCreatorOverlay.uiEditorOpen();
        root.setDisplay(open);
        if (!open) {
            blurFields();
            return;
        }
        if (lastOffset != editorOffset || lastWidth != formWidth || lastHeight != panelHeight) {
            lastOffset = editorOffset;
            lastWidth = formWidth;
            lastHeight = panelHeight;
            WorkshopWidgets.abs(root, editorOffset, 0, formWidth, panelHeight);
            WorkshopWidgets.abs(canvas, 0, 0, formWidth, panelHeight);
            WorkshopWidgets.abs(hit, 0, 42, formWidth, Math.max(1, panelHeight - 42));
            WorkshopWidgets.abs(controls, 0, 0, formWidth, panelHeight);
        }
        if (!sameButtons(builtButtons, recordedButtons) || !sameFields(builtFields, recordedFields)) {
            rebuildControls(formWidth, panelHeight);
        } else {
            syncFieldValues();
        }
    }

    void blurFields() {
        controls.getChildren().forEach(child -> {
            if (child instanceof TextField field && field.isFocused()) {
                field.blur();
            }
        });
    }

    private void paint(GuiGraphics graphics) {
        recordedButtons.clear();
        recordedFields.clear();
        recording = true;
        try {
            RecipeCreatorOverlay.paintEditorDecorations(graphics, WorkshopWidgets.font(),
                    RecipeCreatorOverlay.uiEditorMouseX(), RecipeCreatorOverlay.uiEditorMouseY());
        } finally {
            recording = false;
        }
    }

    private void rebuildControls(int formWidth, int panelHeight) {
        blurFields();
        controls.clearAllChildren();
        builtButtons = List.copyOf(recordedButtons);
        builtFields = List.copyOf(recordedFields);
        int left = RecipeCreatorOverlay.uiLeft();
        int top = RecipeCreatorOverlay.uiTop();
        for (RecordedButton button : builtButtons) {
            int x = button.x - left;
            int y = button.y - top;
            Button widget = WorkshopWidgets.buttonAny(mouseButton ->
                    RecipeCreatorOverlay.clickEditorForm(button.x + button.width / 2.0, button.y + button.height / 2.0, mouseButton));
            widget.setText(WorkshopWidgets.clipped(button.text, button.width - 6));
            WorkshopWidgets.abs(widget, x, y, button.width, button.height);
            controls.addChild(widget);
        }
        for (RecordedField field : builtFields) {
            int x = field.x - left;
            int y = field.y - top;
            TextField widget = new TextField();
            LdlibUiStyle.applyTextFieldStyle(widget);
            widget.setText(field.value);
            widget.setTextResponder(value -> {
                if (field.setter != null) {
                    field.setter.accept(value);
                }
            });
            WorkshopWidgets.bindFocus(widget,
                    () -> RecipeCreatorOverlay.focusEditorField(field.key),
                    RecipeCreatorOverlay::clearLdlibEditorFieldFocus);
            WorkshopWidgets.abs(widget, x, y, field.width, field.height);
            controls.addChild(widget);
        }
        WorkshopWidgets.abs(controls, 0, 0, formWidth, panelHeight);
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
                    || !left.text.equals(right.text)) {
                return false;
            }
        }
        return true;
    }

    private static boolean sameFields(List<RecordedField> a, List<RecordedField> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            RecordedField left = a.get(i);
            RecordedField right = b.get(i);
            if (left.x != right.x || left.y != right.y || left.width != right.width || left.height != right.height
                    || !Objects.equals(left.key, right.key)) {
                return false;
            }
        }
        return true;
    }
}
