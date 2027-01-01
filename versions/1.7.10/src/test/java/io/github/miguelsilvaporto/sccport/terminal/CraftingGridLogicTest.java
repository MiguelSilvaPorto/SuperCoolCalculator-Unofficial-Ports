package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;

class CraftingGridLogicTest {

    private final Item planks = new Item().setMaxStackSize(64);
    private final Item stick = new Item().setMaxStackSize(64);
    private final Item result = new Item().setMaxStackSize(64);
    private final Item bucket = new Item().setMaxStackSize(1);
    private final Item bucketInput = new BucketItem(bucket);
    private final Item bucketResult = new Item().setMaxStackSize(64);
    private final Item tool = new StayTool();
    private final Item toolResult = new Item().setMaxStackSize(64);

    private final CraftingGridLogic.RecipeFinder recipes = new CraftingGridLogic.RecipeFinder() {

        @Override
        public ItemStack result(ItemStack[] grid) {
            if (grid[0] == null || grid[1] == null) {
                return null;
            }
            Item first = grid[0].getItem();
            Item second = grid[1].getItem();
            if (first == bucketInput && second == stick) {
                return new ItemStack(bucketResult, 1, 0);
            }
            if (first == tool && second == stick) {
                return new ItemStack(toolResult, 1, 0);
            }
            if (first == planks && second == planks) {
                return new ItemStack(result, 4, 0);
            }
            if (first == planks && second == null) {
                return new ItemStack(result, 4, 0);
            }
            return null;
        }
    };

    private CraftingGridLogic.RecipeFinder singlePlankRecipe() {
        return new CraftingGridLogic.RecipeFinder() {

            @Override
            public ItemStack result(ItemStack[] grid) {
                if (grid[0] != null && grid[0].getItem() == planks && grid[1] == null) {
                    return new ItemStack(result, 4, 0);
                }
                return null;
            }
        };
    }

    private CraftingGridLogic.RecipeFinder repeatableSinglePlankRecipe() {
        return new CraftingGridLogic.RecipeFinder() {

            @Override
            public ItemStack result(ItemStack[] grid) {
                if (grid[0] != null && grid[0].getItem() == planks && grid[1] == null) {
                    return new ItemStack(result, 4, 0);
                }
                return null;
            }

            @Override
            public CraftingGridLogic.RecipeMatch match(ItemStack[] grid) {
                if (grid[0] == null || grid[0].getItem() != planks || grid[1] != null) {
                    return null;
                }
                return new CraftingGridLogic.RecipeMatch() {

                    @Override
                    public ItemStack result(ItemStack[] g) {
                        return new ItemStack(result, 4, 0);
                    }

                    @Override
                    public boolean repeatable() {
                        return true;
                    }
                };
            }
        };
    }

    private static final class StayTool extends Item {

