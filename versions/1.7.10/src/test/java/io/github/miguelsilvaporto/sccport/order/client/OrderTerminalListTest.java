package io.github.miguelsilvaporto.sccport.order.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalEntry;

class OrderTerminalListTest {

    @Test
    void mergesMissingCraftablesAsZeroWithoutChangingStockOrOverwritingIt() {
        Item stored = new Item().setMaxStackSize(64);
        Item craftableOnly = new Item().setMaxStackSize(64);
        ItemKey storedKey = ItemKey.of(new ItemStack(stored, 1));
        ItemKey craftableKey = ItemKey.of(new ItemStack(craftableOnly, 1));
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(storedKey, Long.valueOf(42L));
        List<ItemKey> craftables = Arrays.asList(storedKey, craftableKey, craftableKey);

        Map<ItemKey, Long> merged = OrderTerminalList.merge(stock, craftables, true);
        assertEquals(2, merged.size());
        assertEquals(Long.valueOf(42L), merged.get(storedKey));
        assertEquals(Long.valueOf(0L), merged.get(craftableKey), "stock wins over craftable-only zero");
        assertEquals(1, stock.size(), "input stock map is not modified");

        Map<ItemKey, Long> hidden = OrderTerminalList.merge(stock, craftables, false);
        assertEquals(1, hidden.size());
        assertTrue(hidden.containsKey(storedKey));
        assertFalse(hidden.containsKey(craftableKey));

        assertEquals(
            1,
            OrderTerminalList.merge(stock, null, true)
                .size());
        assertEquals(
            0,
            OrderTerminalList.merge(null, null, true)
                .size());
    }

    @Test
    void exactNbtKeysAreNotFoldedIntoThePlainCraftableEntry() {
        Item item = new Item().setMaxStackSize(64);
        ItemStack plainStack = new ItemStack(item, 1);
        ItemStack taggedStack = new ItemStack(item, 1);
        taggedStack.stackTagCompound = new net.minecraft.nbt.NBTTagCompound();
        taggedStack.stackTagCompound.setString("k", "v");
        ItemKey plain = ItemKey.of(plainStack);
        ItemKey tagged = ItemKey.of(taggedStack);
        Map<ItemKey, Long> merged = OrderTerminalList
            .merge(Collections.<ItemKey, Long>emptyMap(), Arrays.asList(plain, tagged), true);
        assertEquals(2, merged.size());
        assertEquals(Long.valueOf(0L), merged.get(plain));
        assertEquals(Long.valueOf(0L), merged.get(tagged));
    }

    @Test
    void zeroCountEntriesAreTheCraftableOnlyOnes() {
        Item item = new Item().setMaxStackSize(64);
        ItemKey key = ItemKey.of(new ItemStack(item, 1));
        assertTrue(OrderTerminalList.isCraftableOnly(new TerminalEntry(key, 0L, null, "")));
        assertFalse(OrderTerminalList.isCraftableOnly(new TerminalEntry(key, 1L, null, "")));
        assertFalse(OrderTerminalList.isCraftableOnly(null));
    }
}
