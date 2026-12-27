package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import com.jaquadro.minecraft.storagedrawers.api.storage.IDrawerGroup;

import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeAliasTile;
import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeCompactingTile;
import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeDeepBarrel;
import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeDigitalChestAccess;
import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeDrawer;
import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeDrawerTile;
import io.github.miguelsilvaporto.sccport.storage.FakeBulkStorages.FakeSharedTile;

class BulkStorageBehaviorTest {

    @Test
    void drawersHoldExactCountsAboveOneStack() {
        Item item = new Item().setMaxStackSize(64);
        FakeDrawerTile tile = new FakeDrawerTile(1, 1000);
        tile.drawer(0)
            .put(stack(item, 1, 0), 10);
        IInventory storage = wrapDrawer(tile);
        List<IInventory> inventories = Collections.<IInventory>singletonList(storage);

        ItemStack input = stack(item, 100, 0);
        ItemStack inputSnapshot = input.copy();
        assertNull(StorageLogic.insert(inventories, input, false));
        assertStackEquals(inputSnapshot, input);
        assertEquals(
            Long.valueOf(110L),
            StorageLogic.list(inventories)
                .get(ItemKey.of(stack(item, 1, 0))));
        assertEquals(
            110,
            tile.drawer(0)
                .getStoredItemCount());

        assertEquals(105L, StorageLogic.extractBulk(inventories, stack(item, 1, 0), 105, false));
        assertEquals(
            5,
            tile.drawer(0)
                .getStoredItemCount());
        assertEquals(
            Long.valueOf(5L),
            StorageLogic.list(inventories)
                .get(ItemKey.of(stack(item, 1, 0))));

        ItemStack simulated = StorageLogic.extract(inventories, stack(item, 1, 0), 5, true);
        assertNotNull(simulated);
        assertEquals(5, simulated.stackSize);
        assertEquals(
            5,
            tile.drawer(0)
                .getStoredItemCount());

        int dirtyBeforeSimulate = tile.markDirtyCalls;
        assertNull(StorageLogic.insert(inventories, stack(item, 900, 0), true));
        assertEquals(
            5,
            tile.drawer(0)
                .getStoredItemCount());
        assertEquals(dirtyBeforeSimulate, tile.markDirtyCalls);
    }

    @Test
    void lockedEmptyDrawerKeepsItsItem() {
        Item itemA = new Item().setMaxStackSize(64);
        Item itemB = new Item().setMaxStackSize(64);
        FakeDrawerTile tile = new FakeDrawerTile(2, 1000);
        FakeDrawer locked = tile.drawer(0);
        locked.put(stack(itemA, 1, 0), 5);
        locked.lockedPopulated = true;
        FakeDrawer lockedEmpty = tile.drawer(1);
        lockedEmpty.lockedEmpty = true;
        IInventory storage = wrapDrawer(tile);
        List<IInventory> inventories = Collections.<IInventory>singletonList(storage);

        ItemStack extracted = StorageLogic.extract(inventories, stack(itemA, 1, 0), 5, false);
        assertNotNull(extracted);
        assertEquals(5, extracted.stackSize);
        assertEquals(0, locked.getStoredItemCount());
        assertNotNull(locked.getStoredItemPrototype(), "locked populated drawer must keep its prototype");
        assertTrue(
            StorageLogic.list(inventories)
                .isEmpty());

        ItemStack wrong = StorageLogic.insert(inventories, stack(itemB, 1, 0), false);
        assertNotNull(wrong);
        assertEquals(1, wrong.stackSize);
        assertNotNull(locked.getStoredItemPrototype());
        ItemStack wrongEmpty = StorageLogic.insert(inventories, stack(itemB, 1, 0), false);
        assertNotNull(wrongEmpty);
        assertEquals(1, wrongEmpty.stackSize);
        assertNull(lockedEmpty.getStoredItemPrototype(), "LOCK_EMPTY rejects inserting into an empty drawer");

        assertNull(StorageLogic.insert(inventories, stack(itemA, 1, 0), false));
        assertEquals(1, locked.getStoredItemCount());
        assertEquals(
            Long.valueOf(1L),
            StorageLogic.list(inventories)
                .get(ItemKey.of(stack(itemA, 1, 0))));
    }

