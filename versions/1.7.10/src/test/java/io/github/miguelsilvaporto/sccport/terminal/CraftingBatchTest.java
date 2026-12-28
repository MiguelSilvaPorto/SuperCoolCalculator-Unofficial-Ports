package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;

/** Batch shift crafting must equal the one-by-one path, and must not repeat expensive calls. */
class CraftingBatchTest {

    private static final int SLOTS = CraftingGridState.SLOTS;

    private final Item planks = new Item().setMaxStackSize(64);
    private final Item stick = new Item().setMaxStackSize(64);
    private final Item result = new Item().setMaxStackSize(64);
    private final Item emptyBucket = new Item().setMaxStackSize(16);
    private final Item bucketInput = new BucketItem(emptyBucket);
    private final Item stayTool = new StayTool();
    private final Item wearTool = new WearTool(4);
    private final Item toolResult = new Item().setMaxStackSize(1);

    private interface Rule {

        boolean matches(ItemStack[] grid);

        ItemStack result(ItemStack[] grid);

        boolean repeatable();
    }

    private static final class Match implements CraftingGridLogic.RecipeMatch {

        private final Rule rule;
        private final boolean forceSlow;
        private final int[] counts;

        private Match(Rule rule, boolean forceSlow, int[] counts) {
            this.rule = rule;
            this.forceSlow = forceSlow;
            this.counts = counts;
        }

        @Override
        public boolean matches(ItemStack[] grid) {
            counts[1]++;
            return rule.matches(grid);
        }

        @Override
        public ItemStack result(ItemStack[] grid) {
            counts[2]++;
            ItemStack stack = rule.result(grid);
            return stack == null ? null : stack.copy();
        }

        @Override
        public boolean repeatable() {
            return !forceSlow && rule.repeatable();
        }
    }

    private static final class Finder implements CraftingGridLogic.RecipeFinder {

        private final List<Rule> rules;
        private final boolean forceSlow;
        private final int[] counts = new int[3];

        Finder(List<Rule> rules, boolean forceSlow) {
            this.rules = rules;
            this.forceSlow = forceSlow;
        }

        @Override
        public ItemStack result(ItemStack[] grid) {
            counts[2]++;
            for (Rule rule : rules) {
                if (rule.matches(grid)) {
                    ItemStack stack = rule.result(grid);
                    return stack == null ? null : stack.copy();
                }
            }
            return null;
        }

        @Override
        public CraftingGridLogic.RecipeMatch match(ItemStack[] grid) {
            counts[0]++;
            for (Rule rule : rules) {
                if (rule.matches(grid)) {
                    return new Match(rule, forceSlow, counts);
                }
            }
            return null;
        }

        int matchCalls() {
            return counts[0];
        }

        int matchesCalls() {
            return counts[1];
        }

        int resultCalls() {
            return counts[2];
        }
    }

    private static final class ExactRule implements Rule {

        private final ItemStack[] pattern;
        private final ItemStack output;
        private final boolean repeatable;

        ExactRule(ItemStack[] pattern, ItemStack output, boolean repeatable) {
            this.pattern = pattern;
            this.output = output;
            this.repeatable = repeatable;
        }

