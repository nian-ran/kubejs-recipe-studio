package cn.howxu.kubejshandcopy;

import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.appliedenergistics.yoga.YogaOverflow;
import org.appliedenergistics.yoga.YogaPositionType;

import java.util.ArrayList;
import java.util.List;

/** Type-select list drawn with LDLib2 ModularUI widgets in the workshop overlay. */
final class WorkshopTypeListPanel {
    private final UIElement root = new UIElement().setAllowHitTest(false);
    private final UIElement body = WorkshopWidgets.catchAll(RecipeCreatorOverlay::clearTypeSearchFocus);
    private final Label searchLabel = new Label();
    private final TextField searchField = new TextField();
    private final Label searchHint = new Label();
    private final Button favoritesButton = WorkshopWidgets.button(RecipeCreatorOverlay::typeListToggleFavorites);
    private final Button groupToggleButton = WorkshopWidgets.button(RecipeCreatorOverlay::toggleVisibleTypeGroups);
    private final Button clearButton = WorkshopWidgets.button(RecipeCreatorOverlay::typeListClearSearch);
    private final UIElement listClip = new UIElement();
    private final UIElement listContent = new UIElement().setAllowHitTest(false);
    private final Label emptyLabel = new Label();
    private final WorkshopWidgets.PaintElement footerPaint = new WorkshopWidgets.PaintElement();
    private final UIElement footerLine = WorkshopWidgets.colorRect(LdlibUiStyle.BOTTOM);
    private final UIElement scrollbarTrack = new UIElement();
    private final UIElement scrollbarHandle = new UIElement();
    private String lastKey = "";
    private boolean built;

    UIElement root() {
        return root;
    }

    void attach(UIElement parent) {
        if (built) {
            return;
        }
        built = true;
        searchLabel.setAllowHitTest(false);
        LdlibUiStyle.applyTextFieldStyle(searchField);
        searchField.setTextResponder(RecipeCreatorOverlay::applyTypeSearch);
        searchField.textFieldStyle(style -> style.placeholder(net.minecraft.network.chat.Component.empty()));
        searchHint.setAllowHitTest(false);
        searchField.addEventListener(UIEvents.FOCUS, event -> RecipeCreatorOverlay.typeListSetSearchFocused(true));
        searchField.addEventListener(UIEvents.BLUR, event -> RecipeCreatorOverlay.typeListSetSearchFocused(false));
        groupToggleButton.style(style -> style.tooltips(Component.literal("")));
        listClip.layout(layout -> layout.overflow(YogaOverflow.HIDDEN));
        listClip.addChild(listContent);
        scrollbarTrack.style(style -> style.background(new ColorRectTexture(0x33000000)));
        scrollbarHandle.style(style -> style.background(LdlibUiStyle.scrollerTexture()));
        scrollbarTrack.addChild(scrollbarHandle);
        scrollbarTrack.addEventListener(UIEvents.MOUSE_DOWN, this::onScrollbarDown);
        scrollbarTrack.addEventListener(UIEvents.MOUSE_MOVE, this::onScrollbarDrag);
        listClip.addEventListener(UIEvents.MOUSE_WHEEL, event -> {
            if (event.deltaY == 0) return;
            RecipeCreatorOverlay.setTypeListScroll(RecipeCreatorOverlay.typeListScroll() + (event.deltaY < 0 ? 36 : -36));
            event.stopPropagation();
        });
        body.addChild(searchLabel);
        body.addChild(searchField);
        body.addChild(searchHint);
        body.addChild(favoritesButton);
        body.addChild(groupToggleButton);
        body.addChild(clearButton);
        body.addChild(listClip);
        body.addChild(emptyLabel);
        body.addChild(footerLine);
        footerPaint.setAllowHitTest(false);
        footerPaint.painter(this::paintFooter);
        body.addChild(footerPaint);
        body.addChild(scrollbarTrack);
        root.addChild(body);
        parent.addChild(root);
    }

