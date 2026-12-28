package io.github.miguelsilvaporto.sccport.craft;

import static io.github.miguelsilvaporto.sccport.craft.RecipeCacheTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;

import org.apache.logging.log4j.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.CraftingGridLogic;
import io.github.miguelsilvaporto.sccport.terminal.CraftingRecipeCache;

class RecipePreparerRobustnessTest {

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

    private static ItemStack withIntList(Item item, int value) {
        ItemStack stack = stack(item, 1);
        NBTTagCompound tag = new NBTTagCompound();
        NBTTagList list = new NBTTagList();
        list.appendTag(new NBTTagInt(value));
        tag.setTag("list", list);
        stack.stackTagCompound = tag;
        return stack;
    }

    private static final class ThrowingMatches extends ShapedRecipes {

        ThrowingMatches(ItemStack input, ItemStack output) {
            super(1, 1, new ItemStack[] { input }, output);
        }

        @Override
        public boolean matches(InventoryCrafting inv, World world) {
            throw new IllegalStateException("matches boom");
        }
    }

    private static final class ThrowingResult extends ShapedRecipes {

        ThrowingResult(ItemStack input, ItemStack output) {
            super(1, 1, new ItemStack[] { input }, output);
        }

        @Override
        public ItemStack getCraftingResult(InventoryCrafting inv) {
            throw new IllegalStateException("result boom");
        }
    }

    private static final class ThrowingMatchesCounting extends ShapedRecipes {

        final AtomicInteger matches = new AtomicInteger();
        final AtomicInteger outputs = new AtomicInteger();

        ThrowingMatchesCounting(ItemStack input, ItemStack output) {
            super(1, 1, new ItemStack[] { input }, output);
        }

        @Override
        public ItemStack getRecipeOutput() {
            outputs.incrementAndGet();
            return super.getRecipeOutput();
        }

        @Override
        public boolean matches(InventoryCrafting inv, World world) {
            matches.incrementAndGet();
            return super.matches(inv, world);
        }
    }

    private static final class EvilHashTag extends NBTTagCompound {

        @Override
        public NBTBase copy() {
            return this;
        }

        @Override
        public int hashCode() {
            throw new IllegalStateException("hash boom");
        }
    }

    private static final class ThrowingContainerItem extends Item {

        @Override
        public boolean hasContainerItem(ItemStack stack) {
            return true;
        }

        @Override
        public ItemStack getContainerItem(ItemStack stack) {
            throw new IllegalStateException("container boom");
        }
    }

    private static Logger capturingLogger(final List<String> errors, final List<String> infos) {
        return (Logger) Proxy.newProxyInstance(
            RecipePreparerRobustnessTest.class.getClassLoader(),
            new Class<?>[] { Logger.class },
            (proxy, method, args) -> {
                String name = method.getName();
                if (args != null && args.length == 1 && args[0] instanceof String) {
                    if ("error".equals(name)) {
                        errors.add((String) args[0]);
                    } else if ("info".equals(name)) {
                        infos.add((String) args[0]);
                    }
                }
                if (method.getReturnType() == boolean.class) {
                    return Boolean.FALSE;
                }
                return null;
            });
    }

