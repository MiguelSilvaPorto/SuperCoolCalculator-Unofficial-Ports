package io.github.miguelsilvaporto.sccport.terminal.network;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.NetworkMessageGuard;
import io.github.miguelsilvaporto.sccport.terminal.CraftingGridState;

/** Packet channel of the terminal additions (crafting grid actions and transfers). */
public final class CraftingTerminalNetwork {

    private static SimpleNetworkWrapper channel;

    private CraftingTerminalNetwork() {}

    public static void init() {
        if (channel != null) {
            return;
        }
        channel = NetworkRegistry.INSTANCE.newSimpleChannel("scc_terminals");
        channel.registerMessage(CraftingActionHandler.class, CraftingActionMessage.class, 0, Side.SERVER);
        channel.registerMessage(CraftingTransferHandler.class, CraftingTransferMessage.class, 1, Side.SERVER);
        channel.registerMessage(CraftingGridSyncHandler.class, CraftingGridSyncMessage.class, 2, Side.CLIENT);
        channel.registerMessage(CraftingGridRequestHandler.class, CraftingGridRequestMessage.class, 3, Side.SERVER);
        channel.registerMessage(MonitorSyncHandler.class, MonitorSyncMessage.class, 4, Side.CLIENT);
        channel.registerMessage(MonitorReportRequestHandler.class, MonitorReportRequestMessage.class, 5, Side.SERVER);
        channel.registerMessage(ReservedHandler.class, ReservedMessage.class, 6, Side.CLIENT);
    }

    public static void requestGridSync(int x, int y, int z) {
        SimpleNetworkWrapper active = channel();
        if (active != null) {
            active.sendToServer(new CraftingGridRequestMessage(x, y, z));
        }
    }

    private static SimpleNetworkWrapper channel() {
        if (channel == null) {
            init();
        }
        return channel;
    }

    public static void sendAction(int x, int y, int z, int action, int slot, int button, boolean shift) {
        if (channel == null) {
            init();
        }
        if (channel != null) {
            channel.sendToServer(new CraftingActionMessage(x, y, z, action, slot, button, shift));
        }
    }

    /** The held stack was dragged over these slots of the grid. */
    public static void sendSpread(int x, int y, int z, int slots, int button) {
        SimpleNetworkWrapper active = channel();
        if (active != null) {
            active.sendToServer(CraftingActionMessage.spread(x, y, z, slots, button));
        }
    }

    public static void sendTransfer(int x, int y, int z, ItemStack[] targets, EntityPlayer player) {
        if (channel == null) {
            init();
        }
        NetworkMessageGuard.sendToServer(channel, new CraftingTransferMessage(x, y, z, targets), player);
    }

    public static void requestMonitorReport(int x, int y, int z, int side) {
        if (channel == null) {
            init();
        }
        if (channel != null) {
            channel.sendToServer(new MonitorReportRequestMessage(x, y, z, side));
        }
    }

    public static void sendMonitorSync(EntityPlayerMP player, MonitorSyncMessage message) {
        if (channel == null) {
            init();
        }
        if (channel != null && player != null && message != null) {
            channel.sendTo(message, player);
        }
    }

    public static void sendReserved(EntityPlayerMP player, ReservedMessage message) {
        SimpleNetworkWrapper active = channel();
        if (active != null && player != null) {
            active.sendTo(message, player);
        }
    }

    public static void sendGridSync(EntityPlayerMP player, int x, int y, int z, long revision, ItemStack[] grid,
        ItemStack result, java.util.List<ItemStack> choices) {
        if (channel == null) {
            init();
        }
        if (channel != null && player != null) {
            ItemStack[] copy = new ItemStack[CraftingGridState.SLOTS];
            for (int i = 0; i < copy.length; i++) {
                copy[i] = i < grid.length && grid[i] != null ? grid[i].copy() : null;
            }
            channel.sendTo(new CraftingGridSyncMessage(x, y, z, revision, copy, result, choices), player);
        }
    }
}
