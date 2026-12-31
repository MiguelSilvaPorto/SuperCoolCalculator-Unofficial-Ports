/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Constellation Pedestal window: formation, satellite ring and player inventory,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), gear/ConstellationPedestalMenu.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.container.SccContainer;

/**
 * The server holds the pedestal inventory in its tile entity, so closing the window, breaking the
 * block or unloading the chunk never loses the formation or its satellites.
 */
public class ContainerConstellationPedestal extends SccContainer {

    public static final int W = 236;
    public static final int H = 214;
    public static final int CX = 50;
    public static final int CY = 62;
    public static final int RING = 30;
    public static final int INV_X = 37;
    public static final int INV_Y = 132;
    public static final int PEDESTAL_SLOTS = 7;
    public static final int PLAYER_START = PEDESTAL_SLOTS;
    public static final int PLAYER_END = PEDESTAL_SLOTS + 36;

    private final World world;
    private final int x;
    private final int y;
    private final int z;
    private final int open;
    private final int[][] positions;
    private final IInventory inventory;
    private final boolean server;
    private final Slot[] satelliteSlots = new Slot[6];
    private ItemStack loaded = null;
    private boolean loading;
    private boolean closed;

    public ContainerConstellationPedestal(EntityPlayer player, World world, int x, int y, int z) {
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        this.server = world != null && !world.isRemote;
        this.open = ConstellationPedestalBlock.slots(world, x, y, z);
        this.positions = ringPos(this.open);
        TileEntity tile = world == null ? null : world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityConstellationPedestal) {
            this.inventory = (TileEntityConstellationPedestal) tile;
        } else {
            this.inventory = new FallbackInventory();
        }
        this.addSlotToContainer(new Slot(this.inventory, 0, 42, 54) {

            @Override
            public boolean isItemValid(ItemStack stack) {
                return stack != null && stack.getItem() instanceof OrbitFormationItem;
            }

            @Override
            public int getSlotStackLimit() {
                return 1;
            }

            @Override
            public void onSlotChanged() {
                super.onSlotChanged();
                slotChanged(0);
            }
        });
        for (int i = 0; i < 6; i++) {
            final int index = i;
            final boolean shown = i < this.open;
            Slot slot = new Slot(
                this.inventory,
                1 + i,
                shown ? this.positions[i][0] : -9999,
                shown ? this.positions[i][1] : -9999) {

                @Override
                public boolean isItemValid(ItemStack stack) {
                    return shown && stack != null
                        && stack.getItem() instanceof OrbitSatelliteItem
                        && formation() != null
                        && formation().getItem() instanceof OrbitFormationItem;
                }

                @Override
                public int getSlotStackLimit() {
                    return 1;
                }

                @Override
                public void onSlotChanged() {
                    super.onSlotChanged();
                    slotChanged(1 + index);
                }
            };
            this.satelliteSlots[i] = slot;
            this.addSlotToContainer(slot);
        }
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                this.addSlotToContainer(
                    new Slot(player.inventory, column + row * 9 + 9, INV_X + column * 18, INV_Y + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            this.addSlotToContainer(new Slot(player.inventory, column, INV_X + column * 18, INV_Y + 58));
        }
        if (this.server) {
            this.loaded = this.inventory.getStackInSlot(0);
            if (this.loaded != null && this.loaded.getItem() instanceof OrbitFormationItem) {
                populateSatellites(OrbitFormationItem.ring(this.loaded));
            }
        }
    }

    public static int[][] ringPos(int slots) {
        int count = Math.max(1, slots);
        int[][] result = new int[count][2];
        for (int i = 0; i < count; i++) {
            double angle = -Math.PI / 2.0D + i * 2.0D * Math.PI / count;
            result[i][0] = 42 + (int) Math.round(Math.cos(angle) * 30.0D);
            result[i][1] = 54 + (int) Math.round(Math.sin(angle) * 30.0D);
        }
        return result;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        if (player == null || world == null || !world.blockExists(x, y, z)) {
            return false;
        }
        if (!(world.getBlock(x, y, z) instanceof ConstellationPedestalBlock)) {
            return false;
        }
        if (inventory instanceof TileEntityConstellationPedestal) {
            return ((TileEntityConstellationPedestal) inventory).isUseableByPlayer(player);
        }
        return true;
    }

