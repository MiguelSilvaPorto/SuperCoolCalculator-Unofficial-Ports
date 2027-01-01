/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Gate tile entity adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/WormholeGateBlockEntity.java and NetworkBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole;

import net.minecraft.block.Block;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.facade.FacadeBlocks;
import io.github.miguelsilvaporto.sccport.facade.FacadeHost;
import io.github.miguelsilvaporto.sccport.facade.FacadeLight;
import io.github.miguelsilvaporto.sccport.facade.FacadePositions;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;

/** Server state of one Wormhole Gate: colour, label, last target, pulse and network refresh. */
public class TileEntityWormholeGate extends TileEntity implements FacadeHost {

    public static final int PULSE_TICKS = 20;
    private static final int REFRESH_TICKS = 40;
    private static final int NO_DIMENSION = Integer.MIN_VALUE;

    private int portalColor;
    private String label = "";
    private int lastDimension = NO_DIMENSION;
    private long lastPos;
    private long pulseUntil;
    private boolean preview = ControllerConfig.DEFAULT_WORMHOLE_PREVIEW;
    private String facadeName = "";
    private int facadeMeta;
    private boolean firstTick = true;

    public int portalColor() {
        return portalColor;
    }

    public void setPortalColor(int color) {
        int next = WormholeColors.clamp(color);
        if (next != portalColor) {
            portalColor = next;
            markDirty();
            syncToClient();
        }
    }

    public String label() {
        return label;
    }

    public void setLabel(String text) {
        String next = WormholeText.sanitizeLabel(text);
        if (!next.equals(label)) {
            label = next;
            markDirty();
            if (worldObj != null && !worldObj.isRemote) {
                refresh();
            }
            syncToClient();
        }
    }

    public boolean hasLastTarget() {
        return lastDimension != NO_DIMENSION;
    }

    public int lastDimension() {
        return lastDimension;
    }

    public int lastX() {
        return WormholeGateStore.unpackX(lastPos);
    }

    public int lastY() {
        return WormholeGateStore.unpackY(lastPos);
    }

    public int lastZ() {
        return WormholeGateStore.unpackZ(lastPos);
    }

    public boolean lastTargetAt(int dimension, int x, int y, int z) {
        return lastDimension == dimension && lastPos == pack(x, y, z);
    }

    public void rememberTarget(int dimension, int x, int y, int z) {
        long packed = pack(x, y, z);
        if (lastDimension != dimension || lastPos != packed) {
            lastDimension = dimension;
            lastPos = packed;
            markDirty();
        }
    }

