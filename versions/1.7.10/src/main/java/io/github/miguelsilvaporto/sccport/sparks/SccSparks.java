package io.github.miguelsilvaporto.sccport.sparks;

import net.minecraft.world.World;

/**
 * Original network/SccSparks: one cyan dust while a controller idles, eight cyan dust and one
 * end rod when a terminal craft finishes. Original DustParticleOptions CYAN (0.373, 0.788,
 * 0.973) size 0.7 becomes RGB 0x5FC9F8 and size 0.7.
 */
public final class SccSparks {

    public static final int CYAN = 0x5FC9F8;
    public static final float DUST_SIZE = 0.7F;

    private SccSparks() {}

    public static void idle(World world, int x, int y, int z) {
        if (world == null || world.isRemote) {
            return;
        }
        double px = x + 0.2D + world.rand.nextDouble() * 0.6D;
        double pz = z + 0.2D + world.rand.nextDouble() * 0.6D;
        Sparks.dust(world, px, y + 1.02D, pz, 1, 0.0D, 0.0D, 0.0D, 0.0D, CYAN, DUST_SIZE);
    }

    public static void done(World world, int x, int y, int z) {
        if (world == null || world.isRemote) {
            return;
        }
        double cx = x + 0.5D;
        double cy = y + 0.9D;
        double cz = z + 0.5D;
        Sparks.dust(world, cx, cy, cz, 8, 0.22D, 0.12D, 0.22D, 0.02D, CYAN, DUST_SIZE);
        Sparks.burst(world, SparkKind.END_ROD, x + 0.5D, y + 1.0D, z + 0.5D, 1, 0.05D, 0.05D, 0.05D, 0.01D);
    }
}
