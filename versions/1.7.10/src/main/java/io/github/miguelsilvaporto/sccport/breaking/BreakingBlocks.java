package io.github.miguelsilvaporto.sccport.breaking;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;

import cpw.mods.fml.common.registry.GameRegistry;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** The six Breaking Calculator blocks and their registration; fallback items let tests run before Forge starts. */
public final class BreakingBlocks {

    public static final BlockBreakingCalculator[] BLOCKS = new BlockBreakingCalculator[SccTier.values().length];
    private static final Map<SccTier, Item> FALLBACK_ITEMS = new LinkedHashMap<SccTier, Item>();

    static {
        for (SccTier tier : SccTier.values()) {
            BLOCKS[tier.ordinal()] = new BlockBreakingCalculator(tier);
        }
    }

    private BreakingBlocks() {}

    public static BlockBreakingCalculator block(SccTier tier) {
        SccTier value = tier == null ? SccTier.BASIC : tier;
        return BLOCKS[value.ordinal()];
    }

    public static BlockBreakingCalculator basic() {
        return BLOCKS[SccTier.BASIC.ordinal()];
    }

    public static Item item(SccTier tier) {
        SccTier value = tier == null ? SccTier.BASIC : tier;
        BlockBreakingCalculator block = block(value);
        try {
            Item item = Item.getItemFromBlock(block);
            if (item != null) {
                return item;
            }
        } catch (Throwable ignored) {
            // Not registered yet (tests): use the stable fallback item below.
        }
        Item fallback = FALLBACK_ITEMS.get(value);
        if (fallback == null) {
            fallback = new ItemBreakingCalculator(block);
            FALLBACK_ITEMS.put(value, fallback);
        }
        return fallback;
    }

    public static void register(CreativeTabs tab) {
        for (SccTier tier : SccTier.values()) {
            BlockBreakingCalculator block = block(tier);
            GameRegistry.registerBlock(block, ItemBreakingCalculator.class, BlockBreakingCalculator.blockName(tier));
            block.setCreativeTab(tab);
            block.setHarvestLevel("pickaxe", 1);
        }
        GameRegistry.registerTileEntity(TileEntityBreakingCalculator.class, BreakingMod.MODID + ":breaking_calculator");
    }

    public static boolean isBreakingCalculator(Block block) {
        return block instanceof BlockBreakingCalculator;
    }
}
