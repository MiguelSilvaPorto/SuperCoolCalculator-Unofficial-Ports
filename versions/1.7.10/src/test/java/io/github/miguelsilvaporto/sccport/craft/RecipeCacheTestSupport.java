package io.github.miguelsilvaporto.sccport.craft;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.item.crafting.ShapelessRecipes;
import net.minecraft.world.World;
import net.minecraftforge.oredict.ShapedOreRecipe;

/** Shared test fixtures for recipe cache tests. */
final class RecipeCacheTestSupport {

    private RecipeCacheTestSupport() {}

    static final class Counter {

        int matches;
        int results;

        int confirmations() {
            return matches + results;
        }

        void reset() {
            matches = 0;
            results = 0;
        }
    }

    static final class Names implements ItemNames {

        private final Map<Item, String> byItem = new java.util.IdentityHashMap<Item, String>();
        private final Map<String, Item> byName = new LinkedHashMap<String, Item>();
        private int next = 1;

        Item item(String name) {
            Item item = new Item();
            byItem.put(item, name);
            byName.put(name, item);
            return item;
        }

        @Override
        public String nameOf(Item item) {
            if (item == null) {
                return null;
            }
            String name = byItem.get(item);
            if (name == null) {
                name = "test:auto" + next++;
                byItem.put(item, name);
                byName.put(name, item);
            }
            return name;
        }

        @Override
        public Item itemOf(String name) {
            return byName.get(name);
        }
    }

    static final class FakeOres implements OreEntries {

        private final Map<String, List<ItemStack>> entries = new LinkedHashMap<String, List<ItemStack>>();

        void register(String name, ItemStack... stacks) {
            List<ItemStack> list = new ArrayList<ItemStack>();
            for (ItemStack stack : stacks) {
                list.add(stack.copy());
            }
            entries.put(name, list);
        }

        List<ItemStack> list(String name) {
            return entries.get(name);
        }

        void add(String name, ItemStack stack) {
            entries.get(name)
                .add(stack.copy());
        }

        @Override
        public Map<String, List<ItemStack>> snapshot() {
            return entries;
        }
    }

    static final class CountingShaped extends ShapedRecipes {

        private final Counter counter;

        CountingShaped(Counter counter, int width, int height, ItemStack[] inputs, ItemStack output) {
            super(width, height, inputs, output);
            this.counter = counter;
        }

        @Override
        public boolean matches(InventoryCrafting inventory, World world) {
            counter.matches++;
            return super.matches(inventory, world);
        }

        @Override
        public ItemStack getCraftingResult(InventoryCrafting inventory) {
            counter.results++;
            return super.getCraftingResult(inventory);
        }
    }

    static final class LeavingContainerItem extends Item {

        private final Item empty;

        LeavingContainerItem(Item empty) {
            this.empty = empty;
        }

        @Override
        public boolean hasContainerItem(ItemStack stack) {
            return true;
        }

        @Override
        public ItemStack getContainerItem(ItemStack stack) {
            return new ItemStack(empty, 1);
        }
    }

    static final class CountingShapeless extends ShapelessRecipes {

        private final Counter counter;

        CountingShapeless(Counter counter, ItemStack output, List<ItemStack> inputs) {
            super(output, inputs);
            this.counter = counter;
        }

        @Override
        public boolean matches(InventoryCrafting inventory, World world) {
            counter.matches++;
            return super.matches(inventory, world);
        }

        @Override
        public ItemStack getCraftingResult(InventoryCrafting inventory) {
            counter.results++;
            return super.getCraftingResult(inventory);
        }
    }

    /**
     * ShapedOreRecipe whose input list can be set to a live ore-entry list. Its matches always
     * succeeds so it can represent ore alternatives without bootstrapping OreDictionary.
     */
    static final class CountingOreRecipe extends ShapedOreRecipe {

        private final Counter counter;
        private final ItemStack output;
        private static final Field INPUT = field("input");
        private static final Field WIDTH = field("width");
        private static final Field HEIGHT = field("height");

        CountingOreRecipe(Counter counter, ItemStack output, List<ItemStack> alternatives) {
            super(
                output.copy(),
                "X",
                'X',
                alternatives.isEmpty() ? output.copy()
                    : alternatives.get(0)
                        .copy());
            this.counter = counter;
            this.output = output.copy();
            try {
                INPUT.set(this, new Object[] { alternatives });
                WIDTH.setInt(this, 1);
                HEIGHT.setInt(this, 1);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        }

        private static Field field(String name) {
            try {
                Field field = ShapedOreRecipe.class.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        }

        @Override
        public boolean matches(InventoryCrafting inventory, World world) {
            counter.matches++;
            return true;
        }

        @Override
        public ItemStack getCraftingResult(InventoryCrafting inventory) {
            counter.results++;
            return output.copy();
        }
    }

    static ItemStack stack(Item item, int count) {
        return TestItems.stack(item, count);
    }

    static ItemStack tagged(Item item, int count, String key, int value) {
        return TestItems.withTag(TestItems.stack(item, count), key, value);
    }
}
