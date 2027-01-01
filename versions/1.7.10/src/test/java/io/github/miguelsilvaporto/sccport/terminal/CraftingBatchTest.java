package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.item.crafting.ShapelessRecipes;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;

/**
 * A shift click must end exactly like crafting one by one. {@link OneByOne} is the loop this mod
 * had before the crafts were grouped, written down again here with a plain search through the
 * recipe list, so the test does not compare the new code with itself.
 */
class CraftingBatchTest {

    private static final int SLOTS = CraftingGridState.SLOTS;

    private final Item planks = new Item().setMaxStackSize(64);
    private final Item stick = new Item().setMaxStackSize(64);
    private final Item pearl = new Item().setMaxStackSize(16);
    private final Item board = new Item().setMaxStackSize(64);
    private final Item emptyBucket = new Item().setMaxStackSize(16);
    private final Item milk = new Leaving(emptyBucket, true).setMaxStackSize(1);
    private final Item stackedMilk = new Leaving(emptyBucket, true).setMaxStackSize(64);
    private final Item mould = new Leaving(null, false).setMaxStackSize(64);
    private final Item hammer = new Wearing().setMaxStackSize(1)
        .setMaxDamage(6);
    private final Item cake = new Item().setMaxStackSize(1);
    private final Item battery = new Item().setMaxStackSize(16);
    private final Item[] all = { planks, stick, pearl, board, emptyBucket, milk, stackedMilk, mould, hammer, cake,
        battery };
    private final List<IRecipe> recipes = new ArrayList<IRecipe>();

    CraftingBatchTest() {
        recipes.add(shaped(1, 2, one(stick, 4), one(planks, 1), one(planks, 1)));
        recipes.add(shaped(2, 2, one(board, 1), one(planks, 1), one(planks, 1), one(planks, 1), one(planks, 1)));
        recipes.add(shaped(3, 1, tagged(one(pearl, 3), "made", 1), one(stick, 1), one(board, 1), one(stick, 1)));
        recipes.add(shapeless(one(cake, 1), one(milk, 1), one(stick, 1), one(milk, 1)));
        recipes.add(shapeless(one(board, 5), one(stackedMilk, 1), one(planks, 1)));
        recipes.add(shapeless(one(stick, 7), one(mould, 1), one(pearl, 1)));
        // Before the hammer recipe and only for a hammer at its last use: a tool that wears out
        // must find it, although the grid began with the other recipe.
        recipes.add(new LastUse());
        recipes.add(shapeless(one(board, 9), new ItemStack(hammer, 1, 32767), one(planks, 1)));
        // A lone item left over in the grid is a recipe of its own.
        recipes.add(shapeless(one(planks, 4), one(board, 1)));
        recipes.add(new Charging());
    }

    // --- other mods' items and recipes -------------------------------------------------------

    /** Leaves another item behind, or itself when there is none. */
    private static final class Leaving extends Item {

        private final Item container;
        private final boolean leavesGrid;

        Leaving(Item container, boolean leavesGrid) {
            this.container = container;
            this.leavesGrid = leavesGrid;
        }

        @Override
        public boolean hasContainerItem(ItemStack stack) {
            return true;
        }

        @Override
        public ItemStack getContainerItem(ItemStack stack) {
            return new ItemStack(container == null ? this : container, 1, 0);
        }

        @Override
        public boolean doesContainerItemLeaveCraftingGrid(ItemStack stack) {
            return leavesGrid;
        }
    }

    /** A tool that wears out in the grid. */
    private static final class Wearing extends Item {

        @Override
        public boolean hasContainerItem(ItemStack stack) {
            return true;
        }

