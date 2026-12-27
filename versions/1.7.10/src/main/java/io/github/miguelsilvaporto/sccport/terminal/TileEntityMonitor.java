/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Storage/Crafting Monitor tile entity adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/StorageMonitorBlockEntity.java and CraftingMonitorBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

/** Standalone wall monitor tile entity; holds its kind and the Storage Monitor watched item. */
public class TileEntityMonitor extends TileEntity {

    private boolean crafting;
    private final StorageMonitorState monitor = new StorageMonitorState();

    public TileEntityMonitor() {}

    public TileEntityMonitor(boolean crafting) {
        this.crafting = crafting;
    }

    public boolean craftingMonitor() {
        return crafting;
    }

    public StorageMonitorState monitorState() {
        return monitor;
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setBoolean("Crafting", crafting);
        NBTTagCompound monitorTag = new NBTTagCompound();
        monitor.writeToNBT(monitorTag);
        if (!monitorTag.hasNoTags()) {
            tag.setTag("Monitor", monitorTag);
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        if (tag == null) {
            return;
        }
        crafting = tag.getBoolean("Crafting");
        monitor.clear();
        if (!crafting && tag.hasKey("Monitor", 10)) {
            monitor.readFromNBT(tag.getCompoundTag("Monitor"));
        }
    }

    @Override
    public boolean canUpdate() {
        return false;
    }
}
