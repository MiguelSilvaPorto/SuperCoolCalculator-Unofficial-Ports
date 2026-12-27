package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

class StorageLogicBulkTest {

    @Test
    void bulkMovesAreEqualToOneWalkOldWayInFiveHundredRandomCases() {
        Random random = new Random(0x5CC0B011L);
        for (int caseIndex = 0; caseIndex < 500; caseIndex++) {
            Scenario scenario = Scenario.generate(random);
            List<IInventory> oldInventories = scenario.createInventories();
            List<IInventory> newInventories = scenario.createInventories();
            ItemStack prototype = scenario.request.copy();
            boolean insert = random.nextBoolean();
            // The old executor only extracted for real; extract simulation is covered by the rules test.
            boolean simulate = insert && random.nextInt(4) == 0;
            long amount = 1L + random.nextInt(400);
            if (random.nextInt(20) == 0) {
                amount = 1000000L + random.nextInt(500);
            }
            ItemStack prototypeSnapshot = prototype.copy();

            long oldResult;
            long newResult;
            if (insert) {
                oldResult = oldInsertAll(oldInventories, prototype, amount, simulate);
                newResult = StorageLogic.insertBulk(newInventories, prototype, amount, simulate);
            } else {
                oldResult = oldExtractAll(oldInventories, prototype, amount, false);
                newResult = StorageLogic.extractBulk(newInventories, prototype, amount, false);
            }
            assertEquals(
                oldResult,
                newResult,
                "moved amount differs at case " + caseIndex
                    + " insert="
                    + insert
                    + " simulate="
                    + simulate
                    + " amount="
                    + amount
                    + " prototype="
                    + describe(prototype));
            assertEqualsStacks(prototypeSnapshot, prototype, "prototype changed at case " + caseIndex);
            assertEqualsInventories(oldInventories, newInventories, "case " + caseIndex);
        }
    }

    private static String describe(ItemStack stack) {
        return stack.getMaxStackSize() + "x"
            + stack.stackSize
            + "d"
            + stack.getItemDamage()
            + (stack.stackTagCompound == null ? "" : stack.stackTagCompound);
    }

    private static long oldInsertAll(List<IInventory> inventories, ItemStack prototype, long amount, boolean simulate) {
        long remaining = amount;
        long inserted = 0L;
        while (remaining > 0L) {
            int maxStack = prototype.getMaxStackSize();
            if (maxStack <= 0) {
                break;
            }
            int chunk = (int) Math.min(remaining, 1000000L);
            ItemStack input = prototype.copy();
            input.stackSize = chunk;
            ItemStack leftover = StorageLogic.insert(inventories, input, simulate);
            long moved = chunk - (leftover == null ? 0L : leftover.stackSize);
            inserted += moved;
            if (moved <= 0L || moved < chunk) {
                break;
            }
            remaining -= moved;
        }
        return inserted;
    }

    private static long oldExtractAll(List<IInventory> inventories, ItemStack prototype, long amount,
        boolean simulate) {
        long remaining = amount;
        long extracted = 0L;
        while (remaining > 0L) {
            int maxStack = prototype.getMaxStackSize();
            if (maxStack <= 0) {
                break;
            }
            int wanted = (int) Math.min(remaining, (long) maxStack);
            ItemStack request = prototype.copy();
            request.stackSize = wanted;
            ItemStack result = StorageLogic.extract(inventories, request, wanted, simulate);
            long taken = result == null ? 0L : result.stackSize;
            if (taken <= 0L) {
                break;
            }
            extracted += taken;
            remaining -= taken;
            if (taken < wanted) {
                break;
            }
        }
        return extracted;
    }

