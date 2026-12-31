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
        channel.registerMessage(MultiblockProbeMessage.Handler.class, MultiblockProbeMessage.class, 3, Side.SERVER);
        channel.registerMessage(
            MultiblockProbeReplyMessage.Handler.class,
            MultiblockProbeReplyMessage.class,
            4,
            Side.CLIENT);
        channel.registerMessage(MachinePickMessage.Handler.class, MachinePickMessage.class, 5, Side.SERVER);
        channel.registerMessage(StationItemMessage.Handler.class, StationItemMessage.class, 6, Side.SERVER);
        channel.registerMessage(
            MachineOverviewRequestMessage.Handler.class,
            MachineOverviewRequestMessage.class,
            7,
            Side.SERVER);
        channel.registerMessage(
            MachineOverviewReplyMessage.Handler.class,
            MachineOverviewReplyMessage.class,
            8,
            Side.CLIENT);
    }

    public static void sendProbe(int x, int y, int z) {
        if (channel == null) {
            init();
        }
        if (channel != null) {
            channel.sendToServer(new MultiblockProbeMessage(x, y, z));
        }
    }

    public static void sendProbeReply(EntityPlayerMP player, int dimension, int x, int y, int z, String roleId,
        int number, String stateKey) {
        if (player == null) {
            return;
        }
        if (channel == null) {
            init();
        }
        if (channel != null) {
            channel.sendTo(new MultiblockProbeReplyMessage(dimension, x, y, z, roleId, number, stateKey), player);
        }
    }

    public static void sendMachinePick(int x, int y, int z, String machine, String category, EntityPlayer player) {
        if (channel == null) {
            init();
        }
        NetworkMessageGuard.sendToServer(
            channel,
            new MachinePickMessage(x, y, z, machine, category),
            player);
    }

    public static void sendStationItem(int x, int y, int z, int field, NBTTagCompound keyTag, EntityPlayer player) {
        if (channel == null) {
            init();
        }
        NetworkMessageGuard.sendToServer(channel, new StationItemMessage(x, y, z, field, keyTag), player);
    }

    public static void sendMachineOverviewRequest(int x, int y, int z, EntityPlayer player) {
        if (channel == null) {
            init();
        }
        if (channel != null) {
            NetworkMessageGuard.sendToServer(channel, new MachineOverviewRequestMessage(x, y, z), player);
        }
    }

    public static void sendMachineOverviewReply(EntityPlayerMP player, MachineOverviewReplyMessage reply) {
        if (player == null || reply == null) {
            return;
        }
        if (channel == null) {
            init();
        }
        if (channel == null || !NetworkMessageGuard.fits(reply)) {
            return;
        }
        channel.sendTo(reply, player);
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
