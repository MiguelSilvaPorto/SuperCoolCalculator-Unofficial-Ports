package io.github.miguelsilvaporto.sccport.sparks;

import net.minecraft.world.World;

/**
 * The one small class common code calls for a burst: it sanitizes the numbers once more, builds
 * one {@link SparkMessage} and sends it to players within 64 blocks in the same dimension.
 */
public final class Sparks {

    private Sparks() {}

    public static void burst(World world, SparkKind kind, double x, double y, double z, int count, double spreadX,
        double spreadY, double spreadZ, double speed) {
        send(world, kind, x, y, z, count, spreadX, spreadY, spreadZ, speed, 0xFFFFFF, 1.0F, false);
    }

    public static void starBurst(World world, SparkKind kind, double x, double y, double z, int count, double spreadX,
        double spreadY, double spreadZ, double speed) {
        send(world, kind, x, y, z, count, spreadX, spreadY, spreadZ, speed, 0xFFFFFF, 1.0F, true);
    }

    public static void dust(World world, double x, double y, double z, int count, double spreadX, double spreadY,
        double spreadZ, double speed, int rgb, float size) {
        send(world, SparkKind.DUST, x, y, z, count, spreadX, spreadY, spreadZ, speed, rgb, size, false);
    }

    private static void send(World world, SparkKind kind, double x, double y, double z, int count, double spreadX,
        double spreadY, double spreadZ, double speed, int rgb, float size, boolean star) {
        if (world == null || world.isRemote || kind == null || count < 0) {
            return;
        }
        if (!SparkMath.validCoordinate(x) || !SparkMath.validCoordinate(y) || !SparkMath.validCoordinate(z)) {
            return;
        }
        if (!SparkMath.finite(spreadX) || !SparkMath.finite(spreadY)
            || !SparkMath.finite(spreadZ)
            || !SparkMath.finite(speed)
            || speed < 0.0D) {
            return;
        }
        int safeCount = SparkMath.limitCount(count);
        double safeSpreadX = SparkMath.limitSpread(spreadX);
        double safeSpreadY = SparkMath.limitSpread(spreadY);
        double safeSpreadZ = SparkMath.limitSpread(spreadZ);
        double safeSpeed = SparkMath.limitSpeed(speed);
        int safeColor = SparkMath.maskRgb(rgb);
        float safeSize = SparkMath.limitSize(size);
        SparkMessage message = new SparkMessage(
            kind.id,
            x,
            y,
            z,
            safeCount,
            safeSpreadX,
            safeSpreadY,
            safeSpreadZ,
            safeSpeed,
            safeColor,
            safeSize,
            star);
        if (message.isValid()) {
            SparkNetwork.sendToNear(world, message, x, y, z, SparkNetwork.NEARBY_RADIUS);
        }
    }
}