    @Test
    void voidUpgradeIsUsedLastAndNeverDestroysItemsOnPurpose() {
        Item item = new Item().setMaxStackSize(64);
        FakeDrawerTile voidTile = new FakeDrawerTile(1, 64);
        FakeDrawer voidDrawer = voidTile.drawer(0);
        voidDrawer.put(stack(item, 1, 0), 60);
        voidDrawer.voidUpgrade = true;
        IInventory voidStorage = wrapDrawer(voidTile);

        FakeInventory small = new FakeInventory(1, 10);
        List<IInventory> inventories = Arrays.<IInventory>asList(voidStorage, small);

        ItemStack remainder = StorageLogic.insert(inventories, stack(item, 20, 0), false);
        assertNotNull(remainder);
        assertEquals(6, remainder.stackSize);
        assertEquals(10, small.getStackInSlot(0).stackSize);
        assertEquals(64, voidDrawer.getStoredItemCount());

        FakeDrawerTile voidTile2 = new FakeDrawerTile(1, 64);
        voidTile2.drawer(0).voidUpgrade = true;
        IInventory voidStorage2 = wrapDrawer(voidTile2);
        FakeInventory small2 = new FakeInventory(1, 10);
        List<IInventory> inventories2 = Arrays.<IInventory>asList(voidStorage2, small2);
        assertNull(StorageLogic.insert(inventories2, stack(item, 20, 0), false));
        assertEquals(10, small2.getStackInSlot(0).stackSize);
        assertEquals(
            10,
            voidTile2.drawer(0)
                .getStoredItemCount());

        FakeDeepBarrel voidBarrel = new FakeDeepBarrel(1).voidUpgrade(true);
        voidBarrel.setStoredItemType(stack(item, 1, 0), 60);
        IInventory voidDeep = DeepStorageCompat.wrap(voidBarrel);
        FakeInventory small3 = new FakeInventory(1, 10);
        List<IInventory> inventories3 = Arrays.<IInventory>asList(voidDeep, small3);
        ItemStack remainder3 = StorageLogic.insert(inventories3, stack(item, 20, 0), false);
        assertNotNull(remainder3);
        assertEquals(6, remainder3.stackSize);
        assertEquals(10, small3.getStackInSlot(0).stackSize);
        assertEquals(64, voidBarrel.count);
    }

    @Test
    void creativeStoragesAreLeftOut() {
        Item item = new Item().setMaxStackSize(64);
        FakeDrawerTile creativeTile = new FakeDrawerTile(1, 1000);
        creativeTile.drawer(0)
            .put(stack(item, 1, 0), 10);
        creativeTile.drawer(0)
            .setUnlimited(true);
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
        assertNull(DrawerCompat.wrap(creativeTile, seen));

        FakeDrawerTile mixed = new FakeDrawerTile(2, 1000);
        mixed.drawer(0)
            .put(stack(item, 1, 0), 10);
        mixed.drawer(0)
            .setUnlimited(true);
        mixed.drawer(1)
            .put(stack(item, 1, 0), 20);
        IInventory mixedStorage = DrawerCompat.wrap(mixed, seen);
        assertNotNull(mixedStorage);
        List<IInventory> mixedList = Collections.<IInventory>singletonList(mixedStorage);
        assertEquals(
            Long.valueOf(20L),
            StorageLogic.list(mixedList)
                .get(ItemKey.of(stack(item, 1, 0))));
        StorageLogic.insert(mixedList, stack(item, 100, 0), false);
        assertEquals(
            120,
            mixed.drawer(1)
                .getStoredItemCount());
        assertEquals(
            10,
            mixed.drawer(0)
                .getStoredItemCount());

        FakeDeepBarrel barrel = new FakeDeepBarrel(64).creative(true);
        barrel.setStoredItemType(stack(item, 1, 0), 5);
        assertNull(DeepStorageCompat.wrap(barrel));

        FakeDigitalChestAccess access = new FakeDigitalChestAccess(1000).creative(true);
        access.setStoredItem(stack(item, 1, 0), 100);
        IInventory digital = new SingleItemBulkStorage(access);
        List<IInventory> digitalList = Collections.<IInventory>singletonList(digital);
        assertTrue(
            StorageLogic.list(digitalList)
                .isEmpty());
        ItemStack remainder = StorageLogic.insert(digitalList, stack(item, 1, 0), false);
        assertNotNull(remainder);
        assertEquals(1, remainder.stackSize);
        assertEquals(0L, StorageLogic.extractBulk(digitalList, stack(item, 1, 0), 10, false));
    }

