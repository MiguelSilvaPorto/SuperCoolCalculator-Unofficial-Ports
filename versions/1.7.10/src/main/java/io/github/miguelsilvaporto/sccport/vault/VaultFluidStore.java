package io.github.miguelsilvaporto.sccport.vault;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;

import io.github.miguelsilvaporto.sccport.fluid.FluidKey;
import io.github.miguelsilvaporto.sccport.fluid.FluidStackFactory;

/**
 * Fluid storage of one vault block: at most {@code tanks} distinct fluid+NBT entries, each up to
 * {@code perTank} mB; a negative limit means unlimited (Singularity). Adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), {@code network/SccFluidStore.java}. The network key is the
 * port's {@code fluid.FluidKey} (fluid + NBT), as in the rest of this port.
 */
public final class VaultFluidStore implements IFluidHandler {

    public static final class Entry {

        private final FluidKey key;
        private int amount;

        Entry(FluidKey key, int amount) {
            this.key = key;
            this.amount = amount;
        }

        public FluidKey key() {
            return key;
        }

        public int amount() {
            return amount;
        }
    }

    private int tanks;
    private int perTank;
    private final Runnable changed;
    private final FluidStackFactory stacks;
    private final List<Entry> content = new ArrayList<Entry>();
    private final List<NBTTagCompound> unreadable = new ArrayList<NBTTagCompound>();
    private long version;
    private boolean damaged;

    /** The contents at one moment, made in one short pass; may be read by any thread. */
    static final class Snapshot implements VaultStoreSnapshot {

        private final List<Entry> content;
        private final List<NBTTagCompound> unreadable;
        private final long total;

        Snapshot(List<Entry> content, List<NBTTagCompound> unreadable, long total) {
            this.content = content;
            this.unreadable = unreadable;
            this.total = total;
        }

        @Override
        public long stored() {
            return total;
        }

        @Override
        public NBTTagCompound toTag() {
            NBTTagCompound target = new NBTTagCompound();
            NBTTagList list = new NBTTagList();
            appendRows(list, content, unreadable);
            target.setTag("tanks", list);
            return target;
        }
    }

    public VaultFluidStore(int tanks, int perTank, Runnable changed) {
        this(tanks, perTank, changed, FluidStackFactory.FORGE);
    }

    public VaultFluidStore(int tanks, int perTank, Runnable changed, FluidStackFactory stacks) {
        this.tanks = tanks;
        this.perTank = perTank;
        this.changed = changed == null ? NO_CHANGE : changed;
        this.stacks = stacks == null ? FluidStackFactory.FORGE : stacks;
    }

    private static final Runnable NO_CHANGE = new Runnable() {

        @Override
        public void run() {}
    };

    public void setLimits(int tanks, int perTank) {
        this.tanks = tanks;
        this.perTank = perTank;
    }

    public int tanks() {
        return tanks;
    }

    public int perTank() {
        return perTank;
    }

    public boolean unlimited() {
        return tanks < 0 || perTank < 0;
    }

    private int capacity() {
        return perTank < 0 ? Integer.MAX_VALUE : perTank;
    }

    public int perTankCapacity() {
        return capacity();
    }

    private int maxTanks() {
        return tanks < 0 ? Integer.MAX_VALUE : tanks;
    }

    public int usedTanks() {
        return content.size();
    }

    public long totalAmount() {
        long total = 0L;
        for (Entry entry : content) {
            total = entry.amount > Long.MAX_VALUE - total ? Long.MAX_VALUE : total + entry.amount;
        }
        return total;
    }

    public long amountOf(FluidKey key) {
        if (key == null) {
            return 0L;
        }
        long total = 0L;
        for (Entry entry : content) {
            if (key.equals(entry.key)) {
                total = entry.amount > Long.MAX_VALUE - total ? Long.MAX_VALUE : total + entry.amount;
            }
        }
        return total;
    }

    public long amountOf(FluidStack stack) {
        return amountOf(FluidKey.of(stack));
    }

    public boolean hasUnreadable() {
        return !unreadable.isEmpty();
    }

    public boolean isDamaged() {
        return damaged;
    }

    /** Puts the store into the damaged state: every read and write refuses work from now on. */
    public void markDamaged() {
        damaged = true;
        content.clear();
        unreadable.clear();
        version++;
    }

    public long contentVersion() {
        return version;
    }

    public int kinds() {
        return content.size() + unreadable.size();
    }

