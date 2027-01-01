package io.github.miguelsilvaporto.sccport.jobs;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;

import cpw.mods.fml.common.FMLCommonHandler;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.processing.FurnaceMachineTarget;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Tells other mods what a finished order made for the player who placed it, as if made by hand. Quest books count
 * crafting and smelting this way, and would otherwise never see what the network made.
 */
public final class CraftCredit {

    public static final String TABLE = "minecraft:crafting";
    /** Listeners add these numbers up in plain integers. */
    private static final long MOST = 1L << 20;

    private CraftCredit() {}

    /** The player who placed the order, or null while offline. */
    public static EntityPlayer playerNamed(String name) {
        MinecraftServer server = MinecraftServer.getServer();
        return server == null || server.getConfigurationManager() == null || name == null || name.isEmpty() ? null
            : server.getConfigurationManager()
                .func_152612_a(name);
    }

    /** One step of an order: {@code type} is the table or the machine that did it. */
    public static void made(EntityPlayer player, String type, ItemKey output, long count) {
        boolean table = TABLE.equals(type);
        if (player == null || output == null || count <= 0L || !table && !FurnaceMachineTarget.TYPE.equals(type)) {
            return;
        }
        ItemStack stack = output.toStack((int) Math.min(MOST, count));
        try {
            if (table) {
                // The grid is empty: nothing in it may be taken, given back or worn a second time.
                IInventory grid = new InventoryBasic("scc", false, 9);
                FMLCommonHandler.instance()
                    .firePlayerCraftingEvent(player, stack, grid);
            } else {
                FMLCommonHandler.instance()
                    .firePlayerSmeltedEvent(player, stack);
            }
        } catch (RuntimeException | LinkageError e) {
            SccPort.LOG.warn("Another mod could not take the notice of a finished order", e);
        }
    }

    static long times(long runs, long each) {
        return runs <= 0L || each <= 0L ? 0L : runs > MOST / each ? MOST : runs * each;
    }

    /** What a step made in total. */
    public static void made(EntityPlayer player, String type, ItemKey output, long runs, long each) {
        made(player, type, output, times(runs, each));
    }
}
