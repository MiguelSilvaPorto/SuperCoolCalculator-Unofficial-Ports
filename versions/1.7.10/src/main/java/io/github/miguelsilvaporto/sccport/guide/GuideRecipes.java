/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Recipe pictures of the manual: a crafting-table grid or a Star Forge input + matter reaction,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), client/guide/GuideRecipes.java.
 * The 1.7.10 port reads Forge's CraftingManager (vanilla and Ore Dictionary recipes) and the
 * port's own ForgeRecipes table. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.guide;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.item.crafting.ShapelessRecipes;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.oredict.ShapelessOreRecipe;

import io.github.miguelsilvaporto.sccport.forge.ForgeRecipe;
import io.github.miguelsilvaporto.sccport.forge.ForgeRecipes;

/** Looks up one recipe picture for an item shown in the manual. */
public final class GuideRecipes {

    private static final int MAX_OPTIONS = 64;
    private static final Field SHAPED_ORE_WIDTH = findField(ShapedOreRecipe.class, "width");
    private static final Field SHAPED_ORE_HEIGHT = findField(ShapedOreRecipe.class, "height");

    public static final class Shown {

        private final List<List<ItemStack>> slots;
        private final ItemStack result;
        private final boolean forge;
        private final long energy;

        private Shown(List<List<ItemStack>> slots, ItemStack result, boolean forge, long energy) {
            List<List<ItemStack>> copy = new ArrayList<List<ItemStack>>(slots.size());
            for (List<ItemStack> slot : slots) {
                copy.add(
                    slot == null ? Collections.<ItemStack>emptyList()
                        : Collections.unmodifiableList(new ArrayList<ItemStack>(slot)));
            }
            this.slots = Collections.unmodifiableList(copy);
            this.result = result == null ? null : result.copy();
            this.forge = forge;
            this.energy = energy;
        }

        public boolean forge() {
            return forge;
        }

        public long energy() {
            return energy;
        }

        public ItemStack result() {
            return result == null ? null : result.copy();
        }

        public int slotCount() {
            return slots.size();
        }

        public List<ItemStack> options(int slot) {
            if (slot < 0 || slot >= slots.size()) {
                return Collections.emptyList();
            }
            List<ItemStack> copy = new ArrayList<ItemStack>();
            for (ItemStack stack : slots.get(slot)) {
                copy.add(stack.copy());
            }
            return copy;
        }

        /** The item shown in a slot at a point in time, cycling through ore alternatives once a second. */
        public ItemStack at(int slot, long millis) {
            if (slot < 0 || slot >= slots.size()) {
                return null;
            }
            List<ItemStack> options = slots.get(slot);
            if (options.isEmpty()) {
                return null;
            }
            long seconds = Math.max(0L, millis / 1000L);
            ItemStack stack = options.get((int) (seconds % options.size()));
            return stack == null ? null : stack.copy();
        }

        public ItemStack at(int slot) {
            return at(slot, System.currentTimeMillis());
        }
    }

    private static final Shown NONE = new Shown(Collections.<List<ItemStack>>emptyList(), null, false, 0L);
    private static final Map<Item, Map<Integer, Shown>> CACHE = new IdentityHashMap<Item, Map<Integer, Shown>>();
    private static volatile List<IRecipe> tableOverride;

    private GuideRecipes() {}

    /** Drops cached lookups; call after a recipe list changes (resource reload or tests). */
    public static synchronized void clearCache() {
        CACHE.clear();
    }

    /** Test hook: use these crafting recipes instead of the live CraftingManager. */
    static void setCraftingRecipesForTests(List<IRecipe> recipes) {
        tableOverride = recipes == null ? null : Collections.unmodifiableList(new ArrayList<IRecipe>(recipes));
        clearCache();
    }

    public static Shown of(ItemStack target) {
        if (target == null || target.getItem() == null || target.stackSize <= 0) {
            return null;
        }
        Item item = target.getItem();
        int damage = target.getItemDamage();
        synchronized (GuideRecipes.class) {
            Map<Integer, Shown> byDamage = CACHE.get(item);
            if (byDamage != null && byDamage.containsKey(damage)) {
                Shown cached = byDamage.get(damage);
                return cached == NONE ? null : cached;
            }
            Shown found = find(item, damage);
            if (byDamage == null) {
                byDamage = new java.util.HashMap<Integer, Shown>();
                CACHE.put(item, byDamage);
            }
            byDamage.put(damage, found == null ? NONE : found);
            return found;
        }
    }

