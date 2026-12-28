/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Network channel of the Processing Calculator window actions and snapshots.
 */
package io.github.miguelsilvaporto.sccport.processing;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.NetworkMessageGuard;

/** Network channel of the Processing Calculator window actions and snapshots. */
public final class ProcessingNetwork {

    private static SimpleNetworkWrapper channel;

    private ProcessingNetwork() {}

    public static void init() {
        if (channel != null) {
            return;
        }
        channel = NetworkRegistry.INSTANCE.newSimpleChannel("scc_processing");
        channel.registerMessage(ProcessingActionMessage.Handler.class, ProcessingActionMessage.class, 0, Side.SERVER);
        channel.registerMessage(ProcessingSyncMessage.Handler.class, ProcessingSyncMessage.class, 1, Side.CLIENT);
        channel.registerMessage(CustomRecipeMessage.Handler.class, CustomRecipeMessage.class, 2, Side.SERVER);
    }

    public static void sendCustomRecipe(int x, int y, int z, int slot, NBTTagCompound recipe, EntityPlayer player) {
        if (channel == null) {
            init();
        }
        NetworkMessageGuard.sendToServer(channel, new CustomRecipeMessage(x, y, z, slot, recipe), player);
    }

    public static void sendAction(int x, int y, int z, int action, int a, int b, int c) {
        if (channel == null) {
            init();
        }
        if (channel != null) {
            channel.sendToServer(new ProcessingActionMessage(x, y, z, action, a, b, c));
        }
    }

    public static void sendSync(EntityPlayerMP player, TileEntityProcessingCalculator tile) {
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
            new ProcessingSyncMessage(dimension, tile.xCoord, tile.yCoord, tile.zCoord, tile.syncTag()),
            player);
    }
}
