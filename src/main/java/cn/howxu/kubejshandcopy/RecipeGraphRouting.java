package cn.howxu.kubejshandcopy;

import java.util.*;

/** Keeps the overview legible while retaining every shared dependency for focused inspection. */
final class RecipeGraphRouting {
    record Point(double x, double y) { }
    record Edge(String parent, String child) { }

    /** Indexed orthogonal router. Failed bounded searches return no edge rather than cutting through a card. */
    static final class Router {
        private static final double CLEARANCE = 4;
        private static final int SEARCH_LIMIT = 1200;
        private final Map<String, RecipeGraphLayout.Vertex> vertices = new HashMap<>();
        private final Map<Long, List<RecipeGraphLayout.Vertex>> buckets = new HashMap<>();
        private final double[] xs, ys;
        private final int width, height, bucketWidth, bucketHeight;

        Router(RecipeGraphLayout.Layout graph, int width, int height) {
            this.width = width;
            this.height = height;
            bucketWidth = Math.max(16, width + 8);
            bucketHeight = Math.max(16, height + 8);
            TreeSet<Double> xTracks = new TreeSet<>(), yTracks = new TreeSet<>();
            for (var v : graph.vertices()) {
                vertices.put(v.key(), v);
                xTracks.add(v.x() - CLEARANCE); xTracks.add(v.x() + width + CLEARANCE);
                xTracks.add(v.x() + width / 2.0);
                yTracks.add(v.y() - CLEARANCE); yTracks.add(v.y() + height + CLEARANCE);
                yTracks.add(v.y() + height / 2.0);
                int minX = bx(v.x() - CLEARANCE), maxX = bx(v.x() + width + CLEARANCE);
                int minY = by(v.y() - CLEARANCE), maxY = by(v.y() + height + CLEARANCE);
                for (int x = minX; x <= maxX; x++) for (int y = minY; y <= maxY; y++) {
                    buckets.computeIfAbsent(bucket(x, y), ignored -> new ArrayList<>()).add(v);
                }
            }
            xs = xTracks.stream().mapToDouble(Double::doubleValue).toArray();
            ys = yTracks.stream().mapToDouble(Double::doubleValue).toArray();
        }

        List<Point> route(String parentKey, String childKey) {
            var parent = vertices.get(parentKey); var child = vertices.get(childKey);
            if (parent == null || child == null) return List.of();
            boolean downward = child.y() >= parent.y() + height;
            boolean upward = parent.y() >= child.y() + height;
            Point from, to, start, end;
            if (downward || upward) {
                double p = parent.x() + width / 2.0, c = child.x() + width / 2.0;
                from = new Point(p, downward ? parent.y() + height : parent.y());
                to = new Point(c, downward ? child.y() : child.y() + height);
                start = new Point(p, from.y() + (downward ? CLEARANCE : -CLEARANCE));
                end = new Point(c, to.y() + (downward ? -CLEARANCE : CLEARANCE));
            } else {
                boolean right = child.x() > parent.x();
                double p = parent.y() + height / 2.0, c = child.y() + height / 2.0;
                from = new Point(right ? parent.x() + width : parent.x(), p);
                to = new Point(right ? child.x() : child.x() + width, c);
                start = new Point(from.x() + (right ? CLEARANCE : -CLEARANCE), p);
                end = new Point(to.x() + (right ? -CLEARANCE : CLEARANCE), c);
            }
            List<Point> path = search(start, end);
            if (path.isEmpty()) return List.of();
            ArrayList<Point> complete = new ArrayList<>();
            complete.add(from); complete.addAll(path); complete.add(to);
            return simplify(complete);
        }

        private record Search(long key, double cost, double estimate) { }

        private List<Point> search(Point start, Point end) {
            if ((start.x() == end.x() || start.y() == end.y()) && clear(start, end)) {
                return List.of(start, end);
            }
            Point firstCorner = new Point(start.x(), end.y());
            if (clear(start, firstCorner) && clear(firstCorner, end)) return List.of(start, firstCorner, end);
            Point secondCorner = new Point(end.x(), start.y());
            if (clear(start, secondCorner) && clear(secondCorner, end)) return List.of(start, secondCorner, end);
            int sx = Arrays.binarySearch(xs, start.x()), sy = Arrays.binarySearch(ys, start.y());
            int ex = Arrays.binarySearch(xs, end.x()), ey = Arrays.binarySearch(ys, end.y());
            if (sx < 0 || sy < 0 || ex < 0 || ey < 0) return List.of();
            long startKey = bucket(sx, sy), endKey = bucket(ex, ey);
            PriorityQueue<Search> open = new PriorityQueue<>(Comparator.comparingDouble(Search::estimate)
                    .thenComparingDouble(step -> step.estimate() - step.cost()));
            Map<Long, Double> costs = new HashMap<>(); Map<Long, Long> previous = new HashMap<>();
            costs.put(startKey, 0.0); open.add(new Search(startKey, 0, distance(start, end)));
            int visited = 0;
            while (!open.isEmpty() && visited++ < SEARCH_LIMIT) {
                Search current = open.remove();
                if (current.cost() > costs.getOrDefault(current.key(), Double.POSITIVE_INFINITY)) continue;
                if (current.key() == endKey) {
                    ArrayList<Point> path = new ArrayList<>();
                    for (long key = endKey;; key = previous.get(key)) {
                        path.add(new Point(xs[(int)(key >> 32)], ys[(int)key]));
                        if (key == startKey) break;
                    }
                    Collections.reverse(path); return path;
                }
                int x = (int)(current.key() >> 32), y = (int)current.key();
                Point here = new Point(xs[x], ys[y]);
                int[][] directions = {{1,0},{-1,0},{0,1},{0,-1}};
                for (int[] direction : directions) {
                    int nx = x + direction[0], ny = y + direction[1];
                    if (nx < 0 || ny < 0 || nx >= xs.length || ny >= ys.length) continue;
                    Point next = new Point(xs[nx], ys[ny]);
                    if (!clear(here, next)) continue;
                    double cost = current.cost() + distance(here, next);
                    long key = bucket(nx, ny);
                    if (cost >= costs.getOrDefault(key, Double.POSITIVE_INFINITY)) continue;
                    costs.put(key, cost); previous.put(key, current.key());
                    open.add(new Search(key, cost, cost + distance(next, end)));
                }
            }
            return List.of();
        }

