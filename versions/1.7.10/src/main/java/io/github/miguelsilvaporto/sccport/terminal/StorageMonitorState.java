/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Storage Monitor watched item/fluid state, rate window and wall settings adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), network/StorageMonitorBlockEntity.java and MonitorWalls.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.Arrays;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;

/**
 * Watch, count, rate and wall settings of a Storage Monitor. This is the piece that lives in the
 * tile entity or cable panel and is sent to clients; the network itself is only read live.
 */
public final class StorageMonitorState implements MonitorWalls.Shared {

    public static final int SAMPLE_TICKS = 20;
    public static final int RATE_WINDOW = 60;

    private ItemStack watched;
    private String fluidName = "";
    private NBTTagCompound fluidTag;
    private transient TerminalFluidKey cachedFluid;
    private long count;
    private long reserved;
    private long rate;
    private boolean rateReady;
    private boolean display3d;
    private final MonitorWallSync wallSync = new MonitorWallSync();

    // runtime only; never saved, reset on read so a client update keeps its flash/animation
    private transient final long[] deltas = new long[RATE_WINDOW];
    private transient int deltaAt;
    private transient boolean sampled;
    private transient final MonitorFlash flash = new MonitorFlash();
    private transient final MonitorSyncTracker sync = new MonitorSyncTracker();
    transient int cooldown;
    transient int syncRetry;

    public StorageMonitorState() {}

    public StorageMonitorState(ItemStack watched) {
        setWatched(watched);
    }

    public ItemStack watched() {
        if (watched == null || watched.getItem() == null || watched.stackSize <= 0) {
            return null;
        }
        ItemStack copy = watched.copy();
        copy.stackSize = 1;
        return copy;
    }

    public boolean hasWatched() {
        return watched != null && watched.getItem() != null;
    }

    public ItemKey watchedKey() {
        ItemStack stack = watched();
        return stack == null ? null : ItemKey.of(stack);
    }

