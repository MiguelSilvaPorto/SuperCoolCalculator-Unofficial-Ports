package io.github.miguelsilvaporto.sccport.controller;

import net.minecraft.world.World;

/** Packs a block position and bus side into the original-style site key. */
final class ControllerPos {

    private ControllerPos() {}

    static long pack(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (y & 0xFFF) << 26) | (z & 0x3FFFFFFL);
    }

    static int x(long packed) {
        return (int) (packed >> 38);
    }

    static int y(long packed) {
        return (int) ((packed >> 26) & 0xFFFL);
    }

    static int z(long packed) {
        int z = (int) (packed & 0x3FFFFFFL);
        if ((z & 0x2000000) != 0) {
            z |= ~0x3FFFFFF;
        }
        return z;
    }

    static String key(World world, int x, int y, int z, int side) {
        int dimension = world == null || world.provider == null ? 0 : world.provider.dimensionId;
        return dimension + "@" + pack(x, y, z) + "@" + side;
    }

    static Ref parse(String key) {
        if (key == null) {
            return null;
        }
        String[] parts = key.split("@");
        if (parts.length != 3) {
            return null;
        }
        try {
            int dimension = Integer.parseInt(parts[0]);
            long packed = Long.parseLong(parts[1]);
            int side = Integer.parseInt(parts[2]);
            return new Ref(dimension, x(packed), y(packed), z(packed), side);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    static final class Ref {

        final int dimension;
        final int x;
        final int y;
        final int z;
        final int side;

        Ref(int dimension, int x, int y, int z, int side) {
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
            this.side = side;
        }
    }
}
