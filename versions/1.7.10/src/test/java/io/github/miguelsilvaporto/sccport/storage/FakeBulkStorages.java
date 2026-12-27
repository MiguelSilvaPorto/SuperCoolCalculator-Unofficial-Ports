package io.github.miguelsilvaporto.sccport.storage;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

import com.jaquadro.minecraft.storagedrawers.api.storage.IDrawer;
import com.jaquadro.minecraft.storagedrawers.api.storage.IDrawerGroup;
import com.jaquadro.minecraft.storagedrawers.api.storage.IFractionalDrawer;
import com.jaquadro.minecraft.storagedrawers.api.storage.ISmartGroup;
import com.jaquadro.minecraft.storagedrawers.api.storage.attribute.ILockable;
import com.jaquadro.minecraft.storagedrawers.api.storage.attribute.IVoidable;
import com.jaquadro.minecraft.storagedrawers.api.storage.attribute.LockAttribute;

import powercrystals.minefactoryreloaded.api.IDeepStorageUnit;

/** Reusable in-memory fakes for the optional storage kinds. */
public final class FakeBulkStorages {

    private FakeBulkStorages() {}

    static boolean sameItem(ItemStack first, ItemStack second) {
        ItemKey firstKey = ItemKey.of(first);
        ItemKey secondKey = ItemKey.of(second);
        return firstKey != null && firstKey.equals(secondKey);
    }

    static ItemStack stack(Item item, int count, int damage) {
        return new ItemStack(item, count, damage);
    }

    static class FakeDrawer implements IDrawer, ILockable, IVoidable {

        final int capacity;
        ItemStack prototype;
        int count;
        boolean voidUpgrade;
        boolean lockedPopulated;
        boolean lockedEmpty;
        boolean vending;
        boolean unlimited;
        private final Map<String, Object> extendedData = new HashMap<String, Object>();

        FakeDrawer(int capacity) {
            this.capacity = capacity;
        }

        FakeDrawer put(ItemStack stack, int amount) {
            prototype = stack.copy();
            prototype.stackSize = 1;
            count = Math.min(capacity, Math.max(0, amount));
            return this;
        }

        void setUnlimited(boolean unlimited) {
            this.unlimited = unlimited;
        }

        void setVending(boolean vending) {
            this.vending = vending;
        }

        @Override
        public ItemStack getStoredItemPrototype() {
            return prototype;
        }

        @Override
        public ItemStack getStoredItemCopy() {
            if (prototype == null) {
                return null;
            }
            ItemStack copy = prototype.copy();
            copy.stackSize = count;
            return copy;
        }

        @Override
        public void setStoredItem(ItemStack stack, int amount) {
            if (stack == null || stack.getItem() == null) {
                prototype = null;
                count = 0;
                return;
            }
            prototype = stack.copy();
            prototype.stackSize = 1;
            setStoredItemCount(amount);
        }

        @Override
        public IDrawer setStoredItemRedir(ItemStack stack, int amount) {
            setStoredItem(stack, amount);
            return this;
        }

        @Override
        public boolean isVendingUnlimited() {
            return vending;
        }

        @Override
        public int getStoredItemCount() {
            return vending ? Integer.MAX_VALUE : count;
        }

        @Override
        public void setStoredItemCount(int amount) {
            int clamped = Math.max(0, Math.min(capacity, amount));
            count = clamped;
            if (clamped == 0 && !lockedPopulated) {
                prototype = null;
            }
        }

        @Override
        public int getMaxCapacity() {
            if (unlimited || vending) {
                return Integer.MAX_VALUE;
            }
            return prototype == null ? 0 : capacity;
        }

        @Override
        public int getMaxCapacity(ItemStack stack) {
            if (stack == null || stack.getItem() == null) {
                return 0;
            }
            if (unlimited || vending) {
                return Integer.MAX_VALUE;
            }
            return capacity;
        }

        @Override
        public int getRemainingCapacity() {
            return Math.max(0, getMaxCapacity() - count);
        }

        @Override
        public int getStoredItemStackSize() {
            return prototype == null ? 0 : prototype.getMaxStackSize();
        }

        @Override
        public boolean canItemBeStored(ItemStack stack) {
            if (stack == null || stack.getItem() == null) {
                return false;
            }
            if (prototype == null) {
                return !lockedEmpty;
            }
            return sameItem(prototype, stack);
        }

        @Override
        public boolean canItemBeExtracted(ItemStack stack) {
            return prototype != null && sameItem(prototype, stack);
        }

        @Override
        public boolean isEmpty() {
            return prototype == null;
        }

