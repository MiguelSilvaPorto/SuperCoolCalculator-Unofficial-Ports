package io.github.miguelsilvaporto.sccport.sky;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;

/**
 * Tile entity wrapper of the Sky Harvester. No world query happens on load; the core surveys
 * the two masts on its first server tick. Inventory and state are synced for the window.
 */
public class TileEntitySkyHarvester extends TileEntity implements IInventory, ISidedInventory {

    public static final String INVENTORY_NAME = "container.scc_sky.harvester";

    private final SkyHarvesterCore core = new SkyHarvesterCore();
    private SkyHarvesterWorldImpl adapter;

    public SkyHarvesterCore core() {
        return core;
    }

    public void nudgeSurvey() {
        core.nudgeSurvey();
    }

    public void remove() {
        core.remove();
    }

    public java.util.List<ItemStack> drain() {
        return core.drain();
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
        core.setWorldKey(worldObj);
        if (adapter == null) {
            adapter = new SkyHarvesterWorldImpl(worldObj, xCoord, yCoord, zCoord);
        }
        core.tick(adapter);
        if (core.consumeDirty()) {
            markDirty();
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
        if (worldObj != null) {
            core.setWorldKey(worldObj);
        }
    }

    @Override
    public void invalidate() {
        core.remove();
        super.invalidate();
    }

    @Override
    public void onChunkUnload() {
        core.remove();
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
        ItemStack previous = core.getStack(index);
        core.setStack(index, stack);
        if (index == SkyHarvesterCore.SLOT_LENS && previous == null
            && stack != null
            && stack.getItem() instanceof LensItem
            && worldObj != null
            && !worldObj.isRemote) {
            worldObj.playSoundEffect(xCoord + 0.5D, yCoord + 1.0D, zCoord + 0.5D, "scc_sky:lens_insert", 0.6F, 1.0F);
        }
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
        if (player == null || worldObj == null) {
            return false;
        }
        if (!worldObj.blockExists(xCoord, yCoord, zCoord)) {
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
        return new int[] { 0, 1, 2, 3, 4, 5 };
    }

    @Override
    public boolean canInsertItem(int index, ItemStack stack, int side) {
        return index == SkyHarvesterCore.SLOT_LENS && core.isItemValidForSlot(index, stack);
    }

    @Override
    public boolean canExtractItem(int index, ItemStack stack, int side) {
        return index >= SkyHarvesterCore.SLOT_FIRST_OUTPUT && index < SkyHarvesterCore.SLOTS;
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
        core.setWorldKey(worldObj);
    }

    @Override
    public Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        core.writeNBT(tag);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
        if (packet == null || packet.func_148857_g() == null) {
            return;
        }
        core.readNBT(packet.func_148857_g());
        if (worldObj != null && worldObj.isRemote) {
            worldObj
                .markBlockRangeForRenderUpdate(xCoord - 1, yCoord - 2, zCoord - 1, xCoord + 1, yCoord + 4, zCoord + 1);
        }
    }

    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        return AxisAlignedBB.getBoundingBox(
            xCoord - 32.0D,
            yCoord - 32.0D,
            zCoord - 32.0D,
            xCoord + 33.0D,
            yCoord + 260.0D,
            zCoord + 33.0D);
    }

    @Override
    public double getMaxRenderDistanceSquared() {
        return 256.0D * 256.0D * 4.0D;
    }
}
