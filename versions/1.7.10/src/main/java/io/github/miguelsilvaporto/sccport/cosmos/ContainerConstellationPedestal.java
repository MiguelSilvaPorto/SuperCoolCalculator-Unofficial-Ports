/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Constellation Pedestal container adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/ConstellationPedestalMenu.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.container.SccContainer;

/** Formation slot + six virtual satellite slots derived from the formation's ring NBT. */
public class ContainerConstellationPedestal extends SccContainer {

    public static final int CENTER_X = 42;
    public static final int CENTER_Y = 54;
    public static final int RING_RADIUS = 30;
    public static final int INV_X = 37;
    public static final int INV_Y = 132;
    public static final int HOTBAR_Y = 190;

    private final int x;
    private final int y;
    private final int z;
    private final World world;
    private final TileEntityConstellationPedestal pedestal;
    private final int openSlots;

    public ContainerConstellationPedestal(InventoryPlayer inventory, World world, int x, int y, int z) {
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        this.pedestal = world != null && world.blockExists(x, y, z)
            && world.getTileEntity(x, y, z) instanceof TileEntityConstellationPedestal
                ? (TileEntityConstellationPedestal) world.getTileEntity(x, y, z)
                : null;
        this.openSlots = pedestal == null ? TileEntityConstellationPedestal.MIN_SLOTS : pedestal.slots();
        addSlotToContainer(new Slot(pedestal == null ? new EmptyInventory() : pedestal, 0, CENTER_X - 8, CENTER_Y - 8));
        for (int i = 0; i < TileEntityConstellationPedestal.MAX_SLOTS; i++) {
            int[] pos = ringPos(openSlots, i);
            addSlotToContainer(new Slot(new SatelliteInventory(pedestal, i, openSlots), 0, pos[0], pos[1]));
        }
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlotToContainer(new Slot(inventory, column + row * 9 + 9, INV_X + column * 18, INV_Y + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlotToContainer(new Slot(inventory, column, INV_X + column * 18, HOTBAR_Y));
        }
    }

    /** Top-left slot position on the ring; inactive slots sit behind the formation slot. */
    public static int[] ringPos(int openSlots, int index) {
        int n = Math.max(
            TileEntityConstellationPedestal.MIN_SLOTS,
            Math.min(TileEntityConstellationPedestal.MAX_SLOTS, openSlots));
        if (index < 0 || index >= n) {
            return new int[] { CENTER_X - 8, CENTER_Y - 8 };
        }
        double angle = -Math.PI / 2.0D + index * 2.0D * Math.PI / n;
        int sx = CENTER_X + (int) Math.round(Math.cos(angle) * RING_RADIUS);
        int sy = CENTER_Y + (int) Math.round(Math.sin(angle) * RING_RADIUS);
        return new int[] { sx - 8, sy - 8 };
    }

    public int x() {
        return x;
    }

    public int y() {
        return y;
    }

    public int z() {
        return z;
    }

    public TileEntityConstellationPedestal pedestal() {
        return pedestal;
    }

    public int openSlots() {
        return openSlots;
    }

    public int[] ring() {
        return pedestal == null ? new int[] { -1, -1, -1, -1 } : pedestal.ring();
    }

    public ItemStack formation() {
        return pedestal == null ? null : pedestal.formation();
    }

    static void setSlotRole(TileEntityConstellationPedestal pedestal, int slot, int role) {
        if (pedestal == null) {
            return;
        }
        int[] ring = pedestal.ring();
        if (ring == null || slot < 0 || slot >= ring.length) {
            return;
        }
        ring[slot] = role;
        ItemStack formation = pedestal.formation();
        if (formation != null) {
            ItemOrbitFormation.setRing(formation, ring);
            pedestal.markDirty();
        }
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        if (index < 0 || index >= inventorySlots.size()) {
            return null;
        }
        Slot slot = inventorySlots.get(index);
        if (slot == null || !slot.getHasStack()) {
            return null;
        }
        ItemStack stack = slot.getStack();
        if (index >= 1 && index <= 6) {
            ItemStack moved = stack.copy();
            if (!mergeItemStack(moved, 7, inventorySlots.size(), true)) {
                return null;
            }
            slot.putStack(null);
            slot.onSlotChange(moved, stack);
            return moved;
        }
        if (index == 0) {
            ItemStack moved = stack.copy();
            if (!mergeItemStack(moved, 7, inventorySlots.size(), true)) {
                return null;
            }
            slot.putStack(null);
            return moved;
        }
        if (stack.getItem() instanceof ItemOrbitFormation) {
            if (inventorySlots.get(0)
                .getHasStack()) {
                return null;
            }
            ItemStack moved = stack.copy();
            moved.stackSize = 1;
            inventorySlots.get(0)
                .putStack(moved);
            stack.stackSize--;
            if (stack.stackSize <= 0) {
                slot.putStack(null);
            }
            return moved;
        }
        if (stack.getItem() instanceof ItemOrbitSatellite) {
            if (!inventorySlots.get(0)
                .getHasStack()) {
                return null;
            }
            for (int i = 1; i <= 6; i++) {
                Slot satellite = inventorySlots.get(i);
                if (satellite.isItemValid(stack) && !satellite.getHasStack()) {
                    ItemStack moved = stack.copy();
                    moved.stackSize = 1;
                    satellite.putStack(moved);
                    stack.stackSize--;
                    if (stack.stackSize <= 0) {
                        slot.putStack(null);
                    }
                    return moved;
                }
            }
        }
        return null;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        if (player == null || world == null || !world.blockExists(x, y, z)) {
            return false;
        }
        if (!(world.getBlock(x, y, z) instanceof BlockConstellationPedestal)) {
            return false;
        }
        return player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) <= 64.0D;
    }

