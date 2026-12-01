package cn.howxu.kubejshandcopy;

import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.ui.styletemplate.Sprites;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.appliedenergistics.yoga.YogaOverflow;
import org.appliedenergistics.yoga.YogaPositionType;

import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** Shared LDLib2 layout helpers for workshop ModularUI panels drawn over a host screen. */
final class WorkshopWidgets {
    private WorkshopWidgets() {
    }

    static void abs(UIElement element, float x, float y, float width, float height) {
        element.layout(layout -> layout
                .positionType(YogaPositionType.ABSOLUTE)
                .left(x)
                .top(y)
                .width(Math.max(1, width))
                .height(Math.max(1, height)));
    }

    static Button button(Runnable action) {
        return buttonAny(button -> {
            if (button == 0) {
                action.run();
            }
        });
    }

    static Button buttonAny(IntConsumer action) {
        Button button = new Button();
        button.addEventListener(UIEvents.MOUSE_DOWN, event -> {
            action.accept(event.button);
            event.stopPropagation();
        });
        return button;
    }

    static void bindFocus(TextField field, Runnable onFocus, Runnable onBlur) {
        field.addEventListener(UIEvents.FOCUS, event -> {
            RecipeCreatorOverlay.ldlibFieldFocusChanged(true);
            if (onFocus != null) onFocus.run();
        });
        field.addEventListener(UIEvents.BLUR, event -> {
            RecipeCreatorOverlay.ldlibFieldFocusChanged(false);
            if (onBlur != null) onBlur.run();
        });
    }

    static Button placeButton(UIElement parent, int x, int y, int width, int height, String text, Runnable action) {
        Button button = button(action);
        button.setText(text);
        abs(button, x, y, width, height);
        parent.addChild(button);
        return button;
    }

    static Label placeLabel(UIElement parent, int x, int y, int width, int height, String text, int color) {
        Label label = new Label();
        label.setAllowHitTest(false);
        label.setText(text);
        label.textStyle(style -> style.textColor(color).adaptiveWidth(false));
        abs(label, x, y, width, height);
        parent.addChild(label);
        return label;
    }

    static TextField placeTextField(UIElement parent, int x, int y, int width, int height, Consumer<String> responder) {
        TextField field = new TextField();
        field.setTextResponder(responder);
        abs(field, x, y, width, height);
        parent.addChild(field);
        return field;
    }

    static UIElement panel(int color) {
        return new UIElement()
                .style(style -> style.background(Sprites.BORDER));
    }

    static UIElement colorRect(int argb) {
        return new UIElement()
                .setAllowHitTest(false)
                .style(style -> style.background(new ColorRectTexture(argb)));
    }

    static UIElement catchAll(Runnable onClick) {
        UIElement element = new UIElement();
        element.addEventListener(UIEvents.MOUSE_DOWN, event -> {
            if (onClick != null) onClick.run();
            event.stopPropagation();
        });
        return element;
    }

    static void clip(UIElement element) {
        element.layout(layout -> layout.overflow(YogaOverflow.HIDDEN));
    }

    static Font font() {
        return Minecraft.getInstance().font;
    }

    /** Muted but readable text on the dark workshop chrome. */
    static final int LABEL_ON_DARK = 0xFFD5D8E2;
    static final int HINT_ON_DARK = 0xFFB4B9C6;

    static String clipped(String text, int width) {
        if (width <= 0) return "";
        Font font = font();
        if (font.width(text) <= width) return text;
        return font.plainSubstrByWidth(text, Math.max(0, width - font.width("…"))) + "…";
    }

    /** UIElement that paints with the vanilla GuiGraphics already transformed by ModularUI. */
    static class PaintElement extends UIElement {
        private Consumer<GuiGraphics> painter;

        PaintElement() {
            setAllowHitTest(false);
        }

        PaintElement painter(Consumer<GuiGraphics> painter) {
            this.painter = painter;
            return this;
        }

        PaintElement clickable(IntConsumer click) {
            setAllowHitTest(true);
            addEventListener(UIEvents.MOUSE_DOWN, event -> {
                click.accept(event.button);
                event.stopPropagation();
            });
            return this;
        }

        @Override
        public void drawBackgroundAdditional(GUIContext guiContext) {
            if (painter != null) {
                // ModularUI paints in window space (backgrounds use getPositionX/Y).
                // Painters should use element-local coordinates.
                var graphics = guiContext.graphics;
                graphics.pose().pushPose();
                graphics.pose().translate(getPositionX(), getPositionY(), 0);
                painter.accept(graphics);
                graphics.pose().popPose();
            }
        }
    }
}
