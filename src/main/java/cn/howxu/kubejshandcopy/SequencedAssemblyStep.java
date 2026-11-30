package cn.howxu.kubejshandcopy;

public final class SequencedAssemblyStep {
    public enum Operation {
        PRESSING("压制", false, false),
        DEPLOYING("部署", true, false),
        FILLING("注液", true, true),
        CUTTING("切割", false, false);

        private final String label;
        private final boolean ingredientRequired;
        private final boolean fluidRequired;

        Operation(String label, boolean ingredientRequired, boolean fluidRequired) {
            this.label = label;
            this.ingredientRequired = ingredientRequired;
            this.fluidRequired = fluidRequired;
        }

        public String label() {
            return label;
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
