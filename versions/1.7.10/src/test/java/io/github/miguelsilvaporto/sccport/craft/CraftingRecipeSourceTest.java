package io.github.miguelsilvaporto.sccport.craft;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.item.crafting.ShapelessRecipes;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.oredict.ShapelessOreRecipe;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class CraftingRecipeSourceTest {

    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count, 0);
    }

    private static ItemStack stack(Item item, int count, int damage) {
        return new ItemStack(item, count, damage);
    }

    private static ItemStack tagged(ItemStack stack, String key, int value) {
        stack.stackTagCompound = new NBTTagCompound();
        stack.stackTagCompound.setInteger(key, value);
        return stack;
    }

    private static Object[] inputOf(ShapedOreRecipe recipe) throws Exception {
        Field field = ShapedOreRecipe.class.getDeclaredField("input");
        field.setAccessible(true);
        return (Object[]) field.get(recipe);
    }

    @SuppressWarnings("unchecked")
    private static List<Object> inputOf(ShapelessOreRecipe recipe) throws Exception {
        Field field = ShapelessOreRecipe.class.getDeclaredField("input");
        field.setAccessible(true);
        return (List<Object>) field.get(recipe);
    }

    @Test
    void readsShapedRecipeWithShapeAndWildcardDamage() {
        Item plank = TestItems.item();
        Item log = TestItems.item();
        Item out = TestItems.item();
        ItemStack wildcardLog = stack(log, 1, 32767);
        ShapedRecipes recipe = new ShapedRecipes(
            2,
            2,
            new ItemStack[] { wildcardLog, null, null, stack(plank, 1) },
            stack(out, 4));
        CraftingRecipeSource source = new CraftingRecipeSource(Collections.<IRecipe>singletonList(recipe));
        List<CraftRecipe> recipes = source.recipesFor(ItemKey.of(stack(out, 1)));
        assertEquals(1, recipes.size());
        CraftRecipe converted = recipes.get(0);
        assertEquals(4, converted.getOutputCount());
        assertEquals(
            2,
            converted.getIngredients()
                .size());
        assertTrue(
            converted.getIngredients()
                .get(0)
                .matches(stack(log, 1, 0)));
        assertTrue(
            converted.getIngredients()
                .get(0)
                .matches(stack(log, 1, 5)));
        assertFalse(
            converted.getIngredients()
                .get(0)
                .matches(stack(plank, 1, 5)));
        assertTrue(
            converted.getIngredients()
                .get(1)
                .matches(stack(plank, 1, 0)));

        // Wrong output count still uses the same key; wrong damage does not.
        assertEquals(
            1,
            source.recipesFor(ItemKey.of(stack(out, 100)))
                .size());
        assertTrue(
            source.recipesFor(ItemKey.of(stack(out, 1, 1)))
                .isEmpty());
    }

    @Test
    void readsShapelessRecipe() {
        Item a = TestItems.item();
        Item b = TestItems.item();
        Item out = TestItems.item();
        ShapelessRecipes recipe = new ShapelessRecipes(stack(out, 1), Arrays.asList(stack(a, 1), stack(b, 1)));
        CraftingRecipeSource source = new CraftingRecipeSource(Collections.<IRecipe>singletonList(recipe));
        List<CraftRecipe> recipes = source.recipesFor(ItemKey.of(stack(out, 1)));
        assertEquals(1, recipes.size());
        assertEquals(
            2,
            recipes.get(0)
                .getIngredients()
                .size());
        assertTrue(
            recipes.get(0)
                .getIngredients()
                .get(0)
                .matches(stack(a, 1)));
        assertTrue(
            recipes.get(0)
                .getIngredients()
                .get(1)
                .matches(stack(b, 1)));
    }

    @Test
    void readsOreDictionariesFromShapedAndShapelessOreRecipes() throws Exception {
        Item oreA = TestItems.item();
        Item oreB = TestItems.item();
        Item base = TestItems.item();
        Item out = TestItems.item();

        // Avoid OreDictionary's static vanilla table in a headless test: construct with concrete
        // stacks, then replace one input entry with the alternative list an ore dictionary makes.
        TestShapedOre shaped = new TestShapedOre(stack(out, 2), stack(oreA, 1), stack(base, 1));
        Object[] shapedInput = inputOf(shaped);
        shapedInput[0] = new ArrayList<ItemStack>(Arrays.asList(stack(oreA, 1), stack(oreB, 1)));

        TestShapelessOre shapeless = new TestShapelessOre(stack(out, 1), stack(oreA, 1));
        inputOf(shapeless).set(0, new ArrayList<ItemStack>(Arrays.asList(stack(oreA, 1), stack(oreB, 1))));

        CraftingRecipeSource source = new CraftingRecipeSource(Arrays.<IRecipe>asList(shaped, shapeless));
        List<CraftRecipe> recipes = source.recipesFor(ItemKey.of(stack(out, 1)));
        assertEquals(2, recipes.size());
        CraftRecipe shapedConverted = recipes.get(0);
        assertEquals(
            2,
            shapedConverted.getIngredients()
                .get(0)
                .getAccepted()
                .size());
        assertTrue(
            shapedConverted.getIngredients()
                .get(0)
                .matches(stack(oreB, 1)));
        assertEquals(2, shapedConverted.getOutputCount());
        CraftRecipe shapelessConverted = recipes.get(1);
        assertEquals(
            2,
            shapelessConverted.getIngredients()
                .get(0)
                .getAccepted()
                .size());
        assertTrue(
            shapelessConverted.getIngredients()
                .get(0)
                .matches(stack(oreA, 1)));
    }

    @Test
    void skipsSubclassThatDoesNotConfirmMatch() {
        Item base = TestItems.item();
        Item out = TestItems.item();
        ShapedRecipes rejected = new ShapedRecipes(1, 1, new ItemStack[] { stack(base, 1) }, stack(out, 1)) {

            @Override
            public boolean matches(InventoryCrafting inv, World world) {
                return false;
            }
        };
        CraftingRecipeSource source = new CraftingRecipeSource(Collections.<IRecipe>singletonList(rejected));
        assertTrue(
            source.recipesFor(ItemKey.of(stack(out, 1)))
                .isEmpty());
    }

    @Test
    void usesOutputCalculatedByRecipeSubclassAndSkipsWhenItReturnsNull() {
        Item base = TestItems.item();
        Item out = TestItems.item();
        ShapedRecipes custom = new ShapedRecipes(1, 1, new ItemStack[] { stack(base, 1) }, stack(out, 1)) {

            @Override
            public ItemStack getCraftingResult(InventoryCrafting inv) {
                ItemStack result = super.getCraftingResult(inv);
                result.stackTagCompound = new NBTTagCompound();
                result.stackTagCompound.setInteger("energy", 42);
                return result;
            }
        };
        ShapedRecipes broken = new ShapedRecipes(1, 1, new ItemStack[] { stack(base, 1) }, stack(out, 1)) {

            @Override
            public ItemStack getCraftingResult(InventoryCrafting inv) {
                return null;
            }
        };
        CraftingRecipeSource source = new CraftingRecipeSource(Arrays.<IRecipe>asList(custom, broken));
        ItemStack expectedOutput = tagged(stack(out, 1), "energy", 42);
        List<CraftRecipe> recipes = source.recipesFor(ItemKey.of(expectedOutput));
        assertEquals(1, recipes.size());
        assertEquals(
            42,
            recipes.get(0)
                .getOutput().stackTagCompound.getInteger("energy"));
        assertTrue(
            source.recipesFor(ItemKey.of(stack(out, 1)))
                .isEmpty());
    }

    @Test
    void subclassRequiringNbtConfirmsOnlyWithMatchingIngredientNbt() {
        Item base = TestItems.item();
        Item out = TestItems.item();
        ItemStack taggedBase = tagged(stack(base, 1), "tier", 2);
        ShapedRecipes accepted = new NbtRequiringRecipe(taggedBase, out);
        ShapedRecipes withoutNbt = new NbtRequiringRecipe(stack(base, 1), out);
        CraftingRecipeSource source = new CraftingRecipeSource(Arrays.<IRecipe>asList(accepted, withoutNbt));
        List<CraftRecipe> recipes = source.recipesFor(ItemKey.of(tagged(stack(out, 1), "kept", 77)));
        assertEquals(1, recipes.size());
        assertTrue(
            source.recipesFor(ItemKey.of(stack(out, 1)))
                .isEmpty());
        assertTrue(
            recipes.get(0)
                .getIngredients()
                .get(0)
                .matches(taggedBase));
        assertEquals(
            77,
            recipes.get(0)
                .getOutput().stackTagCompound.getInteger("kept"));
    }

    @Test
    void ignoresUnknownRecipeImplementations() {
        Item out = TestItems.item();
        IRecipe unknown = new IRecipe() {

            @Override
            public boolean matches(InventoryCrafting inv, World world) {
                return true;
            }

            @Override
            public ItemStack getCraftingResult(InventoryCrafting inv) {
                return stack(out, 1);
            }

            @Override
            public int getRecipeSize() {
                return 1;
            }

            @Override
            public ItemStack getRecipeOutput() {
                return stack(out, 1);
            }
        };
        CraftingRecipeSource source = new CraftingRecipeSource(Collections.<IRecipe>singletonList(unknown));
        assertTrue(
            source.recipesFor(ItemKey.of(stack(out, 1)))
                .isEmpty());
    }

    @Test
    void indexesLazilyOnceAndKeepsRecipeOrder() {
        Item base = TestItems.item();
        Item out = TestItems.item();
        ShapedRecipes first = new ShapedRecipes(1, 1, new ItemStack[] { stack(base, 1) }, stack(out, 1));
        ShapelessRecipes second = new ShapelessRecipes(stack(out, 2), Collections.singletonList(stack(base, 1)));
        CraftingRecipeSource source = new CraftingRecipeSource(Arrays.<IRecipe>asList(first, second));
        List<CraftRecipe> recipes = source.recipesFor(ItemKey.of(stack(out, 1)));
        assertEquals(2, recipes.size());
        assertEquals(
            1,
            recipes.get(0)
                .getOutputCount());
        assertEquals(
            2,
            recipes.get(1)
                .getOutputCount());
        List<CraftRecipe> again = source.recipesFor(ItemKey.of(stack(out, 1)));
        assertEquals(recipes, again);
        assertTrue(
            source.recipesFor(ItemKey.of(stack(TestItems.item(), 1)))
                .isEmpty());
    }

    private static final class TestShapedOre extends ShapedOreRecipe {

        private final ItemStack output;

        TestShapedOre(ItemStack output, ItemStack first, ItemStack second) {
            super(output.copy(), "XX", "X ", 'X', first);
            // Build a valid 2x1 recipe with our concrete stacks; replacement happens in the test.
            setInput(new Object[] { first.copy(), second.copy() });
            setDimensions(2, 1);
            this.output = output.copy();
        }

        private void setInput(Object[] input) {
            try {
                Field field = ShapedOreRecipe.class.getDeclaredField("input");
                field.setAccessible(true);
                field.set(this, input);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        }

        private void setDimensions(int width, int height) {
            try {
                Field widthField = ShapedOreRecipe.class.getDeclaredField("width");
                Field heightField = ShapedOreRecipe.class.getDeclaredField("height");
                widthField.setAccessible(true);
                heightField.setAccessible(true);
                widthField.setInt(this, width);
                heightField.setInt(this, height);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        }

        @Override
        public boolean matches(InventoryCrafting inv, World world) {
            return true;
        }

        @Override
        public ItemStack getCraftingResult(InventoryCrafting inv) {
            return output.copy();
        }
    }

    private static final class TestShapelessOre extends ShapelessOreRecipe {

        private final ItemStack output;

        TestShapelessOre(ItemStack output, ItemStack first) {
            super(output.copy(), first.copy());
            this.output = output.copy();
        }

        @Override
        public boolean matches(InventoryCrafting inv, World world) {
            return true;
        }

        @Override
        public ItemStack getCraftingResult(InventoryCrafting inv) {
            return output.copy();
        }
    }

    private static final class NbtRequiringRecipe extends ShapedRecipes {

        NbtRequiringRecipe(ItemStack input, Item output) {
            super(1, 1, new ItemStack[] { input.copy() }, stack(output, 1));
        }

        @Override
        public boolean matches(InventoryCrafting inv, World world) {
            if (!super.matches(inv, world)) {
                return false;
            }
            ItemStack ingredient = inv.getStackInSlot(0);
            return ingredient != null && ingredient.stackTagCompound != null
                && ingredient.stackTagCompound.getInteger("tier") == 2;
        }

        @Override
        public ItemStack getCraftingResult(InventoryCrafting inv) {
            ItemStack result = super.getCraftingResult(inv);
            result.stackTagCompound = new NBTTagCompound();
            result.stackTagCompound.setInteger("kept", 77);
            return result;
        }
    }
}