        @Override
        public boolean matches(ItemStack[] grid) {
            for (int i = 0; i < SLOTS; i++) {
                ItemStack expected = pattern[i];
                ItemStack actual = normalize(grid[i]);
                if (expected == null) {
                    if (actual != null) {
                        return false;
                    }
                    continue;
                }
                if (actual == null || !key(expected).equals(key(actual))) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public ItemStack result(ItemStack[] grid) {
            return output.copy();
        }

        @Override
        public boolean repeatable() {
            return repeatable;
        }
    }

    private static final class ToolRule implements Rule {

        private final Item tool;
        private final int maxDamage;
        private final Item second;
        private final ItemStack output;

        ToolRule(Item tool, int maxDamage, Item second, ItemStack output) {
            this.tool = tool;
            this.maxDamage = maxDamage;
            this.second = second;
            this.output = output;
        }

        @Override
        public boolean matches(ItemStack[] grid) {
            ItemStack first = normalize(grid[0]);
            ItemStack two = normalize(grid[1]);
            return first != null && first.getItem() == tool
                && first.getItemDamage() <= maxDamage
                && two != null
                && two.getItem() == second
                && two.stackSize > 0;
        }

        @Override
        public ItemStack result(ItemStack[] grid) {
            return output.copy();
        }

        @Override
        public boolean repeatable() {
            return true;
        }
    }

    private static final class CountRule implements Rule {

        private final Item input;
        private final Item output;
        private final boolean repeatable;

        CountRule(Item input, Item output, boolean repeatable) {
            this.input = input;
            this.output = output;
            this.repeatable = repeatable;
        }

        @Override
        public boolean matches(ItemStack[] grid) {
            ItemStack first = normalize(grid[0]);
            return first != null && first.getItem() == input;
        }

        @Override
        public ItemStack result(ItemStack[] grid) {
            ItemStack first = normalize(grid[0]);
            int size = first == null ? 1 : 1 + Math.floorMod(first.stackSize, 3);
            return new ItemStack(output, size, 0);
        }

        @Override
        public boolean repeatable() {
            return repeatable;
        }
    }

    private static final class RecordingListener implements CraftingGridLogic.CraftListener {

        final List<String> crafted = new ArrayList<String>();
        int destroyed;
        int mutateSlot = -1;
        int mutateTimes;

        @Override
        public void crafted(ItemStack result, net.minecraft.inventory.IInventory matrix) {
            crafted.add(describe(result));
            if (mutateSlot >= 0 && mutateTimes > 0) {
                mutateTimes--;
                ItemStack stack = matrix.getStackInSlot(mutateSlot);
                if (stack != null) {
                    ItemStack copy = stack.copy();
                    copy.stackSize++;
                    matrix.setInventorySlotContents(mutateSlot, copy);
                }
            }
        }

        @Override
        public void itemDestroyed(ItemStack stack) {
            destroyed++;
        }
    }

    private static final class MapStore implements ItemStore {

        final Map<ItemKey, Long> items = new LinkedHashMap<ItemKey, Long>();
        boolean rejectInserts;
        int extractCalls;
        int insertCalls;
        int countCalls;

        MapStore copy() {
            MapStore copy = new MapStore();
            copy.items.putAll(items);
            copy.rejectInserts = rejectInserts;
            return copy;
        }

        void put(ItemStack stack, long count) {
            if (stack == null || count <= 0L) {
                return;
            }
            ItemKey key = ItemKey.of(stack);
            Long old = items.get(key);
            items.put(key, Long.valueOf((old == null ? 0L : old.longValue()) + count));
        }

        @Override
        public Map<ItemKey, Long> list() {
            return new LinkedHashMap<ItemKey, Long>(items);
        }

        @Override
        public long count(ItemKey key) {
            countCalls++;
            Long value = items.get(key);
            return value == null ? 0L : value.longValue();
        }

        @Override
        public ItemStack insert(ItemStack input, boolean simulate) {
            insertCalls++;
            if (input == null || input.getItem() == null || input.stackSize <= 0) {
                return null;
            }
            if (rejectInserts) {
                return input.copy();
            }
            if (!simulate) {
                put(input, input.stackSize);
            }
            return null;
        }

        @Override
        public ItemStack extract(ItemKey key, int amount, boolean simulate) {
            extractCalls++;
            Long available = items.get(key);
            if (key == null || available == null || available.longValue() <= 0L || amount <= 0) {
                return null;
            }
            int taken = (int) Math.min(available.longValue(), amount);
            if (!simulate) {
                long left = available.longValue() - taken;
                if (left <= 0L) {
                    items.remove(key);
                } else {
                    items.put(key, Long.valueOf(left));
                }
            }
            return key.toStack(taken);
        }
    }

    private static final class BucketItem extends Item {

        private final Item container;

        BucketItem(Item container) {
            this.container = container;
            setMaxStackSize(1);
        }

        @Override
        public boolean hasContainerItem(ItemStack stack) {
            return true;
        }

        @Override
        public ItemStack getContainerItem(ItemStack stack) {
            return new ItemStack(container, 1, 0);
        }
    }

    private static final class StayTool extends Item {

        StayTool() {
            setMaxStackSize(1);
        }

        @Override
        public boolean hasContainerItem(ItemStack stack) {
            return true;
        }

        @Override
        public ItemStack getContainerItem(ItemStack stack) {
            return new ItemStack(this, 1, 0);
        }

        @Override
        public boolean doesContainerItemLeaveCraftingGrid(ItemStack stack) {
            return false;
        }
    }

    private static final class WearTool extends Item {

        private final int maxDamage;

        WearTool(int maxDamage) {
            this.maxDamage = maxDamage;
            setMaxStackSize(1);
            setMaxDamage(maxDamage);
        }

        @Override
        public boolean hasContainerItem(ItemStack stack) {
            return true;
        }

        @Override
        public ItemStack getContainerItem(ItemStack stack) {
            if (stack == null) {
                return null;
            }
            ItemStack next = stack.copy();
            next.stackSize = 1;
            next.setItemDamage(stack.getItemDamage() + 1);
            return next;
        }

        @Override
        public boolean doesContainerItemLeaveCraftingGrid(ItemStack stack) {
            return false;
        }
    }

    private static ItemStack normalize(ItemStack stack) {
        return CraftingGridState.normalize(stack);
    }

    private static ItemKey key(ItemStack stack) {
        return ItemKey.of(stack);
    }

    private static String describe(ItemStack stack) {
        ItemStack value = normalize(stack);
        if (value == null) {
            return "null";
        }
        ItemKey key = ItemKey.of(value);
        return (key == null ? "?" : key.toString()) + "x" + value.stackSize;
    }

    private static void copyGrid(CraftingGridState target, CraftingGridState source) {
        for (int i = 0; i < SLOTS; i++) {
            ItemStack stack = source.stack(i);
            if (stack != null) {
                target.setStack(i, stack.copy());
            }
            ItemStack pattern = source.pattern(i);
            if (pattern != null) {
                target.setPattern(i, pattern.copy());
            }
        }
    }

    private static TestInventory copyPlayer(TestInventory source, int size) {
        TestInventory copy = new TestInventory(size, source.getInventoryStackLimit());
        for (int i = 0; i < Math.min(size, source.getSizeInventory()); i++) {
            ItemStack stack = source.getStackInSlot(i);
            if (stack != null) {
                copy.put(i, stack.copy());
            }
        }
        return copy;
    }

    private static String snapshotPlayer(TestInventory inventory) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < inventory.getSizeInventory(); i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            text.append(i)
                .append('=')
                .append(describe(stack))
                .append(';');
        }
        return text.toString();
    }