    @Test
    void deepStorageAndDigitalChestHoldExactCounts() {
        Item item = new Item().setMaxStackSize(64);
        FakeDeepBarrel barrel = new FakeDeepBarrel(1000);
        IInventory deep = DeepStorageCompat.wrap(barrel);
        assertNotNull(deep);
        List<IInventory> deepList = Collections.<IInventory>singletonList(deep);

        assertNull(StorageLogic.insert(deepList, stack(item, 100, 0), false));
        assertEquals(
            Long.valueOf(100L),
            StorageLogic.list(deepList)
                .get(ItemKey.of(stack(item, 1, 0))));
        assertEquals(100, barrel.count);

        int dirtyBeforeSimulate = barrel.markDirtyCalls;
        ItemStack simulated = StorageLogic.extract(deepList, stack(item, 1, 0), 40, true);
        assertNotNull(simulated);
        assertEquals(40, simulated.stackSize);
        assertEquals(100, barrel.count);
        assertEquals(dirtyBeforeSimulate, barrel.markDirtyCalls);

        assertEquals(40L, StorageLogic.extractBulk(deepList, stack(item, 1, 0), 40, false));
        assertEquals(60, barrel.count);
        assertEquals(
            Long.valueOf(60L),
            StorageLogic.list(deepList)
                .get(ItemKey.of(stack(item, 1, 0))));

        FakeDigitalChestAccess access = new FakeDigitalChestAccess(100_000L);
        IInventory digital = new SingleItemBulkStorage(access);
        List<IInventory> digitalList = Collections.<IInventory>singletonList(digital);
        assertNull(StorageLogic.insert(digitalList, stack(item, 100, 0), false));
        assertEquals(
            Long.valueOf(100L),
            StorageLogic.list(digitalList)
                .get(ItemKey.of(stack(item, 1, 0))));
        assertEquals(100L, access.getCount());

        assertEquals(70L, StorageLogic.extractBulk(digitalList, stack(item, 1, 0), 70, false));
        assertEquals(30L, access.getCount());
        assertEquals(30, StorageLogic.extract(digitalList, stack(item, 1, 0), 100, false).stackSize);

        FakeDeepBarrel hugeBarrel = new FakeDeepBarrel(31_250_000);
        IInventory huge = DeepStorageCompat.wrap(hugeBarrel);
        List<IInventory> hugeList = Collections.<IInventory>singletonList(huge);
        assertEquals(1_500_000_000L, StorageLogic.insertBulk(hugeList, stack(item, 1, 0), 1_500_000_000L, false));
        assertEquals(
            Long.valueOf(1_500_000_000L),
            StorageLogic.list(hugeList)
                .get(ItemKey.of(stack(item, 1, 0))));
        assertEquals(
            Long.valueOf(1_500_000_000L),
            Long.valueOf(
                StorageLogic.summarize(hugeList)
                    .getItemCount()));
        assertEquals(1_000_000_000L, StorageLogic.extractBulk(hugeList, stack(item, 1, 0), 1_000_000_000L, false));
        assertEquals(
            Long.valueOf(500_000_000L),
            StorageLogic.list(hugeList)
                .get(ItemKey.of(stack(item, 1, 0))));
        assertEquals(1_500_000_000L, StorageLogic.insertBulk(hugeList, stack(item, 1, 0), 1_500_000_000L, true));
        assertEquals(
            Long.valueOf(500_000_000L),
            StorageLogic.list(hugeList)
                .get(ItemKey.of(stack(item, 1, 0))));

        FakeDeepBarrel firstBig = new FakeDeepBarrel(31_250_000);
        FakeDeepBarrel secondBig = new FakeDeepBarrel(31_250_000);
        IInventory firstBigStorage = DeepStorageCompat.wrap(firstBig);
        IInventory secondBigStorage = DeepStorageCompat.wrap(secondBig);
        List<IInventory> twoBarrels = Arrays.<IInventory>asList(firstBigStorage, secondBigStorage);
        assertEquals(1_500_000_000L, StorageLogic.insertBulk(twoBarrels, stack(item, 1, 0), 1_500_000_000L, false));
        assertEquals(1_500_000_000L, StorageLogic.insertBulk(twoBarrels, stack(item, 1, 0), 1_500_000_000L, false));
        assertEquals(
            Long.valueOf(3_000_000_000L),
            StorageLogic.list(twoBarrels)
                .get(ItemKey.of(stack(item, 1, 0))));
        assertEquals(
            3_000_000_000L,
            StorageLogic.summarize(twoBarrels)
                .getItemCount());
        assertEquals(2_500_000_000L, StorageLogic.extractBulk(twoBarrels, stack(item, 1, 0), 2_500_000_000L, false));
        assertEquals(
            Long.valueOf(500_000_000L),
            StorageLogic.list(twoBarrels)
                .get(ItemKey.of(stack(item, 1, 0))));

        ItemStack single = stack(item, 1, 0);
        FakeDigitalChestAccess longAccess = new FakeDigitalChestAccess(5_000_000_000L);
        IInventory longStorage = new SingleItemBulkStorage(longAccess);
        List<IInventory> longList = Collections.<IInventory>singletonList(longStorage);
        assertEquals(3_000_000_000L, StorageLogic.insertBulk(longList, single, 3_000_000_000L, false));
        assertEquals(
            Long.valueOf(3_000_000_000L),
            StorageLogic.list(longList)
                .get(ItemKey.of(single)));
        assertEquals(
            Long.valueOf(3_000_000_000L),
            Long.valueOf(
                StorageLogic.summarize(longList)
                    .getItemCount()));
        assertEquals(2_500_000_000L, StorageLogic.extractBulk(longList, single, 2_500_000_000L, false));
        assertEquals(
            Long.valueOf(500_000_000L),
            StorageLogic.list(longList)
                .get(ItemKey.of(single)));
    }