    public int open() {
        return open;
    }

    public int[][] positions() {
        return positions;
    }

    public int worldX() {
        return x;
    }

    public int worldY() {
        return y;
    }

    public int worldZ() {
        return z;
    }

    public World world() {
        return world;
    }

    public ItemStack formation() {
        return inventory.getStackInSlot(0);
    }

    public List<Integer> slotsRing() {
        List<Integer> ring = new ArrayList<Integer>(open);
        for (int i = 0; i < open; i++) {
            ItemStack stack = inventory.getStackInSlot(1 + i);
            ring.add(
                stack != null && stack.getItem() instanceof OrbitSatelliteItem ? Integer.valueOf(
                    ((OrbitSatelliteItem) stack.getItem()).role()
                        .ordinal())
                    : Integer.valueOf(-1));
        }
        return ring;
    }

    public List<Integer> extra() {
        ItemStack formation = formation();
        if (formation == null || !(formation.getItem() instanceof OrbitFormationItem)) {
            return Collections.emptyList();
        }
        List<Integer> ring = OrbitFormationItem.ring(formation);
        if (ring.size() <= open) {
            return Collections.emptyList();
        }
        List<Integer> extra = new ArrayList<Integer>(ring.subList(open, ring.size()));
        while (!extra.isEmpty() && extra.get(extra.size() - 1)
            .intValue() < 0) {
            extra.remove(extra.size() - 1);
        }
        return extra;
    }

    public List<Integer> ring() {
        List<Integer> ring = slotsRing();
        ring.addAll(extra());
        return ring;
    }

    private void slotChanged(int index) {
        if (!server || loading) {
            return;
        }
        if (index == 0) {
            formationChanged();
        } else if (index >= 1 && index <= 6) {
            satellitesChanged();
        }
    }

    private void formationChanged() {
        ItemStack current = inventory.getStackInSlot(0);
        if (current == loaded) {
            return;
        }
        loaded = current;
        List<Integer> ring = current != null && current.getItem() instanceof OrbitFormationItem
            ? OrbitFormationItem.ring(current)
            : Collections.<Integer>emptyList();
        populateSatellites(ring);
    }

    private void populateSatellites(List<Integer> ring) {
        loading = true;
        try {
            for (int i = 0; i < 6; i++) {
                OrbitRole role = i < open && i < ring.size() ? OrbitRole.byId(
                    ring.get(i)
                        .intValue())
                    : null;
                ItemStack stack = null;
                if (role != null) {
                    OrbitSatelliteItem item = OrbitContent.SATELLITES.get(role);
                    if (item != null) {
                        stack = new ItemStack(item, 1, 0);
                    }
                }
                Slot slot = satelliteSlots[i];
                if (slot != null) {
                    slot.putStack(stack);
                }
            }
        } finally {
            loading = false;
        }
        inventory.markDirty();
    }

    private void satellitesChanged() {
        ItemStack formation = inventory.getStackInSlot(0);
        if (formation == null || !(formation.getItem() instanceof OrbitFormationItem)) {
            return;
        }
        OrbitFormationItem.setRing(formation, ring());
        inventory.markDirty();
    }

