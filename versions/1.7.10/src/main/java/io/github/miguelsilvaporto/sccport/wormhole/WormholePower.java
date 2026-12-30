/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Jump and rift energy rules adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/WormholeTravel.java, WormholeRemote.java and SccPower.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole;

import io.github.miguelsilvaporto.sccport.sky.SkyPower;

/** Draws and refunds FE across every world segment of a wormhole network. */
public final class WormholePower {

    private WormholePower() {}

    public static long spendable(WormholeNetworks.Visit visit) {
        if (visit == null) {
            return 0L;
        }
        long total = 0L;
        for (WormholeNetworks.Segment segment : visit.segments()) {
            long drawn = SkyPower.draw(segment.world(), segment.view(), Long.MAX_VALUE / 4L, true)
                .drawn();
            if (drawn > 0L && total < Long.MAX_VALUE - drawn) {
                total += drawn;
            }
        }
        return total;
    }

    /** Draws up to {@code wanted} FE; with simulate it only reports what could be drawn. */
    public static long draw(WormholeNetworks.Visit visit, long wanted, boolean simulate) {
        if (visit == null || wanted <= 0L) {
            return 0L;
        }
        long remaining = wanted;
        long drawn = 0L;
        for (WormholeNetworks.Segment segment : visit.segments()) {
            if (remaining <= 0L) {
                break;
            }
            long took = SkyPower.draw(segment.world(), segment.view(), remaining, simulate)
                .drawn();
            if (took > 0L) {
                took = Math.min(took, remaining);
                drawn += took;
                remaining -= took;
            }
        }
        return drawn;
    }

    /** Returns up to {@code amount} FE to the visited network; returns what was accepted. */
    public static long give(WormholeNetworks.Visit visit, long amount) {
        if (visit == null || amount <= 0L) {
            return 0L;
        }
        long remaining = amount;
        long accepted = 0L;
        for (WormholeNetworks.Segment segment : visit.segments()) {
            if (remaining <= 0L) {
                break;
            }
            long got = SkyPower.give(segment.world(), segment.view(), remaining);
            if (got > 0L) {
                got = Math.min(got, remaining);
                accepted += got;
                remaining -= got;
            }
        }
        return accepted;
    }
}
