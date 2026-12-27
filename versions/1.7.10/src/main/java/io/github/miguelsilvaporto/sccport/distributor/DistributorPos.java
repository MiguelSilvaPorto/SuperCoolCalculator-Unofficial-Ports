package io.github.miguelsilvaporto.sccport.distributor;

/** A dimension and block position, used for links and exclusions of a distributor. */
public final class DistributorPos {

    public final int dim;
    public final int x;
    public final int y;
    public final int z;

    public DistributorPos(int dim, int x, int y, int z) {
        this.dim = dim;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    /** Small stable check sent with window actions so stale rows never touch another block. */
    public int check() {
        int hash = dim;
        hash = hash * 31 + x;
        hash = hash * 31 + y;
        hash = hash * 31 + z;
        hash ^= hash >>> 16;
        return hash & 0xFFFF;
    }

    public long distanceSquared(int x, int y, int z) {
        long dx = (long) this.x - x;
        long dy = (long) this.y - y;
        long dz = (long) this.z - z;
        return dx * dx + dy * dy + dz * dz;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof DistributorPos)) {
            return false;
        }
        DistributorPos other = (DistributorPos) obj;
        return dim == other.dim && x == other.x && y == other.y && z == other.z;
    }

    @Override
    public int hashCode() {
        int hash = dim;
        hash = hash * 31 + x;
        hash = hash * 31 + y;
        hash = hash * 31 + z;
        return hash;
    }

    @Override
    public String toString() {
        return "[" + dim + "] " + x + ", " + y + ", " + z;
    }
}
