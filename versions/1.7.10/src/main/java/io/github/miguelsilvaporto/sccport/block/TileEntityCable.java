package io.github.miguelsilvaporto.sccport.block;

import java.util.Arrays;

import net.minecraft.block.Block;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.facade.FacadeBlocks;
import io.github.miguelsilvaporto.sccport.facade.FacadeHost;
import io.github.miguelsilvaporto.sccport.facade.FacadeLight;
import io.github.miguelsilvaporto.sccport.facade.FacadeLook;
import io.github.miguelsilvaporto.sccport.facade.FacadePositions;
import io.github.miguelsilvaporto.sccport.storage.ConnectorRef;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.StorageWorld;
import io.github.miguelsilvaporto.sccport.terminal.MonitorServer;
import io.github.miguelsilvaporto.sccport.terminal.MonitorWalls;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPanelState;

/**
 * Tile entity of a Network Cable. One tile entity holds the cable flag and up to six Storage
 * Connector parts, one per side, as in the original's cable bus. Adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), CableBusBlockEntity.java.
 */
public class TileEntityCable extends TileEntity implements FacadeHost {

    private boolean hasCable = true;
    private final ConnectorState[] parts = new ConnectorState[6];
    private final TerminalPanelState[] panels = new TerminalPanelState[6];
    private boolean hasMonitorPanel;
    private volatile FacadeLook facadeLook;

    public TileEntityCable() {}

    public TileEntityCable(boolean hasCable) {
        this.hasCable = hasCable;
    }

    public boolean hasCable() {
        return hasCable;
    }

    public void setHasCable(boolean value) {
        hasCable = value;
    }

    /** The block this cable looks like, or null when it has no facade. */
    public Block facadeBlock() {
        FacadeLook look = facadeLook;
        return look == null ? null : look.block();
    }

    public int facadeMeta() {
        FacadeLook look = facadeLook;
        return look == null ? 0 : look.meta();
    }

    public boolean hasFacade() {
        return facadeLook != null;
    }

    /** Stores the facade look; returns false when the block has no registry name. */
    public boolean setFacade(Block block, int meta) {
        String name = block == null ? null : FacadeBlocks.nameOf(block);
        if (name == null || name.isEmpty()) {
            return false;
        }
        FacadeLook next = new FacadeLook(block, Math.max(0, meta));
        if (next.equals(facadeLook)) {
            return true;
        }
        facadeLook = next;
        markDirty();
        notifyFacadeChanged();
        return true;
    }

    public void clearFacade() {
        if (facadeLook == null) {
            return;
        }
        facadeLook = null;
        markDirty();
        notifyFacadeCleared();
    }

    private void notifyFacadeChanged() {
        FacadePositions.set(xCoord, yCoord, zCoord, true);
        if (worldObj == null) {
            return;
        }
        if (worldObj.isRemote) {
            markClientFacadeDirty();
            return;
        }
        if (worldObj.getBlock(xCoord, yCoord, zCoord) instanceof BlockCableCovered) {
            BlockCable.refreshCovered(worldObj, xCoord, yCoord, zCoord);
        }
    }

    private void notifyFacadeCleared() {
        FacadePositions.set(xCoord, yCoord, zCoord, false);
        if (worldObj == null) {
            return;
        }
        if (worldObj.isRemote) {
            markClientFacadeDirty();
            return;
        }
        if (worldObj.getBlock(xCoord, yCoord, zCoord) instanceof BlockCableCovered) {
            BlockCable.applyCovered(worldObj, xCoord, yCoord, zCoord, false);
        }
        refreshLight();
    }

    private void markClientFacadeDirty() {
        refreshLight();
        worldObj.markBlockRangeForRenderUpdate(xCoord - 1, yCoord - 1, zCoord - 1, xCoord + 1, yCoord + 1, zCoord + 1);
    }

    private void refreshLight() {
        if (worldObj != null) {
            BlockCable.refreshLight(worldObj, xCoord, yCoord, zCoord);
        }
    }

    /** Keeps this tile entity when the block only switches between plain and covered cable. */
    @Override
    public boolean shouldRefresh(Block oldBlock, Block newBlock, int oldMeta, int newMeta, World world, int x, int y,
        int z) {
        if (oldBlock instanceof BlockCable && newBlock instanceof BlockCable) {
            return false;
        }
        return super.shouldRefresh(oldBlock, newBlock, oldMeta, newMeta, world, x, y, z);
    }

    public ConnectorState getPart(int side) {
        return side >= 0 && side < 6 ? parts[side] : null;
    }