    @Test
    void cacheSeesAMiddleRecipeReplacedWhileThePreparerCaptures() throws Exception {
        RecipeCacheTestSupport.Names names = new RecipeCacheTestSupport.Names();
        Item baseFirst = names.item("test:base_first");
        Item baseMid = names.item("test:base_mid");
        Item baseLast = names.item("test:base_last");
        Item outFirst = names.item("test:out_first");
        Item outOld = names.item("test:out_old");
        Item outNew = names.item("test:out_new");
        Item outLast = names.item("test:out_last");
        final TestRecipeInput input = new TestRecipeInput();
        input.recipes.add(new ShapedRecipes(1, 1, new ItemStack[] { stack(baseFirst, 1) }, stack(outFirst, 1)));
        input.recipes.add(new ShapedRecipes(1, 1, new ItemStack[] { stack(baseMid, 1) }, stack(outOld, 1)));
        input.recipes.add(new ShapedRecipes(1, 1, new ItemStack[] { stack(baseLast, 1) }, stack(outLast, 1)));
        CraftingRecipeCache cache = new CraftingRecipeCache(new CraftingRecipeCache.RecipeTable() {

            @Override
            public List<IRecipe> recipes() {
                return input.recipes;
            }
        });
        cache.prepare();
        RecipePreparer preparer = new RecipePreparer(
            input,
            new File(tempDir, "settle-cache.cache"),
            names,
            null,
            2,
            10);
        preparer.start();
        // The list object, its size and its last recipe stay the same; only a middle recipe changes.
        input.recipes.set(1, new ShapedRecipes(1, 1, new ItemStack[] { stack(baseMid, 1) }, stack(outNew, 1)));
        TestRecipeInput.runToDone(preparer, 5000);
        assertTrue(preparer.isReady(), String.valueOf(preparer.getNotReadyReason()));
        ItemStack[] grid = new ItemStack[9];
        grid[0] = stack(baseMid, 1);
        CraftingGridLogic.RecipeMatch match = cache.lookup(null, grid);
        assertNotNull(match);
        ItemStack result = match.result(grid);
        assertNotNull(result);
        assertEquals(outNew, result.getItem(), "the recipe cache kept the recipe from before capture");
    }

    @Test
    void oneBrokenNbtRecipeDoesNotTakeTheOthersAway() throws Exception {
        RecipeCacheTestSupport.Names names = new RecipeCacheTestSupport.Names();
        Item base = names.item("test:base");
        Item goodOut = names.item("test:good");
        Item brokenOut = names.item("test:broken");
        Item listOut = names.item("test:list");
        ItemStack brokenOutput = stack(brokenOut, 1);
        brokenOutput.stackTagCompound = tooDeepTag();

        File cacheFile = new File(tempDir, "broken.cache");
        RecipeCacheTestSupport.Counter counter = new RecipeCacheTestSupport.Counter();
        // Broken output still fails at capture because its NBT is encoded before confirmation.
        List<IRecipe> counting = new ArrayList<IRecipe>();
        counting.add(
            new RecipeCacheTestSupport.CountingShaped(
                counter,
                1,
                1,
                new ItemStack[] { stack(base, 1) },
                stack(goodOut, 1)));
        counting.add(new ShapedRecipes(1, 1, new ItemStack[] { stack(base, 1) }, brokenOutput));
        counting.add(
            new RecipeCacheTestSupport.CountingShaped(
                counter,
                1,
                1,
                new ItemStack[] { stack(base, 1) },
                withIntList(listOut, 7)));
        TestRecipeInput firstInput = new TestRecipeInput();
        firstInput.recipes.addAll(counting);

        RecipePreparer preparer = new RecipePreparer(firstInput, cacheFile, names, null, 0, 10);
        preparer.start();
        TestRecipeInput.runToDone(preparer, 5000);
        assertTrue(preparer.isReady(), String.valueOf(preparer.getNotReadyReason()));
        assertEquals(RecipePreparer.State.READY, preparer.getState());
        RecipeCache cache = preparer.getCache();
        assertNotNull(cache);
        assertEquals(3, cache.getRecipeCount());
        assertEquals(2, cache.getUsableRecipeCount());
        assertEquals(1, cache.getLeftOutCount());
        assertEquals(1, cache.getFailedCount());
        assertTrue(
            cache.getReport()
                .contains("failed 1"),
            cache.getReport());
        assertEquals(
            1,
            preparer.recipesFor(ItemKey.of(stack(goodOut, 1)))
                .size());
        assertEquals(
            1,
            preparer.recipesFor(ItemKey.of(withIntList(listOut, 7)))
                .size());
        assertTrue(
            preparer.recipesFor(ItemKey.of(stack(brokenOut, 1)))
                .isEmpty());
        // The NBT list key must be encodable by the analysis (this was the production crash).
        assertFalse(
            cache.getAnalysis()
                .getDepths()
                .isEmpty());
        assertTrue(
            cache.getAnalysis()
                .getDepths()
                .containsKey(ItemKey.of(withIntList(listOut, 7))));
        assertEquals(2, counter.matches);
        assertEquals(2, counter.results);
        assertTrue(cacheFile.exists(), "cache file must still be saved when one recipe is left out");

        RecipeCacheTestSupport.Counter reloadCounter = new RecipeCacheTestSupport.Counter();
        List<IRecipe> reloaded = new ArrayList<IRecipe>();
        reloaded.add(
            new RecipeCacheTestSupport.CountingShaped(
                reloadCounter,
                1,
                1,
                new ItemStack[] { stack(base, 1) },
                stack(goodOut, 1)));
        reloaded.add(new ShapedRecipes(1, 1, new ItemStack[] { stack(base, 1) }, brokenOutput.copy()));
        reloaded.add(
            new RecipeCacheTestSupport.CountingShaped(
                reloadCounter,
                1,
                1,
                new ItemStack[] { stack(base, 1) },
                withIntList(listOut, 7)));
        TestRecipeInput reloadInput = new TestRecipeInput();
        reloadInput.recipes.addAll(reloaded);
        RecipePreparer second = new RecipePreparer(reloadInput, cacheFile, names, null, 0, 10);
        second.start();
        TestRecipeInput.runToDone(second, 5000);
        assertTrue(second.isReady());
        assertEquals(0, reloadCounter.matches, "valid cached recipes must be reused despite a broken one");
        assertEquals(
            2,
            second.recipesFor(ItemKey.of(stack(goodOut, 1)))
                .size()
                + second.recipesFor(ItemKey.of(withIntList(listOut, 7)))
                    .size());
    }

