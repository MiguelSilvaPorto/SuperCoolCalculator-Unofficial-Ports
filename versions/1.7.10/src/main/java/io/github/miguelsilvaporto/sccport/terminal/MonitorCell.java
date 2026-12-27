/*
 * Part of Super Cool Calculator (Unofficial Port).
 * One monitor cell (standalone block or cable panel) used by walls and interactions, adapted
 * from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), network/MonitorWalls.java and SccParts.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.Objects;

/** Position, host side (-1 standalone or 0..5 cable side), kind and outward facing of one monitor. */
public final class MonitorCell {

    private final int x;
    private final int y;
    private final int z;
    private final int side;
    private final MonitorKind kind;
    private final int facing;

    public MonitorCell(int x, int y, int z, int side, MonitorKind kind, int facing) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.side = side;
        this.kind = kind == null ? MonitorKind.STORAGE : kind;
        this.facing = facing;
    }

    public int x() {
        return x;
    }

    public int y() {
        return y;
    }

    public int z() {
        return z;
    }

    /** -1 for a standalone block, otherwise the cable side 0..5. */
    public int side() {
        return side;
    }

    public MonitorKind kind() {
        return kind;
    }

    public boolean panel() {
        return side >= 0;
    }

    /** Outward face direction in ForgeDirection order (same as metadata/side). */
    public int facing() {
        return facing;
    }

    public MonitorCell move(int facing) {
        return new MonitorCell(
            x + MonitorAccess.offsetX(facing),
            y + MonitorAccess.offsetY(facing),
            z + MonitorAccess.offsetZ(facing),
            side,
            kind,
            this.facing);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof MonitorCell)) {
            return false;
        }
        MonitorCell other = (MonitorCell) obj;
        return x == other.x && y == other.y
            && z == other.z
            && side == other.side
            && facing == other.facing
            && kind == other.kind;
    }

    @Override
    public int hashCode() {
        return Objects.hash(
            Integer.valueOf(x),
            Integer.valueOf(y),
            Integer.valueOf(z),
            Integer.valueOf(side),
            kind,
            Integer.valueOf(facing));
    }

    @Override
    public String toString() {
        return kind.blockName() + "@" + x + "," + y + "," + z + "/" + side + ":" + facing;
    }
}