    void blurSearch() {
        if (searchField.isFocused()) {
            searchField.blur();
        }
        RecipeCreatorOverlay.typeListSetSearchFocused(false);
    }

    void focusSearch() {
        searchField.focus();
        RecipeCreatorOverlay.typeListSetSearchFocused(true);
    }

    void sync(boolean visible, int editorOffsetX, int panelHeight) {
        root.setDisplay(visible);
        if (!visible || !built) {
            return;
        }
        int formWidth = RecipeCreatorOverlay.uiFormWidth();
        int top = RecipeCreatorOverlay.uiTop();
        WorkshopWidgets.abs(root, editorOffsetX, 42, formWidth, Math.max(1, panelHeight - 42));
        WorkshopWidgets.abs(body, 0, 0, formWidth, Math.max(1, panelHeight - 42));

        searchLabel.setText(RecipeCreatorOverlay.chromeText("type.search"));
        searchLabel.textStyle(style -> style.textColor(LdlibUiStyle.TEXT));
        WorkshopWidgets.abs(searchLabel, 16, 7, 40, 9);

        int searchX = RecipeCreatorOverlay.typeSearchX() - RecipeCreatorOverlay.uiLeft();
        int searchW = RecipeCreatorOverlay.typeSearchWidth();
        if (!searchField.isFocused() && !searchField.getValue().equals(RecipeCreatorOverlay.typeSearchValue())) {
            searchField.setText(RecipeCreatorOverlay.typeSearchValue(), false);
        }
        WorkshopWidgets.abs(searchField, searchX, 2, searchW, 20);
        boolean showHint = searchField.getValue() == null || searchField.getValue().isEmpty();
        searchHint.setDisplay(showHint);
        if (showHint) {
            searchHint.setText(RecipeCreatorOverlay.chromeText("type.search_hint"));
            searchHint.textStyle(style -> style.textColor(WorkshopWidgets.LABEL_ON_DARK).adaptiveWidth(false).fontSize(9));
            WorkshopWidgets.abs(searchHint, searchX + 6, 6, Math.max(1, searchW - 12), 12);
        }

        boolean favoritesOnly = RecipeCreatorOverlay.typeListFavoritesOnly();
        favoritesButton.setText(favoritesOnly
                ? RecipeCreatorOverlay.chromeText("type.favorites_on")
                : RecipeCreatorOverlay.chromeText("type.favorites"));
        WorkshopWidgets.abs(favoritesButton,
                RecipeCreatorOverlay.typeFavoritesButtonX() - RecipeCreatorOverlay.uiLeft(), 2, 62, 20);

        boolean allCollapsed = RecipeCreatorOverlay.areAllVisibleTypeGroupsCollapsed();
        groupToggleButton.setText(allCollapsed
                ? RecipeCreatorOverlay.chromeText("type.expand")
                : RecipeCreatorOverlay.chromeText("type.collapse"));
        groupToggleButton.style(style -> style.tooltips(Component.literal(allCollapsed
                ? RecipeCreatorOverlay.chromeText("type.expand_all_tooltip")
                : RecipeCreatorOverlay.chromeText("type.collapse_all_tooltip"))));
        WorkshopWidgets.abs(groupToggleButton,
                RecipeCreatorOverlay.typeGroupToggleButtonX() - RecipeCreatorOverlay.uiLeft(), 2, 48, 20);

        clearButton.setText(RecipeCreatorOverlay.chromeText("type.clear"));
        WorkshopWidgets.abs(clearButton, formWidth - 58, 2, 42, 20);

        int listTop = RecipeCreatorOverlay.typeListAreaTop() - 42;
        int listHeight = panelHeight - RecipeCreatorOverlay.typeListAreaTop() - RecipeCreatorOverlay.typeListBottomMargin();
        WorkshopWidgets.abs(listClip, 14, listTop, formWidth - 28, Math.max(1, listHeight));

        List<RecipeCreatorOverlay.TypeGroupLayout> groups = RecipeCreatorOverlay.typeGroupLayouts();
        long matching = groups.stream().flatMap(group -> group.matchingTypes().stream()).distinct().count();
        String key = groups.size() + ":" + matching + ":" + RecipeCreatorOverlay.typeListScroll()
                + ":" + favoritesOnly + ":" + RecipeCreatorOverlay.typeSearchValue()
                + ":" + formWidth + ":" + listHeight + ":" + RecipeCreatorOverlay.typeListCursor()
                + ":" + RecipeCreatorOverlay.typeListKeyboardSelected()
                + ":" + groups.stream().map(RecipeCreatorOverlay.TypeGroupLayout::key).toList();
        if (!key.equals(lastKey)) {
            lastKey = key;
            rebuildList(groups, formWidth - 28, listHeight);
        }

        emptyLabel.setDisplay(groups.isEmpty());
        if (groups.isEmpty()) {
            emptyLabel.setAllowHitTest(false);
            emptyLabel.setText(favoritesOnly
                    ? RecipeCreatorOverlay.chromeText("type.empty_favorites")
                    : RecipeCreatorOverlay.chromeText("type.empty_search"));
            emptyLabel.textStyle(style -> style.textColor(WorkshopWidgets.HINT_ON_DARK));
            WorkshopWidgets.abs(emptyLabel, 18, listTop + 10, formWidth - 40, 12);
        }

        int maxScroll = RecipeCreatorOverlay.maxTypeScroll();
        scrollbarTrack.setDisplay(maxScroll > 0);
        if (maxScroll > 0) {
            int trackX = formWidth - 14 - RecipeCreatorOverlay.typeListScrollbarWidth();
            WorkshopWidgets.abs(scrollbarTrack, trackX, listTop,
                    RecipeCreatorOverlay.typeListScrollbarHitWidth(), Math.max(1, listHeight));
            int handleH = RecipeCreatorOverlay.typeListScrollbarHandleHeight();
            int travel = Math.max(0, listHeight - handleH);
            int handleY = Math.round(travel * (RecipeCreatorOverlay.typeListScroll() / (float) maxScroll));
            WorkshopWidgets.abs(scrollbarHandle, 0, handleY, RecipeCreatorOverlay.typeListScrollbarWidth(), handleH);
        }

        WorkshopWidgets.abs(footerLine, 14, panelHeight - 42 - 42, formWidth - 28, 1);
        WorkshopWidgets.abs(footerPaint, 16, panelHeight - 42 - 31, Math.max(1, formWidth - 32), 22);
    }

