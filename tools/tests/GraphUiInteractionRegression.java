package cn.howxu.kubejshandcopy;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** Exercises the real canvas control dispatch without starting a game or changing any recipes. */
public final class GraphUiInteractionRegression {
    private static int checks;
    private static void check(boolean value, String name) {
        if (!value) throw new AssertionError(name);
        checks++;
    }
    private static Field field(String name) throws Exception {
        Field field = AeRecipeGraphCanvas.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
    private static void set(AeRecipeGraphCanvas canvas, String name, Object value) throws Exception {
        field(name).set(canvas, value);
    }
    private static Object get(AeRecipeGraphCanvas canvas, String name) throws Exception {
        return field(name).get(canvas);
    }
    private static RecipeGraphView.Bounds map(AeRecipeGraphCanvas canvas) throws Exception {
        Method method = AeRecipeGraphCanvas.class.getDeclaredMethod("miniMapBounds");
        method.setAccessible(true);
        return (RecipeGraphView.Bounds)method.invoke(canvas);
    }
    private static void click(AeRecipeGraphCanvas canvas, double x, double y) {
        check(canvas.mouseClicked(x, y, 0, id -> { throw new AssertionError("control opened recipe"); },
                material -> { throw new AssertionError("control opened JEI"); }), "control must consume click");
    }
    public static void main(String[] args) throws Exception {
        AeRecipeGraphCanvas canvas = new AeRecipeGraphCanvas();
        check((double) get(canvas, "zoom") == 1.0, "default graph zoom is 1");
        ((List<Object>) get(canvas, "positioned")).addAll(java.util.Collections.nCopies(800, null));
        Method lowDetail = AeRecipeGraphCanvas.class.getDeclaredMethod("lowDetailOverview");
        lowDetail.setAccessible(true);
        check(!(boolean) lowDetail.invoke(canvas), "default zoom draws full titled cards");
        ((List<Object>) get(canvas, "positioned")).clear();
        set(canvas, "x", 20); set(canvas, "y", 30); set(canvas, "width", 640); set(canvas, "height", 360);
        set(canvas, "graphWidth", 12000d); set(canvas, "graphHeight", 10000d);
        set(canvas, "allRootsMode", true);
        ((List<Object>)get(canvas, "overviewRoots")).addAll(java.util.Collections.nCopies(16, null));
        for (int index = 0; index < 3; index++) {
            var bounds = RecipeGraphView.modeBounds(20, 30, index);
            click(canvas, bounds.x() + bounds.width() / 2., bounds.y() + bounds.height() / 2.);
            check(get(canvas, "connectionMode").toString().equals(new String[]{"FOCUS", "SPINE", "ALL"}[index]),
                    "visible mode button must select corresponding mode");
        }
        canvas.cycleConnectionMode();
        check(get(canvas, "connectionMode").toString().equals("FOCUS"), "keyboard cycling remains available");
        var expanded = map(canvas);
        double panX = (double)get(canvas, "panX"), panY = (double)get(canvas, "panY");
        click(canvas, expanded.x() + 20, expanded.y() + 8);
        var collapsed = map(canvas);
        check((boolean)get(canvas, "miniMapCollapsed") && collapsed.height() == 18, "title click collapses map");
        check(!(boolean)get(canvas, "miniMapDragging"), "collapse must not start map drag");
        check((double)get(canvas, "panX") == panX && (double)get(canvas, "panY") == panY,
                "collapsing map must not jump graph viewport");
        check(!canvas.mouseDragged(collapsed.x() + 30, collapsed.y() + 8, 0, 10, 0), "collapsed map must not drag viewport");
        click(canvas, collapsed.x() + 20, collapsed.y() + 8);
        check(!(boolean)get(canvas, "miniMapCollapsed") && map(canvas).equals(expanded), "title click restores map in same anchor");
        click(canvas, expanded.x() + expanded.width() / 2., expanded.y() + 17 + (expanded.height() - 22) / 2.);
        check((boolean)get(canvas, "miniMapDragging"), "map body starts viewport drag");
        check(Math.abs((double)get(canvas, "panX") - (320 - 6000)) < .001,
                "adaptive map horizontal hit geometry matches its rendered content");
        check(Math.abs((double)get(canvas, "panY") - (180 - 5000)) < .001,
                "adaptive map vertical hit geometry matches its rendered content");
        check(canvas.mouseReleased(0, 0, 0) && !(boolean)get(canvas, "miniMapDragging"), "release stops map drag");
        check(!canvas.mouseClicked(0, 0, 0, id -> {}, material -> {}), "outside click must not select a control");
        var material = new RecipeDependencyModel.Material(RecipeDependencyModel.Kind.ITEM, "test:icon", false, 1, 1);
        var iconNode = new RecipeDependencyModel.Node("icon", material, null, 0,
                RecipeDependencyModel.State.RAW, List.of(), -1, List.of());
        Class<?> placedClass = java.util.Arrays.stream(AeRecipeGraphCanvas.class.getDeclaredClasses())
                .filter(type -> type.getSimpleName().equals("Positioned")).findFirst().orElseThrow();
        var placedConstructor = placedClass.getDeclaredConstructor(RecipeDependencyModel.Node.class, double.class, double.class, List.class);
        placedConstructor.setAccessible(true);
        Object placedIcon = placedConstructor.newInstance(iconNode, 200d, 200d, List.of());
        var visible = (List<Object>)get(canvas, "visiblePositioned");
        visible.add(placedIcon);
        set(canvas, "panX", 0d); set(canvas, "panY", 0d); set(canvas, "zoom", .2d);
        Method hit = AeRecipeGraphCanvas.class.getDeclaredMethod("hit", double.class, double.class);
        hit.setAccessible(true);
        double centerX = 20 + (200 + RecipeGraphView.CARD_WIDTH / 2.) * .2;
        double centerY = 30 + (200 + RecipeGraphView.CARD_HEIGHT / 2.) * .2;
        check(hit.invoke(canvas, centerX + 7, centerY) == placedIcon, "far-view icon edge remains clickable");
        check(hit.invoke(canvas, centerX + 9, centerY) == null, "icon click does not leak outside visible bounds");
        visible.addAll(java.util.Collections.nCopies(96, placedIcon));
        check(hit.invoke(canvas, centerX + 7, centerY) == null, "dense view keeps the lightweight marker hit area");
        check(hit.invoke(canvas, centerX + 3, centerY) == placedIcon, "dense view marker remains selectable");
        set(canvas, "panY", 20 - (200 + RecipeGraphView.CARD_HEIGHT / 2.) * .2);
        check(hit.invoke(canvas, centerX, 30 + 20d) == null, "nodes behind the control strip must not intercept clicks");
        set(canvas, "rootPosition", placedIcon);
        for (int viewHeight : new int[]{130, 360, 720}) {
            set(canvas, "height", viewHeight);
            canvas.fit();
            double firstIconTop = (double)get(canvas, "panY") + RecipeGraphView.CARD_HEIGHT / 2. * (double)get(canvas, "zoom") - 8;
            check(firstIconTop >= 28, "fitted root icon must clear the canvas control strip");
        }
        List<RecipeDependencyModel.Node> roots = new ArrayList<>();
        for (int index = 0; index < 2200; index++) {
            var rootMaterial = new RecipeDependencyModel.Material(RecipeDependencyModel.Kind.ITEM, "test:item_" + index, false, 1, 1);
            roots.add(new RecipeDependencyModel.Node("root-" + index, rootMaterial, null, 0,
                    RecipeDependencyModel.State.RAW, List.of(), -1, List.of()));
        }
        var layout = RecipeGraphLayout.build(roots, java.util.Set.of(), RecipeGraphView.CARD_WIDTH,
                RecipeGraphView.CARD_HEIGHT, 100, 18, 56, true);
        check(layout.vertices().size() == 2200, "new card dimensions preserve all unique nodes");
        for (int a = 0; a < layout.vertices().size(); a++) for (int b = a + 1; b < layout.vertices().size(); b++) {
            var first = layout.vertices().get(a); var second = layout.vertices().get(b);
            if (Math.abs(first.x() - second.x()) < RecipeGraphView.CARD_WIDTH
                    && Math.abs(first.y() - second.y()) < RecipeGraphView.CARD_HEIGHT) throw new AssertionError("enlarged cards overlap");
        }
        checks++;
        System.out.println("GRAPH_UI_INTERACTION_PASS " + checks + " checks");
    }
}
