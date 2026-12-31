package io.github.miguelsilvaporto.sccport.vault;

import net.minecraft.nbt.NBTTagCompound;

/**
 * Energy store of one vault block, in FE (1 RF = 1 FE). Adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), {@code network/SccEnergyStore.java}, including the int getters used by RF.
 */
public final class VaultEnergyStore {

    private long capacity;
    private long stored;
    private final Runnable changed;
    private long version;
    private boolean damaged;

    /** The contents at one moment, safe to write on another thread. */
    static final class Snapshot implements VaultStoreSnapshot {

        private final long stored;

        Snapshot(long stored) {
            this.stored = stored;
        }

        @Override
        public long stored() {
            return stored;
        }

        @Override
        public NBTTagCompound toTag() {
            NBTTagCompound target = new NBTTagCompound();
            target.setLong("fe", stored);
            return target;
        }
    }

    public VaultEnergyStore(long capacity, Runnable changed) {
        this.capacity = capacity;
        this.changed = changed == null ? NO_CHANGE : changed;
    }

    private static final Runnable NO_CHANGE = new Runnable() {

        @Override
        public void run() {}
    };

    public void setCapacity(long capacity) {
        this.capacity = capacity;
    }

    public boolean unlimited() {
        return capacity < 0L;
    }

    public long storedExact() {
        return stored;
    }

    public boolean isDamaged() {
        return damaged;
    }

    public void markDamaged() {
        damaged = true;
        stored = 0L;
        version++;
    }

    public long contentVersion() {
        return version;
    }

    public int kinds() {
        return stored > 0L || damaged ? 1 : 0;
    }

    public Snapshot snapshot() {
        return new Snapshot(stored);
    }

    public long capacityExact() {
        return capacity < 0L ? Long.MAX_VALUE : capacity;
    }

    public long room() {
        if (capacity < 0L) {
            return Long.MAX_VALUE - stored;
        }
        return Math.max(0L, capacity - stored);
    }

    /** Adds up to {@code amount} FE; {@code simulate} leaves the store unchanged. */
    public long give(long amount, boolean simulate) {
        if (amount <= 0L || damaged) {
            return 0L;
        }
        long accepted = Math.min(amount, room());
        if (accepted <= 0L) {
            return 0L;
        }
        if (!simulate) {
            stored += accepted;
            version++;
            changed.run();
        }
        return accepted;
    }

    /** Removes up to {@code amount} FE; {@code simulate} leaves the store unchanged. */
    public long take(long amount, boolean simulate) {
        if (amount <= 0L || damaged) {
            return 0L;
        }
        long taken = Math.min(amount, stored);
        if (taken <= 0L) {
            return 0L;
        }
        if (!simulate) {
            stored -= taken;
            version++;
            changed.run();
        }
        return taken;
    }

    public int receiveEnergy(int maxReceive, boolean simulate) {
        return (int) give(maxReceive, simulate);
    }

    public int extractEnergy(int maxExtract, boolean simulate) {
        return (int) take(maxExtract, simulate);
    }

    public int getEnergyStored() {
        if (capacityExact() <= Integer.MAX_VALUE) {
            return (int) Math.min(Integer.MAX_VALUE, stored);
        }
        // Exact rule of SccEnergyStore.getEnergyStored() for capacities above int range.
        long half = 1073741823L;
        long room = Math.min(Integer.MAX_VALUE, room());
        return (int) Math.max(Integer.MAX_VALUE - room, Math.min(stored, half));
    }

    public int getMaxEnergyStored() {
        return (int) Math.min(Integer.MAX_VALUE, capacityExact());
    }

    public boolean canExtract() {
        return true;
    }

    public boolean canReceive() {
        return true;
    }

    public void save(NBTTagCompound target) {
        target.setLong("fe", stored);
    }

    public void load(NBTTagCompound source) {
        damaged = false;
        version++;
        if (source == null) {
            stored = 0L;
            return;
        }
        byte type = source.func_150299_b("fe");
        long value = 0L;
        if (type == 4) {
            value = source.getLong("fe");
        } else if (type == 3) {
            value = source.getInteger("fe");
        }
        stored = Math.max(0L, value);
    }
}
