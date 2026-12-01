package cn.howxu.kubejshandcopy;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;

public final class CurrentRecipePanel {
    private static final Map<String, String> MATERIAL_SEARCH_TEXT = new HashMap<>();
    public record LoadedRecipe(String fragment, String recipeId, String recipeType,
                               RecipeDependencyModel.Definition definition) {
        public LoadedRecipe(String fragment, String recipeId, String recipeType) {
            this(fragment, recipeId, recipeType, null);
        }
    }

    public record StagedEntry(String title, String mod, String recipeType, String fragment, String recipeId,
                              RecipeDependencyModel.Definition definition) {
        public StagedEntry(String title, String mod, String recipeType, String fragment, String recipeId) {
            this(title, mod, recipeType, fragment, recipeId, null);
        }
        public StagedEntry {
            title = Objects.requireNonNullElse(title, PlayerText.tr("暂存配方"));
            mod = Objects.requireNonNullElse(mod, PlayerText.tr("其他"));
            recipeType = Objects.requireNonNullElse(recipeType, PlayerText.tr("未知类型"));
            fragment = Objects.requireNonNullElse(fragment, "");
            recipeId = Objects.requireNonNullElse(recipeId, "");
        }
    }
    private record RootChoice(String id, String text, CurrentRecipeReader.Entry entry, StagedEntry staged) { }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final int TEXT = LdlibUiStyle.TEXT;
    private static final int SECONDARY = LdlibUiStyle.SECONDARY;
    private static final int ACCENT = LdlibUiStyle.ACCENT;
    private static final int ROW_HEIGHT = 22;
    private static final int SCROLLER_HEIGHT = 15;
    private static final int SCROLLER_HIT_WIDTH = 13;

    private boolean open;
    private boolean detail;
    private boolean busy;
    private long requestVersion;
    private EditBox searchBox;
    private static boolean ldlibDecorations;
    private AeCodeBox codeBox;
    private Font editorFont;
    private String query = "";
    private boolean nodeSearchMode;
    private String codeText = "";
    private boolean codeScrollerDragging;
    private int codeScrollerDragOffset;
    private String message =PlayerText.tr("仅显示 KubeJS 新增或修改配方之间的材料关系。");
    private List<CurrentRecipeReader.Entry> entries = List.of();
    private List<StagedEntry> staged = List.of();
    private Map<String, RecipeDependencyModel.Definition> liveDefinitions = Map.of();
    private final AeRecipeGraphCanvas graph = new AeRecipeGraphCanvas();
    private List<RootChoice> roots = List.of();
    private boolean rootsDirty = true;
    private boolean graphDirty = true;
    private boolean stagedSource;
    private boolean choosingRoot;
    private boolean allTreesView;
    private boolean fullscreen;
    private String selectedRootId = "";
    private int rootScroll;
    private int rootCursor;
    private boolean rootScrollerDragging;
    private int rootScrollerDragOffset;
    private CurrentRecipeReader.Entry selectedEntry;
    private StagedEntry selectedStaged;
    private int left;
    private int top;
    private int width;
    private int height;

    public boolean isOpen() { return open; }
    public boolean isFullscreen() { return fullscreen; }
    public void setFullscreen(boolean value) {
        fullscreen = value;
        if (value) {
            choosingRoot = false;
            clearFocus();
        }
    }
    public void open() {
        boolean leavingNodeSearch = nodeSearchMode;
        open = true; detail = false; choosingRoot = false; allTreesView = false; fullscreen = false;
        nodeSearchMode = false;
        if (leavingNodeSearch) {
            query = "";
            if (searchBox != null) searchBox.setValue("");
        }
        graph.setSearchQuery("");
        clearFocus();
        ensureSearch(Minecraft.getInstance().font);
        refresh();
    }
    public void openEntryFromJei(CurrentRecipeReader.Entry entry) {
        open = true; detail = true; choosingRoot = false; allTreesView = false; fullscreen = false;
        stagedSource = false; nodeSearchMode = false; query = ""; selectedRootId = entry.id();
        if (searchBox != null) searchBox.setValue("");
        entries = List.of(entry); liveDefinitions = Map.of(); roots = List.of();
        rootsDirty = graphDirty = true;
        graph.setSearchQuery(""); clearFocus(); ensureSearch(Minecraft.getInstance().font);
        selectedEntry = entry; selectedStaged = null; setCode("");
        loadEntry(entry);
    }
    public void close() {
        open = false; busy = false; requestVersion++;
        fullscreen = false;
        codeScrollerDragging = rootScrollerDragging = false;
        clearFocus();
        entries = List.of(); liveDefinitions = Map.of(); roots = List.of();
        selectedEntry = null; selectedStaged = null;
        rootsDirty = graphDirty = true;
        graph.setDefinitions(List.of());
        setCode("");
    }
    public void clearFocus() {
        if (searchBox != null) searchBox.setFocused(false);
        if (codeBox != null) codeBox.setFocused(false);
    }
    public boolean hasTextFocus() {
        return searchBox != null && searchBox.isFocused() || codeBox != null && codeBox.isFocused();
    }
    public boolean handleEscape() {
        if (detail) { returnToTree(); return true; }
        if (choosingRoot) { choosingRoot = false; clearFocus(); return true; }
        return false;
    }
    public void setStagedRecipes(List<StagedEntry> recipes) {
        List<StagedEntry> snapshot = List.copyOf(recipes);
        if (!snapshot.equals(staged)) {
            staged = snapshot;
            rootsDirty = graphDirty = true;
        }
    }
    public void render(GuiGraphics graphics, Font font, int left, int top, int width, int height,
                       int mouseX, int mouseY) {
        this.left = left; this.top = top; this.width = width; this.height = height;
        if (fullscreen) {
            ensureGraph();
            graph.render(graphics, font, left, top, width, height, mouseX, mouseY, true);
            return;
        }
        ensureSearch(font);
        if (detail) drawDetail(graphics, font, mouseX, mouseY);
        else drawGraph(graphics, font, mouseX, mouseY);
    }

    void paintDecorations(GuiGraphics graphics, Font font, int left, int top, int width, int height,
                          int mouseX, int mouseY) {
        ldlibDecorations = true;
        try {
            render(graphics, font, left, top, width, height, mouseX, mouseY);
        } finally {
            ldlibDecorations = false;
        }
    }
    private void applySearchValue(String value) {
        ensureSearch(Minecraft.getInstance().font);
        if (value == null) value = "";
        if (!searchBox.getValue().equals(value)) searchBox.setValue(value);
    }

