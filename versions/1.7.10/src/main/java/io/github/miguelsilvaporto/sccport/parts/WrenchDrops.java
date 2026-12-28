/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Drops collected while the Wrench removes a block, so contents stay with the block item.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.ItemStack;

/** Collects ground drops made by breakBlock while the Wrench is dismantling one block. */
public final class WrenchDrops {

    private static final ThreadLocal<List<ItemStack>> ACTIVE = new ThreadLocal<List<ItemStack>>();

    private WrenchDrops() {}

    public static List<ItemStack> begin() {
        List<ItemStack> drops = new ArrayList<ItemStack>();
        ACTIVE.set(drops);
        return drops;
    }

    public static void end() {
        ACTIVE.remove();
    }

    /** Records a copy when a dismantle is collecting drops; false means spawn it normally. */
    public static boolean record(ItemStack stack) {
        List<ItemStack> drops = ACTIVE.get();
        if (drops == null || stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return false;
        }
        drops.add(stack.copy());
        return true;
    }
}
