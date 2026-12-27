/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Chronon Overdrive rules, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/BreakingOverdrive.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.breaking;

import java.util.Locale;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.tier.BreakingGrade;

/** Pure overdrive rate, cost and ramp rules of the Singularity Breaking Calculator. */
public final class BreakingOverdrive {

    public static final int STEPS = 4;

    private BreakingOverdrive() {}

    public static boolean available(BreakingGrade grade) {
        ControllerConfig config = ControllerConfig.get();
        return grade == BreakingGrade.SINGULARITY && config.overdrive()
            && config.overdriveMax() > grade.blocksPerSecond();
    }

    public static double rate(BreakingGrade grade, int step) {
        if (grade == null) {
            return 0.0D;
        }
        double base = grade.blocksPerSecond();
        double max = ControllerConfig.get()
            .overdriveMax();
        if (step > 0 && max > base) {
            int clamped = Math.min(STEPS, step);
            return base * Math.pow(max / base, clamped / (double) STEPS);
        }
        return base;
    }

    public static int cost(int step) {
        if (step <= 0) {
            return 0;
        }
        return ControllerConfig.get()
            .overdriveCost(Math.min(STEPS, step));
    }

    public static int rampTicks() {
        return Math.max(
            0,
            ControllerConfig.get()
                .overdriveRampSeconds())
            * 20;
    }

    public static String shown(double value) {
        return value >= 10.0D ? String.valueOf(Math.round(value)) : String.format(Locale.ROOT, "%.1f", value);
    }
}
