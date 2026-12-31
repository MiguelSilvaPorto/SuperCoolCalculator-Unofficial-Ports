/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Registration holder of the single Logic Calculator block/item. Adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), SccRegistry and network/LogicCalculatorBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.logic;

import net.minecraft.block.Block;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;

import cpw.mods.fml.common.registry.GameRegistry;

/** The one Logic Calculator block and its item. */
public final class LogicBlocks {

    public static final BlockLogicCalculator BLOCK = new BlockLogicCalculator();
    private static Item fallbackItem;

    private LogicBlocks() {}

    public static BlockLogicCalculator block() {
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
            fallbackItem = new ItemLogicCalculator(BLOCK);
        }
        return fallbackItem;
    }

    public static void register(CreativeTabs tab) {
        if (tab != null) {
            BLOCK.setCreativeTab(tab);
        }
        GameRegistry.registerBlock(BLOCK, ItemLogicCalculator.class, "logic_calculator");
        GameRegistry.registerTileEntity(TileEntityLogicCalculator.class, LogicMod.MODID + ":logic_calculator");
    }

    public static boolean isLogicCalculator(Block block) {
        return block instanceof BlockLogicCalculator;
    }
}
