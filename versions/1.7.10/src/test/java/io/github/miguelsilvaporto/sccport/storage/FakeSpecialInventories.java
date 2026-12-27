package io.github.miguelsilvaporto.sccport.storage;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

/** In-memory inventories for tests of misbehaving and sided foreign storages. */
final class FakeSpecialInventories {

    private FakeSpecialInventories() {}

    /**
     * Mimics Avaritiaddons' Infinity Chest: 243 real slots plus a virtual slot 243, stack limit
     * {@link Integer#MAX_VALUE}, its setter merges/swaps sizes and its null setter indexes the
     * 243-element array.
     */
    static final class FakeInfinityChest extends TileEntity implements IInventory {

        final ItemStack[] contents = new ItemStack[243];

        @Override
        public int getSizeInventory() {
            return 244;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return slot >= 0 && slot <= 242 ? contents[slot] : null;
        }

        @Override
        public ItemStack decrStackSize(int slot, int amount) {
            ItemStack stack = getStackInSlot(slot);
            if (stack == null) {
                return null;
            }
            if (stack.stackSize <= amount) {
                ItemStack result = stack.copy();
                contents[slot] = null;
                markDirty();
                return result;
            }
            ItemStack result = stack.splitStack(amount);
            markDirty();
            return result;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            ItemStack stack = getStackInSlot(slot);
            if (slot >= 0 && slot <= 242) {
                contents[slot] = null;
            }
            return stack;
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            if (stack == null) {
                contents[slot] = null;
                markDirty();
                return;
            }
            int target = findSlotFor(stack);
            if ((slot >= 243 && target == -1) || stack.stackSize < 0) {
                return;
            }
            if (slot < 243) {
                ItemStack existing = contents[slot];
                if (isSameItem(existing, stack)) {
                    int size = stack.stackSize;
                    stack.stackSize = existing.stackSize;
                    existing.stackSize = size;
                    markDirty();
                    return;
                }
            }
            if (target != -1 && target != slot) {
                slot = target;
                if (contents[slot] != null) {
                    contents[slot].stackSize += stack.stackSize;
                    stack.stackSize = 0;
                } else {
                    contents[slot] = stack;
                }
            } else if (target != -1) {
                ItemStack existing = contents[slot];
                int size = stack.stackSize;
                stack.stackSize = existing.stackSize;
                existing.stackSize = size;
                if (existing.stackSize <= 0) {
                    contents[slot] = null;
                }
            } else {
                contents[slot] = stack;
            }
            markDirty();
        }

        private static boolean isSameItem(ItemStack first, ItemStack second) {
            if (first == null || second == null) {
                return false;
            }
            if (first.getItem() != second.getItem() || first.getItemDamage() != second.getItemDamage()) {
                return false;
            }
            if (first.stackTagCompound == null) {
                return second.stackTagCompound == null;
            }
            return first.stackTagCompound.equals(second.stackTagCompound);
        }

        private int findSlotFor(ItemStack stack) {
            for (int slot = 0; slot < 243; slot++) {
                ItemStack existing = contents[slot];
                if (isSameItem(existing, stack)
                    && (long) existing.stackSize + (long) stack.stackSize <= Integer.MAX_VALUE) {
                    return slot;
                }
            }
            return -1;
        }

        long realCount(net.minecraft.item.Item item) {
            long total = 0L;
            for (int slot = 0; slot < 243; slot++) {
                ItemStack stack = contents[slot];
                if (stack != null && stack.getItem() == item) {
                    total += stack.stackSize;
                }
            }
            return total;
        }

        @Override
        public String getInventoryName() {
            return "infinity";
        }

        @Override
        public boolean hasCustomInventoryName() {
            return false;
        }

        @Override
        public int getInventoryStackLimit() {
            return Integer.MAX_VALUE;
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
            return slot != 243 || findSlotFor(stack) != -1;
        }
    }

    /** An inventory whose setter for one slot silently does nothing. */
    static final class NoOpSlotInventory extends SimpleInventory {

        private final int noOpSlot;

        NoOpSlotInventory(int size, int stackLimit, int noOpSlot) {
            super(size, stackLimit);
            this.noOpSlot = noOpSlot;
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            if (slot == noOpSlot) {
                return;
            }
            super.setInventorySlotContents(slot, stack);
        }
    }

    /** Setter on one slot merges into slot 0 even when that exceeds the declared slot limit. */
    static final class MergeElsewhereInventory extends SimpleInventory {

        private final int redirectSlot;

