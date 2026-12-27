package io.github.miguelsilvaporto.sccport.sparks;

import net.minecraft.world.World;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;

/** Packet registration and the 64-block nearby broadcast used by all sparks. */
public final class SparkNetwork {

    public static final String CHANNEL = "scc_unofficial_sparks";
    public static final double NEARBY_RADIUS = 64.0D;
    private static SimpleNetworkWrapper channel;

    private SparkNetwork() {}

    public static synchronized void init() {
        if (channel != null) {
            return;
        }
        SimpleNetworkWrapper created = NetworkRegistry.INSTANCE.newSimpleChannel(CHANNEL);
        created.registerMessage(SparkMessage.Handler.class, SparkMessage.class, 0, Side.CLIENT);
        created.registerMessage(UpgradeFxMessage.Handler.class, UpgradeFxMessage.class, 1, Side.CLIENT);
        channel = created;
    }

    public static boolean within(double px, double py, double pz, double x, double y, double z, double radius) {
        if (!SparkMath.finite(px) || !SparkMath.finite(py)
            || !SparkMath.finite(pz)
            || !SparkMath.finite(x)
            || !SparkMath.finite(y)
            || !SparkMath.finite(z)
            || !SparkMath.finite(radius)
            || radius < 0.0D) {
            return false;
        }
        double dx = px - x;
        double dy = py - y;
        double dz = pz - z;
        return dx * dx + dy * dy + dz * dz <= radius * radius;
    }

    /** Sends only to players of the same world (same dimension) within {@code radius} blocks. */
    public static void sendToNear(World world, IMessage message, double x, double y, double z, double radius) {
        SimpleNetworkWrapper active = channel;
        if (active == null || world == null || world.isRemote || message == null || world.playerEntities == null) {
            return;
        }
        for (Object each : world.playerEntities) {
            if (!(each instanceof net.minecraft.entity.player.EntityPlayerMP)) {
                continue;
            }
            net.minecraft.entity.player.EntityPlayerMP player = (net.minecraft.entity.player.EntityPlayerMP) each;
            if (player.worldObj != world) {
                continue;
            }
            if (within(player.posX, player.posY, player.posZ, x, y, z, radius)) {
                active.sendTo(message, player);
            }
        }
    }
}
