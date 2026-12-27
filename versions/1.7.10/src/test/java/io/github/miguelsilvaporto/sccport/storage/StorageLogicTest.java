package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryLargeChest;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

class StorageLogicTest {

    @Test
    void listsDistinctItemsAndSummarizesNetwork() {
        Item itemA = stackableItem();
        Item itemB = stackableItem();
        FakeInventory first = new FakeInventory(3);
        first.put(0, stack(itemA, 10));
        first.put(1, stack(itemB, 7));
        FakeInventory second = new FakeInventory(2);
        second.put(0, stack(itemA, 5));

        List<IInventory> inventories = inventories(first, second);
        Map<ItemKey, Long> totals = StorageLogic.list(inventories);

        assertEquals(2, totals.size());
        assertEquals(Long.valueOf(15L), totals.get(ItemKey.of(stack(itemA, 1))));
        assertEquals(Long.valueOf(7L), totals.get(ItemKey.of(stack(itemB, 1))));

        StorageSummary summary = StorageLogic.summarize(inventories);
        assertEquals(2, summary.getInventoryCount());
        assertEquals(3L, summary.getSlotsUsed());
        assertEquals(5L, summary.getSlotsTotal());
        assertEquals(22L, summary.getItemCount());
    }

    @Test
    void keepsNbtAndDamageApart() {
        Item item = stackableItem();
        ItemStack plain = stack(item, 5, 0);
        ItemStack damaged = stack(item, 7, 3);
        ItemStack tagged = withTag(stack(item, 11, 0), "foo", "bar");
        ItemStack taggedOther = withTag(stack(item, 13, 0), "foo", "baz");
        ItemStack damagedTagged = withTag(stack(item, 17, 3), "foo", "bar");

        FakeInventory inventory = new FakeInventory(10);
        inventory.put(0, plain);
        inventory.put(1, damaged);
        inventory.put(2, tagged);
        inventory.put(3, taggedOther);
        inventory.put(4, damagedTagged);

        Map<ItemKey, Long> totals = StorageLogic.list(inventories(inventory));
        assertEquals(5, totals.size());
        assertEquals(Long.valueOf(5L), totals.get(ItemKey.of(plain)));
        assertEquals(Long.valueOf(7L), totals.get(ItemKey.of(damaged)));
        assertEquals(Long.valueOf(11L), totals.get(ItemKey.of(tagged)));
        assertEquals(Long.valueOf(13L), totals.get(ItemKey.of(taggedOther)));
        assertEquals(Long.valueOf(17L), totals.get(ItemKey.of(damagedTagged)));

        ItemStack multiA = stack(item, 1, 0);
        NBTTagCompound tagA = new NBTTagCompound();
        tagA.setString("a", "1");
        tagA.setInteger("b", 2);
        multiA.stackTagCompound = tagA;
        ItemStack multiB = stack(item, 1, 0);
        NBTTagCompound tagB = new NBTTagCompound();
        tagB.setInteger("b", 2);
        tagB.setString("a", "1");
        multiB.stackTagCompound = tagB;
        assertEquals(ItemKey.of(multiA), ItemKey.of(multiB));
        assertEquals(
            ItemKey.of(multiA)
                .hashCode(),
            ItemKey.of(multiB)
                .hashCode());

        ItemStack input = new ItemStack(item, 10, 0);
        NBTTagCompound inputTag = new NBTTagCompound();
        inputTag.setString("foo", "bar");
        input.stackTagCompound = inputTag;
        assertNull(StorageLogic.insert(inventories(inventory), input, false));
        assertStackEquals(withTag(stack(item, 21, 0), "foo", "bar"), inventory.getStackInSlot(2));
        assertNull(inventory.getStackInSlot(5));
        assertStackEquals(plain, inventory.getStackInSlot(0));
        assertStackEquals(damaged, inventory.getStackInSlot(1));
        assertStackEquals(taggedOther, inventory.getStackInSlot(3));
        assertStackEquals(damagedTagged, inventory.getStackInSlot(4));

        ItemStack prototype = withTag(stack(item, 1, 3), "foo", "bar");
        ItemStack extracted = StorageLogic.extract(inventories(inventory), prototype, 100, false);
        assertNotNull(extracted);
        assertEquals(17, extracted.stackSize);
        assertEquals(3, extracted.getItemDamage());
        assertEquals(ItemKey.of(damagedTagged), ItemKey.of(extracted));
        assertNull(inventory.getStackInSlot(4));
        assertStackEquals(plain, inventory.getStackInSlot(0));
        assertStackEquals(damaged, inventory.getStackInSlot(1));
        assertStackEquals(taggedOther, inventory.getStackInSlot(3));

        ItemStack rebuilt = ItemKey.of(damagedTagged)
            .toStack(3);
        assertStackEquals(withTag(stack(item, 3, 3), "foo", "bar"), rebuilt);
    }

