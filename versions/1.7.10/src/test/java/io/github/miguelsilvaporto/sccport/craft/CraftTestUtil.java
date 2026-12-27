package io.github.miguelsilvaporto.sccport.craft;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;

/** Assertion and construction helpers shared by the crafting tests. */
final class CraftTestUtil {

    private CraftTestUtil() {}

    static Map<ItemKey, Long> stock(ItemStack... stacks) {
        Map<ItemKey, Long> result = new LinkedHashMap<ItemKey, Long>();
        for (ItemStack stack : stacks) {
            if (stack == null || stack.stackSize <= 0) {
                continue;
            }
            ItemKey key = ItemKey.of(stack);
            Long current = result.get(key);
            long updated = (current == null ? 0L : current.longValue()) + stack.stackSize;
            result.put(key, Long.valueOf(updated));
        }
        return result;
    }

    static List<IInventory> inventories(IInventory... inventories) {
        List<IInventory> list = new ArrayList<IInventory>();
        for (IInventory inventory : inventories) {
            list.add(inventory);
        }
        return list;
    }

    static List<IInventory> inventories(TestInventory... inventories) {
        List<IInventory> list = new ArrayList<IInventory>();
        for (TestInventory inventory : inventories) {
            list.add(inventory);
        }
        return list;
    }

    static Map<ItemKey, Long> contents(TestInventory... inventories) {
        return StorageLogic.list(inventories(inventories));
    }

    static long count(Map<ItemKey, Long> counts, ItemStack prototype) {
        Long value = counts.get(ItemKey.of(prototype));
        return value == null ? 0L : value.longValue();
    }

    static long count(TestInventory inventory, ItemStack prototype) {
        return count(ketCounts(inventory), prototype);
    }

    static Map<ItemKey, Long> ketCounts(TestInventory inventory) {
        return StorageLogic.list(Arrays.<IInventory>asList(inventory));
    }

    static void assertCount(Map<ItemKey, Long> counts, ItemStack prototype, long expected) {
        assertEquals(expected, count(counts, prototype), "count of " + prototype);
    }

    static void assertStackEquals(ItemStack expected, ItemStack actual) {
        if (expected == null) {
            assertNull(actual);
            return;
        }
        assertNotNull(actual);
        assertSame(expected.getItem(), actual.getItem());
        assertEquals(expected.getItemDamage(), actual.getItemDamage());
        assertEquals(expected.stackSize, actual.stackSize);
        assertEquals(expected.stackTagCompound, actual.stackTagCompound);
    }

    static String describe(ItemStack stack) {
        if (stack == null) {
            return "null";
        }
        return stack.getItem()
            .getUnlocalizedName() + ":"
            + stack.getItemDamage()
            + (stack.stackTagCompound == null ? "" : stack.stackTagCompound.toString());
    }
}