    private static Shown find(Item item, int damage) {
        Shown best = null;
        int bestRank = Integer.MAX_VALUE;
        for (IRecipe recipe : tableRecipes()) {
            if (recipe == null) {
                continue;
            }
            try {
                ItemStack result = recipe.getRecipeOutput();
                if (result == null || result.getItem() == null || result.getItem() != item) {
                    continue;
                }
                int rank = result.getItemDamage() == damage ? 0 : 1;
                if (rank >= bestRank) {
                    continue;
                }
                Shown shown = convertTable(recipe, result);
                if (shown != null) {
                    best = shown;
                    bestRank = rank;
                    if (rank == 0) {
                        break;
                    }
                }
            } catch (Throwable ignored) {
                // One broken recipe from another mod must not take the other recipes with it.
            }
        }
        if (best != null) {
            return best;
        }
        for (ForgeRecipe recipe : forgeRecipes()) {
            if (recipe == null || recipe.result() == null
                || recipe.result()
                    .getItem() != item) {
                continue;
            }
            try {
                List<ItemStack> input = copyList(
                    recipe.input()
                        .displayStacks(recipe.inputCount()));
                List<ItemStack> matter = copyList(
                    recipe.matter()
                        .displayStacks(recipe.matterCount()));
                List<List<ItemStack>> slots = new ArrayList<List<ItemStack>>(2);
                slots.add(input);
                slots.add(matter);
                return new Shown(slots, recipe.result(), true, recipe.energy());
            } catch (Throwable ignored) {
                // try the next forge row
            }
        }
        return null;
    }

