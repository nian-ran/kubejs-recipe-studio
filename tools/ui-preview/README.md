# Graph UI preview

Run `./tools/ui-preview/run.ps1` with JDK 21, or pass `-JavaBin` to its `bin` directory.
The preview uses the AE2 resources extracted into `build/tmp/ae2-ui-assets/assets/ae2`.

This compiles the production `RecipeGraphView.java` against a software drawing target.
It writes `build/reports/ui/graph-cards.png` and checks the occupied rectangles of card
labels, icons, dividers, collapse controls, alternative-recipe controls and adaptive maps.
Long translated names, large quantities, many outputs and all node states are included.
The stubs stay in a separate build directory and are never packaged in the mod.

The image uses placeholder item icons and software-rendered fonts. It verifies layout;
it does not replace checking Minecraft's font, item rendering, texture layering and input
dispatch in the running game. `tools/tests/GraphUiInteractionRegression.java` separately
exercises the real canvas's mode selection, navigation collapse/drag handling and the
layout of 2,200 enlarged cards.