    @Test
    void throwingRecipesAndBrokenItemsAreLeftOutWithoutHidingTheGoodOnes() throws Exception {
        RecipeCacheTestSupport.Names names = new RecipeCacheTestSupport.Names();
        Item base = names.item("test:base");
        Item goodA = names.item("test:good_a");
        Item goodB = names.item("test:good_b");
        Item refusedMatches = names.item("test:refused_matches");
        Item refusedNull = names.item("test:refused_null");
        Item throwMatches = names.item("test:throw_matches");
        Item throwResult = names.item("test:throw_result");
        Item throwContainer = names.item("test:throw_container");
        Item brokenNbt = names.item("test:broken_nbt");
        Item containerItem = new ThrowingContainerItem();
        ItemStack brokenOutput = stack(brokenNbt, 1);
        brokenOutput.stackTagCompound = tooDeepTag();

        List<IRecipe> recipes = new ArrayList<IRecipe>();
        recipes.add(new ShapedRecipes(1, 1, new ItemStack[] { stack(base, 1) }, stack(goodA, 1)));
        recipes.add(new ShapedRecipes(1, 1, new ItemStack[] { stack(base, 1) }, withIntList(goodB, 3)));
        recipes.add(new ShapedRecipes(1, 1, new ItemStack[] { stack(base, 1) }, stack(refusedMatches, 1)) {

            @Override
            public boolean matches(InventoryCrafting inv, World world) {
                return false;
            }
        });
        recipes.add(new ShapedRecipes(1, 1, new ItemStack[] { stack(base, 1) }, stack(refusedNull, 1)) {

            @Override
            public ItemStack getCraftingResult(InventoryCrafting inv) {
                return null;
            }
        });
        recipes.add(new ThrowingMatches(stack(base, 1), stack(throwMatches, 1)));
        recipes.add(new ThrowingResult(stack(base, 1), stack(throwResult, 1)));
        recipes.add(new ShapedRecipes(1, 1, new ItemStack[] { stack(containerItem, 1) }, stack(throwContainer, 1)));
        recipes.add(new ShapedRecipes(1, 1, new ItemStack[] { stack(base, 1) }, brokenOutput));

        TestRecipeInput input = new TestRecipeInput();
        input.recipes.addAll(recipes);
        File cacheFile = new File(tempDir, "throwing.cache");
        RecipePreparer preparer = new RecipePreparer(input, cacheFile, names, null, 0, 10);
        preparer.start();
        TestRecipeInput.runToDone(preparer, 5000);
        assertTrue(preparer.isReady(), String.valueOf(preparer.getNotReadyReason()));
        RecipeCache cache = preparer.getCache();
        assertNotNull(cache);
        assertEquals(8, cache.getRecipeCount());
        assertEquals(2, cache.getUsableRecipeCount());
        assertEquals(6, cache.getLeftOutCount());
        assertEquals(2, cache.getRefusedCount());
        assertEquals(4, cache.getFailedCount());
        assertTrue(
            cache.getReport()
                .contains("left out (unknown 0, refused 2, failed 4)"),
            cache.getReport());
        assertEquals(
            1,
            preparer.recipesFor(ItemKey.of(stack(goodA, 1)))
                .size());
        assertEquals(
            1,
            preparer.recipesFor(ItemKey.of(withIntList(goodB, 3)))
                .size());
        assertTrue(
            preparer.recipesFor(ItemKey.of(stack(throwMatches, 1)))
                .isEmpty());
        assertTrue(
            preparer.recipesFor(ItemKey.of(stack(throwResult, 1)))
                .isEmpty());
        assertTrue(
            preparer.recipesFor(ItemKey.of(stack(throwContainer, 1)))
                .isEmpty());
        assertTrue(
            preparer.recipesFor(ItemKey.of(stack(brokenNbt, 1)))
                .isEmpty());
    }

