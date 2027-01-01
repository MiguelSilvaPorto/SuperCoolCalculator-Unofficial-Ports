/*
 * Part of Super Cool Calculator (Unofficial Port).
 * State and amount rules of the cost calculator, adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX) client/screen/CalculatorScreen.java and client/screen/AmountMath.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.calculator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.miguelsilvaporto.sccport.order.client.OrderAmount;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Pure state of the cost calculator window; the screen renders it and the tests drive it. */
public final class CalculatorModel {

    public static final int MODE_BASE = 0;
    public static final int MODE_TREE = 1;
    public static final int[] PRESETS = new int[] { 1, 8, 64 };
    public static final int MAX_HISTORY = 32;
    public static final int REQUEST_DELAY_MS = 160;

    private ItemKey target;
    private long amount = 1L;
    private String amountText = "1";
    private int mode = MODE_BASE;
    private boolean subtractInventory;
    private final List<ItemKey> history = new ArrayList<ItemKey>();

    public CalculatorModel(ItemKey target) {
        this.target = target;
        if (target != null) {
            history.add(target);
        }
    }

    public ItemKey getTarget() {
        return target;
    }

    public long getAmount() {
        return amount;
    }

    public String getAmountText() {
        return amountText;
    }

    public int getMode() {
        return mode;
    }

    public boolean isSubtractInventory() {
        return subtractInventory;
    }

    public int historySize() {
        return history.size();
    }

    public boolean canGoBack() {
        return history.size() > 1;
    }

    public static boolean allowedAmountText(String text) {
        if (text == null) {
            return true;
        }
        for (int i = 0; i < text.length(); i++) {
            if (!OrderAmount.allowed(text.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    /** Parses an expression; returns -1 for invalid text or values below one, and clamps to the limit. */
    public static long parseAmount(String text) {
        long value = OrderAmount.eval(text);
        if (value == OrderAmount.INVALID || value < 1L) {
            return -1L;
        }
        return Math.min(CalculatorLimits.MAX_AMOUNT, value);
    }

    /** Sets the amount and its plain text; returns whether the number changed. */
    public boolean setAmount(long next) {
        long clamped = Math.max(1L, Math.min(CalculatorLimits.MAX_AMOUNT, next));
        boolean changed = clamped != amount;
        amount = clamped;
        amountText = String.valueOf(amount);
        return changed;
    }

    /** Applies typed text; an expression that evaluates to at least one changes the amount. */
    public boolean setAmountText(String text) {
        String next = text == null ? "" : text;
        if (!allowedAmountText(next)) {
            return false;
        }
        amountText = next;
        long parsed = parseAmount(next);
        if (parsed < 1L || parsed == amount) {
            return false;
        }
        amount = parsed;
        return true;
    }

    /** Enter applies the field: invalid or zero text becomes one. */
    public boolean applyEnter() {
        long parsed = parseAmount(amountText);
        return setAmount(parsed < 1L ? 1L : parsed);
    }

    public boolean pressPreset(int preset) {
        return setAmount(preset);
    }

    public boolean more() {
        return setAmount(amount + 1L);
    }

    public boolean less() {
        return setAmount(amount - 1L);
    }

    public boolean wheelAmount(double scroll, boolean shift, boolean ctrl) {
        long step = OrderAmount.wheelStep(shift, ctrl);
        long next = OrderAmount.wheel(amount, scroll, step, 1L, CalculatorLimits.MAX_AMOUNT);
        return setAmount(next);
    }

    public boolean toggleInventory() {
        subtractInventory = !subtractInventory;
        return subtractInventory;
    }

    public void setSubtractInventory(boolean subtractInventory) {
        this.subtractInventory = subtractInventory;
    }

    public void setMode(int mode) {
        this.mode = mode == MODE_TREE ? MODE_TREE : MODE_BASE;
    }

    public boolean toggleMode() {
        mode = mode == MODE_BASE ? MODE_TREE : MODE_BASE;
        return mode == MODE_TREE;
    }

    /** Changes the target and records the history path (at most 32 entries). */
    public boolean setTarget(ItemKey nextTarget) {
        if (nextTarget == null || nextTarget.equals(target)) {
            return false;
        }
        target = nextTarget;
        if (history.isEmpty() || !history.get(history.size() - 1)
            .equals(nextTarget)) {
            history.add(nextTarget);
        }
        while (history.size() > MAX_HISTORY) {
            history.remove(0);
        }
        return true;
    }

    /** Steps back to the previous item; returns whether there was one. */
    public boolean goBack() {
        if (history.size() <= 1) {
            return false;
        }
        history.remove(history.size() - 1);
        ItemKey previous = history.remove(history.size() - 1);
        target = previous;
        history.add(previous);
        return true;
    }

    public List<ItemKey> history() {
        return Collections.unmodifiableList(history);
    }

    /** Stack summary as in the original: empty below one stack or for unstackable items. */
    public static String stacksText(long count, int maxStack) {
        if (maxStack > 1 && count >= maxStack) {
            long full = count / maxStack;
            long rest = count % maxStack;
            return rest == 0L ? full + " x " + maxStack : full + " x " + maxStack + " + " + rest;
        }
        return "";
    }
}
