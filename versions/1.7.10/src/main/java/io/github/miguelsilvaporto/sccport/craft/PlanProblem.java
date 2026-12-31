package io.github.miguelsilvaporto.sccport.craft;

/** Why a plan could not be completed. */
public enum PlanProblem {
    /** No problem: the plan is possible or only lacks base materials/fluids. */
    NONE,
    DEPTH_LIMIT,
    STEP_LIMIT,
    VISITED_LIMIT,
    ARITHMETIC_OVERFLOW,
    RECIPE_LOOP,
    /**
     * Recipes are not ready yet: they are still being prepared, or preparation failed. See
     * {@code CraftPlan.getProblemMessage()} and {@code RecipeSource.getNotReadyReason()}.
     */
    RECIPES_NOT_READY,
    /** An automatic-use tag rule blocks the plan. See {@code CraftPlan.getProblemMessage()}. */
    TAG_RULE
}
