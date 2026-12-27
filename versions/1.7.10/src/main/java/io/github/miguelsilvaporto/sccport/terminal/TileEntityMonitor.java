/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Storage/Crafting/Calculator Monitor tile entity adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/StorageMonitorBlockEntity.java, CraftingMonitorBlockEntity.java and
 * CalculatorMonitorBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;

/** Standalone wall monitor tile entity; holds its kind and the watched item/fluid or report. */
public class TileEntityMonitor extends TileEntity {

    private MonitorKind kind = MonitorKind.STORAGE;
    private final StorageMonitorState monitor = new StorageMonitorState();
    private final CalculatorMonitorState calculator = new CalculatorMonitorState();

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

    private void writeState(NBTTagCompound tag, boolean includeWall) {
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
        if (worldObj == null || worldObj.isRemote || kind == MonitorKind.CRAFTING) {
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
        // Crafting Monitor keeps its old no-tick behaviour (another task owns its job list).
        return kind != MonitorKind.CRAFTING;
    }
}
