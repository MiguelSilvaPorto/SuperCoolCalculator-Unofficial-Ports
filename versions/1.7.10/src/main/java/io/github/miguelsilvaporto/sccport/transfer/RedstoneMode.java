/*
 * Logic and values ported from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt for the original files.
 */
package io.github.miguelsilvaporto.sccport.transfer;

/** Redstone rule of the Transfer Calculator (SCC 1.7.3 REDSTONE_IGNORE/HIGH/LOW). */
public enum RedstoneMode {

    IGNORE(0),
    HIGH(1),
    LOW(2);

    private final int id;

    RedstoneMode(int id) {
        this.id = id;
    }

    public int id() {
        return id;
    }

    public boolean allows(boolean powered) {
        switch (this) {
            case HIGH:
                return powered;
            case LOW:
                return !powered;
            default:
                return true;
        }
    }

    public RedstoneMode next() {
        return values()[(id + 1) % values().length];
    }

    /** Returns null for an unknown id so callers can fall back to the default (IGNORE). */
    public static RedstoneMode fromId(int id) {
        for (RedstoneMode mode : values()) {
            if (mode.id == id) {
                return mode;
            }
        }
        return null;
    }

    public static RedstoneMode fromIdOrDefault(int id) {
        RedstoneMode mode = fromId(id);
        return mode == null ? IGNORE : mode;
    }
}
