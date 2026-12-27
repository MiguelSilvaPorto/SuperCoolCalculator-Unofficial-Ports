/*
 * Logic and values ported from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt for the original files.
 */
package io.github.miguelsilvaporto.sccport.iface;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;

/**
 * What a Storage Connector of another network sees when it faces an Interface: the remote
 * network's whole item stock, one slot per kind plus one insert-only slot. Networks are not joined;
 * this is a view. It resolves through {@link InterfaceEngine#resolveNetwork} so a circle of two
 * Interfaces cannot recurse or count the same storage twice.
 */
public final class SubnetInventory implements ISidedInventory {

    private final List<IInventory> remoteNetwork;
    private final Object remoteNetworkId;

    public SubnetInventory(List<IInventory> remoteNetwork) {
        this(remoteNetwork, remoteNetwork == null ? new Object() : remoteNetwork);
    }

    public SubnetInventory(List<IInventory> remoteNetwork, Object remoteNetworkId) {
        this.remoteNetwork = remoteNetwork == null ? Collections.<IInventory>emptyList() : remoteNetwork;
        this.remoteNetworkId = remoteNetworkId == null ? this.remoteNetwork : remoteNetworkId;
    }

    Object remoteNetworkId() {
        return remoteNetworkId;
    }

    List<IInventory> remoteNetwork() {
        return remoteNetwork;
    }

    private List<IInventory> resolved() {
        return InterfaceEngine.resolveNetwork(remoteNetwork, remoteNetworkId);
    }

    /** Rows in current network order, or null when the remote network has no storage at all. */
    private Map<ItemKey, Long> rows() {
        List<IInventory> inventories;
        try {
            inventories = resolved();
        } catch (Throwable thrown) {
            return null;
        }
        if (inventories.isEmpty()) {
            return null;
        }
        try {
            return new LinkedHashMap<ItemKey, Long>(StorageLogic.list(inventories));
        } catch (Throwable thrown) {
            return null;
        }
    }

    private static ItemStack offer(ItemKey key, long count) {
        if (key == null || count <= 0L) {
            return null;
        }
        ItemStack stack = key.toStack(1);
        int max = Math.max(1, stack.getMaxStackSize());
        stack.stackSize = (int) Math.min(count, max);
        return stack.stackSize <= 0 ? null : stack;
    }

    private static ItemKey keyAt(Map<ItemKey, Long> rows, int slot) {
        if (rows == null || slot < 0 || slot >= rows.size()) {
            return null;
        }
        int index = 0;
        for (ItemKey key : rows.keySet()) {
            if (index == slot) {
                return key;
            }
            index++;
        }
        return null;
    }

    private static long countAt(Map<ItemKey, Long> rows, ItemKey key) {
        Long count = rows.get(key);
        return count == null ? 0L : count.longValue();
    }

    @Override
    public int getSizeInventory() {
        Map<ItemKey, Long> rows = rows();
        return rows == null ? 0 : rows.size() + 1;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        Map<ItemKey, Long> rows = rows();
        ItemKey key = keyAt(rows, slot);
        return key == null ? null : offer(key, countAt(rows, key));
    }

    @Override
    public ItemStack decrStackSize(int slot, int count) {
        if (count <= 0) {
            return null;
        }
        Map<ItemKey, Long> rows = rows();
        ItemKey key = keyAt(rows, slot);
        if (key == null) {
            return null;
        }
        long available = countAt(rows, key);
        ItemStack prototype = key.toStack(1);
        int max = Math.max(1, prototype.getMaxStackSize());
        int amount = (int) Math.min(Math.min((long) count, available), max);
        if (amount <= 0) {
            return null;
        }
        try {
            return StorageLogic.extract(resolved(), prototype, amount, false);
        } catch (Throwable thrown) {
            return null;
        }
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        return getStackInSlot(slot);
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        if (slot < 0 || slot >= getSizeInventory()
            || stack == null
            || stack.stackSize <= 0
            || stack.getItem() == null) {
            return;
        }
        if (!isItemValidForSlot(slot, stack)) {
            return;
        }
        try {
            StorageLogic.insert(resolved(), stack.copy(), false);
        } catch (Throwable ignored) {
            // A throwing inventory on the remote side must not break this view.
        }
    }

    @Override
    public String getInventoryName() {
        return "container.scc_subnet";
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
    public void markDirty() {}

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        return true;
    }

    @Override
    public void openInventory() {}

    @Override
    public void closeInventory() {}

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        if (slot < 0 || slot >= getSizeInventory()
            || stack == null
            || stack.stackSize <= 0
            || stack.getItem() == null) {
            return false;
        }
        try {
            return StorageLogic.insert(resolved(), stack.copy(), true) == null;
        } catch (Throwable thrown) {
            return false;
        }
    }

    @Override
    public int[] getAccessibleSlotsFromSide(int side) {
        if (side < 0 || side > 5) {
            return new int[0];
        }
        int size = getSizeInventory();
        int[] slots = new int[size];
        for (int i = 0; i < size; i++) {
            slots[i] = i;
        }
        return slots;
    }

    @Override
    public boolean canInsertItem(int slot, ItemStack stack, int side) {
        return isItemValidForSlot(slot, stack);
    }

    @Override
    public boolean canExtractItem(int slot, ItemStack stack, int side) {
        Map<ItemKey, Long> rows = rows();
        return keyAt(rows, slot) != null;
    }
}
