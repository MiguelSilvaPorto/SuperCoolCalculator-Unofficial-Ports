/*
 * Tile entity of the Transfer Calculator, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), de/scc/calculator/network/TransferCalculatorBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt for the original files.
 */
package io.github.miguelsilvaporto.sccport.block;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.block.BlockChest;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryLargeChest;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.IFluidHandler;

import cofh.api.energy.IEnergyReceiver;
import cpw.mods.fml.common.Optional;
import io.github.miguelsilvaporto.sccport.fluid.FluidSide;
import io.github.miguelsilvaporto.sccport.fluid.ForgeFluidSide;
import io.github.miguelsilvaporto.sccport.fluid.NetworkFluids;
import io.github.miguelsilvaporto.sccport.settings.BlockSettingsHost;
import io.github.miguelsilvaporto.sccport.storage.ConnectorRef;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.storage.StorageAccess;
import io.github.miguelsilvaporto.sccport.storage.WorldStorageWorld;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluids;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.transfer.SideModes;
import io.github.miguelsilvaporto.sccport.transfer.TransferEnergy;
import io.github.miguelsilvaporto.sccport.transfer.TransferEnergyInlet;
import io.github.miguelsilvaporto.sccport.transfer.TransferMode;
import io.github.miguelsilvaporto.sccport.transfer.TransferOrders;
import io.github.miguelsilvaporto.sccport.transfer.TransferSettings;
import io.github.miguelsilvaporto.sccport.transfer.TransferTier;
import io.github.miguelsilvaporto.sccport.transfer.TransferWorker;

/**
 * Tile entity of one Transfer Calculator. Settings live in NBT under the original's keys
 * (mode, sides, redstone, blacklist, craftExports, orderLoud, energy, filters, state); all item
 * movement runs on the server through {@link TransferWorker} and the pure {@code TransferEngine},
 * and never loads a chunk.
 */
