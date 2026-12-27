package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.TileEntityCable;

class RandomMovesTest {

    @Test
    void fifteenHundredRandomMovesWithFixedSeedNeverLoseOrDuplicateItems() {
        Item item64 = TestItems.item(64);
        Item item16 = TestItems.item(16);
        Item item1 = TestItems.item(1);

        TileEntityChest north = new TileEntityChest();
        TileEntityChest east = new TileEntityChest();
        TileEntityChest southFirst = new TileEntityChest();
        TileEntityChest southSecond = new TileEntityChest();

        FakeStorageWorld world = new FakeStorageWorld().chest(0, 1, 0, 0, north)
            .chest(1, 0, 0, 0, east)
            .chest(0, 0, 1, 0, southFirst)
            .chest(0, 0, 2, 0, southSecond)
            .cable(0, 0, 0);
        TileEntityCable cable = world.getCable(0, 0, 0);
        cable.addPart(ForgeDirection.UP.ordinal(), new ConnectorState());
        cable.addPart(ForgeDirection.EAST.ordinal(), new ConnectorState());
        cable.addPart(ForgeDirection.SOUTH.ordinal(), new ConnectorState());

        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        assertEquals(
            3,
            view.storages()
                .size());
        assertEquals(
            3,
            view.counted()
                .size());

        Map<ItemKey, Integer> external = new LinkedHashMap<ItemKey, Integer>();
        ItemStack stack64 = TestItems.stack(item64, 1);
        ItemStack stack64Damaged = TestItems.stack(item64, 1, 1);
        ItemStack stack16 = TestItems.stack(item16, 1);
        ItemStack stack1 = TestItems.stack(item1, 1);
        ItemStack stackTagged = TestItems.tagged(item64, 1, 0, "seed", "fixed");
        external.put(ItemKey.of(stack64), Integer.valueOf(300));
        external.put(ItemKey.of(stack64Damaged), Integer.valueOf(200));
        external.put(ItemKey.of(stack16), Integer.valueOf(200));
        external.put(ItemKey.of(stack1), Integer.valueOf(40));
        external.put(ItemKey.of(stackTagged), Integer.valueOf(150));

        Map<ItemKey, Long> initialTotals = combine(external, view.list());
        assertTrue(initialTotals.size() == 5);

        Random random = new Random(20261226L);
        int actualMoves = 0;

        for (int step = 0; actualMoves < 1500; step++) {
            boolean simulate = step % 101 == 0;
            if (random.nextBoolean()) {
                // Insert from the external pool into the network.
                ItemKey key = randomExternalKey(random, external);
                if (key == null) {
                    continue;
                }
                int available = external.get(key)
                    .intValue();
                int maxStack = key.toStack(1)
                    .getMaxStackSize();
                int amount = 1 + random.nextInt(Math.min(available, Math.max(1, maxStack * 2)));
                ItemStack input = key.toStack(amount);
                if (simulate) {
                    Map<ItemKey, Long> before = view.list();
                    view.insert(input, true);
                    assertEquals(before, view.list());
                    continue;
                }
                ItemStack remainder = view.insert(input, false);
                int left = remainder == null ? 0 : remainder.stackSize;
                assertTrue(left >= 0 && left <= amount);
                int moved = amount - left;
                external.put(key, Integer.valueOf(available - moved));
                assertEquals(Integer.valueOf(available - moved), external.get(key));
                actualMoves++;
            } else {
                Map<ItemKey, Long> network = view.list();
                ItemKey key = randomNetworkKey(random, network);
                if (key == null) {
                    continue;
                }
                long available = network.get(key)
                    .longValue();
                int amount = 1 + random.nextInt(70);
                if (simulate) {
                    view.extract(key, amount, true);
                    assertEquals(network, view.list());
                    continue;
                }
                ItemStack extracted = view.extract(key, amount, false);
                long expected = Math.min(available, (long) amount);
                assertNotNull(extracted);
                assertEquals((int) expected, extracted.stackSize);
                Integer current = external.get(key);
                external.put(key, Integer.valueOf((current == null ? 0 : current.intValue()) + extracted.stackSize));
                actualMoves++;
            }
            Map<ItemKey, Long> totals = combine(external, view.list());
            assertEquals(initialTotals, totals, "items changed at step " + step);
        }

        assertEquals(1500, actualMoves);
        assertEquals(initialTotals, combine(external, view.list()));
        Map<ItemKey, Long> direct = directChestCounts(north, east, southFirst, southSecond);
        assertEquals(direct, view.list());
        assertNull(view.insert(TestItems.stack(item64, 0), false));
    }

    private static ItemKey randomExternalKey(Random random, Map<ItemKey, Integer> external) {
        List<ItemKey> available = new ArrayList<ItemKey>();
        for (Map.Entry<ItemKey, Integer> entry : external.entrySet()) {
            if (entry.getValue()
                .intValue() > 0) {
                available.add(entry.getKey());
            }
        }
        if (available.isEmpty()) {
            return null;
        }
        return available.get(random.nextInt(available.size()));
    }

    private static ItemKey randomNetworkKey(Random random, Map<ItemKey, Long> network) {
        List<ItemKey> available = new ArrayList<ItemKey>();
        for (Map.Entry<ItemKey, Long> entry : network.entrySet()) {
            if (entry.getValue()
                .longValue() > 0L) {
                available.add(entry.getKey());
            }
        }
        if (available.isEmpty()) {
            return null;
        }
        return available.get(random.nextInt(available.size()));
    }

    private static Map<ItemKey, Long> combine(Map<ItemKey, Integer> external, Map<ItemKey, Long> network) {
        Map<ItemKey, Long> totals = new LinkedHashMap<ItemKey, Long>();
        for (Map.Entry<ItemKey, Long> entry : network.entrySet()) {
            if (entry.getValue()
                .longValue() > 0L) {
                totals.put(entry.getKey(), entry.getValue());
            }
        }
        for (Map.Entry<ItemKey, Integer> entry : external.entrySet()) {
            long count = entry.getValue()
                .longValue();
            if (count <= 0L) {
                continue;
            }
            Long current = totals.get(entry.getKey());
            totals.put(entry.getKey(), Long.valueOf((current == null ? 0L : current.longValue()) + count));
        }
        return totals;
    }

    private static Map<ItemKey, Long> directChestCounts(TileEntityChest... chests) {
        Map<ItemKey, Long> totals = new LinkedHashMap<ItemKey, Long>();
        for (TileEntityChest chest : chests) {
            for (int slot = 0; slot < chest.getSizeInventory(); slot++) {
                ItemStack stack = chest.getStackInSlot(slot);
                if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
                    continue;
                }
                if (stack.stackSize > stack.getMaxStackSize()) {
                    throw new AssertionError("stack over limit: " + stack.stackSize);
                }
                ItemKey key = ItemKey.of(stack);
                Long current = totals.get(key);
                totals.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + stack.stackSize));
            }
        }
        return totals;
    }
}
