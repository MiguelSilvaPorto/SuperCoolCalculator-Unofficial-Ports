package io.github.miguelsilvaporto.sccport.gear;

/**
 * Placement rule of the drill Starlight module, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), ModuleEvents.light: at the feet when that block is air, otherwise one block up;
 * only in the dark (combined light level below 7).
 */
public final class GearLight {

    public static final int DARK_BELOW = 7;

    public static final class Spot {

        public final int x;
        public final int y;
        public final int z;

        public Spot(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof Spot)) {
                return false;
            }
            Spot other = (Spot) obj;
            return x == other.x && y == other.y && z == other.z;
        }

        @Override
        public int hashCode() {
            int result = x;
            result = 31 * result + y;
            result = 31 * result + z;
            return result;
        }
    }

    public interface WorldView {

        boolean isAir(int x, int y, int z);

        int light(int x, int y, int z);
    }

    private GearLight() {}

    public static Spot find(WorldView world, int x, int feetY, int z) {
        if (world == null) {
            return null;
        }
        int y = world.isAir(x, feetY, z) ? feetY : feetY + 1;
        if (!world.isAir(x, y, z)) {
            return null;
        }
        if (world.light(x, y, z) >= DARK_BELOW) {
            return null;
        }
        return new Spot(x, y, z);
    }
}
