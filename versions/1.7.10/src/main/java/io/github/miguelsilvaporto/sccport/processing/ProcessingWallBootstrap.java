/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Registration of the six wall processing calculator blocks and their shapeless full<->wall
 * conversion recipes, following the wall transfer calculator bootstrap.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.registry.GameRegistry;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Registers wall_processing_calculator and its tier blocks; called from ProcessingMod.preInit. */
public final class ProcessingWallBootstrap {

    private static final boolean[] REGISTERED = new boolean[1];

    private ProcessingWallBootstrap() {}

    /** Ids of the conversion recipes, for tests and documentation. */
    public static List<String> conversionRecipeNames() {
        List<String> names = new ArrayList<String>();
        for (SccTier tier : SccTier.values()) {
            String suffix = tier == SccTier.BASIC ? "" : "_" + tier.id();
            names.add("wall_processing_calculator" + suffix);
            names.add("processing_calculator" + suffix + "_from_wall");
        }
        return Collections.unmodifiableList(names);
    }

    public static void register() {
        if (REGISTERED[0]) {
            return;
        }
        REGISTERED[0] = true;
        for (SccTier tier : SccTier.values()) {
            BlockWallProcessingCalculator wall = new BlockWallProcessingCalculator(tier);
            wall.setCreativeTab(SccPort.tabStorage);
            GameRegistry
                .registerBlock(wall, ItemWallProcessingCalculator.class, BlockWallProcessingCalculator.blockName(tier));
        }
        for (SccTier tier : SccTier.values()) {
            BlockProcessingCalculator full = BlockProcessingCalculator.forTier(tier);
            BlockWallProcessingCalculator wall = BlockWallProcessingCalculator.forTier(tier);
            if (full == null || wall == null) {
                continue;
            }
            Item fullItem = Item.getItemFromBlock(full);
            Item wallItem = Item.getItemFromBlock(wall);
            if (fullItem == null || wallItem == null) {
                continue;
            }
            GameRegistry.addShapelessRecipe(new ItemStack(wallItem, 1), new ItemStack(fullItem, 1));
            GameRegistry.addShapelessRecipe(new ItemStack(fullItem, 1), new ItemStack(wallItem, 1));
        }
    }
}
