/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Sky Sensor numeric rules adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * cosmos/SkySensorBlockEntity.java. Pure functions so every mode can be tested without a world.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.List;

import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.sky.Conjunctions;
import io.github.miguelsilvaporto.sccport.sky.SkyObject;

/** Pure evaluation of the Sky Sensor modes and comparators. */
public final class SkySensorRules {

    public static final int ANALOG_MAX = 15;
    public static final double PEAK_TOLERANCE = 3.0D;

    private SkySensorRules() {}

    public static boolean night(long dayTime) {
        long time = Math.floorMod(dayTime, 24000L);
        return time >= 13000L && time < 23000L;
    }

    public static int starAnalog(double altitude) {
        double positive = Math.max(0.0D, altitude);
        return clamp(Math.round((float) (positive / 90.0D * 15.0D)));
    }

    public static int conjunctionAnalog(long dayTime) {
        int best = 0;
        List<Conjunctions.Event> active = Conjunctions.active(dayTime);
        if (active != null) {
            for (Conjunctions.Event event : active) {
                double closeness = 1.0D - Math.abs(dayTime - event.peak()) / 6000.0D;
                double clamped = Math.max(0.0D, Math.min(1.0D, closeness));
                best = Math.max(best, 1 + (int) Math.round(clamped * 14.0D));
            }
        }
        return clamp(best);
    }

    public static int meteorAnalog(int count) {
        return clamp(Math.max(0, count) * 5);
    }

    public static int showerAnalog(long dayTime) {
        if (MeteorShowers.active(dayTime)) {
            return 15;
        }
        return MeteorShowers.tonight(dayTime) ? 7 : 0;
    }

    public static int newMoonAnalog(long dayTime) {
        int phase = SkyObject.moonPhase(dayTime);
        return clamp((int) Math.round(Math.abs(4 - phase) / 4.0D * 15.0D));
    }

    public static int starPeakThreshold(SkyObject star) {
        return (int) Math.round(45.0D + (star == null ? 0.0D : star.polarDistance)) - (int) PEAK_TOLERANCE;
    }

    public static boolean starAtPeak(double altitude, SkyObject star) {
        double peak = 45.0D + (star == null ? 0.0D : star.polarDistance);
        return altitude >= peak - PEAK_TOLERANCE;
    }

    public static double harvestFactor(World world, SkyObject star, long dayTime) {
        if (star == null) {
            return 0.0D;
        }
        double turn = SkyObject.turn(dayTime, 0.0F);
        return star.heightFactor(turn) * star.bonus(dayTime) * Conjunctions.factor(star, dayTime);
    }

    public static int harvestSignal(double factor) {
        return clamp((int) Math.round(factor * 5.0D));
    }

    /**
     * Result {signal 0/15, analog 0..15, altitudeTenths}. Counts and world bonuses are passed in
     * so the function stays pure; the tile entity asks the world for meteors/weather.
     */
    public static int[] evaluate(SkySensorMode mode, SkyObject star, int threshold, boolean invert, long dayTime,
        double altitude, int meteorCount, boolean skyWorld) {
        if (!skyWorld || mode == null || star == null) {
            return new int[] { 0, 0, 0 };
        }
        int altitudeTenths = (int) Math.round(altitude * 10.0D);
        int starAnalogValue = starAnalog(altitude);
        int signal = 0;
        int analog = 0;
        switch (mode) {
            case CONJUNCTION:
                analog = conjunctionAnalog(dayTime);
                signal = analog > 0 ? 15 : 0;
                break;
            case STAR_ABOVE:
                signal = altitude >= threshold ? 15 : 0;
                analog = starAnalogValue;
                break;
            case STAR_PEAK:
                signal = starAtPeak(altitude, star) ? 15 : 0;
                analog = starAnalogValue;
                break;
            case METEOR:
                analog = meteorAnalog(meteorCount);
                signal = meteorCount > 0 ? 15 : 0;
                break;
            case SHOWER:
                analog = showerAnalog(dayTime);
                signal = MeteorShowers.active(dayTime) ? 15 : 0;
                break;
            case NIGHT:
                signal = night(dayTime) ? 15 : 0;
                analog = signal;
                break;
            case DAY:
                signal = night(dayTime) ? 0 : 15;
                analog = signal;
                break;
            case NEW_MOON:
                signal = SkyObject.moonPhase(dayTime) == 4 ? 15 : 0;
                analog = newMoonAnalog(dayTime);
                break;
            case HARVEST:
                analog = harvestSignal(
                    star.heightFactor(SkyObject.turn(dayTime, 0.0F)) * star.bonus(dayTime)
                        * Conjunctions.factor(star, dayTime));
                signal = analog;
                break;
            default:
                break;
        }
        if (invert && mode != SkySensorMode.HARVEST) {
            signal = signal > 0 ? 0 : 15;
        }
        return new int[] { clamp(signal), clamp(analog), altitudeTenths };
    }

    public static int clamp(int value) {
        return Math.max(0, Math.min(ANALOG_MAX, value));
    }
}
