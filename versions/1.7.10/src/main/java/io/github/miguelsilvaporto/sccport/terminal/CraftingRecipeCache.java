/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Finds the crafting recipe of a 3x3 grid like CraftingManager.findMatchingRecipe of 1.7.10, but
 * without asking all recipes every time.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.item.crafting.ShapelessRecipes;
import net.minecraft.world.World;
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.oredict.ShapelessOreRecipe;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Two small memories, shared by all terminals of the server and emptied when the recipes change:
 * <ul>
 * <li>for the exact content of a grid the recipe that was found;</li>
 * <li>for a set of items, no matter where they lie and how damaged, charged or enchanted they are,
 * the few recipes that could match at all, in the order of the game. A tool that wears out, items
 * moved in the grid and grids without a recipe ask only those.</li>
 * </ul>
 * Recipe classes of which the ingredients are not known are always asked, so nothing is missed.
 */
public final class CraftingRecipeCache {

    public interface RecipeTable {

        List<IRecipe> recipes();
    }

    public static final int DEFAULT_CAPACITY = 256;
    /** So many results of one grid can be chosen from. */
    public static final int MAX_CHOICES = 16;

    private static final AtomicLong RECIPE_EPOCH = new AtomicLong();

    private static final CraftingRecipeCache VANILLA = new CraftingRecipeCache(new RecipeTable() {

        @Override
        public List<IRecipe> recipes() {
            CraftingManager manager = CraftingManager.getInstance();
            return manager == null ? null : manager.getRecipeList();
        }
    }, DEFAULT_CAPACITY);

    private final RecipeTable table;
    private final int capacity;
    private final Map<GridKey, Found> exact;
    private final Map<ItemSet, int[]> candidates;
    private final Map<GridKey, List<Found>> all;

    private long epoch = -1L;
    private List<IRecipe> source;
    private IRecipe[] recipes = new IRecipe[0];
    /** Ingredients of each recipe (stacks, ore lists, nulls), or null when they are not known. */
    private Object[] ingredients = new Object[0];
    private byte[] ingredientCounts = new byte[0];
    private long asked;

    public CraftingRecipeCache(RecipeTable table) {
        this(table, DEFAULT_CAPACITY);
    }

