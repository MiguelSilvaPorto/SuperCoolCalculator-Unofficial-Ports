/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Process-wide unique ids for job list entries across all job sources.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.jobs;

import java.util.concurrent.atomic.AtomicLong;

/** Allocates ids that stay unique across processing orders and transient order activities. */
public final class JobIds {

    private static final AtomicLong NEXT = new AtomicLong(System.currentTimeMillis() * 1000L);

    private JobIds() {}

    public static long next() {
        return NEXT.incrementAndGet();
    }

    public static long peek() {
        return NEXT.get();
    }
}
