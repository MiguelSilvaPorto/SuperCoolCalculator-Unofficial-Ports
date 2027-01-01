package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class TerminalSearchTest {

    /** From play: "@tinkers" found nothing, as the mod calls itself TConstruct. */
    @Test
    void aModIsFoundByTheNamePlayersKnow() {
        TerminalSearch.MOD_NAMES.put("TConstruct", TerminalSearch.searchable("Tinkers' Construct"));
        try {
            assertTrue(TerminalSearch.matches("Smeltery", "TConstruct", "@tinkers"));
            assertTrue(TerminalSearch.matches("Smeltery", "TConstruct", "@TinkersConstruct smel"));
            assertTrue(TerminalSearch.matches("Smeltery", "TConstruct", "@tcon"));
            assertFalse(TerminalSearch.matches("Smeltery", "TConstruct", "@forestry"));
        } finally {
            TerminalSearch.MOD_NAMES.clear();
        }
    }

    @Test
    void searchIsCaseInsensitiveAndNeedsAllWordsInTheName() {
        assertTrue(TerminalSearch.matches("Diamond Sword", "minecraft", "diamond"));
        assertTrue(TerminalSearch.matches("Diamond Sword", "minecraft", "DIAMOND"));
        assertTrue(TerminalSearch.matches("Diamond Sword", "minecraft", "sword diamond"));
        assertTrue(TerminalSearch.matches("Diamond Sword", "minecraft", "  diamond   SWORD  "));
        assertTrue(TerminalSearch.matches("Diamond Sword", "minecraft", "diam"));
        assertTrue(TerminalSearch.matches("Diamond Sword", "minecraft", ""));
        assertTrue(TerminalSearch.matches("Diamond Sword", "minecraft", "   "));
        assertTrue(TerminalSearch.matches("Diamond Sword", "minecraft", null));
        assertFalse(TerminalSearch.matches("Diamond Sword", "minecraft", "diamond pickaxe"));
        assertFalse(TerminalSearch.matches("Diamond Sword", "minecraft", "gold"));
        assertFalse(TerminalSearch.matches("Diamond Sword", "minecraft", "diamonx"));
        assertFalse(TerminalSearch.matches((String) null, "minecraft", "diamond"));
        assertTrue(TerminalSearch.matches((String) null, "minecraft", "@minecraft"));
    }

    @Test
    void atWordMatchesModIdNotItemName() {
        assertTrue(TerminalSearch.matches("Diamond Sword", "minecraft", "@mine"));
        assertTrue(TerminalSearch.matches("Diamond Sword", "minecraft", "@MINE"));
        assertTrue(TerminalSearch.matches("Diamond Sword", "minecraft", "@craft"));
        assertTrue(TerminalSearch.matches("Diamond Sword", "minecraft", "@minecraft diamond"));
        assertTrue(TerminalSearch.matches("Diamond Sword", "minecraft", "diamond @mine"));
        assertTrue(TerminalSearch.matches("Diamond Sword", "minecraft", "@"));
        assertFalse(TerminalSearch.matches("Diamond Sword", "minecraft", "@forge"));
        assertTrue(TerminalSearch.matches("minecraft stick", "othermod", "minecraft"));
        assertFalse(TerminalSearch.matches("minecraft stick", "othermod", "@minecraft"));
        assertTrue(TerminalSearch.matches("Steel Ingot", "gregtech", "@greg steel"));
        assertTrue(TerminalSearch.matches("Steel Ingot", "gregtech", "@greg @tech"));
        assertFalse(TerminalSearch.matches("Steel Ingot", "gregtech", "@greg @other"));
    }

    @Test
    void itemMatchingUsesDisplayNameAndRegistryModId() {
        Item item = new Item().setMaxStackSize(64)
            .setUnlocalizedName("terminal_test_item");
        ItemStack stack = new ItemStack(item, 1);
        stack.setStackDisplayName("Magic Wand");
        assertTrue(TerminalSearch.matches(stack, "magic"));
        assertTrue(TerminalSearch.matches(stack, "WAND magic"));
        assertFalse(TerminalSearch.matches(stack, "pickaxe"));
        assertFalse(TerminalSearch.matches(stack, "@minecraft"));
        assertTrue(TerminalSearch.matches(stack, "@"));
        assertEquals("", TerminalSearch.modIdOf(item));
        assertEquals("", TerminalSearch.modIdOf(null));
        assertFalse(TerminalSearch.matches((ItemStack) null, "magic"));
    }

    @Test
    void sortsByCountDescendingOrNameAscending() {
        Item item = new Item().setMaxStackSize(64);
        List<TerminalEntry> entries = Arrays.asList(
            entry(item, 5, 1, "beta", "mod"),
            entry(item, 5, 2, "alpha", "mod"),
            entry(item, 100, 3, "gamma", "mod"),
            entry(item, 5, 4, "delta", "mod"));

        List<TerminalEntry> byCount = TerminalSearch.sort(entries, TerminalSearch.SortMode.COUNT);
        assertEquals(Arrays.asList("gamma", "alpha", "beta", "delta"), names(byCount));

        List<TerminalEntry> byName = TerminalSearch.sort(entries, TerminalSearch.SortMode.NAME);
        assertEquals(Arrays.asList("alpha", "beta", "delta", "gamma"), names(byName));

        List<TerminalEntry> caseInsensitive = Arrays.asList(
            entry(item, 1, 1, "Banana", "mod"),
            entry(item, 1, 2, "apple", "mod"),
            entry(item, 1, 3, "Apple", "mod"));
        assertEquals(
            Arrays.asList("Apple", "apple", "Banana"),
            names(TerminalSearch.sort(caseInsensitive, TerminalSearch.SortMode.NAME)));
    }

    @Test
    void filtersAndSortsCombinedView() {
        Item item = new Item().setMaxStackSize(64);
        List<TerminalEntry> entries = Arrays.asList(
            new TerminalEntry(key(item, 0), 50, "Iron Ingot", "minecraft"),
            new TerminalEntry(key(item, 1), 5, "Golden Ingot", "minecraft"),
            new TerminalEntry(key(item, 2), 99, "Iron Plate", "gregtech"),
            new TerminalEntry(key(item, 3), 1, "Wooden Stick", "minecraft"));

        List<TerminalEntry> filtered = TerminalSearch.filter(entries, "ingot");
        assertEquals(2, filtered.size());
        assertEquals(
            "Iron Ingot",
            TerminalSearch.sort(filtered, TerminalSearch.SortMode.COUNT)
                .get(0)
                .getName());
        assertEquals(
            "Golden Ingot",
            TerminalSearch.sort(filtered, TerminalSearch.SortMode.COUNT)
                .get(1)
                .getName());

        List<TerminalEntry> modded = TerminalSearch.filter(entries, "iron @greg");
        assertEquals(1, modded.size());
        assertEquals(
            "Iron Plate",
            modded.get(0)
                .getName());
    }

    @Test
    void buildsViewFromTotals() {
        Item item = new Item().setMaxStackSize(64);
        ItemStack custom = new ItemStack(item, 1);
        custom.setStackDisplayName("Zeta Block");
        ItemStack plain = new ItemStack(item, 1);
        plain.setStackDisplayName("Alpha Block");
        Map<ItemKey, Long> totals = new LinkedHashMap<ItemKey, Long>();
        totals.put(ItemKey.of(custom), Long.valueOf(10L));
        totals.put(ItemKey.of(plain), Long.valueOf(30L));

        List<TerminalEntry> view = TerminalSearch.view(totals, "block", TerminalSearch.SortMode.COUNT);
        assertEquals(2, view.size());
        assertEquals(
            "Alpha Block",
            view.get(0)
                .getName());
        assertEquals(
            30L,
            view.get(0)
                .getCount());
        assertEquals(
            "Zeta Block",
            view.get(1)
                .getName());

        assertTrue(
            TerminalSearch.view(totals, "missing", TerminalSearch.SortMode.COUNT)
                .isEmpty());
        assertEquals(
            2,
            TerminalSearch.view(totals, "", TerminalSearch.SortMode.NAME)
                .size());
    }

    @Test
    void nbtVariantWithCustomNameIsSearchableSeparately() {
        Item item = new Item().setMaxStackSize(64);
        ItemStack tagged = new ItemStack(item, 1);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("level", 3);
        tagged.stackTagCompound = tag;
        tagged.setStackDisplayName("Named Pick");
        assertTrue(TerminalSearch.matches(tagged, "named pick"));
        assertFalse(TerminalSearch.matches(tagged, "shovel"));
    }

    @Test
    void sortsByModAndById() {
        Item item = new Item().setMaxStackSize(64);
        List<TerminalEntry> entries = Arrays.asList(
            entry(item, 5, 1, "Zeta", "zeta"),
            entry(item, 9, 2, "Alpha", "alpha"),
            entry(item, 1, 3, "Beta", "beta"),
            entry(item, 7, 4, "Alpha", "alpha"));

        List<TerminalEntry> byMod = TerminalSearch.sort(entries, TerminalSearch.SortMode.MOD);
        assertEquals(Arrays.asList("Alpha", "Alpha", "Beta", "Zeta"), names(byMod));
        assertEquals(
            "alpha",
            byMod.get(0)
                .getModId());
        assertEquals(
            "alpha",
            byMod.get(1)
                .getModId());
        assertEquals(
            9L,
            byMod.get(0)
                .getCount());

        List<TerminalEntry> byId = TerminalSearch.sort(entries, TerminalSearch.SortMode.ID);
        int previous = Integer.MIN_VALUE;
        for (TerminalEntry entry : byId) {
            int id = Item.getIdFromItem(
                entry.getKey()
                    .getItem());
            assertTrue(id >= previous);
            previous = id;
        }
        assertEquals(TerminalSearch.SortMode.NAME, TerminalSearch.SortMode.COUNT.next());
        assertEquals(TerminalSearch.SortMode.MOD, TerminalSearch.SortMode.NAME.next());
        assertEquals(TerminalSearch.SortMode.ID, TerminalSearch.SortMode.MOD.next());
        assertEquals(TerminalSearch.SortMode.RECENT, TerminalSearch.SortMode.ID.next());
        assertEquals(TerminalSearch.SortMode.COUNT, TerminalSearch.SortMode.RECENT.next());
        assertEquals("amount", TerminalSearch.SortMode.COUNT.key());
        assertEquals("name", TerminalSearch.SortMode.NAME.key());
        assertEquals("mod", TerminalSearch.SortMode.MOD.key());
        assertEquals("id", TerminalSearch.SortMode.ID.key());
        assertEquals("recent", TerminalSearch.SortMode.RECENT.key());
        assertEquals(TerminalSearch.SortMode.COUNT, TerminalSearch.SortMode.byKey("amount"));
        assertEquals(TerminalSearch.SortMode.RECENT, TerminalSearch.SortMode.byKey("recent"));
        assertEquals(null, TerminalSearch.SortMode.byKey("bad"));
    }

    @Test
    void filtersByCategoryAndCombinesWithTheQueryAndModFilter() {
        Item blockItem = new ItemBlock(new Block(Material.rock) {});
        Item plain = new Item().setMaxStackSize(64);
        TerminalEntry block = new TerminalEntry(key(blockItem, 0), 5L, "Iron Block", "minecraft");
        TerminalEntry plainItem = new TerminalEntry(key(plain, 1), 4L, "Iron Food", "minecraft");
        TerminalEntry otherMod = new TerminalEntry(key(blockItem, 2), 3L, "Iron Block", "othermod");
        List<TerminalEntry> entries = Arrays.asList(block, plainItem, otherMod);
        List<TerminalEntry> all = TerminalSearch.filter(entries, "iron", TerminalCategory.ALL);
        assertEquals(3, all.size());
        List<TerminalEntry> filtered = TerminalFilters
            .applyMod(TerminalSearch.filter(entries, "iron", TerminalCategory.BLOCKS), "othermod");
        assertEquals(1, filtered.size());
        assertEquals(otherMod, filtered.get(0));
    }

    private static TerminalEntry entry(Item item, long count, int damage, String name, String modId) {
        return new TerminalEntry(ItemKey.of(new ItemStack(item, 1, damage)), count, name, modId);
    }

    private static ItemKey key(Item item, int damage) {
        return ItemKey.of(new ItemStack(item, 1, damage));
    }

    private static List<String> names(List<TerminalEntry> entries) {
        List<String> names = new ArrayList<String>();
        for (TerminalEntry entry : entries) {
            names.add(entry.getName());
        }
        return names;
    }

    @Test
    void accentsDoNotMatter() {
        assertTrue(TerminalSearch.matches("\u00C1gua", "minecraft", "agua"));
        assertTrue(TerminalSearch.matches("Lingote de A\u00E7o", "x", "a\u00E7o"));
        assertTrue(TerminalSearch.matches("Lingote de A\u00E7o", "x", "ACO"));
        assertFalse(TerminalSearch.matches("\u00C1gua", "minecraft", "lava"));
    }
}