    @Test
    void bulkRespectsSimulationCopiesLimitsAndDirtyRules() {
        Item item = stackableItem();
        Item single = singleItem();
        FakeInventory first = new FakeInventory(3, 64);
        first.put(1, withTag(stack(item, 50, 1), "name", "same"));
        FakeInventory second = new FakeInventory(2, 20);
        second.put(0, withTag(stack(item, 10, 1), "name", "same"));
        List<IInventory> inventories = inventories(first, second);
        ItemStack[] before = snapshot(inventories);
        int dirtyFirst = first.markDirtyCalls;
        int dirtySecond = second.markDirtyCalls;

        ItemStack input = withTag(stack(item, 1, 1), "name", "same");
        ItemStack inputSnapshot = input.copy();
        long simulated = StorageLogic.insertBulk(inventories, input, 100L, true);
        assertEquals(100L, simulated);
        assertEqualsStacks(inputSnapshot, input, "bulk insert modified prototype");
        assertEqualsSnapshots(before, snapshot(inventories), "simulate changed storage");
        assertEquals(dirtyFirst, first.markDirtyCalls);
        assertEquals(dirtySecond, second.markDirtyCalls);

        long inserted = StorageLogic.insertBulk(inventories, input, 100L, false);
        assertEquals(100L, inserted);
        assertEqualsStacks(inputSnapshot, input, "bulk insert modified prototype");
        assertStackEquals(
            withTag(stack(item, 64, 1), "name", "same"),
            ((FakeInventory) inventories.get(0)).getStackInSlot(0));
        assertStackEquals(
            withTag(stack(item, 64, 1), "name", "same"),
            ((FakeInventory) inventories.get(0)).getStackInSlot(1));
        assertStackEquals(
            withTag(stack(item, 12, 1), "name", "same"),
            ((FakeInventory) inventories.get(0)).getStackInSlot(2));
        assertStackEquals(
            withTag(stack(item, 20, 1), "name", "same"),
            ((FakeInventory) inventories.get(1)).getStackInSlot(0));
        assertNull(((FakeInventory) inventories.get(1)).getStackInSlot(1));
        assertEquals(dirtyFirst + 1, first.markDirtyCalls);
        assertEquals(dirtySecond + 1, second.markDirtyCalls);

        // Refused slots stay empty and full capacity rights are respected.
        FakeInventory refused = new FakeInventory(4, 64);
        refused.refuse(0);
        refused.refuse(2);
        refused.put(0, stack(item, 10));
        long refusedInserted = StorageLogic.insertBulk(inventories(refused), stack(item, 1), 70L, false);
        assertEquals(70L, refusedInserted);
        assertStackEquals(stack(item, 10), refused.getStackInSlot(0));
        assertStackEquals(stack(item, 64), refused.getStackInSlot(1));
        assertNull(refused.getStackInSlot(2));
        assertStackEquals(stack(item, 6), refused.getStackInSlot(3));

        FakeInventory singleInventory = new FakeInventory(5, 64);
        assertEquals(5L, StorageLogic.insertBulk(inventories(singleInventory), stack(single, 1), 6L, false));
        for (int slot = 0; slot < 5; slot++) {
            assertStackEquals(stack(single, 1), singleInventory.getStackInSlot(slot));
        }

        FakeInventory source = new FakeInventory(2, 64);
        source.put(0, withTag(stack(item, 10, 1), "name", "same"));
        source.put(1, withTag(stack(item, 4, 1), "name", "same"));
        int sourceDirty = source.markDirtyCalls;
        ItemStack prototype = withTag(stack(item, 1, 1), "name", "same");
        ItemStack prototypeSnapshot = prototype.copy();
        long simulatedExtract = StorageLogic.extractBulk(inventories(source), prototype, 7L, true);
        assertEquals(7L, simulatedExtract);
        assertEqualsStacks(prototypeSnapshot, prototype, "bulk extract modified prototype");
        assertEquals(sourceDirty, source.markDirtyCalls);
        assertStackEquals(withTag(stack(item, 10, 1), "name", "same"), source.getStackInSlot(0));

        long extracted = StorageLogic.extractBulk(inventories(source), prototype, 7L, false);
        assertEquals(7L, extracted);
        assertStackEquals(withTag(stack(item, 3, 1), "name", "same"), source.getStackInSlot(0));
        assertStackEquals(withTag(stack(item, 4, 1), "name", "same"), source.getStackInSlot(1));
        assertEquals(sourceDirty + 1, source.markDirtyCalls);
        ItemStack extractedStack = ItemKey.of(prototype)
            .toStack(1);
        extractedStack.stackTagCompound.setString("name", "mutated");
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
    void bulkUsesLongAmountsAboveIntegerMaxValue() {
        Item item = stackableItem();
        FakeInventory source = new FakeInventory(2, 64);
        source.put(0, stack(item, 2_000_000_000));
        source.put(1, stack(item, 2_000_000_000));
        long extracted = StorageLogic.extractBulk(inventories(source), stack(item, 1), 3_000_000_000L, false);
        assertEquals(3_000_000_000L, extracted);
        assertStackEquals(stack(item, 1_000_000_000), source.getStackInSlot(1));

        Item huge = new Item().setMaxStackSize(Integer.MAX_VALUE);
        FakeInventory target = new FakeInventory(1, Integer.MAX_VALUE);
        long inserted = StorageLogic.insertBulk(inventories(target), stack(huge, 1), Long.MAX_VALUE, false);
        assertEquals((long) Integer.MAX_VALUE, inserted);
        assertStackEquals(stack(huge, Integer.MAX_VALUE), target.getStackInSlot(0));
    }

    @Test
    void hugeOrderMovesOneMillionItemsWithLinearSlotReads() {
        Item item = stackableItem();
        List<IInventory> inventories = new ArrayList<IInventory>();
        List<CountingInventory> counting = new ArrayList<CountingInventory>();
        for (int i = 0; i < 1000; i++) {
            CountingInventory inventory = new CountingInventory(54, 64);
            inventories.add(inventory);
            counting.add(inventory);
        }
        long totalSlots = 1000L * 54L;
        long inserted = StorageLogic.insertBulk(inventories, stack(item, 1), 1_000_000L, false);
        assertEquals(1_000_000L, inserted);
        long readsAfterInsert = totalReads(counting);
        // looked at once for doubles, once to add, once to check what really went in
        assertTrue(
            readsAfterInsert <= 3L * totalSlots,
            "insert read " + readsAfterInsert + " slots for " + totalSlots + " slots (not linear)");
        long stored = 0L;
        for (CountingInventory inventory : counting) {
            for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
                ItemStack stack = inventory.rawStack(slot);
                if (stack != null) {
                    stored += stack.stackSize;
                }
            }
        }
        assertEquals(1_000_000L, stored);

        for (CountingInventory inventory : counting) {
            inventory.slotReads = 0L;
        }
        long extracted = StorageLogic.extractBulk(inventories, stack(item, 1), 1_000_000L, false);
        assertEquals(1_000_000L, extracted);
        long readsAfterExtract = totalReads(counting);
        assertTrue(
            readsAfterExtract <= 4L * totalSlots,
            "extract read " + readsAfterExtract + " slots for " + totalSlots + " slots (not linear)");
        assertTrue(
            StorageLogic.list(inventories)
                .isEmpty());
    }

