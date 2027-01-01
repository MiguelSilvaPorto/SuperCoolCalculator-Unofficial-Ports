/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Energizing Socket tile entity adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * compat/powah/EnergizingSocketBlockEntity.java, with a CoFH RF receiver above instead of Powah.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.tools;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.gear.GearNetworkEnergy;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Eight rod slots, internal FE buffer, SCC network consumer and CoFH RF receiver input. */
public class TileEntityEnergizingSocket extends TileEntity implements IInventory, ISidedInventory {

    public static final int SLOTS = SocketState.SLOTS;
    private static final int[] ACCESSIBLE = { 0, 1, 2, 3, 4, 5, 6, 7 };

    private final ItemStack[] rods = new ItemStack[SLOTS];
    private final SocketState state = new SocketState();
    private transient boolean rodsChanged = true;
    private transient int timer;
    private transient long lastSyncedEnergy = -1L;

    private final SocketGrid grid = new SocketGrid() {

        @Override
        public long drawPower(long amount) {
            if (worldObj == null || amount <= 0L) {
                return 0L;
            }
            NetworkView view = NetworkCache.view(worldObj, xCoord, yCoord, zCoord);
            return GearNetworkEnergy.draw(
                worldObj,
                view,
                amount,
                false,
                io.github.miguelsilvaporto.sccport.controller.PowerGroups.MACHINES);
        }
    };

    public TileEntityEnergizingSocket() {}

    public SocketState socketState() {
        return state;
    }

    public ItemStack rod(int slot) {
        return slot >= 0 && slot < rods.length ? rods[slot] : null;
    }

    public SocketState getState() {
        return state;
    }

    public long energy() {
        return state.energy();
    }

    public long capacity() {
        recomputeIfNeeded();
        return state.capacity();
    }

    public long rate() {
        recomputeIfNeeded();
        return state.rate();
    }

    public int rodCount() {
        recomputeIfNeeded();
        return state.rodCount();
    }

    public int warm() {
        return state.warm();
    }

    public int socketStateValue() {
        return state.state();
    }

    public boolean beaming() {
        return state.beaming();
    }

    public int beamHold() {
        return state.beamHold();
    }

    private void recomputeIfNeeded() {
        if (rodsChanged && (worldObj == null || !worldObj.isRemote)) {
            state.recompute(rods);
            rodsChanged = false;
        }
    }

    /** Receives external RF from CoFH (or tests) up to rate and capacity. */
    public int receiveExternal(int maxReceive, boolean simulate) {
        if (worldObj != null && worldObj.isRemote) {
            return 0;
        }
        recomputeIfNeeded();
        int accepted = state.receiveExternal(maxReceive, simulate);
        if (!simulate && accepted > 0) {
            markDirty();
        }
        return accepted;
    }

    public int getEnergyStoredValue() {
        return (int) Math.min(Integer.MAX_VALUE, state.energy());
    }

    public int getMaxEnergyStoredValue() {
        recomputeIfNeeded();
        return (int) Math.min(Integer.MAX_VALUE, state.capacity());
    }

    public boolean insertRod(ItemStack stack) {
        if (!SocketRods.isRod(stack) || stack.stackSize <= 0) {
            return false;
        }
        for (int i = 0; i < rods.length; i++) {
            if (rods[i] != null && rods[i].stackSize > 0) {
                continue;
            }
            ItemStack copy = stack.copy();
            copy.stackSize = 1;
            rods[i] = copy;
            markChanged();
            return true;
        }
        return false;
    }

    public List<ItemStack> drainRods() {
        List<ItemStack> result = new ArrayList<ItemStack>();
        for (int i = 0; i < rods.length; i++) {
            if (rods[i] != null && rods[i].stackSize > 0) {
                result.add(rods[i].copy());
            }
            rods[i] = null;
        }
        if (!result.isEmpty()) {
            markChanged();
        }
        return result;
    }

    /** Takes the buffer out and zeroes it; used by block break and tests. */
    public long drainEnergy() {
        long amount = state.energy();
        if (amount > 0L) {
            state.dropEnergy(amount);
            markDirty();
        }
        return amount;
    }

    /** Break helper: gives the buffer back to the SCC network (unaccepted remainder is lost). */
    public long releaseEnergyToNetwork() {
        long amount = drainEnergy();
        if (amount > 0L && worldObj != null && !worldObj.isRemote) {
            try {
                NetworkView view = NetworkCache.view(worldObj, xCoord, yCoord, zCoord);
                GearNetworkEnergy.giveBack(
                    worldObj,
                    view,
                    amount,
                    io.github.miguelsilvaporto.sccport.controller.PowerGroups.MACHINES);
            } catch (Throwable ignored) {
                // Original dropped leftovers when the grid could not take them.
            }
        }
        return amount;
    }

