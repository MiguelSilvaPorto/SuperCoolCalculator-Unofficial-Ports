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
    /** Recipes are still being prepared; the order can be retried once ready. */
    RECIPES_NOT_READY
}