    @Test
    void sharedStoragesCountOnceEmptyFullAndWhenPassedTwice() {
        Item item = new Item().setMaxStackSize(64);
        FakeInventory shared = new FakeInventory(3);
        FakeSharedTile tileA = new FakeSharedTile(shared);
        FakeSharedTile tileB = new FakeSharedTile(shared);
        List<IInventory> list = Arrays.<IInventory>asList(tileA, tileB);

        assertTrue(
            StorageLogic.list(list)
                .isEmpty());
        StorageSummary emptySummary = StorageLogic.summarize(list);
        assertEquals(1, emptySummary.getInventoryCount());
        assertEquals(3L, emptySummary.getSlotsTotal());
        assertNull(StorageLogic.insert(list, stack(item, 5, 0), false));
        assertEquals(5, shared.getStackInSlot(0).stackSize);
        assertEquals(
            Long.valueOf(5L),
            StorageLogic.list(list)
                .get(ItemKey.of(stack(item, 1, 0))));

        shared.put(0, stack(item, 10, 0));
        assertEquals(
            Long.valueOf(10L),
            StorageLogic.list(list)
                .get(ItemKey.of(stack(item, 1, 0))));
        assertNull(StorageLogic.insert(list, stack(item, 20, 0), false));
        assertEquals(30, shared.getStackInSlot(0).stackSize);
        assertEquals(10L, StorageLogic.extractBulk(list, stack(item, 1, 0), 10, false));
        assertEquals(20, shared.getStackInSlot(0).stackSize);

        // Safety net: two plain inventories returning the same ItemStack object are one storage.
        FakeInventory aliased = new FakeInventory(2);
        aliased.put(0, stack(item, 12, 0));
        FakeAliasTile aliasA = new FakeAliasTile(aliased);
        FakeAliasTile aliasB = new FakeAliasTile(aliased);
        List<IInventory> aliases = Arrays.<IInventory>asList(aliasA, aliasB);
        assertEquals(
            Long.valueOf(12L),
            StorageLogic.list(aliases)
                .get(ItemKey.of(stack(item, 1, 0))));
        assertNull(StorageLogic.insert(aliases, stack(item, 8, 0), false));
        assertEquals(20, aliased.getStackInSlot(0).stackSize);
        assertEquals(5L, StorageLogic.extractBulk(aliases, stack(item, 1, 0), 5, false));
        assertEquals(15, aliased.getStackInSlot(0).stackSize);
    }

