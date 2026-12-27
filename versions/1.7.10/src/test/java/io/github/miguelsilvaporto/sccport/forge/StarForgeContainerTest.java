package io.github.miguelsilvaporto.sccport.forge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

class StarForgeContainerTest {

    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count, 0);
    }

    private static int countItem(ContainerStarForge container, Item item) {
        int total = 0;
        for (int i = 0; i < container.inventorySlots.size(); i++) {
            ItemStack stack = container.getSlot(i)
                .getStack();
            if (stack != null && stack.getItem() == item) {
                total += stack.stackSize;
            }
        }
        return total;
    }

    @Test
    void containerSlotsMatchTheOriginalCoordinatesAndRules() {
        TileEntityStarForge tile = new TileEntityStarForge();
        ContainerStarForge container = new ContainerStarForge(new InventoryPlayer(null), tile, null, 5, 64, -3);
        assertEquals(ContainerStarForge.SLOT_COUNT, container.inventorySlots.size());
        assertEquals(41, container.inventorySlots.size());
        assertEquals(35, container.getSlot(0).xDisplayPosition);
        assertEquals(30, container.getSlot(0).yDisplayPosition);
        assertEquals(35, container.getSlot(1).xDisplayPosition);
        assertEquals(54, container.getSlot(1).yDisplayPosition);
        assertEquals(136, container.getSlot(2).xDisplayPosition);
        assertEquals(42, container.getSlot(2).yDisplayPosition);
        assertEquals(11, container.getSlot(3).xDisplayPosition);
        assertEquals(30, container.getSlot(3).yDisplayPosition);
        assertEquals(11, container.getSlot(4).xDisplayPosition);
        assertEquals(54, container.getSlot(4).yDisplayPosition);
        assertEquals(8, container.getSlot(5).xDisplayPosition);
        assertEquals(100, container.getSlot(5).yDisplayPosition);
        assertEquals(8, container.getSlot(32).xDisplayPosition);
        assertEquals(158, container.getSlot(32).yDisplayPosition);
        assertEquals(8 + 8 * 18, container.getSlot(40).xDisplayPosition);
        assertEquals(158, container.getSlot(40).yDisplayPosition);

        assertEquals(
            4,
            container.getSlot(3)
                .getSlotStackLimit());
        assertEquals(
            4,
            container.getSlot(4)
                .getSlotStackLimit());
        assertEquals(
            64,
            container.getSlot(0)
                .getSlotStackLimit());
        assertEquals(
            64,
            container.getSlot(1)
                .getSlotStackLimit());
        assertTrue(
            container.getSlot(0)
                .isItemValid(stack(ForgeMaterials.PROTOSTAR_SHELL, 1)));
        assertFalse(
            container.getSlot(0)
                .isItemValid(stack(ForgeMaterials.RED_DWARF_EMBER, 1)));
        assertTrue(
            container.getSlot(1)
                .isItemValid(stack(ForgeMaterials.RED_DWARF_EMBER, 1)));
        assertFalse(
            container.getSlot(1)
                .isItemValid(stack(ForgeMaterials.PROTOSTAR_SHELL, 1)));
        assertFalse(
            container.getSlot(2)
                .isItemValid(stack(ForgeMaterials.RED_DWARF_SEED, 1)));
        assertTrue(
            container.getSlot(3)
                .isItemValid(stack(ForgeMaterials.FORGE_OVERCLOCK, 1)));
        assertFalse(
            container.getSlot(3)
                .isItemValid(stack(ForgeMaterials.FORGE_REGULATOR, 1)));
        assertTrue(
            container.getSlot(4)
                .isItemValid(stack(ForgeMaterials.FORGE_REGULATOR, 1)));
        assertFalse(
            container.getSlot(4)
                .isItemValid(stack(ForgeMaterials.FORGE_OVERCLOCK, 1)));

        assertSame(tile, container.tile());
        assertEquals(5, container.posX());
        assertEquals(64, container.posY());
        assertEquals(-3, container.posZ());
        assertTrue(container.matches(5, 64, -3));
        assertFalse(container.matches(5, 64, -2));
        assertFalse(container.canInteractWith(null));
    }

    @Test
    void shiftClickMovesWorkMatterAndUpgradesWithHardCaps() {
        TileEntityStarForge tile = new TileEntityStarForge();
        ContainerStarForge container = new ContainerStarForge(new InventoryPlayer(null), tile, null, 0, 0, 0);
        ItemStack shell = stack(ForgeMaterials.PROTOSTAR_SHELL, 3);
        container.getSlot(5)
            .putStack(shell);
        ItemStack returned = container.transferStackInSlot(null, 5);
        assertNotNull(returned);
        assertEquals(3, returned.stackSize);
        assertEquals(
            3,
            container.getSlot(0)
                .getStack().stackSize);
        assertNull(
            container.getSlot(5)
                .getStack());
        assertNotNull(container.transferStackInSlot(null, 0));
        assertNull(
            container.getSlot(0)
                .getStack());
        assertEquals(3, countItem(container, ForgeMaterials.PROTOSTAR_SHELL));

        container.getSlot(5)
            .putStack(stack(ForgeMaterials.RED_DWARF_EMBER, 8));
        assertNotNull(container.transferStackInSlot(null, 5));
        assertEquals(
            8,
            container.getSlot(1)
                .getStack().stackSize);
        assertEquals(8, countItem(container, ForgeMaterials.RED_DWARF_EMBER));

        // 64 overclocks: only four fit; six retries must not duplicate or lose the other 60.
        container.getSlot(5)
            .putStack(stack(ForgeMaterials.FORGE_OVERCLOCK, 64));
        ItemStack moved = container.transferStackInSlot(null, 5);
        assertNotNull(moved);
        assertEquals(
            4,
            container.getSlot(3)
                .getStack().stackSize);
        assertEquals(
            60,
            container.getSlot(5)
                .getStack().stackSize);
        assertNull(container.transferStackInSlot(null, 5));
        assertEquals(
            60,
            container.getSlot(5)
                .getStack().stackSize);
        assertEquals(64, countItem(container, ForgeMaterials.FORGE_OVERCLOCK));

        container.getSlot(4)
            .putStack(stack(ForgeMaterials.FORGE_REGULATOR, 3));
        container.getSlot(5)
            .putStack(stack(ForgeMaterials.FORGE_REGULATOR, 10));
        assertNotNull(container.transferStackInSlot(null, 5));
        assertEquals(
            4,
            container.getSlot(4)
                .getStack().stackSize);
        assertEquals(
            9,
            container.getSlot(5)
                .getStack().stackSize);
        assertEquals(13, countItem(container, ForgeMaterials.FORGE_REGULATOR));

        // Output is extract-only.
        container.getSlot(2)
            .putStack(stack(ForgeMaterials.RED_DWARF_SEED, 5));
        assertNotNull(container.transferStackInSlot(null, 2));
        assertNull(
            container.getSlot(2)
                .getStack());
        assertEquals(5, countItem(container, ForgeMaterials.RED_DWARF_SEED));
        assertFalse(
            container.getSlot(2)
                .isItemValid(stack(ForgeMaterials.RED_DWARF_SEED, 1)));
    }

    @Test
    void fullInventoryInvalidItemsAndClosingNeverLoseOrDuplicate() {
        TileEntityStarForge tile = new TileEntityStarForge();
        ContainerStarForge container = new ContainerStarForge(new InventoryPlayer(null), tile, null, 0, 0, 0);
        container.getSlot(5)
            .putStack(stack(ForgeMaterials.STAR_SHARD, 5));
        assertNull(container.transferStackInSlot(null, 5));
        assertEquals(
            5,
            container.getSlot(5)
                .getStack().stackSize);
        assertNull(
            container.getSlot(0)
                .getStack());
        assertNull(
            container.getSlot(1)
                .getStack());

        container.getSlot(0)
            .putStack(stack(ForgeMaterials.PROTOSTAR_SHELL, 1));
        container.getSlot(2)
            .putStack(stack(ForgeMaterials.RED_DWARF_SEED, 2));
        for (int i = 5; i < ContainerStarForge.SLOT_COUNT; i++) {
            container.getSlot(i)
                .putStack(stack(ForgeMaterials.DARK_MATTER, 64));
        }
        assertNull(container.transferStackInSlot(null, 0));
        assertNull(container.transferStackInSlot(null, 2));
        assertEquals(
            1,
            container.getSlot(0)
                .getStack().stackSize);
        assertEquals(
            2,
            container.getSlot(2)
                .getStack().stackSize);
        assertEquals(1, countItem(container, ForgeMaterials.PROTOSTAR_SHELL));
        assertEquals(2, countItem(container, ForgeMaterials.RED_DWARF_SEED));

        container.onContainerClosed(null);
        assertEquals(1, tile.getStackInSlot(0).stackSize);
        assertEquals(2, tile.getStackInSlot(2).stackSize);
        assertTrue(
            container.getSlot(0)
                .getHasStack());
        assertTrue(
            container.getSlot(2)
                .getHasStack());
    }
}
