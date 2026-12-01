package cn.howxu.kubejshandcopy;

import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.styletemplate.Sprites;

/** Reload-result toast drawn with LDLib2 widgets over the workshop. */
final class WorkshopToastPanel {
    private final UIElement root = new UIElement().setAllowHitTest(false);
    private final UIElement panel = new UIElement().setAllowHitTest(false)
            .style(style -> style.background(Sprites.BORDER));
    private final UIElement accent = new UIElement().setAllowHitTest(false);
    private final Label label = new Label();
    private boolean built;

    UIElement root() { return root; }

    void attach(UIElement parent) {
        if (built) return;
        built = true;
        label.setAllowHitTest(false);
        panel.addChild(accent);
        panel.addChild(label);
        root.addChild(panel);
        parent.addChild(root);
    }

    void sync(String text, boolean success, int panelWidth) {
        boolean visible = text != null && !text.isEmpty();
        root.setDisplay(visible);
        if (!visible) return;
        int toastWidth = Math.min(panelWidth - 24, Math.max(220, WorkshopWidgets.font().width(text) + 28));
        int x = (panelWidth - toastWidth) / 2;
        WorkshopWidgets.abs(root, x, 48, toastWidth, 31);
        WorkshopWidgets.abs(panel, 0, 0, toastWidth, 31);
        accent.style(style -> style.background(new ColorRectTexture(success ? 0xFF3A8B5A : 0xFFB64B4B)));
        WorkshopWidgets.abs(accent, 5, 5, 3, 21);
        String shown = WorkshopWidgets.font().width(text) > toastWidth - 24
                ? WorkshopWidgets.font().plainSubstrByWidth(text, toastWidth - 38) + "…" : text;
        label.setText(shown);
        label.textStyle(style -> style.textColor(success ? 0xFF286B43 : 0xFF8E2E2E));
        WorkshopWidgets.abs(label, 12, 10, Math.max(1, toastWidth - 18), 9);
    }
}
