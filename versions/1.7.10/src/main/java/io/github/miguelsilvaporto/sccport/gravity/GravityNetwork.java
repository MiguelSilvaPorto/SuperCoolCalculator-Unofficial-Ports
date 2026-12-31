/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Packet channel of the Gravity Lift and the star gadgets.
 */
package io.github.miguelsilvaporto.sccport.gravity;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;

public final class GravityNetwork {

    private static SimpleNetworkWrapper channel;

    private GravityNetwork() {}

    static void init() {
        channel = NetworkRegistry.INSTANCE.newSimpleChannel(GravityMod.MODID);
        channel.registerMessage(LiftRequestMessage.Handler.class, LiftRequestMessage.class, 0, Side.SERVER);
        channel.registerMessage(LiftRideMessage.Handler.class, LiftRideMessage.class, 1, Side.CLIENT);
        channel.registerMessage(GravityNotices.Handler.class, GravityNotices.class, 2, Side.CLIENT);
    }

    public static void requestRide(int x, int y, int z, boolean up) {
        channel.sendToServer(new LiftRequestMessage(x, y, z, up));
    }

    static void sendRide(EntityPlayer player, LiftRide ride) {
        if (channel != null && player instanceof EntityPlayerMP
            && ((EntityPlayerMP) player).playerNetServerHandler != null) {
            channel.sendTo(new LiftRideMessage(ride), (EntityPlayerMP) player);
        }
    }

    static void sendNotice(EntityPlayerMP player, GravityNotices notice) {
        if (channel != null && player.playerNetServerHandler != null) {
            channel.sendTo(notice, player);
        }
    }
}
