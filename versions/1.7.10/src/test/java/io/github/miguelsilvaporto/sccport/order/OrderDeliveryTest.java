package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;

class OrderDeliveryTest {

    private final OrderTestSupport.TestResolver resolver = new OrderTestSupport.TestResolver();

    private static void add(Map<ItemKey, Long> map, ItemStack stack) {
        if (stack == null || stack.stackSize <= 0) {
            return;
        }
        ItemKey key = ItemKey.of(stack);
        Long current = map.get(key);
        map.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + stack.stackSize));
    }

    private static Map<ItemKey, Long> total(OrderTestSupport.TestInventory inventory, List<ItemStack> dropped) {
        Map<ItemKey, Long> all = new LinkedHashMap<ItemKey, Long>();
        Map<ItemKey, Long> inside = StorageLogic.list(Collections.singletonList(inventory));
        for (Map.Entry<ItemKey, Long> entry : inside.entrySet()) {
            all.put(entry.getKey(), entry.getValue());
        }
        for (ItemStack stack : dropped) {
            add(all, stack);
        }
        return all;
    }

    @Test
    void homelessItemsFitIntoInventoryOrDropAtPlayerWithoutLoss() {
        Item first = resolver.item();
        Item second = resolver.item();
        OrderTestSupport.TestInventory inventory = new OrderTestSupport.TestInventory(2, 64);
        Map<ItemKey, Long> homeless = new LinkedHashMap<ItemKey, Long>();
        bulk(homeless, OrderTestSupport.stack(first, 100));
        bulk(homeless, OrderTestSupport.stack(second, 10));
        List<ItemStack> dropped = new ArrayList<ItemStack>();

        OrderDelivery.deliver(inventory, homeless, new OrderDelivery.DropSink() {

            @Override
            public void drop(ItemStack stack) {
                dropped.add(stack.copy());
            }
        });

        assertEquals(homeless, total(inventory, dropped), "nothing may disappear");
        assertEquals(64, countIn(inventory, first, 0));
        assertEquals(36, countIn(inventory, first, 1));
        assertEquals(10, countDropped(dropped, second));
    }

    @Test
    void fullInventoryDropsEverythingAtThePlayerIncludingNbt() {
        Item filler = resolver.item();
        Item target = resolver.item();
        OrderTestSupport.TestInventory inventory = new OrderTestSupport.TestInventory(2, 64);
        inventory.put(0, OrderTestSupport.stack(filler, 64));
        inventory.put(1, OrderTestSupport.stack(filler, 64));
        Map<ItemKey, Long> homeless = new LinkedHashMap<ItemKey, Long>();
        ItemStack tagged = OrderTestSupport.tagged(target, 70, 3, "custom", "kept");
        bulk(homeless, tagged);
        List<ItemStack> dropped = new ArrayList<ItemStack>();

        OrderDelivery.deliver(inventory, homeless, new OrderDelivery.DropSink() {

            @Override
            public void drop(ItemStack stack) {
                dropped.add(stack.copy());
            }
        });

        assertEquals(0, countIn(inventory, target));
        assertEquals(70, countDropped(dropped, target));
        assertEquals(2, dropped.size());
        ItemStack leftover = dropped.get(0);
        assertEquals(64, leftover.stackSize);
        assertEquals(3, leftover.getItemDamage());
        assertEquals("kept", leftover.stackTagCompound.getString("custom"));
        assertTrue(leftover.getItem() == target);
    }

    @Test
    void allHomelessItemsFitAndNoDropIsNeeded() {
        Item item = resolver.item();
        OrderTestSupport.TestInventory inventory = new OrderTestSupport.TestInventory(3, 64);
        Map<ItemKey, Long> homeless = new LinkedHashMap<ItemKey, Long>();
        bulk(homeless, OrderTestSupport.stack(item, 70));
        List<ItemStack> dropped = new ArrayList<ItemStack>();

        OrderDelivery.deliver(inventory, homeless, new OrderDelivery.DropSink() {

            @Override
            public void drop(ItemStack stack) {
                dropped.add(stack.copy());
            }
        });

        assertTrue(dropped.isEmpty());
        assertEquals(homeless, total(inventory, dropped));
        assertEquals(64, countIn(inventory, item, 0));
        assertEquals(6, countIn(inventory, item, 1));
    }

    @Test
    void unstackableItemsAreDeliveredOneByOne() {
        Item item = new Item().setMaxStackSize(1);
        resolver.item(); // keep synthetic resolver usage explicit for the helper
        OrderTestSupport.TestInventory inventory = new OrderTestSupport.TestInventory(2, 64);
        Map<ItemKey, Long> homeless = new LinkedHashMap<ItemKey, Long>();
        ItemStack stack = new ItemStack(item, 1, 0);
        ItemKey key = ItemKey.of(stack);
        homeless.put(key, Long.valueOf(5L));
        List<ItemStack> dropped = new ArrayList<ItemStack>();

        OrderDelivery.deliver(inventory, homeless, new OrderDelivery.DropSink() {

            @Override
            public void drop(ItemStack stack) {
                dropped.add(stack.copy());
            }
        });

        Map<ItemKey, Long> seen = new LinkedHashMap<ItemKey, Long>();
        int droppedCount = 0;
        for (int i = 0; i < 2; i++) {
            ItemStack inside = inventory.getStackInSlot(i);
            if (inside != null) {
                add(seen, inside);
                assertEquals(1, inside.stackSize);
            }
        }
        for (ItemStack drop : dropped) {
            add(seen, drop);
            droppedCount += drop.stackSize;
        }
        assertEquals(homeless, seen);
        assertEquals(3, droppedCount);
        assertEquals(Long.valueOf(5L), seen.get(key));
    }

    private static void bulk(Map<ItemKey, Long> map, ItemStack prototype) {
        ItemKey key = ItemKey.of(prototype);
        map.put(key, Long.valueOf(prototype.stackSize));
    }

    private static long countIn(OrderTestSupport.TestInventory inventory, Item item) {
        long total = 0L;
        for (int i = 0; i < inventory.getSizeInventory(); i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (stack != null && stack.getItem() == item) {
                total += stack.stackSize;
            }
        }
        return total;
    }

    private static long countIn(OrderTestSupport.TestInventory inventory, Item item, int slot) {
        ItemStack stack = inventory.getStackInSlot(slot);
        return stack != null && stack.getItem() == item ? stack.stackSize : 0;
    }

    private static long countDropped(List<ItemStack> dropped, Item item) {
        long total = 0L;
        for (ItemStack stack : dropped) {
            if (stack.getItem() == item) {
                total += stack.stackSize;
            }
        }
        return total;
    }
}
