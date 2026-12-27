package io.github.miguelsilvaporto.sccport.order;

import static io.github.miguelsilvaporto.sccport.order.OrderTestSupport.recipe;
import static io.github.miguelsilvaporto.sccport.order.OrderTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.ExecutionResult;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.storage.InventoryStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;

class OrderExecutionTest {

    private final OrderTestSupport.TestResolver resolver = new OrderTestSupport.TestResolver();

    private static long count(Map<ItemKey, Long> map, ItemStack stack) {
        Long value = map.get(ItemKey.of(stack));
        return value == null ? 0L : value.longValue();
    }

    @Test
    void executesOnTheStorageAndMovesOutputIntoTheNetwork() {
        Item target = resolver.item();
        Item base = resolver.item();
        OrderTestSupport.TestRecipeSource source = new OrderTestSupport.TestRecipeSource();
        source.add(recipe(stack(target, 1), stack(base, 1)));
        OrderTestSupport.TestInventory storage = new OrderTestSupport.TestInventory(3, 64);
        storage.put(0, stack(base, 5));
        Map<ItemKey, Long> liveStock = StorageLogic
            .list(Collections.<net.minecraft.inventory.IInventory>singletonList(storage));
        CraftPlan plan = OrderPlanning
            .planCraft(stack(target, 1), 3, liveStock, source, FluidStore.empty(), FluidOption.AUTO);
        assertTrue(plan.isPossible());

        OrderTestSupport.TestInventory player = new OrderTestSupport.TestInventory(2, 64);
        List<ItemStack> dropped = new ArrayList<ItemStack>();
        ExecutionResult execution = OrderExecution.execute(
            plan,
            new InventoryStore(Collections.<net.minecraft.inventory.IInventory>singletonList(storage)),
            FluidStore.empty(),
            player,
            new OrderDelivery.DropSink() {

                @Override
                public void drop(ItemStack stack) {
                    dropped.add(stack.copy());
                }
            });

        assertTrue(execution.isSuccess(), execution.getReason());
        assertTrue(dropped.isEmpty());
        Map<ItemKey, Long> afterStorage = StorageLogic
            .list(Collections.<net.minecraft.inventory.IInventory>singletonList(storage));
        assertEquals(3L, count(afterStorage, stack(target, 1)));
        assertEquals(2L, count(afterStorage, stack(base, 1)));
        assertEquals(
            0L,
            StorageLogic.list(Collections.<net.minecraft.inventory.IInventory>singletonList(player))
                .size());
    }

    @Test
    void refusedRollbackItemsGoToThePlayerAndNothingDisappears() {
        Item target = resolver.item();
        Item base = resolver.item();
        OrderTestSupport.TestRecipeSource source = new OrderTestSupport.TestRecipeSource();
        source.add(recipe(stack(target, 1), stack(base, 1)));
        // The store takes inputs but refuses to take anything back, like a connector that only
        // exports; the failed execution must return the inputs through homeless delivery.
        OneWayStore store = new OneWayStore();
        store.put(stack(base, 10));
        Map<ItemKey, Long> before = new LinkedHashMap<ItemKey, Long>(store.list());
        CraftPlan plan = OrderPlanning
            .planCraft(stack(target, 1), 3, before, source, FluidStore.empty(), FluidOption.AUTO);
        assertTrue(plan.isPossible());

        OrderTestSupport.TestInventory player = new OrderTestSupport.TestInventory(1, 64);
        List<ItemStack> dropped = new ArrayList<ItemStack>();
        ExecutionResult execution = OrderExecution
            .execute(plan, store, FluidStore.empty(), player, new OrderDelivery.DropSink() {

                @Override
                public void drop(ItemStack stack) {
                    dropped.add(stack.copy());
                }
            });

        assertFalse(execution.isSuccess());
        assertEquals(
            Long.valueOf(3L),
            execution.getHomeless()
                .get(ItemKey.of(stack(base, 1))));
        assertTrue(dropped.isEmpty());
        Map<ItemKey, Long> playerItems = StorageLogic
            .list(Collections.<net.minecraft.inventory.IInventory>singletonList(player));
        assertEquals(3L, count(playerItems, stack(base, 1)));
        // Initial 10 base = 7 still in the store + 3 returned to the player.
        Map<ItemKey, Long> after = new LinkedHashMap<ItemKey, Long>(store.list());
        addAll(after, playerItems);
        for (ItemStack drop : dropped) {
            add(after, drop);
        }
        assertEquals(10L, count(after, stack(base, 1)));
        assertEquals(0L, count(after, stack(target, 1)));
    }

    private static void addAll(Map<ItemKey, Long> map, Map<ItemKey, Long> extra) {
        for (Map.Entry<ItemKey, Long> entry : extra.entrySet()) {
            Long current = map.get(entry.getKey());
            map.put(
                entry.getKey(),
                Long.valueOf(
                    (current == null ? 0L : current.longValue()) + entry.getValue()
                        .longValue()));
        }
    }

    private static void add(Map<ItemKey, Long> map, ItemStack stack) {
        ItemKey key = ItemKey.of(stack);
        Long current = map.get(key);
        map.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + stack.stackSize));
    }

    private static final class OneWayStore implements ItemStore {

        private final Map<ItemKey, Long> items = new LinkedHashMap<ItemKey, Long>();

        void put(ItemStack stack) {
            ItemKey key = ItemKey.of(stack);
            items.put(key, Long.valueOf(stack.stackSize));
        }

        @Override
        public Map<ItemKey, Long> list() {
            return new LinkedHashMap<ItemKey, Long>(items);
        }

        @Override
        public long count(ItemKey key) {
            Long value = items.get(key);
            return value == null ? 0L : value.longValue();
        }

        @Override
        public ItemStack insert(ItemStack input, boolean simulate) {
            return input == null ? null : input.copy();
        }

        @Override
        public ItemStack extract(ItemKey key, int amount, boolean simulate) {
            Long value = items.get(key);
            if (value == null || value.longValue() <= 0L || amount <= 0) {
                return null;
            }
            int taken = (int) Math.min(value.longValue(), amount);
            long left = value.longValue() - taken;
            if (left <= 0L) {
                items.remove(key);
            } else {
                items.put(key, Long.valueOf(left));
            }
            return key.toStack(taken);
        }
    }
}
