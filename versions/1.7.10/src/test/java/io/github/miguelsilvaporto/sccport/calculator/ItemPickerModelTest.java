package io.github.miguelsilvaporto.sccport.calculator;

import static io.github.miguelsilvaporto.sccport.calculator.CalculatorTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class ItemPickerModelTest {

    private static final class Entry implements ItemPickerModel.Entry {

        private final ItemKey key;
        private final String name;
        private final String registry;

        Entry(Item item, String name, String registry) {
            this.key = ItemKey.of(stack(item, 1));
            this.name = name;
            this.registry = registry;
        }

        @Override
        public ItemKey getKey() {
            return key;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public String getRegistryName() {
            return registry;
        }
    }

    @Test
    void filterMatchesWordsModsAndCraftableOnly() {
        Item a = CalculatorTestSupport.item();
        Item b = CalculatorTestSupport.item();
        Item c = CalculatorTestSupport.item();
        List<ItemPickerModel.Entry> all = Arrays.<ItemPickerModel.Entry>asList(
            new Entry(a, "Iron Ingot", "minecraft:iron_ingot"),
            new Entry(b, "Iron Ore", "minecraft:iron_ore"),
            new Entry(c, "Copper Ingot", "gregtech:copper_ingot"));
        assertEquals(
            3,
            ItemPickerModel.filter(all, "", false, key -> true)
                .size());
        assertEquals(
            2,
            ItemPickerModel.filter(all, "iron", false, key -> true)
                .size());
        assertEquals(
            1,
            ItemPickerModel.filter(all, "iron ingot", false, key -> true)
                .size());
        assertEquals(
            1,
            ItemPickerModel.filter(all, "  IRON   INGOT ", false, key -> true)
                .size());
        assertEquals(
            1,
            ItemPickerModel.filter(all, "@gregtech", false, key -> true)
                .size());
        assertEquals(
            1,
            ItemPickerModel.filter(all, "@minecraft iron ingot", false, key -> true)
                .size());
        assertEquals(
            1,
            ItemPickerModel.filter(all, "iron", true, key -> key.equals(ItemKey.of(stack(a, 1))))
                .size());
        assertEquals(
            0,
            ItemPickerModel.filter(all, "copper", true, key -> key.equals(ItemKey.of(stack(a, 1))))
                .size());
        assertEquals(
            1,
            ItemPickerModel.filter(all, "minecraft:iron_ore", false, key -> true)
                .size());
        assertTrue(
            ItemPickerModel.filter(null, "", false, key -> true)
                .isEmpty());
        assertTrue(
            ItemPickerModel.filter(all, "nothing", false, key -> true)
                .isEmpty());
        assertTrue(
            ItemPickerModel.filter(all, "iron", true, null)
                .isEmpty());
    }

    @Test
    void filterIgnoresAccentsLikeTheTerminalSearch() {
        Item chest = CalculatorTestSupport.item();
        Item water = CalculatorTestSupport.item();
        List<ItemPickerModel.Entry> all = Arrays.<ItemPickerModel.Entry>asList(
            new Entry(chest, "Ba\u00fa", "minecraft:chest"),
            new Entry(water, "\u00c1gua", "minecraft:water"));
        assertEquals(
            1,
            ItemPickerModel.filter(all, "bau", false, key -> true)
                .size());
        assertEquals(
            1,
            ItemPickerModel.filter(all, "BA\u00da", false, key -> true)
                .size());
        assertEquals(
            1,
            ItemPickerModel.filter(all, "agua", false, key -> true)
                .size());
        assertEquals(
            1,
            ItemPickerModel.filter(all, "bau @minecraft", false, key -> true)
                .size());
        assertEquals(
            0,
            ItemPickerModel.filter(all, "bau @gregtech", false, key -> true)
                .size());
    }

    @Test
    void gridGeometryMapsClicksColumnsAndScrollClamps() {
        assertEquals(21, ItemPickerModel.columns(388));
        assertEquals(1, ItemPickerModel.columns(10));
        assertEquals(3, ItemPickerModel.rows(45, 20));
        assertEquals(0, ItemPickerModel.rows(0, 20));
        assertEquals(0, ItemPickerModel.clampScroll(-5, 60, 20, 20));
        assertEquals(0, ItemPickerModel.clampScroll(10, 1, 20, 100));
        assertEquals(38, ItemPickerModel.clampScroll(99, 60, 20, 20));
        assertEquals(14, ItemPickerModel.clampScroll(14, 60, 20, 20));
        assertEquals(0, ItemPickerModel.slotAt(14, 42, 12, 40, 388, 100, 20, 0, 25));
        assertEquals(19, ItemPickerModel.slotAt(14 + 19 * 18, 42, 12, 40, 388, 100, 20, 0, 25));
        assertEquals(20, ItemPickerModel.slotAt(14, 42 + 18, 12, 40, 388, 100, 20, 0, 25));
        assertEquals(20, ItemPickerModel.slotAt(14, 42, 12, 40, 388, 100, 20, 18, 25));
        assertEquals(4, ItemPickerModel.slotAt(14 + 4 * 18, 42, 12, 40, 388, 100, 20, 0, 25));
        assertEquals(-1, ItemPickerModel.slotAt(5, 42, 12, 40, 388, 100, 20, 0, 25));
        assertEquals(-1, ItemPickerModel.slotAt(14 + 5 * 18, 42, 12, 40, 388, 100, 5, 0, 3));
        assertEquals(-1, ItemPickerModel.slotAt(14, 42, 12, 40, 388, 100, 20, 0, 0));
        assertEquals(18, ItemPickerModel.CELL);
        assertEquals(388, ItemPickerModel.gridWidth(400));
    }

    @Test
    void pickerEntriesCanBeBuiltFromAnItemWithoutBreakingOnUnnamedItems() {
        Item item = new Item();
        ItemPickerModel.RegistryEntry entry = ItemPickerModel.registryEntry(item, "minecraft:test_item");
        assertNotNull(entry);
        assertEquals(
            item,
            entry.getKey()
                .getItem());
        assertFalse(
            entry.getSearchText()
                .isEmpty());
        assertTrue(
            entry.getSearchText()
                .contains("@minecraft"));
        assertTrue(
            entry.getSearchText()
                .contains("test_item"));
        ItemPickerModel.RegistryEntry noRegistry = ItemPickerModel.registryEntry(item, "");
        assertNotNull(noRegistry);
        assertTrue(
            noRegistry.getName()
                .isEmpty() || noRegistry.getName() != null);
        assertNull(ItemPickerModel.registryEntry(null, "x"));
        assertNull(ItemPickerModel.registryEntry(new Item() {

            @Override
            public String getItemStackDisplayName(ItemStack stack) {
                throw new IllegalStateException("broken item");
            }
        }, "broken:item"));
        List<ItemPickerModel.Entry> list = new ArrayList<ItemPickerModel.Entry>();
        list.add(entry);
        assertEquals(
            1,
            ItemPickerModel.filter(list, "test", false, null)
                .size());
    }
}
