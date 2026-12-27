package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class TerminalRecencyTest {

    @Test
    void fullListDiffMarksChangedAndNewEntriesButNotTheFirstList() {
        Item item = item();
        ItemKey unchanged = key(item, 0);
        ItemKey changed = key(item, 1);
        ItemKey fresh = key(item, 2);
        ItemKey removed = key(item, 3);
        Map<ItemKey, Long> before = new LinkedHashMap<ItemKey, Long>();
        before.put(unchanged, Long.valueOf(10L));
        before.put(changed, Long.valueOf(5L));
        before.put(removed, Long.valueOf(1L));
        Map<ItemKey, Long> after = new LinkedHashMap<ItemKey, Long>();
        after.put(unchanged, Long.valueOf(10L));
        after.put(changed, Long.valueOf(6L));
        after.put(fresh, Long.valueOf(2L));

        TerminalRecency recency = new TerminalRecency();
        recency.markDiff(new LinkedHashMap<ItemKey, Long>(), after);
        assertEquals(0L, recency.of(changed), "the first full list must not mark everything recent");

        recency.markDiff(before, after);
        assertEquals(0L, recency.of(unchanged));
        assertTrue(recency.of(changed) > 0L);
        assertTrue(recency.of(fresh) > 0L);
        assertEquals(recency.of(changed), recency.of(fresh), "one diff marks one round");
        assertEquals(0L, recency.of(removed));
    }

    @Test
    void deltaMarksEveryChangedItemAndClearsOnLogout() {
        Item item = item();
        TerminalRecency recency = new TerminalRecency();
        Map<ItemKey, Long> changes = new LinkedHashMap<ItemKey, Long>();
        changes.put(key(item, 1), Long.valueOf(0L));
        changes.put(key(item, 2), Long.valueOf(80L));
        recency.markChanges(changes);
        assertTrue(recency.of(key(item, 1)) > 0L);
        assertTrue(recency.of(key(item, 2)) > 0L);
        assertEquals(0L, recency.of(key(item, 3)));

        recency.clear();
        assertEquals(0L, recency.of(key(item, 2)));
    }

    @Test
    void recentSortPutsTheNewestChangedFirstThenAmountThenName() {
        Item item = item();
        TerminalEntry older = entry(item, 100L, 0, "Alpha");
        TerminalEntry newer = entry(item, 1L, 1, "Beta");
        TerminalEntry newerBig = entry(item, 50L, 2, "Alpha");
        List<TerminalEntry> entries = new ArrayList<TerminalEntry>();
        entries.add(older);
        entries.add(newer);
        entries.add(newerBig);
        TerminalRecency recency = new TerminalRecency();
        recency.mark(older.getKey(), 1L);
        recency.mark(newer.getKey(), 2L);
        recency.mark(newerBig.getKey(), 2L);
        List<TerminalEntry> sorted = TerminalSearch.sort(entries, TerminalSearch.SortMode.RECENT, recency);
        assertEquals(
            newerBig.getKey(),
            sorted.get(0)
                .getKey());
        assertEquals(
            newer.getKey(),
            sorted.get(1)
                .getKey());
        assertEquals(
            older.getKey(),
            sorted.get(2)
                .getKey());
    }

    private static Item item() {
        return new Item().setMaxStackSize(64)
            .setUnlocalizedName("recency_test");
    }

    private static ItemKey key(Item item, int damage) {
        return ItemKey.of(new ItemStack(item, 1, damage));
    }

    private static TerminalEntry entry(Item item, long count, int damage, String name) {
        return new TerminalEntry(key(item, damage), count, name, "test");
    }
}
