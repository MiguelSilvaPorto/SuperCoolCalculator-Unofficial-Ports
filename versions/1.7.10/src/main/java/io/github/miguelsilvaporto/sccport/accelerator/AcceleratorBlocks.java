/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Registration holder of the Job Accelerator block and its item, adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), network/SccRegistry.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.accelerator;

import net.minecraft.block.Block;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;

import cpw.mods.fml.common.registry.GameRegistry;

/** The one Job Accelerator block and its item. */
public final class AcceleratorBlocks {

    public static final BlockJobAccelerator BLOCK = new BlockJobAccelerator();
    private static Item fallbackItem;

    private AcceleratorBlocks() {}

    public static BlockJobAccelerator block() {
        return BLOCK;
    }

    public static Item item() {
        try {
            Item registered = Item.getItemFromBlock(BLOCK);
            if (registered != null) {
                return registered;
            }
        } catch (Throwable ignored) {
            // not registered yet (tests): use the stable fallback item
        }
        if (fallbackItem == null) {
            fallbackItem = new ItemJobAccelerator(BLOCK);
        }
        return fallbackItem;
    }

    public static void register(CreativeTabs tab) {
        if (tab != null) {
            BLOCK.setCreativeTab(tab);
        }
        GameRegistry.registerBlock(BLOCK, ItemJobAccelerator.class, "job_accelerator");
        GameRegistry.registerTileEntity(TileEntityJobAccelerator.class, AcceleratorMod.MODID + ":job_accelerator");
    }

    public static boolean isJobAccelerator(Block block) {
        return block instanceof BlockJobAccelerator;
    }
}