    private static long totalReads(List<CountingInventory> inventories) {
        long reads = 0L;
        for (CountingInventory inventory : inventories) {
            reads += inventory.slotReads;
        }
        return reads;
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
        return new ArrayList<IInventory>(Arrays.asList(inventories));
    }

    private static ItemStack[] snapshot(List<IInventory> inventories) {
        List<ItemStack> stacks = new ArrayList<ItemStack>();
        for (IInventory inventory : inventories) {
            for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
                ItemStack stack = inventory.getStackInSlot(slot);
                stacks.add(stack == null ? null : stack.copy());
            }
        }
        return stacks.toArray(new ItemStack[stacks.size()]);
    }

    private static void assertEqualsSnapshots(ItemStack[] expected, ItemStack[] actual, String message) {
        assertEquals(expected.length, actual.length, message);
        for (int i = 0; i < expected.length; i++) {
            if (expected[i] == null || actual[i] == null) {
                assertNull(expected[i], message);
                assertNull(actual[i], message);
            } else {
                assertStackEquals(expected[i], actual[i], message);
            }
        }
    }

    private static void assertEqualsInventories(List<IInventory> first, List<IInventory> second, String message) {
        assertEquals(first.size(), second.size(), message);
        for (int i = 0; i < first.size(); i++) {
            IInventory a = first.get(i);
            IInventory b = second.get(i);
            assertEquals(a.getSizeInventory(), b.getSizeInventory(), message);
            for (int slot = 0; slot < a.getSizeInventory(); slot++) {
                ItemStack left = a.getStackInSlot(slot);
                ItemStack right = b.getStackInSlot(slot);
                if (left == null || right == null) {
                    assertNull(left, message);
                    assertNull(right, message);
                } else {
                    assertStackEquals(left, right, message);
                }
            }
        }
    }

    private static void assertStackEquals(ItemStack expected, ItemStack actual) {
        assertStackEquals(expected, actual, "");
    }

    private static void assertStackEquals(ItemStack expected, ItemStack actual, String message) {
        if (expected == null) {
            assertNull(actual, message);
            return;
        }
        assertNotNull(actual, message);
        assertSame(expected.getItem(), actual.getItem(), message);
        assertEquals(expected.getItemDamage(), actual.getItemDamage(), message);
        assertEquals(expected.stackSize, actual.stackSize, message);
        assertEquals(expected.stackTagCompound, actual.stackTagCompound, message);
    }

    private static void assertEqualsStacks(ItemStack expected, ItemStack actual, String message) {
        assertStackEquals(expected, actual, message);
        if (expected != null && actual != null) {
            assertNotSame(expected, actual, message);
        }
    }

    private static final class Scenario {

        final int[] sizes;
        final int[] limits;
        final Set<Integer>[] refused;
        final ItemStack request;
        final ItemStack[] initial;

        private Scenario(int[] sizes, int[] limits, Set<Integer>[] refused, ItemStack request, ItemStack[] initial) {
            this.sizes = sizes;
            this.limits = limits;
            this.refused = refused;
            this.request = request;
            this.initial = initial;
        }

        @SuppressWarnings("unchecked")
        static Scenario generate(Random random) {
            Item stackableA = stackableItem();
            Item stackableB = stackableItem();
            Item single = singleItem();
            ItemStack[] prototypes = new ItemStack[] { stack(stackableA, 1, 0), stack(stackableA, 1, 2),
                withTag(stack(stackableA, 1, 0), "kind", "tagged"), stack(stackableB, 1, 0), stack(single, 1, 0) };
            ItemStack request = prototypes[random.nextInt(prototypes.length)].copy();
            int count = 1 + random.nextInt(4);
            int[] sizes = new int[count];
            int[] limits = new int[count];
            Set<Integer>[] refused = new Set[count];
            List<ItemStack> initial = new ArrayList<ItemStack>();
            for (int i = 0; i < count; i++) {
                sizes[i] = 1 + random.nextInt(8);
                int[] possibleLimits = { 1, 16, 32, 64 };
                limits[i] = possibleLimits[random.nextInt(possibleLimits.length)];
                refused[i] = new HashSet<Integer>();
                for (int slot = 0; slot < sizes[i]; slot++) {
                    if (random.nextInt(6) == 0) {
                        refused[i].add(Integer.valueOf(slot));
                    }
                    ItemStack stack = null;
                    if (random.nextInt(5) != 0) {
                        ItemStack prototype = prototypes[random.nextInt(prototypes.length)];
                        stack = prototype.copy();
                        stack.stackSize = 1
                            + random.nextInt(Math.max(1, Math.min(64, prototype.getMaxStackSize() * 2)));
                    }
                    initial.add(stack);
                }
            }
            return new Scenario(sizes, limits, refused, request, initial.toArray(new ItemStack[initial.size()]));
        }

        @SuppressWarnings("unchecked")
        List<IInventory> createInventories() {
            List<IInventory> inventories = new ArrayList<IInventory>();
            int index = 0;
            for (int i = 0; i < sizes.length; i++) {
                FakeInventory inventory = new FakeInventory(sizes[i], limits[i]);
                for (Integer slot : refused[i]) {
                    inventory.refuse(slot.intValue());
                }
                for (int slot = 0; slot < sizes[i]; slot++) {
                    ItemStack stack = initial[index++];
                    if (stack != null) {
                        inventory.put(slot, stack.copy());
                    }
                }
                inventories.add(inventory);
            }
            return inventories;
        }
    }

    private static final class CountingInventory implements IInventory {

        private final ItemStack[] slots;
        private final int limit;
        long slotReads;

        CountingInventory(int size, int limit) {
            this.slots = new ItemStack[size];
            this.limit = limit;
        }

        ItemStack rawStack(int slot) {
            return slots[slot];
        }

        @Override
        public int getSizeInventory() {
            return slots.length;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            slotReads++;
            return slots[slot];
        }

        @Override
        public ItemStack decrStackSize(int index, int count) {
            ItemStack stack = slots[index];
            if (stack == null) {
                return null;
            }
            ItemStack result;
            if (stack.stackSize <= count) {
                result = stack;
                slots[index] = null;
            } else {
                result = stack.splitStack(count);
            }
            return result;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int index) {
            ItemStack stack = slots[index];
            slots[index] = null;
            return stack;
        }

        @Override
        public void setInventorySlotContents(int index, ItemStack stack) {
            slots[index] = stack;
        }

        @Override
        public String getInventoryName() {
            return "counting";
        }

        @Override
        public boolean hasCustomInventoryName() {
            return false;
        }

        @Override
        public int getInventoryStackLimit() {
            return limit;
        }

        @Override
        public void markDirty() {}

        @Override
        public boolean isUseableByPlayer(EntityPlayer player) {
            return true;
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int index, ItemStack stack) {
            return true;
        }
    }
}