        @Override
        public Object getExtendedData(String key) {
            return extendedData.get(key);
        }

        @Override
        public void setExtendedData(String key, Object value) {
            extendedData.put(key, value);
        }

        @Override
        public void writeToNBT(net.minecraft.nbt.NBTTagCompound tag) {}

        @Override
        public void readFromNBT(net.minecraft.nbt.NBTTagCompound tag) {}

        @Override
        public boolean isVoid() {
            return voidUpgrade;
        }

        @Override
        public boolean isLocked(LockAttribute attribute) {
            return attribute == LockAttribute.LOCK_POPULATED ? lockedPopulated : lockedEmpty;
        }

        @Override
        public boolean canLock(LockAttribute attribute) {
            return true;
        }

        @Override
        public void setLocked(LockAttribute attribute, boolean locked) {
            if (attribute == LockAttribute.LOCK_POPULATED) {
                lockedPopulated = locked;
            } else {
                lockedEmpty = locked;
            }
        }
    }

    static class FakeDrawerTile extends TileEntity implements IDrawerGroup {

        final FakeDrawer[] drawers;
        int getDrawerCalls;
        int enabledCalls;
        int markDirtyCalls;

        FakeDrawerTile(int drawerCount, int capacity) {
            this(newDrawers(drawerCount, capacity));
        }

        FakeDrawerTile(FakeDrawer[] drawers) {
            this.drawers = drawers;
        }

        private static FakeDrawer[] newDrawers(int count, int capacity) {
            FakeDrawer[] result = new FakeDrawer[count];
            for (int i = 0; i < count; i++) {
                result[i] = new FakeDrawer(capacity);
            }
            return result;
        }

        FakeDrawer drawer(int index) {
            return drawers[index];
        }

        @Override
        public int getDrawerCount() {
            return drawers.length;
        }

        @Override
        public IDrawer getDrawer(int index) {
            getDrawerCalls++;
            if (index < 0 || index >= drawers.length) {
                return null;
            }
            return drawers[index];
        }

        @Override
        public boolean isDrawerEnabled(int index) {
            enabledCalls++;
            return index >= 0 && index < drawers.length;
        }

        @Override
        public com.jaquadro.minecraft.storagedrawers.api.inventory.IDrawerInventory getDrawerInventory() {
            return null;
        }

        @Override
        public boolean markDirtyIfNeeded() {
            markDirtyCalls++;
            return true;
        }
    }

    static class FakeSlaveDrawerTile extends FakeDrawerTile {

        private final FakeDrawerTile controller;

        FakeSlaveDrawerTile(FakeDrawer[] drawers, FakeDrawerTile controller) {
            super(drawers);
            this.controller = controller;
        }

        public FakeDrawerTile getController() {
            return controller;
        }
    }

    static class FakeSidedDrawerTile extends FakeDrawerTile implements ISidedInventory {

        FakeSidedDrawerTile(int drawerCount, int capacity) {
            super(drawerCount, capacity);
        }

        @Override
        public int[] getAccessibleSlotsFromSide(int side) {
            return new int[0];
        }

        @Override
        public boolean canInsertItem(int slot, ItemStack stack, int side) {
            return false;
        }

        @Override
        public boolean canExtractItem(int slot, ItemStack stack, int side) {
            return false;
        }

        @Override
        public int getSizeInventory() {
            return 0;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return null;
        }

        @Override
        public ItemStack decrStackSize(int slot, int count) {
            return null;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            return null;
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {}

        @Override
        public String getInventoryName() {
            return "drawers";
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
            return false;
        }
    }

    static class FakeControllerTile extends FakeDrawerTile implements ISmartGroup {

        int enumerateInsertCalls;
        int enumerateExtractCalls;

        FakeControllerTile(int drawerCount, int capacity) {
            super(drawerCount, capacity);
        }

        FakeControllerTile(FakeDrawer[] drawers) {
            super(drawers);
        }

        @Override
        public Iterable<Integer> enumerateDrawersForInsertion(ItemStack stack, boolean strict) {
            enumerateInsertCalls++;
            List<Integer> result = new ArrayList<Integer>();
            for (int i = 0; i < drawers.length; i++) {
                FakeDrawer drawer = drawers[i];
                if (drawer.canItemBeStored(stack)
                    && (drawer.isEmpty() || drawer.getRemainingCapacity() > 0 || drawer.isVoid())) {
                    result.add(Integer.valueOf(i));
                }
            }
            return result;
        }

