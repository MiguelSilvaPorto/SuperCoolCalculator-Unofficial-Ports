package io.github.miguelsilvaporto.sccport.craft;

/** Result of preparing one recipe: a confirmed immutable recipe, or a cached skip marker. */
final class PreparedRecipe {

    static final PreparedRecipe SKIPPED = new PreparedRecipe(null);

    final CraftRecipe recipe;

    PreparedRecipe(CraftRecipe recipe) {
        this.recipe = recipe;
    }

    boolean isSkipped() {
        return recipe == null;
    }
}