    @Test
    void simulateChangesNothing() {
        Item item = stackableItem();
        FakeInventory inventory = new FakeInventory(1, 64);
        inventory.put(0, stack(item, 60));
        ItemStack[] before = inventory.snapshot();
        int dirtyBefore = inventory.markDirtyCalls;

        ItemStack insertInput = stack(item, 10);
        ItemStack insertSnapshot = insertInput.copy();
        ItemStack simulatedRemainder = StorageLogic.insert(inventories(inventory), insertInput, true);

        assertNotNull(simulatedRemainder);
        assertEquals(6, simulatedRemainder.stackSize);
        assertStackEquals(insertSnapshot, insertInput);
        assertInventoryEquals(before, inventory);
        assertEquals(dirtyBefore, inventory.markDirtyCalls);

        ItemStack actualRemainder = StorageLogic.insert(inventories(inventory), insertInput, false);
        assertStackEquals(simulatedRemainder, actualRemainder);
        assertStackEquals(stack(item, 64), inventory.getStackInSlot(0));
        assertEquals(dirtyBefore + 1, inventory.markDirtyCalls);

        ItemStack[] filled = inventory.snapshot();
        int dirtyAfterInsert = inventory.markDirtyCalls;
        ItemStack prototype = stack(item, 1);
        ItemStack prototypeSnapshot = prototype.copy();
        ItemStack simulatedExtract = StorageLogic.extract(inventories(inventory), prototype, 20, true);

        assertNotNull(simulatedExtract);
        assertEquals(20, simulatedExtract.stackSize);
        assertStackEquals(prototypeSnapshot, prototype);
        assertInventoryEquals(filled, inventory);
        assertEquals(dirtyAfterInsert, inventory.markDirtyCalls);

        ItemStack actualExtract = StorageLogic.extract(inventories(inventory), prototype, 20, false);
        assertStackEquals(simulatedExtract, actualExtract);
        assertStackEquals(stack(item, 44), inventory.getStackInSlot(0));
        assertEquals(dirtyAfterInsert + 1, inventory.markDirtyCalls);
    }

    @Test
    void insertFillsMatchingStacksBeforeEmptySlotsAndRespectsLimits() {
        Item item = stackableItem();
        Item other = stackableItem();
        FakeInventory first = new FakeInventory(3, 64);
        first.put(1, stack(item, 50));
        first.put(2, stack(other, 3));
        FakeInventory second = new FakeInventory(1, 20);
        second.put(0, stack(item, 10));

        ItemStack remainder = StorageLogic.insert(inventories(first, second), stack(item, 30), false);

        assertNull(remainder);
        assertStackEquals(stack(item, 64), first.getStackInSlot(1));
        assertStackEquals(stack(item, 20), second.getStackInSlot(0));
        assertStackEquals(stack(item, 6), first.getStackInSlot(0));
        assertStackEquals(stack(other, 3), first.getStackInSlot(2));
        assertEquals(1, first.markDirtyCalls);
        assertEquals(1, second.markDirtyCalls);
    }