    private void ensureSearch(Font font) {
        if (searchBox != null) return;
        searchBox = new EditBox(font, 0, 0, 100, 18, Component.literal(PlayerText.tr("搜索根配方")));
        searchBox.setMaxLength(512); searchBox.setBordered(false);
        searchBox.setTextColor(LdlibUiStyle.TEXT_FIELD_TEXT); searchBox.setTextShadow(false); searchBox.setValue(query);
        searchBox.setResponder(value -> {
            query = value.strip().toLowerCase(Locale.ROOT);
            if (nodeSearchMode) {
                graph.setSearchQuery(query);
                rootsDirty = graphDirty = true;
                if (query.isBlank()) choosingRoot = false;
                else if (!allTreesView) choosingRoot = true;
                return;
            }
            rootsDirty = graphDirty = true;
            if (!allTreesView) choosingRoot = true;
            rootScroll = rootCursor = 0;
        });
    }
    private void drawGraph(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        if (!fullscreen) graphics.drawString(font, tr("recipe_tree.title"), left + 14, top + 49, TEXT, false);
        drawSearch(graphics, mouseX, mouseY);
        drawButton(graphics, font, refreshButtonX(), toolbarY(), 60, 22,
                busy ? tr("recipe_tree.loading") : tr("recipe_tree.refresh"), mouseX, mouseY, !busy);
        drawSourceTab(graphics, font, searchModeButtonX(), toolbarY(), 56, 22,
                nodeSearchMode ? tr("recipe_tree.search_items") : tr("recipe_tree.search_roots"), mouseX, mouseY, nodeSearchMode);
        drawSourceTab(graphics, font, allTreesButtonX(), toolbarY(), 52, 22,
                allTreesView ? tr("recipe_tree.single") : tr("recipe_tree.overview"), mouseX, mouseY, allTreesView);
        int half = (width - 34) / 2;
        drawSourceTab(graphics, font, left + 14, sourceTabsY(), half, 22,
                tr("recipe_tree.live_count", entries.size()), mouseX, mouseY, !stagedSource);
        drawSourceTab(graphics, font, left + 20 + half, sourceTabsY(), half, 22,
                tr("recipe_tree.staged_count", staged.size()), mouseX, mouseY, stagedSource);
        ensureGraph();
        RootChoice selected = currentRoot();
        String selector = allTreesView
                ? PlayerText.tr("总览全部配方树 · ") + PlayerText.tr("%s 棵（点击选择单个根配方）", roots.size())
                : (choosingRoot ? "▲ " : "▼ ") + (selected == null ? PlayerText.tr("选择根配方…") : selected.text());
        drawButton(graphics, font, left + 14, rootSelectorY(), width - 28, 22,
                clipped(font, selector, width - 48),
                mouseX, mouseY, true);
        if (choosingRoot) drawRootPicker(graphics, font, mouseX, mouseY);
        else graph.render(graphics, font, left + 14, graphTop(), width - 28, graphHeight(), mouseX, mouseY);
        String hint = nodeSearchMode ? choosingRoot
                ? query.isBlank() ? PlayerText.tr("输入物品名称或 ID，搜索当前来源中包含该物品的配方。")
                : PlayerText.tr("找到 ") + PlayerText.tr("%s 条相关配方；选择一条后可在树中定位物品节点。", roots.size())
                : query.isBlank() ? PlayerText.tr("物品搜索：输入物品名称或 ID，查找配方原料与产物。")
                : PlayerText.tr("物品搜索：") + PlayerText.tr("%s · Enter 下一个，Shift+Enter 上一个 · 折叠分支会自动展开。", graph.searchSummary())
                : choosingRoot ? PlayerText.tr("配方 ") + PlayerText.tr("%s · 搜索支持 ID / 类型 / 产物", rootRange())
                : allTreesView ? PlayerText.tr("总览默认聚焦连线；单击固定焦点，右上角折叠；L 切换连线，A 切换单树。")
                : tr("recipe_tree.hint");
        String status = !busy && !choosingRoot && (graph.hasRoot() || allTreesView) ? graph.statusText() : message;
        drawGraphFooterText(graphics, font, hint, status);
        int unit = graphButtonWidth();
        drawButton(graphics, font, graphButtonX(0), top + height - 32, unit, 23, tr("recipe_tree.zoom_out"), mouseX, mouseY, graph.hasRoot());
        drawButton(graphics, font, graphButtonX(1), top + height - 32, unit, 23, tr("recipe_tree.fit"), mouseX, mouseY, graph.hasRoot());
        drawButton(graphics, font, graphButtonX(2), top + height - 32, unit, 23, tr("recipe_tree.zoom_in"), mouseX, mouseY, graph.hasRoot());
        drawButton(graphics, font, graphButtonX(3), top + height - 32, unit, 23, tr("recipe_tree.expand"), mouseX, mouseY, graph.hasRoot());
        drawButton(graphics, font, graphButtonX(4), top + height - 32, unit, 23, tr("recipe_tree.collapse"), mouseX, mouseY, graph.hasRoot());
        drawButton(graphics, font, graphButtonX(5), top + height - 32, unit, 23, tr("recipe_tree.detail"), mouseX, mouseY, selected != null);
        drawGraphControlTooltip(graphics, font, mouseX, mouseY, half, unit);
    }

