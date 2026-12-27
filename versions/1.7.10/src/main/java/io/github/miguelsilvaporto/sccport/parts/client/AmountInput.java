/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Small typing state shared by the amount fields of the parts windows. Expressions are
 * evaluated with the existing OrderAmount helper (supercoolcalculator 1.7.3 AmountMath).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts.client;

import net.minecraft.client.gui.GuiScreen;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.order.client.OrderAmount;

@SideOnly(Side.CLIENT)
public final class AmountInput {

    private boolean active;
    private String text = "";

    public boolean active() {
        return active;
    }

    public String text() {
        return text;
    }

    public void begin(long current) {
        active = true;
        text = Long.toString(Math.max(0L, current));
    }

    public void cancel() {
        active = false;
        text = "";
    }

    public void type(char c) {
        if (active && OrderAmount.allowed(c) && text.length() < OrderAmount.MAX_LENGTH) {
            text += c;
        }
    }

    public void backspace() {
        if (active && !text.isEmpty()) {
            text = text.substring(0, text.length() - 1);
        }
    }

    public long value(long min, long max, long fallback) {
        return OrderAmount.clamped(text, min, max, fallback);
    }

    /**
     * Handles one key while the field is active. Returns true when the key was consumed.
     * Enter and keypad enter commit through {@code commit}; Escape and Backspace are handled here.
     */
    public boolean key(char typedChar, int keyCode, Runnable commit) {
        if (!active) {
            return false;
        }
        if (keyCode == 1) {
            cancel();
            return true;
        }
        if (keyCode == 28 || keyCode == 156) {
            if (commit != null) {
                commit.run();
            }
            cancel();
            return true;
        }
        if (keyCode == 14) {
            backspace();
            return true;
        }
        if (typedChar >= 32 && OrderAmount.allowed(typedChar)) {
            type(typedChar);
            return true;
        }
        if (keyCode == 42 || keyCode == 54 || keyCode == 29 || keyCode == 157 || GuiScreen.isCtrlKeyDown()) {
            return true;
        }
        return false;
    }

    public static int step(boolean shift, boolean ctrl) {
        if (shift && ctrl) {
            return 1000;
        }
        if (ctrl) {
            return 64;
        }
        if (shift) {
            return 16;
        }
        return 1;
    }
}
