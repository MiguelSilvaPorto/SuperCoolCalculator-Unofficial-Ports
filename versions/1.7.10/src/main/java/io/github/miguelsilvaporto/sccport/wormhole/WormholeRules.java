/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Cost, distance and cooldown rules adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/WormholeTravel.java and WormholeRemote.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;

/** Pure cost, distance, cooldown and forbidden-dimension rules of the wormhole feature. */
public final class WormholeRules {

    public static final int REACH = 8;
    public static final int REMOTE_RANGE = 32;
    public static final int MAX_REMOTE_DESTINATIONS = 4096;
    public static final double TUNNEL_Y = 3.25D;

    private WormholeRules() {}

    /** Rounded Euclidean distance inside one dimension, -1 for another dimension. */
    public static int distance(int fromDim, int fx, int fy, int fz, int toDim, int tx, int ty, int tz) {
        if (fromDim != toDim) {
            return -1;
        }
        double dx = (double) fx - tx;
        double dy = (double) fy - ty;
        double dz = (double) fz - tz;
        return (int) Math.round(Math.sqrt(dx * dx + dy * dy + dz * dz));
    }

    /** Original gate price, already scaled by powerFactor. */
    public static long gateCost(ControllerConfig config, int fromDim, int fx, int fy, int fz, int toDim, int tx, int ty,
        int tz) {
        if (config == null || !config.power()) {
            return 0L;
        }
        int distance = distance(fromDim, fx, fy, fz, toDim, tx, ty, tz);
        long base;
        if (distance < 0) {
            base = config.wormholeDimension();
        } else {
            base = config.wormholeBase() + (long) config.wormholePerBlock() * distance;
        }
        return Math.max(0L, base * config.powerFactor() / 100L);
    }

    /** Applies the remote percentage to a gate price with overflow protection. */
    public static long percent(long cost, int percent) {
        if (cost <= 0L || percent <= 0) {
            return 0L;
        }
        long factor = Math.min(Integer.MAX_VALUE, percent);
        if (cost > Long.MAX_VALUE / factor) {
            return Long.MAX_VALUE;
        }
        return Math.max(0L, cost * factor / 100L);
    }

    public static long remoteCost(ControllerConfig config, long gateCost) {
        return config == null ? 0L : percent(gateCost, config.wormholeRemoteCost());
    }

    /** Remaining cooldown ticks for a ready timestamp, clamped to the configured maximum. */
    public static int cooldownTicks(long readyAt, long now, int configuredSeconds) {
        long maximum = Math.max(0L, (long) configuredSeconds * 20L);
        long remaining = readyAt - now;
        if (remaining <= 0L) {
            return 0;
        }
        return (int) Math.min(maximum, remaining);
    }

    public static int cooldownSeconds(int remainingTicks) {
        return remainingTicks <= 0 ? 0 : (remainingTicks + 19) / 20;
    }

    public static boolean departureForbidden(ControllerConfig config, int dimension) {
        return config != null && config.wormholeDimensionBlocked(dimension);
    }

    public static boolean targetForbidden(ControllerConfig config, int dimension) {
        return config != null && config.wormholeDimensionBlocked(dimension);
    }

    /** Total configured gate cost factor, used for display and tests. */
    public static long costForJump(ControllerConfig config, int fromDim, int fx, int fy, int fz, int toDim, int tx,
        int ty, int tz, boolean remote) {
        long base = gateCost(config, fromDim, fx, fy, fz, toDim, tx, ty, tz);
        return remote ? remoteCost(config, base) : base;
    }
}
