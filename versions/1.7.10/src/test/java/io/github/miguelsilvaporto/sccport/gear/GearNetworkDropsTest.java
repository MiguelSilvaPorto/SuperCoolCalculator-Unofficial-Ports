package io.github.miguelsilvaporto.sccport.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;

class GearNetworkDropsTest {

    private static final class LimitedStore implements ItemStore {

        int capacity;
        boolean explode;

        LimitedStore(int capacity) {
            this.capacity = capacity;
        }

        @Override
        public Map<ItemKey, Long> list() {
            return new LinkedHashMap<ItemKey, Long>();
        }

        @Override
        public long count(ItemKey key) {
            return 0L;
        }

        @Override
        public ItemStack insert(ItemStack input, boolean simulate) {
            if (explode) {
                throw new IllegalStateException("foreign storage");
            }
            int accepted = Math.min(capacity, input.stackSize);
            if (!simulate) {
                capacity -= accepted;
            }
            int left = input.stackSize - accepted;
            if (left <= 0) {
                return null;
            }
            ItemStack rest = input.copy();
            rest.stackSize = left;
            return rest;
        }

        @Override
        public ItemStack extract(ItemKey key, int amount, boolean simulate) {
            return null;
        }
    }

    private static ItemStack stack(int count) {
        return new ItemStack(new Item(), count, 0);
    }

    @Test
    void allDropsGoIntoNetworkWhenThereIsRoom() {
        LimitedStore store = new LimitedStore(100);
        List<ItemStack> drops = new ArrayList<ItemStack>();
        drops.add(stack(32));
        drops.add(stack(10));
        assertEquals(42, GearNetworkDrops.insertInto(store, drops));
        assertTrue(drops.isEmpty());
        assertEquals(58, store.capacity);
        assertEquals(0, GearNetworkDrops.insertInto(store, drops));
    }

    @Test
    void partialFitLeavesTheRestForThePlayerAndNeverLosesItems() {
        LimitedStore store = new LimitedStore(10);
        List<ItemStack> drops = new ArrayList<ItemStack>();
        drops.add(stack(64));
        assertEquals(10, GearNetworkDrops.insertInto(store, drops));
        assertEquals(1, drops.size());
        assertEquals(54, drops.get(0).stackSize);
        assertEquals(0, store.capacity);
        assertEquals(0, GearNetworkDrops.insertInto(store, drops));
        assertEquals(54, drops.get(0).stackSize);

        LimitedStore mixed = new LimitedStore(7);
        List<ItemStack> several = new ArrayList<ItemStack>();
        several.add(stack(5));
        several.add(stack(5));
        several.add(stack(5));
        int moved = GearNetworkDrops.insertInto(mixed, several);
        assertEquals(7, moved);
        int left = 0;
        for (ItemStack drop : several) {
            left += drop.stackSize;
        }
        assertEquals(15 - moved, left);
        assertEquals(2, several.size());
    }

    @Test
    void nullStoreEmptyAndThrowingStoreKeepDrops() {
        List<ItemStack> drops = new ArrayList<ItemStack>();
        drops.add(stack(3));
        assertEquals(0, GearNetworkDrops.insertInto(null, drops));
        assertEquals(1, drops.size());
        assertEquals(0, GearNetworkDrops.insertInto(new LimitedStore(10), new ArrayList<ItemStack>()));
        LimitedStore broken = new LimitedStore(10);
        broken.explode = true;
        assertEquals(0, GearNetworkDrops.insertInto(broken, drops));
        assertEquals(1, drops.size());
        assertEquals(3, drops.get(0).stackSize);
    }

    @Test
    void insertedRemainderIsNullOrPositiveOnly() {
        ItemStore store = new LimitedStore(0);
        List<ItemStack> drops = new ArrayList<ItemStack>();
        drops.add(stack(4));
        assertNotNull(store.insert(stack(1), true));
        assertEquals(0, GearNetworkDrops.insertInto(store, drops));
        assertNotNull(drops.get(0));
    }
}