    private static final class EmptyInventory implements IInventory {

        private ItemStack stack;

        @Override
        public int getSizeInventory() {
            return 1;
        }

        @Override
        public ItemStack getStackInSlot(int index) {
            return index == 0 ? stack : null;
        }

        @Override
        public ItemStack decrStackSize(int index, int count) {
            if (index != 0 || stack == null) {
                return null;
            }
            ItemStack taken = stack;
            stack = null;
            return taken;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int index) {
            return getStackInSlot(index);
        }

        @Override
        public void setInventorySlotContents(int index, ItemStack value) {
            if (index == 0) {
                stack = value;
            }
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
        public boolean isItemValidForSlot(int index, ItemStack value) {
            return value != null && value.getItem() instanceof ItemOrbitFormation;
        }
    }

    private static final class SatelliteInventory implements IInventory {

        private final TileEntityConstellationPedestal pedestal;
        private final int index;
        private final int openSlots;

        SatelliteInventory(TileEntityConstellationPedestal pedestal, int index, int openSlots) {
            this.pedestal = pedestal;
            this.index = index;
            this.openSlots = openSlots;
        }

        private int role() {
            if (pedestal == null || index >= openSlots) {
                return -1;
            }
            int[] ring = pedestal.ring();
            return ring != null && index < ring.length ? ring[index] : -1;
        }

        @Override
        public int getSizeInventory() {
            return 1;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            OrbitRole role = OrbitRole.byOrdinal(role());
            return role == null ? null : new ItemStack(CosmosContent.orbitSatelliteFor(role.ordinal()), 1);
        }

        @Override
        public ItemStack decrStackSize(int slot, int count) {
            OrbitRole role = OrbitRole.byOrdinal(role());
            if (role == null || count <= 0) {
                return null;
            }
            setSlotRole(pedestal, index, -1);
            return new ItemStack(CosmosContent.orbitSatelliteFor(role.ordinal()), 1);
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            return null;
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            if (pedestal == null) {
                return;
            }
            if (stack == null) {
                if (role() >= 0) {
                    setSlotRole(pedestal, index, -1);
                }
                return;
            }
            if (stack.getItem() instanceof ItemOrbitSatellite && pedestal.formation() != null
                && index < openSlots
                && role() < 0) {
                int[] ring = pedestal.ring();
                int length = Math.max(
                    openSlots,
                    Math.min(
                        TileEntityConstellationPedestal.MAX_SLOTS,
                        Math.max(index + 1, ring == null ? 0 : ring.length)));
                int[] next = new int[length];
                for (int i = 0; i < length; i++) {
                    next[i] = ring != null && i < ring.length ? ring[i] : -1;
                }
                next[index] = ((ItemOrbitSatellite) stack.getItem()).role()
                    .ordinal();
                ItemOrbitFormation.setRing(pedestal.formation(), next);
                pedestal.markDirty();
            }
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
            if (pedestal != null) {
                pedestal.markDirty();
            }
        }

        @Override
        public boolean isUseableByPlayer(EntityPlayer player) {
            return pedestal != null && pedestal.isUseableByPlayer(player);
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            return pedestal != null && pedestal.formation() != null
                && index < openSlots
                && role() < 0
                && stack != null
                && stack.getItem() instanceof ItemOrbitSatellite;
        }
    }
}