    /**
     * 1.7.10 swaps the whole hotbar stack with a tile slot on a number key, without asking the slot limit.
     * The pedestal slots hold one item only, so a bigger stack or a wrong item must stay in the hotbar.
     */
    @Override
    public ItemStack slotClick(int slotId, int button, int mode, EntityPlayer player) {
        if (mode == 0 && slotId >= 0 && slotId < PEDESTAL_SLOTS && player != null && player.inventory != null) {
            Slot slot = (Slot) inventorySlots.get(slotId);
            ItemStack cursor = player.inventory.getItemStack();
            if (slot != null && cursor != null
                && cursor.stackSize > 0
                && cursor.getItem() != null
                && !slot.isItemValid(cursor)) {
                return slot.getHasStack() ? slot.getStack()
                    .copy() : null;
            }
        }
        if (mode == 2 && slotId >= 0
            && slotId < PEDESTAL_SLOTS
            && player != null
            && player.inventory != null
            && button >= 0
            && button < player.inventory.mainInventory.length) {
            Slot slot = (Slot) inventorySlots.get(slotId);
            ItemStack held = player.inventory.mainInventory[button];
            ItemStack inSlot = slot == null ? null : slot.getStack();
            int capacity = slot == null ? 0 : slot.getSlotStackLimit();
            if (slot == null || !slot.canTakeStack(player)) {
                return null;
            }
            if (inSlot == null) {
                if (held == null || held.stackSize <= 0 || held.getItem() == null || !slot.isItemValid(held)) {
                    return null;
                }
                int take = Math.min(held.stackSize, capacity);
                if (take <= 0) {
                    return null;
                }
                ItemStack placed = held.splitStack(take);
                if (held.stackSize <= 0) {
                    player.inventory.mainInventory[button] = null;
                }
                slot.putStack(placed);
                ItemStack stored = slot.getStack();
                int missing = take - (stored == null || stored.getItem() == null ? 0 : stored.stackSize);
                if (missing > 0) {
                    ItemStack current = player.inventory.mainInventory[button];
                    if (current == null || current.getItem() == null) {
                        ItemStack restored = placed.copy();
                        restored.stackSize = missing;
                        player.inventory.mainInventory[button] = restored;
                    } else {
                        current.stackSize += missing;
                    }
                }
                player.inventory.markDirty();
                return null;
            }
            if (held == null || held.stackSize <= 0 || held.getItem() == null) {
                return super.slotClick(slotId, button, mode, player);
            }
            if (held.stackSize > capacity || inSlot.stackSize > capacity || !slot.isItemValid(held)) {
                return null;
            }
            return super.slotClick(slotId, button, mode, player);
        }
        return super.slotClick(slotId, button, mode, player);
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        Slot slot = index >= 0 && index < inventorySlots.size() ? (Slot) inventorySlots.get(index) : null;
        if (slot == null || !slot.getHasStack()) {
            return null;
        }
        ItemStack stack = slot.getStack();
        ItemStack copy = stack.copy();
        int before = stack.stackSize;
        if (index < PEDESTAL_SLOTS) {
            if (!mergeItemStack(stack, PLAYER_START, PLAYER_END, true)) {
                return null;
            }
        } else {
            if (stack.getItem() instanceof OrbitFormationItem) {
                if (!mergeItemStack(stack, 0, 1, false)) {
                    return null;
                }
            } else if (stack.getItem() instanceof OrbitSatelliteItem) {
                if (!mergeItemStack(stack, 1, 1 + open, false)) {
                    return null;
                }
            } else {
                return null;
            }
        }
        if (stack.stackSize == before) {
            return null;
        }
        if (stack.stackSize <= 0) {
            slot.putStack(null);
        } else {
            slot.onSlotChanged();
        }
        return copy;
    }