        MergeElsewhereInventory(int size, int stackLimit, int redirectSlot) {
            super(size, stackLimit);
            this.redirectSlot = redirectSlot;
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            if (slot != redirectSlot || stack == null) {
                super.setInventorySlotContents(slot, stack);
                return;
            }
            ItemStack target = slots[0];
            if (target == null) {
                slots[0] = stack.copy();
            } else if (ItemKey.of(target)
                .equals(ItemKey.of(stack))) {
                    target.stackSize += stack.stackSize;
                }
        }
    }

    /** Setter writes the slot and then throws, like a mod whose update fails after the write. */
    static final class ThrowAfterWriteInventory extends SimpleInventory {

        ThrowAfterWriteInventory(int size, int stackLimit) {
            super(size, stackLimit);
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            super.setInventorySlotContents(slot, stack);
            throw new ArrayIndexOutOfBoundsException("setter failed after writing");
        }
    }

    /** Setter always throws without writing. */
    static final class ThrowingInventory extends SimpleInventory {

        ThrowingInventory(int size, int stackLimit) {
            super(size, stackLimit);
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            throw new ArrayIndexOutOfBoundsException("setter failed");
        }
    }

    /** Used only to assert one log line per storage type across several failed operations. */
    static final class RepeatedThrowInventory extends SimpleInventory {

        RepeatedThrowInventory(int size, int stackLimit) {
            super(size, stackLimit);
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            throw new ArrayIndexOutOfBoundsException("always fails");
        }
    }

    /** getStackInSlot always throws, even while the hub or a connector inspects it. */
    static final class ThrowingReadInventory extends SimpleInventory {

        ThrowingReadInventory(int size, int stackLimit) {
            super(size, stackLimit);
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            throw new ArrayIndexOutOfBoundsException("getter failed");
        }
    }

    /** Simple IInventory with side rules used for the Storage Connector tests. */
    static final class FakeSideInventory extends SimpleInventory implements ISidedInventory {

        private final int[][] accessible;
        private final boolean[][] canInsert;
        private final boolean[][] canExtract;

        FakeSideInventory(int size) {
            super(size, 64);
            this.accessible = new int[6][0];
            this.canInsert = new boolean[size][6];
            this.canExtract = new boolean[size][6];
        }

        FakeSideInventory accessible(int side, int... slots) {
            accessible[side] = slots.clone();
            return this;
        }

        FakeSideInventory canInsert(int side, int... slots) {
            for (int slot : slots) {
                canInsert[slot][side] = true;
            }
            return this;
        }

        FakeSideInventory canExtract(int side, int... slots) {
            for (int slot : slots) {
                canExtract[slot][side] = true;
            }
            return this;
        }

        @Override
        public int[] getAccessibleSlotsFromSide(int side) {
            if (side < 0 || side >= accessible.length) {
                return new int[0];
            }
            return accessible[side].clone();
        }

        @Override
        public boolean canInsertItem(int slot, ItemStack stack, int side) {
            return slot >= 0 && slot < canInsert.length && side >= 0 && side < 6 && canInsert[slot][side];
        }

        @Override
        public boolean canExtractItem(int slot, ItemStack stack, int side) {
            return slot >= 0 && slot < canExtract.length && side >= 0 && side < 6 && canExtract[slot][side];
        }
    }

    static class SimpleInventory extends TileEntity implements IInventory {

        protected final ItemStack[] slots;
        private final int stackLimit;
        int dirtyCalls;

        SimpleInventory(int size, int stackLimit) {
            this.slots = new ItemStack[size];
            this.stackLimit = stackLimit;
        }

        SimpleInventory put(int slot, ItemStack stack) {
            slots[slot] = stack;
            return this;
        }

        @Override
        public int getSizeInventory() {
            return slots.length;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return slot >= 0 && slot < slots.length ? slots[slot] : null;
        }

        @Override
        public ItemStack decrStackSize(int slot, int amount) {
            ItemStack stack = getStackInSlot(slot);
            if (stack == null) {
                return null;
            }
            if (stack.stackSize <= amount) {
                ItemStack result = stack.copy();
                slots[slot] = null;
                markDirty();
                return result;
            }
            ItemStack result = stack.splitStack(amount);
            markDirty();
            return result;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            ItemStack stack = getStackInSlot(slot);
            if (slot >= 0 && slot < slots.length) {
                slots[slot] = null;
            }
            return stack;
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            if (slot >= 0 && slot < slots.length) {
                slots[slot] = stack;
            }
        }

        @Override
        public String getInventoryName() {
            return "special";
        }

        @Override
        public boolean hasCustomInventoryName() {
            return false;
        }

        @Override
        public int getInventoryStackLimit() {
            return stackLimit;
        }

        @Override
        public void markDirty() {
            dirtyCalls++;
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
            return true;
        }
    }
}