    @Test
    void compactingDrawerNeverListsOrGivesMoreThanItHas() {
        Item item = new Item().setMaxStackSize(64);
        FakeCompactingTile tile = new FakeCompactingTile(item);
        IInventory storage = wrapDrawer(tile);
        List<IInventory> inventories = Collections.<IInventory>singletonList(storage);
        ItemStack block = stack(item, 1, 0);
        ItemStack ingot = stack(item, 1, 1);
        ItemStack nugget = stack(item, 1, 2);

        tile.setBaseUnits(190L); // 2 blocks + 3 ingots + 1 nugget
        Map<ItemKey, Long> totals = StorageLogic.list(inventories);
        assertEquals(Long.valueOf(2L), totals.get(ItemKey.of(block)));
        assertEquals(Long.valueOf(3L), totals.get(ItemKey.of(ingot)));
        assertEquals(Long.valueOf(1L), totals.get(ItemKey.of(nugget)));
        assertEquals(190L, baseValue(totals, item));

        assertNull(StorageLogic.insert(inventories, stack(item, 9, 1), false));
        assertEquals(271L, tile.pooled[0]);
        assertEquals(
            Long.valueOf(3L),
            StorageLogic.list(inventories)
                .get(ItemKey.of(block)));
        assertEquals(
            Long.valueOf(3L),
            StorageLogic.list(inventories)
                .get(ItemKey.of(ingot)));
        assertEquals(
            Long.valueOf(1L),
            StorageLogic.list(inventories)
                .get(ItemKey.of(nugget)));

        ItemStack extracted = StorageLogic.extract(inventories, ingot, 9, false);
        assertNotNull(extracted);
        assertEquals(9, extracted.stackSize);
        assertEquals(190L, tile.pooled[0]);
        assertEquals(
            Long.valueOf(2L),
            StorageLogic.list(inventories)
                .get(ItemKey.of(block)));

        // One stored block: list one block, not a block plus nine ingots plus nuggets.
        tile.setBaseUnits(81L);
        Map<ItemKey, Long> oneBlock = StorageLogic.list(inventories);
        assertEquals(1, oneBlock.size());
        assertEquals(Long.valueOf(1L), oneBlock.get(ItemKey.of(block)));

        // Taking nine ingots must remove the block.
        ItemStack nineIngots = StorageLogic.extract(inventories, ingot, 9, false);
        assertNotNull(nineIngots);
        assertEquals(9, nineIngots.stackSize);
        assertEquals(0L, tile.pooled[0]);
        assertTrue(
            StorageLogic.list(inventories)
                .isEmpty());

        tile.setBaseUnits(82L); // 1 block + 1 nugget
        Map<ItemKey, Long> mixed = StorageLogic.list(inventories);
        assertEquals(Long.valueOf(1L), mixed.get(ItemKey.of(block)));
        assertNull(mixed.get(ItemKey.of(ingot)));
        assertEquals(Long.valueOf(1L), mixed.get(ItemKey.of(nugget)));
        assertEquals(82L, baseValue(mixed, item));

        long before = tile.pooled[0];
        StorageLogic.insert(inventories, stack(item, 9, 1), true);
        assertEquals(before, tile.pooled[0]);
    }