    public ConnectorState addPart(int side, ConnectorState state) {
        if (side < 0 || side >= 6 || state == null || parts[side] != null || panels[side] != null) {
            return null;
        }
        state.setFacing(side);
        parts[side] = state;
        return state;
    }

    public ConnectorState removePart(int side) {
        if (side < 0 || side >= 6) {
            return null;
        }
        ConnectorState removed = parts[side];
        parts[side] = null;
        return removed;
    }

    public int partCount() {
        int count = 0;
        for (ConnectorState part : parts) {
            if (part != null) {
                count++;
            }
        }
        for (TerminalPanelState panel : panels) {
            if (panel != null) {
                count++;
            }
        }
        return count;
    }

    public int connectorCount() {
        int count = 0;
        for (ConnectorState part : parts) {
            if (part != null) {
                count++;
            }
        }
        return count;
    }

    public TerminalPanelState getPanel(int side) {
        return side >= 0 && side < 6 ? panels[side] : null;
    }

    public TerminalPanelState addPanel(int side, TerminalPanelState state) {
        if (side < 0 || side >= 6 || state == null || parts[side] != null || panels[side] != null) {
            return null;
        }
        panels[side] = state;
        refreshMonitorFlag();
        MonitorWalls.changed();
        return state;
    }

    public TerminalPanelState removePanel(int side) {
        if (side < 0 || side >= 6) {
            return null;
        }
        TerminalPanelState removed = panels[side];
        panels[side] = null;
        refreshMonitorFlag();
        MonitorWalls.changed();
        return removed;
    }

    private void refreshMonitorFlag() {
        boolean any = false;
        for (TerminalPanelState panel : panels) {
            if (panel != null && panel.monitor() && !panel.craftingMonitor()) {
                any = true;
                break;
            }
        }
        hasMonitorPanel = any;
    }

    public TerminalPanelState[] panels() {
        return panels.clone();
    }

    public int[] panelSides() {
        int count = panelCount();
        int[] result = new int[count];
        int index = 0;
        for (int side = 0; side < 6; side++) {
            if (panels[side] != null) {
                result[index++] = side;
            }
        }
        return result;
    }

    public int panelCount() {
        int count = 0;
        for (TerminalPanelState panel : panels) {
            if (panel != null) {
                count++;
            }
        }
        return count;
    }

    public ConnectorState[] parts() {
        return parts.clone();
    }

    public int[] partSides() {
        int count = partCount();
        int[] result = new int[count];
        int index = 0;
        for (int side = 0; side < 6; side++) {
            if (parts[side] != null) {
                result[index++] = side;
            }
        }
        return result;
    }

    public ConnectorRef connectorRef(final StorageWorld world, int x, int y, int z, final int side) {
        final ConnectorState state = getPart(side);
        if (state == null) {
            return null;
        }
        return new ConnectorRef(world, x, y, z, side, state, new ConnectorRef.Lifecycle() {

            @Override
            public boolean alive() {
                return !isInvalid() && getPart(side) == state;
            }

            @Override
            public void changed() {
                markPartChanged();
            }
        });
    }

