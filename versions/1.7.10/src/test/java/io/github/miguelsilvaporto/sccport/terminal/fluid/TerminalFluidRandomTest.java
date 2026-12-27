package io.github.miguelsilvaporto.sccport.terminal.fluid;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Deterministic random clicks over a fixed seed: buckets, containers and fluid are conserved. */
class TerminalFluidRandomTest {

    @Test
    void twoThousandRandomStepsConserveBucketsItemsAndFluid() {
        Random random = new Random(0x5EEDF1L);
        FluidFixture f = new FluidFixture();
        f.fluids.put(f.waterKey, 50000L);
        f.fluids.put(f.lavaKey, 20000L);
        f.fluids.put(f.modKey, 30000L);
        f.fluids.put(f.nbtKey, 10000L);

        f.storage.put(0, f.emptyBucket(16));
        f.storage.put(1, f.emptyBucket(8));
        f.storage.put(2, f.waterBucket(5));
        f.storage.put(3, f.lavaBucket(4));
        f.storage.put(4, f.emptyCell(10));
        f.storage.put(5, f.modCell(3));
        f.storage.put(6, f.emptyTank(4));
        f.storage.put(7, f.tankWith(f.waterKey, 700, 2));
        f.storage.put(8, f.tankWith(f.nbtKey, 400, 1));
        f.storage.put(9, f.other(32));
        f.player.put(0, f.emptyBucket(4));
        f.player.put(1, f.waterBucket(2));
        f.player.put(2, f.emptyCell(3));
        f.player.put(3, f.tankWith(f.nbtKey, 300, 1));
        f.player.put(4, f.other(12));

        TerminalFluidKey[] keys = { f.waterKey, f.lavaKey, f.modKey, f.nbtKey, f.noBucketKey };
        List<IInventory> storage = f.storages();
        ItemStack cursor = null;
        List<ItemStack> ring = new ArrayList<ItemStack>();
        ring.add(f.emptyBucket(1));
        ring.add(f.waterBucket(1));
        ring.add(f.lavaBucket(1));
        ring.add(f.emptyCell(1));
        ring.add(f.modCell(1));
        ring.add(f.emptyTank(1));
        ring.add(f.tankWith(f.waterKey, 300, 1));
        ring.add(f.tankWith(f.nbtKey, 200, 1));

        Map<ItemKey, Long> initialItems = FluidFixture.itemTotals(storage, f.player, cursor);
        long initialItemCount = FluidFixture.totalItems(initialItems);
        Map<TerminalFluidKey, Long> initialFluid = new LinkedHashMap<TerminalFluidKey, Long>();
        for (TerminalFluidKey key : keys) {
            initialFluid.put(
                key,
                Long.valueOf(FluidFixture.totalFluid(f.fluids, f.containers, key, storage, f.player, cursor)));
        }

        for (int step = 0; step < 2000; step++) {
            if (step > 0 && step % 100 == 0) {
                int mode = random.nextInt(4);
                if (mode == 0) {
                    f.fluids.capacity = null;
                } else {
                    long base = 0L;
                    if (mode == 1) {
                        base = 0L;
                    } else if (mode == 2) {
                        base = 1000L;
                    } else {
                        base = 50000L;
                    }
                    f.fluids.capacity = Long.valueOf(base + random.nextInt(5000));
                }
            }
            int action = random.nextInt(100);
            if (action < 12) {
                // Move the cursor stack to/from the player inventory, as a player would.
                if (cursor == null) {
                    int slot = random.nextInt(f.player.getSizeInventory());
                    ItemStack stack = f.player.getStackInSlot(slot);
                    if (stack != null && stack.stackSize > 0) {
                        cursor = stack;
                        f.player.setInventorySlotContents(slot, null);
                    }
                } else {
                    int slot = random.nextInt(f.player.getSizeInventory());
                    if (f.player.getStackInSlot(slot) == null && f.player.isItemValidForSlot(slot, cursor)) {
                        f.player.setInventorySlotContents(slot, cursor);
                        cursor = null;
                    }
                }
            } else if (action < 58) {
                TerminalFluidKey key = keys[random.nextInt(keys.length)];
                int button = random.nextInt(2);
                boolean shift = random.nextInt(100) < 30;
                boolean ctrl = random.nextInt(100) < 10;
                TerminalFluidClicks.Result result = TerminalFluidClicks
                    .applyRow(f.store(), f.player, cursor, f.fluids, key, button, shift, ctrl, f.containers);
                assertNotNull(result);
                cursor = result.getCursor();
            } else if (cursor != null) {
                TerminalFluidKey expected = random.nextBoolean() ? null : keys[random.nextInt(keys.length)];
                int button = random.nextInt(2);
                boolean shift = random.nextInt(100) < 25;
                boolean ctrl = random.nextInt(100) < 15;
                TerminalFluidClicks.Result result = TerminalFluidClicks
                    .applyCarried(f.store(), f.player, cursor, f.fluids, expected, button, shift, ctrl, f.containers);
                assertNotNull(result);
                cursor = result.getCursor();
            }
            if (random.nextInt(100) < 8 && cursor == null) {
                // Occasionally put a fresh bucket/cell/tank from storage on the cursor.
                int slot = random.nextInt(f.storage.getSizeInventory());
                ItemStack stack = f.storage.getStackInSlot(slot);
                if (stack != null && stack.stackSize > 0) {
                    cursor = stack.copy();
                    cursor.stackSize = 1;
                    if (stack.stackSize <= 1) {
                        f.storage.setInventorySlotContents(slot, null);
                    } else {
                        ItemStack rest = stack.copy();
                        rest.stackSize = stack.stackSize - 1;
                        f.storage.setInventorySlotContents(slot, rest);
                    }
                }
            }

            FluidFixture.assertNoInvalidStacks(storage, f.player, cursor);
            long nowItems = FluidFixture.totalItems(FluidFixture.itemTotals(storage, f.player, cursor));
            assertEquals(initialItemCount, nowItems, "item count changed at step " + step);
            for (TerminalFluidKey key : keys) {
                long nowFluid = FluidFixture.totalFluid(f.fluids, f.containers, key, storage, f.player, cursor);
                assertEquals(
                    initialFluid.get(key)
                        .longValue(),
                    nowFluid,
                    "fluid changed for " + key + " at step " + step);
            }
            assertTrue(f.fluids.total(f.waterKey) >= 0L);
        }
    }
}