        @Override
        public ItemStack getContainerItem(ItemStack stack) {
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

    private final class LastUse implements IRecipe {

        @Override
        public boolean matches(InventoryCrafting matrix, World world) {
            Map<Item, Integer> items = items(matrix);
            if (items.size() != 2 || !items.containsKey(planks) || total(items) != 2) {
                return false;
            }
            for (int i = 0; i < 9; i++) {
                ItemStack stack = matrix.getStackInSlot(i);
                if (stack != null && stack.getItem() == hammer) {
                    return stack.getItemDamage() == 6;
                }
            }
            return false;
        }

        @Override
        public ItemStack getCraftingResult(InventoryCrafting matrix) {
            return tagged(one(board, 2), "splintered", 1);
        }

        @Override
        public int getRecipeSize() {
            return 2;
        }

        @Override
        public ItemStack getRecipeOutput() {
            return one(board, 2);
        }
    }

    /** The result keeps the charge of the ingredient and depends on the pieces in the slot. */
    private final class Charging implements IRecipe {

        @Override
        public boolean matches(InventoryCrafting matrix, World world) {
            Map<Item, Integer> items = items(matrix);
            return items.size() == 2 && items.containsKey(battery) && items.containsKey(stick) && total(items) == 2;
        }

        @Override
        public ItemStack getCraftingResult(InventoryCrafting matrix) {
            for (int i = 0; i < 9; i++) {
                ItemStack stack = matrix.getStackInSlot(i);
                if (stack != null && stack.getItem() == battery) {
                    int charge = stack.hasTagCompound() ? stack.getTagCompound()
                        .getInteger("charge") : 0;
                    return tagged(one(battery, 1), "charge", charge + 1 + stack.stackSize % 2);
                }
            }
            return null;
        }

        @Override
        public int getRecipeSize() {
            return 2;
        }

        @Override
        public ItemStack getRecipeOutput() {
            return one(battery, 1);
        }
    }

    private static Map<Item, Integer> items(InventoryCrafting matrix) {
        Map<Item, Integer> items = new IdentityHashMap<Item, Integer>();
        for (int i = 0; i < 9; i++) {
            ItemStack stack = matrix.getStackInSlot(i);
            if (stack != null) {
                Integer old = items.get(stack.getItem());
                items.put(stack.getItem(), Integer.valueOf(old == null ? 1 : old.intValue() + 1));
            }
        }
        return items;
    }

    private static int total(Map<Item, Integer> items) {
        int total = 0;
        for (Integer count : items.values()) {
            total += count.intValue();
        }
        return total;
    }

    private static ItemStack one(Item item, int count) {
        return new ItemStack(item, count, 0);
    }

    private static ItemStack tagged(ItemStack stack, String name, int value) {
        stack.stackTagCompound = new NBTTagCompound();
        stack.stackTagCompound.setInteger(name, value);
        return stack;
    }

    private static IRecipe shaped(int width, int height, ItemStack result, ItemStack... inputs) {
        return new ShapedRecipes(width, height, inputs, result);
    }

    private static IRecipe shapeless(ItemStack result, ItemStack... inputs) {
        return new ShapelessRecipes(result, new ArrayList<ItemStack>(Arrays.asList(inputs)));
    }

    // --- the loop from before ------------------------------------------------------------------

    private static ItemStack search(List<IRecipe> recipes, ItemStack[] grid) {
        InventoryCrafting matrix = CraftingGridLogic.matrixOf(grid);
        ItemStack first = null;
        ItemStack second = null;
        int count = 0;
        for (ItemStack stack : grid) {
            if (stack != null) {
                if (count == 0) {
                    first = stack;
                } else if (count == 1) {
                    second = stack;
                }
                count++;
            }
        }
        if (count == 0) {
            return null;
        }
        if (count == 2 && first.getItem() == second.getItem()
            && first.stackSize == 1
            && second.stackSize == 1
            && first.getItem()
                .isRepairable()) {
            int max = first.getMaxDamage();
            int left = max - first.getItemDamage() + max - second.getItemDamage() + max * 5 / 100;
            return new ItemStack(first.getItem(), 1, Math.max(0, max - left));
        }
        for (IRecipe recipe : recipes) {
            if (recipe.matches(matrix, null)) {
                return recipe.getCraftingResult(matrix);
            }
        }
        return null;
    }

    /** The crafting loop of this mod before crafts were grouped, with the event where a table has it. */
    private static final class OneByOne {

        private final World2 world;
        private final List<IRecipe> recipes;

        OneByOne(World2 world, List<IRecipe> recipes) {
            this.world = world;
            this.recipes = recipes;
        }

        private ItemStack toPlayer(ItemStack stack) {
            return CraftingGridState
                .normalize(StorageLogic.insert(Collections.singletonList(world.player), stack.copy(), false));
        }

        private void preserve(ItemStack leftover) {
            ItemStack rest = toPlayer(leftover);
            if (rest != null) {
                rest = CraftingGridState.normalize(world.store.insert(rest, false));
            }
            for (int slot = 0; slot < SLOTS && rest != null; slot++) {
                if (world.state.stack(slot) == null) {
                    world.state.setStack(slot, rest);
                    rest = null;
                }
            }
            if (rest != null) {
                world.homeless.add(rest);
            }
        }

        void run() {
            for (int crafts = 0; crafts < CraftingGridLogic.MAX_SHIFT_CRAFTS; crafts++) {
                ItemStack result = search(recipes, world.state.snapshotGrid());
                if (result == null) {
                    return;
                }
                result = result.copy();
                if (StorageLogic.insert(Collections.singletonList(world.player), result.copy(), true) != null) {
                    return;
                }
                InventoryCrafting matrix = CraftingGridLogic.matrixOf(world.state.snapshotGrid());
                world.crafted(result, matrix);
                for (int slot = 0; slot < SLOTS; slot++) {
                    world.state.setStack(slot, matrix.getStackInSlot(slot));
                }
                for (int slot = 0; slot < SLOTS; slot++) {
                    ItemStack input = world.state.stack(slot);
                    if (input == null) {
                        continue;
                    }
                    ItemStack rest = input.copy();
                    rest.stackSize--;
                    world.state.setStack(slot, rest.stackSize <= 0 ? null : rest);
                    if (!input.getItem()
                        .hasContainerItem(input)) {
                        continue;
                    }
                    ItemStack container = input.getItem()
                        .getContainerItem(input);
                    if (container.isItemStackDamageable() && container.getItemDamage() > container.getMaxDamage()) {
                        world.events.add("broken");
                        continue;
                    }
                    if (input.getItem()
                        .doesContainerItemLeaveCraftingGrid(input)) {
                        container = toPlayer(container);
                        if (container == null) {
                            continue;
                        }
                    }
                    if (world.state.stack(slot) == null) {
                        world.state.setStack(slot, container);
                    } else {
                        preserve(container);
                    }
                }
                CraftingGridLogic.refillFromNetwork(world.state, world.store);
                ItemStack left = toPlayer(result);
                if (left != null) {
                    preserve(left);
                }
            }
        }
    }

    // --- one player with grid, inventory and network -------------------------------------------

    private static class Store implements ItemStore {

        final Map<ItemKey, Long> items = new LinkedHashMap<ItemKey, Long>();
        /** Pieces it holds at most; an insert may be accepted in part. */
        long space = Long.MAX_VALUE;
        int extracts;
        int inserts;

        void put(ItemStack stack, long count) {
            ItemKey key = ItemKey.of(stack);
            items.put(key, Long.valueOf(count(key) + count));
        }

        long total() {
            long total = 0L;
            for (Long count : items.values()) {
                total += count.longValue();
            }
            return total;
        }

        @Override
        public Map<ItemKey, Long> list() {
            return items;
        }

        @Override
        public long count(ItemKey key) {
            Long count = items.get(key);
            return count == null ? 0L : count.longValue();
        }

        @Override
        public ItemStack insert(ItemStack input, boolean simulate) {
            int fits = (int) Math.min(input.stackSize, Math.max(0L, space - total()));
            if (!simulate) {
                inserts++;
                if (fits > 0) {
                    put(input, fits);
                }
            }
            if (fits == input.stackSize) {
                return null;
            }
            ItemStack rest = input.copy();
            rest.stackSize -= fits;
            return rest;
        }

        @Override
        public ItemStack extract(ItemKey key, int amount, boolean simulate) {
            int taken = (int) Math.min(count(key), amount);
            if (!simulate) {
                extracts++;
                if (taken > 0) {
                    items.put(key, Long.valueOf(count(key) - taken));
                }
            }
            return taken <= 0 ? null : key.toStack(taken);
        }
    }

    private static final class World2 implements CraftingGridLogic.CraftListener {

        final CraftingGridState state = new CraftingGridState();
        Store store = new Store();
        TestInventory player;
        final List<ItemStack> homeless = new ArrayList<ItemStack>();
        final List<String> events = new ArrayList<String>();
        /** What a listener of another mod does at which craft. */
        final Map<Integer, Integer> tricks = new HashMap<Integer, Integer>();
        ItemStack gift;
        int crafts;

        World2 copy() {
            World2 copy = new World2();
            for (int slot = 0; slot < SLOTS; slot++) {
                ItemStack stack = state.stack(slot);
                copy.state.setStack(slot, stack == null ? null : stack.copy());
                copy.state.setPattern(slot, state.pattern(slot));
            }
            copy.store.items.putAll(store.items);
            copy.store.space = store.space;
            copy.player = new TestInventory(player.getSizeInventory());
            for (int slot = 0; slot < player.getSizeInventory(); slot++) {
                ItemStack stack = player.getStackInSlot(slot);
                if (stack != null) {
                    copy.player.put(slot, stack.copy());
                }
            }
            copy.tricks.putAll(tricks);
            copy.gift = gift;
            return copy;
        }

        @Override
        public void crafted(ItemStack result, IInventory matrix) {
            StringBuilder seen = new StringBuilder(text(result)).append(" from ");
            for (int slot = 0; slot < SLOTS; slot++) {
                seen.append(text(matrix.getStackInSlot(slot)))
                    .append(' ');
            }
            // An event sees the inventory as it is at that craft, not as it will be at the end.
            seen.append("player ")
                .append(inventoryText());
            events.add(seen.toString());
            Integer trick = tricks.get(Integer.valueOf(crafts++));
            if (trick == null) {
                return;
            }
            switch (trick.intValue()) {
                case 0:
                    for (int slot = 0; slot < SLOTS; slot++) {
                        ItemStack stack = matrix.getStackInSlot(slot);
                        if (stack != null && stack.getMaxStackSize() > 1) {
                            // Many mods give an ingredient back by raising the stack in the grid.
                            stack.stackSize++;
                            break;
                        }
                    }
                    break;
                case 1:
                    StorageLogic.insert(Collections.singletonList(player), gift.copy(), false);
                    break;
                case 2:
                    tagged(result, "crafted by", crafts);
                    break;
                default:
                    for (int slot = 0; slot < SLOTS; slot++) {
                        if (matrix.getStackInSlot(slot) != null) {
                            matrix.setInventorySlotContents(slot, null);
                            break;
                        }
                    }
                    break;
            }
        }

        @Override
        public void itemDestroyed(ItemStack stack) {
            events.add("broken");
        }

        String inventoryText() {
            StringBuilder text = new StringBuilder();
            for (int slot = 0; slot < player.getSizeInventory(); slot++) {
                text.append(text(player.getStackInSlot(slot)))
                    .append(' ');
            }
            return text.toString();
        }

        String everything() {
            StringBuilder text = new StringBuilder("grid ");
            for (int slot = 0; slot < SLOTS; slot++) {
                text.append(text(state.stack(slot)))
                    .append(' ');
            }
            text.append("\nplayer ")
                .append(inventoryText());
            Map<String, Long> stock = new TreeMap<String, Long>();
            for (Map.Entry<ItemKey, Long> entry : store.items.entrySet()) {
                if (entry.getValue()
                    .longValue() > 0L) {
                    stock.put(
                        text(
                            entry.getKey()
                                .toStack(1)),
                        entry.getValue());
                }
            }
            text.append("\nnetwork ")
                .append(stock);
            Map<String, Long> floor = new TreeMap<String, Long>();
            for (ItemStack stack : homeless) {
                ItemStack single = stack.copy();
                single.stackSize = 1;
                Long old = floor.get(text(single));
                floor.put(text(single), Long.valueOf((old == null ? 0L : old.longValue()) + stack.stackSize));
            }
            return text.append("\nfloor ")
                .append(floor)
                .toString();
        }
    }

    private static final Map<Item, Integer> NAMES = new IdentityHashMap<Item, Integer>();

    private static String text(ItemStack stack) {
        if (stack == null) {
            return "-";
        }
        Integer name = NAMES.get(stack.getItem());
        if (name == null) {
            name = Integer.valueOf(NAMES.size());
            NAMES.put(stack.getItem(), name);
        }
        return stack.stackSize + "*"
            + name
            + ":"
            + stack.getItemDamage()
            + (stack.stackTagCompound == null ? "" : stack.stackTagCompound);
    }

    private VanillaCraftingRecipes finder() {
        final List<IRecipe> list = recipes;
        return new VanillaCraftingRecipes(null, new CraftingRecipeCache(new CraftingRecipeCache.RecipeTable() {

            @Override
            public List<IRecipe> recipes() {
                return list;
            }
        }));
    }

    private World2 random(Random random) {
        World2 world = new World2();
        ItemStack[][] grids = { { one(planks, 1), null, null, one(planks, 1) },
            { null, one(planks, 1), one(planks, 1), null, one(planks, 1), one(planks, 1) },
            { one(stick, 1), one(board, 1), one(stick, 1) }, { one(milk, 1), one(stick, 1), one(milk, 1) },
            { one(stackedMilk, 1), one(planks, 1) }, { one(pearl, 1), null, null, null, one(mould, 1) },
            { new ItemStack(hammer, 1, random.nextInt(7)), one(planks, 1) },
            { new ItemStack(hammer, 1, random.nextInt(7)), new ItemStack(hammer, 1, random.nextInt(7)) },
            { one(board, 1) }, { tagged(one(battery, 1), "charge", random.nextInt(3)), one(stick, 1) } };
        ItemStack[] grid = grids[random.nextInt(grids.length)];
        boolean remembered = random.nextInt(4) != 0;
        for (int slot = 0; slot < SLOTS; slot++) {
            ItemStack stack = slot < grid.length ? grid[slot] : null;
            if (stack != null) {
                stack = stack.copy();
                stack.stackSize = 1 + random.nextInt(random.nextBoolean() ? 3 : stack.getMaxStackSize());
                stack.stackSize = Math.min(stack.stackSize, stack.getMaxStackSize());
            }
            world.state.setStack(slot, stack);
            if (stack != null && remembered && random.nextInt(8) != 0) {
                world.state.setPattern(slot, stack);
            } else if (random.nextInt(12) == 0) {
                // A pattern without an item in its slot, or for another item than the one there.
                world.state.setPattern(slot, one(all[random.nextInt(all.length)], 1));
            }
        }
        for (Item item : all) {
            if (random.nextInt(3) != 0) {
                world.store.put(one(item, 1), 1 + random.nextInt(random.nextBoolean() ? 20 : 900));
            }
        }
        for (int damage = 1; damage < 7; damage++) {
            if (random.nextInt(4) == 0) {
                world.store.put(new ItemStack(hammer, 1, damage), 1 + random.nextInt(3));
            }
        }
        world.store.put(tagged(one(battery, 1), "charge", 1), 1 + random.nextInt(40));
        if (random.nextInt(3) == 0) {
            world.store.space = world.store.total() + random.nextInt(6);
        }
        world.player = new TestInventory(random.nextInt(4) == 0 ? 36 : 1 + random.nextInt(8));
        for (int slot = 0; slot < world.player.getSizeInventory(); slot++) {
            if (random.nextInt(2) == 0) {
                Item item = all[random.nextInt(all.length)];
                world.player.put(slot, one(item, 1 + random.nextInt(item.getItemStackLimit(one(item, 1)))));
            }
        }
        return world;
    }

    // --- tests -----------------------------------------------------------------------------------

    @Test
    void thousandsOfRandomGridsEndLikeCraftingOneByOne() {
        int grouped = 0;
        int crafted = 0;
        for (int seed = 0; seed < 12000; seed++) {
            Random random = new Random(seed * 7919L);
            World2 expected = random(random);
            int mode = seed % 3;
            if (mode == 2) {
                expected.gift = one(all[random.nextInt(all.length)], 1);
                for (int i = 0; i < 4; i++) {
                    expected.tricks.put(Integer.valueOf(random.nextInt(12)), Integer.valueOf(random.nextInt(4)));
                }
            }
            World2 actual = expected.copy();
            String start = "seed " + seed + "\n" + actual.everything();
            new OneByOne(expected, recipes).run();
            // Without a listener, with one, and with one that changes things.
            ShiftCraftSession session = CraftingGridLogic
                .startShiftCraft(actual.state, finder(), actual.player, actual.homeless, mode == 0 ? null : actual);
            while (!session.isDone()) {
                // Half of the clicks run out of time after every step.
                session.step(actual.store, seed % 2 == 0 ? Long.MAX_VALUE : System.nanoTime());
            }
            assertEquals(expected.everything(), actual.everything(), start);
            if (mode != 0) {
                assertEquals(expected.events, actual.events, start);
            }
            assertEquals(expected.crafts, session.craftsDone(), start);
            crafted += session.craftsDone();
            if (session.groupsDone() > 0 && session.craftsDone() > session.groupsDone()) {
                grouped++;
            }
        }
        assertTrue(grouped > 1500, "only " + grouped + " clicks were grouped");
        assertTrue(crafted > 50000, "only " + crafted + " crafts");
    }

    @Test
    void aFullInventoryOfCraftsTakesEveryKindOnce() {
        World2 world = new World2();
        world.player = new TestInventory(36);
        world.state.setStackAndPattern(0, one(stick, 1));
        world.state.setStackAndPattern(1, one(board, 1));
        world.state.setStackAndPattern(2, one(stick, 1));
        world.store.put(one(stick, 1), 1000000L);
        world.store.put(one(board, 1), 1000000L);
        VanillaCraftingRecipes finder = finder();
        ShiftCraftSession session = CraftingGridLogic
            .startShiftCraft(world.state, finder, world.player, world.homeless, null);
        session.step(world.store, Long.MAX_VALUE);
        session.step(world.store, Long.MAX_VALUE);
        // 36 stacks of 16 with three pieces for each craft.
        assertEquals(192, session.craftsDone());
        assertEquals(1, session.groupsDone());
        assertEquals(2, world.store.extracts, "one extract for each kind");
        assertEquals(0, world.store.inserts);
        assertEquals(1000000L - 384L, world.store.count(ItemKey.of(one(stick, 1))));
        assertEquals(1000000L - 192L, world.store.count(ItemKey.of(one(board, 1))));
    }

    @Test
    void aStockThatIsSmallerThanAnnouncedGivesFewerCraftsAndNothingForFree() {
        for (int real = 0; real < 40; real++) {
            World2 world = new World2();
            final int limit = real;
            world.store = new Store() {

                private int given;

                @Override
                public ItemStack extract(ItemKey key, int amount, boolean simulate) {
                    if (simulate || key.getItem() != board) {
                        return super.extract(key, amount, simulate);
                    }
                    int allowed = Math.min(amount, limit - given);
                    ItemStack taken = allowed <= 0 ? null : super.extract(key, allowed, false);
                    given += taken == null ? 0 : taken.stackSize;
                    return taken;
                }
            };
            world.player = new TestInventory(36);
            world.state.setStackAndPattern(0, one(stick, 1));
            world.state.setStackAndPattern(1, one(board, 1));
            world.state.setStackAndPattern(2, one(stick, 1));
            world.store.put(one(stick, 1), 500L);
            world.store.put(one(board, 1), 500L);
            CraftingGridLogic.clickResult(world.state, finder(), null, true, world.player, world.store, world.homeless);
            int pearls = 0;
            int boards = 0;
            int sticks = 0;
            for (int slot = 0; slot < 36; slot++) {
                ItemStack stack = world.player.getStackInSlot(slot);
                pearls += stack != null && stack.getItem() == pearl ? stack.stackSize : 0;
                sticks += stack != null && stack.getItem() == stick ? stack.stackSize : 0;
                boards += stack != null && stack.getItem() == board ? stack.stackSize : 0;
            }
            for (int slot = 0; slot < SLOTS; slot++) {
                ItemStack stack = world.state.stack(slot);
                sticks += stack != null && stack.getItem() == stick ? stack.stackSize : 0;
                boards += stack != null && stack.getItem() == board ? stack.stackSize : 0;
            }
            assertEquals(3 * (real + 1), pearls, "boards that really came: " + real);
            assertTrue(world.homeless.isEmpty());
            assertEquals(501, boards + (int) world.store.count(ItemKey.of(one(board, 1))) + real + 1);
            assertEquals(502, sticks + (int) world.store.count(ItemKey.of(one(stick, 1))) + 2 * (real + 1));
        }
    }

    @Test
    void anotherPlayerAtTheSameGridEndsTheClickAndNothingIsDoubled() {
        World2 world = new World2();
        world.player = new TestInventory(36);
        world.state.setStackAndPattern(0, one(stackedMilk, 5));
        world.state.setStackAndPattern(1, one(planks, 5));
        ShiftCraftSession session = CraftingGridLogic
            .startShiftCraft(world.state, finder(), world.player, world.homeless, null);
        session.step(world.store, System.nanoTime());
        assertEquals(1, session.craftsDone());
        assertEquals(4, world.state.stack(1).stackSize);
        // The other player takes the planks out of the grid between two ticks.
        ItemStack taken = CraftingGridLogic.clickGridSlot(world.state, null, 1, 0, false, null, world.store);
        assertEquals(4, taken.stackSize);
        assertEquals(4, CraftingGridLogic.clickGridSlot(world.state, null, 0, 0, false, null, world.store).stackSize);
        CraftingGridLogic.clickGridSlot(world.state, one(board, 9), 0, 0, false, null, world.store);
        session.step(world.store, Long.MAX_VALUE);
        assertTrue(session.isDone());
        assertEquals(1, session.craftsDone(), "the first player did not ask for the other one's recipe");
        assertNull(world.state.stack(1), "the planks are in the other player's hand");
        assertEquals(9, world.state.stack(0).stackSize);
    }

    @Test
    void twoPlayersAtOneNetworkShareItsStockExactly() {
        for (int stock = 0; stock < 120; stock += 7) {
            Store store = new Store();
            store.put(one(stick, 1), 2L * stock);
            store.put(one(board, 1), stock);
            World2[] players = { new World2(), new World2() };
            ShiftCraftSession[] sessions = new ShiftCraftSession[2];
            for (int i = 0; i < 2; i++) {
                players[i].store = store;
                players[i].player = new TestInventory(36);
                players[i].state.setStackAndPattern(0, one(stick, 1));
                players[i].state.setStackAndPattern(1, one(board, 1));
                players[i].state.setStackAndPattern(2, one(stick, 1));
                sessions[i] = CraftingGridLogic.startShiftCraft(
                    players[i].state,
                    finder(),
                    players[i].player,
                    players[i].homeless,
                    // Told about each craft, and the other one goes on between two steps.
                    players[i]);
            }
            while (!sessions[0].isDone() || !sessions[1].isDone()) {
                sessions[0].step(store, System.nanoTime());
                sessions[1].step(store, System.nanoTime());
            }
            assertEquals(stock + 2, sessions[0].craftsDone() + sessions[1].craftsDone());
            assertEquals(0L, store.total());
            int pearls = 0;
            for (World2 player : players) {
                assertFalse(player.state.hasItems());
                assertTrue(player.homeless.isEmpty());
                for (int slot = 0; slot < 36; slot++) {
                    ItemStack stack = player.player.getStackInSlot(slot);
                    pearls += stack == null ? 0 : stack.stackSize;
                }
            }
            assertEquals(3 * (stock + 2), pearls);
        }
    }

    @Test
    void aCancelledClickKeepsWhatIsDone() {
        World2 world = new World2();
        world.player = new TestInventory(36);
        world.state.setStackAndPattern(0, one(stackedMilk, 5));
        world.state.setStackAndPattern(1, one(planks, 5));
        ShiftCraftSession session = CraftingGridLogic
            .startShiftCraft(world.state, finder(), world.player, world.homeless, null);
        session.step(world.store, System.nanoTime());
        session.step(world.store, System.nanoTime());
        assertFalse(session.isDone());
        session.cancel();
        assertFalse(session.step(world.store, Long.MAX_VALUE));
        assertEquals(2, session.craftsDone());
        assertEquals(3, world.state.stack(0).stackSize);
        assertEquals(3, world.state.stack(1).stackSize);
        assertEquals("2*", text(world.player.getStackInSlot(0)).substring(0, 2), "the two buckets");
        assertEquals(10, world.player.getStackInSlot(1).stackSize);
    }

    @Test
    void anItemOfAnotherModThatFailsCostsNothing() {
        Item broken = new Item() {

            @Override
            public boolean hasContainerItem(ItemStack stack) {
                return true;
            }

            @Override
            public ItemStack getContainerItem(ItemStack stack) {
                throw new IllegalStateException("broken item");
            }
        };
        recipes.add(shapeless(one(board, 1), one(milk, 1), one(broken, 1)));
        for (boolean shift : new boolean[] { false, true }) {
            World2 world = new World2();
            world.player = new TestInventory(36);
            world.state.setStackAndPattern(0, one(milk, 1));
            world.state.setStackAndPattern(1, one(broken, 3));
            String before = world.everything();
            assertNull(
                CraftingGridLogic
                    .clickResult(world.state, finder(), null, shift, world.player, world.store, world.homeless));
            assertEquals(before, world.everything());
        }
    }

    @Test
    void aFailingContainerFiresNoEventAndGivesNoGift() {
        Item broken = new Item() {

            @Override
            public boolean hasContainerItem(ItemStack stack) {
                return true;
            }

            @Override
            public ItemStack getContainerItem(ItemStack stack) {
                throw new IllegalStateException("broken item");
            }
        };
        recipes.add(shapeless(one(board, 1), one(milk, 1), one(broken, 1)));
        for (boolean shift : new boolean[] { false, true }) {
            World2 world = new World2();
            world.player = new TestInventory(36);
            world.state.setStackAndPattern(0, one(milk, 1));
            world.state.setStackAndPattern(1, one(broken, 3));
            world.gift = one(board, 5);
            world.tricks.put(Integer.valueOf(0), Integer.valueOf(1));
            String before = world.everything();
            assertNull(
                CraftingGridLogic
                    .clickResult(world.state, finder(), null, shift, world.player, world.store, world.homeless, world));
            assertEquals(before, world.everything(), "a craft that does not happen changes nothing");
            assertTrue(world.events.isEmpty(), "a craft that does not happen fires no event: " + world.events);
        }
    }

    @Test
    void aListenerThatFailsDoesNotStopTheCraft() {
        World2 world = new World2();
        world.player = new TestInventory(36);
        world.state.setStackAndPattern(0, one(board, 3));
        CraftingGridLogic.clickResult(
            world.state,
            finder(),
            null,
            true,
            world.player,
            world.store,
            world.homeless,
            new CraftingGridLogic.CraftListener() {

                @Override
                public void crafted(ItemStack result, IInventory matrix) {
                    throw new IllegalStateException("broken listener");
                }
            });
        assertEquals(12, world.player.getStackInSlot(0).stackSize);
        assertFalse(world.state.hasItems());
    }

    @Test
    void aResultChangedByAListenerIsNotLostWhenTheHandCannotTakeIt() {
        World2 world = new World2();
        world.player = new TestInventory(2);
        world.state.setStackAndPattern(0, one(board, 3));
        world.tricks.put(Integer.valueOf(0), Integer.valueOf(2));
        ItemStack hand = CraftingGridLogic.clickResult(
            world.state,
            finder(),
            one(planks, 8),
            false,
            world.player,
            world.store,
            world.homeless,
            world);
        assertEquals(8, hand.stackSize);
        assertEquals(4, world.player.getStackInSlot(0).stackSize);
        assertNotNull(world.player.getStackInSlot(0).stackTagCompound);
    }

    // --- recipe search ---------------------------------------------------------------------------

    @Test
    void theSearchFindsWhatAPlainSearchFindsAndAsksFewRecipes() {
        List<IRecipe> many = new ArrayList<IRecipe>();
        Random random = new Random(42L);
        for (int i = 0; i < 20000; i++) {
            int size = 1 + random.nextInt(9);
            ItemStack[] inputs = new ItemStack[size];
            for (int k = 0; k < size; k++) {
                inputs[k] = new ItemStack(new Item(), 1, 0);
            }
            many.add(shapeless(one(cake, 1), inputs));
        }
        many.addAll(4000, recipes);
        final List<IRecipe> list = many;
        CraftingRecipeCache cache = new CraftingRecipeCache(new CraftingRecipeCache.RecipeTable() {

            @Override
            public List<IRecipe> recipes() {
                return list;
            }
        });
        int found = 0;
        int lookups = 0;
        for (int seed = 0; seed < 4000; seed++) {
            World2 world = random(new Random(seed));
            ItemStack[] grid = world.state.snapshotGrid();
            ItemStack expected = search(recipes, grid);
            CraftingGridLogic.RecipeMatch match = cache.lookup(null, grid);
            ItemStack actual = match == null ? null : match.result(grid);
            assertEquals(text(expected), text(actual), "seed " + seed);
            lookups++;
            found += expected == null ? 0 : 1;
        }
        assertTrue(found > 1000, "only " + found);
        assertTrue(cache.recipesAsked() < 8L * lookups, cache.recipesAsked() + " recipes for " + lookups + " grids");
        assertTrue(cache.size() <= CraftingRecipeCache.DEFAULT_CAPACITY, "grows: " + cache.size());
    }

    @Test
    void changedRecipesAreSeen() {
        final List<IRecipe> list = new ArrayList<IRecipe>();
        CraftingRecipeCache cache = new CraftingRecipeCache(new CraftingRecipeCache.RecipeTable() {

            @Override
            public List<IRecipe> recipes() {
                return list;
            }
        });
        ItemStack[] grid = new ItemStack[SLOTS];
        grid[4] = one(board, 1);
        assertNull(cache.lookup(null, grid));
        list.add(shapeless(one(planks, 4), one(board, 1)));
        assertSame(
            planks,
            cache.lookup(null, grid)
                .result(grid)
                .getItem(),
            "a recipe was added");
        list.set(0, shapeless(one(stick, 1), one(board, 1)));
        assertSame(
            stick,
            cache.lookup(null, grid)
                .result(grid)
                .getItem(),
            "the last recipe was replaced");
        list.add(shapeless(one(cake, 1), one(cake, 1)));
        assertNotNull(cache.lookup(null, grid));
        list.set(0, shapeless(one(pearl, 1), one(board, 1)));
        CraftingRecipeCache.recipesChanged();
        assertSame(
            pearl,
            cache.lookup(null, grid)
                .result(grid)
                .getItem(),
            "announced as changed");
    }

    @Test
    void onlyFortyRequestsOfOnePlayerCountInOneTick() {
        RequestLimit limit = new RequestLimit();
        int allowed = 0;
        for (int i = 0; i < 1000; i++) {
            allowed += limit.allow(5L) ? 1 : 0;
        }
        assertEquals(40, allowed);
        assertTrue(limit.allow(6L));
    }

    @Test
    void shiftClickUsesOneExtractOneResultInsertAndOneRecipeLookup() {
        World2 world = new World2();
        world.player = new TestInventory(1);
        world.state.setStackAndPattern(0, one(planks, 1));
        world.state.setStackAndPattern(3, one(planks, 1));
        world.store.put(one(planks, 1), 1000L);
        final int[] matches = { 0 };
        final int[] results = { 0 };
        final CraftingGridLogic.RecipeFinder inner = finder();
        CraftingGridLogic.RecipeFinder counting = new CraftingGridLogic.RecipeFinder() {

            @Override
            public ItemStack result(ItemStack[] grid) {
                results[0]++;
                return inner.result(grid);
            }

            @Override
            public CraftingGridLogic.RecipeMatch match(ItemStack[] grid) {
                matches[0]++;
                final CraftingGridLogic.RecipeMatch found = inner.match(grid);
                if (found == null) {
                    return null;
                }
                return new CraftingGridLogic.RecipeMatch() {

                    @Override
                    public ItemStack result(ItemStack[] g) {
                        results[0]++;
                        return found.result(g);
                    }

                    @Override
                    public boolean repeatable() {
                        return found.repeatable();
                    }
                };
            }
        };

        CraftingGridLogic.clickResult(world.state, counting, null, true, world.player, world.store, world.homeless);

        assertEquals(64, world.player.getStackInSlot(0).stackSize);
        assertEquals(968L, world.store.count(ItemKey.of(one(planks, 1))));
        assertEquals(1, matches[0], "the recipe is looked up once");
        assertTrue(results[0] <= 2, "the result comes from the remembered recipe: " + results[0]);
        assertEquals(1, world.store.extracts, "one extract for each kind together");
        assertEquals(0, world.store.inserts);
        assertEquals(1, world.state.stack(0).stackSize);
        assertEquals(1, world.state.stack(3).stackSize);
        assertTrue(world.homeless.isEmpty());
    }

    @Test
    void toolsAndBucketsAndNbtResultsMatchOneByOne() {
        int batches = 0;
        for (int scenario = 0; scenario < 1200; scenario++) {
            Random random = new Random(0xB47C4001L + scenario);
            World2 expected = random(random);
            expected.gift = one(all[random.nextInt(all.length)], 1 + random.nextInt(3));
            for (int i = 0; i < 4; i++) {
                expected.tricks.put(Integer.valueOf(random.nextInt(12)), Integer.valueOf(random.nextInt(4)));
            }
            World2 actual = expected.copy();
            String message = "scenario " + scenario;
            new OneByOne(expected, recipes).run();
            ShiftCraftSession session = CraftingGridLogic
                .startShiftCraft(actual.state, finder(), actual.player, actual.homeless, actual);
            int guard = 0;
            while (!session.isDone() && guard++ < 20000) {
                session.step(actual.store, scenario % 2 == 0 ? Long.MAX_VALUE : System.nanoTime());
            }
            assertTrue(session.isDone(), message);
            assertEquals(expected.everything(), actual.everything(), message);
            assertEquals(expected.events, actual.events, message);
            assertEquals(expected.crafts, session.craftsDone(), message);
            if (session.groupsDone() > 0) {
                batches++;
            }
        }
        assertTrue(batches > 100, "only " + batches + " grouped scenarios");
    }

    @Test
    void eventGridMutationDuringBatchEqualsOneByOne() {
        final List<IRecipe> table = new ArrayList<IRecipe>(recipes);
        table.add(shapeless(one(board, 2), one(planks, 1), one(stick, 1)));
        CraftingRecipeCache cache = new CraftingRecipeCache(new CraftingRecipeCache.RecipeTable() {

            @Override
            public List<IRecipe> recipes() {
                return table;
            }
        });
        VanillaCraftingRecipes finder = new VanillaCraftingRecipes(null, cache);
        World2 expected = new World2();
        expected.player = new TestInventory(3);
        expected.state.setStackAndPattern(0, one(planks, 1));
        expected.state.setStackAndPattern(1, one(stick, 1));
        expected.store.put(one(planks, 1), 20L);
        expected.store.put(one(stick, 1), 20L);
        expected.tricks.put(Integer.valueOf(0), Integer.valueOf(0));
        expected.tricks.put(Integer.valueOf(1), Integer.valueOf(3));
        World2 actual = expected.copy();
        new OneByOne(expected, table).run();
        ShiftCraftSession session = CraftingGridLogic
            .startShiftCraft(actual.state, finder, actual.player, actual.homeless, actual);
        int guard = 0;
        while (!session.isDone() && guard++ < 1000) {
            session.step(actual.store, Long.MAX_VALUE);
        }
        assertEquals(expected.everything(), actual.everything());
        assertEquals(expected.events, actual.events);
        assertEquals(expected.crafts, session.craftsDone());
    }

    @Test
    void budgetedFallbackPausesContinuesAndCancelsCleanly() {
        final List<IRecipe> table = new ArrayList<IRecipe>(recipes);
        table.add(new SlowTwoPlanks());
        CraftingRecipeCache cache = new CraftingRecipeCache(new CraftingRecipeCache.RecipeTable() {

            @Override
            public List<IRecipe> recipes() {
                return table;
            }
        });
        VanillaCraftingRecipes finder = new VanillaCraftingRecipes(null, cache);
        World2 world = new World2();
        world.player = new TestInventory(36);
        world.state.setStackAndPattern(0, one(planks, 1));
        world.state.setStackAndPattern(1, one(planks, 1));
        world.store.put(one(planks, 1), 1000L);
        ShiftCraftSession session = CraftingGridLogic
            .startShiftCraft(world.state, finder, world.player, world.homeless, null);
        assertFalse(session.isDone());
        session.step(world.store, System.nanoTime());
        assertEquals(1, session.craftsDone(), "one tick with no time left still completes one whole craft");
        assertFalse(session.isDone());
        assertEquals(4, world.player.getStackInSlot(0).stackSize);
        assertEquals(998L, world.store.count(ItemKey.of(one(planks, 1))));
        assertEquals(1, world.state.stack(0).stackSize);
        assertEquals(1, world.state.stack(1).stackSize);

        session.step(world.store, System.nanoTime());
        assertEquals(2, session.craftsDone());
        assertEquals(8, world.player.getStackInSlot(0).stackSize);
        session.cancel();
        assertTrue(session.isDone());
        assertFalse(session.step(world.store, Long.MAX_VALUE));
        assertEquals(2, session.craftsDone(), "cancelled work never crafts again");
        assertEquals(8, world.player.getStackInSlot(0).stackSize);
        assertEquals(996L, world.store.count(ItemKey.of(one(planks, 1))));

        World2 full = new World2();
        full.player = new TestInventory(1);
        full.state.setStackAndPattern(0, one(planks, 1));
        full.state.setStackAndPattern(1, one(planks, 1));
        full.store.put(one(planks, 1), 10000L);
        ShiftCraftSession all = CraftingGridLogic.startShiftCraft(full.state, finder, full.player, full.homeless, null);
        all.step(full.store, Long.MAX_VALUE);
        assertTrue(all.isDone());
        assertEquals(16, all.craftsDone());
        assertEquals(64, full.player.getStackInSlot(0).stackSize);
    }

    @Test
    void recipeCacheSkipsRepeatedScansAndClearsWithTheRecipeList() {
        final List<IRecipe> custom = new ArrayList<IRecipe>();
        custom.add(shaped(2, 1, one(board, 4), one(planks, 1), one(stick, 1)));
        custom.add(shaped(1, 2, one(pearl, 2), one(planks, 1), one(stick, 1)));
        final int[] scans = { 0 };
        CraftingRecipeCache cache = new CraftingRecipeCache(new CraftingRecipeCache.RecipeTable() {

            @Override
            public List<IRecipe> recipes() {
                scans[0]++;
                return custom;
            }
        });
        VanillaCraftingRecipes first = new VanillaCraftingRecipes(null, cache);
        VanillaCraftingRecipes second = new VanillaCraftingRecipes(null, cache);

        ItemStack[] horizontalGrid = new ItemStack[SLOTS];
        horizontalGrid[0] = one(planks, 5);
        horizontalGrid[1] = one(stick, 3);
        CraftingGridLogic.RecipeMatch match = first.match(horizontalGrid);
        assertNotNull(match);
        assertTrue(match.repeatable());
        assertEquals(4, match.result(horizontalGrid).stackSize);
        assertEquals(1, scans[0]);
        long askedOnce = cache.recipesAsked();

        CraftingGridLogic.RecipeMatch sameFromOtherPlayer = second.match(horizontalGrid);
        assertNotNull(sameFromOtherPlayer);
        assertEquals(2, scans[0], "the list is checked once more for changes");
        assertEquals(askedOnce, cache.recipesAsked(), "several players share one cached grid result");

        ItemStack[] verticalGrid = new ItemStack[SLOTS];
        verticalGrid[0] = one(planks, 1);
        verticalGrid[3] = one(stick, 1);
        CraftingGridLogic.RecipeMatch moved = first.match(verticalGrid);
        assertNotNull(moved);
        assertEquals(
            pearl,
            moved.result(verticalGrid)
                .getItem());
        assertEquals(3, scans[0]);
        assertTrue(
            cache.recipesAsked() <= askedOnce + 2,
            "moving items only asks the candidate recipes: " + cache.recipesAsked());

        horizontalGrid[1] = one(stick, 1);
        assertNotNull(first.match(horizontalGrid));
        assertEquals(4, scans[0], "the earlier arrangement is still remembered");

        custom.clear();
        custom.add(shaped(1, 2, one(pearl, 2), one(planks, 1), one(stick, 1)));
        custom.add(shaped(2, 1, one(board, 9), one(planks, 1), one(stick, 1)));
        CraftingRecipeCache.recipesChanged();
        CraftingGridLogic.RecipeMatch changed = first.match(horizontalGrid);
        assertNotNull(changed);
        assertEquals(9, changed.result(horizontalGrid).stackSize, "the cache was cleared with the recipe list");
        assertEquals(5, scans[0]);
    }

    @Test
    void aGridThatFitsTwoRecipesLetsThePlayerChoose() {
        final List<IRecipe> custom = new ArrayList<IRecipe>();
        for (int amount : new int[] { 2, 2, 5 }) {
            custom.add(
                new ShapedRecipes(
                    1,
                    1,
                    new ItemStack[] { new ItemStack(planks, 1, 32767) },
                    new ItemStack(board, amount, 0)));
        }
        VanillaCraftingRecipes finder = new VanillaCraftingRecipes(
            null,
            new CraftingRecipeCache(new CraftingRecipeCache.RecipeTable() {

                @Override
                public List<IRecipe> recipes() {
                    return custom;
                }
            }));
        final CraftingGridState state = new CraftingGridState();
        finder.choose(() -> state.choice());
        ItemStack[] grid = new ItemStack[SLOTS];
        grid[0] = new ItemStack(planks, 1, 0);
        assertEquals(2, finder.result(grid).stackSize, "the first one as in the game");
        assertEquals(
            2,
            finder.choices(grid)
                .size(),
            "two recipes with the same result are one choice");
        state.setChoice(
            finder.choices(grid)
                .get(1));
        assertEquals(5, finder.result(grid).stackSize);
        assertEquals(
            5,
            finder.match(grid)
                .result(grid).stackSize,
            "what is crafted is what is shown");

        ItemStack registered = new ItemStack(TerminalTestSupport.registeredItem(64), 5, 0);
        state.setChoice(registered);
        net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
        state.writeToNBT(tag);
        CraftingGridState loaded = new CraftingGridState();
        loaded.readFromNBT(tag);
        assertEquals(5, loaded.choice().stackSize, "remembered with the grid");
        state.setChoice(new ItemStack(board, 5, 0));

        custom.remove(2);
        CraftingRecipeCache.recipesChanged();
        assertEquals(2, finder.result(grid).stackSize, "a choice that does not fit is left alone");
        assertTrue(
            finder.choices(grid)
                .isEmpty());
    }

    @Test
    void recipeCacheStaysSmallAndKeepsWaitingRecipesUsable() {
        final List<IRecipe> custom = new ArrayList<IRecipe>();
        custom.add(
            new ShapedRecipes(1, 1, new ItemStack[] { new ItemStack(planks, 1, 32767) }, new ItemStack(board, 2, 0)));
        CraftingRecipeCache cache = new CraftingRecipeCache(new CraftingRecipeCache.RecipeTable() {

            @Override
            public List<IRecipe> recipes() {
                return custom;
            }
        }, 2);
        for (int damage = 0; damage < 6; damage++) {
            ItemStack[] grid = new ItemStack[SLOTS];
            grid[0] = new ItemStack(planks, 1, damage);
            CraftingGridLogic.RecipeMatch match = cache.lookup(null, grid);
            assertNotNull(match);
            assertTrue(match.repeatable());
            assertEquals(2, match.result(grid).stackSize);
            assertEquals(
                board,
                match.result(grid)
                    .getItem());
        }
        assertTrue(cache.size() <= 2, "grows past its capacity: " + cache.size());
    }

    @Test
    void aResultThatDoesNotFitGoesIntoTheNetworkOrGridBeforeHomeless() {
        final List<IRecipe> table = new ArrayList<IRecipe>();
        table.add(new SlowTwoPlanks());
        CraftingRecipeCache cache = new CraftingRecipeCache(new CraftingRecipeCache.RecipeTable() {

            @Override
            public List<IRecipe> recipes() {
                return table;
            }
        });
        VanillaCraftingRecipes finder = new VanillaCraftingRecipes(null, cache);
        CraftingGridLogic.CraftListener grower = new CraftingGridLogic.CraftListener() {

            @Override
            public void crafted(ItemStack result, IInventory matrix) {
                result.stackSize = 64;
            }
        };

        World2 networkTakes = new World2();
        networkTakes.player = new TestInventory(1);
        networkTakes.player.put(0, one(board, 60));
        networkTakes.state.setStackAndPattern(0, one(planks, 1));
        networkTakes.state.setStackAndPattern(1, one(planks, 1));
        networkTakes.store.put(one(planks, 1), 10L);
        CraftingGridLogic.clickResult(
            networkTakes.state,
            finder,
            null,
            true,
            networkTakes.player,
            networkTakes.store,
            networkTakes.homeless,
            grower);
        assertEquals(64, networkTakes.player.getStackInSlot(0).stackSize);
        assertEquals(60L, networkTakes.store.count(ItemKey.of(one(board, 1))), "the leftover goes to the network");
        assertTrue(networkTakes.homeless.isEmpty());

        World2 gridTakes = new World2();
        gridTakes.store = new Store() {

            @Override
            public ItemStack insert(ItemStack input, boolean simulate) {
                if (input != null && input.getItem() == board) {
                    return input.copy();
                }
                return super.insert(input, simulate);
            }
        };
        gridTakes.player = new TestInventory(1);
        gridTakes.player.put(0, one(board, 60));
        gridTakes.state.setStackAndPattern(0, one(planks, 1));
        gridTakes.state.setStackAndPattern(1, one(planks, 1));
        gridTakes.store.put(one(planks, 1), 10L);
        CraftingGridLogic.clickResult(
            gridTakes.state,
            finder,
            null,
            true,
            gridTakes.player,
            gridTakes.store,
            gridTakes.homeless,
            grower);
        assertEquals(64, gridTakes.player.getStackInSlot(0).stackSize);
        assertEquals(0L, gridTakes.store.count(ItemKey.of(one(board, 1))));
        assertNotNull(gridTakes.state.stack(2), "the leftover goes to an empty grid slot");
        assertEquals(
            board,
            gridTakes.state.stack(2)
                .getItem());
        assertEquals(60, gridTakes.state.stack(2).stackSize);
        assertTrue(gridTakes.homeless.isEmpty());
    }

    private final class SlowTwoPlanks implements IRecipe {

        @Override
        public boolean matches(InventoryCrafting matrix, World world) {
            Map<Item, Integer> items = items(matrix);
            return items.size() == 1 && items.containsKey(planks) && total(items) == 2;
        }

        @Override
        public ItemStack getCraftingResult(InventoryCrafting matrix) {
            return one(board, 4);
        }

        @Override
        public int getRecipeSize() {
            return 2;
        }

        @Override
        public ItemStack getRecipeOutput() {
            return one(board, 4);
        }
    }
}
