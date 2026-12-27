/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Constants and formulas adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file de/scc/calculator/star/SkyObject.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sky;

import java.util.Locale;

import net.minecraft.item.Item;
import net.minecraft.util.Vec3;

import io.github.miguelsilvaporto.sccport.forge.ForgeMaterials;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/**
 * The five sky objects: fixed circles around a pole at 45 degrees altitude. Every position,
 * height factor, bonus and visibility is a pure function of the synced world day time, so all
 * players and restarts agree without a packet of our own.
 */
public enum SkyObject {

    RED_DWARF("red_dwarf", 13.0, 0.0, 5.0F, 0xFF6A4E, 0.0, SccTier.RED_DWARF, ForgeMaterials.RED_DWARF_EMBER, 400, 1.0,
        1.0, 1.0, false),
    YELLOW_STAR("yellow_star", 24.0, 144.0, 6.5F, 0xFFD24A, 12.0, SccTier.YELLOW_STAR, ForgeMaterials.SUN_CORE, 600,
        1.5, 1.0, 1.0, false),
    BLUE_GIANT("blue_giant", 34.0, 288.0, 9.0F, 0x6FA2FF, -9.0, SccTier.BLUE_GIANT, ForgeMaterials.BLUE_PLASMA, 900,
        1.0, 1.0, 1.0, false),
    NEUTRON_STAR("neutron_star", 27.0, 196.0, 3.5F, 0xE6F4FF, 30.0, SccTier.NEUTRON_STAR, ForgeMaterials.NEUTRONIUM,
        1200, 1.0, 2.0, 1.0, true),
    SINGULARITY("singularity", 43.0, 70.0, 11.0F, 0xFFA850, 3.0, SccTier.SINGULARITY, ForgeMaterials.DARK_MATTER, 1800,
        1.0, 1.0, 2.0, false);

    public static final double POLE_ALTITUDE = 45.0;
    /** The original Spyglass target tolerance: max(1.5 degrees, atan(size * 1.2 / 100)). */
    public static final double MIN_TOLERANCE_DEGREES = 1.5;

    private final String id;
    public final double polarDistance;
    public final double phase;
    public final float size;
    public final int color;
    public final double drift;
    private final SccTier tier;
    private final Item matterItem;
    private final int ticksPerItem;
    private final double dayBonus;
    private final double fullMoonBonus;
    private final double newMoonBonus;
    private final boolean pulsing;

    SkyObject(String id, double polarDistance, double phase, float size, int color, double drift, SccTier tier,
        Item matterItem, int ticksPerItem, double dayBonus, double fullMoonBonus, double newMoonBonus,
        boolean pulsing) {
        this.id = id;
        this.polarDistance = polarDistance;
        this.phase = phase;
        this.size = size;
        this.color = color & 0xFFFFFF;
        this.drift = drift;
        this.tier = tier;
        this.matterItem = matterItem;
        this.ticksPerItem = ticksPerItem;
        this.dayBonus = dayBonus;
        this.fullMoonBonus = fullMoonBonus;
        this.newMoonBonus = newMoonBonus;
        this.pulsing = pulsing;
    }

    public String id() {
        return id;
    }

    public SccTier tier() {
        return tier;
    }

    public Item matterItem() {
        return matterItem;
    }

    public int ticksPerItem() {
        return ticksPerItem;
    }

    public double dayBonus() {
        return dayBonus;
    }

    public double fullMoonBonus() {
        return fullMoonBonus;
    }

    public double newMoonBonus() {
        return newMoonBonus;
    }

    public boolean pulsing() {
        return pulsing;
    }

    public static double turn(long dayTime, float partialTick) {
        return ((double) dayTime + partialTick) / 24000.0D;
    }

    public double orbitDegrees(double turn) {
        return phase + turn * (360.0D + drift);
    }

