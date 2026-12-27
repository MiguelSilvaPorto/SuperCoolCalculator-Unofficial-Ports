package io.github.miguelsilvaporto.sccport.craft;

/** How a plan may pay a recipe ingredient that accepts a filled fluid container. */
public enum FluidOption {

    /** Use store fluid first when there is enough, then real containers. */
    AUTO,
    /** Never use a real filled container; only store fluid, plus empty containers when the recipe uses them up. */
    FLUID_ONLY,
    /** Never use store fluid; only real filled containers. */
    CONTAINER_ONLY
}
