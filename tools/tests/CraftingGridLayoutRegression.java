package cn.howxu.kubejshandcopy;

/** Checks supported editor widths against slots, recipe controls and footer geometry. */
public final class CraftingGridLayoutRegression {
    public static void main(String[] args) {
        int checks = 0;
        for (int width : new int[]{410, 450, 520, 640, 800, 1200}) {
            var layout = CraftingGridLayout.forWidth(width);
            if (layout.slotSize() < 36) throw new AssertionError("crafting slots remain too small");
            if (layout.outputX() + layout.slotSize() > width - 16) throw new AssertionError("output outside editor");
            if (layout.inputX(8) + layout.slotSize() >= layout.arrowX() - 12) throw new AssertionError("arrow overlaps input");
            if (layout.arrowX() + 12 >= layout.outputX()) throw new AssertionError("arrow overlaps output");
            if (layout.outputY() < 108) throw new AssertionError("output overlaps old-recipe controls");
            if (layout.hintY() < layout.inputY(8) + layout.slotSize() + 12) throw new AssertionError("hint overlaps grid");
            if (layout.hintY() + 9 >= 370 - 54) throw new AssertionError("hint overlaps footer at minimum height");
            for (int index = 0; index < 9; index++) {
                int right = layout.inputX(index) + layout.slotSize(), bottom = layout.inputY(index) + layout.slotSize();
                if (right > width || bottom > layout.hintY()) throw new AssertionError("slot outside content area");
                for (int other = index + 1; other < 9; other++) {
                    if (layout.inputX(index) < layout.inputX(other) + layout.slotSize() && right > layout.inputX(other)
                            && layout.inputY(index) < layout.inputY(other) + layout.slotSize() && bottom > layout.inputY(other)) {
                        throw new AssertionError("crafting hit areas overlap");
                    }
                }
            }
            checks++;
        }
        System.out.println("CRAFTING_GRID_LAYOUT_PASS " + checks + " editor widths, 54 slots");
    }
}