    /** Help text width beside the category count. Matches the 16px side insets and the 12px gap. */
    static int footerHelpWidth(int formWidth, int countWidth) {
        return Math.max(1, formWidth - 16 - 16 - countWidth - 12);
    }

    private void paintFooter(GuiGraphics graphics) {
        var font = WorkshopWidgets.font();
        int formWidth = RecipeCreatorOverlay.uiFormWidth();
        var groups = RecipeCreatorOverlay.typeGroupLayouts();
        long matching = groups.stream().flatMap(group -> group.matchingTypes().stream()).distinct().count();
        String countText = RecipeCreatorOverlay.chromeText("type.count", groups.size(), matching);
        var visibleTypes = RecipeCreatorOverlay.typeListTypes();
        String help = visibleTypes.isEmpty() && matching > 0
                ? RecipeCreatorOverlay.chromeText("type.help_collapsed")
                : RecipeCreatorOverlay.chromeText("type.help");
        int countW = font.width(countText);
        int helpW = footerHelpWidth(formWidth, countW);
        int y = 0;
        for (String line : WorkshopWidgets.wrappedAtSeparators(font, help, helpW)) {
            graphics.drawString(font, line, 0, y, WorkshopWidgets.HINT_ON_DARK, false);
            y += 11;
        }
        graphics.drawString(font, countText, helpW + 12, 0, WorkshopWidgets.HINT_ON_DARK, false);
    }

