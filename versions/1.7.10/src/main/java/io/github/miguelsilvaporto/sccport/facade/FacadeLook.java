/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Facade block+metadata value adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/FacadeItem.java and network/Facades.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.facade;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/** The block and damage value a facade shows. Immutable. */
public final class FacadeLook {

    private final Block block;
    private final int meta;

    public FacadeLook(Block block, int meta) {
        this.block = block;
        this.meta = Math.max(0, meta & 0xFFFF);
    }

    public Block block() {
        return block;
    }

    public int meta() {
        return meta;
    }

    /** Localized name of the block as shown in the item's own display name. */
    public String displayName() {
        try {
            Item item = Item.getItemFromBlock(block);
            if (item != null) {
                String name = new ItemStack(item, 1, meta).getDisplayName();
                if (name != null && !name.isEmpty()) {
                    return name;
                }
            }
        } catch (Throwable ignored) {
            // A test or broken mod block without an item still needs a readable name.
        }
        String name = block.getLocalizedName();
        if (name == null || name.isEmpty()) {
            name = block.getUnlocalizedName();
        }
        return name == null ? "" : name;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof FacadeLook)) {
            return false;
        }
        FacadeLook look = (FacadeLook) other;
        return block == look.block && meta == look.meta;
    }

    @Override
    public int hashCode() {
        return System.identityHashCode(block) * 31 + meta;
    }

    @Override
    public String toString() {
        return String.valueOf(block) + ":" + meta;
    }
}