        @Override
        public Iterable<Integer> enumerateDrawersForExtraction(ItemStack stack, boolean strict) {
            enumerateExtractCalls++;
            List<Integer> result = new ArrayList<Integer>();
            for (int i = 0; i < drawers.length; i++) {
                FakeDrawer drawer = drawers[i];
                if (drawer.canItemBeExtracted(stack) && drawer.getStoredItemCount() > 0) {
                    result.add(Integer.valueOf(i));
                }
            }
            return result;
        }
    }

    static class FakeFractionalDrawer implements IDrawer, IFractionalDrawer, ILockable, IVoidable {

        private static final int[] RATES = { 81, 9, 1 };

        final FakeCompactingTile tile;
        final int slot;
        final int rate;
        final ItemStack prototype;
        boolean voidUpgrade;

        FakeFractionalDrawer(FakeCompactingTile tile, int slot, ItemStack prototype) {
            this.tile = tile;
            this.slot = slot;
            this.rate = RATES[slot];
            this.prototype = prototype;
        }

        @Override
        public ItemStack getStoredItemPrototype() {
            return prototype;
        }

        @Override
        public ItemStack getStoredItemCopy() {
            ItemStack copy = prototype.copy();
            copy.stackSize = getStoredItemCount();
            return copy;
        }

        @Override
        public void setStoredItem(ItemStack stack, int amount) {
            if (stack != null && sameItem(prototype, stack)) {
                setStoredItemCount(amount);
            }
        }

        @Override
        public IDrawer setStoredItemRedir(ItemStack stack, int amount) {
            setStoredItem(stack, amount);
            return this;
        }

        @Override
        public int getStoredItemCount() {
            return (int) (tile.pooled[0] / rate);
        }

        @Override
        public void setStoredItemCount(int amount) {
            long base = tile.pooled[0] % rate;
            long updated = base + (long) Math.max(0, amount) * rate;
            tile.pooled[0] = Math.max(0L, Math.min(tile.capacityUnits, updated));
        }

        @Override
        public int getMaxCapacity() {
            return (int) (tile.capacityUnits / rate);
        }

        @Override
        public int getMaxCapacity(ItemStack stack) {
            if (stack == null || stack.getItem() == null || !sameItem(prototype, stack)) {
                return 0;
            }
            return getMaxCapacity();
        }

        @Override
        public int getRemainingCapacity() {
            return Math.max(0, getMaxCapacity() - getStoredItemCount());
        }

        @Override
        public int getStoredItemStackSize() {
            return prototype.getMaxStackSize();
        }

        @Override
        public boolean canItemBeStored(ItemStack stack) {
            return stack != null && stack.getItem() != null && sameItem(prototype, stack);
        }

        @Override
        public boolean canItemBeExtracted(ItemStack stack) {
            return canItemBeStored(stack);
        }

        @Override
        public boolean isEmpty() {
            return false;
        }

        @Override
        public Object getExtendedData(String key) {
            return null;
        }

        @Override
        public void setExtendedData(String key, Object value) {}

        @Override
        public void writeToNBT(net.minecraft.nbt.NBTTagCompound tag) {}

        @Override
        public void readFromNBT(net.minecraft.nbt.NBTTagCompound tag) {}

        @Override
        public int getConversionRate() {
            return RATES[0] / rate;
        }

        @Override
        public int getStoredItemRemainder() {
            int count = getStoredItemCount();
            if (slot > 0) {
                int previousCount = (int) (tile.pooled[0] / RATES[slot - 1]);
                count -= (previousCount * RATES[slot - 1]) / rate;
            }
            return Math.max(0, count);
        }

        @Override
        public boolean isSmallestUnit() {
            return slot == RATES.length - 1;
        }

        @Override
        public boolean isVoid() {
            return voidUpgrade;
        }

        @Override
        public boolean isLocked(LockAttribute attribute) {
            return false;
        }

        @Override
        public boolean canLock(LockAttribute attribute) {
            return false;
        }

        @Override
        public void setLocked(LockAttribute attribute, boolean locked) {}
    }

    static class FakeCompactingTile extends TileEntity implements IDrawerGroup {

        static final int CAPACITY_UNITS = 81 * 64;

        final long[] pooled = new long[1];
        final int capacityUnits = CAPACITY_UNITS;
        final FakeFractionalDrawer[] drawers;
        int markDirtyCalls;

        FakeCompactingTile(Item item) {
            drawers = new FakeFractionalDrawer[] { new FakeFractionalDrawer(this, 0, new ItemStack(item, 1, 0)),
                new FakeFractionalDrawer(this, 1, new ItemStack(item, 1, 1)),
                new FakeFractionalDrawer(this, 2, new ItemStack(item, 1, 2)) };
        }