    private void rebuildList(List<RecipeCreatorOverlay.TypeGroupLayout> groups, int listWidth, int listHeight) {
        listContent.clearAllChildren();
        int scroll = RecipeCreatorOverlay.typeListScroll();
        int cardWidth = RecipeCreatorOverlay.typeCardWidth();
        int headerH = RecipeCreatorOverlay.typeListGroupHeaderHeight();
        int cardH = RecipeCreatorOverlay.typeListCardHeight();
        RecipeSnippetGenerator.Type cursor = null;
        List<RecipeSnippetGenerator.Type> visible = RecipeCreatorOverlay.typeListTypes();
        if (RecipeCreatorOverlay.typeListKeyboardSelected() && !visible.isEmpty()) {
            cursor = visible.get(Math.min(RecipeCreatorOverlay.typeListCursor(), visible.size() - 1));
        }
        for (RecipeCreatorOverlay.TypeGroupLayout group : groups) {
            int headerY = group.headerOffset() - scroll;
            if (headerY >= 0 && headerY + headerH <= listHeight) {
                listContent.addChild(groupHeader(group, listWidth, headerY, headerH));
            }
            for (RecipeCreatorOverlay.TypeCardRow row : group.rows()) {
                int cardY = row.topOffset() - scroll;
                if (cardY < 0 || cardY + cardH > listHeight) continue;
                listContent.addChild(typeCard(row.first(), 0, cardY, cardWidth, cardH, row.first() == cursor));
                if (row.second() != null) {
                    listContent.addChild(typeCard(row.second(), cardWidth + 8, cardY, cardWidth, cardH, row.second() == cursor));
                }
            }
        }
        WorkshopWidgets.abs(listContent, 0, 0, listWidth, Math.max(1, listHeight));
    }

    private UIElement groupHeader(RecipeCreatorOverlay.TypeGroupLayout group, int listWidth, int y, int height) {
        UIElement header = new UIElement();
        header.addEventListener(UIEvents.MOUSE_DOWN, event -> {
            if (event.button == 0) {
                RecipeCreatorOverlay.typeListToggleGroup(group.key());
            }
            event.stopPropagation();
        });
        WorkshopWidgets.abs(header, 0, y, listWidth, height);
        UIElement accent = WorkshopWidgets.colorRect(LdlibUiStyle.ACCENT);
        WorkshopWidgets.abs(accent, 0, 3, 3, 11);
        header.addChild(accent);
        String title = RecipeCreatorOverlay.typeGroupTitle(group.key());
        String count = Integer.toString(group.matchingTypes().size());
        int countW = Math.max(10, WorkshopWidgets.font().width(count));
        int countX = listWidth - 39 - countW;
        Label titleLabel = new Label();
        titleLabel.setAllowHitTest(false);
        titleLabel.setText(WorkshopWidgets.clipped(title, Math.max(1, countX - 18)));
        titleLabel.textStyle(style -> style.textColor(LdlibUiStyle.TEXT));
        WorkshopWidgets.abs(titleLabel, 9, 4, Math.max(1, countX - 18), 9);
        header.addChild(titleLabel);
        Label countLabel = new Label();
        countLabel.setAllowHitTest(false);
        countLabel.setText(count);
        countLabel.textStyle(style -> style.textColor(LdlibUiStyle.SECONDARY));
        WorkshopWidgets.abs(countLabel, countX, 4, countW, 9);
        header.addChild(countLabel);
        UIElement rule = WorkshopWidgets.colorRect(LdlibUiStyle.BOTTOM);
        WorkshopWidgets.abs(rule, 0, 15, Math.max(1, listWidth - 34), 2);
        header.addChild(rule);
        boolean collapsed = RecipeCreatorOverlay.typeListGroupCollapsed(group.key());
        Button toggle = WorkshopWidgets.button(() -> RecipeCreatorOverlay.typeListToggleGroup(group.key()));
        toggle.setText(collapsed ? "+" : "−");
        toggle.style(style -> style.tooltips(Component.literal(collapsed
                ? RecipeCreatorOverlay.chromeText("type.expand_group")
                : RecipeCreatorOverlay.chromeText("type.collapse_group"))));
        WorkshopWidgets.abs(toggle, listWidth - 29, 1, 18, 16);
        header.addChild(toggle);
        return header;
    }

