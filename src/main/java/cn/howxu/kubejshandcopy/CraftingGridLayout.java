package cn.howxu.kubejshandcopy;

/** Shared geometry for vanilla crafting slots, their hit areas and the output. */
record CraftingGridLayout(int slotSize, int step, int extent, int outputX, int centerY, int arrowX, int hintY) {
    static CraftingGridLayout forWidth(int width) {
        int size = Math.clamp((width - 112) / 7, 32, 48);
        size -= size % 2;
        int step = size + 6;
        int extent = size * 3 + 12;
        int outputX = width - 36 - size;
        int centerY = 100 + extent / 2;
        int arrowX = (24 + extent / 2 + outputX + size / 2) / 2;
        return new CraftingGridLayout(size, step, extent, outputX, centerY, arrowX, 100 + extent + 24);
    }

    int inputX(int index) { return 24 + index % 3 * step; }
    int inputY(int index) { return 100 + index / 3 * step; }
    int outputY() { return centerY - slotSize / 2; }
}
