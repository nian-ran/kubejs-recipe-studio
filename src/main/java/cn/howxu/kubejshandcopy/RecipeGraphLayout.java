package cn.howxu.kubejshandcopy;

import java.util.*;
import static cn.howxu.kubejshandcopy.RecipeDependencyModel.*;

/** Shared dependency graph. Quantities belong to demands, not to visual copies of a recipe. */
final class RecipeGraphLayout {
    record Demand(String parent, Material material) { }
    record Vertex(String key, Node node, double x, double y, List<String> children, List<Demand> demands) { }
    record Layout(List<Vertex> vertices, Map<String, String> aliases, double width, double height) { }
    private static final class Entry {
        final String key;
        Node node;
        final Set<String> children = new LinkedHashSet<>();
        final Set<String> parents = new LinkedHashSet<>();
        final Map<String, Demand> demands = new LinkedHashMap<>();
        Entry(String key, Node node) { this.key = key; this.node = node; }
    }

    static String key(Node node) {
        // Recipe IDs distinguish alternative production routes; material keys include tags/components.
        return (node.recipe() == null ? "material" : "recipe:" + node.recipe().id())
                + "\n" + node.material().key() + "\nchance:" + node.material().chance();
    }

    static Layout build(List<Node> roots, Set<String> collapsed, int nodeWidth, int nodeHeight,
                        int levelStep, int gap, int componentGap, boolean overview) {
        Map<String, Entry> entries = new LinkedHashMap<>();
        Map<String, String> aliases = new HashMap<>();
        for (Node root : roots) entries.putIfAbsent(key(root), new Entry(key(root), root));
        ArrayDeque<Node> pending = new ArrayDeque<>(roots);
        Set<String> visitedPaths = new HashSet<>();
        while (!pending.isEmpty()) {
            Node node = pending.removeFirst();
            if (!visitedPaths.add(node.path())) continue;
            String key = key(node);
            Entry entry = entries.computeIfAbsent(key, ignored -> new Entry(key, node));
            if (entry.node.children().isEmpty() && !node.children().isEmpty()) entry.node = node;
            aliases.put(node.path(), key);
            if (collapsed.contains(entry.node.path())) continue;
            for (Node child : node.children()) {
                String childKey = key(child);
                Entry dependency = entries.computeIfAbsent(childKey, ignored -> new Entry(childKey, child));
                if (!key.equals(childKey)) {
                    entry.children.add(childKey);
                    dependency.parents.add(key);
                    // Repeated copies of the same parent dependency are one demand, not additional work.
                    String demandKey = key + "\n" + child.material().key();
                    Material demand = overview ? child.material().withAmount(child.material().amount()
                            / Math.max(1, node.batches())) : child.material();
                    Demand previous = dependency.demands.get(demandKey);
                    if (previous == null || previous.material().amount() < demand.amount()) {
                        dependency.demands.put(demandKey, new Demand(key, demand));
                    }
                }
                pending.addLast(child);
            }
        }

        List<List<Entry>> components = new ArrayList<>();
        Set<String> assigned = new HashSet<>();
        for (Entry first : entries.values()) {
            if (!assigned.add(first.key)) continue;
            List<Entry> component = new ArrayList<>();
            ArrayDeque<Entry> queue = new ArrayDeque<>();
            queue.add(first);
            while (!queue.isEmpty()) {
                Entry entry = queue.removeFirst();
                component.add(entry);
                for (String child : entry.children) if (assigned.add(child)) queue.add(entries.get(child));
                for (String parent : entry.parents) if (assigned.add(parent)) queue.add(entries.get(parent));
            }
            components.add(component);
        }

        List<Map<String, double[]>> positions = new ArrayList<>();
        List<double[]> sizes = new ArrayList<>();
        for (List<Entry> component : components) {
            Map<String, Integer> rank = new HashMap<>();
            Map<String, Integer> remaining = new HashMap<>();
            ArrayDeque<Entry> queue = new ArrayDeque<>();
            for (Entry entry : component) {
                rank.put(entry.key, 0);
                remaining.put(entry.key, entry.parents.size());
                if (entry.parents.isEmpty()) queue.add(entry);
            }
            // Kahn ordering keeps every acyclic dependency below all of its consumers.
            while (!queue.isEmpty()) {
                Entry parent = queue.removeFirst();
                for (String childKey : parent.children) {
                    rank.merge(childKey, rank.get(parent.key) + 1, Math::max);
                    if (remaining.merge(childKey, -1, Integer::sum) == 0) queue.add(entries.get(childKey));
                }
            }
            // Cyclic recipes remain finite and visible; they never trigger recursive layout.
            Set<String> cyclicPlaced = new HashSet<>();
            for (Entry seed : component) {
                if (remaining.get(seed.key) == 0 || !cyclicPlaced.add(seed.key)) continue;
                queue.add(seed);
                while (!queue.isEmpty()) {
                    Entry parent = queue.removeFirst();
                    for (String child : parent.children) {
                        if (remaining.get(child) > 0 && cyclicPlaced.add(child)) {
                            rank.put(child, rank.get(parent.key) + 1);
                            queue.add(entries.get(child));
                        }
                    }
                }
            }
            Map<Integer, List<Entry>> layers = new TreeMap<>();
            for (Entry entry : component) layers.computeIfAbsent(rank.get(entry.key), ignored -> new ArrayList<>()).add(entry);
            int maxColumns = Math.max(3, (int)Math.ceil(Math.sqrt(component.size() * levelStep * 1.6 / (nodeWidth + gap))));
            int columns = Math.min(maxColumns, layers.values().stream().mapToInt(List::size).max().orElse(1));
            reorderLayers(new ArrayList<>(layers.values()), columns);
            double componentWidth = columns * (nodeWidth + gap) - gap;
            double cursorY = 0;
            Map<String, double[]> local = new LinkedHashMap<>();
            for (List<Entry> layer : layers.values()) {
                for (int index = 0; index < layer.size(); index++) {
                    int rowStart = index / columns * columns;
                    int rowCount = Math.min(columns, layer.size() - rowStart);
                    double inset = (componentWidth - (rowCount * (nodeWidth + gap) - gap)) / 2;
                    local.put(layer.get(index).key, new double[]{inset + index % columns * (nodeWidth + gap),
                            cursorY + index / columns * levelStep});
                }
                cursorY += ((layer.size() + columns - 1) / columns) * levelStep;
            }
            positions.add(local);
            sizes.add(new double[]{componentWidth, Math.max(nodeHeight, cursorY - levelStep + nodeHeight)});
        }
        int columns = Math.max(1, (int)Math.ceil(Math.sqrt(components.size())));
        int rows = (components.size() + columns - 1) / columns;
        double[] widths = new double[columns];
        double[] heights = new double[rows];
        for (int i = 0; i < components.size(); i++) {
            widths[i % columns] = Math.max(widths[i % columns], sizes.get(i)[0]);
            heights[i / columns] = Math.max(heights[i / columns], sizes.get(i)[1]);
        }
        double[] xs = new double[columns];
        double[] ys = new double[rows];
        for (int i = 1; i < columns; i++) xs[i] = xs[i - 1] + widths[i - 1] + componentGap;
        for (int i = 1; i < rows; i++) ys[i] = ys[i - 1] + heights[i - 1] + componentGap;
        List<Vertex> vertices = new ArrayList<>();
        for (int i = 0; i < components.size(); i++) {
            double offsetX = xs[i % columns] + (widths[i % columns] - sizes.get(i)[0]) / 2;
            for (Entry entry : components.get(i)) {
                double[] xy = positions.get(i).get(entry.key);
                vertices.add(new Vertex(entry.key, entry.node, xy[0] + offsetX, xy[1] + ys[i / columns],
                        List.copyOf(entry.children), List.copyOf(entry.demands.values())));
            }
        }
        return new Layout(List.copyOf(vertices), Map.copyOf(aliases),
                columns == 0 ? 0 : xs[columns - 1] + widths[columns - 1],
                rows == 0 ? 0 : ys[rows - 1] + heights[rows - 1]);
    }

    private static void reorderLayers(List<List<Entry>> layers, int columns) {
        Map<String, Double> centers = new HashMap<>();
        for (List<Entry> layer : layers) updateCenters(layer, columns, centers);
        for (int pass = 0; pass < 6; pass++) {
            boolean forward = pass % 2 == 0;
            for (int n = 0; n < layers.size(); n++) {
                List<Entry> layer = layers.get(forward ? n : layers.size() - n - 1);
                Map<String, Double> target = new HashMap<>();
                for (Entry entry : layer) {
                    Set<String> neighbors = forward ? entry.parents : entry.children;
                    target.put(entry.key, neighbors.stream().filter(centers::containsKey)
                            .mapToDouble(centers::get).average().orElse(centers.get(entry.key)));
                }
                layer.sort(Comparator.comparingDouble(entry -> target.get(entry.key)));
                updateCenters(layer, columns, centers);
            }
        }
    }

    private static void updateCenters(List<Entry> layer, int columns, Map<String, Double> centers) {
        for (int i = 0; i < layer.size(); i++) {
            int rowCount = Math.min(columns, layer.size() - i / columns * columns);
            centers.put(layer.get(i).key, (columns - rowCount) / 2.0 + i % columns + 0.5);
        }
    }
}
