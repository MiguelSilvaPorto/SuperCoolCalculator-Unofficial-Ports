/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Constellation Pedestal tile entity: holds the Orbit Formation and the slot count.
 * The satellite slots are placeholders derived from the formation NBT (no item duplication).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;

/** Slot 0 is the real Orbit Formation; satellites live in its NBT. */
public class TileEntityConstellationPedestal extends TileEntity implements IInventory {

    public static final int MIN_SLOTS = 4;
    public static final int MAX_SLOTS = 6;

    private ItemStack formation;
    private int slots = MIN_SLOTS;

    public int slots() {
        return Math.max(MIN_SLOTS, Math.min(MAX_SLOTS, slots));
    }

    public void setSlots(int value) {
        int next = Math.max(MIN_SLOTS, Math.min(MAX_SLOTS, value));
        if (next != slots) {
            slots = next;
            sync();
        }
    }

    public ItemStack formation() {
        return formation;
    }

    public int[] ring() {
        return formation == null ? new int[] { -1, -1, -1, -1 } : ItemOrbitFormation.ring(formation);
    }

    private void sync() {
        markDirty();
        if (worldObj != null && !worldObj.isRemote && worldObj.blockExists(xCoord, yCoord, zCoord)) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }

    @Override
    public int getSizeInventory() {
        return 1;
    }

    @Override
    public ItemStack getStackInSlot(int index) {
        return index == 0 ? formation : null;
    }

    @Override
    public ItemStack decrStackSize(int index, int count) {
        if (index != 0 || formation == null || count <= 0) {
            return null;
        }
        if (formation.stackSize <= count) {
            ItemStack taken = formation;
            formation = null;
            sync();
            return taken;
        }
        ItemStack taken = formation.splitStack(count);
        sync();
        return taken;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int index) {
        if (index != 0 || formation == null) {
            return null;
        }
        ItemStack taken = formation;
        formation = null;
        return taken;
    }

    @Override
    public void setInventorySlotContents(int index, ItemStack stack) {
        if (index != 0) {
            return;
        }
        if (stack != null && (stack.stackSize <= 0 || !(stack.getItem() instanceof ItemOrbitFormation))) {
            if (!(stack.getItem() instanceof ItemOrbitFormation)) {
                return;
            }
        }
        formation = stack;
        if (formation != null && formation.stackSize > getInventoryStackLimit()) {
            formation.stackSize = getInventoryStackLimit();
        }
        sync();
    }

    @Override
    public String getInventoryName() {
        return "scc_cosmos.constellation_pedestal";
    }

    @Override
    public boolean hasCustomInventoryName() {
        return false;
    }

    @Override
    public int getInventoryStackLimit() {
        return 1;
    }

    @Override
    public void markDirty() {
        super.markDirty();
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        return player != null && worldObj != null
            && worldObj.blockExists(xCoord, yCoord, zCoord)
            && player.getDistanceSq(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D) <= 64.0D;
    }

    @Override
    public void openInventory() {}

    @Override
    public void closeInventory() {}

    @Override
    public boolean isItemValidForSlot(int index, ItemStack stack) {
        return index == 0 && stack != null && stack.getItem() instanceof ItemOrbitFormation;
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setInteger("PedestalSlots", slots);
        if (formation != null) {
            NBTTagCompound item = new NBTTagCompound();
            formation.writeToNBT(item);
            tag.setTag("Formation", item);
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        slots = Math.max(
            MIN_SLOTS,
            Math.min(MAX_SLOTS, tag.hasKey("PedestalSlots") ? tag.getInteger("PedestalSlots") : MIN_SLOTS));
        formation = tag.hasKey("Formation") ? ItemStack.loadItemStackFromNBT(tag.getCompoundTag("Formation")) : null;
    }

    @Override
    public Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        writeToNBT(tag);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
        if (packet != null && packet.func_148857_g() != null) {
            readFromNBT(packet.func_148857_g());
        }
    }
}
