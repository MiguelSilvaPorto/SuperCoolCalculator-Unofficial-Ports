/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Storage/Crafting Monitor tile entity adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/StorageMonitorBlockEntity.java and CraftingMonitorBlockEntity.java.
 * The crafting variant samples running crafter jobs every 20 ticks (up to 6 lines), keeps
 * them in NBT and syncs them to the client; see licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;

import io.github.miguelsilvaporto.sccport.crafter.CrafterJobView;
import io.github.miguelsilvaporto.sccport.crafter.CrafterNetwork;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Standalone wall monitor tile entity; holds its kind, the watched item and the job lines. */
public class TileEntityMonitor extends TileEntity {

    public static final int SAMPLE_TICKS = 20;

    private boolean crafting;
    private final StorageMonitorState monitor = new StorageMonitorState();
    private final List<String> jobLines = new ArrayList<String>();
    private transient int cooldown;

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

    public List<String> jobLines() {
        return Collections.unmodifiableList(new ArrayList<String>(jobLines));
    }

    /** Replaces the cached lines (max six) and syncs when they changed. */
    public void setJobLines(List<String> lines) {
        List<String> next = new ArrayList<String>();
        if (lines != null) {
            for (String line : lines) {
                if (line != null && !line.isEmpty()) {
                    next.add(line);
                }
                if (next.size() >= MonitorLines.MAX_LINES) {
                    break;
                }
            }
        }
        if (next.equals(jobLines)) {
            return;
        }
        jobLines.clear();
        jobLines.addAll(next);
        markDirty();
        if (worldObj != null && !worldObj.isRemote && worldObj.blockExists(xCoord, yCoord, zCoord)) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }

    /** Samples the network's running crafter jobs. Server only; returns true when lines changed. */
    public boolean sampleNow(NetworkView view) {
        if (!crafting || worldObj == null || worldObj.isRemote) {
            return false;
        }
        List<CrafterJobView> jobs = view == null ? Collections.<CrafterJobView>emptyList()
            : CrafterNetwork.runningJobs(worldObj, view);
        List<String> before = new ArrayList<String>(jobLines);
        setJobLines(MonitorLines.lines(jobs, MonitorLines.MAX_LINES));
        return !before.equals(jobLines);
    }

    @Override
    public boolean canUpdate() {
        return crafting;
    }

    @Override
    public void updateEntity() {
        if (!crafting || worldObj == null || worldObj.isRemote) {
            return;
        }
        if (cooldown > 0) {
            cooldown--;
            return;
        }
        cooldown = SAMPLE_TICKS - 1;
        try {
            NetworkView view = worldObj.blockExists(xCoord, yCoord, zCoord)
                ? NetworkCache.view(worldObj, xCoord, yCoord, zCoord)
                : null;
            sampleNow(view);
        } catch (Throwable ignored) {
            // A broken network must never crash the tick loop; keep the previous lines.
        }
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
        if (crafting) {
            NBTTagList list = new NBTTagList();
            for (String line : jobLines) {
                list.appendTag(new NBTTagString(line));
            }
            tag.setTag("JobLines", list);
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        if (tag == null) {
            return;
        }
        crafting = tag.getBoolean("Crafting");
        cooldown = 0;
        monitor.clear();
        jobLines.clear();
        if (!crafting && tag.hasKey("Monitor", 10)) {
            monitor.readFromNBT(tag.getCompoundTag("Monitor"));
        }
        if (crafting && tag.hasKey("JobLines", 9)) {
            NBTTagList list = tag.getTagList("JobLines", 8);
            for (int i = 0; i < list.tagCount() && jobLines.size() < MonitorLines.MAX_LINES; i++) {
                String line = list.getStringTagAt(i);
                if (line != null && !line.isEmpty()) {
                    jobLines.add(line);
                }
            }
        }
    }

    private void writeSync(NBTTagCompound tag) {
        tag.setBoolean("Crafting", crafting);
        NBTTagList list = new NBTTagList();
        for (String line : jobLines) {
            list.appendTag(new NBTTagString(line));
        }
        tag.setTag("JobLines", list);
    }

    private void readSync(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        if (tag.hasKey("Crafting")) {
            crafting = tag.getBoolean("Crafting");
        }
        jobLines.clear();
        NBTTagList list = tag.getTagList("JobLines", 8);
        for (int i = 0; i < list.tagCount() && jobLines.size() < MonitorLines.MAX_LINES; i++) {
            String line = list.getStringTagAt(i);
            if (line != null && !line.isEmpty()) {
                jobLines.add(line);
            }
        }
    }

    @Override
    public Packet getDescriptionPacket() {
        if (!crafting) {
            return null;
        }
        NBTTagCompound tag = new NBTTagCompound();
        writeSync(tag);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity pkt) {
        if (pkt != null) {
            readSync(pkt.func_148857_g());
            if (worldObj != null && worldObj.isRemote) {
                worldObj.markBlockRangeForRenderUpdate(
                    xCoord - 1,
                    yCoord - 1,
                    zCoord - 1,
                    xCoord + 1,
                    yCoord + 1,
                    zCoord + 1);
            }
        }
    }
}