    @Test
    void insertReturnsRemainderWhenFull() {
        Item item = stackableItem();
        FakeInventory inventory = new FakeInventory(2, 64);
        inventory.put(0, stack(item, 60));
        inventory.put(1, stack(item, 64));
        ItemStack input = stack(item, 10);

        ItemStack remainder = StorageLogic.insert(inventories(inventory), input, false);

        assertNotNull(remainder);
        assertEquals(6, remainder.stackSize);
        assertNotSame(input, remainder);
        assertStackEquals(stack(item, 64), inventory.getStackInSlot(0));
        assertStackEquals(stack(item, 64), inventory.getStackInSlot(1));
        assertStackEquals(stack(item, 10), input);

        FakeInventory limited = new FakeInventory(2, 10);
        ItemStack limitedRemainder = StorageLogic.insert(inventories(limited), stack(item, 25), false);
        assertNotNull(limitedRemainder);
        assertEquals(5, limitedRemainder.stackSize);
        assertStackEquals(stack(item, 10), limited.getStackInSlot(0));
        assertStackEquals(stack(item, 10), limited.getStackInSlot(1));

        FakeInventory occupied = new FakeInventory(1, 64);
        occupied.put(0, stack(stackableItem(), 5));
        ItemStack occupiedRemainder = StorageLogic.insert(inventories(occupied), stack(item, 7), false);
        assertNotNull(occupiedRemainder);
        assertEquals(7, occupiedRemainder.stackSize);
        assertEquals(0, occupied.markDirtyCalls);
    }

    @Test
    void insertRespectsItemMaxStackSizeOfOneAndExtractIsCappedToOneStack() {
        Item single = singleItem();
        FakeInventory inventory = new FakeInventory(5, 64);
        ItemStack input = stack(single, 6);

        ItemStack remainder = StorageLogic.insert(inventories(inventory), input, false);

        assertNotNull(remainder);
        assertEquals(1, remainder.stackSize);
        assertStackEquals(stack(single, 6), input);
        for (int slot = 0; slot < 5; slot++) {
            assertStackEquals(stack(single, 1), inventory.getStackInSlot(slot));
        }

        ItemStack extraRemainder = StorageLogic.insert(inventories(inventory), stack(single, 1), false);
        assertNotNull(extraRemainder);
        assertEquals(1, extraRemainder.stackSize);

        ItemStack extracted = StorageLogic.extract(inventories(inventory), stack(single, 1), 10, false);
        assertNotNull(extracted);
        assertEquals(1, extracted.stackSize);
        assertEquals(1, countEmptySlots(inventory));

        ItemStack extractedAgain = StorageLogic.extract(inventories(inventory), stack(single, 1), 10, false);
        assertNotNull(extractedAgain);
        assertEquals(1, extractedAgain.stackSize);
        assertEquals(2, countEmptySlots(inventory));

        assertNull(StorageLogic.extract(inventories(inventory), stack(single, 1), 0, false));
    }

    @Test
    void insertSkipsSlotsThatRefuseTheItem() {
        Item item = stackableItem();
        FakeInventory inventory = new FakeInventory(4, 64);
        inventory.refuse(0)
            .refuse(2);
        inventory.put(0, stack(item, 10));

        ItemStack remainder = StorageLogic.insert(inventories(inventory), stack(item, 70), false);

        assertNull(remainder);
        assertStackEquals(stack(item, 10), inventory.getStackInSlot(0));
        assertStackEquals(stack(item, 64), inventory.getStackInSlot(1));
        assertNull(inventory.getStackInSlot(2));
        assertStackEquals(stack(item, 6), inventory.getStackInSlot(3));

        ItemStack remainder2 = StorageLogic.insert(inventories(inventory), stack(item, 60), false);
        assertNotNull(remainder2);
        assertEquals(2, remainder2.stackSize);
        assertStackEquals(stack(item, 64), inventory.getStackInSlot(3));

        FakeInventory refused = new FakeInventory(3, 64);
        refused.refuse(0)
            .refuse(1)
            .refuse(2);
        ItemStack refusedRemainder = StorageLogic.insert(inventories(refused), stack(item, 9), false);
        assertNotNull(refusedRemainder);
        assertEquals(9, refusedRemainder.stackSize);
        assertEquals(0, refused.markDirtyCalls);
    }

