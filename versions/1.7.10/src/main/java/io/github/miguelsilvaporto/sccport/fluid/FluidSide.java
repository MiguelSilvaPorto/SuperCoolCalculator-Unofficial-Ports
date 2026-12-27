package io.github.miguelsilvaporto.sccport.fluid;

import java.util.List;

/**
 * Low-level view of a fluid handler reached from one side. Implementations may talk to another
 * mod and may throw, lie about return values or change on their own; {@link FluidNode} measures
 * and isolates them.
 */
public interface FluidSide {

    /** Upper bound for the number of tank states read from one side in one snapshot. */
    int MAX_TANKS = 4096;

    /**
     * Identity used to count a shared tank once. The default is the view object itself; the Forge
     * adapter returns the handler, so two sides of one handler have one identity.
     */
    default Object identity() {
        return this;
    }

    /** Name used for the once-per-type failure log. */
    default String typeName() {
        return getClass().getName();
    }

    /** Current reported tanks on this side. May return null, may contain null entries, may throw. */
    List<TankState> tanks();

    default boolean canFill(FluidKey fluid) {
        return fluid != null;
    }

    default boolean canDrain(FluidKey fluid) {
        return fluid != null;
    }

    /** Raw fill; the returned amount is only a hint and is not trusted by the engine. */
    long fill(FluidKey fluid, long amount, boolean simulate);

    /** Raw drain; the returned amount is only a hint and is not trusted by the engine. */
    long drain(FluidKey fluid, long amount, boolean simulate);
}
