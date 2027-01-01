/*
 * Part of Super Cool Calculator (Unofficial Port).
 * A linked block of a Processing Calculator used by own-recipe flow targets, adapted from
 * Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/AdvancedProcessingCalculatorBlockEntity.java (Port).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import net.minecraft.nbt.NBTTagCompound;

/** One linked block offset from the calculator with a side and an input/output mode. */
public final class CustomPort {

    public static final int MODE_IN = 1;
    public static final int MODE_OUT = 2;
    public static final int MODE_BOTH = 3;
    public static final int MODE_FUEL = 4;

    private final int dx;
    private final int dy;
    private final int dz;
    private int face;
    private int mode;

    public CustomPort(int dx, int dy, int dz, int face, int mode) {
        this.dx = dx;
        this.dy = dy;
        this.dz = dz;
        this.face = face;
        this.mode = normalizeMode(mode);
    }

    public static int normalizeMode(int mode) {
        if (mode == MODE_IN || mode == MODE_OUT || mode == MODE_FUEL) {
            return mode;
        }
        return MODE_BOTH;
    }

    public int dx() {
        return dx;
    }

    public int dy() {
        return dy;
    }

    public int dz() {
        return dz;
    }

    public int face() {
        return face;
    }

    public void setFace(int face) {
        this.face = face;
    }

    public int mode() {
        return mode;
    }

    public void setMode(int mode) {
        this.mode = normalizeMode(mode);
    }

    public boolean input() {
        return mode == MODE_IN || mode == MODE_BOTH;
    }

    public boolean output() {
        return mode == MODE_OUT || mode == MODE_BOTH;
    }

    public boolean fuel() {
        return mode == MODE_FUEL;
    }

    public boolean sameOffset(int x, int y, int z) {
        return dx == x && dy == y && dz == z;
    }

    /**
     * Next state of an existing port when the link action is used again: write mode first,
     * then both, then remove (null) after the fuel mode. A new port usually starts in BOTH.
     */
    public CustomPort next() {
        switch (mode) {
            case MODE_BOTH:
                return new CustomPort(dx, dy, dz, face, MODE_IN);
            case MODE_IN:
                return new CustomPort(dx, dy, dz, face, MODE_OUT);
            case MODE_OUT:
                return new CustomPort(dx, dy, dz, face, MODE_FUEL);
            default:
                return null;
        }
    }

    public NBTTagCompound writeToNBT() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("x", dx);
        tag.setInteger("y", dy);
        tag.setInteger("z", dz);
        tag.setInteger("face", face);
        tag.setInteger("mode", mode);
        return tag;
    }

    public static CustomPort readFromNBT(NBTTagCompound tag) {
        if (tag == null) {
            return null;
        }
        int dx = tag.getInteger("x");
        int dy = tag.getInteger("y");
        int dz = tag.getInteger("z");
        if (Math.abs(dx) > 16 || Math.abs(dy) > 16 || Math.abs(dz) > 16 || dx == 0 && dy == 0 && dz == 0) {
            return null;
        }
        int face = tag.getInteger("face");
        if (face < 0 || face > 5) {
            face = 1;
        }
        return new CustomPort(dx, dy, dz, face, tag.getInteger("mode"));
    }
}
