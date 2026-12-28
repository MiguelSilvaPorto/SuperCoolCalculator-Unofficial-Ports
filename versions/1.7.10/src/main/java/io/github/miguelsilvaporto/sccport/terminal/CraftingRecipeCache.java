/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Grid content cache around the 1.7.10 CraftingManager lookup and SlotCrafting result rules.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.lang.reflect.Field;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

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
 * Remembers the recipe found for a 3x3 grid by the kinds in its nine slots. The lookup itself is
 * the expensive part (CraftingManager scans every recipe), while a remembered recipe only needs
 * its own {@code matches} when the grid content could have changed for a recipe whose matching is
 * not limited to the kinds. The cache is small and shared by every player's terminal; it is
 * cleared whenever the recipe list changes.
 */
public final class CraftingRecipeCache {

    public interface RecipeTable {

        List<IRecipe> recipes();
    }

    public static final int DEFAULT_CAPACITY = 64;

    private static final AtomicLong RECIPE_EPOCH = new AtomicLong();

    private static final CraftingRecipeCache VANILLA = new CraftingRecipeCache(new RecipeTable() {

        @Override
        public List<IRecipe> recipes() {
            CraftingManager manager = CraftingManager.getInstance();
            return manager == null ? null : manager.getRecipeList();
        }
    }, DEFAULT_CAPACITY);

    private static final Field SHAPED_COPY_NBT_FIELD = shapedCopyNbtField();