    @Test
    void doesNotModifyInputStacksAndReturnsCopies() {
        Item item = stackableItem();
        FakeInventory inventory = new FakeInventory(2, 64);
        ItemStack matching = withTag(stack(item, 10, 1), "name", "same");
        inventory.put(0, matching);
        ItemStack input = withTag(stack(item, 130, 1), "name", "same");
        ItemStack inputSnapshot = input.copy();

        ItemStack remainder = StorageLogic.insert(inventories(inventory), input, false);

        assertStackEquals(inputSnapshot, input);
        assertNotNull(remainder);
        assertNotSame(input, remainder);
        assertNotSame(input.getTagCompound(), remainder.getTagCompound());
        assertEquals(12, remainder.stackSize);
        assertStackEquals(withTag(stack(item, 64, 1), "name", "same"), inventory.getStackInSlot(0));
        assertStackEquals(withTag(stack(item, 64, 1), "name", "same"), inventory.getStackInSlot(1));
        assertNotSame(
            input.getTagCompound(),
            inventory.getStackInSlot(1)
                .getTagCompound());
        remainder.getTagCompound()
            .setString("name", "mutated");
        assertEquals(
            "same",
            input.getTagCompound()
                .getString("name"));
        assertEquals(
            "same",
            inventory.getStackInSlot(1)
                .getTagCompound()
                .getString("name"));

        FakeInventory empty = new FakeInventory(1, 64);
        ItemStack placed = withTag(stack(item, 5, 0), "name", "fresh");
        ItemStack placedSnapshot = placed.copy();
        assertNull(StorageLogic.insert(inventories(empty), placed, false));
        assertStackEquals(placedSnapshot, placed);
        assertNotSame(placed, empty.getStackInSlot(0));
        assertNotSame(
            placed.getTagCompound(),
            empty.getStackInSlot(0)
                .getTagCompound());

        FakeInventory source = new FakeInventory(1, 64);
        source.put(0, withTag(stack(item, 10, 1), "name", "same"));
        ItemStack prototype = withTag(stack(item, 1, 1), "name", "same");
        ItemStack prototypeSnapshot = prototype.copy();

        ItemStack extracted = StorageLogic.extract(inventories(source), prototype, 4, false);

        assertStackEquals(prototypeSnapshot, prototype);
        assertNotNull(extracted);
        assertNotSame(prototype, extracted);
        assertNotSame(prototype.getTagCompound(), extracted.getTagCompound());
        assertEquals(4, extracted.stackSize);
        assertStackEquals(withTag(stack(item, 6, 1), "name", "same"), source.getStackInSlot(0));
        extracted.getTagCompound()
            .setString("name", "mutated");
        assertEquals(
            "same",
            prototype.getTagCompound()
                .getString("name"));
        assertEquals(
            "same",
            source.getStackInSlot(0)
                .getTagCompound()
                .getString("name"));
    }

    @Test
    void listsCountsAboveIntegerMaxValue() {
        Item item = stackableItem();
        FakeInventory first = new FakeInventory(2, 64);
        first.put(0, stack(item, 1500000000));
        first.put(1, stack(item, 2000000000));
        FakeInventory second = new FakeInventory(1, 64);
        second.put(0, stack(item, 500000000));

        Map<ItemKey, Long> totals = StorageLogic.list(inventories(first, second));
        Long total = totals.get(ItemKey.of(stack(item, 1)));
        assertNotNull(total);
        assertEquals(4000000000L, total.longValue());
        assertTrue(total.longValue() > Integer.MAX_VALUE);

        StorageSummary summary = StorageLogic.summarize(inventories(first, second));
        assertEquals(3L, summary.getSlotsUsed());
        assertEquals(3L, summary.getSlotsTotal());
        assertEquals(4000000000L, summary.getItemCount());

        Item bigStackItem = new Item().setMaxStackSize(Integer.MAX_VALUE);
        FakeInventory huge = new FakeInventory(1, Integer.MAX_VALUE);
        huge.put(0, stack(bigStackItem, Integer.MAX_VALUE - 7));
        ItemStack input = stack(bigStackItem, 100);
        ItemStack remainder = StorageLogic.insert(inventories(huge), input, false);
        assertNotNull(remainder);
        assertEquals(93, remainder.stackSize);
        assertEquals(Integer.MAX_VALUE, huge.getStackInSlot(0).stackSize);
        assertStackEquals(stack(bigStackItem, 100), input);
    }

