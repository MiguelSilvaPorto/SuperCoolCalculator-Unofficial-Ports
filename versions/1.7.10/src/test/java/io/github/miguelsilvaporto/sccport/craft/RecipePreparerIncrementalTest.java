package io.github.miguelsilvaporto.sccport.craft;

import static io.github.miguelsilvaporto.sccport.craft.RecipeCacheTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;

import org.apache.logging.log4j.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class RecipePreparerIncrementalTest {

    @TempDir
    File tempDir;

    private static NBTTagCompound tooDeepTag() {
        NBTTagCompound root = new NBTTagCompound();
        NBTTagCompound current = root;
        for (int i = 0; i < 600; i++) {
            NBTTagCompound child = new NBTTagCompound();
            current.setTag("nested", child);
            current = child;
        }
        return root;
    }

    private static ItemStack taggedListOutput(Item item, int value) {
        ItemStack stack = stack(item, 1);
        NBTTagCompound tag = new NBTTagCompound();
        NBTTagList list = new NBTTagList();
        list.appendTag(new NBTTagInt(value));
        tag.setTag("list", list);
        stack.stackTagCompound = tag;
        return stack;
    }

    private static Logger silentLogger() {
        return (Logger) Proxy.newProxyInstance(
            RecipePreparerIncrementalTest.class.getClassLoader(),
            new Class<?>[] { Logger.class },
            (proxy, method, args) -> {
                if (method.getReturnType() == boolean.class) {
                    return Boolean.FALSE;
                }
                return null;
            });
    }

    private static final class ThrowingRecipe extends ShapedRecipes {

        private final boolean failMatch;

        ThrowingRecipe(ItemStack input, ItemStack output, boolean failMatch) {
            super(1, 1, new ItemStack[] { input }, output);
            this.failMatch = failMatch;
        }

        @Override
        public boolean matches(InventoryCrafting inv, World world) {
            if (failMatch) {
                throw new IllegalStateException("invented match boom");
            }
            return super.matches(inv, world);
        }

        @Override
        public ItemStack getCraftingResult(InventoryCrafting inv) {
            if (!failMatch) {
                throw new IllegalStateException("invented result boom");
            }
            return super.getCraftingResult(inv);
        }
    }

    private static final class UnknownRecipe implements IRecipe {

        private final ItemStack output;

        UnknownRecipe(ItemStack output) {
            this.output = output;
        }

        @Override
        public boolean matches(InventoryCrafting inv, World world) {
            return true;
        }

        @Override
        public ItemStack getCraftingResult(InventoryCrafting inv) {
            return output.copy();
        }

        @Override
        public int getRecipeSize() {
            return 1;
        }

        @Override
        public ItemStack getRecipeOutput() {
            return output.copy();
        }
    }

    @Test
    void sixtyFiveThousandRecipesWithNbtBrokenThrowingAndAListChangeWhileReading() throws Exception {
        int count = 65000;
        RecipeCacheTestSupport.Names names = new RecipeCacheTestSupport.Names();
        Item base = names.item("test:base");
        ItemStack baseStack = stack(base, 1);
        NBTTagCompound deep = tooDeepTag();
        List<IRecipe> live = new ArrayList<IRecipe>(count + 1);
        ItemStack taggedKeyStack = null;
        ItemKey firstKey = null;

        for (int i = 0; i < count; i++) {
            Item output = new Item();
            ItemStack outputStack = stack(output, 1);
            if (i == 0) {
                firstKey = ItemKey.of(outputStack);
            }
            IRecipe recipe;
            if (i % 1000 == 1) {
                // Broken NBT item: its own capture must fail without hurting the others.
                outputStack.stackTagCompound = deep;
                recipe = new ShapedRecipes(1, 1, new ItemStack[] { baseStack }, outputStack);
            } else if (i % 5000 == 4) {
                // Broken item: zero-sized output cannot be a valid result.
                recipe = new ShapedRecipes(1, 1, new ItemStack[] { baseStack }, stack(output, 0));
            } else if (i % 1300 == 2) {
                recipe = new ThrowingRecipe(baseStack, outputStack, (i & 1) == 0);
            } else if (i % 3000 == 3) {
                recipe = new UnknownRecipe(outputStack);
            } else if (i % 50 == 0) {
                outputStack = taggedListOutput(output, i);
                if (i == 100) {
                    taggedKeyStack = outputStack.copy();
                }
                recipe = new ShapedRecipes(1, 1, new ItemStack[] { baseStack }, outputStack);
            } else {
                recipe = new ShapedRecipes(1, 1, new ItemStack[] { baseStack }, outputStack);
            }
            live.add(recipe);
        }
        // Make sure the NBT-list sample we assert on is actually in the list.
        if (taggedKeyStack == null) {
            Item taggedItem = new Item();
            taggedKeyStack = taggedListOutput(taggedItem, 100);
            live.set(100, new ShapedRecipes(1, 1, new ItemStack[] { baseStack }, taggedKeyStack.copy()));
        }

        final TestRecipeInput input = new TestRecipeInput();
        input.recipes.addAll(live);
        final Item changedItem = new Item();
        final IRecipe changedRecipe = new ShapedRecipes(1, 1, new ItemStack[] { baseStack }, stack(changedItem, 1));
        // Change the list in the middle of the incremental capture, while it is being read.
        IRecipe mutatingRecipe = new ShapedRecipes(1, 1, new ItemStack[] { baseStack }, stack(new Item(), 1)) {

            private boolean mutated;

            @Override
            public ItemStack getRecipeOutput() {
                if (!mutated) {
                    mutated = true;
                    input.recipes.remove(0);
                    input.recipes.add(changedRecipe);
                }
                return super.getRecipeOutput();
            }
        };
        input.recipes.set(2, mutatingRecipe);
        File cacheFile = new File(tempDir, "invented-65k.cache");
        RecipePreparer preparer = new RecipePreparer(input, cacheFile, names, silentLogger(), 0, 20);
        preparer.start();

        long longestPiece = 0L;
        long totalTicks = 0L;
        List<Long> tickDurations = new ArrayList<Long>();

        boolean finished = false;
        for (int iteration = 0; iteration < 200000; iteration++) {
            long before = System.nanoTime();
            preparer.tick(5_000_000L);
            long elapsed = System.nanoTime() - before;
            longestPiece = Math.max(longestPiece, elapsed);
            tickDurations.add(Long.valueOf(elapsed));
            totalTicks++;
            RecipePreparer.State state = preparer.getState();
            if (state == RecipePreparer.State.READY || state == RecipePreparer.State.FAILED) {
                finished = true;
                break;
            }
            Thread.sleep(1L);
        }
        assertTrue(finished, "preparation did not finish");
        assertTrue(preparer.isReady(), String.valueOf(preparer.getNotReadyReason()));
        RecipeCache cache = preparer.getCache();
        assertEquals(count, cache.getRecipeCount());
        assertTrue(cache.getUsableRecipeCount() > 64000, "usable=" + cache.getUsableRecipeCount());
        assertTrue(cache.getUnknownCount() > 0);
        assertTrue(cache.getFailedCount() >= 60, "failed=" + cache.getFailedCount());
        assertTrue(cache.getRefusedCount() > 0);
        assertEquals(count, cache.getUsableRecipeCount() + cache.getLeftOutCount());
        assertEquals(
            ItemKey.of(stack(changedItem, 1)),
            cache.recipesFor(ItemKey.of(stack(changedItem, 1)))
                .get(0)
                .getOutputKey());
        assertTrue(
            cache.recipesFor(firstKey)
                .isEmpty(),
            "the recipe removed during reading must not remain in the final index");
        assertEquals(
            1,
            cache.recipesFor(ItemKey.of(taggedKeyStack))
                .size());
        assertTrue(
            cache.getAnalysis()
                .getDepths()
                .containsKey(ItemKey.of(taggedKeyStack)));
        assertTrue(totalTicks > 10L, "65k recipes should be processed in many small pieces");
        List<Long> sorted = new ArrayList<Long>(tickDurations);
        Collections.sort(sorted);
        double medianMs = sorted.get(sorted.size() / 2) / 1_000_000.0;
        double p95Ms = sorted.get((int) (sorted.size() * 0.95)) / 1_000_000.0;
        double longestMs = longestPiece / 1_000_000.0;
        System.out.println(
            "65,000 recipes: longest single main-thread piece = " + String.format("%.2f", longestMs)
                + " ms wall (median "
                + String.format("%.2f", medianMs)
                + " ms, p95 "
                + String.format("%.2f", p95Ms)
                + " ms) over "
                + totalTicks
                + " ticks, budget "
                + (5_000_000L / 1_000_000L)
                + " ms");
        assertTrue(medianMs < 10.0, "median piece was " + medianMs + " ms (budget was 5 ms)");
        assertTrue(p95Ms < 25.0, "p95 piece was " + p95Ms + " ms (budget was 5 ms)");
        assertTrue(
            longestPiece < 250_000_000L,
            "longest single piece was " + longestMs + " ms (budget was 5 ms; includes JVM pauses)");
    }
}