    private void drawGraphControlTooltip(GuiGraphics graphics, Font font, int mouseX, int mouseY,
                                        int sourceWidth, int buttonWidth) {
        String key = null;
        if (inside(mouseX, mouseY, refreshButtonX(), toolbarY(), 60, 22)) {
            key = "screen.kubejs_hand_copy.recipe_tree.tooltip.refresh";
        } else if (inside(mouseX, mouseY, searchModeButtonX(), toolbarY(), 56, 22)) {
            key = nodeSearchMode ? "screen.kubejs_hand_copy.recipe_tree.tooltip.search_roots"
                    : "screen.kubejs_hand_copy.recipe_tree.tooltip.search_nodes";
        } else if (inside(mouseX, mouseY, allTreesButtonX(), toolbarY(), 52, 22)) {
            key = allTreesView ? "screen.kubejs_hand_copy.recipe_tree.tooltip.single_tree"
                    : "screen.kubejs_hand_copy.recipe_tree.tooltip.all_trees";
        } else if (inside(mouseX, mouseY, left + 14, sourceTabsY(), sourceWidth, 22)) {
            key = "screen.kubejs_hand_copy.recipe_tree.tooltip.live_source";
        } else if (inside(mouseX, mouseY, left + 20 + sourceWidth, sourceTabsY(), sourceWidth, 22)) {
            key = "screen.kubejs_hand_copy.recipe_tree.tooltip.staged_source";
        } else if (!choosingRoot && inside(mouseX, mouseY, left + 14, rootSelectorY(), width - 28, 22)) {
            key = allTreesView ? "screen.kubejs_hand_copy.recipe_tree.tooltip.select_tree"
                    : "screen.kubejs_hand_copy.recipe_tree.tooltip.select_root";
        } else if (inside(mouseX, mouseY, graphButtonX(0), top + height - 32, buttonWidth, 23)) {
            key = "screen.kubejs_hand_copy.recipe_tree.tooltip.zoom_out";
        } else if (inside(mouseX, mouseY, graphButtonX(1), top + height - 32, buttonWidth, 23)) {
            key = "screen.kubejs_hand_copy.recipe_tree.tooltip.fit";
        } else if (inside(mouseX, mouseY, graphButtonX(2), top + height - 32, buttonWidth, 23)) {
            key = "screen.kubejs_hand_copy.recipe_tree.tooltip.zoom_in";
        } else if (inside(mouseX, mouseY, graphButtonX(3), top + height - 32, buttonWidth, 23)) {
            key = "screen.kubejs_hand_copy.recipe_tree.tooltip.expand";
        } else if (inside(mouseX, mouseY, graphButtonX(4), top + height - 32, buttonWidth, 23)) {
            key = "screen.kubejs_hand_copy.recipe_tree.tooltip.collapse";
        } else if (inside(mouseX, mouseY, graphButtonX(5), top + height - 32, buttonWidth, 23)) {
            key = "screen.kubejs_hand_copy.recipe_tree.tooltip.detail";
        }
        if (key != null) LdlibUiStyle.drawTooltip(graphics, font, Component.translatable(key), mouseX, mouseY,
                left, top, width, height);
    }
    private void drawSearch(GuiGraphics graphics, int mouseX, int mouseY) {
        int x = left + 14, y = toolbarY(), fieldWidth = toolbarSearchWidth();
        if (ldlibDecorations) {
            WorkshopTreePanel.recordField("tree_search", x, y, fieldWidth, 22,
                    searchBox == null ? "" : searchBox.getValue(), this::applySearchValue);
            return;
        }
        LdlibUiStyle.positionTextField(searchBox, x, y, fieldWidth, 22);
        LdlibUiStyle.drawTextFieldBackground(graphics, x, y, fieldWidth, 22, searchBox.isFocused());
        searchBox.setHint(LdlibUiStyle.textFieldHint(nodeSearchMode
                ? PlayerText.tr("搜索物品名称或 ID") : PlayerText.tr("搜索根配方 ID / 类型 / 产物")));
        searchBox.render(graphics, mouseX, mouseY, 0.0F);
    }
    private void rebuildRoots() {
        if (!rootsDirty) return;
        rootsDirty = false;
        List<RootChoice> choices = new ArrayList<>();
        if (stagedSource) {
            for (int index = 0; index < staged.size(); index++) {
                StagedEntry entry = staged.get(index);
                if (matches(entry)) choices.add(new RootChoice(stagedId(entry, index), stagedTitle(entry), null, entry));
            }
        } else {
            for (CurrentRecipeReader.Entry entry : entries) if (matches(entry)) choices.add(
                    new RootChoice(entry.id(), liveRootTitle(entry) + " · " + entry.id(), entry, null));
        }
        roots = List.copyOf(choices);
        rootCursor = Math.clamp(rootCursor, 0, Math.max(0, roots.size() - 1));
        rootScroll = Math.clamp(rootScroll, 0, Math.max(0, roots.size() - visibleRootRows()));
        if (currentRoot() == null && !roots.isEmpty()) { selectedRootId = roots.getFirst().id(); graphDirty = true; }
    }
    private RootChoice currentRoot() {
        for (RootChoice choice : roots) if (choice.id().equals(selectedRootId)) return choice;
        return null;
    }
    private void ensureGraph() {
        rebuildRoots();
        if (!graphDirty) return;
        graphDirty = false;
        Map<String, RecipeDependencyModel.Definition> definitions = new LinkedHashMap<>(liveDefinitions);
        if (stagedSource) {
            for (int index = 0; index < staged.size(); index++) {
                StagedEntry entry = staged.get(index);
                String id = stagedId(entry, index);
                RecipeDependencyModel.Definition projected = entry.definition();
                if (projected == null) projected = new RecipeDependencyModel.Definition(id, entry.recipeType(),
                        List.of(), List.of(), PlayerText.tr("此暂存片段没有材料快照；可查看完整配方代码。"));
                if (!id.equals(projected.id())) projected = new RecipeDependencyModel.Definition(id, projected.type(),
                        projected.inputs(), projected.outputs(), projected.note(), projected.displayMaterial());
                definitions.put(id, projected);
            }
        }
        graph.setDefinitions(List.copyOf(definitions.values()));
        if (allTreesView) {
            graph.selectRoots(roots.stream().map(RootChoice::id).toList());
        } else {
            RootChoice selected = currentRoot();
            graph.selectRoot(selected == null ? "" : selected.id());
        }
    }
    private static String stagedId(StagedEntry entry, int index) {
        if (entry.definition() != null && !entry.definition().id().isBlank()) return entry.definition().id();
        return entry.recipeId().isBlank() ? "kubejs_hand_copy:staged_" + (index + 1) : entry.recipeId();
    }
    private static String stagedTitle(StagedEntry entry) {
        if (entry.definition() != null && !entry.definition().outputs().isEmpty()) {
            return entry.definition().outputs().stream().limit(3).map(CurrentRecipePanel::materialTitle)
                    .collect(java.util.stream.Collectors.joining(" / ")) + " · " + entry.title();
        }
        if (entry.definition() != null && !entry.definition().inputs().isEmpty()) {
            return PlayerText.tr("产物未确定 · 代表：") + materialTitle(entry.definition().inputs().getFirst()) + " · " + entry.title();
        }
        if (entry.definition() != null && entry.definition().displayMaterial() != null) {
            return PlayerText.tr("产物未确定 · 代表：") + materialTitle(entry.definition().displayMaterial()) + " · " + entry.title();
        }
        return entry.title() + " · " + entry.recipeType();
    }
    private String liveRootTitle(CurrentRecipeReader.Entry entry) {
        RecipeDependencyModel.Definition definition = liveDefinitions.get(entry.id());
        if (definition == null) return entry.outputName();
        if (!definition.outputs().isEmpty()) {
            return definition.outputs().stream().limit(3).map(CurrentRecipePanel::materialTitle)
                    .collect(java.util.stream.Collectors.joining(" / "));
        }
        if (!definition.inputs().isEmpty()) {
            return PlayerText.tr("产物未确定 · 代表：") + materialTitle(definition.inputs().getFirst());
        }
        if (definition.displayMaterial() != null) {
            return PlayerText.tr("产物未确定 · 代表：") + materialTitle(definition.displayMaterial());
        }
        return entry.outputName();
    }
    private static String materialTitle(RecipeDependencyModel.Material material) {
        if (!material.alternatives().isEmpty()) return materialTitle(material.alternatives().getFirst());
        if (material.kind() == RecipeDependencyModel.Kind.ITEM) {
            ResourceLocation id = ResourceLocation.tryParse(material.id());
            if (id != null) {
                if (material.tag()) {
                    var values = BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM, id));
                    var first = values.flatMap(set -> set.stream().findFirst());
                    if (first.isPresent()) {
                        ItemStack sample = new ItemStack(first.get().value());
                        return sample.getHoverName().getString() + "（#" + material.id() + "）";
                    }
                } else if (BuiltInRegistries.ITEM.containsKey(id)) {
                    return new ItemStack(BuiltInRegistries.ITEM.get(id)).getHoverName().getString()
                            + (material.amount() > 1 ? " ×" + (long) material.amount() : "");
                }
            }
        }
        return (material.tag() ? "#" : "") + material.id();
    }
    private boolean matches(CurrentRecipeReader.Entry entry) {
        if (nodeSearchMode) {
            if (query.isEmpty()) return true;
            RecipeDependencyModel.Definition definition = liveDefinitions.get(entry.id());
            return matchesDefinition(definition, entry.id() + " " + entry.type() + " " + entry.outputName(), query);
        }
        return query.isEmpty() || (entry.id() + " " + entry.type() + " " + entry.outputName() + " " + liveRootTitle(entry))
                .toLowerCase(Locale.ROOT).contains(query);
    }
    private boolean matches(StagedEntry entry) {
        if (nodeSearchMode) {
            if (query.isEmpty()) return true;
            return matchesDefinition(entry.definition(), entry.title() + " " + entry.recipeType() + " " + entry.recipeId(), query);
        }
        return query.isEmpty() || (entry.title() + " " + entry.mod() + " " + entry.recipeType() + " " + entry.fragment())
                .toLowerCase(Locale.ROOT).contains(query);
    }
    private static boolean matchesDefinition(RecipeDependencyModel.Definition definition, String fallback, String query) {
        if (fallback.toLowerCase(Locale.ROOT).contains(query)) return true;
        if (definition == null) return false;
        for (RecipeDependencyModel.Material material : definition.inputs()) {
            if (materialSearchText(material).contains(query)) return true;
        }
        for (RecipeDependencyModel.Material material : definition.outputs()) {
            if (materialSearchText(material).contains(query)) return true;
        }
        if (definition.displayMaterial() != null && materialSearchText(definition.displayMaterial()).contains(query)) return true;
        return false;
    }
    static String materialSearchText(RecipeDependencyModel.Material material) {
        String key = material.key();
        synchronized (MATERIAL_SEARCH_TEXT) {
            String cached = MATERIAL_SEARCH_TEXT.get(key);
            if (cached != null) return cached;
        }
        StringBuilder text = new StringBuilder(material.label()).append(' ').append(material.id())
                .append(' ').append(material.constraint())
                .append(' ').append(RecipeDependencyModel.displayConstraint(material.constraint()));
        for (RecipeDependencyModel.Material alternative : material.alternatives()) {
            text.append(' ').append(materialSearchText(alternative));
        }
        ResourceLocation id = ResourceLocation.tryParse(material.id());
        if (id != null && material.kind() == RecipeDependencyModel.Kind.ITEM) {
            if (material.tag()) {
                BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM, id)).ifPresent(values -> values.forEach(holder -> {
                    ItemStack stack = new ItemStack(holder.value());
                    text.append(' ').append(BuiltInRegistries.ITEM.getKey(holder.value()))
                            .append(' ').append(stack.getHoverName().getString());
                }));
            } else if (BuiltInRegistries.ITEM.containsKey(id)) {
                ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(id));
                text.append(' ').append(stack.getHoverName().getString());
            }
        } else if (id != null && material.kind() == RecipeDependencyModel.Kind.FLUID) {
            if (material.tag()) {
                BuiltInRegistries.FLUID.getTag(TagKey.create(Registries.FLUID, id)).ifPresent(values -> values.forEach(holder ->
                        text.append(' ').append(BuiltInRegistries.FLUID.getKey(holder.value()))));
            } else if (BuiltInRegistries.FLUID.containsKey(id)) {
                text.append(' ').append(BuiltInRegistries.FLUID.getKey(BuiltInRegistries.FLUID.get(id)));
            }
        }
        String searchable = text.toString().toLowerCase(Locale.ROOT);
        synchronized (MATERIAL_SEARCH_TEXT) {
            if (MATERIAL_SEARCH_TEXT.size() > 8192) MATERIAL_SEARCH_TEXT.clear();
            MATERIAL_SEARCH_TEXT.put(key, searchable);
        }
        return searchable;
    }
    private void drawRootPicker(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        LdlibUiStyle.drawPanelBackground(graphics, left + 13, graphTop(), width - 26, graphHeight());
        if (roots.isEmpty()) {
            graphics.drawString(font, PlayerText.tr("没有匹配的配方。"), left + 22, graphTop() + 10, SECONDARY, false);
            drawRootScroller(graphics, 0, 0);
            return;
        }
        rootScroll = Math.clamp(rootScroll, 0, Math.max(0, roots.size() - visibleRootRows()));
        RootChoice hoveredChoice = null;
        for (int row = 0; row < visibleRootRows() && rootScroll + row < roots.size(); row++) {
            int index = rootScroll + row, y = graphTop() + 4 + row * ROW_HEIGHT;
            boolean highlighted = inside(mouseX, mouseY, left + 15, y, width - 42, ROW_HEIGHT)
                    || rootCursor == index;
            if (inside(mouseX, mouseY, left + 15, y, width - 42, ROW_HEIGHT)) hoveredChoice = roots.get(index);
            LdlibUiStyle.drawButtonBackground(graphics, left + 15, y, width - 42,
                    ROW_HEIGHT - 1, highlighted);
            LdlibUiStyle.drawButtonLabel(graphics, font, roots.get(index).text(), left + 21, y,
                    width - 58, ROW_HEIGHT - 1, highlighted, true, false);
        }
        drawRootScroller(graphics, roots.size() - visibleRootRows(), rootScroll);
        if (hoveredChoice != null) {
            String recipeType = hoveredChoice.entry() != null ? hoveredChoice.entry().type()
                    : hoveredChoice.staged() != null ? hoveredChoice.staged().recipeType() : PlayerText.tr("未知类型");
            String details = PlayerText.tr("%s\n类型：%s\nID：%s", hoveredChoice.text(), recipeType, hoveredChoice.id());
            LdlibUiStyle.drawTooltip(graphics, font, Component.literal(details), mouseX, mouseY,
                    left, top, width, height);
        }
    }
    private void drawRootScroller(GuiGraphics graphics, int maxScroll, int currentScroll) {
        int trackTop = rootScrollerTrackTop();
        int trackHeight = rootScrollerTrackHeight();
        int travel = Math.max(0, trackHeight - SCROLLER_HEIGHT);
        int handleY = trackTop;
        if (maxScroll > 0 && travel > 0) {
            handleY += Math.round(travel * (Math.clamp(currentScroll, 0, maxScroll) / (float) maxScroll));
        }
        LdlibUiStyle.drawSmallScroller(graphics, rootScrollerX(), handleY, maxScroll > 0);
    }
    private boolean handleRootScrollerClick(double mouseX, double mouseY) {
        int maxScroll = Math.max(0, roots.size() - visibleRootRows());
        if (maxScroll <= 0) return false;
        int trackTop = rootScrollerTrackTop();
        int trackHeight = rootScrollerTrackHeight();
        if (!inside(mouseX, mouseY, rootScrollerX() - 3, trackTop, SCROLLER_HIT_WIDTH, trackHeight)) return false;

        int travel = Math.max(0, trackHeight - SCROLLER_HEIGHT);
        int handleY = trackTop + (travel == 0 ? 0
                : Math.round(travel * (Math.clamp(rootScroll, 0, maxScroll) / (float) maxScroll)));
        if (mouseY >= handleY && mouseY < handleY + SCROLLER_HEIGHT) {
            rootScrollerDragging = true;
            rootScrollerDragOffset = (int) mouseY - handleY;
        } else {
            int pageStep = Math.max(1, visibleRootRows() - 1);
            setRootScroll(rootScroll + (mouseY < handleY ? -pageStep : pageStep), maxScroll);
        }
        return true;
    }
    private void moveRootScroller(double mouseY) {
        int maxScroll = Math.max(0, roots.size() - visibleRootRows());
        int trackTop = rootScrollerTrackTop();
        int travel = Math.max(0, rootScrollerTrackHeight() - SCROLLER_HEIGHT);
        if (maxScroll <= 0 || travel <= 0) {
            setRootScroll(0, maxScroll);
            return;
        }
        double offset = Math.clamp(mouseY - rootScrollerDragOffset - trackTop, 0, travel);
        setRootScroll((int) Math.round(offset / travel * maxScroll), maxScroll);
    }
    private void setRootScroll(int scroll, int maxScroll) {
        rootScroll = Math.clamp(scroll, 0, maxScroll);
        if (!roots.isEmpty()) {
            rootCursor = Math.clamp(rootCursor, rootScroll,
                    Math.min(roots.size() - 1, rootScroll + visibleRootRows() - 1));
        }
    }
    private void chooseRoot(int index) {
        rebuildRoots();
        if (index < 0 || index >= roots.size()) return;
        selectedRootId = roots.get(index).id(); rootCursor = index; choosingRoot = false;
        allTreesView = false; graphDirty = true;
        rootScrollerDragging = false;
        clearFocus(); ensureGraph();
    }
    private void toggleAllTreesView() {
        allTreesView = !allTreesView;
        choosingRoot = false;
        rootScroll = rootCursor = 0;
        rootsDirty = graphDirty = true;
        clearFocus();
        ensureGraph();
    }
    private void toggleSearchMode() {
        nodeSearchMode = !nodeSearchMode;
        query = "";
        graph.setSearchQuery("");
        choosingRoot = false;
        rootScroll = rootCursor = 0;
        rootsDirty = graphDirty = true;
        if (searchBox != null) {
            searchBox.setValue("");
            searchBox.setHint(LdlibUiStyle.textFieldHint(nodeSearchMode
                    ? PlayerText.tr("搜索物品名称或 ID") : PlayerText.tr("搜索根配方 ID / 类型 / 产物")));
        }
        clearFocus();
        ensureGraph();
    }
    private void switchSource(boolean stagedSource) {
        this.stagedSource = stagedSource;
        rootsDirty = graphDirty = true; rootScroll = rootCursor = 0;
        choosingRoot = nodeSearchMode && !query.isBlank() && !allTreesView;
        rootScrollerDragging = false;
        clearFocus(); ensureGraph();
    }
    private void openGraphRecipe(String id) {
        // Details use the normal editor page; leave canvas-only mode before switching views.
        if (fullscreen) fullscreen = false;
        if (stagedSource) for (int index = 0; index < staged.size(); index++) {
            if (stagedId(staged.get(index), index).equals(id)) { openStaged(staged.get(index)); return; }
        }
        entries.stream().filter(entry -> entry.id().equals(id)).findFirst().ifPresent(this::openEntry);
    }
    private void refresh() {
        synchronized (MATERIAL_SEARCH_TEXT) { MATERIAL_SEARCH_TEXT.clear(); }
        long request = ++requestVersion;
        busy = true; entries = List.of(); liveDefinitions = Map.of(); rootsDirty = graphDirty = true;
        message =PlayerText.tr("正在读取 KubeJS 新增或修改的配方…");
        CurrentRecipeReader.readAllAsync().thenCompose(CurrentRecipeReader::encodeAllAsync)
                .whenComplete((encoded, failure) -> Minecraft.getInstance().execute(() -> {
            if (!open || request != requestVersion) return;
            busy = false;
            if (failure != null) { message =PlayerText.tr("读取失败：%s", failureMessage(failure)); return; }
            installEncoded(encoded);
            message =entries.isEmpty() ? PlayerText.tr("没有已生效的 KubeJS 新增或修改配方。") : PlayerText.tr("已读取 %s 个修改配方；原料叶仅展开已修改配方。", entries.size());
        }));
    }
    private void installEncoded(List<CurrentRecipeReader.EncodedEntry> encoded) {
        entries = encoded.stream().map(CurrentRecipeReader.EncodedEntry::entry).toList();
        Map<String, RecipeDependencyModel.Definition> definitions = new LinkedHashMap<>();
        for (CurrentRecipeReader.EncodedEntry item : encoded) {
            CurrentRecipeReader.Entry entry = item.entry();
            RecipeDependencyModel.Definition definition;
            try {
                definition = item.json() == null ? new RecipeDependencyModel.Definition(entry.id(), entry.type(),
                        List.of(), List.of(), PlayerText.tr("无法读取配方结构：") + item.error())
                        : RecipeDependencyModel.fromJson(entry.id(), entry.type(), item.json());
            } catch (RuntimeException exception) {
                definition = new RecipeDependencyModel.Definition(entry.id(), entry.type(), List.of(), List.of(),
                        PlayerText.tr("无法解析材料关系：") + exception.getMessage());
            }
            definitions.put(entry.id(), withRuntimeMaterials(definition, item.runtimeDefinition()));
        }
        liveDefinitions = java.util.Collections.unmodifiableMap(definitions); rootsDirty = graphDirty = true;
    }

    private static RecipeDependencyModel.Definition withRuntimeMaterials(RecipeDependencyModel.Definition definition,
                                                                         RecipeDependencyModel.Definition runtime) {
        if (runtime == null) return definition;
        boolean useInputs = !hasConcreteMaterial(definition.inputs()) && !runtime.inputs().isEmpty();
        boolean useOutputs = !hasConcreteMaterial(definition.outputs()) && !runtime.outputs().isEmpty();
        RecipeDependencyModel.Material display = definition.displayMaterial() == null
                ? runtime.displayMaterial() : definition.displayMaterial();
        if (!useInputs && !useOutputs && display == definition.displayMaterial()) return definition;
        String note = definition.note();
        if (useOutputs) note = note.replace(PlayerText.tr("未提取到固定物品或流体产出"), "");
        if (useInputs || useOutputs) note += PlayerText.tr("；部分材料由配方运行时接口补全，已有 JSON 材料优先");
        if (!runtime.note().isBlank()) note += "；" + runtime.note();
        return new RecipeDependencyModel.Definition(definition.id(), definition.type(),
                useInputs ? runtime.inputs() : definition.inputs(), useOutputs ? runtime.outputs() : definition.outputs(),
                note, display);
    }

    private static boolean hasConcreteMaterial(List<RecipeDependencyModel.Material> materials) {
        for (RecipeDependencyModel.Material material : materials) {
            RecipeDependencyModel.Material display = RecipeDependencyModel.displayRepresentative(material);
            if (display != null && display.kind() != RecipeDependencyModel.Kind.UNKNOWN) return true;
        }
        return false;
    }
    private void openEntry(CurrentRecipeReader.Entry entry) {
        codeScrollerDragging = false;
        detail = true; choosingRoot = false; selectedEntry = entry; selectedStaged = null; clearFocus(); setCode(""); loadEntry(entry);
    }
    private void loadEntry(CurrentRecipeReader.Entry entry) {
        long request = ++requestVersion; busy = true; message =PlayerText.tr("正在读取配方完整定义…");
        CurrentRecipeReader.serializeAsync(entry).whenComplete((json, failure) -> Minecraft.getInstance().execute(() -> {
            if (!open || !detail || request != requestVersion) return;
            busy = false;
            if (failure != null) { message =PlayerText.tr("此配方无法读取：%s", failureMessage(failure)); return; }
            setCode(GSON.toJson(json));
            if (!entry.kubeJsOrigin()) {
                try {
                    RecipeDependencyModel.Definition definition = RecipeDependencyModel.fromJson(entry.id(), entry.type(), json);
                    liveDefinitions = Map.of(entry.id(), definition);
                } catch (RuntimeException exception) {
                    liveDefinitions = Map.of(entry.id(), new RecipeDependencyModel.Definition(entry.id(), entry.type(),
                            List.of(), List.of(), PlayerText.tr("无法预览材料关系：") + exception.getMessage()));
                }
                rootsDirty = graphDirty = true;
            }
            message =PlayerText.tr("已读取完整 JSON；可编辑后加入暂存，原配方 ID 会保留。");
        }));
    }
    private void reloadSelected() {
        if (selectedEntry == null || busy) return;
        String id = selectedEntry.id(); long request = ++requestVersion;
        if (!selectedEntry.kubeJsOrigin()) {
            busy = true;
            message =PlayerText.tr("正在重新读取 JEI 中的当前配方…");
            CurrentRecipeReader.readByIdAsync(ResourceLocation.parse(id)).whenComplete((latest, failure) ->
                    Minecraft.getInstance().execute(() -> {
                        if (!open || !detail || request != requestVersion) return;
                        busy = false;
                        if (failure != null) {
                            message =PlayerText.tr("重新读取失败：%s", failureMessage(failure));
                            return;
                        }
                        selectedEntry = latest;
                        entries = List.of(latest);
                        liveDefinitions = Map.of();
                        rootsDirty = graphDirty = true;
                        loadEntry(latest);
                    }));
            return;
        }
        busy = true; entries = List.of(); liveDefinitions = Map.of(); rootsDirty = graphDirty = true;
        message =PlayerText.tr("正在重新读取最新的生效配方…");
        CurrentRecipeReader.readAllAsync().thenCompose(CurrentRecipeReader::encodeAllAsync)
                .whenComplete((encoded, failure) -> Minecraft.getInstance().execute(() -> {
            if (!open || !detail || request != requestVersion) return;
            busy = false;
            if (failure != null) { message =PlayerText.tr("重新读取失败：%s", failureMessage(failure)); return; }
            installEncoded(encoded);
            CurrentRecipeReader.Entry latest = entries.stream().filter(entry -> entry.id().equals(id)).findFirst().orElse(null);
            if (latest == null) { returnToTree(); message =PlayerText.tr("此配方不再属于 KubeJS 已生效修改。"); return; }
            selectedEntry = latest; loadEntry(latest);
        }));
    }
    private void openStaged(StagedEntry entry) {
        codeScrollerDragging = false;
        requestVersion++; busy = false; detail = true; choosingRoot = false;
        selectedEntry = null; selectedStaged = entry; clearFocus(); setCode(entry.fragment()); message =PlayerText.tr("暂存修改快照；可复制完整代码。");
    }
    private void returnToTree() {
        codeScrollerDragging = false;
        requestVersion++; busy = false; detail = false; clearFocus();
        message =PlayerText.tr("右键配方节点查看定义；材料关系图不会改变配方代码。");
    }
    private void setCode(String value) { codeText = value; codeBox = null; }
    private void drawDetail(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        String id = selectedEntry != null ? selectedEntry.id() : selectedStaged.title();
        String type = selectedEntry != null ? selectedEntry.type() : selectedStaged.recipeType();
        graphics.drawString(font, clipped(font, id, width - 28), left + 14, top + 49, TEXT, false);
        graphics.drawString(font, clipped(font, PlayerText.tr("类型：") + type, width - 28), left + 14, top + 64, SECONDARY, false);
        String source = selectedEntry != null ? selectedEntry.sourceLabel() : PlayerText.tr("来源：本模组暂存修改（只读代码快照）");
        graphics.drawString(font, clipped(font, source, width - 28), left + 14, top + 79, ACCENT, false);
        ensureCodeBox(font);
        codeBox.render(graphics, mouseX, mouseY, 0.0F);
        drawCodeScroller(graphics);
        graphics.drawString(font, selectedEntry == null ? PlayerText.tr("暂存快照可选中、复制；返回关系图查看其他修改。")
                : PlayerText.tr("修改会保留原 ID；加入暂存后再复制或插入脚本。"), left + 14, top + height - 67, SECONDARY, false);
        graphics.drawString(font, clipped(font, message, width - 28), left + 14, top + height - 52, ACCENT, false);
        int buttonWidth = detailButtonWidth();
        drawButton(graphics, font, detailButtonX(0), top + height - 32, buttonWidth, 23,
                PlayerText.tr("返回图"), mouseX, mouseY, true);
        drawButton(graphics, font, detailButtonX(1), top + height - 32, buttonWidth, 23,
                PlayerText.tr("复制 ID"), mouseX, mouseY, hasExplicitRecipeId());
        drawButton(graphics, font, detailButtonX(2), top + height - 32, buttonWidth, 23,
                PlayerText.tr("复制代码"), mouseX, mouseY, !busy && !codeText.isBlank());
        if (selectedEntry != null) {
            drawButton(graphics, font, detailButtonX(3), top + height - 32, buttonWidth, 23,
                    PlayerText.tr("重新读取"), mouseX, mouseY, !busy);
            drawButton(graphics, font, detailButtonX(4), top + height - 32, buttonWidth, 23,
                    busy ? PlayerText.tr("处理中…") : PlayerText.tr("加入暂存"), mouseX, mouseY, !busy && !codeText.isBlank());
        }
    }

    private void ensureCodeBox(Font font) {
        int boxWidth = width - 40;
        int boxHeight = height - 178;
        if (codeBox != null && codeBox.getWidth() == boxWidth && codeBox.getHeight() == boxHeight && editorFont == font) {
            codeBox.setX(left + 14);
            codeBox.setY(top + 98);
            return;
        }
        boolean focused = codeBox != null && codeBox.isFocused();
        double scroll = codeBox == null ? 0 : codeBox.currentScroll();
        codeBox = new AeCodeBox(font, left + 14, top + 98, boxWidth, boxHeight);
        editorFont = font;
        codeBox.setValue(codeText);
        codeBox.setValueListener(value -> codeText = value);
        codeBox.restoreScroll(scroll);
        codeBox.setFocused(focused);
    }

    private void drawCodeScroller(GuiGraphics graphics) {
        int maxScroll = codeBox.maxScrollAmount();
        int trackTop = codeScrollerTrackTop();
        int trackHeight = codeScrollerTrackHeight();
        int travel = Math.max(0, trackHeight - SCROLLER_HEIGHT);
        int handleY = trackTop;
        if (maxScroll > 0 && travel > 0) {
            handleY += Math.round(travel * ((float) Math.clamp(codeBox.currentScroll(), 0, maxScroll) / maxScroll));
        }
        LdlibUiStyle.drawSmallScroller(graphics, codeScrollerX(), handleY, maxScroll > 0);
    }

    private boolean handleCodeScrollerClick(double mouseX, double mouseY) {
        if (codeBox == null) return false;
        int maxScroll = codeBox.maxScrollAmount();
        if (maxScroll <= 0) return false;
        int trackTop = codeScrollerTrackTop();
        int trackHeight = codeScrollerTrackHeight();
        if (!inside(mouseX, mouseY, codeScrollerX() - 3, trackTop, SCROLLER_HIT_WIDTH, trackHeight)) return false;

        int travel = Math.max(0, trackHeight - SCROLLER_HEIGHT);
        int handleY = trackTop + (travel == 0 ? 0
                : Math.round(travel * ((float) Math.clamp(codeBox.currentScroll(), 0, maxScroll) / maxScroll)));
        if (mouseY >= handleY && mouseY < handleY + SCROLLER_HEIGHT) {
            codeScrollerDragging = true;
            codeScrollerDragOffset = (int) mouseY - handleY;
        } else {
            int pageStep = Math.max(9, codeBox.getHeight() - SCROLLER_HEIGHT);
            codeBox.scrollTo(codeBox.currentScroll() + (mouseY < handleY ? -pageStep : pageStep));
        }
        return true;
    }

    private void moveCodeScroller(double mouseY) {
        if (codeBox == null) return;
        int maxScroll = codeBox.maxScrollAmount();
        int trackTop = codeScrollerTrackTop();
        int travel = Math.max(0, codeScrollerTrackHeight() - SCROLLER_HEIGHT);
        if (maxScroll <= 0 || travel <= 0) {
            codeBox.scrollTo(0);
            return;
        }
        double offset = Math.clamp(mouseY - codeScrollerDragOffset - trackTop, 0, travel);
        codeBox.scrollTo(offset / travel * maxScroll);
    }

    private void submit(Consumer<LoadedRecipe> callback, boolean copyOnly) {
        if (busy || selectedEntry == null || codeText.isBlank()) return;
        CurrentRecipeReader.Entry source = selectedEntry;
        String submitted = codeText;
        long request = ++requestVersion;
        busy = true;
        message =PlayerText.tr("正在校验配方 JSON…");
        CurrentRecipeReader.validateJsonAsync(submitted, source).whenComplete((json, failure) -> Minecraft.getInstance().execute(() -> {
            if (!open || !detail || request != requestVersion) return;
            busy = false;
            if (failure != null) { message =PlayerText.tr("配方校验失败：%s", failureMessage(failure)); return; }
            if (!submitted.equals(codeText)) { message =PlayerText.tr("校验时 JSON 已变动，请重新提交。"); return; }
            String type = json.get("type").getAsString();
            String fragment = "event.remove({ id: '" + escape(source.id()) + "' })\n"
                    + "event.addedRecipes.forEach(recipe => { if (String(recipe.getId()) === '"
                    + escape(source.id()) + "') recipe.remove() })\n"
                    + "event.custom(" + GSON.toJson(json) + ").id('" + escape(source.id()) + "')";
            if (copyOnly) {
                Minecraft.getInstance().keyboardHandler.setClipboard(fragment);
                message =PlayerText.tr("已复制配方代码，包含原配方 ID。");
            } else {
                RecipeDependencyModel.Definition projection;
                try {
                    projection = RecipeDependencyModel.fromJson(source.id(), type, json);
                } catch (RuntimeException exception) {
                    projection = new RecipeDependencyModel.Definition(source.id(), type, List.of(), List.of(),
                            PlayerText.tr("无法预览材料关系：") + exception.getMessage());
                }
                callback.accept(new LoadedRecipe(fragment, source.id(), type, projection));
                message =PlayerText.tr("已加入暂存区；同 ID 的旧暂存修改会被更新。");
            }
        }));
    }

    public void mouseClicked(double mouseX, double mouseY, int button, Consumer<LoadedRecipe> callback) {
        if (!open) return;
        if (fullscreen) {
            clearFocus();
            graph.mouseClicked(mouseX, mouseY, button, this::openGraphRecipe, this::openJeiUses);
            return;
        }
        if (detail) {
            if (button != 0) return;
            if (handleCodeScrollerClick(mouseX, mouseY)) {
                clearFocus();
                return;
            }
            if (inside(mouseX, mouseY, left + 14, top + 98, width - 40, height - 178)) {
                clearFocus();
                if (codeBox != null) { codeBox.mouseClicked(mouseX, mouseY, button); codeBox.setFocused(true); }
                return;
            }
            clearFocus();
            if (inside(mouseX, mouseY, detailButtonX(0), top + height - 32, detailButtonWidth(), 23)) returnToTree();
            else if (inside(mouseX, mouseY, detailButtonX(1), top + height - 32, detailButtonWidth(), 23)) copyRecipeId();
            else if (inside(mouseX, mouseY, detailButtonX(2), top + height - 32, detailButtonWidth(), 23)) {
                if (selectedEntry == null) { Minecraft.getInstance().keyboardHandler.setClipboard(codeText); message =PlayerText.tr("已复制暂存修改代码。"); }
                else submit(callback, true);
            } else if (selectedEntry != null && inside(mouseX, mouseY, detailButtonX(3), top + height - 32, detailButtonWidth(), 23)) reloadSelected();
            else if (selectedEntry != null && inside(mouseX, mouseY, detailButtonX(4), top + height - 32, detailButtonWidth(), 23)) submit(callback, false);
            return;
        }
        if (button == 0 && inside(mouseX, mouseY, left + 14, toolbarY(), toolbarSearchWidth(), 22)) {
            clearFocus(); searchBox.mouseClicked(mouseX, mouseY, button); searchBox.setFocused(true); return;
        }
        clearFocus();
        int half = (width - 34) / 2, unit = graphButtonWidth();
        if (button == 0 && inside(mouseX, mouseY, refreshButtonX(), toolbarY(), 60, 22)) { if (!busy) refresh(); }
        else if (button == 0 && inside(mouseX, mouseY, searchModeButtonX(), toolbarY(), 56, 22)) toggleSearchMode();
        else if (button == 0 && inside(mouseX, mouseY, allTreesButtonX(), toolbarY(), 52, 22)) toggleAllTreesView();
        else if (button == 0 && inside(mouseX, mouseY, left + 14, sourceTabsY(), half, 22)) switchSource(false);
        else if (button == 0 && inside(mouseX, mouseY, left + 20 + half, sourceTabsY(), half, 22)) switchSource(true);
        else if (button == 0 && inside(mouseX, mouseY, left + 14, rootSelectorY(), width - 28, 22)) {
            if (allTreesView) {
                allTreesView = false;
                rootsDirty = graphDirty = true;
                choosingRoot = true;
            } else choosingRoot = !choosingRoot;
        }
        else if (button == 0 && inside(mouseX, mouseY, graphButtonX(0), top + height - 32, unit, 23)) graph.zoomBy(1.0 / 1.15);
        else if (button == 0 && inside(mouseX, mouseY, graphButtonX(1), top + height - 32, unit, 23)) graph.fit();
        else if (button == 0 && inside(mouseX, mouseY, graphButtonX(2), top + height - 32, unit, 23)) graph.zoomBy(1.15);
        else if (button == 0 && inside(mouseX, mouseY, graphButtonX(3), top + height - 32, unit, 23)) graph.expandAll();
        else if (button == 0 && inside(mouseX, mouseY, graphButtonX(4), top + height - 32, unit, 23)) graph.collapseAll();
        else if (button == 0 && inside(mouseX, mouseY, graphButtonX(5), top + height - 32, unit, 23)) {
            RootChoice selected = currentRoot(); if (selected != null) openGraphRecipe(selected.id());
        } else if (choosingRoot) {
            if (handleRootScrollerClick(mouseX, mouseY)) return;
            if (button == 0 && inside(mouseX, mouseY, left + 14, graphTop() + 4, width - 42, visibleRootRows() * ROW_HEIGHT))
                chooseRoot(rootScroll + (int)((mouseY - graphTop() - 4) / ROW_HEIGHT));
        } else graph.mouseClicked(mouseX, mouseY, button, this::openGraphRecipe, this::openJeiUses);
    }

    private void openJeiUses(RecipeDependencyModel.Material source) {
        var jei = JeiCopyPlugin.runtime();
        if (jei == null) {
            message =PlayerText.tr("JEI 尚未就绪，无法查看材料用途。");
            return;
        }
        RecipeDependencyModel.Material material = source;
        while (!material.alternatives().isEmpty()) material = material.alternatives().getFirst();
        ResourceLocation id = ResourceLocation.tryParse(material.id());
        if (id == null) {
            message =PlayerText.tr("此材料没有可查询的注册表 ID。");
            return;
        }
        try {
            if (material.kind() == RecipeDependencyModel.Kind.ITEM) {
                ItemStack stack;
                if (material.tag()) {
                    stack = BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM, id))
                            .flatMap(values -> values.stream().findFirst())
                            .map(holder -> new ItemStack(holder.value())).orElse(ItemStack.EMPTY);
                } else {
                    stack = BuiltInRegistries.ITEM.containsKey(id)
                            ? new ItemStack(BuiltInRegistries.ITEM.get(id)) : ItemStack.EMPTY;
                }
                if (stack.isEmpty()) {
                    message =PlayerText.tr("JEI 中没有找到此物品或标签的代表物。");
                    return;
                }
                stack.setCount((int)Math.max(1, Math.min(64, Math.round(material.amount()))));
                IFocus<ItemStack> focus = jei.getJeiHelpers().getFocusFactory()
                        .createFocus(RecipeIngredientRole.INPUT, VanillaTypes.ITEM_STACK, stack);
                jei.getRecipesGui().show(focus);
            } else if (material.kind() == RecipeDependencyModel.Kind.FLUID) {
                Fluid fluid;
                if (material.tag()) {
                    fluid = BuiltInRegistries.FLUID.getTag(TagKey.create(Registries.FLUID, id))
                            .flatMap(values -> values.stream().findFirst())
                            .map(holder -> holder.value()).orElse(null);
                } else {
                    fluid = BuiltInRegistries.FLUID.containsKey(id) ? BuiltInRegistries.FLUID.get(id) : null;
                }
                if (fluid == null) {
                    message =PlayerText.tr("JEI 中没有找到此流体或标签的代表物。");
                    return;
                }
                int amount = (int)Math.max(1, Math.min(Integer.MAX_VALUE, Math.round(material.amount())));
                FluidStack stack = new FluidStack(fluid, amount);
                IFocus<FluidStack> focus = jei.getJeiHelpers().getFocusFactory()
                        .createFocus(RecipeIngredientRole.INPUT, NeoForgeTypes.FLUID_STACK, stack);
                jei.getRecipesGui().show(focus);
            } else {
                message =PlayerText.tr("此节点不是可在 JEI 中查询的物品或流体。");
                return;
            }
            message =PlayerText.tr("已在 JEI 中打开此材料的用途。");
        } catch (RuntimeException exception) {
            message =PlayerText.tr("无法打开 JEI 用途：%s", exception.getClass().getSimpleName());
        }
    }
    public void keyPressed(int key, int scanCode, int modifiers, Consumer<LoadedRecipe> callback) {
        if (!open) return;
        if (fullscreen) {
            if (key == GLFW.GLFW_KEY_A) toggleAllTreesView();
            else if (key == GLFW.GLFW_KEY_L) graph.cycleConnectionMode();
            else if (key == GLFW.GLFW_KEY_HOME || key == GLFW.GLFW_KEY_F) graph.fit();
            else if (key == GLFW.GLFW_KEY_EQUAL || key == GLFW.GLFW_KEY_KP_ADD) graph.zoomBy(1.15);
            else if (key == GLFW.GLFW_KEY_MINUS || key == GLFW.GLFW_KEY_KP_SUBTRACT) graph.zoomBy(1.0 / 1.15);
            return;
        }
        if (detail) {
            if (Screen.hasControlDown() && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)) { submit(callback, false); return; }
            if (codeBox != null && codeBox.isFocused()) {
                boolean readOnlyKey = key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT || key == GLFW.GLFW_KEY_UP
                        || key == GLFW.GLFW_KEY_DOWN || key == GLFW.GLFW_KEY_HOME || key == GLFW.GLFW_KEY_END
                        || key == GLFW.GLFW_KEY_PAGE_UP || key == GLFW.GLFW_KEY_PAGE_DOWN
                        || Screen.hasControlDown() && (key == GLFW.GLFW_KEY_A || key == GLFW.GLFW_KEY_C);
                if (selectedEntry != null && !busy || readOnlyKey) codeBox.keyPressed(key, scanCode, modifiers);
            }
            return;
        }
        if (Screen.hasControlDown() && key == GLFW.GLFW_KEY_F) {
            searchBox.setFocused(true);
            choosingRoot = !nodeSearchMode || !query.isBlank() && !allTreesView;
            return;
        }
        if (nodeSearchMode && !choosingRoot
                && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)) {
            if (Screen.hasShiftDown()) graph.focusPreviousMatch();
            else graph.focusNextMatch();
            return;
        }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            if (choosingRoot) chooseRoot(rootCursor);
            else { RootChoice selected = currentRoot(); if (selected != null) openGraphRecipe(selected.id()); }
            return;
        }
        if (choosingRoot && (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN || key == GLFW.GLFW_KEY_PAGE_UP || key == GLFW.GLFW_KEY_PAGE_DOWN)) {
            rebuildRoots();
            int amount = key == GLFW.GLFW_KEY_PAGE_UP || key == GLFW.GLFW_KEY_PAGE_DOWN ? visibleRootRows() : 1;
            if (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_PAGE_UP) amount = -amount;
            rootCursor = Math.clamp(rootCursor + amount, 0, Math.max(0, roots.size() - 1));
            if (rootCursor < rootScroll) rootScroll = rootCursor;
            if (rootCursor >= rootScroll + visibleRootRows()) rootScroll = rootCursor - visibleRootRows() + 1;
            return;
        }
        if (searchBox != null && searchBox.isFocused()) {
            searchBox.keyPressed(key, scanCode, modifiers);
            return;
        }
        if (choosingRoot) return;
        if (key == GLFW.GLFW_KEY_A) toggleAllTreesView();
        else if (key == GLFW.GLFW_KEY_L) graph.cycleConnectionMode();
        else if (key == GLFW.GLFW_KEY_HOME || key == GLFW.GLFW_KEY_F) graph.fit();
        else if (key == GLFW.GLFW_KEY_EQUAL || key == GLFW.GLFW_KEY_KP_ADD) graph.zoomBy(1.15);
        else if (key == GLFW.GLFW_KEY_MINUS || key == GLFW.GLFW_KEY_KP_SUBTRACT) graph.zoomBy(1.0 / 1.15);
    }
    public boolean charTyped(char character, int modifiers) {
        if (!open) return false;
        if (detail && codeBox != null && codeBox.isFocused()) {
            if (selectedEntry != null && !busy) codeBox.charTyped(character, modifiers);
            return true;
        }
        if (!detail && searchBox != null && searchBox.isFocused()) { searchBox.charTyped(character, modifiers); return true; }
        return false;
    }
    public void mouseScrolled(double mouseX, double mouseY, double delta) {
        if (!open) return;
        if (fullscreen) {
            graph.mouseScrolled(mouseX, mouseY, delta);
            return;
        }
        if (detail) {
            if (codeBox != null && inside(mouseX, mouseY, left + 14, top + 98, width - 40, height - 178)) codeBox.mouseScrolled(mouseX, mouseY, 0, delta);
        } else if (choosingRoot) {
            if (inside(mouseX, mouseY, left + 13, graphTop(), width - 26, graphHeight())) {
                rebuildRoots(); setRootScroll(rootScroll + (delta < 0 ? 3 : -3), Math.max(0, roots.size() - visibleRootRows()));
            }
        } else graph.mouseScrolled(mouseX, mouseY, delta);
    }
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (!open) return false;
        if (fullscreen) return graph.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        if (detail) {
            if (button == 0 && codeScrollerDragging) {
                moveCodeScroller(mouseY);
                return true;
            }
            return codeBox != null && codeBox.isFocused() && codeBox.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        }
        if (choosingRoot && button == 0 && rootScrollerDragging) {
            moveRootScroller(mouseY);
            return true;
        }
        return !choosingRoot && graph.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (!open) return false;
        if (fullscreen) return graph.mouseReleased(mouseX, mouseY, button);
        if (detail) {
            if (button == 0 && codeScrollerDragging) {
                codeScrollerDragging = false;
                return true;
            }
            return codeBox != null && codeBox.mouseReleased(mouseX, mouseY, button);
        }
        if (button == 0 && rootScrollerDragging) {
            rootScrollerDragging = false;
            return true;
        }
        return graph.mouseReleased(mouseX, mouseY, button);
    }
    private int toolbarY() { return top + (fullscreen ? 40 : 65); }
    private int toolbarSearchWidth() { return Math.max(80, width - 204); }
    private int allTreesButtonX() { return left + width - 184; }
    private int searchModeButtonX() { return left + width - 126; }
    private int refreshButtonX() { return left + width - 64; }
    private int sourceTabsY() { return top + (fullscreen ? 68 : 94); }
    private int rootSelectorY() { return top + (fullscreen ? 96 : 122); }
    private int graphTop() { return top + (fullscreen ? 124 : 150); }
    private int footerButtonsY() { return top + height - 32; }
    /** Three wrapped hint lines + two status lines above the button row. */
    private int footerTextTop() { return footerButtonsY() - 8 - 33 - 2 - 22; }
    private int graphHeight() { return Math.max(70, footerTextTop() - graphTop()); }

    private void drawGraphFooterText(GuiGraphics graphics, Font font, String hint, String status) {
        int textWidth = Math.max(1, width - 28);
        var hintLines = WorkshopWidgets.wrapped(font, hint == null ? "" : hint, textWidth);
        var statusLines = WorkshopWidgets.wrapped(font, status == null ? "" : status, textWidth);
        if (hintLines.size() > 3) hintLines = hintLines.subList(0, 3);
        if (statusLines.size() > 2) statusLines = statusLines.subList(0, 2);
        int y = footerButtonsY() - 8 - statusLines.size() * 11;
        int statusY = y;
        if (!statusLines.isEmpty()) y -= 2;
        y -= hintLines.size() * 11;
        for (String line : hintLines) {
            graphics.drawString(font, line, left + 14, y, SECONDARY, false);
            y += 11;
        }
        y = statusY;
        for (String line : statusLines) {
            graphics.drawString(font, line, left + 14, y, ACCENT, false);
            y += 11;
        }
    }

    private int graphButtonWidth() { return Math.max(1, (width - 48) / 6); }
    private int graphButtonX(int index) { return left + 14 + index * (graphButtonWidth() + 4); }
    private int visibleRootRows() { return Math.max(1, (graphHeight() - 8) / ROW_HEIGHT); }
    private String rootRange() {
        if (roots.isEmpty()) return "0 / 0";
        int first = Math.min(roots.size(), rootScroll + 1);
        int last = Math.min(roots.size(), rootScroll + visibleRootRows());
        return first + "–" + last + " / " + roots.size();
    }
    private int rootScrollerX() { return left + width - 22; }
    private int rootScrollerTrackTop() { return graphTop() + 4; }
    private int rootScrollerTrackHeight() { return Math.max(SCROLLER_HEIGHT, graphHeight() - 8); }
    private int codeScrollerX() { return left + width - 22; }
    private int codeScrollerTrackTop() { return top + 102; }
    private int codeScrollerTrackHeight() { return Math.max(SCROLLER_HEIGHT, height - 186); }
    private int detailButtonWidth() { return Math.max(1, (width - 28 - (detailButtonCount() - 1) * 6) / detailButtonCount()); }
    private int detailButtonCount() { return selectedEntry != null ? 5 : 3; }
    private int detailButtonX(int index) { return left + 14 + index * (detailButtonWidth() + 6); }
    private boolean hasExplicitRecipeId() {
        return selectedEntry != null || selectedStaged != null && !selectedStaged.recipeId().isBlank();
    }
    private void copyRecipeId() {
        if (!hasExplicitRecipeId()) {
            message =PlayerText.tr("此暂存配方没有显式 ID，无法复制真实配方 ID。");
            return;
        }
        String id = selectedEntry != null ? selectedEntry.id() : selectedStaged.recipeId();
        Minecraft.getInstance().keyboardHandler.setClipboard(id);
        message =PlayerText.tr("已复制配方 ID：%s", id);
    }
    private static String escape(String value) { return value.replace("\\", "\\\\").replace("'", "\\'"); }

    private static String failureMessage(Throwable failure) {
        while (failure instanceof CompletionException && failure.getCause() != null) failure = failure.getCause();
        return failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage();
    }

    private static void drawButton(GuiGraphics graphics, Font font, int x, int y, int width, int height,
                                   String text, int mouseX, int mouseY, boolean enabled) {
        if (ldlibDecorations) {
            WorkshopTreePanel.recordButton(x, y, width, height, text);
            return;
        }
        boolean hovered = enabled && inside(mouseX, mouseY, x, y, width, height);
        LdlibUiStyle.drawButtonBackground(graphics, x, y, width, height, hovered, enabled);
        LdlibUiStyle.drawButtonText(graphics, font, text, x, y, width, height, hovered, enabled);
    }

    private static void drawSourceTab(GuiGraphics graphics, Font font, int x, int y, int width, int height,
                                      String text, int mouseX, int mouseY, boolean selected) {
        if (ldlibDecorations) {
            WorkshopTreePanel.recordButton(x, y, width, height, text);
            return;
        }
        boolean hovered = inside(mouseX, mouseY, x, y, width, height);
        LdlibUiStyle.drawPanelBackground(graphics, x, y, width, height);
        graphics.fill(x + 3, y + 3, x + width - 3, y + height - 3,
                selected ? 0xFF3A3A3A : hovered ? 0xFF333333 : LdlibUiStyle.FACE);
        if (selected) graphics.fill(x + 4, y + height - 4, x + width - 4, y + height - 2, ACCENT);
        String label = clipped(font, text, width - 14);
        graphics.drawString(font, label, x + (width - font.width(label)) / 2, y + (height - 9) / 2,
                selected ? ACCENT : TEXT, false);
    }

    private static boolean inside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    private static String tr(String key, Object... args) {
        return Component.translatable("screen.kubejs_hand_copy." + key, args).getString();
    }

    private static String clipped(Font font, String text, int maxWidth) {
        if (font.width(text) <= maxWidth) return text;
        return font.plainSubstrByWidth(text, Math.max(0, maxWidth - font.width("…"))) + "…";
    }

    private static final class AeCodeBox extends MultiLineEditBox {
        private AeCodeBox(Font font, int x, int y, int width, int height) {
            super(font, x, y, width, height, Component.literal(PlayerText.tr("配方 JSON")), Component.literal(PlayerText.tr("配方定义")));
        }

        @Override
        protected void renderBackground(GuiGraphics graphics) {
            LdlibUiStyle.drawTextAreaBackground(graphics, getX(), getY(), getWidth(), getHeight(), isFocused());
        }

        @Override
        protected void renderBorder(GuiGraphics graphics, int x, int y, int width, int height) { }

        private double currentScroll() { return scrollAmount(); }
        private void restoreScroll(double scroll) { setScrollAmount(scroll); }
        private int maxScrollAmount() { return getMaxScrollAmount(); }
        private void scrollTo(double scroll) { setScrollAmount(scroll); }
    }
}
