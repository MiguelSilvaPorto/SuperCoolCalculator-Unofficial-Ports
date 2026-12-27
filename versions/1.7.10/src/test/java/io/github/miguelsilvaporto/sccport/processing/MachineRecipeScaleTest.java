package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import sun.misc.Unsafe;

/** Scale guard: 190,000 real GTRecipe objects must build the compact index within the task bounds. */
class MachineRecipeScaleTest {

    private static final int RECIPES = 190000;
    private static final long MAX_BYTES = 150L * 1024L * 1024L;
    private static final long MAX_NANOS = 3_000_000_000L;
    private static final Unsafe UNSAFE;

    static {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            UNSAFE = (Unsafe) field.get(null);
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @AfterEach
    void clear() {
        MachineRecipeCatalog.clear();
    }

    @Test
    void oneHundredNinetyThousandRecipesFitMemoryAndTimeBounds() throws Exception {
        Class<?> recipeClass = Class.forName("gregtech.api.util.GTRecipe");
        Field inputs = recipeClass.getField("mInputs");
        Field outputs = recipeClass.getField("mOutputs");
        Field enabled = recipeClass.getField("mEnabled");
        Field hidden = recipeClass.getField("mHidden");
        Field fake = recipeClass.getField("mFakeRecipe");
        Field special = recipeClass.getField("mSpecialValue");
        Item[] inputItems = new Item[100];
        Item[] outputItems = new Item[100];
        ItemStack[] inputStacks = new ItemStack[100];
        ItemStack[] outputStacks = new ItemStack[100];
        for (int i = 0; i < 100; i++) {
            inputItems[i] = item("scale_in_" + i);
            outputItems[i] = item("scale_out_" + i);
            inputStacks[i] = stack(inputItems[i], 1);
            outputStacks[i] = stack(outputItems[i], 1);
        }
        List<Object> recipes = new ArrayList<Object>(RECIPES);
        for (int i = 0; i < RECIPES; i++) {
            Object recipe = UNSAFE.allocateInstance(recipeClass);
            inputs.set(recipe, new ItemStack[] { inputStacks[i % 100] });
            if (i % 10 == 0) {
                outputs.set(recipe, new ItemStack[] { outputStacks[i % 100], outputStacks[(i + 1) % 100] });
            } else {
                outputs.set(recipe, new ItemStack[] { outputStacks[i % 100] });
            }
            enabled.setBoolean(recipe, true);
            hidden.setBoolean(recipe, false);
            fake.setBoolean(recipe, false);
            special.setInt(recipe, 0);
            recipes.add(recipe);
        }
        assertEquals(RECIPES, recipes.size());

        System.gc();
        Thread.sleep(50L);
        System.gc();
        long before = usedBytes();
        long start = System.nanoTime();
        MachineRecipeReadResult read = GregTechRecipeReader.readRecipes(recipes, "gregtech:gt.recipe.scale", "scale");
        MachineRecipeIndex index = MachineRecipeIndex.ofModels(read.models());
        long elapsed = System.nanoTime() - start;
        System.gc();
        Thread.sleep(50L);
        System.gc();
        long after = usedBytes();
        long delta = Math.max(0L, after - before);

        assertEquals(
            RECIPES,
            read.stats()
                .raw());
        assertEquals(
            RECIPES,
            read.stats()
                .itemRecipes());
        assertEquals(
            RECIPES + RECIPES / 10,
            read.stats()
                .itemTargets());
        assertEquals(
            RECIPES / 10,
            read.stats()
                .multiOutput());
        assertTrue(
            read.stats()
                .balanced(),
            read.stats()
                .summary());
        assertEquals(RECIPES, index.modelCount());
        assertEquals(RECIPES + RECIPES / 10, index.recipeCount());
        assertTrue(delta <= MAX_BYTES, "compact 190k index used " + (delta / (1024.0 * 1024.0)) + " MB (limit 150 MB)");
        assertTrue(elapsed <= MAX_NANOS, "compact 190k index took " + (elapsed / 1_000_000.0) + " ms (limit 3000 ms)");
        System.out.println(
            "MachineRecipeScaleTest: " + RECIPES
                + " recipes, "
                + String.format("%.1f", delta / (1024.0 * 1024.0))
                + " MB, "
                + String.format("%.1f", elapsed / 1_000_000.0)
                + " ms");
    }

    private static long usedBytes() {
        Runtime runtime = Runtime.getRuntime();
        return runtime.totalMemory() - runtime.freeMemory();
    }
}