    @Test
    void doubleChestCountsOnceWith54Slots() {
        Item item = stackableItem();
        Item other = stackableItem();
        FakeInventory left = new FakeInventory(27);
        left.put(0, stack(item, 10));
        FakeInventory right = new FakeInventory(27);
        right.put(5, stack(item, 15));
        right.put(26, stack(other, 4));
        InventoryLargeChest doubleChest = new InventoryLargeChest("container.chestDouble", left, right);

        assertEquals(54, doubleChest.getSizeInventory());
        List<IInventory> inventories = inventories(doubleChest);
        Map<ItemKey, Long> totals = StorageLogic.list(inventories);
        assertEquals(2, totals.size());
        assertEquals(Long.valueOf(25L), totals.get(ItemKey.of(stack(item, 1))));
        assertEquals(Long.valueOf(4L), totals.get(ItemKey.of(stack(other, 1))));

        StorageSummary summary = StorageLogic.summarize(inventories);
        assertEquals(1, summary.getInventoryCount());
        assertEquals(54L, summary.getSlotsTotal());
        assertEquals(3L, summary.getSlotsUsed());
        assertEquals(29L, summary.getItemCount());

        assertNull(StorageLogic.insert(inventories, stack(item, 30), false));
        assertStackEquals(stack(item, 40), left.getStackInSlot(0));
        assertStackEquals(stack(item, 15), right.getStackInSlot(5));
        assertStackEquals(stack(other, 4), right.getStackInSlot(26));

        ItemStack extracted = StorageLogic.extract(inventories, stack(other, 1), 10, false);
        assertNotNull(extracted);
        assertEquals(4, extracted.stackSize);
        assertNull(right.getStackInSlot(26));

        FakeInventory fullLeft = new FakeInventory(27);
        Item filler = stackableItem();
        for (int slot = 0; slot < 27; slot++) {
            fullLeft.put(slot, stack(filler, 64));
        }
        FakeInventory emptyRight = new FakeInventory(27);
        InventoryLargeChest fullLeftChest = new InventoryLargeChest("container.chestDouble", fullLeft, emptyRight);
        assertNull(StorageLogic.insert(inventories(fullLeftChest), stack(item, 5), false));
        assertStackEquals(stack(item, 5), emptyRight.getStackInSlot(0));
        assertEquals(1, emptyRight.markDirtyCalls);
    }