    @Test
    void whenEverythingFailsStateIsFailedAndLogsOneLineWithCauseAndFirstTrace() throws Exception {
        RecipeCacheTestSupport.Names names = new RecipeCacheTestSupport.Names();
        Item base = names.item("test:base");
        Item outA = names.item("test:out_a");
        Item outB = names.item("test:out_b");
        List<IRecipe> recipes = new ArrayList<IRecipe>();
        recipes.add(new ThrowingMatches(stack(base, 1), stack(outA, 1)));
        recipes.add(new ThrowingResult(stack(base, 1), stack(outB, 1)));
        TestRecipeInput input = new TestRecipeInput();
        input.recipes.addAll(recipes);
        List<String> errors = Collections.synchronizedList(new ArrayList<String>());
        List<String> infos = Collections.synchronizedList(new ArrayList<String>());
        Logger logger = capturingLogger(errors, infos);
        RecipePreparer preparer = new RecipePreparer(input, new File(tempDir, "fail.cache"), names, logger, 0, 10);
        preparer.start();
        TestRecipeInput.runToDone(preparer, 5000);
        assertEquals(RecipePreparer.State.FAILED, preparer.getState());
        assertFalse(preparer.isReady());
        assertNull(preparer.getCache(), "failed preparation must not expose a half-built cache");
        assertNotNull(preparer.getNotReadyReason());
        assertTrue(
            preparer.getNotReadyReason()
                .toLowerCase()
                .contains("failed"),
            preparer.getNotReadyReason());
        assertTrue(
            preparer.getNotReadyReason()
                .contains("IllegalStateException"),
            preparer.getNotReadyReason());
        assertTrue(
            preparer.getNotReadyReason()
                .contains("matches boom")
                || preparer.getNotReadyReason()
                    .contains("result boom"),
            preparer.getNotReadyReason());
        assertTrue(
            preparer.recipesFor(ItemKey.of(stack(outA, 1)))
                .isEmpty());
        CraftPlan plan = CraftPlanner.plan(stack(outA, 1), 1L, CraftTestUtil.stock(stack(base, 1)), preparer);
        assertEquals(PlanProblem.RECIPES_NOT_READY, plan.getProblem());
        assertFalse(plan.isPossible());
        assertNotNull(plan.getProblemMessage());
        assertTrue(
            plan.getProblemMessage()
                .toLowerCase()
                .contains("failed"),
            plan.getProblemMessage());
        assertTrue(
            plan.getProblemMessage()
                .contains("IllegalStateException"),
            plan.getProblemMessage());

        assertEquals(1, errors.size(), "failure must be logged exactly once, got: " + errors);
        String line = errors.get(0);
        assertFalse(line.contains("\n"), "failure log must be one line: " + line);
        assertTrue(line.contains("Autocrafting recipe preparation failed"), line);
        assertTrue(line.contains("IllegalStateException"), line);
        assertTrue(line.contains("matches boom") || line.contains("result boom"), line);
        assertTrue(line.contains(" at "), "log line must include the first stack frame: " + line);
        assertTrue(line.contains("RecipePreparerRobustnessTest"), line);
        assertTrue(line.contains("left out (unknown 0, refused 0, failed 2)"), line);
        assertTrue(infos.isEmpty(), "failed preparation must not log a success report");

        // A second state-changing call must not log the failure again.
        for (int i = 0; i < 30; i++) {
            preparer.tick();
        }
        assertEquals(1, errors.size());
    }

