package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.tier.StorageTier;
import io.github.miguelsilvaporto.sccport.vault.TileEntityItemVault;

/** The shared stock list notices what others change, place, take away or load again. */
class NetworkPassTest {

    private final Item item = TestItems.item(64);
    private final Item other = TestItems.item(64);

    private static ItemKey key(Item of) {
        return ItemKey.of(TestItems.stack(of, 1));
    }

    private static NetworkView view(FakeStorageWorld world, ConnectorState state) {
        world.cable(0, 0, 0);
        world.getCable(0, 0, 0)
            .addPart(ForgeDirection.EAST.ordinal(), state);
        return NetworkScanner.scan(world, 0, 0, 0);
    }

    @Test
    void aChangeFromOutsideJustBeforeOurOwnIsNotOverlooked() {
        TileEntityItemVault vault = new TileEntityItemVault(StorageTier.SINGULARITY);
        NetworkView view = view(new FakeStorageWorld().tile(1, 0, 0, vault), new ConnectorState());
        view.list();
        vault.insertKey(key(other), 5L, false);
        view.insert(TestItems.stack(item, 3), false);
        assertEquals(
            Long.valueOf(5L),
            view.list()
                .get(key(other)));
        assertEquals(
            Long.valueOf(3L),
            view.list()
                .get(key(item)));
        vault.extractKey(key(other), 2L, false);
        view.extract(key(item), 1, false);
        assertEquals(
            Long.valueOf(3L),
            view.list()
                .get(key(other)));
        assertEquals(
            Long.valueOf(2L),
            view.list()
                .get(key(item)));
    }

    @Test
    void whatStandsInFrontOfAConnectorIsAskedAgain() {
        FakeStorageWorld world = new FakeStorageWorld().tile(1, 0, 0, null);
        NetworkView view = view(world, new ConnectorState());
        Map<ItemKey, Long> list = view.list();
        assertTrue(list.isEmpty());

        TileEntityChest placed = new TileEntityChest();
        placed.setInventorySlotContents(4, TestItems.stack(item, 7));
        world.tile(1, 0, 0, placed);
        assertEquals(
            Long.valueOf(7L),
            view.list()
                .get(key(item)),
            "a chest placed beside the connector");

        TileEntityChest loadedAgain = new TileEntityChest();
        loadedAgain.setInventorySlotContents(4, TestItems.stack(item, 7));
        world.tile(1, 0, 0, loadedAgain);
        loadedAgain.setInventorySlotContents(4, TestItems.stack(item, 2));
        assertEquals(
            Long.valueOf(2L),
            view.list()
                .get(key(item)),
            "the chunk of the chest was loaded again");

        TileEntityItemVault vault = new TileEntityItemVault(StorageTier.SINGULARITY);
        vault.insertKey(key(other), 900L, false);
        world.tile(1, 0, 0, vault);
        assertEquals(
            Long.valueOf(900L),
            view.list()
                .get(key(other)));
        assertNull(
            view.list()
                .get(key(item)));

        world.unload(1, 0, 0);
        assertTrue(
            view.list()
                .isEmpty());
    }

    @Test
    void theFilterDecidesAboutWhatLiesInASlotNow() {
        ItemFilter filter = new ItemFilter(27, TestItems.lookup(), TestItems.oreLookup());
        filter.set(0, "i:" + TestItems.id(item));
        ConnectorState state = new ConnectorState(filter);
        state.setFilterReads(true);
        TileEntityChest chest = new TileEntityChest();
        chest.setInventorySlotContents(0, TestItems.stack(other, 9));
        NetworkView view = view(new FakeStorageWorld().tile(1, 0, 0, chest), state);
        assertTrue(
            view.list()
                .isEmpty());
        chest.setInventorySlotContents(0, TestItems.stack(item, 4));
        assertEquals(
            Long.valueOf(4L),
            view.list()
                .get(key(item)));
        chest.setInventorySlotContents(0, TestItems.stack(other, 9));
        assertTrue(
            view.list()
                .isEmpty(),
            "a hidden item took the slot of a shown one");
    }

    @Test
    void connectorChangesDuringALongPassDoNotMakeTheLastSlotUnreachable() {
        Big big = new Big(4000);
        ItemFilter filter = new ItemFilter(27, TestItems.lookup(), TestItems.oreLookup());
        filter.set(0, "i:" + TestItems.id(other));
        ConnectorState state = new ConnectorState(filter);
        state.setFilterReads(true);
        NetworkView view = view(new FakeStorageWorld().tile(1, 0, 0, big), state);
        assertTrue(
            view.list()
                .isEmpty());
        big.slots[3999] = TestItems.stack(other, 5);
        for (int turn = 0; turn < 200; turn++) {
            filter.set(1, turn % 2 == 0 ? "i:" + TestItems.id(item) : null);
            if (view.list()
                .containsKey(key(other))) {
                return;
            }
        }
        throw new AssertionError("the last slot was never reached while the connector changed");
    }

