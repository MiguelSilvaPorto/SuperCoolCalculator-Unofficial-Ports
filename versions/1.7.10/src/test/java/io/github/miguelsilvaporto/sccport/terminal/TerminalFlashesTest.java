package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class TerminalFlashesTest {

    @Test
    void fullListMarksOnlyChangedAndRemovedEntries() {
        Item item = new Item().setMaxStackSize(64);
        ItemKey unchanged = key(item, 0);
        ItemKey changed = key(item, 1);
        ItemKey removed = key(item, 2);
        ItemKey fresh = key(item, 3);
        Map<ItemKey, Long> before = new LinkedHashMap<ItemKey, Long>();
        before.put(unchanged, Long.valueOf(10L));
        before.put(changed, Long.valueOf(5L));
        before.put(removed, Long.valueOf(1L));
        Map<ItemKey, Long> after = new LinkedHashMap<ItemKey, Long>();
        after.put(unchanged, Long.valueOf(10L));
        after.put(changed, Long.valueOf(6L));
        after.put(fresh, Long.valueOf(2L));

        TerminalFlashes flashes = new TerminalFlashes();
        flashes.recordFull(before, after, 1000L);
        assertEquals(0.0F, flashes.intensity(unchanged, 1000L));
        assertEquals(1.0F, flashes.intensity(changed, 1000L));
        assertEquals(1.0F, flashes.intensity(fresh, 1000L));
        assertEquals(1.0F, flashes.intensity(removed, 1000L));
    }

    @Test
    void deltaFlashFadesLinearlyOverSevenHundredMilliseconds() {
        Item item = new Item().setMaxStackSize(64);
        ItemKey key = key(item, 0);
        Map<ItemKey, Long> changes = new LinkedHashMap<ItemKey, Long>();
        changes.put(key, Long.valueOf(12L));
        TerminalFlashes flashes = new TerminalFlashes();
        flashes.recordChanges(changes, 2000L);
        assertEquals(1.0F, flashes.intensity(key, 2000L));
        assertEquals(0.5F, flashes.intensity(key, 2350L), 0.0001F);
        assertEquals(0.0F, flashes.intensity(key, 2700L));
        assertEquals(0.0F, flashes.intensity(key, 2800L));
        assertEquals(0.0F, flashes.intensity(null, 2000L));
        assertEquals(700L, TerminalFlashes.FLASH_MS);
        assertEquals(0.85F, TerminalFlashes.STRENGTH, 0.0001F);
        assertTrue(flashes.intensity(key, 2000L) == 0.0F);
    }

    private static ItemKey key(Item item, int damage) {
        return ItemKey.of(new ItemStack(item, 1, damage));
    }
}