    @Test
    void conservesItemsOver1500RandomOperationsOnMixOfAllKinds() {
        Item generic = new Item().setMaxStackSize(64);
        Item compact = new Item().setMaxStackSize(64);
        List<ItemStack> prototypes = new ArrayList<ItemStack>();
        prototypes.add(stack(generic, 1, 0));
        prototypes.add(stack(generic, 1, 1));
        prototypes.add(stack(compact, 1, 0));
        prototypes.add(stack(compact, 1, 1));
        prototypes.add(stack(compact, 1, 2));

        FakeInventory chest = new FakeInventory(6, 64);
        FakeDrawerTile drawerTile = new FakeDrawerTile(3, 1000);
        IInventory drawers = wrapDrawer(drawerTile);
        FakeDeepBarrel barrel = new FakeDeepBarrel(1000);
        IInventory deep = DeepStorageCompat.wrap(barrel);
        FakeDigitalChestAccess access = new FakeDigitalChestAccess(100_000L);
        IInventory digital = new SingleItemBulkStorage(access);
        FakeCompactingTile compacting = new FakeCompactingTile(compact);
        IInventory compactStorage = wrapDrawer(compacting);
        FakeInventory sharedBacking = new FakeInventory(2, 64);
        FakeSharedTile sharedA = new FakeSharedTile(sharedBacking);
        FakeSharedTile sharedB = new FakeSharedTile(sharedBacking);

        List<IInventory> inventories = Arrays
            .<IInventory>asList(chest, drawers, deep, digital, compactStorage, sharedA, sharedB);
        List<IInventory> physicalInventories = Arrays
            .<IInventory>asList(chest, drawers, deep, digital, compactStorage, sharedBacking);

        Map<ItemKey, Long> physical = physicalCounts(physicalInventories);
        assertEquals(physical, StorageLogic.list(inventories));

        Random random = new Random(0x5CC0FFEEL);
        for (int step = 0; step < 1500; step++) {
            Map<ItemKey, Long> before = physicalCounts(physicalInventories);
            long valueBefore = baseValue(before, compact);
            boolean simulate = random.nextInt(4) == 0;

            if (random.nextBoolean()) {
                ItemStack prototype = prototypes.get(random.nextInt(prototypes.size()));
                ItemStack input = prototype.copy();
                input.stackSize = 1 + random.nextInt(90);
                ItemStack inputSnapshot = input.copy();
                long inputCount = input.stackSize;
                long unitValue = baseValueOf(prototype, compact);

                ItemStack remainder = StorageLogic.insert(inventories, input, simulate);
                assertStackEquals(inputSnapshot, input);
                long remainderCount = remainder == null ? 0L : remainder.stackSize;
                assertTrue(remainderCount >= 0L && remainderCount <= inputCount);
                if (remainder != null) {
                    assertTrue(
                        ItemKey.of(prototype)
                            .matches(remainder));
                }

                Map<ItemKey, Long> after = physicalCounts(physicalInventories);
                if (simulate) {
                    assertEquals(before, after, "simulated insert changed storage at step " + step);
                } else {
                    long accepted = inputCount - remainderCount;
                    long valueAfter = baseValue(after, compact);
                    assertEquals(
                        valueBefore + accepted * unitValue,
                        valueAfter,
                        "insert did not conserve value at step " + step);
                }
            } else {
                ItemStack prototype = prototypes.get(random.nextInt(prototypes.size()));
                ItemStack request = prototype.copy();
                request.stackSize = 1;
                int amount = 1 + random.nextInt(100);
                ItemStack requestSnapshot = request.copy();
                long unitValue = baseValueOf(prototype, compact);

                ItemStack result = StorageLogic.extract(inventories, request, amount, simulate);
                assertStackEquals(requestSnapshot, request);
                long extracted = result == null ? 0L : result.stackSize;
                assertTrue(extracted >= 0L && extracted <= Math.min(amount, prototype.getMaxStackSize()));
                if (result != null) {
                    assertTrue(
                        ItemKey.of(prototype)
                            .matches(result));
                }

                Map<ItemKey, Long> after = physicalCounts(physicalInventories);
                if (simulate) {
                    assertEquals(before, after, "simulated extract changed storage at step " + step);
                } else {
                    long valueAfter = baseValue(after, compact);
                    assertEquals(
                        valueBefore - extracted * unitValue,
                        valueAfter,
                        "extract did not conserve value at step " + step);
                }
            }

            Map<ItemKey, Long> current = physicalCounts(physicalInventories);
            assertEquals(current, StorageLogic.list(inventories), "list mismatch at step " + step);
            StorageSummary summary = StorageLogic.summarize(inventories);
            long totalDisplayed = 0L;
            for (Long value : current.values()) {
                totalDisplayed += value.longValue();
            }
            assertEquals(totalDisplayed, summary.getItemCount(), "summary item count mismatch at step " + step);
        }
    }

