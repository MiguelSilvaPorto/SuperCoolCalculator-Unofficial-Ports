/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Numbers of the Star Sight world overlay adapted from Super Cool Calculator 1.7.3 by
 * XxRonaldxX (MIT), client/gear/StarSightClient.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.gear;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import io.github.miguelsilvaporto.sccport.gear.GearMining;

/**
 * Pure rules of the Star Sight module overlay: range per level, scan refresh condition,
 * colours, pulse, line width and the nearest-400 limit. No Minecraft classes.
 */
public final class StarSightRules {

    public static final int MAX_ORES = 400;
    public static final long SCAN_EVERY_TICKS = 20L;
    public static final int SCAN_MOVE_LIMIT = 4;
    public static final int[] RANGE_BY_LEVEL = { 0, 8, 16, 24 };

    public static final float ORE_RED = 1.0F;
    public static final float ORE_GREEN = 0.82F;
    public static final float ORE_BLUE = 0.35F;
    public static final float ORE_ALPHA_FACTOR = 0.85F;
    public static final float ORE_INSET = 0.06F;

    public static final float HOSTILE_RED = 1.0F;
    public static final float HOSTILE_GREEN = 0.35F;
    public static final float HOSTILE_BLUE = 0.4F;
    public static final float PASSIVE_RED = 0.45F;
    public static final float PASSIVE_GREEN = 0.8F;
    public static final float PASSIVE_BLUE = 1.0F;
    public static final float MOB_ALPHA = 0.9F;

    public static final float LINE_WIDTH = 2.5F;
    public static final double PULSE_PERIOD_MS = 300.0D;
    public static final float PULSE_MIN = 0.65F;
    public static final float PULSE_AMPLITUDE = 0.35F;

    private StarSightRules() {}

    /** Block names of the ores of GregTech and BartWorks in GTNH ("gt.blockores2", "bw.blockores.01"). */
    public static boolean gregTechOre(String unlocalizedName) {
        if (unlocalizedName == null) {
            return false;
        }
        String name = unlocalizedName.startsWith("tile.") ? unlocalizedName.substring(5) : unlocalizedName;
        return name.startsWith("gt.blockores") || name.startsWith("bw.blockores");
    }

    public static int rangeForLevel(int level) {
        if (level <= 0) {
            return 0;
        }
        return RANGE_BY_LEVEL[Math.min(level, RANGE_BY_LEVEL.length - 1)];
    }

    public static boolean shouldRescan(long gameTime, long scannedAt, int manhattanDistance) {
        return gameTime - scannedAt >= SCAN_EVERY_TICKS || manhattanDistance > SCAN_MOVE_LIMIT;
    }

    /** 0.65 + 0.35 * sin(millis / 300); the original alpha multiplier of the ore boxes. */
    public static float pulse(long millis) {
        return PULSE_MIN + PULSE_AMPLITUDE * (float) Math.sin(millis / PULSE_PERIOD_MS);
    }

    public static float oreAlpha(long millis) {
        return ORE_ALPHA_FACTOR * pulse(millis);
    }

    /** Keeps the 400 closest positions to the player, as the original scan does. */
    public static List<GearMining.Pos> limitNearest(List<GearMining.Pos> positions, final int centerX,
        final int centerY, final int centerZ) {
        if (positions == null || positions.isEmpty()) {
            return Collections.emptyList();
        }
        List<GearMining.Pos> copy = new ArrayList<GearMining.Pos>(positions);
        Collections.sort(copy, new Comparator<GearMining.Pos>() {

            @Override
            public int compare(GearMining.Pos a, GearMining.Pos b) {
                return Double
                    .compare(distanceSq(a, centerX, centerY, centerZ), distanceSq(b, centerX, centerY, centerZ));
            }
        });
        if (copy.size() > MAX_ORES) {
            return new ArrayList<GearMining.Pos>(copy.subList(0, MAX_ORES));
        }
        return copy;
    }

    private static double distanceSq(GearMining.Pos pos, int x, int y, int z) {
        double dx = pos.x - x;
        double dy = pos.y - y;
        double dz = pos.z - z;
        return dx * dx + dy * dy + dz * dz;
    }
}
