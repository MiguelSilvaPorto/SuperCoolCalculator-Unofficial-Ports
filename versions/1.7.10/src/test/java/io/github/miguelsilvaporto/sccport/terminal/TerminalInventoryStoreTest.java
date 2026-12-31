package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;
import io.github.miguelsilvaporto.sccport.wireless.WirelessTerminalItem;

class TerminalInventoryStoreTest {

    private static final class LimitedStore implements ItemStore {

        private final Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        private long capacity;

        LimitedStore(long capacity) {
            this.capacity = capacity;
        }

        @Override
        public Map<ItemKey, Long> list() {
            return stock;
        }

        @Override
        public long count(ItemKey key) {
            Long value = stock.get(key);
            return value == null ? 0L : value.longValue();
        }

        @Override
        public ItemStack insert(ItemStack input, boolean simulate) {
            if (input == null || input.getItem() == null || input.stackSize <= 0) {
                return input;
            }
            int max = Math.max(0, input.getMaxStackSize());
            ItemKey key = ItemKey.of(input);
            long roomByStack = max - count(key);
            long take = Math.min(input.stackSize, Math.min(capacity, roomByStack));
            if (take <= 0) {
                return input.copy();
            }
            if (simulate) {
                ItemStack rest = input.copy();
                rest.stackSize -= (int) take;
                return rest.stackSize <= 0 ? null : rest;
            }
            capacity -= take;
            stock.put(key, count(key) + take);
            int rest = input.stackSize - (int) take;
            if (rest <= 0) {
                return null;
            }
            ItemStack leftover = input.copy();
            leftover.stackSize = rest;
            return leftover;
        }

        @Override
        public ItemStack extract(ItemKey key, int amount, boolean simulate) {
            long have = count(key);
            int take = (int) Math.min(amount, have);
            if (take <= 0) {
                return null;
            }
            if (!simulate) {
                stock.put(key, have - take);
                capacity += take;
            }
            ItemStack out = key.toStack(take);
            return out;
        }
    }

    private static ItemStack stack(Item item, int count) {
        ItemStack stack = new ItemStack(item, count);
        return stack;
    }

    @Test
    void storesOnlyTheMainInventoryAndLeavesHotbarUntouched() {
        Item item = TerminalTestSupport.registeredItem(64);
        InventoryPlayer inventory = new InventoryPlayer(null);
        inventory.mainInventory[0] = stack(item, 5);
        inventory.mainInventory[8] = stack(item, 7);
        inventory.mainInventory[9] = stack(item, 10);
        inventory.mainInventory[35] = stack(item, 20);
        LimitedStore store = new LimitedStore(1000L);

        TerminalInventoryStore.Result result = TerminalInventoryStore.store(inventory, store);

        assertEquals(30L, result.stored);
        assertEquals(0L, result.left);
        assertNotNull(inventory.mainInventory[0], "hotbar slot 0 stays");
        assertEquals(5, inventory.mainInventory[0].stackSize);
        assertEquals(7, inventory.mainInventory[8].stackSize);
        assertNull(inventory.mainInventory[9]);
        assertNull(inventory.mainInventory[35]);
        assertEquals(30L, store.count(ItemKey.of(stack(item, 1))));
    }

    @Test
    void whatDoesNotFitStaysInItsSlot() {
        Item item = TerminalTestSupport.registeredItem(64);
        InventoryPlayer inventory = new InventoryPlayer(null);
        inventory.mainInventory[10] = stack(item, 40);
        inventory.mainInventory[20] = stack(item, 25);
        LimitedStore store = new LimitedStore(30L);

        TerminalInventoryStore.Result result = TerminalInventoryStore.store(inventory, store);

        assertEquals(30L, result.stored);
        assertEquals(35L, result.left);
        assertNotNull(inventory.mainInventory[10]);
        assertEquals(10, inventory.mainInventory[10].stackSize);
        assertNotNull(inventory.mainInventory[20]);
        assertEquals(25, inventory.mainInventory[20].stackSize);
        assertEquals(30L, store.count(ItemKey.of(stack(item, 1))));
        assertEquals(
            40 + 25,
            result.stored + inventory.mainInventory[10].stackSize + inventory.mainInventory[20].stackSize);
    }

    @Test
    void wirelessTerminalsAreNeverStored() {
        Item item = TerminalTestSupport.registeredItem(64);
        WirelessTerminalItem wireless = new WirelessTerminalItem(false);
        InventoryPlayer inventory = new InventoryPlayer(null);
        inventory.mainInventory[12] = stack(wireless, 1);
        inventory.mainInventory[13] = stack(item, 6);
        LimitedStore store = new LimitedStore(1000L);

        TerminalInventoryStore.Result result = TerminalInventoryStore.store(inventory, store);

        assertEquals(6L, result.stored);
        assertNotNull(inventory.mainInventory[12]);
        assertSame(wireless, inventory.mainInventory[12].getItem());
        assertNull(inventory.mainInventory[13]);
        assertEquals(0L, store.count(ItemKey.of(stack(wireless, 1))));
    }

    @Test
    void emptyInventoryAndMissingNetworkAreHarmless() {
        InventoryPlayer inventory = new InventoryPlayer(null);
        TerminalInventoryStore.Result empty = TerminalInventoryStore.store(inventory, new LimitedStore(100L));
        assertEquals(0L, empty.stored);
        assertEquals(0L, empty.left);

        Item item = TerminalTestSupport.registeredItem(64);
        inventory.mainInventory[9] = stack(item, 4);
        TerminalInventoryStore.Result noNetwork = TerminalInventoryStore.store(inventory, null);
        assertEquals(0L, noNetwork.stored);
        assertEquals(0L, noNetwork.left);
        assertNotNull(inventory.mainInventory[9]);
        assertEquals(4, inventory.mainInventory[9].stackSize);
    }

    @Test
    void splitStorageCountsAndConservation() {
        Item item = TerminalTestSupport.registeredItem(64);
        Item other = TerminalTestSupport.registeredItem(64);
        InventoryPlayer inventory = new InventoryPlayer(null);
        inventory.mainInventory[9] = stack(item, 30);
        inventory.mainInventory[10] = stack(other, 12);
        LimitedStore store = new LimitedStore(35L);

        TerminalInventoryStore.Result result = TerminalInventoryStore.store(inventory, store);

        assertEquals(35L, result.stored);
        assertEquals(7L, result.left);
        assertEquals(35L, store.count(ItemKey.of(stack(item, 1))) + store.count(ItemKey.of(stack(other, 1))));
        assertTrue(result.left > 0L);
    }
}