    @Test
    void nonExtractableSlotsAreHiddenFromListingAndCounting() {
        Item item = new Item().setMaxStackSize(64);
        FakeSidedInventory sided = new FakeSidedInventory(2);
        sided.put(0, stack(item, 4, 0));
        sided.put(1, stack(item, 6, 0));
        sided.denyExtract(0, 0);
        InventoryBulkStorage bulk = new InventoryBulkStorage(sided, 0);
        assertEquals(2, bulk.getSlotCount());
        assertNull(bulk.getPrototype(0));
        assertEquals(0L, bulk.getCount(0));
        assertTrue(bulk.isOccupied(0), "the raw slot stays occupied so writes cannot overwrite its hidden item");
        assertEquals(6L, bulk.getCount(1));
        assertEquals(
            Long.valueOf(6L),
            StorageLogic.list(Collections.<IInventory>singletonList(bulk))
                .get(ItemKey.of(stack(item, 1, 0))));

        bulk.countOnce(new java.util.HashSet<Object>());
        assertTrue(bulk.isSlotHidden(0));
        assertFalse(bulk.isSlotHidden(1));
        assertEquals(6L, bulk.extract(1, stack(item, 1, 0), 6L, false));
        assertEquals(0L, bulk.extract(0, stack(item, 1, 0), 4L, false));
        assertEquals(4, sided.getStackInSlot(0).stackSize);
    }

    private static IInventory wrapDrawer(IDrawerGroup tile) {
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
        DrawerBulkStorage storage = DrawerBulkStorage.create(tile, seen);
        assertNotNull(storage);
        return storage;
    }

    private static Map<ItemKey, Long> physicalCounts(List<IInventory> inventories) {
        Map<ItemKey, Long> totals = new LinkedHashMap<ItemKey, Long>();
        for (IInventory inventory : inventories) {
            int size = inventory.getSizeInventory();
            for (int slot = 0; slot < size; slot++) {
                ItemStack stack = inventory.getStackInSlot(slot);
                if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
                    continue;
                }
                ItemKey key = ItemKey.of(stack);
                Long current = totals.get(key);
                totals.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + stack.stackSize));
            }
        }
        return totals;
    }

    private static long baseValue(Map<ItemKey, Long> totals, Item compact) {
        long value = 0L;
        for (Map.Entry<ItemKey, Long> entry : totals.entrySet()) {
            value += baseValueOf(entry.getKey(), compact) * entry.getValue()
                .longValue();
        }
        return value;
    }

    private static long baseValueOf(ItemStack stack, Item compact) {
        return baseValueOf(ItemKey.of(stack), compact);
    }

    private static long baseValueOf(ItemKey key, Item compact) {
        if (key == null || key.getItem() != compact) {
            return 1L;
        }
        if (key.getDamage() == 0) {
            return 81L;
        }
        if (key.getDamage() == 1) {
            return 9L;
        }
        return 1L;
    }

    private static ItemStack stack(Item item, int count, int damage) {
        return new ItemStack(item, count, damage);
    }

    private static void assertStackEquals(ItemStack expected, ItemStack actual) {
        assertEquals(expected.getItem(), actual.getItem());
        assertEquals(expected.getItemDamage(), actual.getItemDamage());
        assertEquals(expected.stackSize, actual.stackSize);
        assertEquals(expected.stackTagCompound, actual.stackTagCompound);
    }
}