    public Snapshot snapshot() {
        List<Entry> entries = new ArrayList<Entry>(content.size());
        for (Entry entry : content) {
            entries.add(new Entry(entry.key, entry.amount));
        }
        List<NBTTagCompound> raw = new ArrayList<NBTTagCompound>(unreadable.size());
        for (NBTTagCompound each : unreadable) {
            raw.add((NBTTagCompound) each.copy());
        }
        return new Snapshot(entries, raw, totalAmount());
    }

    public List<Entry> entries() {
        List<Entry> copy = new ArrayList<Entry>(content.size());
        for (Entry entry : content) {
            copy.add(new Entry(entry.key, entry.amount));
        }
        return Collections.unmodifiableList(copy);
    }

    /** View of the content matching the original {@code getTanks()/getFluidInTank()}. */
    public int getTanks() {
        int max = maxTanks();
        return Math.max(content.size(), Math.min(max, content.size() + (content.size() < max ? 1 : 0)));
    }

    public FluidStack getFluidInTank(int tank) {
        if (tank < 0 || tank >= content.size()) {
            return null;
        }
        return stacks.create(content.get(tank).key, content.get(tank).amount);
    }

    public int getTankCapacity(int tank) {
        return capacity();
    }

    public boolean isFluidValid(int tank, FluidStack stack) {
        return stack != null && stack.getFluid() != null && stack.amount > 0;
    }

    /** Long form used by the network/drain code; returns the accepted mB (long). */
    public long fillKey(FluidKey key, long amount, boolean simulate) {
        if (key == null || amount <= 0L || damaged) {
            return 0L;
        }
        int capacity = capacity();
        long remaining = amount;
        long accepted = 0L;
        for (Entry entry : content) {
            if (remaining <= 0L) {
                break;
            }
            if (!key.equals(entry.key)) {
                continue;
            }
            int space = capacity - entry.amount;
            if (space <= 0) {
                continue;
            }
            int moved = (int) Math.min(space, remaining);
            if (moved <= 0) {
                continue;
            }
            if (!simulate) {
                entry.amount += moved;
            }
            accepted += moved;
            remaining -= moved;
        }
        for (int left = maxTanks() - content.size(); remaining > 0L && left > 0; left--) {
            int moved = (int) Math.min(capacity, remaining);
            if (moved <= 0) {
                break;
            }
            if (!simulate) {
                content.add(new Entry(key, moved));
            }
            accepted += moved;
            remaining -= moved;
        }
        if (!simulate && accepted > 0L) {
            version++;
            changed.run();
        }
        return accepted;
    }

    /** Long form used by the network/drain code; drains matching entries from the end. */
    public long drainKey(FluidKey key, long amount, boolean simulate) {
        if (key == null || amount <= 0L || damaged) {
            return 0L;
        }
        long remaining = amount;
        long removed = 0L;
        for (int i = content.size() - 1; i >= 0 && remaining > 0L; i--) {
            Entry entry = content.get(i);
            if (!key.equals(entry.key)) {
                continue;
            }
            int take = (int) Math.min(remaining, entry.amount);
            if (take <= 0) {
                continue;
            }
            if (!simulate) {
                entry.amount -= take;
                if (entry.amount <= 0) {
                    content.remove(i);
                }
            }
            removed += take;
            remaining -= take;
        }
        if (!simulate && removed > 0L) {
            version++;
            changed.run();
        }
        return removed;
    }

    public void clear() {
        content.clear();
        unreadable.clear();
        version++;
    }

    @Override
    public int fill(ForgeDirection from, FluidStack resource, boolean doFill) {
        if (resource == null || resource.getFluid() == null || resource.amount <= 0) {
            return 0;
        }
        long accepted = fillKey(FluidKey.of(resource), resource.amount, !doFill);
        return (int) Math.min(Integer.MAX_VALUE, accepted);
    }

    @Override
    public FluidStack drain(ForgeDirection from, FluidStack resource, boolean doDrain) {
        if (resource == null || resource.amount <= 0) {
            return null;
        }
        return drainToStack(FluidKey.of(resource), resource.amount, !doDrain);
    }

    @Override
    public FluidStack drain(ForgeDirection from, int maxDrain, boolean doDrain) {
        if (maxDrain <= 0 || content.isEmpty()) {
            return null;
        }
        // Mirrors SccFluidStore.drain(int): take the first entry's identity, drain from the end.
        return drainToStack(content.get(0).key, maxDrain, !doDrain);
    }

    private FluidStack drainToStack(FluidKey key, int max, boolean simulate) {
        if (key == null) {
            return null;
        }
        long removed = drainKey(key, max, simulate);
        if (removed <= 0L) {
            return null;
        }
        return stacks.create(key, (int) Math.min(Integer.MAX_VALUE, removed));
    }

