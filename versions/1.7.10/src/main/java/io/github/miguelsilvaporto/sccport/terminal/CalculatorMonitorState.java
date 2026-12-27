/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Calculator Monitor state adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/CalculatorMonitorBlockEntity.java (report, slot, display3d, wall settings).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.nbt.NBTTagCompound;

/** Report text, pinned slot and wall settings of one Calculator Monitor. */
public final class CalculatorMonitorState implements MonitorSlots.Slotted, MonitorWalls.Shared {

    private String report = "";
    private int slot;
    private boolean display3d;
    private final MonitorWallSync wallSync = new MonitorWallSync();

    private transient final MonitorSyncTracker sync = new MonitorSyncTracker();
    private transient final MonitorLoads loads = new MonitorLoads();
    transient int cooldown;
    transient int syncRetry;
    transient int sinceReport;

    public String report() {
        return report;
    }

    public void setReport(String value) {
        report = value == null ? "" : value;
    }

    @Override
    public int slot() {
        return slot;
    }

    @Override
    public void setSlot(int value) {
        slot = Math.max(0, Math.min(MonitorSlots.MAX_SLOT, value));
        cooldown = 0;
    }

    public boolean display3d() {
        return display3d;
    }

    public void setDisplay3d(boolean value) {
        display3d = value;
    }

    public MonitorSyncTracker syncTracker() {
        return sync;
    }

    public MonitorLoads loads() {
        return loads;
    }

    public NBTTagCompound displayTag() {
        NBTTagCompound tag = new NBTTagCompound();
        writeDisplayToNBT(tag);
        return tag;
    }

    public void writeDisplayToNBT(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        if (report != null && !report.isEmpty()) {
            tag.setString("Report", report);
        }
        if (slot > 0) {
            tag.setInteger("Slot", slot);
        }
        if (display3d) {
            tag.setBoolean("Display3d", true);
        }
    }

    public void readDisplayFromNBT(NBTTagCompound tag) {
        report = tag == null ? "" : tag.getString("Report");
        slot = tag == null ? 0 : Math.max(0, Math.min(MonitorSlots.MAX_SLOT, tag.getInteger("Slot")));
        display3d = tag != null && tag.getBoolean("Display3d");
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
        sync.reset();
        loads.clear();
    }

    @Override
    public NBTTagCompound wallSettings() {
        NBTTagCompound tag = new NBTTagCompound();
        if (slot > 0) {
            tag.setInteger("Slot", slot);
        }
        if (display3d) {
            tag.setBoolean("Display3d", true);
        }
        return tag;
    }

    @Override
    public void applyWallSettings(NBTTagCompound tag) {
        NBTTagCompound source = tag == null ? new NBTTagCompound() : tag;
        int nextSlot = Math.max(0, Math.min(MonitorSlots.MAX_SLOT, source.getInteger("Slot")));
        if (slot != nextSlot) {
            setSlot(nextSlot);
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
