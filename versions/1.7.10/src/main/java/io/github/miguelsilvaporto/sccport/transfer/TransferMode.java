/*
 * Logic and values ported from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt for the original files.
 */
package io.github.miguelsilvaporto.sccport.transfer;

/**
 * Direction of the Transfer Calculator. Values and ids match SCC 1.7.3
 * ({@code TransferCalculatorBlockEntity.MODE_IMPORT/MODE_EXPORT/MODE_BOTH}).
 */
public enum TransferMode {

    IMPORT(0),
    EXPORT(1),
    BOTH(2);

    private final int id;

    TransferMode(int id) {
        this.id = id;
    }

    public int id() {
        return id;
    }

    public boolean imports() {
        return this != EXPORT;
    }

    public boolean exports() {
        return this != IMPORT;
    }

    public TransferMode next() {
        return values()[(id + 1) % values().length];
    }

    /** Returns null for an unknown id so callers can fall back to the default (IMPORT). */
    public static TransferMode fromId(int id) {
        for (TransferMode mode : values()) {
            if (mode.id == id) {
                return mode;
            }
        }
        return null;
    }

    public static TransferMode fromIdOrDefault(int id) {
        TransferMode mode = fromId(id);
        return mode == null ? IMPORT : mode;
    }
}