    @Test
    void itemThatCannotBeHashedCostsOnlyItsOwnRecipe() throws Exception {
        RecipeCacheTestSupport.Names names = new RecipeCacheTestSupport.Names();
        Item base = names.item("test:base");
        Item goodOut = names.item("test:good");
        Item badOut = names.item("test:bad");
        ItemStack badOutput = stack(badOut, 1);
        badOutput.stackTagCompound = new EvilHashTag();
        TestRecipeInput input = new TestRecipeInput();
        input.recipes.add(new ShapedRecipes(1, 1, new ItemStack[] { stack(base, 1) }, stack(goodOut, 1)));
        input.recipes.add(new ShapedRecipes(1, 1, new ItemStack[] { stack(base, 1) }, badOutput));
        RecipePreparer preparer = new RecipePreparer(input, new File(tempDir, "hash.cache"), names, null, 0, 10);
        preparer.start();
        TestRecipeInput.runToDone(preparer, 5000);
        assertTrue(preparer.isReady(), String.valueOf(preparer.getNotReadyReason()));
        RecipeCache cache = preparer.getCache();
        assertEquals(2, cache.getRecipeCount());
        assertEquals(1, cache.getUsableRecipeCount());
        assertEquals(1, cache.getFailedCount());
        assertTrue(
            cache.getReport()
                .contains("left out (unknown 0, refused 0, failed 1)"),
            cache.getReport());
        assertEquals(
            1,
            preparer.recipesFor(ItemKey.of(stack(goodOut, 1)))
                .size());
    }

    @Test
    void allBrokenNbtAlsoEndsInFailedWithTheEncodeCause() throws Exception {
        RecipeCacheTestSupport.Names names = new RecipeCacheTestSupport.Names();
        Item base = names.item("test:base");
        Item bad = names.item("test:bad");
        ItemStack brokenOutput = stack(bad, 1);
        brokenOutput.stackTagCompound = tooDeepTag();
        TestRecipeInput input = new TestRecipeInput();
        input.recipes.add(new ShapedRecipes(1, 1, new ItemStack[] { stack(base, 1) }, brokenOutput));
        List<String> errors = Collections.synchronizedList(new ArrayList<String>());
        List<String> infos = Collections.synchronizedList(new ArrayList<String>());
        RecipePreparer preparer = new RecipePreparer(
            input,
            new File(tempDir, "allbroken.cache"),
            names,
            capturingLogger(errors, infos),
            0,
            10);
        preparer.start();
        TestRecipeInput.runToDone(preparer, 5000);
        assertEquals(RecipePreparer.State.FAILED, preparer.getState());
        assertEquals(1, errors.size(), String.valueOf(errors));
        assertTrue(
            errors.get(0)
                .contains("could not encode NBT"),
            errors.get(0));
        assertTrue(
            errors.get(0)
                .contains(" at "),
            errors.get(0));
        assertTrue(
            preparer.getNotReadyReason()
                .contains("could not encode NBT"),
            preparer.getNotReadyReason());
    }

    @Test
    void cacheFileWriteFailureIsOnlyAnExtraAndRecipesStillWork() throws Exception {
        RecipeCacheTestSupport.Names names = new RecipeCacheTestSupport.Names();
        Item base = names.item("test:base");
        Item out = names.item("test:out");
        File blocker = new File(tempDir, "blocker");
        Files.write(blocker.toPath(), new byte[] { 1 });
        File cacheFile = new File(blocker, "cannot-create.cache");
        TestRecipeInput input = new TestRecipeInput();
        RecipeCacheTestSupport.Counter counter = new RecipeCacheTestSupport.Counter();
        input.recipes.add(
            new RecipeCacheTestSupport.CountingShaped(
                counter,
                1,
                1,
                new ItemStack[] { stack(base, 1) },
                stack(out, 1)));
        RecipePreparer preparer = new RecipePreparer(input, cacheFile, names, null, 0, 10);
        preparer.start();
        TestRecipeInput.runToDone(preparer, 5000);
        assertTrue(preparer.isReady(), String.valueOf(preparer.getNotReadyReason()));
        assertEquals(1, counter.matches);
        assertEquals(
            1,
            preparer.recipesFor(ItemKey.of(stack(out, 1)))
                .size());
        assertTrue(
            preparer.getReport()
                .contains("cache not saved"),
            preparer.getReport());
        assertTrue(
            preparer.getReport()
                .contains("1 ready"),
            preparer.getReport());
    }