@Optional.Interface(iface = "cofh.api.energy.IEnergyReceiver", modid = "CoFHAPI|energy", striprefs = true)
public class TileEntityTransferCalculator extends TileEntity
    implements TransferWorker.Host, IEnergyReceiver, BlockSettingsHost {

    private static final int[][] HORIZONTAL = { { -1, 0 }, { 1, 0 }, { 0, -1 }, { 0, 1 } };

    private final TransferSettings settings = new TransferSettings();
    private final TransferWorker worker = new TransferWorker(settings, TransferTier.BASIC);
    private final TransferEnergyInlet inlet = new TransferEnergyInlet(settings, TransferTier.BASIC);
    private SccTier tier = SccTier.BASIC;
    private boolean joined;
    private int syncRevision;
    private NetworkView cachedView;
    private List<IInventory> cachedNetwork;
    private TransferMode cachedMode;
    private TransferCalculatorOrders orderBackend;

    public TileEntityTransferCalculator() {
        this(SccTier.BASIC);
    }

    public TileEntityTransferCalculator(SccTier tier) {
        setTier(tier);
    }

    public static TransferTier transferTier(SccTier tier) {
        TransferTier mapped = tier == null ? null : TransferTier.byId(tier.id());
        return mapped == null ? TransferTier.BASIC : mapped;
    }

    public TransferSettings settings() {
        return settings;
    }

    @Override
    public NBTTagCompound captureSettings() {
        NBTTagCompound tag = settings.writeToNBT();
        return tag.equals(new TransferSettings().writeToNBT()) ? null : tag;
    }

    @Override
    public void applySettings(NBTTagCompound tag) {
        settings.readFromNBT(tag);
        worker.engine()
            .resetCursors();
        worker.clearStatus();
        inlet.reset();
        cachedNetwork = null;
        cachedView = null;
        syncRevision++;
        markDirty();
    }

    @Override
    public void writeSettingsToItem(ItemStack stack) {
        NBTTagCompound tag = captureSettings();
        stack.setTagCompound(tag == null ? null : (NBTTagCompound) tag.copy());
    }

    @Override
    public NBTTagCompound settingsFromItem(ItemStack stack) {
        if (stack == null || !stack.hasTagCompound()) {
            return null;
        }
        NBTTagCompound root = (NBTTagCompound) stack.getTagCompound()
            .copy();
        root.removeTag("display");
        return root.hasNoTags() ? null : root;
    }

    public TransferWorker worker() {
        return worker;
    }

    public SccTier tier() {
        return tier;
    }

    public void setTier(SccTier value) {
        if (value == null) {
            return;
        }
        tier = value;
        worker.setTier(transferTier(value));
        inlet.setTier(transferTier(value));
    }

    public int syncRevision() {
        return syncRevision;
    }

    public String status() {
        return worker.status();
    }

    public int batch() {
        return worker.batch();
    }

    public int facing() {
        if (worldObj == null) {
            return ForgeDirection.NORTH.ordinal();
        }
        return BlockTransferCalculator.facingOf(worldObj.getBlockMetadata(xCoord, yCoord, zCoord));
    }

    public int targetX() {
        ForgeDirection direction = ForgeDirection.getOrientation(facing());
        return xCoord + direction.offsetX;
    }

    public int targetY() {
        ForgeDirection direction = ForgeDirection.getOrientation(facing());
        return yCoord + direction.offsetY;
    }

    public int targetZ() {
        ForgeDirection direction = ForgeDirection.getOrientation(facing());
        return zCoord + direction.offsetZ;
    }

    public boolean sideUsesList(int list) {
        for (int kind = 0; kind < 3; kind++) {
            if (settings.sides()
                .manual(kind)) {
                for (int face = 0; face < 6; face++) {
                    boolean used = list == 1 ? settings.sides()
                        .input(kind, face)
                        : settings.sides()
                            .output(kind, face);
                    if (used) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    public static boolean listUsed(TransferSettings settings, int list) {
        if (settings == null) {
            return false;
        }
        for (int kind = 0; kind < 3; kind++) {
            if (settings.sides()
                .manual(kind)) {
                for (int face = 0; face < 6; face++) {
                    boolean used = list == 1 ? settings.sides()
                        .input(kind, face)
                        : settings.sides()
                            .output(kind, face);
                    if (used) {
                        return true;
                    }
                }
            }
        }
        int mode = settings.mode()
            .id();
        return mode == 2 || (list == 1) == (mode == 1);
    }

    // ---------------------------------------------------------------------------------------------
    // Tick and the worker's host interface
    // ---------------------------------------------------------------------------------------------

    @Override
    public void updateEntity() {
        if (worldObj != null && !joined) {
            join();
        }
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        try {
            Block block = worldObj.getBlock(xCoord, yCoord, zCoord);
            if (!(block instanceof BlockTransferCalculator)) {
                return;
            }
            TransferOrders.tickShared();
            inlet.beginTick();
            worker.tick(this);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                "Transfer Calculator operation failed",
                ignored);
            // A foreign container must never stop the server tick.
        }
    }

    @Override
    public int touchedFace() {
        return ForgeDirection.getOrientation(facing())
            .getOpposite()
            .ordinal();
    }

    @Override
    public boolean powered() {
        return worldObj != null && worldObj.isBlockIndirectlyGettingPowered(xCoord, yCoord, zCoord);
    }

    @Override
    public IInventory containerInFront() {
        if (worldObj == null) {
            return null;
        }
        int tx = targetX();
        int ty = targetY();
        int tz = targetZ();
        if (!worldObj.blockExists(xCoord, yCoord, zCoord) || !worldObj.blockExists(tx, ty, tz)) {
            return null;
        }
        try {
            Block block = worldObj.getBlock(tx, ty, tz);
            if (block == null) {
                return null;
            }
            TileEntity tile = worldObj.getTileEntity(tx, ty, tz);
            if (tile == null) {
                return null;
            }
            if (tile instanceof TileEntityChest && block instanceof BlockChest) {
                return chestContainer(tx, ty, tz, (TileEntityChest) tile, (BlockChest) block);
            }
            if (tile instanceof IInventory) {
                return (IInventory) tile;
            }
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                "Transfer Calculator operation failed",
                ignored);
            return null;
        }
        return null;
    }

    private IInventory chestContainer(int tx, int ty, int tz, TileEntityChest chest, BlockChest block) {
        int type = block.field_149956_a;
        for (int[] offset : HORIZONTAL) {
            int nx = tx + offset[0];
            int nz = tz + offset[1];
            if (!worldObj.blockExists(nx, ty, nz)) {
                continue;
            }
            Block neighbour = worldObj.getBlock(nx, ty, nz);
            if (!(neighbour instanceof BlockChest) || ((BlockChest) neighbour).field_149956_a != type) {
                continue;
            }
            TileEntity otherTile = worldObj.getTileEntity(nx, ty, nz);
            if (!(otherTile instanceof TileEntityChest) || otherTile == chest) {
                continue;
            }
            TileEntityChest other = (TileEntityChest) otherTile;
            boolean otherFirst = offset[0] + offset[1] < 0;
            TileEntityChest first = otherFirst ? other : chest;
            TileEntityChest second = otherFirst ? chest : other;
            return new InventoryLargeChest("container.chestDouble", first, second);
        }
        return chest;
    }

    private NetworkView currentView() {
        if (worldObj == null) {
            return null;
        }
        try {
            return NetworkCache.view(worldObj, xCoord, yCoord, zCoord);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                "Transfer Calculator operation failed",
                ignored);
            return null;
        }
    }

    @Override
    public List<IInventory> networkInventories() {
        if (worldObj == null) {
            return null;
        }
        NetworkView view = currentView();
        if (view == null) {
            return null;
        }
        if (view == cachedView && cachedNetwork != null && cachedMode == settings.mode()) {
            return cachedNetwork;
        }
        cachedView = view;
        cachedMode = settings.mode();
        cachedNetwork = buildNetwork(view);
        return cachedNetwork;
    }

    private List<IInventory> buildNetwork(NetworkView view) {
        if (view.storages()
            .isEmpty()) {
            return Collections.emptyList();
        }
        List<ConnectorRef> ordered = settings.mode() == TransferMode.EXPORT ? view.takeOrder() : view.storages();
        Set<StorageAccess.StorageKey> seen = new HashSet<StorageAccess.StorageKey>();
        Object containerIdentity = containerStorageIdentity();
        List<IInventory> result = new ArrayList<IInventory>();
        int tx = targetX();
        int ty = targetY();
        int tz = targetZ();
        for (ConnectorRef connector : ordered) {
            if (connector == null || !connector.alive()) {
                continue;
            }
            if (connector.targetX() == tx && connector.targetY() == ty && connector.targetZ() == tz) {
                continue;
            }
            StorageAccess.Storage storage;
            try {
                storage = connector.storage();
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                    "Transfer Calculator operation failed",
                    ignored);
                storage = null;
            }
            if (storage == null) {
                continue;
            }
            StorageAccess.StorageKey key = storage.key();
            if (key != null && !seen.add(key)) {
                continue;
            }
            if (containerIdentity != null && storage.bulk() != null
                && storage.bulk()
                    .getStorageIdentity() == containerIdentity) {
                continue;
            }
            result.add(new ConnectorInventory(connector));
        }
        return result;
    }

    private Object containerStorageIdentity() {
        if (worldObj == null || !worldObj.blockExists(targetX(), targetY(), targetZ())) {
            return null;
        }
        try {
            StorageAccess.Storage storage = StorageAccess
                .at(new WorldStorageWorld(worldObj), targetX(), targetY(), targetZ(), touchedFace());
            if (storage == null || storage.bulk() == null) {
                return null;
            }
            return storage.bulk()
                .getStorageIdentity();
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                "Transfer Calculator operation failed",
                ignored);
            return null;
        }
    }

    @Override
    public void statusChanged(String status) {
        syncRevision++;
        markDirty();
    }

    @Override
    public void activeChanged(boolean active) {
        if (worldObj != null && !worldObj.isRemote) {
            BlockTransferCalculator.setActive(worldObj, xCoord, yCoord, zCoord, active);
        }
    }

    @Override
    public FluidSide fluidSide(int face) {
        if (worldObj == null || face < 0 || face >= SideModes.FACES) {
            return null;
        }
        int tx = targetX();
        int ty = targetY();
        int tz = targetZ();
        try {
            if (!worldObj.blockExists(tx, ty, tz)) {
                return null;
            }
            TileEntity tile = worldObj.getTileEntity(tx, ty, tz);
            if (tile instanceof IFluidHandler) {
                return new ForgeFluidSide((IFluidHandler) tile, ForgeDirection.getOrientation(face));
            }
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                "Transfer Calculator operation failed",
                ignored);
            return null;
        }
        return null;
    }

    @Override
    public TerminalFluids networkFluids() {
        NetworkView view = currentView();
        return view == null ? null : new NetworkFluids(view);
    }

    @Override
    public boolean hasNetworkSystem() {
        NetworkView view = currentView();
        if (view == null) {
            return false;
        }
        if (!view.storages()
            .isEmpty()) {
            return true;
        }
        for (NetworkView.Site site : view.sites()) {
            try {
                if (!view.world()
                    .isLoaded(site.x(), site.y(), site.z())) {
                    continue;
                }
                if (view.world()
                    .getTileEntity(
                        site.x(),
                        site.y(),
                        site.z()) instanceof io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController) {
                    return true;
                }
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                    "Transfer Calculator operation failed",
                    ignored);
                // An unreadable site is not a storage.
            }
        }
        return false;
    }

    @Override
    public TransferOrders orderService() {
        return TransferCalculatorOrders.service(worldObj);
    }

    @Override
    public TransferEnergy.Node energyTarget() {
        if (worldObj == null || !settings.energyMode()) {
            return null;
        }
        return TransferCalculatorEnergy.target(worldObj, targetX(), targetY(), targetZ(), touchedFace());
    }

    @Override
    public TransferEnergy.Node networkEnergy() {
        if (worldObj == null) {
            return null;
        }
        NetworkView view = currentView();
        return TransferCalculatorEnergy.network(view);
    }

    @Override
    public boolean energyFedRecently() {
        return inlet.fedRecently();
    }

    /** RF/FE input 1:1 on the front face, exposed directly like the original capability. */
    public int receiveEnergy(int maxReceive, boolean simulate) {
        return receiveEnergy(null, maxReceive, simulate);
    }

    public int receiveEnergy(ForgeDirection side, int maxReceive, boolean simulate) {
        if (worldObj == null || worldObj.isRemote || !settings.energyMode()) {
            return 0;
        }
        if (side != null && side != ForgeDirection.UNKNOWN && side.ordinal() != facing()) {
            return 0;
        }
        NetworkView view = currentView();
        if (view == null) {
            return 0;
        }
        TransferEnergy.Node network = TransferCalculatorEnergy.network(view);
        if (network == null) {
            return 0;
        }
        int accepted = inlet.receive(network, maxReceive, simulate);
        if (accepted > 0 && !simulate) {
            worker.inletFed(this);
            markDirty();
        }
        return accepted;
    }

    public int extractEnergy(int maxExtract, boolean simulate) {
        return 0;
    }

    public int extractEnergy(ForgeDirection side, int maxExtract, boolean simulate) {
        return 0;
    }

    public int getEnergyStored() {
        return getEnergyStored(null);
    }

    public int getEnergyStored(ForgeDirection side) {
        if (worldObj == null || !settings.energyMode()) {
            return 0;
        }
        if (side != null && side != ForgeDirection.UNKNOWN && side.ordinal() != facing()) {
            return 0;
        }
        NetworkView view = currentView();
        TransferEnergy.Node network = view == null ? null : TransferCalculatorEnergy.network(view);
        if (network == null) {
            return 0;
        }
        return (int) Math.min(Integer.MAX_VALUE, Math.max(0L, network.stored()));
    }

    public int getMaxEnergyStored() {
        return getMaxEnergyStored(null);
    }

    public int getMaxEnergyStored(ForgeDirection side) {
        if (worldObj == null || !settings.energyMode()) {
            return 0;
        }
        if (side != null && side != ForgeDirection.UNKNOWN && side.ordinal() != facing()) {
            return 0;
        }
        NetworkView view = currentView();
        TransferEnergy.Node network = view == null ? null : TransferCalculatorEnergy.network(view);
        if (network == null) {
            return 0;
        }
        return (int) Math.min(Integer.MAX_VALUE, Math.max(0L, network.capacity()));
    }

    public boolean canExtract() {
        return false;
    }

    public boolean canReceive() {
        return settings.energyMode();
    }

    public boolean canConnectEnergy(ForgeDirection side) {
        return settings.energyMode() && (side == null || side == ForgeDirection.UNKNOWN || side.ordinal() == facing());
    }

    @Override
    public TransferOrders.Backend orderBackend() {
        if (worldObj == null || worldObj.isRemote) {
            return null;
        }
        if (orderBackend == null) {
            orderBackend = new TransferCalculatorOrders(this);
        }
        return orderBackend;
    }

    public void wake() {
        worker.wake();
    }

    /** Called after any setting changed from the window so the next tick runs and the window syncs. */
    public void markSettingsChanged() {
        worker.wake();
        worker.clearStatus();
        inlet.reset();
        cachedNetwork = null;
        cachedView = null;
        syncRevision++;
        markDirty();
    }

    public boolean addFilter(int page, ItemStack stack) {
        if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
            return false;
        }
        io.github.miguelsilvaporto.sccport.transfer.FilterList list = page == 1 ? settings.exportList()
            : settings.importList();
        for (int slot = 0; slot < 27; slot++) {
            if (list.getFilter(slot) == null) {
                if (list.setFilter(slot, stack)) {
                    markSettingsChanged();
                    return true;
                }
                return false;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------------------------------------
    // NBT, syncing and block lifecycle
    // ---------------------------------------------------------------------------------------------

    public void readSettingsFromStack(ItemStack stack) {
        ItemTransferCalculator.readSettings(stack, settings);
        worker.engine()
            .resetCursors();
        worker.clearStatus();
        inlet.reset();
        cachedNetwork = null;
        cachedView = null;
        syncRevision++;
        markDirty();
    }

    public void writeState(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        worker.writeState(tag);
    }

    public void readState(NBTTagCompound tag) {
        worker.readState(tag);
        inlet.reset();
        cachedNetwork = null;
        cachedView = null;
        syncRevision++;
    }

    /** Tag sent to the open window: all settings, state, tier, facing and the block in front. */
    public NBTTagCompound syncTag() {
        NBTTagCompound tag = new NBTTagCompound();
        worker.writeState(tag);
        tag.setString("tier", tier.id());
        tag.setInteger("facing", facing());
        tag.setString("targetBlock", targetBlockName());
        tag.setInteger("revision", syncRevision);
        return tag;
    }

    public String targetBlockName() {
        if (worldObj == null) {
            return "";
        }
        int tx = targetX();
        int ty = targetY();
        int tz = targetZ();
        try {
            if (!worldObj.blockExists(tx, ty, tz)) {
                return "";
            }
            Block block = worldObj.getBlock(tx, ty, tz);
            if (block == null || block.getMaterial() == net.minecraft.block.material.Material.air) {
                return "";
            }
            String name = Block.blockRegistry.getNameForObject(block);
            return name == null ? "" : name;
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                "Transfer Calculator operation failed",
                ignored);
            return "";
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        readState(tag);
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        writeState(tag);
    }

    @Override
    public net.minecraft.network.Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        writeState(tag);
        tag.setString("tier", tier.id());
        tag.setInteger("facing", facing());
        tag.setString("targetBlock", targetBlockName());
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity pkt) {
        if (pkt == null) {
            return;
        }
        readState(pkt.func_148857_g());
        if (worldObj != null && worldObj.isRemote) {
            worldObj
                .markBlockRangeForRenderUpdate(xCoord - 1, yCoord - 1, zCoord - 1, xCoord + 1, yCoord + 1, zCoord + 1);
        }
    }

    @Override
    public void validate() {
        super.validate();
        joined = false;
        if (worldObj == null) {
            return;
        }
        if (!worldObj.isRemote) {
            worker.staggerAt(xCoord, yCoord, zCoord);
            NetworkCache.invalidateChunk(worldObj, xCoord >> 4, zCoord >> 4);
        }
        join();
    }

    /**
     * Learns from the block; put off while its chunk is still loading, asking then would load the chunk without end.
     */
    private void join() {
        if (!worldObj.blockExists(xCoord, yCoord, zCoord)) {
            return;
        }
        joined = true;
        Block block = worldObj.getBlock(xCoord, yCoord, zCoord);
        if (block instanceof BlockTransferCalculator) {
            setTier(((BlockTransferCalculator) block).tier());
            worker.syncActive(BlockTransferCalculator.isActive(worldObj.getBlockMetadata(xCoord, yCoord, zCoord)));
        }
    }

    @Override
    public void invalidate() {
        super.invalidate();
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

    /** The game would throw the block away and make an empty one whenever only its metadata changes. */
    @Override
    public boolean shouldRefresh(net.minecraft.block.Block oldBlock, net.minecraft.block.Block newBlock, int oldMeta,
        int newMeta, net.minecraft.world.World world, int x, int y, int z) {
        return oldBlock != newBlock;
    }
}