        private StayTool() {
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

    private static final class BucketItem extends Item {

        private final Item container;

        private BucketItem(Item container) {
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

    private static final class FakeStore implements ItemStore {

        private final Map<ItemKey, Long> items = new LinkedHashMap<ItemKey, Long>();
        private boolean rejectAll;

        FakeStore put(Item item, int count) {
            ItemStack stack = new ItemStack(item, count, 0);
            ItemKey key = ItemKey.of(stack);
            Long old = items.get(key);
            items.put(key, Long.valueOf((old == null ? 0L : old.longValue()) + count));
            return this;
        }

        FakeStore rejectAll() {
            rejectAll = true;
            return this;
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
            if (input == null || input.getItem() == null || input.stackSize <= 0) {
                return null;
            }
            if (rejectAll) {
                return input.copy();
            }
            ItemKey key = ItemKey.of(input);
            if (key == null) {
                return input.copy();
            }
            if (!simulate) {
                Long old = items.get(key);
                items.put(key, Long.valueOf((old == null ? 0L : old.longValue()) + input.stackSize));
            }
            return null;
        }

        @Override
        public ItemStack extract(ItemKey key, int amount, boolean simulate) {
            Long available = items.get(key);
            if (key == null || available == null || available.longValue() <= 0L || amount <= 0) {
                return null;
            }
            int taken = (int) Math.min(available.longValue(), amount);
            if (!simulate) {
                long left = available.longValue() - taken;
                if (left <= 0) {
                    items.remove(key);
                } else {
                    items.put(key, Long.valueOf(left));
                }
            }
            return key.toStack(taken);
        }
    }

    private static int countItem(Iterable<ItemStack> stacks, Item wanted) {
        int total = 0;
        for (ItemStack stack : stacks) {
            if (stack != null && stack.getItem() == wanted) {
                total += stack.stackSize;
            }
        }
        return total;
    }

    private static List<ItemStack> collect(CraftingGridState state, TestInventory player, ItemStack cursor,
        ItemStore network) {
        List<ItemStack> all = new ArrayList<ItemStack>();
        for (int slot = 0; slot < CraftingGridState.SLOTS; slot++) {
            if (state.stack(slot) != null) {
                all.add(state.stack(slot));
            }
        }
        for (int slot = 0; slot < player.getSizeInventory(); slot++) {
            if (player.getStackInSlot(slot) != null) {
                all.add(player.getStackInSlot(slot));
            }
        }
        if (cursor != null) {
            all.add(cursor);
        }
        if (network != null) {
            for (Map.Entry<ItemKey, Long> entry : network.list()
                .entrySet()) {
                int left = (int) Math.min(
                    Integer.MAX_VALUE,
                    entry.getValue()
                        .longValue());
                all.add(
                    entry.getKey()
                        .toStack(left));
            }
        }
        return all;
    }

    @Test
    void draggingDividesTheHeldStackAndLosesNothing() {
        CraftingGridState state = new CraftingGridState();
        ItemStack rest = CraftingGridLogic.spread(state, new ItemStack(planks, 11, 0), 0x1B, 0);
        assertEquals(3, rest.stackSize);
        for (int slot : new int[] { 0, 1, 3, 4 }) {
            assertEquals(2, state.stack(slot).stackSize);
        }
        assertNull(state.stack(2));

        rest = CraftingGridLogic.spread(state, rest, 0x103, 1);
        assertNull(rest);
        assertEquals(3, state.stack(0).stackSize);
        assertEquals(3, state.stack(1).stackSize);
        assertEquals(1, state.stack(8).stackSize);

        rest = CraftingGridLogic.spread(state, new ItemStack(stick, 2, 0), 0x07, 1);
        assertEquals(1, rest.stackSize, "only the empty one of the three takes a stick");
        assertEquals(1, state.stack(2).stackSize);
        assertEquals(3, state.stack(0).stackSize);
    }

    /** From play: six planks drawn over six slots beside a stick. */
    @Test
    void theDragIsShownAsItWillEndAndChangesNothingYet() {
        ItemStack[] slots = new ItemStack[9];
        ItemStack kept = new ItemStack(stick, 1, 0);
        slots[5] = kept;
        ItemStack held = new ItemStack(planks, 6, 0);
        int chosen = 1 | 1 << 1 | 1 << 3 | 1 << 4 | 1 << 6 | 1 << 7;
        assertNull(CraftingGridLogic.previewSpread(slots, held, chosen, 0));
        for (int slot : new int[] { 0, 1, 3, 4, 6, 7 }) {
            assertEquals(1, slots[slot].stackSize);
        }
        assertNull(slots[2]);
        assertEquals(1, slots[5].stackSize);
        assertEquals(6, held.stackSize);
        assertEquals(1, kept.stackSize);
    }

    @Test
    void gridClicksMoveStacksWithoutCopying() {
        CraftingGridState state = new CraftingGridState();
        TestInventory player = new TestInventory(36);
        FakeStore network = new FakeStore();

        ItemStack cursor = new ItemStack(planks, 5, 0);
        cursor = CraftingGridLogic.clickGridSlot(state, cursor, 0, 1, false, player, network);
        assertNotNull(cursor);
        assertEquals(4, cursor.stackSize);
        assertEquals(1, state.stack(0).stackSize);
        assertEquals(ItemKey.of(new ItemStack(planks, 1, 0)), state.patternKey(0));

        cursor = CraftingGridLogic.clickGridSlot(state, cursor, 0, 0, false, player, network);
        assertNull(cursor);
        assertEquals(5, state.stack(0).stackSize);

        cursor = CraftingGridLogic.clickGridSlot(state, null, 0, 1, false, player, network);
        assertEquals(3, cursor.stackSize);
        assertEquals(2, state.stack(0).stackSize);

        ItemStack other = new ItemStack(stick, 2, 0);
        cursor = CraftingGridLogic.clickGridSlot(state, other, 0, 0, false, player, network);
        assertEquals(planks, cursor.getItem());
        assertEquals(2, cursor.stackSize);
        assertEquals(
            stick,
            state.stack(0)
                .getItem());

        cursor = CraftingGridLogic.clickGridSlot(state, cursor, 0, 0, false, player, network);
        assertEquals(stick, cursor.getItem());
        assertEquals(
            planks,
            state.stack(0)
                .getItem());
    }

    @Test
    void shiftClickMovesGridStackIntoPlayerInventory() {
        CraftingGridState state = new CraftingGridState();
        state.setStackAndPattern(3, new ItemStack(planks, 8, 0));
        TestInventory player = new TestInventory(36);
        CraftingGridLogic.clickGridSlot(state, null, 3, 0, true, player, null);
        assertNull(state.stack(3));
        assertEquals(8, player.getStackInSlot(0).stackSize);
    }

    @Test
    void refillPullsRememberedPatternFromNetwork() {
        CraftingGridState state = new CraftingGridState();
        state.setPattern(2, new ItemStack(stick, 1, 0));
        FakeStore network = new FakeStore().put(stick, 10);
        CraftingGridLogic.refillFromNetwork(state, network);
        assertEquals(1, state.stack(2).stackSize);
        assertEquals(9L, network.count(ItemKey.of(new ItemStack(stick, 1, 0))));
        CraftingGridLogic.refillFromNetwork(state, network);
        assertEquals(1, state.stack(2).stackSize, "occupied slot is left alone");
        assertEquals(9L, network.count(ItemKey.of(new ItemStack(stick, 1, 0))));
    }

    @Test
    void resultClicksConsumeRefillAndPreserveBuckets() {
        CraftingGridState state = new CraftingGridState();
        state.setStackAndPattern(0, new ItemStack(bucketInput, 1, 0));
        state.setStackAndPattern(1, new ItemStack(stick, 1, 0));
        FakeStore network = new FakeStore().put(bucketInput, 8)
            .put(stick, 8);
        TestInventory player = new TestInventory(36);
        List<ItemStack> homeless = new ArrayList<ItemStack>();

        ItemStack cursor = CraftingGridLogic.clickResult(state, recipes, null, false, player, network, homeless);
        assertNotNull(cursor);
        assertEquals(bucketResult, cursor.getItem());
        assertEquals(1, cursor.stackSize);
        assertTrue(homeless.isEmpty());
        assertEquals(1, countItem(java.util.Collections.singletonList(player.getStackInSlot(0)), bucket));
        assertEquals(7L, network.count(ItemKey.of(new ItemStack(bucketInput, 1, 0))));
        assertEquals(7L, network.count(ItemKey.of(new ItemStack(stick, 1, 0))));
        assertEquals(1, state.stack(0).stackSize);
        assertEquals(1, state.stack(1).stackSize);

        cursor = CraftingGridLogic.clickResult(state, recipes, cursor, false, player, network, homeless);
        assertEquals(2, cursor.stackSize);
        assertEquals(2, countItem(java.util.Arrays.asList(player.getStackInSlot(0), player.getStackInSlot(1)), bucket));
        assertEquals(6L, network.count(ItemKey.of(new ItemStack(bucketInput, 1, 0))));
        assertEquals(6L, network.count(ItemKey.of(new ItemStack(stick, 1, 0))));
        assertTrue(homeless.isEmpty());
        assertEquals(2, finalGridCount(state));
    }

    @Test
    void resultClickDoesNotUseAResultWhenTheCursorHasAnotherItem() {
        CraftingGridState state = new CraftingGridState();
        state.setStackAndPattern(0, new ItemStack(planks, 1, 0));
        state.setStackAndPattern(1, new ItemStack(planks, 1, 0));
        CraftingGridLogic.clickResult(
            state,
            recipes,
            new ItemStack(stick, 1, 0),
            false,
            new TestInventory(36),
            null,
            new ArrayList<ItemStack>());
        assertEquals(1, state.stack(0).stackSize, "no craft happened");
        assertEquals(1, state.stack(1).stackSize);
    }

    @Test
    void toolsThatStayInTheGridAreNotDuplicated() {
        CraftingGridState state = new CraftingGridState();
        state.setStackAndPattern(0, new ItemStack(tool, 1, 0));
        state.setStackAndPattern(1, new ItemStack(stick, 1, 0));
        FakeStore network = new FakeStore().put(stick, 4);
        TestInventory player = new TestInventory(36);
        ItemStack cursor = CraftingGridLogic.clickResult(state, recipes, null, false, player, network, null);
        assertEquals(toolResult, cursor.getItem());
        assertEquals(
            tool,
            state.stack(0)
                .getItem());
        assertEquals(1, state.stack(0).stackSize);
        assertEquals(1, countItem(java.util.Collections.singletonList(state.stack(0)), tool));
        assertEquals(3L, network.count(ItemKey.of(new ItemStack(stick, 1, 0))));
        assertEquals(1, state.stack(1).stackSize);
    }

    @Test
    void fullInventoryKeepsBucketInTheEmptiedGridSlot() {
        CraftingGridState state = new CraftingGridState();
        state.setStackAndPattern(0, new ItemStack(bucketInput, 1, 0));
        state.setStackAndPattern(1, new ItemStack(stick, 1, 0));
        FakeStore network = new FakeStore();
        TestInventory player = new TestInventory(1);
        player.put(0, new ItemStack(new Item().setMaxStackSize(64), 64, 0));
        ItemStack cursor = CraftingGridLogic.clickResult(state, recipes, null, false, player, network, null);
        assertEquals(bucketResult, cursor.getItem());
        assertEquals(
            bucket,
            state.stack(0)
                .getItem(),
            "bucket could not leave so it stays in the grid");
        assertNull(state.stack(1));
    }

    @Test
    void shiftClickCraftsOnlyAsManyAsFitInTheInventory() {
        CraftingGridState state = new CraftingGridState();
        state.setStackAndPattern(0, new ItemStack(planks, 1, 0));
        FakeStore network = new FakeStore().put(planks, 20);
        TestInventory player = new TestInventory(1);
        List<ItemStack> homeless = new ArrayList<ItemStack>();
        CraftingGridLogic.clickResult(state, singlePlankRecipe(), null, true, player, network, homeless);
        assertEquals(64, player.getStackInSlot(0).stackSize);
        assertEquals(16, player.getStackInSlot(0).stackSize / 4);
        assertEquals(4L, network.count(ItemKey.of(new ItemStack(planks, 1, 0))), "16 crafts consumed 16 planks");
        assertEquals(1, state.stack(0).stackSize);
        assertTrue(homeless.isEmpty());
        assertEquals(64, countItem(java.util.Arrays.asList(player.getStackInSlot(0)), result));
    }

    @Test
    void shiftClickThatUsesEverythingLeavesTheGridEmptyAndKeepsItsPattern() {
        CraftingGridState state = new CraftingGridState();
        state.setStackAndPattern(0, new ItemStack(planks, 1, 0));
        FakeStore network = new FakeStore().put(planks, 15);
        TestInventory player = new TestInventory(36);
        List<ItemStack> homeless = new ArrayList<ItemStack>();
        CraftingGridLogic.clickResult(state, repeatableSinglePlankRecipe(), null, true, player, network, homeless);
        assertNull(state.stack(0), "the grid is empty after the last craft");
        assertEquals(ItemKey.of(new ItemStack(planks, 1, 0)), state.patternKey(0), "the pattern stays");
        assertEquals(0L, network.count(ItemKey.of(new ItemStack(planks, 1, 0))));
        assertEquals(64, countItem(java.util.Arrays.asList(player.getStackInSlot(0)), result));
        assertTrue(homeless.isEmpty());
    }

    @Test
    void shiftClickThatStopsInTheMiddleLeavesTheGridFilledFromTheNetwork() {
        CraftingGridState state = new CraftingGridState();
        state.setStackAndPattern(0, new ItemStack(planks, 1, 0));
        FakeStore network = new FakeStore().put(planks, 100);
        TestInventory player = new TestInventory(1);
        player.put(0, new ItemStack(result, 56, 0));
        List<ItemStack> homeless = new ArrayList<ItemStack>();
        CraftingGridLogic.clickResult(state, repeatableSinglePlankRecipe(), null, true, player, network, homeless);
        assertEquals(64, player.getStackInSlot(0).stackSize);
        assertEquals(
            planks,
            state.stack(0)
                .getItem(),
            "the emptied grid slot is filled again from the network");
        assertEquals(1, state.stack(0).stackSize);
        assertEquals(ItemKey.of(new ItemStack(planks, 1, 0)), state.patternKey(0));
        assertEquals(98L, network.count(ItemKey.of(new ItemStack(planks, 1, 0))));
        assertTrue(homeless.isEmpty());
    }

    @Test
    void shiftClickWithFullInventoryLeavesTheGridAndPatternUntouched() {
        CraftingGridState state = new CraftingGridState();
        state.setStackAndPattern(0, new ItemStack(planks, 1, 0));
        FakeStore network = new FakeStore().put(planks, 20);
        TestInventory player = new TestInventory(1);
        player.put(0, new ItemStack(result, 64, 0));
        List<ItemStack> homeless = new ArrayList<ItemStack>();
        CraftingGridLogic.clickResult(state, repeatableSinglePlankRecipe(), null, true, player, network, homeless);
        assertEquals(64, player.getStackInSlot(0).stackSize);
        assertEquals(1, state.stack(0).stackSize, "no craft is possible with a full inventory");
        assertEquals(ItemKey.of(new ItemStack(planks, 1, 0)), state.patternKey(0));
        assertEquals(20L, network.count(ItemKey.of(new ItemStack(planks, 1, 0))));
        assertTrue(homeless.isEmpty());
    }

    @Test
    void shiftClickWithFullNetworkKeepsReturnedIngredientsInTheGridNotTheInventory() {
        final CraftingGridState state = new CraftingGridState();
        state.setStackAndPattern(0, new ItemStack(planks, 1, 0));
        FakeStore network = new FakeStore().put(planks, 10)
            .rejectAll();
        TestInventory player = new TestInventory(36);
        final boolean[] cleared = { false };
        CraftingGridLogic.CraftListener listener = new CraftingGridLogic.CraftListener() {

            @Override
            public void crafted(ItemStack crafted, net.minecraft.inventory.IInventory matrix) {
                if (!cleared[0]) {
                    cleared[0] = true;
                    matrix.setInventorySlotContents(0, null);
                }
            }
        };
        List<ItemStack> homeless = new ArrayList<ItemStack>();
        CraftingGridLogic
            .clickResult(state, repeatableSinglePlankRecipe(), null, true, player, network, homeless, listener);
        assertEquals(0L, network.count(ItemKey.of(new ItemStack(planks, 1, 0))));
        int resultCount = 0;
        int plankCount = 0;
        for (int slot = 0; slot < player.getSizeInventory(); slot++) {
            ItemStack stack = player.getStackInSlot(slot);
            if (stack != null) {
                if (stack.getItem() == result) {
                    resultCount += stack.stackSize;
                } else if (stack.getItem() == planks) {
                    plankCount += stack.stackSize;
                }
            }
        }
        assertEquals(40, resultCount, "all ten planks became results");
        assertEquals(0, plankCount, "returned ingredients never went into the inventory while the grid had room");
        assertNull(state.stack(0));
        assertEquals(ItemKey.of(new ItemStack(planks, 1, 0)), state.patternKey(0));
        assertTrue(homeless.isEmpty());
    }

    @Test
    void shiftClickDoesNotCraftWhenOnlyPartOfTheResultFits() {
        CraftingGridState state = new CraftingGridState();
        state.setStackAndPattern(0, new ItemStack(planks, 1, 0));
        FakeStore network = new FakeStore().put(planks, 20);
        TestInventory player = new TestInventory(1);
        player.put(0, new ItemStack(result, 62, 0));
        List<ItemStack> homeless = new ArrayList<ItemStack>();
        CraftingGridLogic.clickResult(state, singlePlankRecipe(), null, true, player, network, homeless);
        assertEquals(62, player.getStackInSlot(0).stackSize);
        assertEquals(20L, network.count(ItemKey.of(new ItemStack(planks, 1, 0))));
        assertEquals(1, state.stack(0).stackSize);
        assertTrue(homeless.isEmpty(), "a partial result must not create dropped leftovers");
    }

    @Test
    void clearMovesGridBackToNetworkAndForgetsPatterns() {
        CraftingGridState state = new CraftingGridState();
        state.setStackAndPattern(0, new ItemStack(planks, 5, 0));
        state.setStackAndPattern(1, new ItemStack(stick, 2, 0));
        FakeStore network = new FakeStore();
        List<ItemStack> homeless = new ArrayList<ItemStack>();
        CraftingGridLogic.clearToNetwork(state, network, new TestInventory(36), homeless);
        assertNull(state.stack(0));
        assertNull(state.stack(1));
        assertTrue(state.revision() > 0);
        assertTrue(state.stack(0) == null && state.stack(1) == null);
        assertEquals(5L, network.count(ItemKey.of(new ItemStack(planks, 1, 0))));
        assertEquals(2L, network.count(ItemKey.of(new ItemStack(stick, 1, 0))));
        assertTrue(state.patternKey(0) == null && state.patternKey(1) == null);
        assertTrue(homeless.isEmpty());
    }

    @Test
    void clearOverflowGoesToPlayerThenStaysInGridWithoutLoss() {
        CraftingGridState state = new CraftingGridState();
        state.setStackAndPattern(0, new ItemStack(planks, 5, 0));
        state.setStackAndPattern(1, new ItemStack(stick, 2, 0));
        FakeStore fullNetwork = new FakeStore().rejectAll();
        TestInventory player = new TestInventory(1);
        List<ItemStack> homeless = new ArrayList<ItemStack>();
        CraftingGridLogic.clearToNetwork(state, fullNetwork, player, homeless);
        assertEquals(5, player.getStackInSlot(0).stackSize);
        assertEquals(
            stick,
            state.stack(1)
                .getItem());
        assertEquals(2, state.stack(1).stackSize);
        assertTrue(homeless.isEmpty());
    }

    @Test
    void recipeTransferStoresPatternsAndTakesOneFromNetwork() {
        CraftingGridState state = new CraftingGridState();
        state.setStackAndPattern(0, new ItemStack(stick, 3, 0));
        FakeStore network = new FakeStore().put(planks, 6)
            .put(bucket, 2);
        ItemStack[] targets = new ItemStack[9];
        targets[0] = new ItemStack(planks, 5, 0);
        targets[4] = new ItemStack(bucket, 1, 0);
        targets[8] = new ItemStack(result, 1, 0);
        List<ItemStack> homeless = new ArrayList<ItemStack>();
        CraftingGridLogic.applyRecipeTransfer(state, targets, network, new TestInventory(36), homeless);
        assertEquals(1, state.stack(0).stackSize);
        assertEquals(
            planks,
            state.stack(0)
                .getItem());
        assertEquals(1, state.stack(4).stackSize);
        assertEquals(
            bucket,
            state.stack(4)
                .getItem());
        assertNull(state.stack(8), "missing ingredient leaves pattern set but no stack");
        assertEquals(ItemKey.of(new ItemStack(result, 1, 0)), state.patternKey(8));
        assertEquals(5L, network.count(ItemKey.of(new ItemStack(planks, 1, 0))), "old stick plus transfer");
        assertEquals(1L, network.count(ItemKey.of(new ItemStack(bucket, 1, 0))));
        assertEquals(3L, network.count(ItemKey.of(new ItemStack(stick, 1, 0))));
        assertTrue(homeless.isEmpty());
    }

    private static int finalGridCount(CraftingGridState state) {
        return state.countItems();
    }
}