    public void markPartChanged() {
        markDirty();
        if (worldObj != null) {
            if (!worldObj.isRemote) {
                worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
                NetworkCache.invalidate(worldObj);
            } else {
                markClientFacadeDirty();
            }
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        readState(tag);
    }

    public void readState(NBTTagCompound tag) {
        readState(tag, true);
    }

    public void readState(NBTTagCompound tag, boolean includePanelContents) {
        hasCable = tag.getBoolean("Cable");
        String facadeName = tag.hasKey("FacadeBlock", 8) ? tag.getString("FacadeBlock") : null;
        int facadeMeta = tag.getInteger("FacadeMeta");
        Block facadeBlock = facadeName == null ? null : FacadeBlocks.blockFromName(facadeName);
        facadeLook = facadeBlock == null ? null : new FacadeLook(facadeBlock, Math.max(0, facadeMeta));
        FacadePositions.set(xCoord, yCoord, zCoord, facadeLook != null);
        Arrays.fill(parts, null);
        Arrays.fill(panels, null);
        NBTTagList panelList = tag.getTagList("Panels", 10);
        for (int i = 0; i < panelList.tagCount(); i++) {
            NBTTagCompound panelTag = panelList.getCompoundTagAt(i);
            int side = panelTag.getInteger("Side");
            if (side < 0 || side >= 6 || !panelTag.hasKey("State", 10)) {
                continue;
            }
            TerminalPanelState state = TerminalPanelState
                .readFromNBT(panelTag.getCompoundTag("State"), includePanelContents);
            if (state != null) {
                panels[side] = state;
            }
        }
        refreshMonitorFlag();
        NBTTagList list = tag.getTagList("Parts", 10);
        // Panels were read above; connectors continue below.
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound partTag = list.getCompoundTagAt(i);
            int side = partTag.getInteger("Side");
            NBTTagCompound stateTag = partTag.getCompoundTag("State");
            if (side < 0 || side >= 6 || stateTag == null || stateTag.hasNoTags() && !partTag.hasKey("State")) {
                continue;
            }
            ConnectorState state = new ConnectorState();
            state.load(stateTag);
            if (!stateTag.hasKey("facing")) {
                state.setFacing(side);
            }
            parts[side] = state;
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        writeState(tag);
    }

    public void writeState(NBTTagCompound tag) {
        writeState(tag, true);
    }

    public void writeState(NBTTagCompound tag, boolean includePanelContents) {
        tag.setBoolean("Cable", hasCable);
        FacadeLook look = facadeLook;
        if (look != null) {
            String facadeName = FacadeBlocks.nameOf(look.block());
            if (facadeName != null && !facadeName.isEmpty()) {
                tag.setString("FacadeBlock", facadeName);
                tag.setInteger("FacadeMeta", look.meta());
            }
        }
        NBTTagList panelList = new NBTTagList();
        for (int side = 0; side < 6; side++) {
            TerminalPanelState state = panels[side];
            if (state == null) {
                continue;
            }
            NBTTagCompound panelTag = new NBTTagCompound();
            panelTag.setInteger("Side", side);
            NBTTagCompound stateTag = new NBTTagCompound();
            state.writeToNBT(stateTag, includePanelContents);
            panelTag.setTag("State", stateTag);
            panelList.appendTag(panelTag);
        }
        tag.setTag("Panels", panelList);
        NBTTagList list = new NBTTagList();
        for (int side = 0; side < 6; side++) {
            ConnectorState state = parts[side];
            if (state == null) {
                continue;
            }
            NBTTagCompound partTag = new NBTTagCompound();
            partTag.setInteger("Side", side);
            NBTTagCompound stateTag = new NBTTagCompound();
            state.save(stateTag);
            partTag.setTag("State", stateTag);
            list.appendTag(partTag);
        }
        tag.setTag("Parts", list);
    }

    @Override
    public net.minecraft.network.Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        writeState(tag, false);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity pkt) {
        readState(pkt.func_148857_g(), false);
        MonitorWalls.changed();
        if (worldObj != null && worldObj.isRemote) {
            PlacementGuess.confirm(worldObj, xCoord, yCoord, zCoord);
            markClientFacadeDirty();
        }
    }

    @Override
    public void validate() {
        super.validate();
        if (facadeLook != null) {
            FacadePositions.set(xCoord, yCoord, zCoord, true);
        }
        if (worldObj != null && !worldObj.isRemote && worldObj.blockExists(xCoord, yCoord, zCoord)) {
            if (worldObj.getBlock(xCoord, yCoord, zCoord) instanceof BlockCable) {
                hasCable = BlockCable.hasCable(worldObj.getBlockMetadata(xCoord, yCoord, zCoord));
            }
            if (facadeLook != null) {
                FacadeLight.refreshLoaded(this);
            }
            NetworkCache.invalidateChunk(worldObj, xCoord >> 4, zCoord >> 4);
        }
    }

    @Override
    public void invalidate() {
        super.invalidate();
        if (facadeLook != null) {
            FacadePositions.set(xCoord, yCoord, zCoord, false);
        }
        if (worldObj != null && !worldObj.isRemote) {
            NetworkCache.invalidateChunk(worldObj, xCoord >> 4, zCoord >> 4);
        }
    }

    @Override
    public void onChunkUnload() {
        super.onChunkUnload();
        if (worldObj != null && !worldObj.isRemote) {
            NetworkCache.invalidateChunk(worldObj, xCoord >> 4, zCoord >> 4);
        }
    }

    @Override
    public void updateEntity() {
        if (worldObj == null || worldObj.isRemote || !hasMonitorPanel) {
            return;
        }
        for (int side = 0; side < 6; side++) {
            TerminalPanelState panel = panels[side];
            if (panel == null) {
                continue;
            }
            if (panel.storageMonitor() && panel.monitorState() != null) {
                MonitorServer.tickStorage(worldObj, xCoord, yCoord, zCoord, side, panel.monitorState());
            } else if (panel.calculatorMonitor() && panel.calculatorState() != null) {
                MonitorServer.tickCalculator(worldObj, xCoord, yCoord, zCoord, side, panel.calculatorState());
            }
        }
    }

    @Override
    public boolean canUpdate() {
        return hasMonitorPanel;
    }
}
