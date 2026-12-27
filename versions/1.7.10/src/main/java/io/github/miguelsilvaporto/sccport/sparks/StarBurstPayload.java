package io.github.miguelsilvaporto.sccport.sparks;

import net.minecraft.world.World;

/**
 * Original StarBurstPayload kinds 0..4 as a pure table, plus the server sender. Each emission
 * becomes one SparkMessage (the 1.21 emit distribution: Gaussian offset and velocity).
 */
public final class StarBurstPayload {

    public static final int HARVESTER_FORMED = 0;
    public static final int FORGE_FORMED = 1;
    public static final int FORGE_DONE = 2;
    public static final int SUPERNOVA = 3;
    public static final int COLLAPSE = 4;

    /**
     * One emit() call of the original StarBurstPayload.handle switch: particle kind, vertical
     * offset added to the payload y, count, Gaussian spread (x,y,z) and Gaussian speed.
     */
    public static final class Emission {

        public final SparkKind kind;
        public final double offsetY;
        public final int count;
        public final double spreadX;
        public final double spreadY;
        public final double spreadZ;
        public final double speed;

        public Emission(SparkKind kind, double offsetY, int count, double spreadX, double spreadY, double spreadZ,
            double speed) {
            this.kind = kind;
            this.offsetY = offsetY;
            this.count = count;
            this.spreadX = spreadX;
            this.spreadY = spreadY;
            this.spreadZ = spreadZ;
            this.speed = speed;
        }
    }

    private static final Emission[] HARVESTER_FORMED_EMISSIONS = {
        new Emission(SparkKind.END_ROD, 0.0D, 24, 0.3D, 1.0D, 0.3D, 0.02D) };

    private static final Emission[] FORGE_FORMED_EMISSIONS = {
        new Emission(SparkKind.ELECTRIC_SPARK, 0.0D, 60, 1.2D, 0.3D, 1.2D, 0.05D),
        new Emission(SparkKind.END_ROD, 0.6D, 30, 0.8D, 0.6D, 0.8D, 0.02D) };

    private static final Emission[] FORGE_DONE_EMISSIONS = {
        new Emission(SparkKind.END_ROD, 0.0D, 24, 0.15D, 0.15D, 0.15D, 0.12D) };

    private static final Emission[] SUPERNOVA_EMISSIONS = {
        new Emission(SparkKind.FLASH, 0.0D, 1, 0.0D, 0.0D, 0.0D, 0.0D),
        new Emission(SparkKind.END_ROD, 0.0D, 80, 0.2D, 0.2D, 0.2D, 0.35D),
        new Emission(SparkKind.EXPLOSION, 0.0D, 1, 0.0D, 0.0D, 0.0D, 0.0D) };

    private static final Emission[] COLLAPSE_EMISSIONS = {
        new Emission(SparkKind.REVERSE_PORTAL, 0.0D, 120, 1.2D, 1.2D, 1.2D, 0.02D),
        new Emission(SparkKind.LARGE_SMOKE, 0.0D, 40, 0.3D, 0.2D, 0.3D, 0.12D),
        new Emission(SparkKind.SQUID_INK, 0.0D, 20, 0.2D, 0.2D, 0.2D, 0.15D) };

    private StarBurstPayload() {}

    /** Same default as the original switch: kind 2 is also the default branch. */
    public static Emission[] emissions(int kind) {
        switch (kind) {
            case HARVESTER_FORMED:
                return HARVESTER_FORMED_EMISSIONS;
            case FORGE_FORMED:
                return FORGE_FORMED_EMISSIONS;
            case SUPERNOVA:
                return SUPERNOVA_EMISSIONS;
            case COLLAPSE:
                return COLLAPSE_EMISSIONS;
            case FORGE_DONE:
            default:
                return FORGE_DONE_EMISSIONS;
        }
    }

    public static boolean isKnownKind(int kind) {
        return kind >= HARVESTER_FORMED && kind <= COLLAPSE;
    }

    /** Sends every emission of a burst kind as a star-animation burst to players within 64 blocks. */
    public static void send(World world, double x, double y, double z, int kind) {
        if (world == null || world.isRemote) {
            return;
        }
        int resolved = isKnownKind(kind) ? kind : FORGE_DONE;
        Emission[] list = emissions(resolved);
        for (Emission emission : list) {
            Sparks.starBurst(
                world,
                emission.kind,
                x,
                y + emission.offsetY,
                z,
                emission.count,
                emission.spreadX,
                emission.spreadY,
                emission.spreadZ,
                emission.speed);
        }
    }
}
