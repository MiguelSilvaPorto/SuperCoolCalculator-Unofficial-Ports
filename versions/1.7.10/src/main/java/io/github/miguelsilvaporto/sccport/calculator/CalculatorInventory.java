/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Player inventory counting for the subtract-inventory option, adapted from Super Cool Calculator
 * 1.7.3 (MIT, XxRonaldxX) client/screen/SccGui.java playerInventory and the have texts.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.calculator;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.window.TextSource;
import io.github.miguelsilvaporto.sccport.window.WindowNumbers;

/** Counts the player's items by identity for the calculator's inventory column. */
public final class CalculatorInventory {

    public static final int TONE_OK = 0;
    public static final int TONE_MISSING = 1;

    private CalculatorInventory() {}

    public static Map<ItemKey, Long> count(ItemStack[] main, ItemStack[] armor) {
        Map<ItemKey, Long> counts = new LinkedHashMap<ItemKey, Long>();
        addAll(counts, main);
        addAll(counts, armor);
        return counts;
    }

    private static void addAll(Map<ItemKey, Long> counts, ItemStack[] slots) {
        if (slots == null) {
            return;
        }
        for (ItemStack stack : slots) {
            add(counts, stack);
        }
    }

    /** Adds one stack without modifying it; empty stacks are ignored. */
    public static void add(Map<ItemKey, Long> counts, ItemStack stack) {
        if (counts == null || stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return;
        }
        ItemKey key = ItemKey.of(stack);
        if (key == null) {
            return;
        }
        Long current = counts.get(key);
        long sum = (current == null ? 0L : current.longValue()) + stack.stackSize;
        counts.put(key, Long.valueOf(sum));
    }

    public static long amountOf(Map<ItemKey, Long> counts, ItemKey key) {
        if (counts == null || key == null) {
            return 0L;
        }
        if (key.getDamage() == OreDictionary.WILDCARD_VALUE) {
            long total = 0L;
            for (Map.Entry<ItemKey, Long> entry : counts.entrySet()) {
                ItemKey carried = entry.getKey();
                if (carried != null && carried.getItem() == key.getItem()
                    && sameTag(carried, key)
                    && entry.getValue() != null) {
                    long amount = entry.getValue()
                        .longValue();
                    if (amount > 0L && Long.MAX_VALUE - total >= amount) {
                        total += amount;
                    }
                }
            }
            return total;
        }
        Long value = counts.get(key);
        return value == null ? 0L : Math.max(0L, value.longValue());
    }

    private static boolean sameTag(ItemKey first, ItemKey second) {
        if (first.getTag() == null) {
            return second.getTag() == null;
        }
        return first.getTag()
            .equals(second.getTag());
    }

    public static int haveTone(long have, long need) {
        return have >= need ? TONE_OK : TONE_MISSING;
    }

    public static String haveText(long have, long need, TextSource text, String language) {
        if (have >= need) {
            return text.text("scc.gui.have.ok", WindowNumbers.grouped(have, language));
        }
        return text.text(
            "scc.gui.have.missing",
            WindowNumbers.grouped(have, language),
            WindowNumbers.grouped(need - have, language));
    }
}