    private UIElement typeCard(RecipeSnippetGenerator.Type type, int x, int y, int width, int height, boolean selected) {
        UIElement card = new UIElement();
        card.style(style -> style.background(LdlibUiStyle.buttonBase()));
        boolean favorite = RecipeCreatorOverlay.typeListFavorite(type);
        card.style(style -> style.tooltips(Component.literal(type.label() + " · "
                + RecipeCreatorOverlay.typeGroupTitle(RecipeCreatorOverlay.typeGroupKey(type)))));
        if (selected) {
            card.style(style -> style.overlay(new ColorRectTexture(0x663A8EB2)));
        }
        card.addEventListener(UIEvents.MOUSE_DOWN, event -> {
            if (event.button == 0) {
                RecipeCreatorOverlay.moveTypeCursorTo(type);
                RecipeCreatorOverlay.selectRecipeType(type);
            }
            event.stopPropagation();
        });
        WorkshopWidgets.abs(card, x, y, width, height);
        Label name = new Label();
        name.setAllowHitTest(false);
        name.setText(WorkshopWidgets.clipped(type.label(), width - 40));
        name.textStyle(style -> style.textColor(LdlibUiStyle.TEXT));
        WorkshopWidgets.abs(name, 10, 10, Math.max(1, width - 40), 9);
        card.addChild(name);
        Button star = WorkshopWidgets.button(() -> {
            RecipeCreatorOverlay.moveTypeCursorTo(type);
            RecipeCreatorOverlay.toggleFavoriteRecipeType(type);
        });
        star.setText(favorite ? "★" : "☆");
        star.style(style -> style.tooltips(Component.literal(favorite
                ? RecipeCreatorOverlay.chromeText("type.unfavorite")
                : RecipeCreatorOverlay.chromeText("type.favorite"))));
        WorkshopWidgets.abs(star, width - 23, 4, 18, 20);
        card.addChild(star);
        return card;
    }

    private void onScrollbarDown(com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent event) {
        if (event.button != 0) return;
        int maxScroll = RecipeCreatorOverlay.maxTypeScroll();
        if (maxScroll <= 0) return;
        int listHeight = (int) scrollbarTrack.getSizeHeight();
        int handleH = RecipeCreatorOverlay.typeListScrollbarHandleHeight();
        int travel = Math.max(1, listHeight - handleH);
        int handleY = Math.round(travel * (RecipeCreatorOverlay.typeListScroll() / (float) maxScroll));
        float localY = event.y - scrollbarTrack.getPositionY();
        if (localY >= handleY && localY < handleY + handleH) {
            RecipeCreatorOverlay.typeListBeginScrollbarDrag((int) localY - handleY);
        } else {
            int page = Math.max(36, RecipeCreatorOverlay.typeListViewportHeight() - handleH);
            RecipeCreatorOverlay.setTypeListScroll(RecipeCreatorOverlay.typeListScroll() + (localY < handleY ? -page : page));
        }
        event.stopPropagation();
    }

    private void onScrollbarDrag(com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent event) {
        if (!RecipeCreatorOverlay.typeListScrollbarDragging()) return;
        int maxScroll = RecipeCreatorOverlay.maxTypeScroll();
        if (maxScroll <= 0) return;
        int listHeight = (int) scrollbarTrack.getSizeHeight();
        int handleH = RecipeCreatorOverlay.typeListScrollbarHandleHeight();
        int travel = Math.max(1, listHeight - handleH);
        float localY = event.y - scrollbarTrack.getPositionY();
        int offset = Math.max(0, Math.min(travel, Math.round(localY) - RecipeCreatorOverlay.typeListScrollbarDragOffset()));
        RecipeCreatorOverlay.setTypeListScroll(Math.round(offset * (maxScroll / (float) travel)));
        event.stopPropagation();
    }
}