    @Test
    void waitsForStableListAndPreparesAgainWhenListChangesLater() throws Exception {
        RecipeCacheTestSupport.Names names = new RecipeCacheTestSupport.Names();
        Item base = names.item("test:base");
        Item outA = names.item("test:out_a");
        Item outB = names.item("test:out_b");
        Item outC = names.item("test:out_c");
        ThrowingMatchesCounting recipeA = new ThrowingMatchesCounting(stack(base, 1), stack(outA, 1));
        TestRecipeInput input = new TestRecipeInput();
        input.recipes.add(recipeA);
        RecipePreparer preparer = new RecipePreparer(input, new File(tempDir, "settle.cache"), names, null, 4, 3);
        preparer.start();
        assertEquals(RecipePreparer.State.PREPARING, preparer.getState());
        preparer.tick();
        assertTrue(preparer.isReady() == false);
        assertEquals(0, recipeA.outputs.get(), "must not read while the list is still settling");
        assertEquals(0, recipeA.matches.get(), "must not confirm while the list is still settling");
        // The list changes during the quiet period: the settle counter restarts.
        input.recipes.add(new ShapedRecipes(1, 1, new ItemStack[] { stack(base, 1) }, stack(outB, 1)));
        for (int i = 0; i < 3; i++) {
            preparer.tick();
        }
        assertEquals(0, recipeA.outputs.get(), "list changed; quiet period must start over");
        assertEquals(0, recipeA.matches.get(), "list changed; quiet period must start over");
        TestRecipeInput.runToDone(preparer, 5000);
        assertTrue(preparer.isReady());
        assertEquals(
            1,
            preparer.recipesFor(ItemKey.of(stack(outA, 1)))
                .size());
        assertEquals(
            1,
            preparer.recipesFor(ItemKey.of(stack(outB, 1)))
                .size());

        // Replace B with C after ready: the periodic check notices and prepares again.
        input.recipes.clear();
        input.recipes.add(recipeA);
        input.recipes.add(new ShapedRecipes(1, 1, new ItemStack[] { stack(base, 1) }, stack(outC, 1)));
        for (int i = 0; i < 3; i++) {
            preparer.tick();
        }
        assertEquals(RecipePreparer.State.PREPARING, preparer.getState());
        assertFalse(preparer.isReady());
        CraftPlan reloading = CraftPlanner.plan(stack(outC, 1), 1L, CraftTestUtil.stock(stack(base, 1)), preparer);
        assertEquals(PlanProblem.RECIPES_NOT_READY, reloading.getProblem());
        TestRecipeInput.runToDone(preparer, 5000);
        assertTrue(preparer.isReady());
        assertTrue(
            preparer.recipesFor(ItemKey.of(stack(outB, 1)))
                .isEmpty());
        assertEquals(
            1,
            preparer.recipesFor(ItemKey.of(stack(outC, 1)))
                .size());
        assertEquals(
            1,
            recipeA.matches.get(),
            "the unchanged recipe A must come from the per-recipe cache in the new preparation");
        assertTrue(
            preparer.getReport()
                .contains("1 prepared, 1 reused"),
            preparer.getReport());
    }