    @Override
    protected boolean mergeItemStack(ItemStack stack, int start, int end, boolean reverse) {
        if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
            return false;
        }
        boolean moved = false;
        int step = reverse ? -1 : 1;
        // First put into matching stacks, then into empty slots.
        for (int pass = 0; pass < 2; pass++) {
            int index = reverse ? end - 1 : start;
            for (int count = 0; count < end - start && stack.stackSize > 0; count++, index += step) {
                if (index < 0 || index >= inventorySlots.size()) {
                    continue;
                }
                Slot slot = (Slot) inventorySlots.get(index);
                if (slot == null) {
                    continue;
                }
                if (pass == 0) {
                    ItemStack existing = slot.getStack();
                    if (existing == null || existing.getItem() != stack.getItem()
                        || existing.getItemDamage() != stack.getItemDamage()
                        || !ItemStack.areItemStackTagsEqual(existing, stack)
                        || !slot.isItemValid(existing)) {
                        continue;
                    }
                    int capacity = Math.min(slot.getSlotStackLimit(), stack.getMaxStackSize());
                    int room = capacity - existing.stackSize;
                    if (room <= 0) {
                        continue;
                    }
                    int move = Math.min(room, stack.stackSize);
                    existing.stackSize += move;
                    slot.putStack(existing);
                    stack.stackSize -= move;
                    moved = true;
                } else {
                    if (slot.getHasStack() || !slot.isItemValid(stack)) {
                        continue;
                    }
                    int capacity = Math.min(slot.getSlotStackLimit(), stack.getMaxStackSize());
                    if (capacity <= 0) {
                        continue;
                    }
                    int move = Math.min(capacity, stack.stackSize);
                    ItemStack placed = stack.splitStack(move);
                    slot.putStack(placed);
                    moved = true;
                }
            }
        }
        if (stack.stackSize <= 0) {
            stack.stackSize = 0;
        }
        return moved;
    }

    @Override
    public void onContainerClosed(EntityPlayer player) {
        super.onContainerClosed(player);
        if (!server || closed) {
            return;
        }
        closed = true;
        if (inventory instanceof TileEntityConstellationPedestal
            && ((TileEntityConstellationPedestal) inventory).isBroken()) {
            return;
        }
        ItemStack formation = inventory.getStackInSlot(0);
        List<ItemStack> returned = new ArrayList<ItemStack>();
        loading = true;
        try {
            if (formation != null && formation.getItem() instanceof OrbitFormationItem) {
                OrbitFormationItem.setRing(formation, ring());
                inventory.setInventorySlotContents(0, null);
                returned.add(formation);
                // The ring satellites are projections of the formation's own NBT.
                for (int i = 1; i < TileEntityConstellationPedestal.SIZE; i++) {
                    inventory.setInventorySlotContents(i, null);
                }
            } else {
                if (formation != null && formation.getItem() != null) {
                    returned.add(formation);
                }
                inventory.setInventorySlotContents(0, null);
                for (int i = 1; i < TileEntityConstellationPedestal.SIZE; i++) {
                    ItemStack stack = inventory.getStackInSlot(i);
                    if (stack != null && stack.getItem() != null) {
                        returned.add(stack);
                    }
                    inventory.setInventorySlotContents(i, null);
                }
            }
        } finally {
            loading = false;
        }
        inventory.markDirty();
        for (ItemStack stack : returned) {
            PlayerItems.give(player, stack);
        }
    }

    /** Client-side placeholder when no tile entity arrived yet; server always has the real one. */
    private static final class FallbackInventory implements IInventory {

        private final ItemStack[] items = new ItemStack[TileEntityConstellationPedestal.SIZE];

        @Override
        public int getSizeInventory() {
            return items.length;
        }

        @Override
        public ItemStack getStackInSlot(int index) {
            return index >= 0 && index < items.length ? items[index] : null;
        }

        @Override
        public ItemStack decrStackSize(int index, int count) {
            if (index < 0 || index >= items.length || items[index] == null || count <= 0) {
                return null;
            }
            ItemStack stack = items[index];
            if (count >= stack.stackSize) {
                items[index] = null;
                return stack;
            }
            ItemStack result = stack.splitStack(count);
            if (stack.stackSize <= 0) {
                items[index] = null;
            }
            return result;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int index) {
            if (index < 0 || index >= items.length) {
                return null;
            }
            ItemStack stack = items[index];
            items[index] = null;
            return stack;
        }

        @Override
        public void setInventorySlotContents(int index, ItemStack stack) {
            if (index >= 0 && index < items.length) {
                items[index] = stack;
            }
        }

        @Override
        public String getInventoryName() {
            return "container.constellation_pedestal";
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
        public boolean isItemValidForSlot(int index, ItemStack stack) {
            return stack != null && stack.getItem() != null
                && (index == 0 ? stack.getItem() instanceof OrbitFormationItem
                    : stack.getItem() instanceof OrbitSatelliteItem);
        }
    }
}
