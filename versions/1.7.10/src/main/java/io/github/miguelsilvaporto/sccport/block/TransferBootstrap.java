/*
 * Registration of the extra Transfer Calculator pieces (wall panels and their shapeless
 * conversion recipes) plus the shared order tracker lifecycle. Kept in the block package so
 * SccPort (reserved by another task) does not have to change; CommonProxy.preInit calls it
 * after the full blocks and tile entity are registered.
 */
package io.github.miguelsilvaporto.sccport.block;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.registry.GameRegistry;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.transfer.TransferOrders;

/**
 * Registers the six wall panel blocks (same tile entity and items as the full block, thin panel
 * model) and the original shapeless full↔wall conversion recipes at every tier. Also clears the
 * craft-for-export tracker when a server session stops.
 */
public final class TransferBootstrap {

    private static final boolean[] REGISTERED = new boolean[1];

    private TransferBootstrap() {}

    /** Ids of the shapeless conversion recipes, for tests and documentation. */
    public static List<String> conversionRecipeNames() {
        List<String> names = new ArrayList<String>();
        for (SccTier tier : SccTier.values()) {
            String suffix = tier == SccTier.BASIC ? "" : "_" + tier.id();
            names.add("wall_transfer_calculator" + suffix);
            names.add("transfer_calculator" + suffix + "_from_wall");
        }
        return Collections.unmodifiableList(names);
    }

    /** Called from CommonProxy.preInit after SccPort registered the full transfer calculators. */
    public static void register() {
        if (REGISTERED[0]) {
            return;
        }
        REGISTERED[0] = true;
        for (SccTier tier : SccTier.values()) {
            BlockWallTransferCalculator wall = new BlockWallTransferCalculator(tier);
            wall.setCreativeTab(SccPort.tabStorage);
            GameRegistry
                .registerBlock(wall, ItemWallTransferCalculator.class, BlockWallTransferCalculator.blockName(tier));
        }
        for (SccTier tier : SccTier.values()) {
            BlockTransferCalculator full = BlockTransferCalculator.forTier(tier);
            BlockWallTransferCalculator wall = BlockWallTransferCalculator.forTier(tier);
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
        FMLCommonHandler.instance()
            .bus()
            .register(new Lifecycle());
    }

    /** Resets the shared craft-for-export tracker when a server stops. */
    public static final class Lifecycle {

        @SubscribeEvent
        public void onServerStopping(cpw.mods.fml.common.event.FMLServerStoppingEvent event) {
            TransferOrders.shutdownShared();
        }
    }
}