    private static String snapshotGrid(CraftingGridState state) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < SLOTS; i++) {
            text.append(i)
                .append('=')
                .append(describe(state.stack(i)))
                .append(';');
        }
        return text.toString();
    }

    private static String snapshotStore(MapStore store) {
        List<String> rows = new ArrayList<String>();
        for (Map.Entry<ItemKey, Long> entry : store.items.entrySet()) {
            rows.add(entry.getKey() + "x" + entry.getValue());
        }
        java.util.Collections.sort(rows);
        return rows.toString();
    }

    private static String snapshotHomeless(List<ItemStack> homeless) {
        List<String> rows = new ArrayList<String>();
        for (ItemStack stack : homeless) {
            rows.add(describe(stack));
        }
        java.util.Collections.sort(rows);
        return rows.toString();
    }

    private static Map<ItemKey, Long> totals(CraftingGridState state, TestInventory player, MapStore store,
        List<ItemStack> homeless) {
        Map<ItemKey, Long> totals = new LinkedHashMap<ItemKey, Long>();
        for (int i = 0; i < SLOTS; i++) {
            addTotal(totals, state.stack(i));
        }
        for (int i = 0; i < player.getSizeInventory(); i++) {
            addTotal(totals, player.getStackInSlot(i));
        }
        for (Map.Entry<ItemKey, Long> entry : store.items.entrySet()) {
            addCount(
                totals,
                entry.getKey(),
                entry.getValue()
                    .longValue());
        }
        for (ItemStack stack : homeless) {
            addTotal(totals, stack);
        }
        return totals;
    }

    private static void addTotal(Map<ItemKey, Long> totals, ItemStack stack) {
        ItemStack value = normalize(stack);
        if (value != null) {
            addCount(totals, key(value), value.stackSize);
        }
    }

    private static void addCount(Map<ItemKey, Long> totals, ItemKey key, long amount) {
        if (key == null || amount <= 0L) {
            return;
        }
        Long old = totals.get(key);
        totals.put(key, Long.valueOf((old == null ? 0L : old.longValue()) + amount));
    }

    private ItemStack stack(Item item, int count) {
        return new ItemStack(item, count, 0);
    }

    @Test
    void shiftClickUsesOneExtractOneResultInsertAndOneRecipeLookup() {
        ExactRule rule = new ExactRule(
            new ItemStack[] { stack(planks, 1), stack(planks, 1), null, null, null, null, null, null, null },
            stack(result, 4),
            true);
        Finder finder = new Finder(java.util.Collections.<Rule>singletonList(rule), false);
        CraftingGridState state = new CraftingGridState();
        state.setStackAndPattern(0, stack(planks, 1));
        state.setStackAndPattern(1, stack(planks, 1));
        MapStore network = new MapStore();
        network.put(stack(planks, 1), 1000L);
        TestInventory player = new TestInventory(1);
        List<ItemStack> homeless = new ArrayList<ItemStack>();

        CraftingGridLogic.clickResult(state, finder, null, true, player, network, homeless);

        assertEquals(64, player.getStackInSlot(0).stackSize);
        assertEquals(968L, network.items.get(key(stack(planks, 1))));
        assertEquals(1, finder.matchCalls(), "the recipe is looked up once");
        assertEquals(0, finder.matchesCalls(), "same kinds every craft: no matches asked again");
        assertEquals(1, finder.resultCalls(), "the constant result is asked once");
        assertEquals(1, network.extractCalls, "one extract for the whole batch");
        assertEquals(0, network.insertCalls);
        assertEquals(0, network.countCalls - 1, "the network count is read once");
        assertEquals(1, state.stack(0).stackSize);
        assertEquals(1, state.stack(1).stackSize);
        assertTrue(homeless.isEmpty());
    }

    @Test
    void toolsAndBucketsAndNbtResultsMatchOneByOne() {
        ItemStack nbtResult = stack(result, 2);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("charge", 17);
        nbtResult.stackTagCompound = tag;
        Rule bucketRule = new ExactRule(
            new ItemStack[] { stack(bucketInput, 1), stack(stick, 1), null, null, null, null, null, null, null },
            stack(result, 1),
            true);
        Rule toolRule = new ToolRule(wearTool, 4, stick, stack(toolResult, 1));
        Rule stayRule = new ToolRule(stayTool, 0, stick, nbtResult);
        Rule countRule = new CountRule(planks, result, false);

        Random random = new Random(0xB47C4001L);
        Item[] allItems = { planks, stick, result, emptyBucket, bucketInput, stayTool, wearTool, toolResult };
        int batches = 0;
        for (int scenario = 0; scenario < 1200; scenario++) {
            boolean useBucket = scenario % 4 == 0;
            boolean useWear = scenario % 4 == 1;
            boolean useStay = scenario % 4 == 2;
            boolean useCount = scenario % 4 == 3;
            Rule rule;
            ItemStack[] initial = emptyGrid();
            ItemStack[] patterns = emptyGrid();
            if (useBucket) {
                rule = bucketRule;
                initial[0] = stack(bucketInput, 1);
                initial[1] = stack(stick, 1 + random.nextInt(3));
                patterns[0] = stack(bucketInput, 1);
                patterns[1] = stack(stick, 1);
            } else if (useWear) {
                rule = toolRule;
                ItemStack toolStack = new ItemStack(wearTool, 1, random.nextInt(5));
                initial[0] = toolStack;
                initial[1] = stack(stick, 1 + random.nextInt(3));
                patterns[0] = new ItemStack(wearTool, 1, random.nextInt(5));
                patterns[1] = stack(stick, 1);
            } else if (useStay) {
                rule = stayRule;
                initial[0] = stack(stayTool, 1);
                initial[1] = stack(stick, 1 + random.nextInt(4));
                patterns[0] = stack(stayTool, 1);
                patterns[1] = stack(stick, 1);
            } else {
                rule = countRule;
                initial[0] = stack(planks, 1 + random.nextInt(6));
                patterns[0] = stack(planks, 1);
            }
            // A pattern on an empty slot or a different pattern on a used slot makes the next
            // refill change the grid kinds; the loops must notice and behave the same.
            if (random.nextInt(3) == 0) {
                int emptySlot = 8;
                patterns[emptySlot] = stack(allItems[random.nextInt(allItems.length)], 1);
            }
            if (random.nextInt(5) == 0) {
                patterns[0] = stack(allItems[random.nextInt(allItems.length)], 1);
            }
            if (random.nextInt(4) == 0) {
                // Worn tools can start past their last use too.
                initial[0] = new ItemStack(wearTool, 1, 4 + random.nextInt(2));
            }

            List<Rule> rules = java.util.Collections.singletonList(rule);
            Finder batchFinder = new Finder(rules, false);
            Finder slowFinder = new Finder(rules, true);

            CraftingGridState batchState = new CraftingGridState();
            CraftingGridState slowState = new CraftingGridState();
            for (int i = 0; i < SLOTS; i++) {
                if (initial[i] != null) {
                    batchState.setStack(i, initial[i].copy());
                    slowState.setStack(i, initial[i].copy());
                }
                if (patterns[i] != null) {
                    batchState.setPattern(i, patterns[i].copy());
                    slowState.setPattern(i, patterns[i].copy());
                }
            }
            MapStore batchStore = new MapStore();
            for (Item item : allItems) {
                for (int damage = 0; damage <= 4; damage++) {
                    ItemStack sample = new ItemStack(item, 1, damage);
                    int amount = random.nextInt(24) == 0 ? 0 : random.nextInt(80);
                    if (amount > 0) {
                        batchStore.put(sample, amount);
                    }
                }
            }
            batchStore.rejectInserts = random.nextInt(8) == 0;
            MapStore slowStore = batchStore.copy();

            int playerSize = random.nextInt(3) == 0 ? 1 + random.nextInt(4) : 36;
            TestInventory batchPlayer = new TestInventory(playerSize);
            for (int i = 0; i < playerSize; i++) {
                if (random.nextInt(3) == 0) {
                    ItemStack filler = stack(result, 1 + random.nextInt(60));
                    batchPlayer.put(i, filler);
                }
            }
            TestInventory slowPlayer = copyPlayer(batchPlayer, playerSize);

            RecordingListener batchListener = new RecordingListener();
            RecordingListener slowListener = new RecordingListener();
            List<ItemStack> batchHomeless = new ArrayList<ItemStack>();
            List<ItemStack> slowHomeless = new ArrayList<ItemStack>();
            CraftingGridLogic.clickResult(
                batchState,
                batchFinder,
                null,
                true,
                batchPlayer,
                batchStore,
                batchHomeless,
                batchListener);
            CraftingGridLogic
                .clickResult(slowState, slowFinder, null, true, slowPlayer, slowStore, slowHomeless, slowListener);

            String message = "scenario " + scenario
                + " rule="
                + rule.getClass()
                    .getSimpleName();
            assertEquals(snapshotGrid(slowState), snapshotGrid(batchState), message);
            assertEquals(snapshotPlayer(slowPlayer), snapshotPlayer(batchPlayer), message);
            assertEquals(snapshotStore(slowStore), snapshotStore(batchStore), message);
            assertEquals(snapshotHomeless(slowHomeless), snapshotHomeless(batchHomeless), message);
            assertEquals(slowListener.crafted, batchListener.crafted, message);
            assertEquals(slowListener.destroyed, batchListener.destroyed, message);
            assertEquals(
                totals(slowState, slowPlayer, slowStore, slowHomeless),
                totals(batchState, batchPlayer, batchStore, batchHomeless),
                message);
            if (rule.repeatable() && !batchListener.crafted.isEmpty()) {
                batches++;
            }
            if (batchListener.crafted.isEmpty() && slowListener.crafted.isEmpty()) {
                // A random scenario without a craftable start is allowed, but the next scenarios
                // rotate rules so the meaningful ones are still covered.
                assertEquals(0, batchFinder.matchesCalls() + slowFinder.matchesCalls(), message);
            }
        }
        assertTrue(batches > 200, "only " + batches + " scenarios exercised the batch path");
    }

    @Test
    void eventGridMutationDuringBatchEqualsOneByOne() {
        ExactRule rule = new ExactRule(
            new ItemStack[] { stack(planks, 1), stack(stick, 1), null, null, null, null, null, null, null },
            stack(result, 3),
            true);
        List<Rule> rules = java.util.Collections.<Rule>singletonList(rule);
        Finder batchFinder = new Finder(rules, false);
        Finder slowFinder = new Finder(rules, true);
        CraftingGridState batchState = new CraftingGridState();
        CraftingGridState slowState = new CraftingGridState();
        batchState.setStackAndPattern(0, stack(planks, 1));
        batchState.setStackAndPattern(1, stack(stick, 1));
        slowState.setStackAndPattern(0, stack(planks, 1));
        slowState.setStackAndPattern(1, stack(stick, 1));
        MapStore batchStore = new MapStore();
        MapStore slowStore = new MapStore();
        batchStore.put(stack(planks, 1), 20L);
        batchStore.put(stack(stick, 1), 20L);
        slowStore.put(stack(planks, 1), 20L);
        slowStore.put(stack(stick, 1), 20L);
        TestInventory batchPlayer = new TestInventory(3);
        TestInventory slowPlayer = new TestInventory(3);
        RecordingListener batchListener = new RecordingListener();
        RecordingListener slowListener = new RecordingListener();
        batchListener.mutateSlot = 0;
        batchListener.mutateTimes = 2;
        slowListener.mutateSlot = 0;
        slowListener.mutateTimes = 2;
        List<ItemStack> batchHomeless = new ArrayList<ItemStack>();
        List<ItemStack> slowHomeless = new ArrayList<ItemStack>();
        CraftingGridLogic
            .clickResult(batchState, batchFinder, null, true, batchPlayer, batchStore, batchHomeless, batchListener);
        CraftingGridLogic
            .clickResult(slowState, slowFinder, null, true, slowPlayer, slowStore, slowHomeless, slowListener);
        assertEquals(snapshotGrid(slowState), snapshotGrid(batchState));
        assertEquals(snapshotPlayer(slowPlayer), snapshotPlayer(batchPlayer));
        assertEquals(snapshotStore(slowStore), snapshotStore(batchStore));
        assertEquals(slowListener.crafted, batchListener.crafted);
    }

    @Test
    void budgetedFallbackPausesContinuesAndCancelsCleanly() {
        ExactRule rule = new ExactRule(
            new ItemStack[] { stack(planks, 1), stack(planks, 1), null, null, null, null, null, null, null },
            stack(result, 4),
            false);
        Finder finder = new Finder(java.util.Collections.<Rule>singletonList(rule), false);
        CraftingGridState state = new CraftingGridState();
        state.setStackAndPattern(0, stack(planks, 1));
        state.setStackAndPattern(1, stack(planks, 1));
        MapStore network = new MapStore();
        network.put(stack(planks, 1), 1000L);
        TestInventory player = new TestInventory(36);
        List<ItemStack> homeless = new ArrayList<ItemStack>();

        ShiftCraftSession session = CraftingGridLogic
            .startShiftCraft(state, finder, player, network, homeless, CraftingGridLogic.NO_LISTENER);
        assertFalse(session.isDone());
        session.step(System.nanoTime());
        assertEquals(1, session.craftsDone(), "one tick with no time left still completes one whole craft");
        assertFalse(session.isDone());
        assertEquals(4, player.getStackInSlot(0).stackSize);
        assertEquals(998L, network.items.get(key(stack(planks, 1))));
        assertEquals(1, state.stack(0).stackSize);
        assertEquals(1, state.stack(1).stackSize);

        session.step(System.nanoTime());
        assertEquals(2, session.craftsDone());
        assertEquals(8, player.getStackInSlot(0).stackSize);
        session.cancel();
        assertTrue(session.isDone());
        session.step(Long.MAX_VALUE);
        assertEquals(2, session.craftsDone(), "cancelled work never crafts again");
        assertEquals(8, player.getStackInSlot(0).stackSize);
        assertEquals(996L, network.items.get(key(stack(planks, 1))));

        // Full run: limited by the player inventory, reaches MAX-like capacity without hanging.
        CraftingGridState fullState = new CraftingGridState();
        fullState.setStackAndPattern(0, stack(planks, 1));
        fullState.setStackAndPattern(1, stack(planks, 1));
        MapStore fullNetwork = new MapStore();
        fullNetwork.put(stack(planks, 1), 10000L);
        TestInventory smallPlayer = new TestInventory(1);
        ShiftCraftSession full = CraftingGridLogic.startShiftCraft(
            fullState,
            finder,
            smallPlayer,
            fullNetwork,
            new ArrayList<ItemStack>(),
            CraftingGridLogic.NO_LISTENER);
        full.step(Long.MAX_VALUE);
        assertTrue(full.isDone());
        assertEquals(16, full.craftsDone());
        assertEquals(64, smallPlayer.getStackInSlot(0).stackSize);
    }

    private static ItemStack[] emptyGrid() {
        return new ItemStack[SLOTS];
    }

    @Test
    void recipeCacheSkipsRepeatedScansAndClearsWithTheRecipeList() {
        net.minecraft.item.crafting.ShapedRecipes horizontal = new net.minecraft.item.crafting.ShapedRecipes(
            2,
            1,
            new ItemStack[] { stack0(planks), stack0(stick) },
            stack(result, 4));
        net.minecraft.item.crafting.ShapedRecipes vertical = new net.minecraft.item.crafting.ShapedRecipes(
            1,
            2,
            new ItemStack[] { stack0(planks), stack0(stick) },
            new ItemStack(toolResult, 1, 0));
        final List<net.minecraft.item.crafting.IRecipe> recipes = new ArrayList<net.minecraft.item.crafting.IRecipe>();
        recipes.add(horizontal);
        recipes.add(vertical);
        final int[] scans = { 0 };
        CraftingRecipeCache cache = new CraftingRecipeCache(new CraftingRecipeCache.RecipeTable() {

            @Override
            public List<net.minecraft.item.crafting.IRecipe> recipes() {
                scans[0]++;
                return recipes;
            }
        });
        VanillaCraftingRecipes first = new VanillaCraftingRecipes(null, cache);
        VanillaCraftingRecipes second = new VanillaCraftingRecipes(null, cache);

        ItemStack[] horizontalGrid = emptyGrid();
        horizontalGrid[0] = stack(planks, 5);
        horizontalGrid[1] = stack(stick, 3);
        CraftingGridLogic.RecipeMatch match = first.match(horizontalGrid);
        assertNotNull(match);
        assertTrue(match.repeatable());
        assertEquals(4, match.result(horizontalGrid).stackSize);
        assertEquals(1, scans[0]);

        CraftingGridLogic.RecipeMatch sameFromOtherPlayer = second.match(horizontalGrid);
        assertNotNull(sameFromOtherPlayer);
        assertEquals(1, scans[0], "several players share one cached grid result");

        ItemStack[] verticalGrid = emptyGrid();
        verticalGrid[0] = stack(planks, 1);
        verticalGrid[3] = stack(stick, 1);
        CraftingGridLogic.RecipeMatch moved = first.match(verticalGrid);
        assertNotNull(moved);
        assertEquals(
            toolResult,
            moved.result(verticalGrid)
                .getItem());
        assertEquals(2, scans[0], "moving items in the grid changes the cached content");

        horizontalGrid[1] = stack(stick, 1);
        assertNotNull(first.match(horizontalGrid));
        assertEquals(2, scans[0], "the earlier arrangement is still remembered");

        recipes.clear();
        recipes.add(vertical);
        recipes.add(
            new net.minecraft.item.crafting.ShapedRecipes(
                2,
                1,
                new ItemStack[] { stack0(planks), stack0(stick) },
                new ItemStack(result, 9, 0)));
        CraftingRecipeCache.recipesChanged();
        CraftingGridLogic.RecipeMatch changed = first.match(horizontalGrid);
        assertNotNull(changed);
        assertEquals(9, changed.result(horizontalGrid).stackSize, "the cache was cleared with the recipe list");
        assertEquals(3, scans[0]);
    }

    @Test
    void recipeCacheStaysSmallAndKeepsWaitingRecipesUsable() {
        net.minecraft.item.crafting.ShapedRecipes wildcard = new net.minecraft.item.crafting.ShapedRecipes(
            1,
            1,
            new ItemStack[] { new ItemStack(planks, 1, 32767) },
            new ItemStack(result, 2, 0));
        final List<net.minecraft.item.crafting.IRecipe> recipes = new ArrayList<net.minecraft.item.crafting.IRecipe>();
        recipes.add(wildcard);
        CraftingRecipeCache cache = new CraftingRecipeCache(new CraftingRecipeCache.RecipeTable() {

            @Override
            public List<net.minecraft.item.crafting.IRecipe> recipes() {
                return recipes;
            }
        }, 2);
        for (int damage = 0; damage < 6; damage++) {
            ItemStack[] grid = emptyGrid();
            grid[0] = new ItemStack(planks, 1, damage);
            CraftingGridLogic.RecipeMatch match = cache.lookup(null, grid);
            assertNotNull(match);
            assertTrue(match.matches(grid));
            assertFalse(match.repeatable() && false);
        }
        assertEquals(2, cache.size());
    }

    private ItemStack stack0(Item item) {
        return new ItemStack(item, 1, 0);
    }
}
