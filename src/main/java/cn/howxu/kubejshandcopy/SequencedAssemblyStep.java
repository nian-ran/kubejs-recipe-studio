package cn.howxu.kubejshandcopy;

import net.minecraft.network.chat.Component;

public final class SequencedAssemblyStep {
    public enum Operation {
        PRESSING("screen.kubejs_hand_copy.assembly.pressing", false, false),
        DEPLOYING("screen.kubejs_hand_copy.assembly.deploying", true, false),
        FILLING("screen.kubejs_hand_copy.assembly.filling", true, true),
        CUTTING("screen.kubejs_hand_copy.assembly.cutting", false, false);

        private final String label;
        private final boolean ingredientRequired;
        private final boolean fluidRequired;

        Operation(String label, boolean ingredientRequired, boolean fluidRequired) {
            this.label = label;
            this.ingredientRequired = ingredientRequired;
            this.fluidRequired = fluidRequired;
        }

        public String label() {
            return Component.translatable(label).getString();
        }

        public boolean ingredientRequired() {
            return ingredientRequired;
        }

        public boolean fluidRequired() {
            return fluidRequired;
        }

        public Operation next(int direction) {
            Operation[] values = values();
            return values[Math.floorMod(ordinal() + direction, values.length)];
        }
    }

    private Operation operation = Operation.PRESSING;
    private HoveredIngredient ingredient;

    public Operation operation() {
        return operation;
    }

    public void operation(Operation operation) {
        this.operation = operation;
        ingredient = null;
    }

    public HoveredIngredient ingredient() {
        return ingredient;
    }

    public void ingredient(HoveredIngredient ingredient) {
        this.ingredient = ingredient;
    }
}
