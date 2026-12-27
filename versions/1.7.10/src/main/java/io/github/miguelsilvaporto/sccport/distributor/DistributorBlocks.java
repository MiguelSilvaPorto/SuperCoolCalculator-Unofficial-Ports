package io.github.miguelsilvaporto.sccport.distributor;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;

import cpw.mods.fml.common.registry.GameRegistry;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** The six distributor blocks and their registration; item fallbacks let tests run before Forge starts. */
public final class DistributorBlocks {

    public static final BlockStellarDistributor[] DISTRIBUTORS = new BlockStellarDistributor[SccTier.values().length];
    private static final Map<SccTier, Item> FALLBACK_ITEMS = new LinkedHashMap<SccTier, Item>();

    static {
        for (SccTier tier : SccTier.values()) {
            DISTRIBUTORS[tier.ordinal()] = new BlockStellarDistributor(tier);
        }
    }

    private DistributorBlocks() {}

    public static BlockStellarDistributor block(SccTier tier) {
        SccTier value = tier == null ? SccTier.BASIC : tier;
        return DISTRIBUTORS[value.ordinal()];
    }

    public static Item item(SccTier tier) {
        SccTier value = tier == null ? SccTier.BASIC : tier;
        BlockStellarDistributor block = block(value);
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
            fallback = new ItemStellarDistributor(block);
            FALLBACK_ITEMS.put(value, fallback);
        }
        return fallback;
    }

    public static void register(CreativeTabs tab) {
        for (SccTier tier : SccTier.values()) {
            BlockStellarDistributor block = block(tier);
            GameRegistry.registerBlock(block, ItemStellarDistributor.class, BlockStellarDistributor.blockName(tier));
            block.setCreativeTab(tab);
            block.setHarvestLevel("pickaxe", 1);
        }
        GameRegistry.registerTileEntity(TileEntityStellarDistributor.class, DistributorMod.MODID + ":stellar_distributor");
    }

    public static boolean isDistributor(Block block) {
        return block instanceof BlockStellarDistributor;
    }
}
