package io.github.miguelsilvaporto.sccport.transfer;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.NetworkMessageGuard;
import io.github.miguelsilvaporto.sccport.block.TileEntityTransferCalculator;

/** Network channel of the Transfer Calculator window actions and snapshots. */
public final class TransferCalculatorNetwork {

    private static SimpleNetworkWrapper channel;

    private TransferCalculatorNetwork() {}

    public static void init() {
        if (channel != null) {
            return;
        }
        channel = NetworkRegistry.INSTANCE.newSimpleChannel("scc_transfer");
        channel.registerMessage(TransferActionMessage.Handler.class, TransferActionMessage.class, 0, Side.SERVER);
        channel.registerMessage(TransferSyncMessage.Handler.class, TransferSyncMessage.class, 1, Side.CLIENT);
    }

    public static void sendAction(int x, int y, int z, int action, int a, int b, int c, ItemStack stack,
        EntityPlayer player) {
        if (channel == null) {
            init();
        }
        NetworkMessageGuard.sendToServer(channel, new TransferActionMessage(x, y, z, action, a, b, c, stack), player);
    }

    public static void sendSync(EntityPlayerMP player, TileEntityTransferCalculator tile, int side) {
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
        channel.sendTo(
            new TransferSyncMessage(dimension, tile.xCoord, tile.yCoord, tile.zCoord, side, tile.syncTag()),
            player);
    }
}