    @Override
    public boolean canFill(ForgeDirection from, Fluid fluid) {
        return fluid != null && maxTanks() > 0;
    }

    @Override
    public boolean canDrain(ForgeDirection from, Fluid fluid) {
        if (fluid == null) {
            return false;
        }
        for (Entry entry : content) {
            if (entry.key.getFluid() == fluid && entry.amount > 0) {
                return true;
            }
        }
        return false;
    }

    @Override
    public FluidTankInfo[] getTankInfo(ForgeDirection from) {
        int count = content.size() + (content.size() < maxTanks() ? 1 : 0);
        FluidTankInfo[] info = new FluidTankInfo[count];
        for (int i = 0; i < content.size(); i++) {
            Entry entry = content.get(i);
            info[i] = new FluidTankInfo(stacks.create(entry.key, entry.amount), capacity());
        }
        if (count > content.size()) {
            info[content.size()] = new FluidTankInfo(null, capacity());
        }
        return info;
    }

    // ---------------------------------------------------------------------------------------
    // NBT: tanks:[FluidStack NBT, ...]; unknown fluids kept verbatim in the same list
    // ---------------------------------------------------------------------------------------

    private static void appendRows(NBTTagList list, List<Entry> content, List<NBTTagCompound> unreadable) {
        for (Entry entry : content) {
            if (entry.amount <= 0) {
                continue;
            }
            NBTTagCompound row = new NBTTagCompound();
            row.setString("FluidName", entry.key.getName());
            row.setInteger("Amount", entry.amount);
            NBTTagCompound tag = entry.key.getTag();
            if (tag != null) {
                row.setTag("Tag", tag);
            }
            list.appendTag(row);
        }
        for (NBTTagCompound raw : unreadable) {
            list.appendTag(raw.copy());
        }
    }

    public void save(NBTTagCompound target) {
        NBTTagList list = new NBTTagList();
        appendRows(list, content, unreadable);
        target.setTag("tanks", list);
    }

    public void load(NBTTagCompound source) {
        content.clear();
        unreadable.clear();
        damaged = false;
        version++;
        if (source == null) {
            return;
        }
        NBTTagList list = source.getTagList("tanks", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound row = list.getCompoundTagAt(i);
            FluidStack stack = stacks.load(row);
            if (stack == null || stack.getFluid() == null) {
                String name = row.getString("FluidName");
                if (name != null && !name.isEmpty()) {
                    unreadable.add((NBTTagCompound) row.copy());
                }
                continue;
            }
            if (stack.amount <= 0) {
                continue;
            }
            content.add(new Entry(FluidKey.of(stack), stack.amount));
        }
    }

    /**
     * Splits the fluid store into item-tag-sized parts when many fluids would exceed the 1.7.10
     * compressed-NBT short length.
     */
    public List<NBTTagCompound> splitStore(int maxCompressedBytes) {
        NBTTagCompound full = new NBTTagCompound();
        save(full);
        List<NBTTagCompound> parts = new ArrayList<NBTTagCompound>();
        if (wrappedCompressedSize(full) <= maxCompressedBytes) {
            parts.add(full);
            return parts;
        }
        NBTTagList rows = new NBTTagList();
        NBTTagList fullRows = full.getTagList("tanks", 10);
        for (int i = 0; i < fullRows.tagCount(); i++) {
            NBTTagCompound row = fullRows.getCompoundTagAt(i);
            NBTTagList candidate = new NBTTagList();
            for (int j = 0; j < rows.tagCount(); j++) {
                candidate.appendTag(
                    rows.getCompoundTagAt(j)
                        .copy());
            }
            candidate.appendTag(row.copy());
            NBTTagCompound probe = new NBTTagCompound();
            probe.setTag("tanks", candidate);
            if (rows.tagCount() > 0 && wrappedCompressedSize(probe) > maxCompressedBytes) {
                NBTTagCompound part = new NBTTagCompound();
                part.setTag("tanks", rows);
                parts.add(part);
                rows = new NBTTagList();
            }
            rows.appendTag(row.copy());
        }
        if (rows.tagCount() > 0) {
            NBTTagCompound part = new NBTTagCompound();
            part.setTag("tanks", rows);
            parts.add(part);
        }
        return parts;
    }

    private static int wrappedCompressedSize(NBTTagCompound store) {
        NBTTagCompound wrapper = new NBTTagCompound();
        wrapper.setTag("BlockEntityTag", store);
        try {
            return CompressedStreamTools.compress(wrapper).length;
        } catch (IOException e) {
            return Integer.MAX_VALUE;
        }
    }
}