    @Override
    public void updateEntity() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        timer++;
        if (timer % 20 == 0) {
            rodsChanged = true;
        }
        recomputeIfNeeded();
        SocketEnergyTarget target = state.rodCount() > 0 && state.rate() > 0L
            ? SocketCompat.targetAbove(worldObj, xCoord, yCoord, zCoord)
            : SocketEnergyTarget.NONE;
        long beforeEnergy = state.energy();
        int beforeState = state.state();
        boolean beforeBeam = state.beaming();
        state.tick(target, grid);
        if (state.energy() != beforeEnergy) {
            markDirty();
        }
        // The energy alone is worth one packet a second, not one a tick.
        if (state.state() != beforeState || state.beaming() != beforeBeam
            || timer % 20 == 0 && state.energy() != lastSyncedEnergy) {
            syncNow();
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public AxisAlignedBB getRenderBoundingBox() {
        return AxisAlignedBB.getBoundingBox(xCoord, yCoord, zCoord, xCoord + 1, yCoord + 2, zCoord + 1);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public double getMaxRenderDistanceSquared() {
        return 48.0D * 48.0D;
    }

    @Override
    public boolean canUpdate() {
        return true;
    }

    // ------------------------------------------------------------------ NBT and description sync

    public void writeState(NBTTagCompound tag) {
        NBTTagList list = new NBTTagList();
        for (int i = 0; i < rods.length; i++) {
            if (rods[i] == null || rods[i].stackSize <= 0) {
                continue;
            }
            NBTTagCompound entry = new NBTTagCompound();
            entry.setByte("Slot", (byte) i);
            rods[i].writeToNBT(entry);
            list.appendTag(entry);
        }
        tag.setTag("Rods", list);
        tag.setLong("SocketFE", state.energy());
        tag.setInteger("SocketWarm", state.warm());
        tag.setInteger("SocketState", state.state());
        tag.setBoolean("SocketBeam", state.beaming());
        tag.setLong("SocketRate", state.rate());
        tag.setLong("SocketCap", state.capacity());
        tag.setInteger("SocketRods", state.rodCount());
    }

    public void readState(NBTTagCompound tag) {
        for (int i = 0; i < rods.length; i++) {
            rods[i] = null;
        }
        if (tag != null && tag.hasKey("Rods", 9)) {
            NBTTagList list = tag.getTagList("Rods", 10);
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound entry = list.getCompoundTagAt(i);
                int slot = entry.getByte("Slot") & 255;
                if (slot < 0 || slot >= rods.length) {
                    continue;
                }
                ItemStack stack = ItemStack.loadItemStackFromNBT(entry);
                if (stack != null && stack.stackSize > 0) {
                    rods[slot] = stack;
                }
            }
        }
        if (tag == null) {
            state.restore(0L, 0, 0, false, 0L, 0L, 0);
        } else {
            state.restore(
                tag.getLong("SocketFE"),
                tag.getInteger("SocketWarm"),
                tag.getInteger("SocketState"),
                tag.getBoolean("SocketBeam"),
                tag.getLong("SocketRate"),
                tag.getLong("SocketCap"),
                tag.getInteger("SocketRods"));
        }
        rodsChanged = true;
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        writeState(tag);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        readState(tag);
    }

    @Override
    public Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        writeState(tag);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
        if (packet != null) {
            readState(packet.func_148857_g());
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

    private void syncNow() {
        if (worldObj == null || worldObj.isRemote) {
            return;
        }
        recomputeIfNeeded();
        lastSyncedEnergy = state.energy();
        markDirty();
        worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
    }

    private void markChanged() {
        rodsChanged = true;
        markDirty();
        if (worldObj != null && !worldObj.isRemote) {
            syncNow();
        }
    }

    // ------------------------------------------------------------------ IInventory / ISidedInventory

    @Override
    public int getSizeInventory() {
        return rods.length;
    }

    @Override
    public ItemStack getStackInSlot(int index) {
        return index >= 0 && index < rods.length ? rods[index] : null;
    }

    @Override
    public ItemStack decrStackSize(int index, int amount) {
        if (index < 0 || index >= rods.length || amount <= 0) {
            return null;
        }
        ItemStack stack = rods[index];
        if (stack == null || stack.stackSize <= 0) {
            return null;
        }
        int take = Math.min(amount, stack.stackSize);
        ItemStack result = stack.copy();
        result.stackSize = take;
        int remaining = stack.stackSize - take;
        if (remaining <= 0) {
            rods[index] = null;
        } else {
            ItemStack rest = stack.copy();
            rest.stackSize = remaining;
            rods[index] = rest;
        }
        markChanged();
        return result;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int index) {
        // A closing GUI never removes the rods; they belong to the tile entity.
        return null;
    }

    @Override
    public void setInventorySlotContents(int index, ItemStack stack) {
        if (index < 0 || index >= rods.length) {
            return;
        }
        if (stack == null || stack.stackSize <= 0) {
            if (rods[index] != null) {
                rods[index] = null;
                markChanged();
            }
            return;
        }
        // Whoever calls this has already given the stack away: refusing it here would destroy it.
        rods[index] = stack;
        markChanged();
    }

    @Override
    public String getInventoryName() {
        return "container.energizing_socket";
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
        return !isInvalid();
    }

    @Override
    public void openInventory() {}

    @Override
    public void closeInventory() {}

    @Override
    public boolean isItemValidForSlot(int index, ItemStack stack) {
        return index >= 0 && index < rods.length && SocketRods.isRod(stack);
    }

    @Override
    public int[] getAccessibleSlotsFromSide(int side) {
        return ACCESSIBLE;
    }

    @Override
    public boolean canInsertItem(int slot, ItemStack stack, int side) {
        return isItemValidForSlot(slot, stack);
    }

    @Override
    public boolean canExtractItem(int slot, ItemStack stack, int side) {
        return false;
    }

    /** The game would throw the block away and make an empty one whenever only its metadata changes. */
    @Override
    public boolean shouldRefresh(net.minecraft.block.Block oldBlock, net.minecraft.block.Block newBlock, int oldMeta,
        int newMeta, net.minecraft.world.World world, int x, int y, int z) {
        return oldBlock != newBlock;
    }
}