    @Test
    void stoppingAndStartingAgainPreparesTheNextWorldsList() throws Exception {
        RecipeCacheTestSupport.Names names = new RecipeCacheTestSupport.Names();
        Item base = names.item("test:base");
        Item firstOut = names.item("test:first_world");
        Item secondOut = names.item("test:second_world");
        File cacheFile = new File(tempDir, "world-switch.cache");

        TestRecipeInput firstInput = new TestRecipeInput();
        firstInput.recipes.add(new ShapedRecipes(1, 1, new ItemStack[] { stack(base, 1) }, stack(firstOut, 1)));
        RecipePreparer first = new RecipePreparer(firstInput, cacheFile, names, null, 0, 10);
        first.start();
        TestRecipeInput.runToDone(first, 5000);
        assertTrue(first.isReady());
        assertEquals(
            1,
            first.recipesFor(ItemKey.of(stack(firstOut, 1)))
                .size());

        // Leaving the single-player world or stopping the dedicated server.
        first.stop();
        assertEquals(RecipePreparer.State.NOT_STARTED, first.getState());
        assertFalse(first.isReady());
        assertTrue(
            first.recipesFor(ItemKey.of(stack(firstOut, 1)))
                .isEmpty());
        CraftPlan stopped = CraftPlanner.plan(stack(firstOut, 1), 1L, CraftTestUtil.stock(stack(base, 1)), first);
        assertEquals(PlanProblem.RECIPES_NOT_READY, stopped.getProblem());
        assertNotNull(stopped.getProblemMessage());
        assertTrue(
            stopped.getProblemMessage()
                .toLowerCase()
                .contains("not prepared"),
            stopped.getProblemMessage());

        // Opening another world (or starting the server again) uses the new recipe list.
        TestRecipeInput secondInput = new TestRecipeInput();
        secondInput.recipes.add(new ShapedRecipes(1, 1, new ItemStack[] { stack(base, 1) }, stack(secondOut, 1)));
        RecipePreparer second = new RecipePreparer(secondInput, cacheFile, names, null, 0, 10);
        second.start();
        TestRecipeInput.runToDone(second, 5000);
        assertTrue(second.isReady(), String.valueOf(second.getNotReadyReason()));
        assertEquals(
            1,
            second.recipesFor(ItemKey.of(stack(secondOut, 1)))
                .size());
        assertTrue(
            second.recipesFor(ItemKey.of(stack(firstOut, 1)))
                .isEmpty());
        assertEquals(RecipePreparer.State.NOT_STARTED, first.getState());
    }

    @Test
    void listChangingWhileReadingRestartsAndUsesTheFinalContents() throws Exception {
        RecipeCacheTestSupport.Names names = new RecipeCacheTestSupport.Names();
        Item base = names.item("test:base");
        Item outA = names.item("test:out_a");
        Item outB = names.item("test:out_b");
        Item outC = names.item("test:out_c");
        ItemStack baseStack = stack(base, 1);
        List<IRecipe> recipes = new ArrayList<IRecipe>();
        for (int i = 0; i < 4000; i++) {
            Item output = new Item();
            recipes.add(new ShapedRecipes(1, 1, new ItemStack[] { baseStack }, stack(output, 1)));
        }
        final IRecipe changedOut = new ShapedRecipes(1, 1, new ItemStack[] { baseStack }, stack(outC, 1));
        IRecipe firstOut = new ShapedRecipes(1, 1, new ItemStack[] { baseStack }, stack(outA, 1));
        recipes.set(0, firstOut);
        recipes.set(1, new ShapedRecipes(1, 1, new ItemStack[] { baseStack }, stack(outB, 1)));
        final TestRecipeInput input = new TestRecipeInput();
        input.recipes.addAll(recipes);
        // Change the list from inside a recipe read, in the middle of the incremental capture.
        recipes.set(2, new ShapedRecipes(1, 1, new ItemStack[] { baseStack }, stack(outB, 1)) {

            private boolean mutated;

            @Override
            public ItemStack getRecipeOutput() {
                if (!mutated) {
                    mutated = true;
                    input.recipes.remove(0);
                    input.recipes.add(changedOut);
                }
                return super.getRecipeOutput();
            }
        });
        input.recipes.set(2, recipes.get(2));
        RecipePreparer preparer = new RecipePreparer(input, new File(tempDir, "midread.cache"), names, null, 0, 10);
        preparer.start();
        TestRecipeInput.runToDone(preparer, 20000);
        assertTrue(preparer.isReady(), String.valueOf(preparer.getNotReadyReason()));
        assertTrue(
            preparer.recipesFor(ItemKey.of(stack(outA, 1)))
                .isEmpty(),
            "recipe removed during reading must not be in the final index");
        assertEquals(
            1,
            preparer.recipesFor(ItemKey.of(stack(outC, 1)))
                .size(),
            "recipe added during reading must be in the final index");
        assertEquals(
            4000,
            preparer.getCache()
                .getRecipeCount());
        assertEquals(
            4000,
            preparer.getCache()
                .getUsableRecipeCount());
    }
}
