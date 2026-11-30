package cn.howxu.kubejshandcopy;

import java.util.List;
import java.util.Map;
import java.util.ArrayList;

public final class RecipeGraphRoutingRegression {
    private static RecipeGraphLayout.Vertex vertex(String key, double x, double y) {
        return new RecipeGraphLayout.Vertex(key, null, x, y, List.of(), List.of());
    }
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
    public static void main(String[] args) {
        var a = vertex("a", 0, 0);
        var b = vertex("b", 0, 150);
        var obstacle = vertex("obstacle", 0, 75);
        var graph = new RecipeGraphLayout.Layout(List.of(a, b, obstacle), Map.of(), 100, 200);
        var router = new RecipeGraphRouting.Router(graph, 80, 40);
        var route = router.route("a", "b");
        check(route.size() >= 4, "must find a detour");
        for (int i = 1; i < route.size(); i++) {
            var p = route.get(i - 1); var q = route.get(i);
            check(p.x() == q.x() || p.y() == q.y(), "must be orthogonal");
            check(!(Math.max(p.x(), q.x()) > 0 && Math.min(p.x(), q.x()) < 80
                    && Math.max(p.y(), q.y()) > 75 && Math.min(p.y(), q.y()) < 115), "must avoid obstacle");
        }
        check(router.route("missing", "b").isEmpty(), "missing endpoint");
        var many = new ArrayList<RecipeGraphLayout.Vertex>();
        for (int row = 0; row < 40; row++) for (int column = 0; column < 50; column++) {
            many.add(vertex(row + ":" + column, column * 120, row * 80));
        }
        long started = System.nanoTime();
        var large = new RecipeGraphRouting.Router(new RecipeGraphLayout.Layout(many, Map.of(), 6000, 3200), 80, 40);
        int failed = 0;
        for (int i = 0; i < 60; i++) {
            String source = (i % 15) + ":" + (i % 25);
            String dest = (20 + i % 20) + ":" + (25 + i % 25);
            if (large.route(source, dest).isEmpty()) failed++;
        }
        long elapsedMs = (System.nanoTime() - started) / 1_000_000;
        System.out.println("2000 nodes, 60 long routes, failures=" + failed + ", elapsed_ms=" + elapsedMs);
        check(failed == 0, "long routes must remain visible");
    }
}
