package io.github.miguelsilvaporto.sccport.craft;

/** Result of preparing one recipe: a confirmed immutable recipe, a skip marker or a failure. */
final class PreparedRecipe {

    static final PreparedRecipe SKIPPED = new PreparedRecipe(null, null);

    final CraftRecipe recipe;
    final Throwable error;

    PreparedRecipe(CraftRecipe recipe) {
        this(recipe, null);
    }

    private PreparedRecipe(CraftRecipe recipe, Throwable error) {
        this.recipe = recipe;
        this.error = error;
    }

    static PreparedRecipe failed(Throwable error) {
        return new PreparedRecipe(null, error);
    }

    boolean isSkipped() {
        return recipe == null;
    }

    boolean isFailed() {
        return recipe == null && error != null;
    }
}
