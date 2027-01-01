/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Storage/Crafting/Calculator Monitor tile entity adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/StorageMonitorBlockEntity.java, CraftingMonitorBlockEntity.java and
 * CalculatorMonitorBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;

import io.github.miguelsilvaporto.sccport.crafter.CrafterJobView;
import io.github.miguelsilvaporto.sccport.crafter.CrafterNetwork;
import io.github.miguelsilvaporto.sccport.settings.BlockSettingsHost;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Standalone wall monitor tile entity; holds its kind and the watched item/fluid or report. */
public class TileEntityMonitor extends TileEntity implements BlockSettingsHost {

    private MonitorKind kind = MonitorKind.STORAGE;
    private final StorageMonitorState monitor = new StorageMonitorState();
    private final CalculatorMonitorState calculator = new CalculatorMonitorState();
    public static final int SAMPLE_TICKS = 20;
    private final List<String> jobLines = new ArrayList<String>();
    private transient int cooldown;

    public TileEntityMonitor() {}

    public TileEntityMonitor(boolean crafting) {
        this(crafting ? MonitorKind.CRAFTING : MonitorKind.STORAGE);
    }

    public TileEntityMonitor(MonitorKind kind) {
        this.kind = kind == null ? MonitorKind.STORAGE : kind;
    }

    public MonitorKind monitorKind() {
        return kind;
    }

    public boolean craftingMonitor() {
        return kind == MonitorKind.CRAFTING;
    }

    public boolean calculatorMonitor() {
        return kind == MonitorKind.CALCULATOR;
    }

    public StorageMonitorState monitorState() {
        return monitor;
    }

    public CalculatorMonitorState calculatorState() {
        return calculator;
    }

    @Override
    public NBTTagCompound captureSettings() {
        if (kind == MonitorKind.STORAGE) {
            NBTTagCompound tag = monitor.wallSettings();
            return tag.hasNoTags() ? null : tag;
        }
        if (kind == MonitorKind.CALCULATOR) {
            NBTTagCompound tag = calculator.wallSettings();
            String report = calculator.report();
            if (report != null && !report.isEmpty()) {
                tag.setString("Report", report);
            }
            return tag.hasNoTags() ? null : tag;
        }
        return null;
    }

    @Override
    public void applySettings(NBTTagCompound settings) {
        if (settings == null) {
            return;
        }
        if (kind == MonitorKind.STORAGE) {
            monitor.applyWallSettings(settings);
        } else if (kind == MonitorKind.CALCULATOR) {
            calculator.setReport(settings.getString("Report"));
            calculator.applyWallSettings(settings);
        }
        markDirty();
        if (worldObj != null && !worldObj.isRemote) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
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
        if (kind != MonitorKind.CRAFTING || worldObj == null || worldObj.isRemote) {
            return false;
        }
        List<CrafterJobView> jobs = view == null ? Collections.<CrafterJobView>emptyList()
            : CrafterNetwork.runningJobs(worldObj, view);
        List<String> before = new ArrayList<String>(jobLines);
        setJobLines(MonitorLines.lines(jobs, MonitorLines.MAX_LINES));
        return !before.equals(jobLines);
    }

    private void writeState(NBTTagCompound tag, boolean includeWall) {
        if (kind == MonitorKind.CRAFTING) {
            NBTTagList list = new NBTTagList();
            for (String line : jobLines) {
                list.appendTag(new NBTTagString(line));
            }
            tag.setTag("JobLines", list);
        }
        tag.setInteger("Kind", kind.ordinal());
        tag.setBoolean("Crafting", kind == MonitorKind.CRAFTING);
        if (kind == MonitorKind.STORAGE) {
            NBTTagCompound monitorTag = new NBTTagCompound();
            if (includeWall) {
                monitor.writeToNBT(monitorTag);
            } else {
                monitor.writeDisplayToNBT(monitorTag);
            }
            tag.setTag("Monitor", monitorTag);
        } else if (kind == MonitorKind.CALCULATOR) {
            NBTTagCompound calculatorTag = new NBTTagCompound();
            if (includeWall) {
                calculator.writeToNBT(calculatorTag);
            } else {
                calculator.writeDisplayToNBT(calculatorTag);
            }
            tag.setTag("Calculator", calculatorTag);
        }
    }