    public void setWatched(ItemStack stack) {
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            boolean changed = hasWatched() || fluidMode();
            watched = null;
            fluidName = "";
            fluidTag = null;
            cachedFluid = null;
            if (changed) {
                resetWatchData();
            }
            return;
        }
        ItemStack copy = stack.copy();
        copy.stackSize = 1;
        ItemKey next = ItemKey.of(copy);
        if (next != null && next.equals(watchedKey()) && !fluidMode()) {
            return;
        }
        watched = copy;
        fluidName = "";
        fluidTag = null;
        cachedFluid = null;
        resetWatchData();
    }

    public void clear() {
        watched = null;
        fluidName = "";
        fluidTag = null;
        cachedFluid = null;
        resetWatchData();
    }

    public TerminalFluidKey watchedFluid() {
        if (cachedFluid != null) {
            return cachedFluid;
        }
        if (fluidName == null || fluidName.isEmpty()) {
            return null;
        }
        Fluid fluid = resolveFluid(fluidName);
        if (fluid == null) {
            return null;
        }
        cachedFluid = TerminalFluidKey.of(fluid, fluidTag == null ? null : (NBTTagCompound) fluidTag.copy());
        return cachedFluid;
    }

    public boolean fluidMode() {
        return fluidName != null && !fluidName.isEmpty();
    }

    public void setWatchedFluid(TerminalFluidKey fluid) {
        if (fluid == null || fluid.getFluid() == null) {
            if (hasWatched() || fluidMode()) {
                watched = null;
                fluidName = "";
                fluidTag = null;
                cachedFluid = null;
                resetWatchData();
            }
            return;
        }
        TerminalFluidKey current = watchedFluid();
        if (!hasWatched() && fluid.equals(current)) {
            return;
        }
        watched = null;
        fluidName = fluidNameOf(fluid.getFluid());
        fluidTag = fluid.getTag();
        cachedFluid = fluid;
        resetWatchData();
    }

    public void setWatchedFluid(Fluid fluid) {
        setWatchedFluid(fluid == null ? null : TerminalFluidKey.of(fluid));
    }

    public boolean hasWatch() {
        return hasWatched() || fluidMode();
    }

    private void resetWatchData() {
        count = 0L;
        reserved = 0L;
        rate = 0L;
        rateReady = false;
        sampled = false;
        deltaAt = 0;
        cooldown = 0;
        Arrays.fill(deltas, 0L);
    }

    public long count() {
        return count;
    }

    public void setCount(long value) {
        count = Math.max(0L, value);
    }

    public long reserved() {
        return reserved;
    }

    public void setReserved(long value) {
        reserved = Math.max(0L, value);
    }

    public long rate() {
        return rate;
    }

    public boolean rateReady() {
        return rateReady;
    }

    public boolean display3d() {
        return display3d;
    }

    public void setDisplay3d(boolean value) {
        display3d = value;
    }

    public MonitorFlash flash() {
        return flash;
    }

    public MonitorSyncTracker syncTracker() {
        return sync;
    }

    public boolean sampled() {
        return sampled;
    }

    public void markSampled() {
        sampled = true;
    }

    /** Adds one 20-tick sample delta to the 60-sample rate window. */
    public void noteDelta(long delta) {
        deltas[deltaAt] = delta;
        deltaAt = (deltaAt + 1) % RATE_WINDOW;
        if (deltaAt == 0) {
            rateReady = true;
        }
        long sum = 0L;
        for (long value : deltas) {
            sum = saturatedAdd(sum, value);
        }
        rate = sum;
    }

    private static long saturatedAdd(long a, long b) {
        long sum = a + b;
        if (b > 0L && sum < a || b < 0L && sum > a) {
            return b > 0L ? Long.MAX_VALUE : Long.MIN_VALUE;
        }
        return sum;
    }

    static String fluidNameOf(Fluid fluid) {
        if (fluid == null) {
            return "";
        }
        String name = null;
        try {
            name = FluidRegistry.getFluidName(fluid);
        } catch (RuntimeException e) {
            name = null;
        } catch (LinkageError e) {
            name = null;
        }
        if (name != null && !name.isEmpty()) {
            return name;
        }
        String fallback = fluid.getName();
        return fallback == null ? "" : fallback;
    }

    static Fluid resolveFluid(String name) {
        if (name == null || name.isEmpty()) {
            return null;
        }
        try {
            return FluidRegistry.getFluid(name);
        } catch (RuntimeException e) {
            return null;
        } catch (LinkageError e) {
            return null;
        }
    }

    public static String fluidAmount(long amount) {
        return MonitorNumbers.fluidAmount(amount);
    }

    // ---------------------------------------------------------------------------------------
    // Saving and syncing
    // ---------------------------------------------------------------------------------------

    /** Writes everything the face displays, without wall bookkeeping; used for the sync packet. */
    public NBTTagCompound displayTag() {
        NBTTagCompound tag = new NBTTagCompound();
        writeDisplayToNBT(tag);
        return tag;
    }

    public void writeDisplayToNBT(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        if (hasWatched()) {
            NBTTagCompound stackTag = new NBTTagCompound();
            watched().writeToNBT(stackTag);
            tag.setTag("Watched", stackTag);
        }
        if (fluidMode()) {
            tag.setString("Fluid", fluidName);
            if (fluidTag != null) {
                tag.setTag("FluidTag", (NBTTagCompound) fluidTag.copy());
            }
        }
        if (count != 0L) {
            tag.setLong("Count", count);
        }
        if (reserved != 0L) {
            tag.setLong("Reserved", reserved);
        }
        if (rate != 0L) {
            tag.setLong("Rate", rate);
        }
        if (rateReady) {
            tag.setBoolean("RateReady", true);
        }
        if (display3d) {
            tag.setBoolean("Display3d", true);
        }
    }

    /** Applies a display packet without touching the transient flash and wall bookkeeping. */
    public void readDisplayFromNBT(NBTTagCompound tag) {
        watched = null;
        fluidName = "";
        fluidTag = null;
        cachedFluid = null;
        count = 0L;
        reserved = 0L;
        rate = 0L;
        rateReady = false;
        display3d = false;
        if (tag == null) {
            return;
        }
        if (tag.hasKey("Watched", 10)) {
            try {
                ItemStack loaded = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("Watched"));
                if (loaded != null && loaded.getItem() != null && loaded.stackSize > 0) {
                    loaded.stackSize = 1;
                    watched = loaded;
                }
            } catch (RuntimeException ignored) {
                watched = null;
            }
        }
        String name = tag.getString("Fluid");
        if (!name.isEmpty()) {
            boolean hasFluid = tag.hasKey("FluidTag", 10);
            fluidName = name;
            fluidTag = hasFluid ? (NBTTagCompound) tag.getCompoundTag("FluidTag")
                .copy() : null;
            Fluid resolved = resolveFluid(name);
            cachedFluid = resolved == null ? null : TerminalFluidKey.of(resolved, fluidTag);
        }
        count = Math.max(0L, tag.getLong("Count"));
        reserved = Math.max(0L, tag.getLong("Reserved"));
        rate = tag.getLong("Rate");
        rateReady = tag.getBoolean("RateReady");
        display3d = tag.getBoolean("Display3d");
    }

    public void writeToNBT(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        writeDisplayToNBT(tag);
        wallSync.save(tag);
    }

    public void readFromNBT(NBTTagCompound tag) {
        readDisplayFromNBT(tag);
        wallSync.load(tag);
        sampled = false;
        deltaAt = 0;
        Arrays.fill(deltas, 0L);
        flash.reset();
        sync.reset();
    }

    // ---------------------------------------------------------------------------------------
    // Wall settings
    // ---------------------------------------------------------------------------------------

    @Override
    public NBTTagCompound wallSettings() {
        NBTTagCompound tag = new NBTTagCompound();
        if (hasWatched()) {
            NBTTagCompound stackTag = new NBTTagCompound();
            watched().writeToNBT(stackTag);
            tag.setTag("Watched", stackTag);
        } else if (fluidMode()) {
            tag.setString("Fluid", fluidName);
            if (fluidTag != null) {
                tag.setTag("FluidTag", (NBTTagCompound) fluidTag.copy());
            }
        }
        if (display3d) {
            tag.setBoolean("Display3d", true);
        }
        return tag;
    }

    @Override
    public void applyWallSettings(NBTTagCompound tag) {
        NBTTagCompound source = tag == null ? new NBTTagCompound() : tag;
        if (source.hasKey("Watched", 10)) {
            try {
                ItemStack stack = ItemStack.loadItemStackFromNBT(source.getCompoundTag("Watched"));
                if (stack != null && stack.getItem() != null) {
                    setWatched(stack);
                }
            } catch (RuntimeException ignored) {
                // leave the watch as it is
            }
        } else if (!source.getString("Fluid")
            .isEmpty()) {
                String name = source.getString("Fluid");
                NBTTagCompound fluidData = source.hasKey("FluidTag", 10)
                    ? (NBTTagCompound) source.getCompoundTag("FluidTag")
                        .copy()
                    : null;
                Fluid fluid = resolveFluid(name);
                TerminalFluidKey key = fluid == null ? null : TerminalFluidKey.of(fluid, fluidData);
                boolean sameRaw = !hasWatched() && name.equals(fluidName)
                    && (fluidData == null ? fluidTag == null : fluidData.equals(fluidTag));
                if (key != null) {
                    setWatchedFluid(key);
                } else if (!sameRaw) {
                    watched = null;
                    fluidName = name;
                    fluidTag = fluidData;
                    cachedFluid = null;
                    resetWatchData();
                }
            } else if (hasWatch()) {
                clear();
            }
        boolean next3d = source.getBoolean("Display3d");
        if (display3d != next3d) {
            display3d = next3d;
        }
    }

    @Override
    public MonitorWallSync wallSync() {
        return wallSync;
    }
}