    @Test
    void aFilteredOutSlotIsNotOfferedDuringTheRunningPass() {
        Big big = new Big(4000);
        big.slots[1000] = TestItems.stack(other, 5);
        ItemFilter filter = new ItemFilter(27, TestItems.lookup(), TestItems.oreLookup());
        filter.set(0, "i:" + TestItems.id(other));
        filter.set(1, "i:" + TestItems.id(item));
        ConnectorState state = new ConnectorState(filter);
        state.setFilterReads(true);
        NetworkView view = view(new FakeStorageWorld().tile(1, 0, 0, big), state);
        assertTrue(
            view.list()
                .containsKey(key(other)));
        view.list();
        filter.set(0, "i:" + TestItems.id(item));
        assertTrue(
            !view.list()
                .containsKey(key(other)),
            "a slot now hidden by the filter was still offered from the running pass");
    }

    @Test
    void aFilteredOutSlotIsNotOfferedWhenTheNextPassStarts() {
        Big big = new Big(4000);
        big.slots[1000] = TestItems.stack(other, 5);
        ItemFilter filter = new ItemFilter(27, TestItems.lookup(), TestItems.oreLookup());
        filter.set(0, "i:" + TestItems.id(other));
        filter.set(1, "i:" + TestItems.id(item));
        ConnectorState state = new ConnectorState(filter);
        state.setFilterReads(true);
        NetworkView view = view(new FakeStorageWorld().tile(1, 0, 0, big), state);
        assertTrue(
            view.list()
                .containsKey(key(other)));
        filter.set(0, "i:" + TestItems.id(item));
        assertTrue(
            !view.list()
                .containsKey(key(other)),
            "a slot now hidden by the filter was still offered when the pass began");
    }

    @Test
    void aSlotOfAGoneConnectorIsNotOfferedDuringTheRunningPass() {
        Big big = new Big(4000);
        big.slots[1000] = TestItems.stack(other, 5);
        FakeStorageWorld world = new FakeStorageWorld().tile(1, 0, 0, big);
        NetworkView view = view(world, new ConnectorState());
        assertTrue(
            view.list()
                .containsKey(key(other)));
        view.list();
        world.getCable(0, 0, 0)
            .invalidate();
        assertTrue(
            !view.list()
                .containsKey(key(other)),
            "a slot of a gone connector was still offered from the running pass");
    }

    private static final class Big extends TileEntity implements IInventory {

        private final net.minecraft.item.ItemStack[] slots;

        Big(int size) {
            slots = new net.minecraft.item.ItemStack[size];
        }

        @Override
        public int getSizeInventory() {
            return slots.length;
        }

        @Override
        public net.minecraft.item.ItemStack getStackInSlot(int slot) {
            return slots[slot];
        }

        @Override
        public net.minecraft.item.ItemStack decrStackSize(int slot, int amount) {
            return slots[slot] == null ? null : slots[slot].splitStack(amount);
        }

        @Override
        public net.minecraft.item.ItemStack getStackInSlotOnClosing(int slot) {
            return null;
        }

        @Override
        public void setInventorySlotContents(int slot, net.minecraft.item.ItemStack stack) {
            slots[slot] = stack;
        }

        @Override
        public String getInventoryName() {
            return "big";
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
        public boolean isUseableByPlayer(net.minecraft.entity.player.EntityPlayer player) {
            return true;
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int slot, net.minecraft.item.ItemStack stack) {
            return true;
        }
    }

    @Test
    void aNetworkThatChangesAllTheTimeIsStillReadToTheEnd() {
        Big big = new Big(4000);
        NetworkView view = view(new FakeStorageWorld().tile(1, 0, 0, big), new ConnectorState());
        view.list();
        big.slots[3999] = TestItems.stack(other, 5);
        for (int change = 0; change < 400; change++) {
            view.insert(TestItems.stack(item, 1), false);
            if (view.list()
                .containsKey(key(other))) {
                return;
            }
        }
        throw new AssertionError("the last slot was never reached while the network changed");
    }

    @Test
    void twoConnectorsOnOneLargeStorageNeverCountItTwice() {
        Big big = new Big(1500);
        for (int slot = 0; slot < 1500; slot++) {
            big.slots[slot] = TestItems.stack(item, 2);
        }
        FakeStorageWorld world = new FakeStorageWorld().tile(1, 0, 0, big)
            .cable(0, 0, 0)
            .cable(0, 1, 0)
            .cable(1, 1, 0);
        world.getCable(0, 0, 0)
            .addPart(ForgeDirection.EAST.ordinal(), new ConnectorState());
        world.getCable(1, 1, 0)
            .addPart(ForgeDirection.DOWN.ordinal(), new ConnectorState());
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        for (int look = 0; look < 60; look++) {
            assertEquals(
                Long.valueOf(3000L),
                view.list()
                    .get(key(item)),
                "look " + look);
        }
    }
}