    private static List<IRecipe> tableRecipes() {
        List<IRecipe> override = tableOverride;
        if (override != null) {
            return override;
        }
        try {
            List<IRecipe> live = CraftingManager.getInstance()
                .getRecipeList();
            return live == null ? Collections.<IRecipe>emptyList() : new ArrayList<IRecipe>(live);
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
    }

    private static List<ForgeRecipe> forgeRecipes() {
        try {
            return ForgeRecipes.forging();
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
    }

    private static Shown convertTable(IRecipe recipe, ItemStack result) {
        List<List<ItemStack>> slots = emptySlots();
        if (recipe instanceof ShapedOreRecipe) {
            ShapedOreRecipe shaped = (ShapedOreRecipe) recipe;
            Object[] input = shaped.getInput();
            if (input == null || input.length == 0) {
                return null;
            }
            int width = shapedOreWidth(shaped);
            int height = shapedOreHeight(shaped);
            if (!validDimensions(width, height, input.length)) {
                width = fallbackWidth(input.length);
                height = width <= 0 ? -1 : input.length / width;
            }
            if (!validDimensions(width, height, input.length)) {
                return null;
            }
            int offX = width == 1 ? 1 : 0;
            int offY = height == 1 ? 1 : 0;
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int index = y * width + x;
                    if (index < input.length) {
                        slots.set((y + offY) * 3 + x + offX, resolve(input[index]));
                    }
                }
            }
        } else if (recipe instanceof ShapelessOreRecipe) {
            List<?> input = ((ShapelessOreRecipe) recipe).getInput();
            if (input == null || input.isEmpty()) {
                return null;
            }
            for (int i = 0; i < input.size() && i < 9; i++) {
                slots.set(i, resolve(input.get(i)));
            }
        } else if (recipe instanceof ShapedRecipes) {
            ShapedRecipes shaped = (ShapedRecipes) recipe;
            ItemStack[] input = shaped.recipeItems;
            int width = shaped.recipeWidth;
            int height = shaped.recipeHeight;
            if (input == null || !validDimensions(width, height, input.length)) {
                return null;
            }
            int offX = width == 1 ? 1 : 0;
            int offY = height == 1 ? 1 : 0;
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int index = y * width + x;
                    if (index < input.length) {
                        slots.set((y + offY) * 3 + x + offX, resolve(input[index]));
                    }
                }
            }
        } else if (recipe instanceof ShapelessRecipes) {
            List<?> input = ((ShapelessRecipes) recipe).recipeItems;
            if (input == null || input.isEmpty()) {
                return null;
            }
            for (int i = 0; i < input.size() && i < 9; i++) {
                slots.set(i, resolve(input.get(i)));
            }
        } else {
            return null;
        }
        boolean any = false;
        for (List<ItemStack> slot : slots) {
            if (!slot.isEmpty()) {
                any = true;
                break;
            }
        }
        if (!any) {
            return null;
        }
        return new Shown(slots, result, false, 0L);
    }

    private static List<List<ItemStack>> emptySlots() {
        List<List<ItemStack>> slots = new ArrayList<List<ItemStack>>(9);
        for (int i = 0; i < 9; i++) {
            slots.add(Collections.<ItemStack>emptyList());
        }
        return slots;
    }

    private static boolean validDimensions(int width, int height, int length) {
        return width >= 1 && width <= 3
            && height >= 1
            && height <= 3
            && width * height <= length
            && length == width * height;
    }

    private static int fallbackWidth(int length) {
        if (length == 1) {
            return 1;
        }
        if (length == 4) {
            return 2;
        }
        if (length == 9) {
            return 3;
        }
        if (length % 3 == 0) {
            return 3;
        }
        if (length % 2 == 0) {
            return 2;
        }
        return length;
    }

    private static int shapedOreWidth(ShapedOreRecipe recipe) {
        return readInt(SHAPED_ORE_WIDTH, recipe);
    }

    private static int shapedOreHeight(ShapedOreRecipe recipe) {
        return readInt(SHAPED_ORE_HEIGHT, recipe);
    }

    private static int readInt(Field field, Object target) {
        if (field == null) {
            return -1;
        }
        try {
            return field.getInt(target);
        } catch (Throwable ignored) {
            return -1;
        }
    }

    private static Field findField(Class<?> type, String name) {
        try {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static List<ItemStack> resolve(Object value) {
        List<ItemStack> out = new ArrayList<ItemStack>();
        collect(value, out, 0);
        if (out.size() > MAX_OPTIONS) {
            return new ArrayList<ItemStack>(out.subList(0, MAX_OPTIONS));
        }
        return out;
    }

    private static void collect(Object value, List<ItemStack> out, int depth) {
        if (value == null || out.size() >= MAX_OPTIONS || depth > 3) {
            return;
        }
        try {
            if (value instanceof ItemStack) {
                add(out, (ItemStack) value);
            } else if (value instanceof Item) {
                add(out, new ItemStack((Item) value, 1, 0));
            } else if (value instanceof Block) {
                Item item = Item.getItemFromBlock((Block) value);
                if (item != null) {
                    add(out, new ItemStack(item, 1, 0));
                }
            } else if (value instanceof String) {
                List<ItemStack> ores = OreDictionary.getOres((String) value);
                if (ores != null) {
                    for (ItemStack stack : ores) {
                        add(out, stack);
                        if (out.size() >= MAX_OPTIONS) {
                            break;
                        }
                    }
                }
            } else if (value instanceof Iterable) {
                for (Object element : (Iterable<?>) value) {
                    collect(element, out, depth + 1);
                    if (out.size() >= MAX_OPTIONS) {
                        break;
                    }
                }
            }
        } catch (Throwable ignored) {
            // Unsupported ingredient classes are simply not pictured.
        }
    }

    private static void add(List<ItemStack> out, ItemStack stack) {
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return;
        }
        for (ItemStack existing : out) {
            if (sameStack(existing, stack)) {
                return;
            }
        }
        out.add(stack.copy());
    }

    private static boolean sameStack(ItemStack first, ItemStack second) {
        if (first.getItem() != second.getItem() || first.getItemDamage() != second.getItemDamage()) {
            return false;
        }
        if (first.stackTagCompound == null) {
            return second.stackTagCompound == null;
        }
        return second.stackTagCompound != null && first.stackTagCompound.equals(second.stackTagCompound);
    }

    private static List<ItemStack> copyList(List<ItemStack> list) {
        List<ItemStack> copy = new ArrayList<ItemStack>();
        if (list != null) {
            for (ItemStack stack : list) {
                if (stack != null && stack.getItem() != null && stack.stackSize > 0) {
                    copy.add(stack.copy());
                }
            }
        }
        return copy;
    }
}