    private void readState(NBTTagCompound tag, boolean includeWall) {
        jobLines.clear();
        cooldown = 0;
        if (tag == null) {
            kind = MonitorKind.STORAGE;
            monitor.readFromNBT(new NBTTagCompound());
            calculator.readFromNBT(new NBTTagCompound());
            return;
        }
        if (tag.hasKey("Kind")) {
            kind = MonitorKind.byId(tag.getInteger("Kind"));
        } else {
            kind = tag.getBoolean("Crafting") ? MonitorKind.CRAFTING : MonitorKind.STORAGE;
        }
        if (kind == MonitorKind.STORAGE) {
            NBTTagCompound monitorTag = tag.hasKey("Monitor", 10) ? tag.getCompoundTag("Monitor")
                : new NBTTagCompound();
            if (includeWall) {
                monitor.readFromNBT(monitorTag);
            } else {
                monitor.readDisplayFromNBT(monitorTag);
            }
        } else {
            monitor.readFromNBT(new NBTTagCompound());
        }
        if (kind == MonitorKind.CRAFTING) {
            NBTTagList list = tag.getTagList("JobLines", 8);
            for (int i = 0; i < list.tagCount() && jobLines.size() < MonitorLines.MAX_LINES; i++) {
                jobLines.add(list.getStringTagAt(i));
            }
        }
        if (kind == MonitorKind.CALCULATOR) {
            NBTTagCompound calculatorTag = tag.hasKey("Calculator", 10) ? tag.getCompoundTag("Calculator")
                : new NBTTagCompound();
            if (includeWall) {
                calculator.readFromNBT(calculatorTag);
            } else {
                calculator.readDisplayFromNBT(calculatorTag);
            }
        } else {
            calculator.readFromNBT(new NBTTagCompound());
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        writeState(tag, true);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        readState(tag, true);
    }

    @Override
    public net.minecraft.network.Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        writeState(tag, false);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity pkt) {
        if (pkt == null) {
            return;
        }
        readState(pkt.func_148857_g(), false);
        if (worldObj != null && worldObj.isRemote) {
            worldObj.markBlockRangeForRenderUpdate(xCoord, yCoord, zCoord, xCoord, yCoord, zCoord);
        }
    }

    @Override
    public void updateEntity() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        if (kind == MonitorKind.CRAFTING) {
            if (cooldown > 0) {
                cooldown--;
                return;
            }
            cooldown = SAMPLE_TICKS - 1;
            try {
                sampleNow(NetworkCache.view(worldObj, xCoord, yCoord, zCoord));
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.TERMINAL,
                    "Monitor operation failed",
                    ignored);
                // A broken network must never crash the tick loop; keep the previous lines.
            }
            return;
        }
        if (kind == MonitorKind.STORAGE) {
            MonitorServer.tickStorage(worldObj, xCoord, yCoord, zCoord, -1, monitor);
        } else if (kind == MonitorKind.CALCULATOR) {
            MonitorServer.tickCalculator(worldObj, xCoord, yCoord, zCoord, -1, calculator);
        }
    }

    @Override
    public void validate() {
        super.validate();
        MonitorWalls.changed();
    }

    @Override
    public void invalidate() {
        super.invalidate();
        MonitorWalls.changed();
    }

    @Override
    public void onChunkUnload() {
        super.onChunkUnload();
        MonitorWalls.changed();
    }

    @Override
    public boolean canUpdate() {
        return true;
    }

    /** The game would throw the block away and make an empty one whenever only its metadata changes. */
    @Override
    public boolean shouldRefresh(net.minecraft.block.Block oldBlock, net.minecraft.block.Block newBlock, int oldMeta,
        int newMeta, net.minecraft.world.World world, int x, int y, int z) {
        return oldBlock != newBlock;
    }
}
