/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Tile entity wrapper of the Stellar Cradle, adapted from Super Cool Calculator 1.7.3 by
 * XxRonaldxX (MIT), file star/StellarCradleBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;

import io.github.miguelsilvaporto.sccport.facade.FacadeLight;
import io.github.miguelsilvaporto.sccport.settings.BlockSettingsHost;

/**
 * Tile entity wrapper of the Stellar Cradle. No world query happens while loading NBT: the
 * core surveys the structure on its server tick and never loads a chunk.
 */
public class TileEntityStellarCradle extends TileEntity implements IInventory, ISidedInventory, BlockSettingsHost {

    public static final String INVENTORY_NAME = "container.scc_cradle.cradle";

    private final CradleCore core;
    private CradleWorldImpl adapter;
    private boolean lastLit;
    private boolean litKnown;

    public TileEntityStellarCradle() {
        this(3);
    }

    public TileEntityStellarCradle(int size) {
        this.core = new CradleCore(size);
    }

    public CradleCore core() {
        return core;
    }

    @Override
    public NBTTagCompound captureSettings() {
        return core.captureSettings();
    }

    @Override
    public void applySettings(NBTTagCompound settings) {
        core.applySettings(settings);
        markDirty();
        syncNow();
    }

    public void nudgeSurvey() {
        core.nudgeSurvey();
    }

    public List<ItemStack> drain() {
        return core.drainAll();
    }

    public void setFilter(int slot, Item item) {
        core.setFilter(slot, item);
        markDirty();
        syncNow();
    }

    public void toggleFeeding() {
        core.toggleFeeding();
        markDirty();
        syncNow();
    }

    public void cycleKeep() {
        core.cycleKeep();
        markDirty();
        syncNow();
    }

    public void toggleOrderFood() {
        core.toggleOrderFood();
        markDirty();
        syncNow();
    }

    @Override
    public boolean canUpdate() {
        return true;
    }

    @Override
    public void updateEntity() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        core.setPosition(xCoord, yCoord, zCoord);
        if (worldObj.blockExists(xCoord, yCoord, zCoord)) {
            net.minecraft.block.Block block = worldObj.getBlock(xCoord, yCoord, zCoord);
            if (block instanceof BlockStellarCradle) {
                int size = ((BlockStellarCradle) block).size();
                if (size != core.buildSize()) {
                    core.setSize(size);
                }
            }
        }
        if (adapter == null || adapter.world() != worldObj) {
            adapter = new CradleWorldImpl(worldObj, xCoord, yCoord, zCoord, core.buildSize(), core);
        }
        adapter.setPosition(xCoord, yCoord, zCoord, core.buildSize());
        adapter.beginTick();
        core.tick(adapter);
        if (core.consumeDirty()) {
            markDirty();
        }
        boolean lit = core.stage()
            .live() && core.isFormed();
        if (!litKnown || lit != lastLit) {
            litKnown = true;
            lastLit = lit;
            BlockStellarCradle.setLit(worldObj, xCoord, yCoord, zCoord, lit);
        }
    }

    public void syncNow() {
        if (worldObj != null && !worldObj.isRemote && worldObj.blockExists(xCoord, yCoord, zCoord)) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
            markDirty();
        }
    }

    @Override
    public void validate() {
        super.validate();
        if (worldObj != null && !worldObj.isRemote) {
            CradleTracker.track(worldObj, core);
            FacadeLight.refreshLoaded(this);
        }
    }

    @Override
    public void invalidate() {
        if (worldObj != null) {
            CradleTracker.untrack(worldObj, core);
        }
        super.invalidate();
    }

    @Override
    public void onChunkUnload() {
        if (worldObj != null) {
            CradleTracker.untrack(worldObj, core);
        }
        super.onChunkUnload();
    }

    // ------------------------------------------------------------------ inventory

    @Override
    public int getSizeInventory() {
        return core.getSizeInventory();
    }

    @Override
    public ItemStack getStackInSlot(int index) {
        return core.getStack(index);
    }

    @Override
    public ItemStack decrStackSize(int index, int count) {
        ItemStack result = core.decrStackSize(index, count);
        if (result != null) {
            syncNow();
        }
        return result;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int index) {
        ItemStack stack = core.getStack(index);
        core.setStack(index, null);
        return stack;
    }

    @Override
    public void setInventorySlotContents(int index, ItemStack stack) {
        core.setStack(index, stack);
        syncNow();
    }

    @Override
    public String getInventoryName() {
        return INVENTORY_NAME;
    }

    @Override
    public boolean hasCustomInventoryName() {
        return false;
    }

    @Override
    public int getInventoryStackLimit() {
        return 64;
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        if (player == null || worldObj == null || !worldObj.blockExists(xCoord, yCoord, zCoord)) {
            return false;
        }
        return worldObj.getTileEntity(xCoord, yCoord, zCoord) == this
            && player.getDistanceSq(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D) <= 64.0D;
    }

    @Override
    public void openInventory() {}

    @Override
    public void closeInventory() {}

    @Override
    public boolean isItemValidForSlot(int index, ItemStack stack) {
        return core.isItemValidForSlot(index, stack);
    }

    @Override
    public int[] getAccessibleSlotsFromSide(int side) {
        return new int[] { CradleCore.SLOT_SEED, CradleCore.SLOT_MATTER, CradleCore.SLOT_OUTPUT };
    }

    @Override
    public boolean canInsertItem(int index, ItemStack stack, int side) {
        return core.canInsertAutomation(index, stack);
    }

    @Override
    public boolean canExtractItem(int index, ItemStack stack, int side) {
        return core.canExtractAutomation(index);
    }

    // ------------------------------------------------------------------ save and sync

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        core.writeNBT(tag);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        core.readNBT(tag);
    }

    @Override
    public net.minecraft.util.AxisAlignedBB getRenderBoundingBox() {
        int inflate = core.reach() + 7;
        double top = core.isGreat() ? 230.0D : 5 + core.buildSize() / 2;
        return net.minecraft.util.AxisAlignedBB.getBoundingBox(
            xCoord - inflate,
            yCoord - 2.0D,
            zCoord - inflate,
            xCoord + 1.0D + inflate,
            yCoord + 1.0D + 2.0D + top,
            zCoord + 1.0D + inflate);
    }

    @Override
    public double getMaxRenderDistanceSquared() {
        return 128.0D * 128.0D;
    }

    @Override
    public Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        core.writeNBT(tag);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
        if (packet != null && packet.func_148857_g() != null) {
            core.readNBT(packet.func_148857_g());
            if (worldObj != null) {
                worldObj.markBlockRangeForRenderUpdate(xCoord, yCoord, zCoord, xCoord, yCoord, zCoord);
            }
        }
    }

    /** The game would throw the block away and make an empty one whenever only its metadata changes. */
    @Override
    public boolean shouldRefresh(net.minecraft.block.Block oldBlock, net.minecraft.block.Block newBlock, int oldMeta,
        int newMeta, net.minecraft.world.World world, int x, int y, int z) {
        return oldBlock != newBlock;
    }
}
