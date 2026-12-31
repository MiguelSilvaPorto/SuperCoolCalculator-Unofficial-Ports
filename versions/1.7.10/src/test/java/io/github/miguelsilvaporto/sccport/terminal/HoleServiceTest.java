package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;

class HoleServiceTest {

    private static final class FakeStore implements ItemStore {

        final Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();

        void put(ItemStack stack, long amount) {
            stock.put(ItemKey.of(stack), amount);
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
            return input;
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
            }
            ItemStack out = key.toStack(take);
            return out;
        }
    }

    private static final class FakeHole implements HoleTarget {

        final long perItem;
        long devoured;
        int calls;

        FakeHole(long perItem) {
            this.perItem = perItem;
        }

        @Override
        public String where() {
            return "1 64 2";
        }

        @Override
        public long valueOf(Item item) {
            return perItem;
        }

        @Override
        public long devour(Item item, long count) {
            calls++;
            devoured += count;
            return perItem * count;
        }
    }

    @AfterEach
    void cleanRegistry() {
        HoleTargets.clear();
    }

    @Test
    void withoutABlackHoleNothingIsEverTakenFromTheNetwork() {
        Item item = TerminalTestSupport.registeredItem(64);
        FakeStore store = new FakeStore();
        ItemStack sample = new ItemStack(item, 10);
        store.put(sample, 10L);
        ItemKey key = ItemKey.of(sample);

        HoleService.Dump dump = HoleService.dumpFrom(store, key, 5L, null);

        assertEquals(0L, dump.thrown);
        assertEquals(0L, dump.fe);
        assertEquals(10L, store.count(key));
    }

    @Test
    void extractingMoreThanAvailableTakesOnlyWhatIsThere() {
        Item item = TerminalTestSupport.registeredItem(64);
        FakeStore store = new FakeStore();
        ItemStack sample = new ItemStack(item, 10);
        store.put(sample, 10L);
        FakeHole hole = new FakeHole(25L);

        HoleService.Dump dump = HoleService.dumpFrom(store, ItemKey.of(sample), 50L, hole);

        assertEquals(10L, dump.thrown);
        assertEquals(250L, dump.fe);
        assertEquals(10L, hole.devoured);
        assertEquals(0L, store.count(ItemKey.of(sample)));
        assertEquals(1, hole.calls);
    }

    @Test
    void dumpingPartOfTheStockKeepsTheRestAndNeverDestroysMore() {
        Item item = TerminalTestSupport.registeredItem(64);
        FakeStore store = new FakeStore();
        ItemStack sample = new ItemStack(item, 40);
        store.put(sample, 40L);
        ItemKey key = ItemKey.of(sample);
        FakeHole hole = new FakeHole(3L);

        HoleService.Dump dump = HoleService.dumpFrom(store, key, 15L, hole);

        assertEquals(15L, dump.thrown);
        assertEquals(45L, dump.fe);
        assertEquals(25L, store.count(key));
        assertEquals(store.count(key) + dump.thrown, 40L);
    }

    @Test
    void carriedStackSplitsExactlyAndEmptyStackGoesAway() {
        Item item = TerminalTestSupport.registeredItem(64);
        InventoryPlayer inventory = new InventoryPlayer(null);
        inventory.setItemStack(new ItemStack(item, 20));
        FakeHole hole = new FakeHole(10L);

        HoleService.Dump first = HoleService.dumpCarried(inventory, 8L, hole);

        assertEquals(8L, first.thrown);
        assertEquals(80L, first.fe);
        assertNotNull(inventory.getItemStack());
        assertEquals(12, inventory.getItemStack().stackSize);

        HoleService.Dump second = HoleService.dumpCarried(inventory, 99L, hole);

        assertEquals(12L, second.thrown);
        assertEquals(120L, second.fe);
        assertNull(inventory.getItemStack());
    }

    @Test
    void carriedStackStaysUntouchedWithoutABlackHole() {
        Item item = TerminalTestSupport.registeredItem(64);
        InventoryPlayer inventory = new InventoryPlayer(null);
        ItemStack carried = new ItemStack(item, 20);
        inventory.setItemStack(carried);

        HoleService.Dump dump = HoleService.dumpCarried(inventory, 5L, null);

        assertEquals(0L, dump.thrown);
        assertSame(carried, inventory.getItemStack());
        assertEquals(20, inventory.getItemStack().stackSize);
    }

}
