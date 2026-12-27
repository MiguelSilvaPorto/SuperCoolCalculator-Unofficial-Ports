package io.github.miguelsilvaporto.sccport.breaking;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;

/** Own network channel of the Breaking Calculator package. */
public final class BreakingNetwork {

    public static final int MESSAGE_ACTION = 0;
    public static final int MESSAGE_SYNC = 1;

    private static SimpleNetworkWrapper channel;

    private BreakingNetwork() {}

    public static void init() {
        if (channel != null) {
            return;
        }
        channel = NetworkRegistry.INSTANCE.newSimpleChannel(BreakingMod.MODID);
        channel.registerMessage(
            BreakingActionMessage.Handler.class,
            BreakingActionMessage.class,
            MESSAGE_ACTION,
            Side.SERVER);
        channel
            .registerMessage(BreakingSyncMessage.Handler.class, BreakingSyncMessage.class, MESSAGE_SYNC, Side.CLIENT);
    }

    public static void sendAction(int x, int y, int z, int action, int slot, String entry) {
        if (channel == null) {
            init();
        }
        if (channel != null) {
            try {
                channel.sendToServer(new BreakingActionMessage(x, y, z, action, slot, entry));
            } catch (Throwable ignored) {
                // Missing channel in a test or early client: nothing to send.
            }
        }
    }

    public static void sendSync(EntityPlayerMP player, TileEntityBreakingCalculator tile) {
        if (player == null || tile == null || tile.getWorldObj() == null || tile.getWorldObj().isRemote) {
            return;
        }
        if (channel == null) {
            init();
        }
        if (channel == null) {
            return;
        }
        World world = tile.getWorldObj();
        int dimension = world.provider == null ? 0 : world.provider.dimensionId;
        try {
            channel.sendTo(
                new BreakingSyncMessage(dimension, tile.xCoord, tile.yCoord, tile.zCoord, tile.syncTag()),
                player);
        } catch (Throwable ignored) {
            // A fake or disconnected player has no network channel.
        }
    }
}
