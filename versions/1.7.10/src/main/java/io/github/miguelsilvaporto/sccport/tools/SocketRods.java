/*
 * Part of Super Cool Calculator (Unofficial Port).
 * GTNH substitute for Powah Energizing Rods: CoFH RF energy container items.
 * Only the wrapper lives here; the CoFH-typed helper is loaded when CoFH exists.
 */
package io.github.miguelsilvaporto.sccport.tools;

import net.minecraft.item.ItemStack;

/** Rod rules for CoFH IEnergyContainerItem stacks, safe without CoFH installed. */
public final class SocketRods {

    public static final int FALLBACK_COLOR = 9427199;
    public static final long RATE_DIVISOR = 1000L;

    private SocketRods() {}

    public static boolean isRod(ItemStack stack) {
        if (stack == null || stack.getItem() == null || !SocketCompat.available()) {
            return false;
        }
        try {
            return SocketRodAccess.isRod(stack);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static long capacity(ItemStack stack) {
        if (!isRod(stack)) {
            return 0L;
        }
        try {
            return SocketRodAccess.capacity(stack);
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    /** GTNH substitute rate: one per 1000 capacity, at least 1, saturated. */
    public static long rate(ItemStack stack) {
        long capacity = capacity(stack);
        if (capacity <= 0L) {
            return 0L;
        }
        return Math.max(1L, capacity / RATE_DIVISOR);
    }

    public static int color(ItemStack stack) {
        if (!isRod(stack)) {
            return FALLBACK_COLOR;
        }
        try {
            return SocketRodAccess.color(stack);
        } catch (Throwable ignored) {
            return FALLBACK_COLOR;
        }
    }
}
