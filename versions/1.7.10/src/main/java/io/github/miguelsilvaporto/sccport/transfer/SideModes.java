/*
 * Logic and values ported from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt for the original files.
 */
package io.github.miguelsilvaporto.sccport.transfer;

import java.util.Arrays;

import net.minecraft.nbt.NBTTagCompound;

/**
 * Per-kind side configuration of the machine in front, mirroring SCC 1.7.3 {@code SideModes}.
 * Face 0..5 follows ForgeDirection order (DOWN, UP, NORTH, SOUTH, WEST, EAST), the same order used
 * by the original for its six directions.
 */
public final class SideModes {

    public static final int ITEMS = 0;
    public static final int FLUIDS = 1;
    public static final int CHEMICALS = 2;
    public static final int TYPES = 3;
    public static final int FACES = 6;

    public static final int AUTO = 0;
    public static final int IN = 1;
    public static final int OUT = 2;
    public static final int BOTH = 3;
    public static final int FUEL = 4;
    public static final int OFF = 5;

    private static final int[] CYCLE = { OFF, IN, OUT, BOTH };

    private final byte[][] modes = new byte[TYPES][FACES];

    public int get(int kind, int face) {
        if (kind < 0 || kind >= TYPES || face < 0 || face >= FACES) {
            return AUTO;
        }
        return modes[kind][face];
    }

    public boolean manual(int kind) {
        if (kind < 0 || kind >= TYPES) {
            return false;
        }
        for (byte mode : modes[kind]) {
            if (mode != AUTO) {
                return true;
            }
        }
        return false;
    }

    public boolean input(int kind, int face) {
        int mode = get(kind, face);
        return mode == IN || mode == BOTH;
    }

    public boolean output(int kind, int face) {
        int mode = get(kind, face);
        return mode == OUT || mode == BOTH;
    }

    public boolean fuel(int kind, int face) {
        return get(kind, face) == FUEL;
    }

    /**
     * Mirrors {@code SideModes.cycle()}: if the kind is still automatic, every face becomes OFF
     * first; then the face moves through OFF, IN, OUT, BOTH (backwards on right-click).
     */
    public void cycle(int kind, int face, boolean backward) {
        if (kind < 0 || kind >= TYPES || face < 0 || face >= FACES) {
            return;
        }
        if (!manual(kind)) {
            Arrays.fill(modes[kind], (byte) OFF);
        }
        modes[kind][face] = (byte) step(modes[kind][face], backward);
    }

    public void cycleAll(int kind, boolean backward) {
        if (kind < 0 || kind >= TYPES) {
            return;
        }
        if (!manual(kind)) {
            Arrays.fill(modes[kind], (byte) OFF);
        }
        for (int face = 0; face < FACES; face++) {
            modes[kind][face] = (byte) step(modes[kind][face], backward);
        }
    }

    public void allOff(int kind) {
        if (kind >= 0 && kind < TYPES) {
            Arrays.fill(modes[kind], (byte) OFF);
        }
    }

    public void reset(int kind) {
        if (kind >= 0 && kind < TYPES) {
            Arrays.fill(modes[kind], (byte) AUTO);
        }
    }

    public void set(int kind, int face, int mode) {
        if (kind < 0 || kind >= TYPES || face < 0 || face >= FACES || mode < AUTO || mode > OFF) {
            return;
        }
        if (!manual(kind) && mode != AUTO) {
            Arrays.fill(modes[kind], (byte) OFF);
        }
        modes[kind][face] = (byte) mode;
    }

    /**
     * Resolves the direction actually used on one face: manual sides decide themselves; automatic
     * sides follow the main mode. Returns null when nothing may move on that face.
     */
    public TransferMode effectiveMode(TransferMode automatic, int kind, int face) {
        if (!manual(kind)) {
            return automatic;
        }
        switch (get(kind, face)) {
            case IN:
                return TransferMode.EXPORT;
            case OUT:
                return TransferMode.IMPORT;
            case BOTH:
                return TransferMode.BOTH;
            default:
                return null;
        }
    }

    public void copyFrom(SideModes other) {
        for (int kind = 0; kind < TYPES; kind++) {
            System.arraycopy(other.modes[kind], 0, modes[kind], 0, FACES);
        }
    }

    /** Saves the 18 bytes only when at least one kind is manual, like SideModes.save(). */
    public void writeToNBT(NBTTagCompound tag, String key) {
        boolean anyManual = false;
        for (int kind = 0; kind < TYPES; kind++) {
            anyManual |= manual(kind);
        }
        if (!anyManual) {
            tag.removeTag(key);
            return;
        }
        byte[] bytes = new byte[TYPES * FACES];
        for (int kind = 0; kind < TYPES; kind++) {
            System.arraycopy(modes[kind], 0, bytes, kind * FACES, FACES);
        }
        tag.setByteArray(key, bytes);
    }

    /**
     * Resets to automatic, then loads an 18-byte array. A missing, wrongly typed or wrong-sized
     * value falls back to automatic for every side; an unknown mode byte becomes AUTO.
     */
    public void readFromNBT(NBTTagCompound tag, String key) {
        for (byte[] row : modes) {
            Arrays.fill(row, (byte) AUTO);
        }
        if (tag == null || !tag.hasKey(key, 7)) {
            return;
        }
        byte[] bytes;
        try {
            bytes = tag.getByteArray(key);
        } catch (RuntimeException e) {
            return;
        }
        if (bytes == null || bytes.length != TYPES * FACES) {
            return;
        }
        for (int kind = 0; kind < TYPES; kind++) {
            for (int face = 0; face < FACES; face++) {
                byte value = bytes[kind * FACES + face];
                modes[kind][face] = (byte) (value >= AUTO && value <= OFF ? value : AUTO);
            }
        }
    }

    private static int step(int current, boolean backward) {
        int index = 0;
        for (int i = 0; i < CYCLE.length; i++) {
            if (CYCLE[i] == current) {
                index = i;
            }
        }
        int next = index + (backward ? -1 : 1);
        return CYCLE[Math.floorMod(next, CYCLE.length)];
    }
}