    @Test
    void conservesItemsInRandomSequenceOfInsertsAndExtracts() {
        Item stackableA = stackableItem();
        Item stackableB = stackableItem();
        Item single = singleItem();
        List<ItemStack> prototypes = new ArrayList<ItemStack>();
        prototypes.add(stack(stackableA, 1, 0));
        prototypes.add(stack(stackableA, 1, 2));
        prototypes.add(withTag(stack(stackableA, 1, 0), "kind", "tagged"));
        prototypes.add(stack(stackableB, 1, 0));
        prototypes.add(stack(single, 1, 0));

        FakeInventory[] fakes = { new FakeInventory(5, 64), new FakeInventory(6, 16).refuse(2),
            new FakeInventory(4, 32).refuse(1), new FakeInventory(2, 64) };
        List<IInventory> inventories = Arrays.<IInventory>asList(fakes);
        Random random = new Random(0x5CC0FFEEL);

        for (int i = 0; i < 4; i++) {
            ItemStack prototype = prototypes.get(random.nextInt(prototypes.size()));
            ItemStack seed = prototype.copy();
            seed.stackSize = prototype.getMaxStackSize() == 1 ? 1 : 1 + random.nextInt(30);
            FakeInventory fake = fakes[random.nextInt(fakes.length)];
            int slot = random.nextInt(fake.getSizeInventory());
            if (fake.getStackInSlot(slot) == null) {
                fake.put(slot, seed);
            }
        }

        assertEquals(physicalCounts(inventories), StorageLogic.list(inventories));

        for (int step = 0; step < 1500; step++) {
            Map<ItemKey, Long> before = physicalCounts(inventories);
            int[] dirtyBefore = markDirtyCounts(fakes);
            boolean simulate = random.nextInt(4) == 0;

            if (random.nextBoolean()) {
                ItemStack prototype = prototypes.get(random.nextInt(prototypes.size()));
                ItemKey key = ItemKey.of(prototype);
                ItemStack input = prototype.copy();
                input.stackSize = 1 + random.nextInt(80);
                ItemStack inputSnapshot = input.copy();
                long inputCount = input.stackSize;

                ItemStack remainder = StorageLogic.insert(inventories, input, simulate);
                assertStackEquals(inputSnapshot, input);
                long remainderCount = remainder == null ? 0L : remainder.stackSize;
                assertTrue(remainderCount >= 0L && remainderCount <= inputCount);
                if (remainder != null) {
                    assertNotSame(input, remainder);
                    assertTrue(key.matches(remainder));
                }

                Map<ItemKey, Long> after = physicalCounts(inventories);
                if (simulate) {
                    assertEquals(before, after, "simulated insert changed storage at step " + step);
                    assertMarkDirtyUnchanged(dirtyBefore, fakes);
                } else {
                    long accepted = inputCount - remainderCount;
                    assertEquals(
                        accepted,
                        countOf(after, key) - countOf(before, key),
                        "accepted amount does not match physical change at step " + step);
                    Map<ItemKey, Long> expectedAfter = new LinkedHashMap<ItemKey, Long>(before);
                    long newTotal = countOf(before, key) + accepted;
                    if (newTotal == 0L) {
                        expectedAfter.remove(key);
                    } else {
                        expectedAfter.put(key, Long.valueOf(newTotal));
                    }
                    assertEquals(expectedAfter, after, "items not conserved on insert at step " + step);
                }
            } else {
                ItemStack prototype = prototypes.get(random.nextInt(prototypes.size()));
                ItemKey key = ItemKey.of(prototype);
                ItemStack request = prototype.copy();
                request.stackSize = 1 + random.nextInt(10);
                ItemStack requestSnapshot = request.copy();
                int amount = 1 + random.nextInt(100);

                ItemStack result = StorageLogic.extract(inventories, request, amount, simulate);
                assertStackEquals(requestSnapshot, request);
                long extracted = result == null ? 0L : result.stackSize;
                assertTrue(extracted >= 0L && extracted <= Math.min(amount, prototype.getMaxStackSize()));
                if (result != null) {
                    assertNotSame(request, result);
                    assertTrue(key.matches(result));
                }

                Map<ItemKey, Long> after = physicalCounts(inventories);
                if (simulate) {
                    assertEquals(before, after, "simulated extract changed storage at step " + step);
                    assertMarkDirtyUnchanged(dirtyBefore, fakes);
                } else {
                    long removed = countOf(before, key) - countOf(after, key);
                    assertEquals(extracted, removed, "extracted amount does not match physical change at step " + step);
                    Map<ItemKey, Long> expectedAfter = new LinkedHashMap<ItemKey, Long>(before);
                    long newTotal = countOf(before, key) - extracted;
                    if (newTotal == 0L) {
                        expectedAfter.remove(key);
                    } else {
                        expectedAfter.put(key, Long.valueOf(newTotal));
                    }
                    assertEquals(expectedAfter, after, "items not conserved on extract at step " + step);
                }
            }

            Map<ItemKey, Long> current = physicalCounts(inventories);
            assertEquals(current, StorageLogic.list(inventories), "list mismatch at step " + step);
            StorageSummary summary = StorageLogic.summarize(inventories);
            long totalItems = 0L;
            for (Long value : current.values()) {
                totalItems += value.longValue();
            }
            assertEquals(totalItems, summary.getItemCount(), "summary item count mismatch at step " + step);
            assertEquals(inventories.size(), summary.getInventoryCount());
        }
    }

