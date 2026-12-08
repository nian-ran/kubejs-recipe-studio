package cn.howxu.kubejshandcopy;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;
import org.joml.Vector3f;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

import static cn.howxu.kubejshandcopy.RecipeDependencyModel.*;

/** A pannable material dependency canvas; definitions remain read-only here. */
public final class AeRecipeGraphCanvas {
    private enum ConnectionMode { FOCUS, SPINE, ALL }
    private ConnectionMode connectionMode = ConnectionMode.FOCUS;
    private String pinnedFocusPath = "";
    private static final int NODE_WIDTH = RecipeGraphView.CARD_WIDTH;
    private static final int NODE_HEIGHT = RecipeGraphView.CARD_HEIGHT;
    private static final int SIBLING_GAP = 18;
    private static final int LEVEL_STEP = 100;
    private static final int ROOT_GAP = 56;
    private static final int OVERVIEW_NODE_BUDGET = 12_000;
    private static final int LOW_DETAIL_MIN_NODES = 400;
    private static final int SPATIAL_CELL_SIZE = 256;
    private static final int MAX_LINK_INDEX_CELLS = 64;
    private static final int MINIMAP_MIN_ROOTS = 16;
    private static final double OVERVIEW_DETAIL_ZOOM = 0.28;
    private static final double OVERVIEW_MAX_DETAIL_ZOOM = 0.64;
    private static final double OVERVIEW_FULL_LINK_ZOOM = 0.52;
    private static final int MINIMAP_MAX_MARKERS = 1_200;
    private static final int TEXT = LdlibUiStyle.TEXT;
    private static final int SECONDARY = LdlibUiStyle.SECONDARY;
    private static final int ACCENT = LdlibUiStyle.ACCENT;
    private static final int SHARED_LINK = LdlibUiStyle.LINK;
    private static final DecimalFormat NUMBER = new DecimalFormat("0.##");
    private static final Map<String, ItemStack> ITEM_ICON_CACHE = new LinkedHashMap<>(512, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, ItemStack> eldest) {
            return size() > 4096;
        }
    };

    private record Positioned(Node node, double x, double y, List<Positioned> children) {
        double centerX() { return x + NODE_WIDTH / 2.0; }
    }
    private record SharedLink(Positioned first, Positioned second) { }
    private static final class GraphEdge {
        private final Positioned parent, child;
        private final String parentKey, childKey;
        private final boolean primary;
        private List<RecipeGraphRouting.Point> route;
        GraphEdge(Positioned parent, Positioned child, String parentKey, String childKey, boolean primary) {
            this.parent = parent; this.child = child; this.parentKey = parentKey; this.childKey = childKey;
            this.primary = primary;
        }
        Positioned parent() { return parent; }
        Positioned child() { return child; }
        boolean primary() { return primary; }
    }
    private record SharedCandidate(Positioned node, int depth) { }
    private record LinkRegion(Positioned node, double left, double top, double right, double bottom) { }

    private List<Definition> definitions = List.of();
    private final Map<String, String> producerChoices = new HashMap<>();
    private final Set<String> collapsed = new HashSet<>();
    private final List<Positioned> positioned = new ArrayList<>();
    private final List<Positioned> visiblePositioned = new ArrayList<>();
    private final List<Positioned> overviewRoots = new ArrayList<>();
    private final List<SharedLink> sharedLinks = new ArrayList<>();
    private final Map<Positioned, List<GraphEdge>> outgoingEdges = new IdentityHashMap<>();
    private final Map<Positioned, List<GraphEdge>> incomingEdges = new IdentityHashMap<>();
    private final Set<Positioned> focusedNeighbors = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Map<Positioned, Integer> sharedLinkCounts = new IdentityHashMap<>();
    private final Map<Long, List<Positioned>> nodesByCell = new HashMap<>();
    private final Map<Long, List<LinkRegion>> linksByCell = new HashMap<>();
    private final List<LinkRegion> oversizedLinks = new ArrayList<>();
    private final Set<Positioned> nodeCandidates = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<LinkRegion> linkCandidates = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Map<Node, Double> subtreeWidths = new IdentityHashMap<>();
    private final Map<Node, Double> subtreeHeights = new IdentityHashMap<>();
    private final List<Node> searchableNodes = new ArrayList<>();
    private final Map<String, String> searchTextByPath = new HashMap<>();
    private final Map<String, String> rootPathByNodePath = new HashMap<>();
    private final List<Node> searchMatches = new ArrayList<>();
    private final Set<String> searchMatchPaths = new HashSet<>();
    private final Set<String> searchMatchedRootPaths = new HashSet<>();
    private final Map<String, String> graphAliases = new HashMap<>();
    private final Map<String, Positioned> graphNodes = new HashMap<>();
    private RecipeGraphRouting.Router edgeRouter;
    private int edgeRoutesRemaining;
    private int failedEdgeRoutes;
    private final Map<String, List<RecipeGraphLayout.Demand>> graphDemands = new HashMap<>();
    private List<Node> forestRoots = List.of();
    private List<String> allRootIds = List.of();
    private boolean allRootsMode;
    private String selectedRoot = "";
    private Node root;
    private Positioned rootPosition;
    private double graphWidth;
    private double graphHeight;
    private int x;
    private int y;
    private int width;
    private int height;
    private double zoom = 1.0;
    private double panX;
    private double panY;
    private boolean fitPending;
    private boolean dragging;
    private boolean miniMapDragging;
    private boolean miniMapCollapsed;
    private int draggingButton;
    private String message =PlayerText.tr("请选择一条配方作为产物根节点。");
    private String searchQuery = "";
    private String selectedSearchPath = "";
    private boolean searchIndexDirty = true;
    private String hoveredNodePath = "";
    private long hoveredSinceNanos;

    public void setDefinitions(List<Definition> values) {
        List<Definition> snapshot = List.copyOf(values);
        if (snapshot.equals(definitions)) return;
        definitions = snapshot;
        if (allRootsMode) rebuildForest();
        else rebuildTree();
    }

    public void selectRoot(String recipeId) {
        String next = Objects.requireNonNullElse(recipeId, "");
        if (!allRootsMode && selectedRoot.equals(next) && root != null) return;
        allRootsMode = false;
        connectionMode = ConnectionMode.ALL;
        pinnedFocusPath = "";
        allRootIds = List.of();
        forestRoots = List.of();
        selectedRoot = next;
        selectedSearchPath = "";
        collapsed.clear();
        searchIndexDirty = true;
        rebuildTree();
    }

    public void selectRoots(List<String> recipeIds) {
        List<String> snapshot = recipeIds == null ? List.of() : recipeIds.stream()
                .filter(Objects::nonNull).filter(id -> !id.isBlank()).distinct().toList();
        if (allRootsMode && allRootIds.equals(snapshot) && !forestRoots.isEmpty()) return;
        allRootsMode = true;
        connectionMode = ConnectionMode.FOCUS;
        pinnedFocusPath = "";
        selectedRoot = "";
        selectedSearchPath = "";
        allRootIds = snapshot;
        collapsed.clear();
        searchIndexDirty = true;
        rebuildForest();
    }

    public boolean hasRoot() { return root != null || !forestRoots.isEmpty(); }
    public boolean isAllRootsMode() { return allRootsMode; }
    public String selectedRoot() { return selectedRoot; }
    public String statusText() { return message; }

    public void setSearchQuery(String query) {
        String next = Objects.requireNonNullElse(query, "").strip().toLowerCase(java.util.Locale.ROOT);
        if (searchQuery.equals(next)) return;
        searchQuery = next;
        selectedSearchPath = "";
        updateSearchMatches();
    }

    public String searchSummary() {
        if (searchQuery.isBlank()) return "";
        if (searchMatches.isEmpty()) return PlayerText.tr("未找到匹配节点");
        int index = -1;
        for (int i = 0; i < searchMatches.size(); i++) {
            if (searchMatches.get(i).path().equals(selectedSearchPath)) { index = i; break; }
        }
        return index < 0 ? PlayerText.tr("找到 ") + PlayerText.tr("%s 个节点", searchMatches.size())
                : PlayerText.tr("定位 ") + (index + 1) + " / " + searchMatches.size();
    }

    public boolean focusNextMatch() {
        return focusMatch(true);
    }

    public boolean focusPreviousMatch() {
        return focusMatch(false);
    }

    private boolean focusMatch(boolean forward) {
        if (searchMatches.isEmpty()) {
            message =searchQuery.isBlank() ? PlayerText.tr("先输入物品 ID、名称或配方 ID。") : PlayerText.tr("当前配方树中没有匹配节点。");
            return false;
        }
        int current = -1;
        for (int i = 0; i < searchMatches.size(); i++) {
            if (searchMatches.get(i).path().equals(selectedSearchPath)) { current = i; break; }
        }
        int next = current < 0
                ? forward ? 0 : searchMatches.size() - 1
                : Math.floorMod(current + (forward ? 1 : -1), searchMatches.size());
        Node match = searchMatches.get(next);
        selectedSearchPath = match.path();
        boolean expanded = false;
        for (Node node : activeRoots()) expanded |= revealPath(node, selectedSearchPath);
        if (expanded) rebuildLayout();
        Positioned placed = graphNodes.get(graphAliases.get(selectedSearchPath));
        if (placed == null) placed = graphNodes.get(RecipeGraphLayout.key(match));
        if (placed != null) selectedSearchPath = placed.node().path();
        if (placed == null) {
            message =PlayerText.tr("匹配节点位于展开上限之外。");
            return false;
        }
        zoom = Math.max(zoom, 0.7);
        panX = width / 2.0 - placed.centerX() * zoom;
        panY = height / 2.0 - (placed.y() + NODE_HEIGHT / 2.0) * zoom;
        message =PlayerText.tr("已定位：%s", displayName(match.material()));
        return true;
    }

    private boolean revealPath(Node node, String path) {
        if (node.path().equals(path)) return true;
        for (Node child : node.children()) {
            if (revealPath(child, path)) {
                collapsed.remove(node.path());
                return true;
            }
        }
        return false;
    }

    private void updateSearchMatches() {
        searchMatches.clear();
        searchMatchPaths.clear();
        searchMatchedRootPaths.clear();
        if (searchQuery.isBlank()) return;
        for (Node node : searchableNodes) {
            if (searchTextByPath.getOrDefault(node.path(), "").contains(searchQuery)) {
                searchMatches.add(node);
                searchMatchPaths.add(node.path());
                String rootPath = rootPathByNodePath.get(node.path());
                if (rootPath != null) searchMatchedRootPaths.add(rootPath);
            }
        }
    }

    private void rebuildSearchIndex() {
        searchableNodes.clear();
        searchTextByPath.clear();
        rootPathByNodePath.clear();
        Set<String> indexed = new HashSet<>();
        for (Node node : activeRoots()) indexNode(node, node.path(), indexed);
        updateSearchMatches();
    }

    private void indexNode(Node node, String rootPath, Set<String> indexed) {
        if (indexed.add(RecipeGraphLayout.key(node))) {
            Positioned canonical = graphNodes.get(RecipeGraphLayout.key(node));
            Node indexedNode = canonical == null ? node : canonical.node();
            searchableNodes.add(indexedNode);
            searchTextByPath.put(indexedNode.path(), searchText(indexedNode));
            rootPathByNodePath.put(indexedNode.path(), rootPath);
        }
        for (Node child : node.children()) indexNode(child, rootPath, indexed);
    }

    private String searchText(Node node) {
        StringBuilder text = new StringBuilder(CurrentRecipePanel.materialSearchText(node.material()));
        text.append(' ').append(displayName(node.material()));
        if (node.recipe() != null) {
            text.append(' ').append(node.recipe().id()).append(' ').append(node.recipe().type());
            for (Material output : node.recipe().outputs()) {
                text.append(' ').append(CurrentRecipePanel.materialSearchText(output));
                text.append(' ').append(displayName(output));
            }
        }
        return text.toString().toLowerCase(java.util.Locale.ROOT);
    }

    private void rebuildTree() {
        forestRoots = List.of();
        Definition selected = definitions.stream().filter(value -> value.id().equals(selectedRoot)).findFirst().orElse(null);
        if (selected == null) {
            root = null;
            rootPosition = null;
            positioned.clear();
            visiblePositioned.clear();
            clearSpatialIndex();
            searchIndexDirty = true;
            rebuildSearchIndex();
            searchIndexDirty = false;
            message =selectedRoot.isBlank() ? PlayerText.tr("请选择配方，查看产物与原料关系。") : PlayerText.tr("此配方尚未读取或已不在当前来源中。");
            return;
        }
        root = RecipeDependencyModel.buildTree(selected, definitions, producerChoices, this::matchesWithRegistry, 10, 180);
        searchIndexDirty = true;
        rebuildLayout();
        fitPending = true;
        message =PlayerText.tr("只展开 KubeJS 修改的生产配方；原料叶不包含未修改配方。");
    }

    private void rebuildForest() {
        root = null;
        Map<String, Definition> byId = new HashMap<>();
        for (Definition definition : definitions) byId.put(definition.id(), definition);
        List<Node> built = new ArrayList<>();
        int perTreeBudget = Math.max(1, Math.min(180,
                OVERVIEW_NODE_BUDGET / Math.max(1, allRootIds.size())));
        RecipeDependencyModel.ProducerIndex producerIndex = RecipeDependencyModel.index(definitions);
        for (String id : allRootIds) {
            Definition definition = byId.get(id);
            if (definition == null) continue;
            Node tree = RecipeDependencyModel.buildTree(definition, producerIndex, producerChoices,
                    this::matchesWithRegistry, 10, perTreeBudget);
            built.add(withPathPrefix(tree, "overview/" + id));
        }
        // Keep recipe trees that consume or produce the same materials adjacent in the overview.
        // The ordering helper existed already, but was not wired into forest construction.
        forestRoots = orderRootsBySharedMaterials(built);
        searchIndexDirty = true;
        rebuildLayout();
        fitPending = true;
        message =forestRoots.isEmpty() ? PlayerText.tr("当前筛选没有配方树。") : PlayerText.tr("总览 %s 条配方；悬停或单击查看共享依赖，L 切换连线。", forestRoots.size());
    }

    private static Node withPathPrefix(Node node, String prefix) {
        List<Node> children = node.children().stream()
                .map(child -> withPathPrefix(child, prefix)).toList();
        return new Node(prefix + "/" + node.path(), node.material(), node.recipe(), node.batches(),
                node.state(), node.producerIds(), node.selectedProducer(), children);
    }

    private boolean matchesWithRegistry(Material need, Material output) {
        if (RecipeDependencyModel.matches(need, output)) return true;
        if (!need.constraint().isEmpty() && !need.constraint().equals(output.constraint())) return false;
        if (!need.alternatives().isEmpty()) {
            return need.alternatives().stream().anyMatch(alternative -> matchesWithRegistry(alternative, output));
        }
        if (!need.tag() || output.tag() || need.kind() != output.kind()) return false;
        ResourceLocation tag = ResourceLocation.tryParse(need.id());
        ResourceLocation item = ResourceLocation.tryParse(output.id());
        if (tag == null || item == null) return false;
        if (need.kind() == Kind.ITEM) {
            return BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM, tag))
                    .map(values -> values.stream().anyMatch(holder -> item.equals(BuiltInRegistries.ITEM.getKey(holder.value()))))
                    .orElse(false);
        }
        if (need.kind() == Kind.FLUID) {
            return BuiltInRegistries.FLUID.getTag(TagKey.create(Registries.FLUID, tag))
                    .map(values -> values.stream().anyMatch(holder -> item.equals(BuiltInRegistries.FLUID.getKey(holder.value()))))
                    .orElse(false);
        }
        return false;
    }

    private void rebuildLayout() {
        positioned.clear();
        visiblePositioned.clear();
        overviewRoots.clear();
        sharedLinks.clear();
        sharedLinkCounts.clear();
        subtreeWidths.clear();
        subtreeHeights.clear();
        rootPosition = null;
        graphHeight = 0;
        RecipeGraphLayout.Layout graph = RecipeGraphLayout.build(activeRoots(), collapsed,
                NODE_WIDTH, NODE_HEIGHT, LEVEL_STEP, SIBLING_GAP, ROOT_GAP, allRootsMode);
        graphAliases.clear();
        graphAliases.putAll(graph.aliases());
        graphNodes.clear();
        graphDemands.clear();
        for (RecipeGraphLayout.Vertex vertex : graph.vertices()) {
            Node displayNode = vertex.node();
            if (allRootsMode && displayNode.recipe() != null) {
                Material demand = displayNode.material();
                Material output = displayNode.recipe().outputs().stream()
                        .filter(value -> value.key().equals(demand.key())).findFirst().orElse(demand);
                displayNode = new Node(displayNode.path(), output, displayNode.recipe(), 1, displayNode.state(),
                        displayNode.producerIds(), displayNode.selectedProducer(), displayNode.children());
            }
            Positioned placed = new Positioned(displayNode, vertex.x(), vertex.y(), new ArrayList<>());
            graphNodes.put(vertex.key(), placed);
            graphDemands.put(vertex.node().path(), vertex.demands());
            positioned.add(placed);
        }
        for (RecipeGraphLayout.Vertex vertex : graph.vertices()) {
            Positioned placed = graphNodes.get(vertex.key());
            for (String child : vertex.children()) placed.children().add(graphNodes.get(child));
        }
        outgoingEdges.clear();
        incomingEdges.clear();
        failedEdgeRoutes = 0;
        edgeRouter = new RecipeGraphRouting.Router(graph, NODE_WIDTH, NODE_HEIGHT);
        Set<RecipeGraphRouting.Edge> primaryEdges = RecipeGraphRouting.primaryEdges(graph, NODE_WIDTH, NODE_HEIGHT);
        for (RecipeGraphLayout.Vertex vertex : graph.vertices()) {
            Positioned parent = graphNodes.get(vertex.key());
            for (String childKey : vertex.children()) {
                Positioned child = graphNodes.get(childKey);
                GraphEdge edge = new GraphEdge(parent, child, vertex.key(), childKey,
                        primaryEdges.contains(new RecipeGraphRouting.Edge(vertex.key(), childKey)));
                outgoingEdges.computeIfAbsent(parent, ignored -> new ArrayList<>()).add(edge);
                incomingEdges.computeIfAbsent(child, ignored -> new ArrayList<>()).add(edge);
            }
        }
        for (List<GraphEdge> edges : incomingEdges.values()) edges.sort(java.util.Comparator.comparingDouble(edge ->
                Math.abs(edge.parent().x() - edge.child().x()) + Math.abs(edge.parent().y() - edge.child().y())));
        for (List<GraphEdge> edges : outgoingEdges.values()) edges.sort(java.util.Comparator.comparingDouble(edge ->
                Math.abs(edge.parent().x() - edge.child().x()) + Math.abs(edge.parent().y() - edge.child().y())));
        Set<Positioned> rootSet = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Node node : activeRoots()) {
            Positioned placed = graphNodes.get(RecipeGraphLayout.key(node));
            if (placed != null && rootSet.add(placed)) overviewRoots.add(placed);
        }
        rootPosition = positioned.isEmpty() ? null : positioned.getFirst();
        graphWidth = graph.width();
        graphHeight = graph.height();
        rebuildSpatialIndex();
        if (searchIndexDirty) {
            rebuildSearchIndex();
            searchIndexDirty = false;
        } else updateSearchMatches();
    }

    private List<Node> activeRoots() {
        return allRootsMode ? forestRoots : root == null ? List.of() : List.of(root);
    }

    private List<Node> visibleChildren(Node node) {
        return collapsed.contains(node.path()) ? List.of() : node.children();
    }

    private List<Node> orderRootsBySharedMaterials(List<Node> roots) {
        int count = roots.size();
        List<Set<String>> materialsByRoot = new ArrayList<>(count);
        Map<String, List<Integer>> rootsByMaterial = new HashMap<>();
        for (int index = 0; index < count; index++) {
            Set<String> materials = new HashSet<>();
            collectMaterialKeys(roots.get(index), 0, materials);
            materialsByRoot.add(materials);
            for (String material : materials) rootsByMaterial.computeIfAbsent(material, ignored -> new ArrayList<>()).add(index);
        }
        if (rootsByMaterial.isEmpty()) return roots;

        Map<String, Double> weights = new HashMap<>();
        for (Map.Entry<String, List<Integer>> entry : rootsByMaterial.entrySet()) {
            weights.put(entry.getKey(), 1.0 + Math.log((count + 1.0) / (entry.getValue().size() + 1.0)));
        }
        double[] rootWeights = new double[count];
        for (int index = 0; index < count; index++) {
            for (String material : materialsByRoot.get(index)) rootWeights[index] += weights.get(material);
        }

        List<Node> ordered = new ArrayList<>(count);
        boolean[] placed = new boolean[count];
        int current = 0;
        int fallbackCursor = 0;
        for (int index = 1; index < count; index++) {
            if (rootWeights[index] > rootWeights[current]) current = index;
        }
        while (ordered.size() < count) {
            if (!placed[current]) {
                placed[current] = true;
                ordered.add(roots.get(current));
            }
            if (ordered.size() == count) break;

            Map<Integer, Double> sharedWeights = new HashMap<>();
            for (String material : materialsByRoot.get(current)) {
                double weight = weights.get(material);
                for (int candidate : rootsByMaterial.get(material)) {
                    if (!placed[candidate]) sharedWeights.merge(candidate, weight, Double::sum);
                }
            }
            int next = -1;
            double best = 0;
            for (Map.Entry<Integer, Double> candidateEntry : sharedWeights.entrySet()) {
                int candidate = candidateEntry.getKey();
                double shared = candidateEntry.getValue();
                double score = shared == 0 || rootWeights[candidate] == 0 || rootWeights[current] == 0
                        ? 0 : shared / Math.sqrt(rootWeights[current] * rootWeights[candidate]);
                if (score > best || Double.compare(score, best) == 0 && score > 0
                        && (next < 0 || candidate < next)) {
                    best = score;
                    next = candidate;
                }
            }
            if (next < 0) {
                while (fallbackCursor < count && placed[fallbackCursor]) fallbackCursor++;
                if (fallbackCursor < count) next = fallbackCursor++;
            }
            current = next;
        }
        return List.copyOf(ordered);
    }

    private void collectMaterialKeys(Node node, int depth, Set<String> materials) {
        if (depth > 0 && shareableMaterial(node.material())) materials.add(node.material().key());
        for (Node child : node.children()) collectMaterialKeys(child, depth + 1, materials);
    }

    private static boolean shareableMaterial(Material material) {
        return material.kind() != Kind.UNKNOWN && !material.id().isBlank()
                && !material.id().equals("minecraft:barrier") && !isInferredOutput(material);
    }

    private void rebuildSharedLinks() {
        Map<String, List<Positioned>> occurrencesByMaterial = new LinkedHashMap<>();
        for (Positioned tree : overviewRoots) {
            Map<String, SharedCandidate> nearestInTree = new HashMap<>();
            collectSharedCandidates(tree, 0, nearestInTree);
            for (Map.Entry<String, SharedCandidate> entry : nearestInTree.entrySet()) {
                occurrencesByMaterial.computeIfAbsent(entry.getKey(), ignored -> new ArrayList<>())
                        .add(entry.getValue().node());
            }
        }
        for (List<Positioned> occurrences : occurrencesByMaterial.values()) {
            for (int index = 1; index < occurrences.size(); index++) {
                Positioned first = occurrences.get(index - 1);
                Positioned second = occurrences.get(index);
                sharedLinks.add(new SharedLink(first, second));
                sharedLinkCounts.merge(first, 1, Integer::sum);
                sharedLinkCounts.merge(second, 1, Integer::sum);
            }
        }
    }

    private void collectSharedCandidates(Positioned placed, int depth, Map<String, SharedCandidate> nearest) {
        if (depth > 0) {
            Material material = placed.node().material();
            if (shareableMaterial(material)) {
                String key = material.key();
                SharedCandidate previous = nearest.get(key);
                if (previous == null || depth < previous.depth()) nearest.put(key, new SharedCandidate(placed, depth));
            }
        }
        for (Positioned child : placed.children()) collectSharedCandidates(child, depth + 1, nearest);
    }

    private double subtreeWidth(Node node) {
        Double cached = subtreeWidths.get(node);
        if (cached != null) return cached;
        List<Node> children = visibleChildren(node);
        if (children.isEmpty()) {
            subtreeWidths.put(node, (double) NODE_WIDTH);
            return NODE_WIDTH;
        }
        int columns = gridColumns(children.size());
        double[] columnWidths = new double[columns];
        for (int index = 0; index < children.size(); index++) {
            int column = index % columns;
            columnWidths[column] = Math.max(columnWidths[column], subtreeWidth(children.get(index)));
        }
        double gridWidth = (columns - 1) * SIBLING_GAP;
        for (double columnWidth : columnWidths) gridWidth += columnWidth;
        double width = Math.max(NODE_WIDTH, gridWidth);
        subtreeWidths.put(node, width);
        return width;
    }

    private double subtreeHeight(Node node) {
        Double cached = subtreeHeights.get(node);
        if (cached != null) return cached;
        List<Node> children = visibleChildren(node);
        double height = NODE_HEIGHT;
        if (!children.isEmpty()) {
            int columns = gridColumns(children.size());
            int rows = (children.size() + columns - 1) / columns;
            double[] rowHeights = new double[rows];
            for (int index = 0; index < children.size(); index++) {
                int row = index / columns;
                rowHeights[row] = Math.max(rowHeights[row], subtreeHeight(children.get(index)));
            }
            double gridHeight = (rows - 1) * SIBLING_GAP;
            for (double rowHeight : rowHeights) gridHeight += rowHeight;
            height = LEVEL_STEP + gridHeight;
        }
        subtreeHeights.put(node, height);
        return height;
    }

    private static int gridColumns(int count) {
        return Math.max(1, (int) Math.ceil(Math.sqrt(count)));
    }

    private Positioned position(Node node, double subtreeX, double originY) {
        double span = subtreeWidth(node);
        double nodeX = subtreeX + (span - NODE_WIDTH) / 2.0;
        double nodeY = originY;
        List<Positioned> children = new ArrayList<>();
        List<Node> childNodes = visibleChildren(node);
        if (!childNodes.isEmpty()) {
            int columns = gridColumns(childNodes.size());
            int rows = (childNodes.size() + columns - 1) / columns;
            double[] columnWidths = new double[columns];
            double[] rowHeights = new double[rows];
            for (int index = 0; index < childNodes.size(); index++) {
                Node child = childNodes.get(index);
                int column = index % columns;
                int row = index / columns;
                columnWidths[column] = Math.max(columnWidths[column], subtreeWidth(child));
                rowHeights[row] = Math.max(rowHeights[row], subtreeHeight(child));
            }
            double gridWidth = (columns - 1) * SIBLING_GAP;
            for (double columnWidth : columnWidths) gridWidth += columnWidth;
            double[] columnX = new double[columns];
            for (int column = 1; column < columns; column++) {
                columnX[column] = columnX[column - 1] + columnWidths[column - 1] + SIBLING_GAP;
            }
            double[] rowY = new double[rows];
            rowY[0] = originY + LEVEL_STEP;
            for (int row = 1; row < rows; row++) {
                rowY[row] = rowY[row - 1] + rowHeights[row - 1] + SIBLING_GAP;
            }
            double gridX = subtreeX + (span - gridWidth) / 2.0;
            for (int index = 0; index < childNodes.size(); index++) {
                Node child = childNodes.get(index);
                int column = index % columns;
                int row = index / columns;
                double childWidth = subtreeWidth(child);
                double childX = gridX + columnX[column] + (columnWidths[column] - childWidth) / 2.0;
                children.add(position(child, childX, rowY[row]));
            }
        }
        Positioned placed = new Positioned(node, nodeX, nodeY, List.copyOf(children));
        positioned.add(placed);
        graphHeight = Math.max(graphHeight, nodeY + NODE_HEIGHT);
        return placed;
    }

    private void clearSpatialIndex() {
        nodesByCell.clear();
        linksByCell.clear();
        oversizedLinks.clear();
        nodeCandidates.clear();
        linkCandidates.clear();
    }

    private void rebuildSpatialIndex() {
        clearSpatialIndex();
        for (Positioned node : positioned) {
            int minX = cell(node.x());
            int maxX = cell(node.x() + NODE_WIDTH);
            int minY = cell(node.y());
            int maxY = cell(node.y() + NODE_HEIGHT);
            for (int cellY = minY; cellY <= maxY; cellY++) {
                for (int cellX = minX; cellX <= maxX; cellX++) {
                    nodesByCell.computeIfAbsent(cellKey(cellX, cellY), ignored -> new ArrayList<>()).add(node);
                }
            }
            if (!node.children().isEmpty()) addLinkToCells(linkRegion(node));
        }
    }

    private void addLinkToCells(LinkRegion region) {
        int minX = cell(region.left());
        int maxX = cell(region.right());
        int minY = cell(region.top());
        int maxY = cell(region.bottom());
        long cellCount = (long) (maxX - minX + 1) * (maxY - minY + 1);
        if (cellCount > MAX_LINK_INDEX_CELLS) {
            oversizedLinks.add(region);
            return;
        }
        for (int cellY = minY; cellY <= maxY; cellY++) {
            for (int cellX = minX; cellX <= maxX; cellX++) {
                linksByCell.computeIfAbsent(cellKey(cellX, cellY), ignored -> new ArrayList<>()).add(region);
            }
        }
    }

    private LinkRegion linkRegion(Positioned node) {
        double minX = node.centerX(), maxX = minX;
        double minY = node.y(), maxY = minY;
        for (GraphEdge edge : outgoingEdges.getOrDefault(node, List.of())) {
            minX = Math.min(minX, edge.child().x() - NODE_WIDTH);
            maxX = Math.max(maxX, edge.child().x() + NODE_WIDTH * 2.0);
            minY = Math.min(minY, edge.child().y() - LEVEL_STEP);
            maxY = Math.max(maxY, edge.child().y() + NODE_HEIGHT + LEVEL_STEP);
        }
        return new LinkRegion(node, minX - 6, minY - 6, maxX + 6, maxY + 6);
    }

    private void drawVisibleLinks(GuiGraphics graphics, double left, double top, double right, double bottom) {
        linkCandidates.clear();
        forEachVisibleCell(left, top, right, bottom, key -> {
            List<LinkRegion> candidates = linksByCell.get(key);
            if (candidates == null) return;
            for (LinkRegion region : candidates) {
                if (linkCandidates.add(region) && intersects(region.left(), region.top(), region.right(), region.bottom(),
                        left, top, right, bottom)) drawLinks(graphics, region.node(), left, top, right, bottom);
            }
        });
        for (LinkRegion region : oversizedLinks) {
            if (linkCandidates.add(region) && intersects(region.left(), region.top(), region.right(), region.bottom(),
                    left, top, right, bottom)) drawLinks(graphics, region.node(), left, top, right, bottom);
        }
    }

    private void collectVisibleNodes(double left, double top, double right, double bottom) {
        visiblePositioned.clear();
        nodeCandidates.clear();
        forEachVisibleCell(left, top, right, bottom, key -> {
            List<Positioned> candidates = nodesByCell.get(key);
            if (candidates == null) return;
            for (Positioned node : candidates) {
                if (nodeCandidates.add(node) && intersects(node.x(), node.y(), node.x() + NODE_WIDTH,
                        node.y() + NODE_HEIGHT, left, top, right, bottom)) visiblePositioned.add(node);
            }
        });
    }

    private static void forEachVisibleCell(double left, double top, double right, double bottom,
                                           Consumer<Long> action) {
        int minX = cell(left);
        int maxX = cell(right);
        int minY = cell(top);
        int maxY = cell(bottom);
        for (int cellY = minY; cellY <= maxY; cellY++) {
            for (int cellX = minX; cellX <= maxX; cellX++) action.accept(cellKey(cellX, cellY));
        }
    }

    private static int cell(double coordinate) {
        return (int) Math.floor(coordinate / SPATIAL_CELL_SIZE);
    }

    private static long cellKey(int x, int y) {
        return ((long) x << 32) ^ (y & 0xFFFFFFFFL);
    }

    public void fit() {
        if (rootPosition == null || width < 20 || height < 20) { fitPending = true; return; }
        // Leave room for the canvas controls and the fixed-size far-view icons.
        double contentHeight = Math.max(1, height - 50.0);
        double fit = Math.min((width - 28.0) / Math.max(1, graphWidth), contentHeight / Math.max(1, graphHeight));
        zoom = Math.clamp(fit, 0.02, 1.25);
        panX = width / 2.0 - graphWidth / 2.0 * zoom;
        panY = 36 + Math.max(0, contentHeight - graphHeight * zoom) / 2.0;
        fitPending = false;
    }

    public void resetView() { fit(); }

    public void zoomBy(double factor) {
        if (!hasRoot() || !Double.isFinite(factor) || factor <= 0) return;
        zoomAt(x + width / 2.0, y + height / 2.0, factor);
    }

    private void zoomAt(double mouseX, double mouseY, double factor) {
        double anchorX = (mouseX - x - panX) / zoom;
        double anchorY = (mouseY - y - panY) / zoom;
        double next = Math.clamp(zoom * factor, 0.02, 2.4);
        if (Math.abs(next - zoom) < 0.0001) return;
        panX = mouseX - x - anchorX * next;
        panY = mouseY - y - anchorY * next;
        zoom = next;
        fitPending = false;
    }

    public void expandAll() {
        collapsed.clear();
        rebuildLayout();
        fit();
    }

    public void collapseAll() {
        collapsed.clear();
        for (Node node : activeRoots()) if (!node.children().isEmpty()) collapsed.add(node.path());
        rebuildLayout();
        fit();
    }

    public void render(GuiGraphics graphics, Font font, int x, int y, int width, int height, int mouseX, int mouseY) {
        render(graphics, font, x, y, width, height, mouseX, mouseY, false);
    }

    public void render(GuiGraphics graphics, Font font, int x, int y, int width, int height,
                       int mouseX, int mouseY, boolean canvasOnly) {
        boolean resized = this.width != width || this.height != height;
        this.x = x;
        this.y = y;
        this.width = Math.max(20, width);
        this.height = Math.max(20, height);
        if (fitPending || resized && rootPosition != null) fit();
        LdlibUiStyle.drawPanelBackground(graphics, x, y, width, height);
        if (rootPosition == null) {
            if (canvasOnly) {
                graphics.drawString(font, PlayerText.tr("Esc 退出全屏"), x + 12, y + 9, SECONDARY, false);
                drawZoomScale(graphics, font, x, y, width);
            }
            String title = allRootsMode ? PlayerText.tr("当前筛选没有配方树") : PlayerText.tr("选择一个配方查看材料关系");
            String subtitle = emptySubtitle(canvasOnly, allRootsMode);
            int textMaxWidth = Math.max(1, width - 24);
            int titleWidth = Math.min(textMaxWidth, font.width(title));
            int centerY = y + height / 2;
            graphics.drawString(font, clipped(font, title, textMaxWidth),
                    x + (width - titleWidth) / 2, centerY - 9, TEXT, false);
            drawCenteredLines(graphics, font, subtitle, x, width, textMaxWidth, centerY + 8);
            return;
        }

        Vector3f clipStart = graphics.pose().last().pose().transformPosition(x + 2, y + Math.min(30, height - 4), 0, new Vector3f());
        Vector3f clipEnd = graphics.pose().last().pose().transformPosition(x + width - 2, y + height - 2, 0, new Vector3f());
        graphics.enableScissor((int)Math.floor(clipStart.x()), (int)Math.floor(clipStart.y()),
                (int)Math.ceil(clipEnd.x()), (int)Math.ceil(clipEnd.y()));
        graphics.pose().pushPose();
        graphics.pose().translate(x + panX, y + panY, 0);
        graphics.pose().scale((float)zoom, (float)zoom, 1.0F);
        double left = -panX / zoom - 8;
        double top = -panY / zoom - 8;
        double right = (width - panX) / zoom + 8;
        double bottom = (height - panY) / zoom + 8;
        edgeRoutesRemaining = 12;
        visiblePositioned.clear();
        boolean lowDetail = lowDetailOverview();
        if (lowDetail) {
            if (allRootsMode) {
                for (Positioned node : overviewRoots) {
                    double size = 16.0 / zoom;
                    if (!intersects(node.centerX() - size / 2, node.y() + NODE_HEIGHT / 2.0 - size / 2,
                            node.centerX() + size / 2, node.y() + NODE_HEIGHT / 2.0 + size / 2,
                            left, top, right, bottom)) continue;
                    visiblePositioned.add(node);
                }
            } else {
                collectVisibleNodes(left, top, right, bottom);
            }
        } else {
            collectVisibleNodes(left, top, right, bottom);
        }
        Positioned hovered = hit(mouseX, mouseY);
        if (isInsideMiniMap(mouseX, mouseY) || isInsideConnectionControl(mouseX, mouseY)) hovered = null;
        String hoverPath = hovered == null ? "" : hovered.node().path();
        if (!hoverPath.equals(hoveredNodePath)) {
            hoveredNodePath = hoverPath;
            hoveredSinceNanos = System.nanoTime();
        }
        focusedNeighbors.clear();
        Positioned focus = hovered != null ? hovered : graphNodes.get(graphAliases.get(pinnedFocusPath));
        if (!lowDetail) {
            if (connectionMode != ConnectionMode.FOCUS) drawVisibleLinks(graphics, left, top, right, bottom);
            if (focus != null) drawSharedLinks(graphics, focus, left, top, right, bottom);
        }
        if (lowDetail) {
            for (Positioned node : visiblePositioned) drawOverviewMarker(graphics, font, node, node == hovered);
        } else {
            for (Positioned node : visiblePositioned) drawNode(graphics, font, node, node == focus || focusedNeighbors.contains(node),
                    searchMatchPaths.contains(node.node().path()), node.node().path().equals(selectedSearchPath));
        }
        graphics.pose().popPose();
        graphics.disableScissor();
        drawMiniMap(graphics, font);
        RecipeGraphView.drawModes(graphics, font, x, y, connectionMode.ordinal(), mouseX, mouseY);
        if (failedEdgeRoutes > 0 && width >= 380) {
            graphics.drawString(font, PlayerText.tr("部分连线无法绕开节点：") + failedEdgeRoutes,
                    x + 118, y + 22, SECONDARY, false);
        }
        if (canvasOnly) graphics.drawString(font, PlayerText.tr("Esc 退出全屏"), x + 118, y + 9, SECONDARY, false);
        if (lowDetail && width >= 250) graphics.drawString(font, PlayerText.tr("点击标记放大"),
                x + 118, y + (canvasOnly ? 20 : 9), SECONDARY, false);
        drawZoomScale(graphics, font, x, y, width);
        if (isInsideConnectionControl(mouseX, mouseY)) drawConnectionTooltip(graphics, font, mouseX, mouseY);
        else if (hovered != null && contains(mouseX, mouseY)
                && (Screen.hasShiftDown() || System.nanoTime() - hoveredSinceNanos >= 450_000_000L)) {
            drawTooltip(graphics, font, hovered, mouseX, mouseY);
        }
        else if (isInsideMiniMap(mouseX, mouseY)) drawMiniMapTooltip(graphics, font, mouseX, mouseY);
    }

    private void drawLinks(GuiGraphics graphics, Positioned node,
                           double viewLeft, double viewTop, double viewRight, double viewBottom) {
        boolean showAllConnections = showAllConnectionsAtCurrentZoom();
        for (GraphEdge edge : outgoingEdges.getOrDefault(node, List.of())) {
            if (edge.primary() || connectionMode == ConnectionMode.ALL && showAllConnections) {
                drawDependencyEdge(graphics, edge, LdlibUiStyle.LINK_MUTED, 1);
            }
        }
    }

    private void drawZoomScale(GuiGraphics graphics, Font font, int x, int y, int width) {
        String scale = Math.round(zoom * 100) + "%";
        int scaleWidth = font.width(scale) + 8;
        LdlibUiStyle.drawButtonBackground(graphics, x + width - scaleWidth - 6, y + 5,
                scaleWidth, 16, false);
        graphics.drawString(font, scale, x + width - font.width(scale) - 9, y + 9, SECONDARY, false);
    }

    private boolean showAllConnectionsAtCurrentZoom() {
        if (!allRootsMode && positioned.size() < LOW_DETAIL_MIN_NODES) return true;
        boolean largeGraph = positioned.size() >= LOW_DETAIL_MIN_NODES
                || allRootsMode && overviewRoots.size() >= MINIMAP_MIN_ROOTS;
        return !largeGraph || zoom >= OVERVIEW_FULL_LINK_ZOOM;
    }

    private void drawSharedLinks(GuiGraphics graphics, Positioned hovered, double viewLeft, double viewTop,
                                 double viewRight, double viewBottom) {
        for (GraphEdge edge : incomingEdges.getOrDefault(hovered, List.of()).stream().limit(12).toList()) {
            focusedNeighbors.add(edge.parent());
            drawDependencyEdge(graphics, edge, ACCENT, 2);
        }
        for (GraphEdge edge : outgoingEdges.getOrDefault(hovered, List.of()).stream().limit(32).toList()) {
            focusedNeighbors.add(edge.child());
            drawDependencyEdge(graphics, edge, ACCENT, 2);
        }
    }

    private void drawDependencyEdge(GuiGraphics graphics, GraphEdge edge, int color, int thickness) {
        if (edge.route == null) {
            if (edgeRoutesRemaining <= 0 || edgeRouter == null) return;
            edgeRoutesRemaining--;
            edge.route = edgeRouter.route(edge.parentKey, edge.childKey);
            if (edge.route.size() < 2) failedEdgeRoutes++;
        }
        List<RecipeGraphRouting.Point> points = edge.route;
        if (points.size() < 2) return;
        for (int index = 1; index < points.size(); index++) {
            stroke(graphics, points.get(index - 1), points.get(index), color, thickness);
        }
        RecipeGraphRouting.Point tip = points.getLast(), from = points.get(points.size() - 2);
        double dx = tip.x() - from.x(), dy = tip.y() - from.y();
        double length = Math.hypot(dx, dy);
        if (length < 0.001) return;
        dx /= length; dy /= length;
        stroke(graphics, new RecipeGraphRouting.Point(tip.x() - dx * 5 - dy * 3, tip.y() - dy * 5 + dx * 3), tip, color, thickness);
        stroke(graphics, new RecipeGraphRouting.Point(tip.x() - dx * 5 + dy * 3, tip.y() - dy * 5 - dx * 3), tip, color, thickness);
    }

    private static void stroke(GuiGraphics graphics, RecipeGraphRouting.Point from, RecipeGraphRouting.Point to,
                               int color, int thickness) {
        double dx = to.x() - from.x(), dy = to.y() - from.y();
        double length = Math.hypot(dx, dy);
        if (length < 0.001) return;
        graphics.pose().pushPose();
        graphics.pose().translate(from.x(), from.y(), 0);
        graphics.pose().mulPose(new org.joml.Quaternionf().rotationZ((float)Math.atan2(dy, dx)));
        graphics.fill(0, -thickness / 2, (int)Math.ceil(length), (thickness + 1) / 2, color);
        graphics.pose().popPose();
    }

    private void drawSharedLink(GuiGraphics graphics, Positioned first, Positioned second,
                                double viewLeft, double viewTop, double viewRight, double viewBottom) {
        int firstCenterX = (int)Math.round(first.centerX());
        int firstCenterY = (int)Math.round(first.y() + NODE_HEIGHT / 2.0);
        int secondCenterX = (int)Math.round(second.centerX());
        int secondCenterY = (int)Math.round(second.y() + NODE_HEIGHT / 2.0);
        if (Math.abs(secondCenterX - firstCenterX) >= Math.abs(secondCenterY - firstCenterY)) {
            int startX = secondCenterX >= firstCenterX
                    ? (int)Math.round(first.x() + NODE_WIDTH) : (int)Math.round(first.x());
            int endX = secondCenterX >= firstCenterX
                    ? (int)Math.round(second.x()) : (int)Math.round(second.x() + NODE_WIDTH);
            int jointX = (startX + endX) / 2;
            dashedLine(graphics, startX, firstCenterY, jointX, firstCenterY,
                    viewLeft, viewTop, viewRight, viewBottom);
            dashedLine(graphics, jointX, firstCenterY, jointX, secondCenterY,
                    viewLeft, viewTop, viewRight, viewBottom);
            dashedLine(graphics, jointX, secondCenterY, endX, secondCenterY,
                    viewLeft, viewTop, viewRight, viewBottom);
        } else {
            int startY = secondCenterY >= firstCenterY
                    ? (int)Math.round(first.y() + NODE_HEIGHT) : (int)Math.round(first.y());
            int endY = secondCenterY >= firstCenterY
                    ? (int)Math.round(second.y()) : (int)Math.round(second.y() + NODE_HEIGHT);
            int jointY = (startY + endY) / 2;
            dashedLine(graphics, firstCenterX, startY, firstCenterX, jointY,
                    viewLeft, viewTop, viewRight, viewBottom);
            dashedLine(graphics, firstCenterX, jointY, secondCenterX, jointY,
                    viewLeft, viewTop, viewRight, viewBottom);
            dashedLine(graphics, secondCenterX, jointY, secondCenterX, endY,
                    viewLeft, viewTop, viewRight, viewBottom);
        }
    }

    private static void dashedLine(GuiGraphics graphics, int x1, int y1, int x2, int y2,
                                   double viewLeft, double viewTop, double viewRight, double viewBottom) {
        if (y1 == y2) {
            if (y1 < viewTop || y1 > viewBottom) return;
            int start = Math.max(Math.min(x1, x2), (int)Math.floor(viewLeft));
            int end = Math.min(Math.max(x1, x2), (int)Math.ceil(viewRight));
            for (int x = start; x <= end; x += 7) {
                graphics.fill(x, y1, Math.min(x + 4, end + 1), y1 + 1, SHARED_LINK);
            }
        } else if (x1 == x2) {
            if (x1 < viewLeft || x1 > viewRight) return;
            int start = Math.max(Math.min(y1, y2), (int)Math.floor(viewTop));
            int end = Math.min(Math.max(y1, y2), (int)Math.ceil(viewBottom));
            for (int y = start; y <= end; y += 7) {
                graphics.fill(x1, y, x1 + 1, Math.min(y + 4, end + 1), SHARED_LINK);
            }
        }
    }

    private static boolean linksIntersect(Positioned node, double left, double top, double right, double bottom) {
        if (node.children().isEmpty()) return false;
        double minX = node.centerX();
        double maxX = node.centerX();
        double minY = node.y() + NODE_HEIGHT;
        double maxY = minY + LEVEL_STEP - NODE_HEIGHT;
        for (Positioned child : node.children()) {
            minX = Math.min(minX, child.centerX());
            maxX = Math.max(maxX, child.centerX());
            maxY = Math.max(maxY, child.y());
        }
        return intersects(minX - 4, minY - 4, maxX + 4, maxY + 4, left, top, right, bottom);
    }

    private static boolean intersects(double left, double top, double right, double bottom,
                                      double viewLeft, double viewTop, double viewRight, double viewBottom) {
        return right >= viewLeft && left <= viewRight && bottom >= viewTop && top <= viewBottom;
    }

    private boolean lowDetailOverview() {
        boolean manyRoots = allRootsMode && overviewRoots.size() >= MINIMAP_MIN_ROOTS;
        if (!manyRoots && positioned.size() < LOW_DETAIL_MIN_NODES) return false;
        double capacity = Math.max(1.0, OVERVIEW_NODE_BUDGET - LOW_DETAIL_MIN_NODES);
        double complexity = Math.clamp((positioned.size() - (double)LOW_DETAIL_MIN_NODES) / capacity, 0.0, 1.0);
        double detailZoom = OVERVIEW_DETAIL_ZOOM
                + (OVERVIEW_MAX_DETAIL_ZOOM - OVERVIEW_DETAIL_ZOOM) * complexity;
        return zoom < detailZoom;
    }

    private boolean overviewIconsVisible() {
        return visiblePositioned.size() <= 96;
    }

    private void drawOverviewMarker(GuiGraphics graphics, Font font, Positioned root, boolean hovered) {
        boolean matched = allRootsMode ? searchMatchedRootPaths.contains(root.node().path())
                : searchMatchPaths.contains(root.node().path());
        String selectedRootPath = rootPathByNodePath.get(selectedSearchPath);
        boolean selected = allRootsMode
                ? selectedRootPath != null && selectedRootPath.equals(root.node().path())
                : root.node().path().equals(selectedSearchPath);
        boolean icon = overviewIconsVisible() || hovered || selected
                || matched && searchMatchedRootPaths.size() <= 96;
        double worldSize = (icon ? 16.0 : 4.0) / zoom;
        int markerX = (int)Math.round(root.centerX() - worldSize / 2.0);
        int markerY = (int)Math.round(root.y() + NODE_HEIGHT / 2.0 - worldSize / 2.0);
        int markerSize = Math.max(2, (int)Math.ceil(worldSize));
        if (icon) {
            graphics.pose().pushPose();
            graphics.pose().translate(markerX, markerY, 0);
            graphics.pose().scale((float)(worldSize / 18.0), (float)(worldSize / 18.0), 1.0F);
            drawMaterialIcon(graphics, font, root.node().material(), 0, 0);
            graphics.pose().popPose();
        } else {
            graphics.fill(markerX - 1, markerY - 1, markerX + markerSize + 1, markerY + markerSize + 1, LdlibUiStyle.FRAME);
            graphics.fill(markerX, markerY, markerX + markerSize, markerY + markerSize, stateColor(root.node().state()));
        }
        if (matched || selected || hovered) {
            graphics.renderOutline(markerX - 2, markerY - 2, markerSize + 4, markerSize + 4,
                    selected ? LdlibUiStyle.SELECTED_GOLD : hovered ? LdlibUiStyle.TEXT : LdlibUiStyle.LINK_HOVER);
        }
    }

    private boolean hasMiniMap() {
        boolean manyRoots = allRootsMode && overviewRoots.size() >= MINIMAP_MIN_ROOTS;
        boolean denseGraph = positioned.size() >= LOW_DETAIL_MIN_NODES;
        return (manyRoots || denseGraph)
                && graphWidth > 0 && graphHeight > 0 && width >= 180 && height >= 130;
    }

    private RecipeGraphView.Bounds miniMapBounds() {
        return RecipeGraphView.miniMapBounds(x, y, width, height, miniMapCollapsed);
    }
    private int miniMapX() { return miniMapBounds().x(); }
    private int miniMapY() { return miniMapBounds().y(); }

    private boolean isInsideMiniMap(double mouseX, double mouseY) {
        return hasMiniMap() && miniMapBounds().contains(mouseX, mouseY);
    }

    private void drawMiniMap(GuiGraphics graphics, Font font) {
        if (!hasMiniMap()) return;
        int mapX = miniMapX();
        int mapY = miniMapY();
        int mapWidth = miniMapBounds().width();
        int mapHeight = miniMapBounds().height();
        LdlibUiStyle.drawPanelBackground(graphics, mapX, mapY, mapWidth, mapHeight);
        boolean rootOverview = allRootsMode && overviewRoots.size() >= MINIMAP_MIN_ROOTS;
        List<Positioned> mapNodes = rootOverview ? overviewRoots : positioned;
        String mapLabel = PlayerText.tr("导航 · ") + (rootOverview ? overviewRoots.size() : positioned.size());
        graphics.drawString(font, clipped(font, mapLabel, RecipeGraphView.miniMapLabelBudget(miniMapBounds())),
                mapX + 6, mapY + 5, TEXT, false);
        graphics.drawString(font, miniMapCollapsed ? "+" : "−", mapX + mapWidth - 14, mapY + 5, ACCENT, false);
        if (miniMapCollapsed) return;
        int innerX = mapX + 5;
        int innerY = mapY + 17;
        int innerWidth = mapWidth - 10;
        int innerHeight = mapHeight - 22;
        graphics.fill(innerX, innerY, innerX + innerWidth, innerY + innerHeight, LdlibUiStyle.NODE_INNER);
        int markerStep = Math.max(1, (mapNodes.size() + MINIMAP_MAX_MARKERS - 1) / MINIMAP_MAX_MARKERS);
        for (int index = 0; index < mapNodes.size(); index += markerStep) {
            Positioned node = mapNodes.get(index);
            int pointX = innerX + (int)Math.round((node.centerX() / graphWidth) * (innerWidth - 3));
            double nodeY = rootOverview ? node.y() : node.y() + NODE_HEIGHT / 2.0;
            int pointY = innerY + (int)Math.round((nodeY / graphHeight) * (innerHeight - 3));
            graphics.fill(pointX, pointY, pointX + 2, pointY + 2, miniMapStateColor(node.node().state()));
        }

        double viewLeft = Math.clamp(-panX / zoom, 0, graphWidth);
        double viewTop = Math.clamp(-panY / zoom, 0, graphHeight);
        double viewRight = Math.clamp((width - panX) / zoom, 0, graphWidth);
        double viewBottom = Math.clamp((height - panY) / zoom, 0, graphHeight);
        int boxLeft = innerX + (int)Math.floor(viewLeft / graphWidth * innerWidth);
        int boxTop = innerY + (int)Math.floor(viewTop / graphHeight * innerHeight);
        int boxRight = innerX + (int)Math.ceil(viewRight / graphWidth * innerWidth);
        int boxBottom = innerY + (int)Math.ceil(viewBottom / graphHeight * innerHeight);
        boxLeft = Math.clamp(boxLeft, innerX, innerX + innerWidth - 2);
        boxTop = Math.clamp(boxTop, innerY, innerY + innerHeight - 2);
        boxRight = Math.clamp(Math.max(boxLeft + 2, boxRight), boxLeft + 2, innerX + innerWidth);
        boxBottom = Math.clamp(Math.max(boxTop + 2, boxBottom), boxTop + 2, innerY + innerHeight);
        graphics.fill(boxLeft + 1, boxTop + 1, boxRight - 1, boxBottom - 1, LdlibUiStyle.VIEWPORT_FILL);
        graphics.renderOutline(boxLeft, boxTop, boxRight - boxLeft, boxBottom - boxTop, LdlibUiStyle.HOVER);
    }

    private void drawMiniMapTooltip(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        List<String> lines = miniMapCollapsed || mouseY < miniMapY() + 17
                ? List.of(miniMapCollapsed ? PlayerText.tr("点击展开导航图") : PlayerText.tr("点击标题收起导航图"))
                : List.of(PlayerText.tr("点击或拖动：移动视口"), PlayerText.tr("点击标题可收起导航图"));
        int tooltipWidth = lines.stream().mapToInt(font::width).max().orElse(80) + 12;
        int tooltipHeight = lines.size() * 10 + 8;
        int tooltipX = Math.clamp(mouseX + 12, x + 4, Math.max(x + 4, x + width - tooltipWidth - 4));
        int tooltipY = Math.clamp(mouseY + 12, y + 4, Math.max(y + 4, y + height - tooltipHeight - 4));
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 800);
        LdlibUiStyle.drawPanelBackground(graphics, tooltipX, tooltipY, tooltipWidth, tooltipHeight);
        for (int index = 0; index < lines.size(); index++) {
            graphics.drawString(font, lines.get(index), tooltipX + 6, tooltipY + 4 + index * 10,
                    index == 0 ? TEXT : SECONDARY, false);
        }
        graphics.pose().popPose();
    }

    private static int stateColor(State state) {
        return switch (state) {
            case CYCLE -> 0xFF943346;
            case PROBABILISTIC -> 0xFF6D4E18;
            case LIMIT, UNKNOWN -> 0xFF535568;
            case RAW -> 0xFF465872;
            case RECIPE -> ACCENT;
        };
    }

    private static int miniMapStateColor(State state) {
        return switch (state) {
            case CYCLE -> 0xFFFF7A86;
            case PROBABILISTIC -> 0xFFFFD16A;
            case LIMIT, UNKNOWN -> LdlibUiStyle.SLOT;
            case RAW -> LdlibUiStyle.ACTIVE;
            case RECIPE -> LdlibUiStyle.GRID;
        };
    }

    private void focusMiniMap(double mouseX, double mouseY) {
        int innerX = miniMapX() + 5;
        int innerY = miniMapY() + 17;
        int innerWidth = miniMapBounds().width() - 10;
        int innerHeight = miniMapBounds().height() - 22;
        double graphX = Math.clamp((mouseX - innerX) / innerWidth, 0, 1) * graphWidth;
        double graphY = Math.clamp((mouseY - innerY) / innerHeight, 0, 1) * graphHeight;
        panX = width / 2.0 - graphX * zoom;
        panY = height / 2.0 - graphY * zoom;
        fitPending = false;
    }

    private static void line(GuiGraphics graphics, int x1, int y1, int x2, int y2) {
        int left = Math.min(x1, x2);
        int top = Math.min(y1, y2);
        int right = Math.max(x1, x2) + 2;
        int bottom = Math.max(y1, y2) + 2;
        graphics.fill(left - 1, top - 1, right + 1, bottom + 1, LdlibUiStyle.FACE);
        graphics.fill(left, top, right, bottom, ACCENT);
    }

    private void drawNode(GuiGraphics graphics, Font font, Positioned placed, boolean hovered,
                          boolean searchMatch, boolean selectedMatch) {
        Node node = placed.node();
        int x = (int)Math.round(placed.x());
        int y = (int)Math.round(placed.y());
        int edge = stateColor(node.state());
        boolean multipleOutputs = node.recipe() != null && node.recipe().outputs().size() > 1;
        String amount = node.material().constraint().startsWith("配方材料未识别:") ? PlayerText.tr("材料待识别")
                : isInferredOutput(node.material()) ? PlayerText.tr("产物未确定") : quantity(node.material());
        if (node.recipe() == null && graphDemands.getOrDefault(node.path(), List.of()).size() > 1) {
            amount = PlayerText.tr("用量见各路需求");
        }
        String state = node.material().constraint().startsWith("配方材料未识别:") ? PlayerText.tr("查看配方定义")
                : isInferredOutput(node.material()) ? PlayerText.tr("示意图标")
                : isRepresentative(node.material()) || hasDisplayRepresentative(node.material()) ? PlayerText.tr("代表物品") : switch (node.state()) {
            case RECIPE -> PlayerText.tr("制作 ×") + node.batches();
            case RAW -> PlayerText.tr("原料");
            case CYCLE -> PlayerText.tr("循环引用");
            case LIMIT -> PlayerText.tr("展开上限");
            case PROBABILISTIC -> PlayerText.tr("概率产物");
            case UNKNOWN -> PlayerText.tr("未识别");
        };
        int consumers = graphDemands.getOrDefault(node.path(), List.of()).size();
        if (consumers > 1) state = PlayerText.tr("共用 · ") + PlayerText.tr("%s 处", consumers);
        String extraOutputs = multipleOutputs ? "+" + (node.recipe().outputs().size() - 1) : "";
        String producer = node.producerIds().size() > 1
                ? (node.selectedProducer() + 1) + "/" + node.producerIds().size() : "";
        boolean pinned = placed == graphNodes.get(graphAliases.get(pinnedFocusPath));
        RecipeGraphView.drawCard(graphics, font, x, y, new RecipeGraphView.Card(
                displayName(node.material()), amount, state, edge, extraOutputs, producer,
                !node.children().isEmpty(), collapsed.contains(node.path()), hovered || searchMatch,
                pinned, searchMatch, selectedMatch));
        drawMaterialIcon(graphics, font, node.material(), x + RecipeGraphView.ICON_X, y + RecipeGraphView.ICON_Y);
    }

    private void drawMaterialIcon(GuiGraphics graphics, Font font, Material material, int x, int y) {
        LdlibUiStyle.drawSlotBackground(graphics, x, y, 18, 18, false);
        Material iconMaterial = material;
        if (!material.alternatives().isEmpty()) {
            int index = (int)Math.floorMod(System.currentTimeMillis() / 1000, material.alternatives().size());
            iconMaterial = material.alternatives().get(index);
        }
        iconMaterial = RecipeDependencyModel.displayRepresentative(iconMaterial);
        ItemStack item = itemIcon(iconMaterial);
        if (!item.isEmpty()) graphics.renderItem(item, x + 1, y + 1);
        else if (iconMaterial.kind() == Kind.FLUID) {
            Fluid fluid = fluidIcon(iconMaterial);
            if (fluid != null) {
                try {
                    IClientFluidTypeExtensions extension = IClientFluidTypeExtensions.of(fluid);
                    ResourceLocation texture = extension.getStillTexture();
                    int tint = extension.getTintColor();
                    if (texture != null) graphics.blit(x + 1, y + 1, 0, 16, 16,
                            Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(texture),
                            ((tint >> 16) & 255) / 255F, ((tint >> 8) & 255) / 255F, (tint & 255) / 255F, 1F);
                } catch (RuntimeException ignored) {
                    graphics.fill(x + 2, y + 3, x + 16, y + 16, LdlibUiStyle.FLUID_FILL);
                }
            } else graphics.drawString(font, PlayerText.tr("液"), x + 7, y + 8, LdlibUiStyle.FLUID_TEXT, false);
        } else if (iconMaterial.kind() == Kind.CHEMICAL) {
            graphics.drawString(font, PlayerText.tr("化"), x + 4, y + 4, SECONDARY, false);
        } else {
            graphics.drawString(font, "?", x + 6, y + 5, TEXT, false);
        }
        if (material.tag()) {
            graphics.fill(x - 1, y - 2, x + 8, y + 8, ACCENT);
            graphics.drawString(font, "#", x, y - 1, 0xFFFFFFFF, false);
        } else if (!material.alternatives().isEmpty()) {
            graphics.fill(x - 1, y - 2, x + 9, y + 8, LdlibUiStyle.HOVER);
            graphics.drawString(font, "∨", x, y - 1, TEXT, false);
        }
    }

    private static ItemStack itemIcon(Material material) {
        if (!material.alternatives().isEmpty()) {
            int index = (int)Math.floorMod(System.currentTimeMillis() / 1000, material.alternatives().size());
            return itemIcon(material.alternatives().get(index));
        }
        if (material.kind() != Kind.ITEM) return ItemStack.EMPTY;
        String cacheKey = material.key() + ":" + Math.round(material.amount())
                + (material.tag() ? ":" + System.currentTimeMillis() / 1000 : "");
        ItemStack cached = ITEM_ICON_CACHE.get(cacheKey);
        if (cached != null) return cached.copy();
        ResourceLocation id = ResourceLocation.tryParse(material.id());
        if (id == null) return ItemStack.EMPTY;
        if (material.tag()) {
            var values = BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM, id));
            if (values.isEmpty() || values.get().size() == 0) return ItemStack.EMPTY;
            int index = (int)Math.floorMod(System.currentTimeMillis() / 1000, values.get().size());
            ItemStack stack = new ItemStack(values.get().get(index).value());
            ITEM_ICON_CACHE.put(cacheKey, stack.copy());
            return stack;
        }
        if (!BuiltInRegistries.ITEM.containsKey(id)) return ItemStack.EMPTY;
        ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(id));
        ItemStack detailed = componentIcon(material, stack);
        ITEM_ICON_CACHE.put(cacheKey, detailed.copy());
        return detailed;
    }

    private static ItemStack componentIcon(Material material, ItemStack fallback) {
        String constraint = material.constraint();
        int literalMarker = constraint.indexOf("物品组件:");
        if (literalMarker >= 0) {
            String literalComponents = constraint.substring(literalMarker + "物品组件:".length());
            int nextConstraint = literalComponents.indexOf(" & ");
            if (nextConstraint >= 0) literalComponents = literalComponents.substring(0, nextConstraint);
            ItemStack parsed = parseKubeJsIcon(material.id() + literalComponents, fallback);
            if (!parsed.isEmpty()) return parsed;
        }

        JsonObject constrainedStack = firstComponentObject(constraint);
        if (constrainedStack == null) return fallback;
        JsonObject stackJson = new JsonObject();
        stackJson.addProperty("id", material.id());
        if (constrainedStack.has("components")) {
            stackJson.add("components", constrainedStack.get("components").deepCopy());
        } else if (constrainedStack.has("nbt")) {
            stackJson.add("components", constrainedStack.get("nbt").deepCopy());
        } else return fallback;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return fallback;
        try {
            RegistryAccess registries = minecraft.level.registryAccess();
            return ItemStack.CODEC.parse(registries.createSerializationContext(JsonOps.INSTANCE), stackJson)
                    .result().filter(stack -> !stack.isEmpty()).orElse(fallback);
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }

    private static ItemStack parseKubeJsIcon(String literal, ItemStack fallback) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return fallback;
        try {
            ItemStack stack = RecipeEditorDraftRecovery.parseKubeJsItem(literal, minecraft.level.registryAccess());
            return stack.isEmpty() ? fallback : stack;
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }

    private static JsonObject firstComponentObject(String constraint) {
        for (int start = constraint.indexOf('{'); start >= 0; start = constraint.indexOf('{', start + 1)) {
            int depth = 0;
            boolean quoted = false;
            boolean escaped = false;
            for (int end = start; end < constraint.length(); end++) {
                char character = constraint.charAt(end);
                if (quoted) {
                    if (escaped) escaped = false;
                    else if (character == '\\') escaped = true;
                    else if (character == '"') quoted = false;
                    continue;
                }
                if (character == '"') quoted = true;
                else if (character == '{') depth++;
                else if (character == '}' && --depth == 0) {
                    try {
                        JsonElement parsed = JsonParser.parseString(constraint.substring(start, end + 1));
                        if (parsed.isJsonObject()) {
                            JsonObject object = parsed.getAsJsonObject();
                            if (object.has("components") || object.has("nbt")) return object;
                        }
                    } catch (RuntimeException ignored) {
                    }
                    break;
                }
            }
        }
        return null;
    }

    private static Fluid fluidIcon(Material material) {
        if (!material.alternatives().isEmpty()) {
            int index = (int)Math.floorMod(System.currentTimeMillis() / 1000, material.alternatives().size());
            return fluidIcon(material.alternatives().get(index));
        }
        ResourceLocation id = ResourceLocation.tryParse(material.id());
        if (id == null) return null;
        if (material.tag()) {
            var values = BuiltInRegistries.FLUID.getTag(TagKey.create(Registries.FLUID, id));
            if (values.isEmpty() || values.get().size() == 0) return null;
            int index = (int)Math.floorMod(System.currentTimeMillis() / 1000, values.get().size());
            return values.get().get(index).value();
        }
        return BuiltInRegistries.FLUID.containsKey(id) ? BuiltInRegistries.FLUID.get(id) : null;
    }

    private static String displayName(Material material) {
        if (material.constraint().startsWith("配方材料未识别:")) return material.id();
        Material displayMaterial = RecipeDependencyModel.displayRepresentative(material);
        ItemStack stack = itemIcon(displayMaterial);
        if (!stack.isEmpty() && (isRepresentative(material) || hasDisplayRepresentative(material)
                || material.tag() || !material.alternatives().isEmpty())) {
            return stack.getHoverName().getString();
        }
        if (material.tag()) return "#" + material.id();
        if (!material.alternatives().isEmpty()) return PlayerText.tr("可替代原料");
        if (!stack.isEmpty()) return stack.getHoverName().getString();
        int separator = material.id().indexOf(':');
        return separator < 0 ? material.id() : material.id().substring(separator + 1);
    }

    private static String quantity(Material material) {
        String unit = material.kind() == Kind.FLUID || material.kind() == Kind.CHEMICAL ? " mB" : "";
        double value = material.amount();
        String amount = !Double.isFinite(value) ? "?" : NUMBER.format(value);
        return "×" + amount + unit + (material.chance() < 1 ? " · " + NUMBER.format(material.chance() * 100) + "%" : "");
    }

    private void drawTooltip(GuiGraphics graphics, Font font, Positioned placed, int mouseX, int mouseY) {
        Node node = placed.node();
        if (!Screen.hasShiftDown()) {
            List<String> compact = new ArrayList<>();
            compact.add(displayName(node.material()));
            Material representative = RecipeDependencyModel.displayRepresentative(node.material());
            if (!representative.id().isBlank()) compact.add((node.material().tag() ? "#" : "") + representative.id());
            int consumers = graphDemands.getOrDefault(node.path(), List.of()).size();
            if (node.material().constraint().startsWith("配方材料未识别:")) compact.add(PlayerText.tr("材料条件尚未识别，按住 Shift 查看原始数据"));
            else if (isInferredOutput(node.material())) compact.add(PlayerText.tr("图标来自配方材料，实际产物尚未确定"));
            else if (consumers > 1) compact.add(PlayerText.tr("共用材料 · %s 处引用，数量见详细信息", consumers));
            else compact.add((allRootsMode && node.recipe() != null ? PlayerText.tr("单批产出 ") : PlayerText.tr("需求 ")) + quantity(node.material()));
            compact.add(node.recipe() != null ? PlayerText.tr("右键查看配方 · 按住 Shift 展开详情") : PlayerText.tr("Alt+点击查用途 · 按住 Shift 展开详情"));
            drawTooltipLines(graphics, font, compact, node.recipe() != null, mouseX, mouseY, 6);
            return;
        }
        List<String> raw = new ArrayList<>();
        raw.add(displayName(node.material()));
        Material representative = RecipeDependencyModel.displayRepresentative(node.material());
        raw.add(hasDisplayRepresentative(node.material()) ? PlayerText.tr("谓词代表物品 ID：%s", representative.id()) : (node.material().tag() ? PlayerText.tr("标签 #") : "ID：") + node.material().id());
        if (isInferredOutput(node.material())) {
            raw.add(PlayerText.tr("尚未提取到固定产物；图标来自此配方中的材料，不代表实际产物。"));
        } else if (isRepresentative(node.material())) {
            raw.add(PlayerText.tr("需求 %s", quantity(node.material())));
            raw.add(PlayerText.tr("该物品是从复杂谓词中提取的代表图标，完整条件见下方。"));
        } else if (hasDisplayRepresentative(node.material())) {
            raw.add(PlayerText.tr("已从复杂材料数据中找到本整合包已注册的代表物品；原材料仍按未知条件处理。"));
        } else if (allRootsMode && node.recipe() != null) raw.add(PlayerText.tr("单批产出 %s", quantity(node.material())));
        else if (graphDemands.getOrDefault(node.path(), List.of()).size() <= 1) raw.add(PlayerText.tr("需求 %s", quantity(node.material())));
        if (node.material().kind() == Kind.ITEM || node.material().kind() == Kind.FLUID) {
            // Keep the JEI shortcut near the top so it remains visible in long recipe tooltips.
            raw.add(PlayerText.tr("Alt+左键在 JEI 中查看材料用途"));
        }
        if (node.recipe() != null && node.recipe().outputs().size() > 1) {
            raw.add(PlayerText.tr("此配方共有 %s 项产物：", node.recipe().outputs().size()));
            for (Material output : node.recipe().outputs()) raw.add(PlayerText.tr("产物 %s %s", output.label(), quantity(output)));
        }
        if (!node.material().alternatives().isEmpty()) {
            raw.add(PlayerText.tr("可替代项：%s（图标轮换显示）", node.material().alternatives().size()));
            for (Material alternative : node.material().alternatives()) {
                raw.add(PlayerText.tr("可选：%s%s", (alternative.tag() ? "#" : ""), alternative.id()));
            }
        }
        if (!node.material().constraint().isEmpty()) raw.add(PlayerText.tr("组件 / 条件约束：%s", RecipeDependencyModel.displayConstraint(node.material().constraint())));
        if (node.recipe() != null) {
            raw.add(PlayerText.tr("配方：%s", node.recipe().id()));
            raw.add(PlayerText.tr("类型：%s", node.recipe().type()));
            if (!node.recipe().note().isBlank()) raw.add(node.recipe().note());
            raw.add(connectionMode == ConnectionMode.FOCUS ? PlayerText.tr("单击固定焦点；右上角折叠；右键打开配方详情") : PlayerText.tr("左键展开/收起；右键打开配方详情"));
            raw.add(PlayerText.tr("Ctrl+左键复制材料 ID；Ctrl+右键复制配方 ID"));
        } else raw.add(PlayerText.tr("Ctrl+左键复制材料 ID"));
        if (node.producerIds().size() > 1) raw.add(PlayerText.tr("点击右下角 %s/%s 切换生产配方", (node.selectedProducer() + 1), node.producerIds().size()));
        List<RecipeGraphLayout.Demand> demands = graphDemands.getOrDefault(node.path(), List.of());
        long secondary = outgoingEdges.getOrDefault(placed, List.of()).stream().filter(edge -> !edge.primary()).count();
        if (secondary > 0) raw.add(PlayerText.tr("包含 %s 条共享依赖，悬停或单击查看连接。", secondary));
        if (incomingEdges.getOrDefault(placed, List.of()).size() > 12
                || outgoingEdges.getOrDefault(placed, List.of()).size() > 32) {
            raw.add(PlayerText.tr("引用较多，仅高亮附近连接；其余可在对应配方节点上查看。"));
        }
        if (demands.size() > 1) {
            raw.add(PlayerText.tr("共享依赖：%s 个配方引用；悬停显示相邻连接。", demands.size()));
            if (allRootsMode) raw.add(PlayerText.tr("以下为每个配方加工一批所需的数量："));
            for (RecipeGraphLayout.Demand demand : demands.stream().limit(12).toList()) {
                Positioned consumer = graphNodes.get(demand.parent());
                if (consumer != null) raw.add(displayName(consumer.node().material()) + " → " + quantity(demand.material()));
            }
            if (demands.size() > 12) raw.add(PlayerText.tr("其余 %s 个引用可在对应配方节点上查看。", (demands.size() - 12)));
        }
        if (node.state() == State.RAW) raw.add(PlayerText.tr("原料：没有在 KubeJS 修改中找到稳定生产配方"));
        if (node.state() == State.CYCLE) raw.add(PlayerText.tr("循环依赖已停止展开"));
        if (node.state() == State.LIMIT) raw.add(PlayerText.tr("已达展开预算；可选择此配方作为新根查看"));
        if (node.state() == State.PROBABILISTIC) raw.add(PlayerText.tr("概率产物不能保证供给，不自动换算稳定批次"));
        drawTooltipLines(graphics, font, raw, node.recipe() != null, mouseX, mouseY,
                Math.max(2, (height - 20) / 10));
    }

    private void drawTooltipLines(GuiGraphics graphics, Font font, List<String> raw, boolean hasRecipe,
                                  int mouseX, int mouseY, int lineLimit) {
        int maxWidth = Math.min(284, Math.max(100, width - 24));
        int maxLines = Math.min(Math.max(2, (height - 20) / 10), lineLimit);
        List<String> lines = new ArrayList<>();
        boolean truncated = false;
        for (int rawIndex = 0; rawIndex < raw.size(); rawIndex++) {
            String value = raw.get(rawIndex);
            String remaining = value;
            while (!remaining.isEmpty() && lines.size() < maxLines) {
                String part = font.plainSubstrByWidth(remaining, maxWidth - 12);
                if (part.isEmpty()) part = remaining.substring(0, 1);
                lines.add(part);
                remaining = remaining.substring(part.length());
            }
            if (lines.size() >= maxLines) {
                truncated = !remaining.isEmpty() || rawIndex < raw.size() - 1;
                break;
            }
        }
        if (truncated) lines.set(lines.size() - 1, hasRecipe ? PlayerText.tr("… 右键查看完整配方") : PlayerText.tr("… 按住 Shift 查看详情"));
        int tooltipWidth = Math.min(maxWidth, lines.stream().mapToInt(font::width).max().orElse(60) + 12);
        int tooltipHeight = lines.size() * 10 + 10;
        int tooltipX = Math.clamp(mouseX + 12, x + 6, Math.max(x + 6, x + width - tooltipWidth - 6));
        int tooltipY = Math.clamp(mouseY + 12, y + 6, Math.max(y + 6, y + height - tooltipHeight - 6));
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 800);
        LdlibUiStyle.drawPanelBackground(graphics, tooltipX, tooltipY, tooltipWidth, tooltipHeight);
        for (int index = 0; index < lines.size(); index++) graphics.drawString(font, lines.get(index),
                tooltipX + 6, tooltipY + 5 + index * 10, index == 0 ? TEXT : SECONDARY, false);
        graphics.pose().popPose();
    }

    private static boolean isRepresentative(Material material) {
        return material.constraint().contains("复杂材料代表:")
                || material.constraint().contains("复合谓词代表:")
                || material.constraint().contains("无固定产出代表:");
    }

    private static boolean hasDisplayRepresentative(Material material) {
        if (material == null || material.kind() != Kind.UNKNOWN) return false;
        Material representative = RecipeDependencyModel.displayRepresentative(material);
        return representative != null && representative.kind() != Kind.UNKNOWN;
    }

    private static boolean isInferredOutput(Material material) {
        return material.constraint().contains("无固定产出代表:");
    }

    private Positioned hit(double mouseX, double mouseY) {
        if (!contains(mouseX, mouseY) || mouseY < y + 30) return null;
        if (lowDetailOverview()) {
            double localX = mouseX - x;
            double localY = mouseY - y;
            for (int index = visiblePositioned.size() - 1; index >= 0; index--) {
                Positioned node = visiblePositioned.get(index);
                double centerX = panX + node.centerX() * zoom;
                double centerY = panY + (node.y() + NODE_HEIGHT / 2.0) * zoom;
                int radius = overviewIconsVisible() ? 8 : 4;
                if (Math.abs(localX - centerX) <= radius && Math.abs(localY - centerY) <= radius) return node;
            }
            return null;
        }
        double localX = (mouseX - x - panX) / zoom;
        double localY = (mouseY - y - panY) / zoom;
        List<Positioned> candidates = width <= 0 || height <= 0 ? positioned : visiblePositioned;
        for (int index = candidates.size() - 1; index >= 0; index--) {
            Positioned node = candidates.get(index);
            if (localX >= node.x() && localX < node.x() + NODE_WIDTH && localY >= node.y() && localY < node.y() + NODE_HEIGHT) return node;
        }
        return null;
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button, Consumer<String> openRecipe,
                                Consumer<Material> openJeiUses) {
        if (!contains(mouseX, mouseY)) return false;
        if (button == 0 && isInsideConnectionControl(mouseX, mouseY)) {
            selectConnectionMode(RecipeGraphView.modeAt(x, y, mouseX, mouseY));
            return true;
        }
        if (isInsideMiniMap(mouseX, mouseY)) {
            if (button == 0) {
                if (miniMapCollapsed || mouseY < miniMapY() + 17) {
                    miniMapCollapsed = !miniMapCollapsed;
                    miniMapDragging = false;
                } else {
                    miniMapDragging = true;
                    focusMiniMap(mouseX, mouseY);
                }
            }
            return true;
        }
        Positioned selected = hit(mouseX, mouseY);
        if (selected != null && Screen.hasControlDown()) {
            if (button == 0) {
                String materialId = copyMaterialId(selected.node().material());
                Minecraft.getInstance().keyboardHandler.setClipboard(materialId);
                message =PlayerText.tr("已复制材料 ID：%s", materialId);
                return true;
            }
            if (button == 1 && selected.node().recipe() != null) {
                String recipeId = selected.node().recipe().id();
                Minecraft.getInstance().keyboardHandler.setClipboard(recipeId);
                message =PlayerText.tr("已复制配方 ID：%s", recipeId);
                return true;
            }
        }
        if (selected != null && button == 0 && Screen.hasAltDown()) {
            Material material = RecipeDependencyModel.displayRepresentative(selected.node().material());
            if (material.kind() == Kind.ITEM || material.kind() == Kind.FLUID) openJeiUses.accept(material);
            else message =PlayerText.tr("此节点不是可在 JEI 中查询的物品或流体。");
            return true;
        }
        if (selected != null && button == 0 && lowDetailOverview()) {
            zoom = Math.max(zoom, 0.8);
            panX = width / 2.0 - selected.centerX() * zoom;
            panY = height / 2.0 - (selected.y() + NODE_HEIGHT / 2.0) * zoom;
            fitPending = false;
            return true;
        }
        if (selected != null && button == 1 && selected.node().recipe() != null) {
            openRecipe.accept(selected.node().recipe().id());
            return true;
        }
        if (selected != null && button == 0) {
            Node node = selected.node();
            double localX = (mouseX - x - panX) / zoom - selected.x();
            double localY = (mouseY - y - panY) / zoom - selected.y();
            if (node.producerIds().size() > 1 && RecipeGraphView.producerBounds(0, 0).contains(localX, localY)) {
                int next = (node.selectedProducer() + 1) % node.producerIds().size();
                producerChoices.put(node.material().key(), node.producerIds().get(next));
                searchIndexDirty = true;
                if (allRootsMode) rebuildForest();
                else rebuildTree();
            } else if (connectionMode == ConnectionMode.FOCUS
                    && !(RecipeGraphView.collapseBounds(0, 0).contains(localX, localY) && !node.children().isEmpty())) {
                pinnedFocusPath = node.path();
                message =PlayerText.tr("已固定焦点；点击空白处取消，节点右上角可折叠。");
            } else if (!node.children().isEmpty()) {
                if (!collapsed.remove(node.path())) collapsed.add(node.path());
                rebuildLayout();
            }
            return true;
        }
        if (button == 2 || button == 0 && selected == null) {
            if (button == 0) pinnedFocusPath = "";
            dragging = true;
            draggingButton = button;
        }
        return true;
    }

    private static String copyMaterialId(Material material) {
        if (!material.alternatives().isEmpty()) return copyMaterialId(material.alternatives().getFirst());
        if (material.id().isBlank()) return material.label();
        return (material.tag() ? "#" : "") + material.id();
    }

    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (miniMapDragging && button == 0) {
            focusMiniMap(mouseX, mouseY);
            return true;
        }
        if (!dragging || button != draggingButton) return false;
        panX = Math.clamp(panX + dragX, -1000000, 1000000);
        panY = Math.clamp(panY + dragY, -1000000, 1000000);
        return true;
    }

    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (miniMapDragging && button == 0) {
            miniMapDragging = false;
            return true;
        }
        if (!dragging || button != draggingButton) return false;
        dragging = false;
        return true;
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (!contains(mouseX, mouseY)) return false;
        if (!hasRoot() || delta == 0) return true;
        if (isInsideMiniMap(mouseX, mouseY)) {
            zoomAt(x + width / 2.0, y + height / 2.0, Math.pow(1.15, delta));
            return true;
        }
        zoomAt(mouseX, mouseY, Math.pow(1.15, delta));
        return true;
    }

    public void cycleConnectionMode() {
        selectConnectionMode((connectionMode.ordinal() + 1) % ConnectionMode.values().length);
    }

    private void selectConnectionMode(int index) {
        connectionMode = ConnectionMode.values()[Math.clamp(index, 0, ConnectionMode.values().length - 1)];
        message =PlayerText.tr("%s；L 切换，悬停或单击节点可查看相关依赖。", connectionModeText());
    }

    private String connectionModeText() {
        return switch (connectionMode) {
            case FOCUS -> PlayerText.tr("连线：聚焦");
            case SPINE -> PlayerText.tr("连线：主线");
            case ALL -> PlayerText.tr("连线：全部");
        };
    }

    private boolean isInsideConnectionControl(double mouseX, double mouseY) {
        return RecipeGraphView.modeAt(x, y, mouseX, mouseY) >= 0;
    }

    /**
     * Empty-canvas subtitle. Fullscreen draws the canvas only, so the root selector,
     * search field, and source tabs are not on screen. The corner hint "Esc exits full screen" stays.
     */
    static String emptySubtitle(boolean canvasOnly, boolean allRoots) {
        if (canvasOnly) {
            return allRoots
                    ? PlayerText.tr("按 Esc 退出全屏后，再调整搜索条件或切换配方来源。")
                    : PlayerText.tr("按 Esc 退出全屏后，再选择根配方或搜索目标物品。");
        }
        return allRoots
                ? PlayerText.tr("调整搜索条件，或切换配方来源。")
                : PlayerText.tr("从上方选择根配方，或搜索目标物品。");
    }

    /** Center each line. A line that already fits is drawn once, in the same place as a single clipped line. */
    private void drawCenteredLines(GuiGraphics graphics, Font font, String text, int x, int width,
                                   int textMaxWidth, int y) {
        List<String> lines = font.width(text) <= textMaxWidth
                ? List.of(text) : WorkshopWidgets.wrapped(font, text, textMaxWidth);
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            int lineWidth = font.width(line);
            String drawn = lineWidth <= textMaxWidth ? line : clipped(font, line, textMaxWidth);
            int drawnWidth = Math.min(textMaxWidth, lineWidth);
            graphics.drawString(font, drawn, x + (width - drawnWidth) / 2, y + i * 10, SECONDARY, false);
        }
    }

    /** Text width inside the mode tooltip. The panel keeps 12px of chrome on each side. */
    static int connectionTooltipTextWidth(int canvasWidth) {
        return Math.max(1, canvasWidth - 24);
    }

    private void drawConnectionTooltip(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        int index = RecipeGraphView.modeAt(x, y, mouseX, mouseY);
        String text = switch (index) {
            case 0 -> PlayerText.tr("聚焦：仅显示当前节点的相邻依赖");
            case 1 -> PlayerText.tr("主线：显示主要分支，悬停查看共享依赖");
            default -> showAllConnectionsAtCurrentZoom()
                    ? PlayerText.tr("全部：显示所有连接；大型配方树放大后查看更清晰")
                    : PlayerText.tr("全部：远景自动简化为主线；放大到 52% 后显示全部连接，悬停可查看共享原料");
        };
        int textWidth = connectionTooltipTextWidth(width);
        List<String> lines = WorkshopWidgets.wrapped(font, text, textWidth);
        if (lines.isEmpty()) return;
        int tooltipWidth = Math.min(Math.max(1, width - 12), lines.stream().mapToInt(font::width).max().orElse(40) + 12);
        int tooltipHeight = lines.size() * 10 + 8;
        int tooltipX = Math.min(x + 6, Math.max(x + 4, x + width - tooltipWidth - 6));
        int tooltipY = y + 27;
        if (tooltipY + tooltipHeight > y + height - 4) {
            tooltipY = Math.max(y + 4, y + height - tooltipHeight - 4);
        }
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 800);
        LdlibUiStyle.drawPanelBackground(graphics, tooltipX, tooltipY, tooltipWidth, tooltipHeight);
        for (int line = 0; line < lines.size(); line++) {
            graphics.drawString(font, lines.get(line), tooltipX + 6, tooltipY + 4 + line * 10, line == 0 ? TEXT : SECONDARY, false);
        }
        graphics.pose().popPose();
    }

    private boolean contains(double mouseX, double mouseY) {
        return mouseX >= x + 3 && mouseX < x + width - 3 && mouseY >= y + 3 && mouseY < y + height - 3;
    }

    private static String clipped(Font font, String value, int maxWidth) {
        if (font.width(value) <= maxWidth) return value;
        return font.plainSubstrByWidth(value, Math.max(0, maxWidth - font.width("…"))) + "…";
    }
}
