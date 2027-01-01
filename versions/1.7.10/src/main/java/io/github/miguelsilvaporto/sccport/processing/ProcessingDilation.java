/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Time Dilation steps and Chronon costs, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), SccServerConfig timeDilation/chrononCost2x/4x/8x and
 * ProcessingCalculatorBlockEntity stepFactor/chrononCost. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

/** Pure dilation rules: Off, 2x, 4x, 8x and their Chronon cost per second. */
public final class ProcessingDilation {

    public static final int OFF = 0;
    public static final int MAX_STEP = 3;

    private ProcessingDilation() {}

    public static int clamp(int step) {
        return step < 0 ? 0 : (step > MAX_STEP ? MAX_STEP : step);
    }

    public static int next(int step) {
        return (clamp(step) + 1) % (MAX_STEP + 1);
    }

    public static int previous(int step) {
        int value = clamp(step) - 1;
        return value < 0 ? MAX_STEP : value;
    }

    /** Speed factor while the job runs: 1, 2, 4 or 8. */
    public static int factor(int step) {
        switch (clamp(step)) {
            case 1:
                return 2;
            case 2:
                return 4;
            case 3:
                return 8;
            default:
                return 1;
        }
    }

    /** Chronon consumed per second by the given step: 0, 1, 4 or 16. */
    public static int chrononPerSecond(int step) {
        switch (clamp(step)) {
            case 1:
                return 1;
            case 2:
                return 4;
            case 3:
                return 16;
            default:
                return 0;
        }
    }
}
