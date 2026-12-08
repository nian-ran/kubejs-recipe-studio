package cn.howxu.kubejshandcopy;

import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.appliedenergistics.yoga.YogaOverflow;
import org.appliedenergistics.yoga.YogaPositionType;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.ToIntFunction;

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
        LdlibUiStyle.applyButtonStyle(button);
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
        LdlibUiStyle.applyTextFieldStyle(field);
        abs(field, x, y, width, height);
        parent.addChild(field);
        return field;
    }

    static UIElement panel(int color) {
        return new UIElement()
                .style(style -> style.background(LdlibUiStyle.windowTexture()));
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
    static final int LABEL_ON_DARK = LdlibUiStyle.TEXT;
    static final int HINT_ON_DARK = LdlibUiStyle.SECONDARY;

    static String clipped(String text, int width) {
        if (width <= 0) return "";
        Font font = font();
        if (font.width(text) <= width) return text;
        return font.plainSubstrByWidth(text, Math.max(0, width - font.width("…"))) + "…";
    }

    static List<String> wrapped(Font font, String text, int width) {
        return wrapped(text, width, font::width);
    }

    /** Word-wrap {@code text} to {@code width}. Breaks at spaces when a line would not fit. */
    static List<String> wrapped(String text, int width, ToIntFunction<String> measure) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isEmpty() || width <= 0) {
            if (text != null && !text.isEmpty()) lines.add(text);
            return lines;
        }
        String rest = text;
        while (!rest.isEmpty()) {
            if (measure.applyAsInt(rest) <= width) {
                lines.add(rest);
                break;
            }
            String part = headByWidth(rest, width, measure);
            int breakAt = part.lastIndexOf(' ');
            if (breakAt > 0) part = part.substring(0, breakAt);
            if (part.isEmpty()) part = headByWidth(rest, Math.max(1, width), measure);
            if (part.isEmpty()) break;
            lines.add(part);
            rest = rest.substring(Math.min(rest.length(), part.length())).stripLeading();
        }
        return lines;
    }

    /**
     * Word wrap that keeps {@code word & word} on one line, so a button name such as
     * "Generate & Stage" is not broken at the spaces around "&".
     */
    static List<String> wrappedKeepingAmpersand(Font font, String text, int width) {
        return wrappedKeepingAmpersand(text, width, font::width);
    }

    static List<String> wrappedKeepingAmpersand(String text, int width, ToIntFunction<String> measure) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isEmpty() || width <= 0) {
            if (text != null && !text.isEmpty()) lines.add(text);
            return lines;
        }
        String rest = text;
        while (!rest.isEmpty()) {
            if (measure.applyAsInt(rest) <= width) {
                lines.add(rest);
                break;
            }
            int fit = headByWidth(rest, width, measure).length();
            int breakAt = lastWrapSpace(rest, fit, true);
            String part = breakAt > 0 ? rest.substring(0, breakAt) : "";
            if (part.isEmpty()) part = headByWidth(rest, Math.max(1, width), measure);
            if (part.isEmpty()) break;
            lines.add(part);
            rest = rest.substring(Math.min(rest.length(), part.length())).stripLeading();
        }
        return lines;
    }

    /**
     * Staging status is "{count} · {message}". When the whole line does not fit, break after
     * the first middle dot so the message stays on the next line. A message that is still
     * wider than {@code width} falls back to ordinary word wrap. A line that already fits
     * is returned unchanged, including when Chinese fits on one line.
     * The staging label joins these lines with a newline. LDLib2 Label lays text out with
     * Font.split, which keeps that newline as a hard break and still wraps a line that is too wide.
     */
    static List<String> stageStatusLines(String text, int width, ToIntFunction<String> measure) {
        if (text == null || text.isEmpty()) return List.of();
        if (width <= 0 || measure.applyAsInt(text) <= width) return List.of(text);
        String separator = " · ";
        int at = text.indexOf(separator);
        if (at >= 0) {
            String head = text.substring(0, at) + " ·";
            String tail = text.substring(at + separator.length());
            if (!head.isEmpty() && measure.applyAsInt(head) <= width) {
                List<String> lines = new ArrayList<>();
                lines.add(head);
                if (!tail.isEmpty()) {
                    if (measure.applyAsInt(tail) <= width) lines.add(tail);
                    else lines.addAll(wrapped(tail, width, measure));
                }
                return lines;
            }
        }
        return wrapped(text, width, measure);
    }

    /**
     * Wrap at {@code " · "} so each shortcut phrase stays together. A phrase that is itself
     * wider than {@code width} falls back to ordinary word wrap.
     */
    static List<String> wrappedAtSeparators(Font font, String text, int width) {
        return wrappedAtSeparators(text, width, font::width);
    }

    static List<String> wrappedAtSeparators(String text, int width, ToIntFunction<String> measure) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isEmpty() || width <= 0) {
            if (text != null && !text.isEmpty()) lines.add(text);
            return lines;
        }
        String separator = " · ";
        String[] segments = text.split(java.util.regex.Pattern.quote(separator), -1);
        String current = "";
        for (String segment : segments) {
            String candidate = current.isEmpty() ? segment : current + separator + segment;
            if (measure.applyAsInt(candidate) <= width) {
                current = candidate;
                continue;
            }
            if (!current.isEmpty()) {
                lines.add(current);
                current = "";
            }
            if (measure.applyAsInt(segment) <= width) {
                current = segment;
                continue;
            }
            List<String> broken = wrapped(segment, width, measure);
            if (broken.isEmpty()) continue;
            lines.addAll(broken.subList(0, broken.size() - 1));
            current = broken.get(broken.size() - 1);
        }
        if (!current.isEmpty()) lines.add(current);
        return lines;
    }

    /**
     * Display wrap for one staged script line. Breaks after spaces and commas, and after the
     * colon of a resource location, so {@code minecraft} and {@code stripped_oak_wood} stay whole
     * when a boundary fits. A token wider than {@code width} may still be hard-broken.
     * Concatenating the result restores {@code text}.
     */
    static List<String> wrappedScriptLine(String text, int width, ToIntFunction<String> measure) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isEmpty()) return lines;
        if (width <= 0) {
            lines.add(text);
            return lines;
        }
        int start = 0;
        while (start < text.length()) {
            String rest = text.substring(start);
            if (measure.applyAsInt(rest) <= width) {
                lines.add(rest);
                break;
            }
            int fit = headByWidth(rest, width, measure).length();
            int breakAt = lastScriptBoundary(rest, fit);
            if (breakAt <= 0) {
                breakAt = fit > 0 ? fit : rest.offsetByCodePoints(0, 1);
                breakAt = retreatFromIdentifier(rest, breakAt);
            }
            if (breakAt <= 0 || breakAt > rest.length()) breakAt = Math.min(rest.length(), 1);
            lines.add(rest.substring(0, breakAt));
            start += breakAt;
        }
        return lines;
    }

    /** Wrap a whole script, keeping source line breaks and blank lines. */
    static List<String> wrappedScript(String script, int width, ToIntFunction<String> measure) {
        List<String> lines = new ArrayList<>();
        if (script == null || script.isEmpty()) return lines;
        for (String line : script.split("\\R", -1)) {
            if (line.isEmpty()) lines.add("");
            else lines.addAll(wrappedScriptLine(line, width, measure));
        }
        return lines;
    }

    /** Rightmost space in the fitting prefix. Spaces around {@code &} are skipped when requested. */
    private static int lastWrapSpace(String text, int fit, boolean keepAmpersand) {
        int limit = Math.min(Math.max(fit, 0), text.length());
        int fallback = -1;
        for (int index = limit - 1; index > 0; index--) {
            if (text.charAt(index) != ' ') continue;
            if (fallback < 0) fallback = index;
            if (keepAmpersand && ampersandGlue(text, index)) continue;
            return index;
        }
        return fallback;
    }

    /** The space before or after {@code &} in {@code word & word}. */
    private static boolean ampersandGlue(String text, int space) {
        int left = space - 1;
        while (left >= 0 && text.charAt(left) != ' ') left--;
        int right = space + 1;
        while (right < text.length() && text.charAt(right) != ' ') right++;
        String before = text.substring(left + 1, space);
        String after = text.substring(space + 1, right);
        return ("&".equals(before) && !after.isEmpty()) || ("&".equals(after) && !before.isEmpty());
    }

    private static int lastScriptBoundary(String text, int fit) {
        int best = -1;
        int limit = Math.min(Math.max(fit, 0), text.length());
        for (int index = 0; index < limit; index++) {
            char character = text.charAt(index);
            int after = index + 1;
            if (character == ' ') {
                if (!text.substring(0, index).isBlank()) best = after;
            } else if (character == ',') {
                best = after;
            } else if (resourceLocationColon(text, index)) {
                best = after;
            }
        }
        return best;
    }

    private static boolean resourceLocationColon(String text, int colon) {
        if (colon <= 0 || colon + 1 >= text.length() || text.charAt(colon) != ':') return false;
        return scriptIdChar(text.charAt(colon - 1)) && scriptPathChar(text.charAt(colon + 1));
    }

    /**
     * If a hard break lands inside an identifier, move it back to the start of that identifier
     * so the next line can break on a colon instead. A blank left side, or an identifier that
     * already starts the line, keeps the hard break.
     */
    private static int retreatFromIdentifier(String text, int hard) {
        if (hard <= 0 || hard >= text.length()) return Math.max(hard, 1);
        if (!scriptIdChar(text.charAt(hard - 1)) || !scriptIdChar(text.charAt(hard))) return hard;
        int start = hard;
        while (start > 0 && scriptIdChar(text.charAt(start - 1))) start--;
        if (start <= 0 || text.substring(0, start).isBlank()) return hard;
        return start;
    }

    private static boolean scriptIdChar(char character) {
        return character == '_' || character == '.' || character == '-'
                || (character >= '0' && character <= '9')
                || (character >= 'A' && character <= 'Z')
                || (character >= 'a' && character <= 'z');
    }

    private static boolean scriptPathChar(char character) {
        return character == '/' || scriptIdChar(character);
    }

    private static String headByWidth(String text, int width, ToIntFunction<String> measure) {
        int end = 0;
        while (end < text.length()) {
            int next = text.offsetByCodePoints(end, 1);
            if (measure.applyAsInt(text.substring(0, next)) > width) break;
            end = next;
        }
        return text.substring(0, end);
    }

    static void drawWrapped(GuiGraphics graphics, Font font, String text, int x, int y, int width, int color) {
        int lineY = y;
        for (String line : wrapped(font, text, width)) {
            graphics.drawString(font, line, x, lineY, color, false);
            lineY += 11;
        }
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
