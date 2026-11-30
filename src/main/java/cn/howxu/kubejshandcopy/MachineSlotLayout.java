package cn.howxu.kubejshandcopy;

/** Modern Industrialization geometry, shared by rendering and mouse hit testing. */
record MachineSlotLayout(int width, int size, int step, int groupWidth, int gridY, int fieldsY, int hintY) {
    static MachineSlotLayout forWidth(int width) {
        // The recipe form is split from the staging panel, so its width changes
        // with the screen and the user's stage divider. Size slots from the
        // actual form width while reserving room for both item/fluid groups.
        int preferredSize = Math.clamp((width - 90) / 10, 32, 40);
        // The two five-column item/fluid groups need 10 * size + 76 pixels
        // including their outer margins. Reduce slots only when the editor
        // panel is too narrow, so the left and right groups never overlap.
        int maxFittingSize = Math.max(20, (width - 76) / 10);
        int size = Math.min(preferredSize, maxFittingSize);
        size -= size % 2;
        int step = size + 4;
        int groupWidth = 5 * size + 22;
        int gridY = 132;
        int fieldsY = gridY + 3 * size + 8 + 18;
        return new MachineSlotLayout(width, size, step, groupWidth, gridY, fieldsY, fieldsY + 118);
    }
    int x(boolean output, int index) {
        int start = output ? width - 16 - groupWidth : 16;
        return start + (index < 9 ? index % 3 * step : 3 * size + 18 + (index - 9) % 2 * step);
    }
    int y(int index) { return gridY + (index < 9 ? index / 3 : (index - 9) / 2) * step; }
    int itemWidth() { return 3 * size + 8; }
    int fluidWidth() { return 2 * size + 4; }
    int minimumHeight() { return hintY + 82; }
}
