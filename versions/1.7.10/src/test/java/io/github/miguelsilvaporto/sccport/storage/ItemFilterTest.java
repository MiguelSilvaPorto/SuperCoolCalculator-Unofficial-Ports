package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ItemFilterTest {

    private Item itemA;
    private Item itemB;
    private Item itemC;
    private Map<String, Item> byId;
    private Map<Item, List<String>> oreNames;
    private ItemFilter filter;

    @BeforeEach
    void setUp() {
        itemA = new Item().setMaxStackSize(64);
        itemB = new Item().setMaxStackSize(16);
        itemC = new Item().setMaxStackSize(1);
        byId = new HashMap<String, Item>();
        byId.put("test:a", itemA);
        byId.put("test:b", itemB);
        byId.put("test:c", itemC);
        oreNames = new HashMap<Item, List<String>>();
        oreNames.put(itemA, Arrays.asList("ingotIron", "ingotTest"));
        oreNames.put(itemB, Arrays.asList("gemDiamond"));
        oreNames.put(itemC, Collections.<String>emptyList());
        filter = new ItemFilter(ItemFilter.CONNECTOR_SLOTS, new ItemFilter.ItemLookup() {

            @Override
            public Item byId(String id) {
                return byId.get(id);
            }
        }, new ItemFilter.OreLookup() {

            @Override
            public List<String> namesOf(ItemStack stack) {
                List<String> names = oreNames.get(stack.getItem());
                return names == null ? Collections.<String>emptyList() : names;
            }
        });
    }

    @Test
    void defaultsSlotsAndSaveLoad() {
        assertEquals(27, filter.size());
        assertTrue(filter.isEmpty());
        assertFalse(filter.blacklist());
        assertEquals(0, filter.firstFree());
        assertNull(filter.entry(0));
        assertNull(filter.entry(-1));
        assertNull(filter.entry(27));
        assertTrue(filter.accepts(TestItems.stack(itemA, 1)));
        assertTrue(filter.acceptsItem(itemA));
        assertFalse(filter.accepts(null));
        assertFalse(filter.acceptsItem(null));
        assertFalse(filter.mayPrefer());

        filter.set(0, "i:test:a");
        filter.set(26, "!t:gem*");
        filter.set(5, "");
        filter.set(6, "   ");
        assertNull(filter.entry(5));
        assertNull(filter.entry(6));
        assertEquals(1, filter.firstFree());
        filter.setBlacklist(true);
        assertTrue(filter.blacklist());
        assertTrue(filter.mayPrefer() == false);

        NBTTagCompound tag = new NBTTagCompound();
        filter.save(tag);
        ItemFilter loaded = new ItemFilter(27);
        loaded.load(tag);
        assertEquals("i:test:a", loaded.entry(0));
        assertEquals("!t:gem*", loaded.entry(26));
        assertTrue(loaded.blacklist());
        assertNull(loaded.entry(1));
        assertEquals(filter, loaded);

        filter.set(0, null);
        filter.set(26, null);
        filter.setBlacklist(false);
        assertTrue(filter.isEmpty());
        NBTTagCompound cleared = new NBTTagCompound();
        filter.save(cleared);
        loaded.load(cleared);
        assertTrue(loaded.isEmpty());
        assertFalse(loaded.blacklist());
    }

    @Test
    void whitelistAndBlacklist() {
        filter.set(0, "i:test:a");
        assertFalse(filter.blacklist());
        assertTrue(filter.accepts(TestItems.stack(itemA, 1)));
        assertFalse(filter.accepts(TestItems.stack(itemB, 1)));
        assertFalse(filter.accepts(TestItems.stack(itemC, 1)));
        assertTrue(filter.acceptsItem(itemA));
        assertFalse(filter.acceptsItem(itemB));
        assertTrue(filter.prefers(TestItems.stack(itemA, 1)));
        assertFalse(filter.prefers(TestItems.stack(itemB, 1)));

        filter.setBlacklist(true);
        assertFalse(filter.prefers(TestItems.stack(itemA, 1)));
        assertFalse(filter.accepts(TestItems.stack(itemA, 1)));
        assertTrue(filter.accepts(TestItems.stack(itemB, 1)));
        assertTrue(filter.accepts(TestItems.stack(itemC, 1)));
        assertTrue(filter.acceptsItem(itemB));
        assertFalse(filter.acceptsItem(itemA));
    }

    @Test
    void excludeRuleRemovesMatchesFromWhitelistAndBlacklist() {
        filter.set(0, "i:test:a");
        filter.set(1, "!i:test:a");
        assertFalse(filter.accepts(TestItems.stack(itemA, 1)));
        assertFalse(filter.accepts(TestItems.stack(itemB, 1)));

        ItemFilter denyOnly = new ItemFilter(27, new ItemFilter.ItemLookup() {

            @Override
            public Item byId(String id) {
                return byId.get(id);
            }
        }, null);
        denyOnly.set(0, "!i:test:b");
        assertTrue(denyOnly.accepts(TestItems.stack(itemA, 1)));
        assertFalse(denyOnly.accepts(TestItems.stack(itemB, 1)));
        assertTrue(denyOnly.accepts(TestItems.stack(itemC, 1)));

        ItemFilter blacklist = new ItemFilter(27, new ItemFilter.ItemLookup() {

            @Override
            public Item byId(String id) {
                return byId.get(id);
            }
        }, null);
        blacklist.set(0, "i:test:a");
        blacklist.set(1, "!i:test:b");
        blacklist.setBlacklist(true);
        assertFalse(blacklist.accepts(TestItems.stack(itemA, 1)));
        assertTrue(blacklist.accepts(TestItems.stack(itemB, 1)));
        assertTrue(blacklist.accepts(TestItems.stack(itemC, 1)));
    }

    @Test
    void oreDictionaryRuleAndGlobPatterns() {
        filter.set(0, "t:ingot*");
        assertTrue(filter.accepts(TestItems.stack(itemA, 1)));
        assertFalse(filter.accepts(TestItems.stack(itemB, 1)));
        assertTrue(filter.acceptsItem(itemA));
        assertFalse(filter.acceptsItem(itemB));
        assertEquals("ingot*", ItemFilter.tagOf("t:ingot*@test:a"));
        assertEquals("t:ingot*", ItemFilter.tagEntry("ingot*"));
        assertTrue(filter.prefers(TestItems.stack(itemA, 1)));

        filter.set(0, "t:*Diamond");
        assertFalse(filter.accepts(TestItems.stack(itemA, 1)));
        assertTrue(filter.accepts(TestItems.stack(itemB, 1)));

        filter.set(0, "t:ingotIron");
        assertTrue(filter.accepts(TestItems.stack(itemA, 1)));
        assertFalse(filter.accepts(TestItems.stack(itemB, 1)));

        filter.set(0, "!t:*Diamond");
        assertTrue(filter.accepts(TestItems.stack(itemA, 1)));
        assertFalse(filter.accepts(TestItems.stack(itemB, 1)));

        filter.set(0, "t:raw*Gold*Bar");
        assertFalse(filter.accepts(TestItems.stack(itemA, 1)));
        oreNames.put(itemA, Arrays.asList("rawTestGoldBar"));
        filter.set(0, "t:raw*Gold*Bar");
        assertTrue(filter.accepts(TestItems.stack(itemA, 1)));
    }

    @Test
    void exactRuleMatchesDamageAndNbt() {
        ItemStack exact = TestItems.tagged(itemA, 1, 3, "foo", "bar");
        String entry = ItemFilter.exactEntry(exact, "test:a");
        assertNotNull(entry);
        assertTrue(entry.startsWith("x:test:a|3|"));
        assertTrue(entry.length() <= ItemFilter.EXACT_MAX_LENGTH);
        assertTrue(
            ItemFilter.body(entry)
                .startsWith("x:"));

        filter.set(0, entry);
        assertTrue(filter.accepts(TestItems.tagged(itemA, 5, 3, "foo", "bar")));
        assertFalse(filter.accepts(TestItems.tagged(itemA, 5, 3, "foo", "baz")));
        assertFalse(filter.accepts(TestItems.stack(itemA, 5, 3)));
        assertFalse(filter.accepts(TestItems.stack(itemA, 5, 4)));
        assertTrue(filter.acceptsItem(itemA));

        String noTag = ItemFilter.exactEntry(TestItems.stack(itemA, 1, 0), "test:a");
        assertNotNull(noTag);
        filter.set(0, noTag);
        assertTrue(filter.accepts(TestItems.stack(itemA, 1, 0)));
        assertFalse(filter.accepts(TestItems.stack(itemA, 1, 1)));
        assertFalse(filter.accepts(TestItems.tagged(itemA, 1, 0, "foo", "bar")));
    }

    @Test
    void oreRulesCheckEachStackInsteadOfCachingOneDecisionPerItem() {
        final Item item = new Item().setMaxStackSize(64);
        ItemFilter filter = new ItemFilter(27, new ItemFilter.ItemLookup() {

            @Override
            public Item byId(String id) {
                return item;
            }
        }, new ItemFilter.OreLookup() {

            @Override
            public List<String> namesOf(ItemStack stack) {
                return stack.getItemDamage() == 0 ? Collections.singletonList("ingotTest")
                    : Collections.singletonList("dustTest");
            }
        });
        filter.set(0, "t:ingot*");

        assertTrue(filter.accepts(TestItems.stack(item, 1, 0)));
        assertFalse(filter.accepts(TestItems.stack(item, 1, 1)), "damage 1 is a dust, not an ingot");
        assertTrue(filter.prefers(TestItems.stack(item, 1, 0)));
        assertFalse(filter.prefers(TestItems.stack(item, 1, 1)), "damage 1 is not a preferred ingot");
        assertFalse(filter.accepts(TestItems.stack(item, 1, 1)));
        assertTrue(filter.accepts(TestItems.stack(item, 1, 0)));
    }

    @Test
    void helpersFlipDenyAndLengths() {
        assertEquals("!i:test:a", ItemFilter.flip("i:test:a"));
        assertEquals("i:test:a", ItemFilter.flip("!i:test:a"));
        assertNull(ItemFilter.flip(null));
        assertEquals("  ", ItemFilter.flip("  "));
        assertTrue(ItemFilter.denied("!i:test:a"));
        assertFalse(ItemFilter.denied("i:test:a"));
        assertEquals("i:test:a", ItemFilter.body("!i:test:a"));
        assertEquals(ItemFilter.MAX_LENGTH, ItemFilter.maxLength("i:test:a"));
        assertEquals(ItemFilter.EXACT_MAX_LENGTH, ItemFilter.maxLength("x:test:a|0"));

        assertEquals("t:ingotTest", ItemFilter.tagEntry("ingotTest"));
        assertEquals("t:ingotTest", ItemFilter.tagEntry("ingotTest", itemA));
        assertNull(ItemFilter.iconOf("i:missing"));
        assertNull(ItemFilter.iconOf("t:ingot*"));
        assertNull(ItemFilter.tagOf("i:test:a"));

        StringBuilder longEntry = new StringBuilder("t:");
        for (int i = 0; i < ItemFilter.MAX_LENGTH; i++) {
            longEntry.append('x');
        }
        filter.set(1, longEntry.toString());
        assertNull(filter.entry(1));
    }

    @Test
    void stampChangesAndHasItemRules() {
        int before = filter.stamp();
        assertFalse(filter.hasItemRules());
        filter.set(0, "i:test:a");
        assertTrue(filter.stamp() > before);
        assertTrue(filter.hasItemRules());
        int after = filter.stamp();
        filter.set(1, "!i:test:b");
        assertTrue(filter.stamp() > after);
        filter.setBlacklist(true);
        assertTrue(filter.hasItemRules());
    }
}
