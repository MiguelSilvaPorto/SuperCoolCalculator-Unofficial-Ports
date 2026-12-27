/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Item icon helpers for the SCC Manual. The guide content also has to build while the game is
 * still starting or in a headless test, where some blocks are not registered yet; those get a
 * stable placeholder item instead of null.
 */
package io.github.miguelsilvaporto.sccport.guide;

import java.util.IdentityHashMap;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;

public final class GuideIcons {

    private static final Item FALLBACK = new Item();
    private static final Map<Block, Item> BLOCK_ITEMS = new IdentityHashMap<Block, Item>();

    static {
        FALLBACK.setUnlocalizedName("scc_guide_placeholder");
    }

    private GuideIcons() {}

    public static Item fallback() {
        return FALLBACK;
    }

    static ItemStack stack(Item item) {
        Item value = item == null ? FALLBACK : item;
        return new ItemStack(value, 1, 0);
    }

    static ItemStack stack(ItemStack stack) {
        if (stack != null && stack.getItem() != null && stack.stackSize > 0) {
            return stack.copy();
        }
        return new ItemStack(FALLBACK, 1, 0);
    }

    static ItemStack block(Block block) {
        if (block == null) {
            return new ItemStack(FALLBACK, 1, 0);
        }
        Item item = null;
        try {
            item = Item.getItemFromBlock(block);
        } catch (Throwable ignored) {
            item = null;
        }
        if (item == null) {
            item = BLOCK_ITEMS.get(block);
        }
        if (item == null) {
            try {
                item = new ItemBlock(block);
            } catch (Throwable ignored) {
                item = FALLBACK;
            }
            BLOCK_ITEMS.put(block, item);
        }
        return new ItemStack(item, 1, 0);
    }
}
