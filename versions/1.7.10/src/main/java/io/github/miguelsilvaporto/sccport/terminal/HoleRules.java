/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Black hole dialog rules adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/screen/HoleDialog.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.item.ItemStack;

/** Pure rules of the throw-into-the-black-hole dialog. */
public final class HoleRules {

    public static final int MODE_ONE = 0;
    public static final int MODE_STACK = 1;
    public static final int MODE_ALL = 2;
    public static final int MODE_TYPED = 3;
    public static final int MAX_TYPED_DIGITS = 12;
    public static final int MAX_RISK_WARNINGS = 3;

    private HoleRules() {}

    /** Parses the typed amount; empty is zero, overflow is the largest possible amount. */
    public static long parseAmount(String typed) {
        if (typed == null || typed.isEmpty()) {
            return 0L;
        }
        try {
            return Long.parseLong(typed);
        } catch (NumberFormatException e) {
            return Long.MAX_VALUE;
        }
    }

    /** Amount to throw for the chosen mode, clamped to what the network (or hand) has. */
    public static long amount(int mode, long free, int maxStack, String typed) {
        long available = Math.max(0L, free);
        long wanted;
        switch (mode) {
            case MODE_ONE:
                wanted = 1L;
                break;
            case MODE_STACK:
                wanted = Math.max(1, maxStack);
                break;
            case MODE_ALL:
                wanted = available;
                break;
            case MODE_TYPED:
                wanted = parseAmount(typed);
                break;
            default:
                wanted = 1L;
                break;
        }
        if (wanted < 0L) {
            wanted = 0L;
        }
        return Math.min(wanted, available);
    }

    /** Accepts only digits and limits the length of the typed amount. */
    public static String typeDigit(String typed, char digit) {
        if (digit < '0' || digit > '9') {
            return typed == null ? "" : typed;
        }
        String current = typed == null ? "" : typed;
        if (current.length() >= MAX_TYPED_DIGITS) {
            return current;
        }
        return current + digit;
    }

    public static String backspace(String typed) {
        String current = typed == null ? "" : typed;
        return current.isEmpty() ? "" : current.substring(0, current.length() - 1);
    }

    /** The button may fire only when a black hole exists, the player may use it and there is stock. */
    public static boolean ready(boolean hole, boolean allowed, long amount) {
        return hole && allowed && amount > 0L;
    }

    /** True when the item needs a second click: enchanted, named or holding other items. */
    public static boolean needsConfirm(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        if (stack.isItemEnchanted() || stack.hasDisplayName()) {
            return true;
        }
        return stack.stackTagCompound != null && stack.stackTagCompound.hasKey("display");
    }

    /** How many items a carried stack gives up for the requested amount. */
    public static int carriedTake(ItemStack carried, long amount) {
        if (carried == null || carried.getItem() == null || carried.stackSize <= 0 || amount <= 0L) {
            return 0;
        }
        return (int) Math.min(amount, carried.stackSize);
    }
}
