/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Tick boundary hook for distributor endpoints that must limit output per tick.
 */
package io.github.miguelsilvaporto.sccport.processing;

/** Optional hook called by {@link DistributorEngine} at the start of every tick. */
public interface TickAwareEndpoint {

    void beginTick();
}
