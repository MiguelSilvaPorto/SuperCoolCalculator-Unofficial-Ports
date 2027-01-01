/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Limits shared by the cost calculator planner, codec, server validation and window.
 * Amounts follow Super Cool Calculator 1.7.3 CalculatorScreen: 1 .. 999,999,999 (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.calculator;

import io.github.miguelsilvaporto.sccport.NetworkMessageGuard;

/** Limits of the cost calculator answers and requests. */
public final class CalculatorLimits {

    /** The original amount field clamps to 999,999,999. */
    public static final long MAX_AMOUNT = 999_999_999L;
    public static final int MAX_TREE_NODES = 1200;
    public static final int MAX_TREE_DEPTH = 32;
    public static final int MAX_BASE_ENTRIES = 1024;
    public static final int MAX_FLUID_ENTRIES = 512;
    public static final int MAX_LEFTOVERS = 512;
    public static final int MAX_STEPS = 1024;
    public static final int MAX_ANSWER_BYTES = 30000;
    public static final int MAX_REQUEST_BYTES = NetworkMessageGuard.MAX_BYTES;
    public static final int REQUESTS_PER_WINDOW = 12;
    public static final int ACTIONS_PER_WINDOW = 4;
    public static final long WINDOW_TICKS = 20L;
    public static final int MAX_ID_CHARS = 128;
    public static final int MAX_TEXT_CHARS = 128;

    private CalculatorLimits() {}

    public static boolean validAmount(long amount) {
        return amount >= 1L && amount <= MAX_AMOUNT;
    }
}
