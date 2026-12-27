/*
 * Processing Calculator settings, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/ProcessingCalculatorBlockEntity.java defaults and ranges.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import net.minecraft.nbt.NBTTagCompound;

/**
 * Every adjustable setting of the Processing Calculator window. All values are clamped to the
 * limits of the original (batch 1..4096, priority -64..64, fuel keeps 1..64 and 250..64000 mB) and
 * are written to NBT so upgrading, breaking and reloading keep them.
 */
public final class ProcessingSettings {

    public static final int BATCH_MIN = 1;
    public static final int BATCH_MAX = 4096;
    public static final int PRIORITY_MIN = -64;
    public static final int PRIORITY_MAX = 64;
    public static final int FUEL_KEEP_MIN = 1;
    public static final int FUEL_KEEP_MAX = 64;
    public static final int FUEL_FLUID_KEEP_MIN = 250;
    public static final int FUEL_FLUID_KEEP_MAX = 64000;

    public enum LockMode {

        OFF("off"),
        RESULT("result"),
        EMPTY("empty"),
        REDSTONE("redstone");

        private final String id;

        LockMode(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }

        public int idInt() {
            return ordinal();
        }

        public LockMode next() {
            LockMode[] all = values();
            return all[(ordinal() + 1) % all.length];
        }

        public static LockMode byId(String value) {
            if (value == null) {
                return OFF;
            }
            for (LockMode mode : values()) {
                if (mode.id.equalsIgnoreCase(value) || mode.name()
                    .equalsIgnoreCase(value)) {
                    return mode;
                }
            }
            return OFF;
        }

        public static LockMode byInt(int value) {
            LockMode[] all = values();
            return value >= 0 && value < all.length ? all[value] : OFF;
        }
    }

    private boolean autoPull = true;
    private boolean autoDrain = false;
    private int batchMultiplier = 1;
    private int priority = 0;
    private LockMode lockMode = LockMode.OFF;
    private boolean reverseInsert = false;
    private int fuelKeep = 8;
    private int fuelFluidKeep = 1000;

    public boolean autoPull() {
        return autoPull;
    }

    public void setAutoPull(boolean value) {
        autoPull = value;
    }

    public boolean autoDrain() {
        return autoDrain;
    }

    public void setAutoDrain(boolean value) {
        autoDrain = value;
    }

    public int batchMultiplier() {
        return batchMultiplier;
    }

    public void setBatchMultiplier(int value) {
        batchMultiplier = clamp(value, BATCH_MIN, BATCH_MAX);
    }

    public int priority() {
        return priority;
    }

    public void setPriority(int value) {
        priority = clamp(value, PRIORITY_MIN, PRIORITY_MAX);
    }

    public LockMode lockMode() {
        return lockMode;
    }

    public void setLockMode(LockMode value) {
        lockMode = value == null ? LockMode.OFF : value;
    }

    public LockMode cycleLockMode() {
        lockMode = lockMode.next();
        return lockMode;
    }

    public boolean reverseInsert() {
        return reverseInsert;
    }

    public void setReverseInsert(boolean value) {
        reverseInsert = value;
    }

    public int fuelKeep() {
        return fuelKeep;
    }

    public void setFuelKeep(int value) {
        fuelKeep = clamp(value, FUEL_KEEP_MIN, FUEL_KEEP_MAX);
    }

    public int fuelFluidKeep() {
        return fuelFluidKeep;
    }

    public void setFuelFluidKeep(int value) {
        fuelFluidKeep = clamp(value, FUEL_FLUID_KEEP_MIN, FUEL_FLUID_KEEP_MAX);
    }

    public void reset() {
        autoPull = true;
        autoDrain = false;
        batchMultiplier = 1;
        priority = 0;
        lockMode = LockMode.OFF;
        reverseInsert = false;
        fuelKeep = 8;
        fuelFluidKeep = 1000;
    }

    private static int clamp(int value, int min, int max) {
        return value < min ? min : (value > max ? max : value);
    }

    public boolean isDefault() {
        return autoPull && !autoDrain
            && batchMultiplier == 1
            && priority == 0
            && lockMode == LockMode.OFF
            && !reverseInsert
            && fuelKeep == 8
            && fuelFluidKeep == 1000;
    }

    public NBTTagCompound writeToNBT() {
        NBTTagCompound tag = new NBTTagCompound();
        writeToNBT(tag);
        return tag;
    }

    public void writeToNBT(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        tag.setBoolean("autoPull", autoPull);
        tag.setBoolean("autoDrain", autoDrain);
        tag.setInteger("batch", batchMultiplier);
        tag.setInteger("priority", priority);
        tag.setString("lockMode", lockMode.id());
        tag.setBoolean("reverseInsert", reverseInsert);
        tag.setInteger("fuelKeep", fuelKeep);
        tag.setInteger("fuelFluidKeep", fuelFluidKeep);
    }

    public void readFromNBT(NBTTagCompound tag) {
        reset();
        if (tag == null) {
            return;
        }
        if (tag.hasKey("autoPull")) {
            autoPull = tag.getBoolean("autoPull");
        }
        if (tag.hasKey("autoDrain")) {
            autoDrain = tag.getBoolean("autoDrain");
        }
        if (tag.hasKey("batch")) {
            setBatchMultiplier(tag.getInteger("batch"));
        }
        if (tag.hasKey("priority")) {
            setPriority(tag.getInteger("priority"));
        }
        if (tag.hasKey("lockMode")) {
            lockMode = LockMode.byId(tag.getString("lockMode"));
        }
        if (tag.hasKey("reverseInsert")) {
            reverseInsert = tag.getBoolean("reverseInsert");
        }
        if (tag.hasKey("fuelKeep")) {
            setFuelKeep(tag.getInteger("fuelKeep"));
        }
        if (tag.hasKey("fuelFluidKeep")) {
            setFuelFluidKeep(tag.getInteger("fuelFluidKeep"));
        }
    }

    public ProcessingSettings copy() {
        ProcessingSettings copy = new ProcessingSettings();
        copy.readFromNBT(writeToNBT());
        return copy;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ProcessingSettings)) {
            return false;
        }
        return writeToNBT().equals(((ProcessingSettings) other).writeToNBT());
    }

    @Override
    public int hashCode() {
        return writeToNBT().hashCode();
    }
}