    public CraftingRecipeCache(RecipeTable table, int capacity) {
        if (table == null) {
            throw new IllegalArgumentException("table");
        }
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity");
        }
        this.table = table;
        this.capacity = capacity;
        this.exact = limited();
        this.candidates = limited();
        this.all = limited();
    }

    private <K, V> Map<K, V> limited() {
        return new LinkedHashMap<K, V>(16, 0.75F, true) {

            private static final long serialVersionUID = 1L;

            @Override
            protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
                return size() > capacity;
            }
        };
    }

    /** The cache shared by every crafting terminal on the server. */
    public static CraftingRecipeCache vanilla() {
        return VANILLA;
    }

    /** Called when the recipe list is replaced or changed. */
    public static void recipesChanged() {
        RECIPE_EPOCH.incrementAndGet();
    }

    /** Reads the recipes ahead, so that the first craft on a new server does not have to. */
    public synchronized void prepare() {
        refresh();
    }

    /** Visible for tests: grids remembered with their recipe. */
    synchronized int size() {
        return Math.max(exact.size(), candidates.size());
    }

    /** Visible for tests: how many times a recipe was asked whether it matches. */
    synchronized long recipesAsked() {
        return asked;
    }

    /**
     * The recipes that match this grid and give different things, in the order of the game; empty when there is
     * nothing to choose.
     */
    public synchronized List<CraftingGridLogic.RecipeMatch> choices(World world, ItemStack[] grid) {
        List<CraftingGridLogic.RecipeMatch> result = new ArrayList<CraftingGridLogic.RecipeMatch>();
        if (grid == null || grid.length != CraftingGridState.SLOTS || isRepairGrid(grid) || !refresh()) {
            return result;
        }
        ItemKey[] keys = new ItemKey[grid.length];
        Item[] items = new Item[grid.length];
        int count = 0;
        for (int i = 0; i < grid.length; i++) {
            ItemStack stack = CraftingGridState.normalize(grid[i]);
            if (stack != null) {
                keys[i] = ItemKey.of(stack);
                items[count++] = stack.getItem();
            }
        }
        if (count == 0) {
            return result;
        }
        InventoryCrafting matrix = CraftingGridLogic.matrixOf(grid);
        GridKey key = new GridKey(keys);
        List<Found> found = all.get(key);
        if (found == null) {
            found = new ArrayList<Found>();
            for (int index : candidatesOf(items, count)) {
                if (matches(recipes[index], matrix, world)) {
                    found.add(new Found(recipes[index], dependsOnKindsOnly(recipes[index])));
                }
            }
            all.put(key, found);
        }
        List<ItemStack> outputs = new ArrayList<ItemStack>();
        for (Found each : found) {
            if (result.size() >= MAX_CHOICES) {
                break;
            }
            if (!each.repeatable && !matches(each.recipe, matrix, world)) {
                continue;
            }
            CraftingGridLogic.RecipeMatch match = new Match(each.recipe, each.repeatable);
            ItemStack output = CraftingGridState.normalize(match.result(grid));
            if (output != null && !containsSame(outputs, output)) {
                outputs.add(output);
                result.add(match);
            }
        }
        if (result.size() < 2) {
            result.clear();
        }
        return result;
    }

    private static boolean containsSame(List<ItemStack> outputs, ItemStack output) {
        for (ItemStack each : outputs) {
            if (ItemStack.areItemStacksEqual(each, output)) {
                return true;
            }
        }
        return false;
    }

    /** The recipe that gives the wanted thing, or else the first one of the game's list. */
    public synchronized CraftingGridLogic.RecipeMatch lookup(World world, ItemStack[] grid, ItemStack wanted) {
        if (wanted != null) {
            for (CraftingGridLogic.RecipeMatch match : choices(world, grid)) {
                if (ItemStack.areItemStacksEqual(match.result(grid), wanted)) {
                    return match;
                }
            }
        }
        return lookup(world, grid);
    }

    private int[] candidatesOf(Item[] items, int count) {
        ItemSet set = new ItemSet(items, count);
        int[] possible = candidates.get(set);
        if (possible == null) {
            possible = findCandidates(items, count);
            candidates.put(set, possible);
        }
        return possible;
    }

    /** The first recipe of the game's list that matches this grid, or null. */
    public synchronized CraftingGridLogic.RecipeMatch lookup(World world, ItemStack[] grid) {
        if (grid == null || grid.length != CraftingGridState.SLOTS) {
            return null;
        }
        ItemKey[] keys = new ItemKey[grid.length];
        Item[] items = new Item[grid.length];
        int count = 0;
        for (int i = 0; i < grid.length; i++) {
            ItemStack stack = CraftingGridState.normalize(grid[i]);
            if (stack != null) {
                keys[i] = ItemKey.of(stack);
                items[count++] = stack.getItem();
            }
        }
        if (count == 0) {
            return null;
        }
        // The game looks for a repair of two equal tools before it looks at any recipe.
        if (isRepairGrid(grid)) {
            return new Match(null, false);
        }
        if (!refresh()) {
            return null;
        }
        InventoryCrafting matrix = CraftingGridLogic.matrixOf(grid);
        GridKey key = new GridKey(keys);
        Found found = exact.get(key);
        if (found != null && (found.repeatable || matches(found.recipe, matrix, world))) {
            return new Match(found.recipe, found.repeatable);
        }
        int[] possible = candidatesOf(items, count);
        for (int i = 0; i < possible.length; i++) {
            IRecipe recipe = recipes[possible[i]];
            if (matches(recipe, matrix, world)) {
                found = new Found(recipe, dependsOnKindsOnly(recipe));
                exact.put(key, found);
                return new Match(recipe, found.repeatable);
            }
        }
        return null;
    }

    /** Reads the recipe list again when it was announced as changed, replaced, or has another size. */
    private boolean refresh() {
        List<IRecipe> list;
        try {
            list = table.recipes();
        } catch (RuntimeException e) {
            return false;
        } catch (LinkageError e) {
            return false;
        }
        if (list == null) {
            return false;
        }
        long now = RECIPE_EPOCH.get();
        if (list == source && now == epoch
            && list.size() == recipes.length
            && (recipes.length == 0 || list.get(recipes.length - 1) == recipes[recipes.length - 1])) {
            return true;
        }
        exact.clear();
        candidates.clear();
        all.clear();
        recipes = list.toArray(new IRecipe[0]);
        ingredients = new Object[recipes.length];
        ingredientCounts = new byte[recipes.length];
        Map<Class<?>, Boolean> own = new HashMap<Class<?>, Boolean>();
        for (int i = 0; i < recipes.length; i++) {
            ingredients[i] = recipes[i] == null ? null : ingredientsOf(recipes[i], own);
            ingredientCounts[i] = (byte) Math.min(Byte.MAX_VALUE, countOf(ingredients[i]));
        }
        source = list;
        epoch = now;
        return true;
    }

    private static Object ingredientsOf(IRecipe recipe, Map<Class<?>, Boolean> ownMatching) {
        Class<?> type = recipe.getClass();
        Boolean own = ownMatching.get(type);
        if (own == null) {
            own = Boolean.valueOf(hasOwnMatching(type));
            ownMatching.put(type, own);
        }
        if (own.booleanValue()) {
            return null;
        }
        try {
            if (recipe instanceof ShapedRecipes) {
                return ((ShapedRecipes) recipe).recipeItems;
            }
            if (recipe instanceof ShapelessRecipes) {
                return ((ShapelessRecipes) recipe).recipeItems;
            }
            if (recipe instanceof ShapedOreRecipe) {
                return ((ShapedOreRecipe) recipe).getInput();
            }
            if (recipe instanceof ShapelessOreRecipe) {
                return ((ShapelessOreRecipe) recipe).getInput();
            }
        } catch (RuntimeException e) {
            return null;
        } catch (LinkageError e) {
            return null;
        }
        return null;
    }

    /**
     * True for a class that decides itself what it matches. GregTech's own recipe classes only add
     * conditions to those of Forge, and there are tens of thousands of them, so they count as known.
     */
    private static boolean hasOwnMatching(Class<?> type) {
        for (Class<?> each = type; each != null; each = each.getSuperclass()) {
            if (each == ShapedRecipes.class || each == ShapelessRecipes.class
                || each == ShapedOreRecipe.class
                || each == ShapelessOreRecipe.class) {
                return false;
            }
            if (each.getName()
                .startsWith("gregtech.")) {
                continue;
            }
            try {
                for (Method method : each.getDeclaredMethods()) {
                    Class<?>[] parameters = method.getParameterTypes();
                    if (method.getReturnType() == boolean.class && parameters.length == 2
                        && parameters[0] == InventoryCrafting.class) {
                        return true;
                    }
                }
            } catch (LinkageError e) {
                return true;
            }
        }
        return true;
    }

    private static int countOf(Object all) {
        int count = 0;
        if (all instanceof Object[]) {
            for (Object each : (Object[]) all) {
                if (each != null) {
                    count++;
                }
            }
        } else if (all instanceof List) {
            for (Object each : (List<?>) all) {
                if (each != null) {
                    count++;
                }
            }
        }
        return count;
    }

    private int[] findCandidates(Item[] items, int count) {
        int[] result = new int[16];
        int size = 0;
        for (int i = 0; i < recipes.length; i++) {
            if (recipes[i] == null) {
                continue;
            }
            Object all = ingredients[i];
            if (all != null && (ingredientCounts[i] != count || !couldMatch(all, items, count))) {
                continue;
            }
            if (size == result.length) {
                result = Arrays.copyOf(result, size * 2);
            }
            result[size++] = i;
        }
        return Arrays.copyOf(result, size);
    }

    /** False only when one of the ingredients is certainly not in the grid. */
    private static boolean couldMatch(Object all, Item[] items, int count) {
        if (all instanceof Object[]) {
            for (Object each : (Object[]) all) {
                if (each != null && !accepts(each, items, count)) {
                    return false;
                }
            }
        } else {
            for (Object each : (List<?>) all) {
                if (each != null && !accepts(each, items, count)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean accepts(Object ingredient, Item[] items, int count) {
        if (ingredient instanceof ItemStack) {
            Item item = ((ItemStack) ingredient).getItem();
            for (int i = 0; i < count; i++) {
                if (items[i] == item) {
                    return true;
                }
            }
            return false;
        }
        if (ingredient instanceof List) {
            List<?> list = (List<?>) ingredient;
            for (int i = 0; i < list.size(); i++) {
                Object each = list.get(i);
                if (each instanceof ItemStack && accepts(each, items, count)) {
                    return true;
                }
            }
            return false;
        }
        return true;
    }

    private boolean matches(IRecipe recipe, InventoryCrafting matrix, World world) {
        asked++;
        try {
            return recipe.matches(matrix, world);
        } catch (RuntimeException e) {
            return false;
        } catch (LinkageError e) {
            return false;
        }
    }

    /** The plain recipes of Minecraft and Forge look at item, damage and NBT and at nothing else. */
    private static boolean dependsOnKindsOnly(IRecipe recipe) {
        Class<?> type = recipe.getClass();
        return type == ShapedRecipes.class || type == ShapelessRecipes.class
            || type == ShapedOreRecipe.class
            || type == ShapelessOreRecipe.class;
    }

    private static boolean isRepairGrid(ItemStack[] grid) {
        ItemStack[] two = twoStacks(grid);
        return two != null && two[0].getItem() == two[1].getItem()
            && two[0].stackSize == 1
            && two[1].stackSize == 1
            && two[0].getItem()
                .isRepairable();
    }

    private static ItemStack[] twoStacks(ItemStack[] grid) {
        ItemStack[] two = new ItemStack[2];
        int count = 0;
        for (int i = 0; i < grid.length; i++) {
            ItemStack stack = CraftingGridState.normalize(grid[i]);
            if (stack == null) {
                continue;
            }
            if (count == 2) {
                return null;
            }
            two[count++] = stack;
        }
        return count == 2 ? two : null;
    }

    /** As in {@code CraftingManager.findMatchingRecipe}. */
    private static ItemStack repairResult(ItemStack[] grid) {
        ItemStack[] two = twoStacks(grid);
        Item item = two[0].getItem();
        int max = item.getMaxDamage();
        int left = max - two[0].getItemDamageForDisplay();
        int right = max - two[1].getItemDamageForDisplay();
        int combined = left + right + max * 5 / 100;
        return new ItemStack(item, 1, Math.max(0, max - combined));
    }

    private static final class Found {

        final IRecipe recipe;
        final boolean repeatable;

        Found(IRecipe recipe, boolean repeatable) {
            this.recipe = recipe;
            this.repeatable = repeatable;
        }
    }

    private static final class Match implements CraftingGridLogic.RecipeMatch {

        private final IRecipe recipe;
        private final boolean repeatable;

        /** No recipe means the repair of two tools. */
        Match(IRecipe recipe, boolean repeatable) {
            this.recipe = recipe;
            this.repeatable = repeatable;
        }

        @Override
        public ItemStack result(ItemStack[] grid) {
            if (recipe == null) {
                return isRepairGrid(grid) ? repairResult(grid) : null;
            }
            try {
                ItemStack result = recipe.getCraftingResult(CraftingGridLogic.matrixOf(grid));
                return result == null ? null : result.copy();
            } catch (RuntimeException e) {
                return null;
            } catch (LinkageError e) {
                return null;
            }
        }

        @Override
        public boolean repeatable() {
            return repeatable;
        }
    }

    private static final class GridKey {

        private final ItemKey[] keys;
        private final int hash;

        GridKey(ItemKey[] keys) {
            this.keys = keys;
            this.hash = Arrays.hashCode(keys);
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof GridKey && hash == ((GridKey) other).hash
                && Arrays.equals(keys, ((GridKey) other).keys);
        }
    }

    /** The items of a grid with their number of slots, without places, damage and NBT. */
    private static final class ItemSet {

        private final Map<Item, Integer> slots = new HashMap<Item, Integer>();

        ItemSet(Item[] items, int count) {
            for (int i = 0; i < count; i++) {
                Integer old = slots.get(items[i]);
                slots.put(items[i], Integer.valueOf(old == null ? 1 : old.intValue() + 1));
            }
        }

        @Override
        public int hashCode() {
            return slots.hashCode();
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof ItemSet && slots.equals(((ItemSet) other).slots);
        }
    }
}