    private static long pack(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) y & 0xFFFL) << 26 | ((long) z & 0x3FFFFFFL);
    }

    public boolean previewEnabled() {
        return preview;
    }

    public void setPreviewEnabled(boolean value) {
        if (preview != value) {
            preview = value;
            syncToClient();
        }
    }

    public boolean hasFacade() {
        return facadeName != null && !facadeName.isEmpty();
    }

    public Block facadeBlock() {
        return hasFacade() ? FacadeBlocks.blockFromName(facadeName) : null;
    }

    public int facadeMeta() {
        return facadeMeta;
    }

    public boolean setFacade(Block block, int meta) {
        String name = block == null ? null : FacadeBlocks.nameOf(block);
        if (name == null || name.isEmpty() || !FacadeBlocks.canCover(block, meta)) {
            return false;
        }
        if (name.equals(facadeName) && facadeMeta == meta) {
            return true;
        }
        facadeName = name;
        facadeMeta = Math.max(0, meta);
        FacadePositions.set(xCoord, yCoord, zCoord, true);
        refreshFacadeLight();
        markDirty();
        syncToClient();
        return true;
    }

    public void clearFacade() {
        if (hasFacade()) {
            facadeName = "";
            facadeMeta = 0;
            FacadePositions.set(xCoord, yCoord, zCoord, false);
            refreshFacadeLight();
            markDirty();
            syncToClient();
        }
    }

    private void refreshFacadeLight() {
        if (worldObj != null && !worldObj.isRemote) {
            FacadeLight.refresh(worldObj, xCoord, yCoord, zCoord);
        }
    }

    public boolean pulsing() {
        if (pulseUntil <= 0L) {
            return false;
        }
        return worldObj == null || worldObj.getTotalWorldTime() < pulseUntil;
    }

    public void pulse() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        boolean was = pulsing();
        pulseUntil = worldObj.getTotalWorldTime() + PULSE_TICKS;
        if (!was && worldObj.blockExists(xCoord, yCoord, zCoord)) {
            Block block = worldObj.getBlock(xCoord, yCoord, zCoord);
            if (block instanceof BlockWormholeGate) {
                worldObj.notifyBlockChange(xCoord, yCoord, zCoord, block);
            }
        }
    }

    /** Recomputes the network state and updates the metadata, registry and client preview flag. */
    public void refresh() {
        if (worldObj == null || worldObj.isRemote || !worldObj.blockExists(xCoord, yCoord, zCoord)) {
            return;
        }
        WormholeNetworks.Visit visit = WormholeNetworks.visit(worldObj, xCoord, yCoord, zCoord);
        boolean online = visit.online();
        setActive(online);
        boolean previewNow = ControllerConfig.get()
            .wormholePreview();
        if (previewNow != preview) {
            preview = previewNow;
            syncToClient();
        }
        WormholeGates gates = WormholeGates.get(worldObj);
        if (gates == null) {
            return;
        }
        int dimension = worldObj.provider == null ? 0 : worldObj.provider.dimensionId;
        String key = visit.networkKey();
        if (key.isEmpty()) {
            WormholeGateStore.Entry old = gates.entry(dimension, xCoord, yCoord, zCoord);
            String oldKey = old == null ? "" : old.network();
            if (!oldKey.isEmpty() && provablyGone(worldObj, dimension, xCoord, yCoord, zCoord, oldKey)) {
                oldKey = "";
            }
            gates.put(dimension, xCoord, yCoord, zCoord, label, oldKey);
        } else {
            gates.put(dimension, xCoord, yCoord, zCoord, label, key);
        }
    }

    private void setActive(boolean online) {
        if (worldObj == null || worldObj.isRemote || !worldObj.blockExists(xCoord, yCoord, zCoord)) {
            return;
        }
        Block block = worldObj.getBlock(xCoord, yCoord, zCoord);
        if (!(block instanceof BlockWormholeGate)) {
            return;
        }
        int meta = worldObj.getBlockMetadata(xCoord, yCoord, zCoord);
        int next = BlockWormholeGate.withActive(meta, online);
        if (next != meta) {
            worldObj.setBlockMetadataWithNotify(xCoord, yCoord, zCoord, next, 2);
            // Block light is stored in the chunk nibble; a metadata-only change needs a light check.
            worldObj.func_147451_t(xCoord, yCoord, zCoord);
        }
    }

    private static boolean provablyGone(World world, int dimension, int x, int y, int z, String key) {
        WormholeNetworks.Position controller = WormholeGates.controllerOf(key);
        if (controller == null) {
            return true;
        }
        World target = WormholeNetworks.worldFor(world, controller.dimension());
        if (target == null || target.isRemote) {
            return true;
        }
        if (!target.blockExists(controller.x(), controller.y(), controller.z())) {
            return false;
        }
        if (!(target.getTileEntity(
            controller.x(),
            controller.y(),
            controller.z()) instanceof io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController)) {
            return true;
        }
        WormholeNetworks.Visit visit = WormholeNetworks.visit(target, controller.x(), controller.y(), controller.z());
        for (WormholeNetworks.Segment segment : visit.segments()) {
            if (segment.world() == target && segment.world()
                .blockExists(x, y, z)) {
                for (io.github.miguelsilvaporto.sccport.storage.NetworkView.Site site : segment.view()
                    .sites()) {
                    if (site.x() == x && site.y() == y && site.z() == z) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private void syncToClient() {
        if (worldObj != null && !worldObj.isRemote) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }

    public void writeSync(NBTTagCompound tag) {
        tag.setInteger("SccPortalColor", portalColor);
        tag.setString("SccLabel", label);
        tag.setBoolean("SccPreview", preview);
        if (hasFacade()) {
            tag.setString("FacadeBlock", facadeName);
            tag.setInteger("FacadeMeta", facadeMeta);
        }
    }

    public void readSync(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        portalColor = WormholeColors.clamp(tag.getInteger("SccPortalColor"));
        label = WormholeText.sanitizeLabel(tag.getString("SccLabel"));
        preview = tag.hasKey("SccPreview") ? tag.getBoolean("SccPreview") : ControllerConfig.DEFAULT_WORMHOLE_PREVIEW;
        facadeName = tag.getString("FacadeBlock");
        facadeMeta = Math.max(0, tag.getInteger("FacadeMeta"));
        FacadePositions.set(xCoord, yCoord, zCoord, hasFacade());
    }

    @Override
    public net.minecraft.network.Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        writeSync(tag);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
        if (packet == null) {
            return;
        }
        readSync(packet.func_148857_g());
        if (worldObj != null && worldObj.isRemote) {
            FacadeLight.refresh(worldObj, xCoord, yCoord, zCoord);
            worldObj.markBlockRangeForRenderUpdate(xCoord - 2, yCoord, zCoord - 2, xCoord + 2, yCoord + 5, zCoord + 2);
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        if (portalColor != 0) {
            tag.setInteger("SccPortalColor", portalColor);
        }
        if (!label.isEmpty()) {
            tag.setString("SccLabel", label);
        }
        if (lastDimension != NO_DIMENSION) {
            tag.setInteger("SccLastDim", lastDimension);
            tag.setLong("SccLastPos", lastPos);
        }
        if (hasFacade()) {
            tag.setString("FacadeBlock", facadeName);
            tag.setInteger("FacadeMeta", facadeMeta);
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        portalColor = WormholeColors.clamp(tag.getInteger("SccPortalColor"));
        label = WormholeText.sanitizeLabel(tag.getString("SccLabel"));
        lastDimension = tag.hasKey("SccLastDim", 3) ? tag.getInteger("SccLastDim") : NO_DIMENSION;
        lastPos = tag.getLong("SccLastPos");
        facadeName = tag.getString("FacadeBlock");
        facadeMeta = Math.max(0, tag.getInteger("FacadeMeta"));
        FacadePositions.set(xCoord, yCoord, zCoord, hasFacade());
        // preview is transient: refreshed from the server config on the first server tick.
    }

    @Override
    public boolean canUpdate() {
        return true;
    }

    @Override
    public void validate() {
        super.validate();
        FacadePositions.set(xCoord, yCoord, zCoord, hasFacade());
        if (worldObj != null && !worldObj.isRemote) {
            if (hasFacade()) {
                FacadeLight.refreshLoaded(this);
            }
            NetworkCache.invalidateChunk(worldObj, xCoord >> 4, zCoord >> 4);
        }
    }

    @Override
    public void invalidate() {
        super.invalidate();
        FacadePositions.set(xCoord, yCoord, zCoord, false);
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
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        long now = worldObj.getTotalWorldTime();
        if (pulseUntil > 0L && now >= pulseUntil) {
            pulseUntil = 0L;
            if (worldObj.blockExists(xCoord, yCoord, zCoord)) {
                Block block = worldObj.getBlock(xCoord, yCoord, zCoord);
                if (block instanceof BlockWormholeGate) {
                    worldObj.notifyBlockChange(xCoord, yCoord, zCoord, block);
                }
            }
        }
        long offset = pack(xCoord, yCoord, zCoord);
        if (firstTick || (now + offset) % REFRESH_TICKS == 0L) {
            firstTick = false;
            refresh();
        }
    }

    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        return AxisAlignedBB
            .getBoundingBox(xCoord - 2.0D, yCoord, zCoord - 2.0D, xCoord + 3.0D, yCoord + 5.0D, zCoord + 3.0D);
    }

    /** The game would throw the block away and make an empty one whenever only its metadata changes. */
    @Override
    public boolean shouldRefresh(net.minecraft.block.Block oldBlock, net.minecraft.block.Block newBlock, int oldMeta,
        int newMeta, net.minecraft.world.World world, int x, int y, int z) {
        return oldBlock != newBlock;
    }
}
