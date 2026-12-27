package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class TerminalFiltersTest {

    @Test
    void modCountsIncludeCountsAllModsOrderingAndSelectedEmptyMod() {
        List<TerminalEntry> entries = new ArrayList<TerminalEntry>();
        Item item = item();
        entries.add(entry(item, 1, "Alpha", "gregtech"));
        entries.add(entry(item, 2, "Beta", "gregtech"));
        entries.add(entry(item, 3, "Gamma", "minecraft"));
        entries.add(entry(item, 4, "Delta", "zeta"));
        entries.add(entry(item, 5, "No mod", ""));

        List<TerminalFilters.ModCount> counts = TerminalFilters.modCounts(entries, "absent");
        assertEquals(4, counts.size());
        assertEquals(
            "gregtech",
            counts.get(0)
                .getId());
        assertEquals(
            2,
            counts.get(0)
                .getRows());
        assertEquals(
            "absent",
            counts.get(3)
                .getId());
        assertEquals(
            0,
            counts.get(3)
                .getRows());
        assertEquals(
            "minecraft",
            counts.get(1)
                .getId());
        assertEquals(
            "zeta",
            counts.get(2)
                .getId());
    }

    @Test
    void applyModSelectsOnlyThatNamespaceAndEmptyMeansEverything() {
        List<TerminalEntry> entries = new ArrayList<TerminalEntry>();
        Item item = item();
        TerminalEntry greg = entry(item, 1, "Alpha", "gregtech");
        TerminalEntry mine = entry(item, 2, "Beta", "minecraft");
        TerminalEntry other = entry(item, 3, "Gamma", "gregtech");
        entries.add(greg);
        entries.add(mine);
        entries.add(other);

        List<TerminalEntry> filtered = TerminalFilters.applyMod(entries, "gregtech");
        assertEquals(2, filtered.size());
        assertTrue(filtered.contains(greg));
        assertTrue(filtered.contains(other));
        assertEquals(
            3,
            TerminalFilters.applyMod(entries, "")
                .size());
        assertEquals(
            3,
            TerminalFilters.applyMod(entries, null)
                .size());
        assertEquals(
            0,
            TerminalFilters.applyMod(entries, "missing")
                .size());
        assertTrue(TerminalFilters.any("gregtech"));
        assertEquals(false, TerminalFilters.any(""));
    }

    @Test
    void viewModelFiltersByQueryCategoryModAndSortsWithoutTouchingTheSource() {
        Item item = new ItemBlock(new Block(Material.rock) {});
        Item plain = item();
        TerminalEntry keep = entry(item, 10, "Iron Ingot", "gregtech", 0, "alpha");
        TerminalEntry wrongMod = entry(item, 99, "Iron Ingot", "minecraft", 1, "beta");
        TerminalEntry wrongName = entry(item, 99, "Copper Ingot", "gregtech", 2, "gamma");
        TerminalEntry wrongCategory = entry(plain, 99, "Iron Food", "gregtech", 3, "delta");
        List<TerminalEntry> entries = new ArrayList<TerminalEntry>();
        entries.add(keep);
        entries.add(wrongMod);
        entries.add(wrongName);
        entries.add(wrongCategory);

        TerminalViewModel model = new TerminalViewModel();
        model.setEntries(entries);
        model.setQuery("iron");
        model.setCategory(TerminalCategory.BLOCKS);
        model.setFilterMod("gregtech");
        model.setSortMode(TerminalSearch.SortMode.COUNT);
        List<TerminalEntry> view = model.getView();
        assertEquals(1, view.size());
        assertEquals(keep, view.get(0));
        assertEquals(keep, view.get(0));
        assertTrue(model.getView() == view, "the view must be cached between frames");

        model.setFilterMod("minecraft");
        assertEquals(
            1,
            model.getView()
                .size());
        assertEquals(
            wrongMod,
            model.getView()
                .get(0));
    }

    @Test
    void twentyThousandEntriesAreFilteredAndSortedOnceUntilAnInputChanges() {
        List<TerminalEntry> entries = new ArrayList<TerminalEntry>(20000);
        Item item = item();
        for (int i = 0; i < 20000; i++) {
            entries.add(
                new TerminalEntry(
                    ItemKey.of(new ItemStack(item, 1, i)),
                    (long) (20000 - i),
                    "Item " + i,
                    i % 3 == 0 ? "gregtech" : "minecraft"));
        }
        TerminalViewModel model = new TerminalViewModel();
        model.setEntries(entries);
        model.setQuery("item");
        model.setSortMode(TerminalSearch.SortMode.NAME);
        model.setFilterMod("gregtech");
        List<TerminalEntry> first = model.getView();
        assertEquals(6667, first.size());
        assertTrue(model.getView() == first);
        assertTrue(model.getView() == first);

        model.setQuery("item 199");
        List<TerminalEntry> second = model.getView();
        assertTrue(second != first);
        assertTrue(second.size() < first.size());
        assertTrue(model.getView() == second);
    }

    private static Item item() {
        return new Item().setMaxStackSize(64)
            .setUnlocalizedName("filter_test");
    }

    private static TerminalEntry entry(Item fallback, int damage, String name, String modId) {
        return entry(fallback, 1L, name, modId, damage, name);
    }

    private static TerminalEntry entry(Item item, long count, String name, String modId) {
        return entry(item, count, name, modId, 1, name);
    }

    private static TerminalEntry entry(Item item, long count, String name, String modId, int damage,
        String unlocalized) {
        ItemStack stack = new ItemStack(item, 1, damage);
        stack.setStackDisplayName(name);
        ItemKey key = ItemKey.of(stack);
        return new TerminalEntry(key, count, name, modId);
    }
}