        private boolean clear(Point a, Point b) {
            double left = Math.min(a.x(), b.x()), right = Math.max(a.x(), b.x());
            double top = Math.min(a.y(), b.y()), bottom = Math.max(a.y(), b.y());
            for (int x = bx(left); x <= bx(right); x++) for (int y = by(top); y <= by(bottom); y++) {
                for (var v : buckets.getOrDefault(bucket(x, y), List.of())) {
                    if (right > v.x() - 2 && left < v.x() + width + 2
                            && bottom > v.y() - 2 && top < v.y() + height + 2) return false;
                }
            }
            return true;
        }

        private int bx(double x) { return (int)Math.floor(x / bucketWidth); }
        private int by(double y) { return (int)Math.floor(y / bucketHeight); }
        private static long bucket(int x, int y) { return ((long)x << 32) | (y & 0xffffffffL); }
        private static double distance(Point a, Point b) { return Math.abs(a.x() - b.x()) + Math.abs(a.y() - b.y()); }
        private static List<Point> simplify(List<Point> points) {
            ArrayList<Point> result = new ArrayList<>();
            for (Point p : points) {
                if (!result.isEmpty() && p.equals(result.getLast())) continue;
                while (result.size() >= 2) {
                    Point a = result.get(result.size() - 2), b = result.getLast();
                    if ((a.x() == b.x() && b.x() == p.x()) || (a.y() == b.y() && b.y() == p.y())) result.removeLast();
                    else break;
                }
                result.add(p);
            }
            return List.copyOf(result);
        }
    }

    static Set<Edge> primaryEdges(RecipeGraphLayout.Layout graph, int width, int height) {
        Map<String, String> parents = primaryParents(graph, width, height);
        Set<Edge> result = new HashSet<>();
        parents.forEach((child, parent) -> result.add(new Edge(parent, child)));
        Map<String, RecipeGraphLayout.Vertex> nodes = new HashMap<>();
        for (var node : graph.vertices()) nodes.put(node.key(), node);
        for (var parent : graph.vertices()) {
            if (parent.children().stream().anyMatch(child -> result.contains(new Edge(parent.key(), child)))) continue;
            // Every non-cyclic consumer keeps a visible branch; extra shared connections appear on focus.
            RecipeGraphLayout.Vertex nearest = null;
            double shortest = Double.POSITIVE_INFINITY;
            for (String key : parent.children()) {
                var child = nodes.get(key);
                if (child == null || child.y() < parent.y() + height) continue;
                double distance = Math.abs(parent.x() - child.x()) + (child.y() - parent.y()) * 0.75;
                if (distance < shortest) { shortest = distance; nearest = child; }
            }
            if (nearest != null) result.add(new Edge(parent.key(), nearest.key()));
        }
        return Set.copyOf(result);
    }

    static Map<String, String> primaryParents(RecipeGraphLayout.Layout graph, int width, int height) {
        Map<String, RecipeGraphLayout.Vertex> byKey = new HashMap<>();
        Map<String, String> parents = new HashMap<>();
        Map<String, Double> distances = new HashMap<>();
        for (var vertex : graph.vertices()) byKey.put(vertex.key(), vertex);
        for (var parent : graph.vertices()) for (String key : parent.children()) {
            var child = byKey.get(key);
            if (child == null || child.y() < parent.y() + height) continue;
            double distance = Math.abs(parent.x() - child.x()) + (child.y() - parent.y()) * 0.75;
            if (distance < distances.getOrDefault(key, Double.POSITIVE_INFINITY)) {
                distances.put(key, distance);
                parents.put(key, parent.key());
            }
        }
        return Map.copyOf(parents);
    }

    static List<Point> route(double parentX, double parentY, double childX, double childY, int width, int height) {
        double x1 = parentX + width / 2.0, x2 = childX + width / 2.0;
        if (childY >= parentY + height) {
            double y1 = parentY + height;
            double stub = Math.min(8, (childY - y1) / 3);
            return List.of(new Point(x1,y1),new Point(x1,y1+stub),new Point(x2,childY-stub),new Point(x2,childY));
        }
        if (parentY >= childY + height) {
            double y2 = childY + height;
            double stub = Math.min(8, (parentY-y2)/3);
            return List.of(new Point(x1,parentY),new Point(x1,parentY-stub),new Point(x2,y2+stub),new Point(x2,y2));
        }
        boolean right = childX > parentX;
        double start = right ? parentX+width : parentX;
        double end = right ? childX : childX+width;
        return List.of(new Point(start,parentY+height/2.0),new Point(end,childY+height/2.0));
    }
}
