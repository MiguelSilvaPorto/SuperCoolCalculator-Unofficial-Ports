package io.github.miguelsilvaporto.sccport.tier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.ControllerStorage;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class MachineTierActionTest {

    @Test
    void consumeStonesTakesFromStorage() {
        Item stone = TierUpgrades.stepStone(SccTier.BASIC);
        FakeStorage storage = new FakeStorage();
        storage.add(stone, 2);

        MachineTierAction.Result result = MachineTierAction.consumeStones(
            SccTier.BASIC, SccTier.RED_DWARF, 1, storage);

        assertEquals(MachineTierAction.Result.OK, result);
        assertEquals(1L, storage.count(ItemKey.of(new ItemStack(stone, 1, 0))));
    }

    @Test
    void consumeStonesFailsWhenMissing() {
        Item stone = TierUpgrades.stepStone(SccTier.BASIC);
        FakeStorage storage = new FakeStorage();
        storage.add(stone, 0);

        MachineTierAction.Result result = MachineTierAction.consumeStones(
            SccTier.BASIC, SccTier.RED_DWARF, 1, storage);

        assertEquals(MachineTierAction.Result.MISSING, result);
        assertEquals(0L, storage.count(ItemKey.of(new ItemStack(stone, 1, 0))));
    }

    @Test
    void consumeStonesNoTarget() {
        FakeStorage storage = new FakeStorage();
        MachineTierAction.Result result = MachineTierAction.consumeStones(
            SccTier.RED_DWARF, SccTier.BASIC, 1, storage);
        assertEquals(MachineTierAction.Result.NO_TARGET, result);
    }

    @Test
    void consumeStonesNeedsMultiplier() {
        Item stone = TierUpgrades.stepStone(SccTier.BASIC);
        FakeStorage storage = new FakeStorage();
        storage.add(stone, 1);
        // multiplier 2 means 2 stones needed
        MachineTierAction.Result result = MachineTierAction.consumeStones(
            SccTier.BASIC, SccTier.RED_DWARF, 2, storage);
        assertEquals(MachineTierAction.Result.MISSING, result);
        // not taken
        assertEquals(1L, storage.count(ItemKey.of(new ItemStack(stone, 1, 0))));
    }

    private static final class FakeStorage implements ControllerStorage {
        private final Map<ItemKey, Long> items = new HashMap<ItemKey, Long>();

        void add(Item item, int count) {
            ItemKey key = ItemKey.of(new ItemStack(item, 1, 0));
            items.put(key, Long.valueOf(count));
        }

        @Override
        public Map<ItemKey, Long> snapshot() {
            return new HashMap<ItemKey, Long>(items);
        }

        @Override
        public long count(ItemKey key) {
            Long v = items.get(key);
            return v == null ? 0L : v.longValue();
        }

        @Override
        public boolean take(ItemKey key, long amount) {
            long have = count(key);
            if (have < amount) {
                return false;
            }
            items.put(key, Long.valueOf(have - amount));
            return true;
        }

        @Override
        public boolean give(ItemKey key, long amount) {
            items.put(key, Long.valueOf(count(key) + amount));
            return true;
        }
    }
}
