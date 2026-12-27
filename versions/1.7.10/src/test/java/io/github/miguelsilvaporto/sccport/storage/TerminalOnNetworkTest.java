package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityChest;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeDrawerTile;
import io.github.miguelsilvaporto.sccport.terminal.TerminalClick;
import io.github.miguelsilvaporto.sccport.terminal.TerminalClicks;

/** Clicks of the terminal on a cable network with a chest and drawers of another mod. */
class TerminalOnNetworkTest {

    private final Item item = new Item().setMaxStackSize(64);
    private final ItemKey key = ItemKey.of(new ItemStack(item, 1));
    private final IInventory pockets = new FakeInventory(36);
    private final TileEntityChest chest = new TileEntityChest();
    private final FakeDrawerTile drawers = new FakeDrawerTile(1, 1000);

    private NetworkView network() {
        return new FakeStorageWorld().chest(1, 0, 0, 0, chest)
            .tile(-1, 0, 0, drawers)
            .connected();
    }

    private ItemStack click(NetworkView network, ItemStack cursor, int button, boolean shift, ItemKey target) {
        return TerminalClicks.apply(network, pockets, cursor, TerminalClick.storage(button, shift, target));
    }

    @Test
    void takesAStackAcrossChestAndDrawers() {
        chest.setInventorySlotContents(3, new ItemStack(item, 10));
        drawers.drawer(0)
            .put(new ItemStack(item, 1), 500);
        NetworkView network = network();
        assertEquals(510L, network.count(key));
        ItemStack taken = click(network, null, TerminalClick.BUTTON_LEFT, false, key);
        assertEquals(64, taken.stackSize);
        assertEquals(446L, network.count(key));
        assertNull(click(network, taken, TerminalClick.BUTTON_LEFT, false, null));
        assertEquals(510L, network.count(key));
    }

    @Test
    void rightClickTakesHalfOfWhatIsThereAndNeverMoreThanHalfAStack() {
        chest.setInventorySlotContents(0, new ItemStack(item, 3));
        chest.setInventorySlotContents(1, new ItemStack(item, 4));
        assertEquals(4, click(network(), null, TerminalClick.BUTTON_RIGHT, false, key).stackSize);
        drawers.drawer(0)
            .put(new ItemStack(item, 1), 500);
        assertEquals(32, click(network(), null, TerminalClick.BUTTON_RIGHT, false, key).stackSize);
    }

    @Test
    void shiftClickMovesIntoThePocketsAndNothingIsLost() {
        chest.setInventorySlotContents(0, new ItemStack(item, 40));
        drawers.drawer(0)
            .put(new ItemStack(item, 1), 50);
        for (int slot = 0; slot < 35; slot++) {
            pockets.setInventorySlotContents(slot, new ItemStack(new Item(), 64));
        }
        pockets.setInventorySlotContents(35, new ItemStack(item, 60));
        NetworkView network = network();
        assertNull(click(network, null, TerminalClick.BUTTON_LEFT, true, key));
        assertEquals(64, pockets.getStackInSlot(35).stackSize);
        assertEquals(86L, network.count(key));
    }

    @Test
    void aRightClickStopsReadingWhenItHasEnough() {
        final int[] reads = new int[1];
        FakeStorageWorld world = new FakeStorageWorld();
        TileEntityChest first = new TileEntityChest();
        for (int slot = 0; slot < 27; slot++) {
            first.setInventorySlotContents(slot, new ItemStack(item, 64));
        }
        world.chest(0, -1, 0, 0, first);
        for (int[] at : new int[][] { { 0, 1, 0 }, { 0, 0, -1 }, { 0, 0, 1 }, { -1, 0, 0 }, { 1, 0, 0 } }) {
            world.chest(at[0], at[1], at[2], 0, new TileEntityChest() {

                @Override
                public ItemStack getStackInSlot(int slot) {
                    reads[0]++;
                    return super.getStackInSlot(slot);
                }
            });
        }
        assertEquals(32, click(world.connected(), null, TerminalClick.BUTTON_RIGHT, false, key).stackSize);
        assertEquals(0, reads[0], "the other chests need not be read");
    }
}
