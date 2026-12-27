package io.github.miguelsilvaporto.sccport.distributor.client;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/** Resolves a synced block name/meta to an ItemStack for list and stage icons on the client. */
public final class DistributorIcons {

    private DistributorIcons() {}

    public static ItemStack stack(String blockName, int meta) {
        if (blockName == null || blockName.isEmpty() || "minecraft:air".equals(blockName)) {
            return fallback();
        }
        try {
            Object object = Block.blockRegistry.getObject(blockName);
            if (object instanceof Block) {
                Item item = Item.getItemFromBlock((Block) object);
                if (item != null) {
                    return new ItemStack(item, 1, meta);
                }
            }
        } catch (Throwable ignored) {
            // Unknown block: use the stone fallback icon.
        }
        return fallback();
    }

    private static ItemStack fallback() {
        return new ItemStack(Item.getItemFromBlock(Blocks.stone), 1, 0);
    }
}