    @Test
    void extractManyDrainsSeveralStacksAndSupportsSimulation() {
        Item item = stackableItem();
        Item other = stackableItem();
        FakeInventory inventory = new FakeInventory(3, 64);
        inventory.put(0, stack(item, 40));
        inventory.put(1, stack(other, 12));
        inventory.put(2, stack(item, 30));
        ItemStack[] before = inventory.snapshot();

        ItemStack simulated = StorageLogic.extractMany(inventories(inventory), stack(item, 1), 100, true);
        assertNotNull(simulated);
        assertEquals(70, simulated.stackSize);
        assertInventoryEquals(before, inventory);

        ItemStack extracted = StorageLogic.extractMany(inventories(inventory), stack(item, 1), 100, false);
        assertNotNull(extracted);
        assertEquals(70, extracted.stackSize);
        assertNull(inventory.getStackInSlot(0));
        assertStackEquals(stack(other, 12), inventory.getStackInSlot(1));
        assertNull(inventory.getStackInSlot(2));
        assertNull(StorageLogic.extractMany(inventories(inventory), stack(item, 1), 10, false));
    }

    private static Item stackableItem() {
        return new Item().setMaxStackSize(64);
    }

    private static Item singleItem() {
        return new Item().setMaxStackSize(1);
    }

    private static ItemStack stack(Item item, int count) {
        return stack(item, count, 0);
    }

    private static ItemStack stack(Item item, int count, int damage) {
        return new ItemStack(item, count, damage);
    }

    private static ItemStack withTag(ItemStack stack, String key, String value) {
        if (stack.stackTagCompound == null) {
            stack.stackTagCompound = new NBTTagCompound();
        }
        stack.stackTagCompound.setString(key, value);
        return stack;
    }

    private static List<IInventory> inventories(IInventory... inventories) {
        return Arrays.asList(inventories);
    }

    private static void assertStackEquals(ItemStack expected, ItemStack actual) {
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

    private static void assertInventoryEquals(ItemStack[] expected, FakeInventory inventory) {
        ItemStack[] actual = inventory.snapshot();
        assertEquals(expected.length, actual.length);
        for (int slot = 0; slot < expected.length; slot++) {
            assertStackEquals(expected[slot], actual[slot]);
        }
    }

    private static int countEmptySlots(FakeInventory inventory) {
        int empty = 0;
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
            if (inventory.getStackInSlot(slot) == null) {
                empty++;
            }
        }
        return empty;
    }

    private static Map<ItemKey, Long> physicalCounts(List<IInventory> inventories) {
        Map<ItemKey, Long> totals = new LinkedHashMap<ItemKey, Long>();
        for (IInventory inventory : inventories) {
            for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
                ItemStack stack = inventory.getStackInSlot(slot);
                if (stack == null || stack.stackSize <= 0) {
                    continue;
                }
                ItemKey key = ItemKey.of(stack);
                long current = countOf(totals, key);
                totals.put(key, Long.valueOf(current + stack.stackSize));
            }
        }
        return totals;
    }

    private static long countOf(Map<ItemKey, Long> counts, ItemKey key) {
        Long value = counts.get(key);
        return value == null ? 0L : value.longValue();
    }

    private static int[] markDirtyCounts(FakeInventory[] inventories) {
        int[] counts = new int[inventories.length];
        for (int i = 0; i < inventories.length; i++) {
            counts[i] = inventories[i].markDirtyCalls;
        }
        return counts;
    }

    private static void assertMarkDirtyUnchanged(int[] before, FakeInventory[] inventories) {
        for (int i = 0; i < inventories.length; i++) {
            assertEquals(before[i], inventories[i].markDirtyCalls);
        }
    }
}