    private final RecipeTable table;
    private final int capacity;
    private final Map<GridKey, Cached> entries = new LinkedHashMap<GridKey, Cached>(16, 0.75F, true);
    private long epoch = RECIPE_EPOCH.get();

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
    }

    /** The cache shared by every crafting terminal on the server. */
    public static CraftingRecipeCache vanilla() {
        return VANILLA;
    }

    /** Called when the recipe list is replaced or changed. */
    public static void recipesChanged() {
        RECIPE_EPOCH.incrementAndGet();
    }

    public static long recipeEpoch() {
        return RECIPE_EPOCH.get();
    }

    /** Visible for tests. */
    public synchronized int size() {
        refreshEpoch();
        return entries.size();
    }

    public synchronized void clear() {
        entries.clear();
        epoch = RECIPE_EPOCH.get();
    }

    private void refreshEpoch() {
        long current = RECIPE_EPOCH.get();
        if (current != epoch) {
            entries.clear();
            epoch = current;
        }
    }

    /** Returns the remembered recipe match for this grid, or null when there is no recipe. */
    public synchronized CraftingGridLogic.RecipeMatch lookup(World world, ItemStack[] grid) {
        if (grid == null || grid.length != CraftingGridState.SLOTS) {
            return null;
        }
        refreshEpoch();
        GridKey key = GridKey.of(grid);
        if (key == null) {
            return null;
        }
        Cached cached = entries.get(key);
        if (cached != null) {
            if (cached.verify(world, grid)) {
                return new Match(cached, world);
            }
            entries.remove(key);
        }
        if (isRepairGrid(grid)) {
            cached = new Cached(key, null, false);
            put(key, cached);
            return new Match(cached, world);
        }
        List<IRecipe> recipes = recipes();
        if (recipes == null) {
            return null;
        }
        for (int i = 0; i < recipes.size(); i++) {
            IRecipe recipe = recipes.get(i);
            if (recipe == null || !matchesRecipe(recipe, world, grid)) {
                continue;
            }
            cached = new Cached(key, recipe, isRepeatable(recipe, grid));
            put(key, cached);
            return new Match(cached, world);
        }
        return null;
    }

    private List<IRecipe> recipes() {
        try {
            return table.recipes();
        } catch (RuntimeException e) {
            return null;
        } catch (LinkageError e) {
            return null;
        }
    }

    private void put(GridKey key, Cached value) {
        entries.put(key, value);
        while (entries.size() > capacity) {
            Iterator<GridKey> iterator = entries.keySet()
                .iterator();
            if (!iterator.hasNext()) {
                break;
            }
            iterator.next();
            iterator.remove();
        }
    }

    private static boolean matchesRecipe(IRecipe recipe, World world, ItemStack[] grid) {
        try {
            return recipe.matches(CraftingGridLogic.matrixOf(grid), world);
        } catch (RuntimeException e) {
            return false;
        } catch (LinkageError e) {
            return false;
        }
    }

    private static ItemStack resultOfRecipe(IRecipe recipe, World world, ItemStack[] grid) {
        try {
            ItemStack result = recipe.getCraftingResult(CraftingGridLogic.matrixOf(grid));
            return result == null ? null : result.copy();
        } catch (RuntimeException e) {
            return null;
        } catch (LinkageError e) {
            return null;
        }
    }

    static boolean isRepairGrid(ItemStack[] grid) {
        if (grid == null) {
            return false;
        }
        int count = 0;
        ItemStack first = null;
        ItemStack second = null;
        for (int i = 0; i < grid.length; i++) {
            ItemStack stack = CraftingGridState.normalize(grid[i]);
            if (stack == null) {
                continue;
            }
            if (count == 0) {
                first = stack;
            } else if (count == 1) {
                second = stack;
            }
            count++;
            if (count > 2) {
                return false;
            }
        }
        if (count != 2 || first == null || second == null) {
            return false;
        }
        Item item = first.getItem();
        return item != null && item == second.getItem()
            && first.stackSize == 1
            && second.stackSize == 1
            && item.isRepairable();
    }

    private static ItemStack repairResult(ItemStack[] grid) {
        ItemStack first = null;
        ItemStack second = null;
        for (int i = 0; i < grid.length; i++) {
            ItemStack stack = CraftingGridState.normalize(grid[i]);
            if (stack == null) {
                continue;
            }
            if (first == null) {
                first = stack;
            } else if (second == null) {
                second = stack;
            } else {
                return null;
            }
        }
        if (first == null || second == null
            || first.getItem() == null
            || first.getItem() != second.getItem()
            || first.stackSize != 1
            || second.stackSize != 1) {
            return null;
        }
        Item item = first.getItem();
        int max = item.getMaxDamage();
        int left = max - first.getItemDamageForDisplay();
        int right = max - second.getItemDamageForDisplay();
        int combined = left + right + max * 5 / 100;
        int damage = max - combined;
        if (damage < 0) {
            damage = 0;
        }
        return new ItemStack(item, 1, damage);
    }

    private static boolean isRepeatable(IRecipe recipe, ItemStack[] grid) {
        if (recipe == null) {
            return false;
        }
        Class<?> type = recipe.getClass();
        if (type == ShapelessRecipes.class || type == ShapedOreRecipe.class || type == ShapelessOreRecipe.class) {
            return true;
        }
        if (type == ShapedRecipes.class) {
            if (SHAPED_COPY_NBT_FIELD != null) {
                try {
                    return !SHAPED_COPY_NBT_FIELD.getBoolean(recipe);
                } catch (IllegalAccessException e) {
                    return false;
                }
            }
            // Without knowing the copy flag, only grids whose inputs carry no NBT are a
            // constant result across crafts.
            for (int i = 0; i < grid.length; i++) {
                ItemStack stack = CraftingGridState.normalize(grid[i]);
                if (stack != null && stack.hasTagCompound()) {
                    return false;
                }
            }
            return true;
        }
        return false;
    }

    private static Field shapedCopyNbtField() {
        try {
            Field field = ShapedRecipes.class.getDeclaredField("field_92101_f");
            field.setAccessible(true);
            return field;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static final class Cached {

        final GridKey key;
        final IRecipe recipe;
        final boolean repeatable;

        Cached(GridKey key, IRecipe recipe, boolean repeatable) {
            this.key = key;
            this.recipe = recipe;
            this.repeatable = repeatable;
        }

        boolean verify(World world, ItemStack[] grid) {
            if (recipe == null) {
                return isRepairGrid(grid);
            }
            if (repeatable) {
                // Standard recipes' matches only depends on the item kind, damage and NBT that
                // are already part of the grid key; a different grid asks that recipe again.
                GridKey now = GridKey.of(grid);
                if (now != null && key.equals(now)) {
                    return true;
                }
                return matchesRecipe(recipe, world, grid);
            }
            return matchesRecipe(recipe, world, grid);
        }
    }

    private static final class Match implements CraftingGridLogic.RecipeMatch {

        private final Cached cached;
        private final World world;

        Match(Cached cached, World world) {
            this.cached = cached;
            this.world = world;
        }

        @Override
        public boolean matches(ItemStack[] grid) {
            if (grid == null || grid.length != CraftingGridState.SLOTS) {
                return false;
            }
            return cached.verify(world, grid);
        }

        @Override
        public ItemStack result(ItemStack[] grid) {
            if (grid == null || grid.length != CraftingGridState.SLOTS) {
                return null;
            }
            if (cached.recipe == null) {
                return isRepairGrid(grid) ? repairResult(grid) : null;
            }
            return resultOfRecipe(cached.recipe, world, grid);
        }

        @Override
        public boolean repeatable() {
            return cached.repeatable && cached.recipe != null;
        }
    }

    private static final class GridKey {

        private final ItemKey[] keys;
        private final int hash;

        private GridKey(ItemKey[] keys) {
            this.keys = keys;
            int value = 1;
            for (int i = 0; i < keys.length; i++) {
                value = 31 * value + (keys[i] == null ? 0 : keys[i].hashCode());
            }
            this.hash = value;
        }

        static GridKey of(ItemStack[] grid) {
            ItemKey[] keys = new ItemKey[CraftingGridState.SLOTS];
            for (int i = 0; i < keys.length; i++) {
                ItemStack stack = CraftingGridState.normalize(grid[i]);
                if (stack != null) {
                    ItemKey key = ItemKey.of(stack);
                    if (key == null) {
                        return null;
                    }
                    keys[i] = key;
                }
            }
            return new GridKey(keys);
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof GridKey)) {
                return false;
            }
            GridKey other = (GridKey) obj;
            if (hash != other.hash || keys.length != other.keys.length) {
                return false;
            }
            for (int i = 0; i < keys.length; i++) {
                if (keys[i] == null ? other.keys[i] != null : !keys[i].equals(other.keys[i])) {
                    return false;
                }
            }
            return true;
        }
    }
}