    /** Unit direction in world space; y is altitude sine. */
    public Vec3 direction(double turn) {
        double poleAngle = Math.toRadians(POLE_ALTITUDE);
        Vec3 pole = Vec3.createVectorHelper(0.0D, Math.sin(poleAngle), -Math.cos(poleAngle));
        Vec3 east = Vec3.createVectorHelper(1.0D, 0.0D, 0.0D);
        Vec3 side = scale(
            pole.crossProduct(east)
                .normalize(),
            -1.0D);
        double polar = Math.toRadians(polarDistance);
        double orbit = Math.toRadians(floorMod(orbitDegrees(turn), 360.0D));
        Vec3 ring = scale(east, Math.cos(orbit))
            .addVector(side.xCoord * Math.sin(orbit), side.yCoord * Math.sin(orbit), side.zCoord * Math.sin(orbit));
        return scale(pole, Math.cos(polar))
            .addVector(ring.xCoord * Math.sin(polar), ring.yCoord * Math.sin(polar), ring.zCoord * Math.sin(polar))
            .normalize();
    }

    public double altitude(double turn) {
        double y = direction(turn).yCoord;
        if (y < -1.0D) {
            y = -1.0D;
        } else if (y > 1.0D) {
            y = 1.0D;
        }
        return Math.toDegrees(Math.asin(y));
    }

    public double heightFactor(double turn) {
        double altitude = Math.max(0.0D, altitude(turn));
        return 0.5D + Math.sin(Math.toRadians(altitude));
    }

    public static int moonPhase(long dayTime) {
        long day = dayTime / 24000L;
        return (int) ((day % 8L + 8L) % 8L);
    }

    /** Yield multiplier from day time and moon phase (both from world day time). */
    public double bonus(long dayTime) {
        return bonus(dayTime, moonPhase(dayTime));
    }

    public double bonus(long dayTime, int moonPhase) {
        long timeOfDay = (dayTime % 24000L + 24000L) % 24000L;
        boolean day = timeOfDay < 12300L || timeOfDay > 23850L;
        double factor = 1.0D;
        if (day) {
            factor *= dayBonus;
        }
        if (moonPhase == 0) {
            factor *= fullMoonBonus;
        }
        if (moonPhase == 4) {
            factor *= newMoonBonus;
        }
        return factor;
    }

    public double daysUntilPeak(double turn) {
        double angle = floorMod(orbitDegrees(turn), 360.0D);
        double until = floorMod(90.0D - angle, 360.0D);
        return until / (360.0D + drift);
    }

    /**
     * Star visibility from the smoothed time of day in [0,1) and the rain strength in [0,1].
     * Matches the original SkyObject.visibility; the caller passes vanilla's celestial angle
     * and rain strength.
     */
    public static float visibility(float timeOfDay, float rain) {
        float b = 1.0F - ((float) Math.cos((double) timeOfDay * Math.PI * 2.0D) * 2.0F + 0.25F);
        if (b < 0.0F) {
            b = 0.0F;
        } else if (b > 1.0F) {
            b = 1.0F;
        }
        float c = b * b * 0.5F;
        float base = 0.42F + Math.min(1.0F, c * 2.0F) * 0.58F;
        float rainFactor = Math.max(0.0F, Math.min(1.0F, rain));
        return base * (1.0F - rainFactor * 0.6F);
    }

    /** Closest object within the original spyglass cone, or null. */
    public static SkyObject target(Vec3 look, double turn) {
        if (look == null || look.lengthVector() < 1.0E-6D) {
            return null;
        }
        Vec3 view = look.normalize();
        SkyObject best = null;
        double bestAngle = Double.MAX_VALUE;
        for (SkyObject object : values()) {
            Vec3 direction = object.direction(turn);
            double dot = view.dotProduct(direction);
            if (dot < -1.0D) {
                dot = -1.0D;
            } else if (dot > 1.0D) {
                dot = 1.0D;
            }
            double angle = Math.acos(dot);
            double tolerance = Math.max(Math.toRadians(MIN_TOLERANCE_DEGREES), Math.atan(object.size * 1.2D / 100.0D));
            if (angle < tolerance && angle < bestAngle) {
                best = object;
                bestAngle = angle;
            }
        }
        return best;
    }

    private static Vec3 scale(Vec3 value, double factor) {
        return Vec3.createVectorHelper(value.xCoord * factor, value.yCoord * factor, value.zCoord * factor);
    }

    private static double floorMod(double value, double mod) {
        double result = value % mod;
        return result < 0.0D ? result + mod : result;
    }

    public String nameKey() {
        return "scc.sky." + id;
    }

    @Override
    public String toString() {
        return id().toLowerCase(Locale.ROOT);
    }
}