        void setBaseUnits(long units) {
            pooled[0] = Math.max(0L, Math.min(capacityUnits, units));
        }

        @Override
        public int getDrawerCount() {
            return drawers.length;
        }

        @Override
        public IDrawer getDrawer(int index) {
            if (index < 0 || index >= drawers.length) {
                return null;
            }
            return drawers[index];
        }

        @Override
        public boolean isDrawerEnabled(int index) {
            return index >= 0 && index < drawers.length;
        }

        @Override
        public com.jaquadro.minecraft.storagedrawers.api.inventory.IDrawerInventory getDrawerInventory() {
            return null;
        }

        @Override
        public boolean markDirtyIfNeeded() {
            markDirtyCalls++;
            return true;
        }
    }

    public static class FakeDeepBarrel extends TileEntity implements IDeepStorageUnit, ISidedInventory {

        private final StorageInfo storageInfo = new StorageInfo();
        ItemStack prototype;
        int count;
        int maxStacks;
        boolean creative;
        boolean voidUpgrade;
        int markDirtyCalls;

        FakeDeepBarrel(int maxStacks) {
            this.maxStacks = maxStacks;
        }

        FakeDeepBarrel creative(boolean creative) {
            this.creative = creative;
            return this;
        }

        FakeDeepBarrel voidUpgrade(boolean voidUpgrade) {
            this.voidUpgrade = voidUpgrade;
            return this;
        }

        public StorageInfo getStorage() {
            return storageInfo;
        }

        long capacityFor(ItemStack stack) {
            if (stack == null || stack.getItem() == null) {
                return 0L;
            }
            return (long) maxStacks * Math.max(1, stack.getMaxStackSize());
        }

        @Override
        public ItemStack getStoredItemType() {
            if (prototype == null) {
                return null;
            }
            ItemStack result = prototype.copy();
            long amount = creative ? capacityFor(prototype) : count;
            result.stackSize = (int) Math.min(Integer.MAX_VALUE, amount);
            return result;
        }

        @Override
        public void setStoredItemCount(int amount) {
            if (prototype == null) {
                count = 0;
                return;
            }
            long capacity = capacityFor(prototype);
            count = (int) Math.max(0L, Math.min(capacity, amount));
            if (count == 0) {
                prototype = null;
            }
        }

        @Override
        public void setStoredItemType(ItemStack stack, int amount) {
            if (stack == null || stack.getItem() == null) {
                prototype = null;
                count = 0;
                return;
            }
            prototype = stack.copy();
            prototype.stackSize = 1;
            long capacity = capacityFor(prototype);
            count = (int) Math.max(0L, Math.min(capacity, amount));
        }

        @Override
        public int getMaxStoredCount() {
            long capacity = capacityFor(prototype);
            if (voidUpgrade) {
                capacity += prototype == null ? 64 : Math.max(1, prototype.getMaxStackSize());
            }
            return (int) Math.min(Integer.MAX_VALUE, capacity);
        }

        @Override
        public void markDirty() {
            markDirtyCalls++;
        }

        public final class StorageInfo {

            public boolean isCreative() {
                return creative;
            }

            public boolean isVoid() {
                return voidUpgrade;
            }

            public int getMaxStacks() {
                return maxStacks;
            }
        }

        @Override
        public int[] getAccessibleSlotsFromSide(int side) {
            return new int[0];
        }

        @Override
        public boolean canInsertItem(int slot, ItemStack stack, int side) {
            return false;
        }

        @Override
        public boolean canExtractItem(int slot, ItemStack stack, int side) {
            return false;
        }

        @Override
        public int getSizeInventory() {
            return 0;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return null;
        }

        @Override
        public ItemStack decrStackSize(int slot, int count) {
            return null;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            return null;
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {}

        @Override
        public String getInventoryName() {
            return "barrel";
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
            return true;
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            return false;
        }
    }

    static class FakeDigitalChestAccess implements SingleItemStorageAccess {

        ItemStack prototype;
        long count;
        long capacity;
        boolean voidUpgrade;
        boolean creative;
        int markDirtyCalls;

        FakeDigitalChestAccess(long capacity) {
            this.capacity = capacity;
        }

        FakeDigitalChestAccess voidUpgrade(boolean voidUpgrade) {
            this.voidUpgrade = voidUpgrade;
            return this;
        }

        FakeDigitalChestAccess creative(boolean creative) {
            this.creative = creative;
            return this;
        }

        @Override
        public ItemStack getPrototype() {
            if (prototype == null || prototype.getItem() == null) {
                return null;
            }
            ItemStack copy = prototype.copy();
            copy.stackSize = 1;
            return copy;
        }

        @Override
        public long getCount() {
            return prototype == null ? 0L : count;
        }

        @Override
        public long getCapacity(ItemStack stack) {
            return stack == null || stack.getItem() == null ? 0L : capacity;
        }

        @Override
        public void setStoredItem(ItemStack prototype, long count) {
            if (prototype == null || prototype.getItem() == null || count <= 0L) {
                this.prototype = null;
                this.count = 0L;
                return;
            }
            this.prototype = prototype.copy();
            this.prototype.stackSize = 1;
            this.count = Math.min(capacity, count);
        }

        @Override
        public boolean isVoid() {
            return voidUpgrade;
        }

        @Override
        public boolean isCreative() {
            return creative;
        }

        @Override
        public void markDirty() {
            markDirtyCalls++;
        }

        @Override
        public Object getIdentity() {
            return this;
        }
    }

    static class FakeSharedTile extends TileEntity implements IInventory {

        final IInventory shared;

        FakeSharedTile(IInventory shared) {
            this.shared = shared;
        }

        public IInventory getStorage() {
            return shared;
        }

        @Override
        public int getSizeInventory() {
            return shared.getSizeInventory();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return shared.getStackInSlot(slot);
        }

        @Override
        public ItemStack decrStackSize(int slot, int amount) {
            return shared.decrStackSize(slot, amount);
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            return shared.getStackInSlotOnClosing(slot);
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            shared.setInventorySlotContents(slot, stack);
        }

        @Override
        public String getInventoryName() {
            return shared.getInventoryName();
        }

        @Override
        public boolean hasCustomInventoryName() {
            return shared.hasCustomInventoryName();
        }

        @Override
        public int getInventoryStackLimit() {
            return shared.getInventoryStackLimit();
        }

        @Override
        public void markDirty() {
            shared.markDirty();
        }

        @Override
        public boolean isUseableByPlayer(EntityPlayer player) {
            return shared.isUseableByPlayer(player);
        }

        @Override
        public void openInventory() {
            shared.openInventory();
        }

        @Override
        public void closeInventory() {
            shared.closeInventory();
        }

        @Override
        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            return shared.isItemValidForSlot(slot, stack);
        }
    }

    static class FakeAliasTile extends TileEntity implements IInventory {

        final IInventory shared;

        FakeAliasTile(IInventory shared) {
            this.shared = shared;
        }

        @Override
        public int getSizeInventory() {
            return shared.getSizeInventory();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return shared.getStackInSlot(slot);
        }

        @Override
        public ItemStack decrStackSize(int slot, int amount) {
            return shared.decrStackSize(slot, amount);
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            return shared.getStackInSlotOnClosing(slot);
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            shared.setInventorySlotContents(slot, stack);
        }

        @Override
        public String getInventoryName() {
            return shared.getInventoryName();
        }

        @Override
        public boolean hasCustomInventoryName() {
            return shared.hasCustomInventoryName();
        }

        @Override
        public int getInventoryStackLimit() {
            return shared.getInventoryStackLimit();
        }

        @Override
        public void markDirty() {
            shared.markDirty();
        }

        @Override
        public boolean isUseableByPlayer(EntityPlayer player) {
            return shared.isUseableByPlayer(player);
        }

        @Override
        public void openInventory() {
            shared.openInventory();
        }

        @Override
        public void closeInventory() {
            shared.closeInventory();
        }

        @Override
        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            return shared.isItemValidForSlot(slot, stack);
        }
    }

    static class FakeIMEAwareMeta implements gregtech.crossmod.ae2.IMEAwareItemInventory {

        ItemStack stack;
        int count;

        @Override
        public ItemStack getItemStack() {
            return stack;
        }

        @Override
        public void setItemStack(ItemStack stack) {
            this.stack = stack;
        }

        @Override
        public int getItemCount() {
            return count;
        }

        @Override
        public void setItemCount(int count) {
            this.count = count;
        }

        @Override
        public int getItemCapacity() {
            return 64;
        }

        @Override
        public ItemStack getExtraItemStack() {
            return null;
        }

        @Override
        public void setExtraItemStack(ItemStack stack) {}
    }

    static class FakeMachineTile extends TileEntity {

        final Object meta;

        FakeMachineTile(Object meta) {
            this.meta = meta;
        }

        public Object getMetaTileEntity() {
            return meta;
        }
    }
}
