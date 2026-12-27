package io.github.miguelsilvaporto.sccport.craft;

import static io.github.miguelsilvaporto.sccport.craft.RecipeCacheTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.craft.RecipeCacheTestSupport.tagged;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class RecipeCacheTest {

    @TempDir
    File tempDir;

    private static List<IRecipe> simpleRecipes(RecipeCacheTestSupport.Names names,
        RecipeCacheTestSupport.Counter counter, ItemStack... outputs) {
        Item base = names.item("test:base");
        List<IRecipe> recipes = new ArrayList<IRecipe>();
        for (ItemStack output : outputs) {
            recipes.add(
                new RecipeCacheTestSupport.CountingShaped(counter, 1, 1, new ItemStack[] { stack(base, 1) }, output));
        }
        return recipes;
    }

    @Test
    void secondStartReusesEverythingWithZeroConfirmations() {
        RecipeCacheTestSupport.Names names = new RecipeCacheTestSupport.Names();
        Item base = names.item("test:base");
        Item outA = names.item("test:out_a");
        Item outB = names.item("test:out_b");
        RecipeCacheTestSupport.Counter firstCounter = new RecipeCacheTestSupport.Counter();
        List<IRecipe> firstRecipes = Arrays.<IRecipe>asList(
            new RecipeCacheTestSupport.CountingShaped(
                firstCounter,
                1,
                1,
                new ItemStack[] { stack(base, 1) },
                stack(outA, 1)),
            new RecipeCacheTestSupport.CountingShapeless(firstCounter, stack(outB, 2), Arrays.asList(stack(base, 1))));
        File cacheFile = new File(tempDir, "recipes.cache");
        RecipeCache first = RecipeCache
            .prepare(RecipeSnapshot.read(firstRecipes, names, OreEntries.none()), cacheFile, names, null);
        assertEquals(2, firstCounter.matches);
        assertEquals(2, firstCounter.results);
        assertTrue(
            first.getReport()
                .contains("rebuilt"),
            first.getReport());
        assertTrue(
            first.getReport()
                .contains("2 recipes"),
            first.getReport());
        assertTrue(
            first.getReport()
                .contains(" ms"),
            first.getReport());
        assertFalse(
            first.getReport()
                .contains("\n"),
            "report must stay one line");
        assertEquals(
            1,
            first.recipesFor(ItemKey.of(stack(outA, 1)))
                .size());
        assertEquals(
            2,
            first.recipesFor(ItemKey.of(stack(outB, 1)))
                .get(0)
                .getOutputCount());
        assertTrue(cacheFile.exists());

        RecipeCacheTestSupport.Counter secondCounter = new RecipeCacheTestSupport.Counter();
        List<IRecipe> secondRecipes = Arrays.<IRecipe>asList(
            new RecipeCacheTestSupport.CountingShaped(
                secondCounter,
                1,
                1,
                new ItemStack[] { stack(base, 1) },
                stack(outA, 1)),
            new RecipeCacheTestSupport.CountingShapeless(secondCounter, stack(outB, 2), Arrays.asList(stack(base, 1))));
        RecipeCache second = RecipeCache
            .prepare(RecipeSnapshot.read(secondRecipes, names, OreEntries.none()), cacheFile, names, null);
        assertEquals(0, secondCounter.matches, "second start must not confirm recipes");
        assertEquals(0, secondCounter.results, "second start must not ask for results");
        assertTrue(
            second.getReport()
                .contains("used"),
            second.getReport());
        assertTrue(
            second.getReport()
                .contains("unchanged"),
            second.getReport());
        assertTrue(
            second.getReport()
                .contains("2 recipes"),
            second.getReport());
        assertArrayEquals(first.getFingerprint(), second.getFingerprint());
        assertNotNull(second.getAnalysis());
        assertEquals(
            first.getAnalysis()
                .getDepths(),
            second.getAnalysis()
                .getDepths());
    }

    @Test
    void recipeListOrderDoesNotChangeFingerprintOrForceRebuild() {
        RecipeCacheTestSupport.Names names = new RecipeCacheTestSupport.Names();
        Item base = names.item("test:base");
        Item outA = names.item("test:out_a");
        Item outB = names.item("test:out_b");
        Item outC = names.item("test:out_c");
        RecipeCacheTestSupport.Counter firstCounter = new RecipeCacheTestSupport.Counter();
        List<IRecipe> firstOrder = Arrays.<IRecipe>asList(
            new RecipeCacheTestSupport.CountingShaped(
                firstCounter,
                1,
                1,
                new ItemStack[] { stack(base, 1) },
                stack(outA, 1)),
            new RecipeCacheTestSupport.CountingShaped(
                firstCounter,
                1,
                1,
                new ItemStack[] { stack(base, 1) },
                stack(outB, 1)),
            new RecipeCacheTestSupport.CountingShaped(
                firstCounter,
                1,
                1,
                new ItemStack[] { stack(base, 1) },
                stack(outC, 1)));
        RecipeCacheTestSupport.Counter secondCounter = new RecipeCacheTestSupport.Counter();
        List<IRecipe> otherOrder = Arrays.<IRecipe>asList(
            new RecipeCacheTestSupport.CountingShaped(
                secondCounter,
                1,
                1,
                new ItemStack[] { stack(base, 1) },
                stack(outC, 1)),
            new RecipeCacheTestSupport.CountingShaped(
                secondCounter,
                1,
                1,
                new ItemStack[] { stack(base, 1) },
                stack(outA, 1)),
            new RecipeCacheTestSupport.CountingShaped(
                secondCounter,
                1,
                1,
                new ItemStack[] { stack(base, 1) },
                stack(outB, 1)));
        RecipeSnapshot firstSnapshot = RecipeSnapshot.read(firstOrder, names, OreEntries.none());
        RecipeSnapshot secondSnapshot = RecipeSnapshot.read(otherOrder, names, OreEntries.none());
        assertArrayEquals(firstSnapshot.globalFingerprint, secondSnapshot.globalFingerprint);

        File cacheFile = new File(tempDir, "order.cache");
        RecipeCache.prepare(firstSnapshot, cacheFile, names, null);
        RecipeCache reused = RecipeCache.prepare(secondSnapshot, cacheFile, names, null);
        assertEquals(0, secondCounter.matches);
        assertEquals(0, secondCounter.results);
        assertTrue(
            reused.getReport()
                .contains("used"),
            reused.getReport());
    }

    @Test
    void changedRecipeCountNbtOreAddedOrRemovedOnlyRedoesAffected() {
        RecipeCacheTestSupport.Names names = new RecipeCacheTestSupport.Names();
        Item base = names.item("test:base");
        Item oreA = names.item("test:ore_a");
        Item oreB = names.item("test:ore_b");
        Item outA = names.item("test:out_a");
        Item outB = names.item("test:out_b");
        Item outC = names.item("test:out_c");
        Item outD = names.item("test:out_d");
        Item outE = names.item("test:out_e");
        Item outF = names.item("test:out_f");
        RecipeCacheTestSupport.FakeOres ores = new RecipeCacheTestSupport.FakeOres();
        ores.register("testOre", stack(oreA, 1));
        File cacheFile = new File(tempDir, "changes.cache");

        RecipeCacheTestSupport.Counter counter = new RecipeCacheTestSupport.Counter();
        List<IRecipe> initial = recipesForChanges(
            counter,
            base,
            oreA,
            outA,
            outB,
            outC,
            outD,
            outE,
            outF,
            ores,
            1,
            1,
            false,
            false);
        RecipeCache.prepare(RecipeSnapshot.read(initial, names, ores), cacheFile, names, null);
        assertEquals(5, counter.matches);
        assertEquals(5, counter.results);

        // One changed output count: only that recipe is confirmed again.
        counter.reset();
        List<IRecipe> changedCount = recipesForChanges(
            counter,
            base,
            oreA,
            outA,
            outB,
            outC,
            outD,
            outE,
            outF,
            ores,
            2,
            1,
            false,
            false);
        RecipeCache countCache = RecipeCache
            .prepare(RecipeSnapshot.read(changedCount, names, ores), cacheFile, names, null);
        assertEquals(1, counter.matches, "changed count must redo one recipe");
        assertEquals(1, counter.results);
        assertTrue(
            countCache.getReport()
                .contains("rebuilt"),
            countCache.getReport());
        assertTrue(
            countCache.getReport()
                .contains("1 prepared, 4 reused"),
            countCache.getReport());
        assertEquals(
            2,
            countCache.recipesFor(ItemKey.of(stack(outA, 1)))
                .get(0)
                .getOutputCount());

        // One changed output NBT: only that recipe is confirmed again.
        counter.reset();
        List<IRecipe> changedNbt = recipesForChanges(
            counter,
            base,
            oreA,
            outA,
            outB,
            outC,
            outD,
            outE,
            outF,
            ores,
            2,
            2,
            false,
            false);
        RecipeCache nbtCache = RecipeCache
            .prepare(RecipeSnapshot.read(changedNbt, names, ores), cacheFile, names, null);
        assertEquals(1, counter.matches, "changed NBT must redo one recipe");
        assertEquals(
            2,
            nbtCache.recipesFor(ItemKey.of(tagged(outB, 1, "tier", 2)))
                .get(0)
                .getOutput().stackTagCompound.getInteger("tier"));

        // One changed ore entry: both recipes that use it are redone, the rest are reused.
        ores.add("testOre", stack(oreB, 1));
        counter.reset();
        List<IRecipe> changedOre = recipesForChanges(
            counter,
            base,
            oreA,
            outA,
            outB,
            outC,
            outD,
            outE,
            outF,
            ores,
            2,
            2,
            false,
            false);
        RecipeCache oreCache = RecipeCache
            .prepare(RecipeSnapshot.read(changedOre, names, ores), cacheFile, names, null);
        assertEquals(2, counter.matches, "both ore recipes must be redone");
        assertTrue(
            oreCache.getReport()
                .contains("2 prepared, 3 reused"),
            oreCache.getReport());
        assertEquals(
            2,
            oreCache.recipesFor(ItemKey.of(stack(outC, 1)))
                .get(0)
                .getIngredients()
                .get(0)
                .getAccepted()
                .size());
        assertEquals(
            2,
            oreCache.recipesFor(ItemKey.of(stack(outE, 1)))
                .get(0)
                .getIngredients()
                .get(0)
                .getAccepted()
                .size());

        // Added recipe: only the new one is confirmed.
        counter.reset();
        List<IRecipe> added = recipesForChanges(
            counter,
            base,
            oreA,
            outA,
            outB,
            outC,
            outD,
            outE,
            outF,
            ores,
            2,
            2,
            true,
            false);
        RecipeCache addedCache = RecipeCache.prepare(RecipeSnapshot.read(added, names, ores), cacheFile, names, null);
        assertEquals(1, counter.matches, "added recipe only");
        assertTrue(
            addedCache.getReport()
                .contains("1 prepared, 5 reused"),
            addedCache.getReport());
        assertEquals(
            1,
            addedCache.recipesFor(ItemKey.of(stack(outF, 1)))
                .size());

        // Removed recipe: nothing needs confirmation, cache is still rewritten.
        counter.reset();
        List<IRecipe> removed = recipesForChanges(
            counter,
            base,
            oreA,
            outA,
            outB,
            outC,
            outD,
            outE,
            outF,
            ores,
            2,
            2,
            true,
            true);
        RecipeCache removedCache = RecipeCache
            .prepare(RecipeSnapshot.read(removed, names, ores), cacheFile, names, null);
        assertEquals(0, counter.matches, "removing a recipe confirms nothing");
        assertEquals(0, counter.results);
        assertTrue(
            removedCache.getReport()
                .contains("rebuilt"),
            removedCache.getReport());
        assertTrue(
            removedCache.getReport()
                .contains("0 prepared, 5 reused"),
            removedCache.getReport());
        assertTrue(
            removedCache.recipesFor(ItemKey.of(stack(outA, 1)))
                .isEmpty());

        // Final restart after the removal uses the rewritten cache with zero confirmations.
        counter.reset();
        List<IRecipe> stable = recipesForChanges(
            counter,
            base,
            oreA,
            outA,
            outB,
            outC,
            outD,
            outE,
            outF,
            ores,
            2,
            2,
            true,
            true);
        RecipeCache stableCache = RecipeCache.prepare(RecipeSnapshot.read(stable, names, ores), cacheFile, names, null);
        assertEquals(0, counter.matches);
        assertTrue(
            stableCache.getReport()
                .contains("used"),
            stableCache.getReport());
    }

    private static List<IRecipe> recipesForChanges(RecipeCacheTestSupport.Counter counter, Item base, Item oreA,
        Item outA, Item outB, Item outC, Item outD, Item outE, Item outF, RecipeCacheTestSupport.FakeOres ores,
        int countA, int nbtB, boolean withF, boolean withoutA) {
        List<IRecipe> recipes = new ArrayList<IRecipe>();
        if (!withoutA) {
            recipes.add(
                new RecipeCacheTestSupport.CountingShaped(
                    counter,
                    1,
                    1,
                    new ItemStack[] { stack(base, 1) },
                    stack(outA, countA)));
        }
        recipes.add(
            new RecipeCacheTestSupport.CountingShaped(
                counter,
                1,
                1,
                new ItemStack[] { stack(base, 1) },
                tagged(outB, 1, "tier", nbtB)));
        recipes.add(new RecipeCacheTestSupport.CountingOreRecipe(counter, stack(outC, 1), ores.list("testOre")));
        recipes.add(
            new RecipeCacheTestSupport.CountingShaped(
                counter,
                1,
                1,
                new ItemStack[] { stack(base, 1) },
                stack(outD, 1)));
        recipes.add(new RecipeCacheTestSupport.CountingOreRecipe(counter, stack(outE, 1), ores.list("testOre")));
        if (withF) {
            recipes.add(
                new RecipeCacheTestSupport.CountingShaped(
                    counter,
                    1,
                    1,
                    new ItemStack[] { stack(oreA, 1) },
                    stack(outF, 1)));
        }
        return recipes;
    }

    @Test
    void analysisFindsLoopsAndDepthOrderAndIsReusedFromCache() {
        RecipeCacheTestSupport.Names names = new RecipeCacheTestSupport.Names();
        Item base = names.item("test:base");
        Item a = names.item("test:cycle_a");
        Item b = names.item("test:cycle_b");
        Item c = names.item("test:depends_on_cycle");
        Item d = names.item("test:first_level");
        Item e = names.item("test:second_level");
        RecipeCacheTestSupport.Counter counter = new RecipeCacheTestSupport.Counter();
        List<IRecipe> recipes = Arrays.<IRecipe>asList(
            new RecipeCacheTestSupport.CountingShaped(counter, 1, 1, new ItemStack[] { stack(b, 1) }, stack(a, 1)),
            new RecipeCacheTestSupport.CountingShaped(counter, 1, 1, new ItemStack[] { stack(a, 1) }, stack(b, 1)),
            new RecipeCacheTestSupport.CountingShaped(counter, 1, 1, new ItemStack[] { stack(a, 1) }, stack(c, 1)),
            new RecipeCacheTestSupport.CountingShaped(counter, 1, 1, new ItemStack[] { stack(base, 1) }, stack(d, 1)),
            new RecipeCacheTestSupport.CountingShaped(counter, 1, 1, new ItemStack[] { stack(d, 1) }, stack(e, 1)));
        File cacheFile = new File(tempDir, "analysis.cache");
        RecipeCache first = RecipeCache
            .prepare(RecipeSnapshot.read(recipes, names, OreEntries.none()), cacheFile, names, null);
        RecipeAnalysis analysis = first.getAnalysis();
        assertTrue(analysis.hasCycles());
        assertEquals(
            2,
            analysis.getCycleItems()
                .size());
        assertTrue(
            analysis.getCycleItems()
                .contains(ItemKey.of(stack(a, 1))));
        assertTrue(
            analysis.getCycleItems()
                .contains(ItemKey.of(stack(b, 1))));
        assertFalse(
            analysis.getCycleItems()
                .contains(ItemKey.of(stack(c, 1))));
        Map<ItemKey, Integer> depths = analysis.getDepths();
        assertEquals(Integer.valueOf(0), depths.get(ItemKey.of(stack(base, 1))));
        assertEquals(Integer.valueOf(1), depths.get(ItemKey.of(stack(d, 1))));
        assertEquals(Integer.valueOf(2), depths.get(ItemKey.of(stack(e, 1))));
        assertEquals(Integer.valueOf(-1), depths.get(ItemKey.of(stack(a, 1))));
        assertEquals(Integer.valueOf(-1), depths.get(ItemKey.of(stack(c, 1))));
        List<ItemKey> order = analysis.getDepthOrder();
        assertEquals(ItemKey.of(stack(base, 1)), order.get(0));
        assertTrue(order.indexOf(ItemKey.of(stack(d, 1))) < order.indexOf(ItemKey.of(stack(e, 1))));
        assertTrue(order.indexOf(ItemKey.of(stack(e, 1))) < order.indexOf(ItemKey.of(stack(a, 1))));

        RecipeCacheTestSupport.Counter reloadCounter = new RecipeCacheTestSupport.Counter();
        List<IRecipe> reloaded = Arrays.<IRecipe>asList(
            new RecipeCacheTestSupport.CountingShaped(
                reloadCounter,
                1,
                1,
                new ItemStack[] { stack(b, 1) },
                stack(a, 1)),
            new RecipeCacheTestSupport.CountingShaped(
                reloadCounter,
                1,
                1,
                new ItemStack[] { stack(a, 1) },
                stack(b, 1)),
            new RecipeCacheTestSupport.CountingShaped(
                reloadCounter,
                1,
                1,
                new ItemStack[] { stack(a, 1) },
                stack(c, 1)),
            new RecipeCacheTestSupport.CountingShaped(
                reloadCounter,
                1,
                1,
                new ItemStack[] { stack(base, 1) },
                stack(d, 1)),
            new RecipeCacheTestSupport.CountingShaped(
                reloadCounter,
                1,
                1,
                new ItemStack[] { stack(d, 1) },
                stack(e, 1)));
        RecipeCache second = RecipeCache
            .prepare(RecipeSnapshot.read(reloaded, names, OreEntries.none()), cacheFile, names, null);
        assertEquals(0, reloadCounter.matches);
        assertTrue(
            second.getReport()
                .contains("used"),
            second.getReport());
        assertEquals(
            analysis.getCycleItems(),
            second.getAnalysis()
                .getCycleItems());
        assertEquals(
            analysis.getDepths(),
            second.getAnalysis()
                .getDepths());
        assertEquals(
            analysis.getDepthOrder(),
            second.getAnalysis()
                .getDepthOrder());
    }

    @Test
    void cacheRoundTripPreservesLeftoversDamageAndAcceptedOrder() {
        RecipeCacheTestSupport.Names names = new RecipeCacheTestSupport.Names();
        Item empty = names.item("test:empty");
        Item container = new RecipeCacheTestSupport.LeavingContainerItem(empty);
        Item output = names.item("test:output");
        ItemStack filled = tagged(container, 1, "used", 1);
        ItemStack outputStack = stack(output, 2);
        RecipeCacheTestSupport.Counter firstCounter = new RecipeCacheTestSupport.Counter();
        List<IRecipe> recipes = Collections.<IRecipe>singletonList(
            new RecipeCacheTestSupport.CountingShaped(
                firstCounter,
                1,
                1,
                new ItemStack[] { filled.copy() },
                outputStack.copy()));
        File cacheFile = new File(tempDir, "leftovers.cache");
        RecipeCache first = RecipeCache
            .prepare(RecipeSnapshot.read(recipes, names, OreEntries.none()), cacheFile, names, null);
        assertEquals(1, firstCounter.matches);
        ItemKey outputKey = ItemKey.of(stack(output, 1));
        CraftRecipe firstRecipe = first.recipesFor(outputKey)
            .get(0);
        assertEquals(2, firstRecipe.getOutputCount());
        assertEquals(
            1,
            firstRecipe.getLeftovers()
                .size());
        assertEquals(
            ItemKey.of(stack(empty, 1)),
            ItemKey.of(
                firstRecipe.getLeftovers()
                    .get(0)));
        ItemKey filledKey = ItemKey.of(filled);
        assertEquals(
            filledKey,
            ItemKey.of(
                firstRecipe.getIngredients()
                    .get(0)
                    .getAccepted()
                    .get(0)));

        RecipeCacheTestSupport.Counter secondCounter = new RecipeCacheTestSupport.Counter();
        List<IRecipe> reloadedRecipes = Collections.<IRecipe>singletonList(
            new RecipeCacheTestSupport.CountingShaped(
                secondCounter,
                1,
                1,
                new ItemStack[] { filled.copy() },
                outputStack.copy()));
        RecipeCache reloaded = RecipeCache
            .prepare(RecipeSnapshot.read(reloadedRecipes, names, OreEntries.none()), cacheFile, names, null);
        assertEquals(0, secondCounter.matches);
        assertTrue(
            reloaded.getReport()
                .contains("used"),
            reloaded.getReport());
        assertFalse(new File(cacheFile.getPath() + ".tmp").exists());
        CraftRecipe secondRecipe = reloaded.recipesFor(outputKey)
            .get(0);
        assertEquals(2, secondRecipe.getOutputCount());
        assertEquals(
            1,
            secondRecipe.getLeftovers()
                .size());
        assertEquals(
            ItemKey.of(stack(empty, 1)),
            ItemKey.of(
                secondRecipe.getLeftovers()
                    .get(0)));
        assertEquals(
            filledKey,
            ItemKey.of(
                secondRecipe.getIngredients()
                    .get(0)
                    .getAccepted()
                    .get(0)));
    }

    @Test
    void changedIngredientNbtOrCountOnlyRedoesThatRecipe() {
        RecipeCacheTestSupport.Names names = new RecipeCacheTestSupport.Names();
        Item base = names.item("test:base");
        Item outA = names.item("test:out_a");
        Item outB = names.item("test:out_b");
        File cacheFile = new File(tempDir, "ingredient-change.cache");
        RecipeCacheTestSupport.Counter counter = new RecipeCacheTestSupport.Counter();

        List<IRecipe> initial = Arrays.<IRecipe>asList(
            new RecipeCacheTestSupport.CountingShaped(
                counter,
                1,
                1,
                new ItemStack[] { tagged(base, 1, "kind", 1) },
                stack(outA, 1)),
            new RecipeCacheTestSupport.CountingShaped(
                counter,
                1,
                1,
                new ItemStack[] { stack(base, 1) },
                stack(outB, 1)));
        RecipeCache.prepare(RecipeSnapshot.read(initial, names, OreEntries.none()), cacheFile, names, null);
        assertEquals(2, counter.matches);

        counter.reset();
        List<IRecipe> changedIngredientNbt = Arrays.<IRecipe>asList(
            new RecipeCacheTestSupport.CountingShaped(
                counter,
                1,
                1,
                new ItemStack[] { tagged(base, 1, "kind", 2) },
                stack(outA, 1)),
            new RecipeCacheTestSupport.CountingShaped(
                counter,
                1,
                1,
                new ItemStack[] { stack(base, 1) },
                stack(outB, 1)));
        RecipeCache nbtCache = RecipeCache
            .prepare(RecipeSnapshot.read(changedIngredientNbt, names, OreEntries.none()), cacheFile, names, null);
        assertEquals(1, counter.matches, "changed ingredient NBT must redo one recipe");
        assertTrue(
            nbtCache.getReport()
                .contains("1 prepared, 1 reused"),
            nbtCache.getReport());

        counter.reset();
        ItemStack doubled = stack(base, 2);
        List<IRecipe> changedIngredientCount = Arrays.<IRecipe>asList(
            new RecipeCacheTestSupport.CountingShaped(
                counter,
                1,
                1,
                new ItemStack[] { tagged(base, 1, "kind", 2) },
                stack(outA, 1)),
            new RecipeCacheTestSupport.CountingShaped(counter, 1, 1, new ItemStack[] { doubled }, stack(outB, 1)));
        RecipeCache countCache = RecipeCache
            .prepare(RecipeSnapshot.read(changedIngredientCount, names, OreEntries.none()), cacheFile, names, null);
        assertEquals(1, counter.matches, "changed ingredient count must redo one recipe");
        assertTrue(
            countCache.getReport()
                .contains("1 prepared, 1 reused"),
            countCache.getReport());
    }

    @Test
    void numericIdsSwappedChangesNothing() throws Exception {
        Item itemA = new Item();
        Item itemB = new Item();
        Item output = new Item();
        Item base = new Item();
        String nameA = "scc_test:numeric_a";
        String nameB = "scc_test:numeric_b";
        String nameOut = "scc_test:numeric_out";
        String nameBase = "scc_test:numeric_base";
        TestRegistry testRegistry = new TestRegistry();
        testRegistry.add(itemA, 12001, nameA);
        testRegistry.add(itemB, 12002, nameB);
        testRegistry.add(output, 12003, nameOut);
        testRegistry.add(base, 12004, nameBase);
        try {
            RecipeCacheTestSupport.Counter firstCounter = new RecipeCacheTestSupport.Counter();
            List<IRecipe> firstRecipes = Arrays.<IRecipe>asList(
                new RecipeCacheTestSupport.CountingShaped(
                    firstCounter,
                    1,
                    1,
                    new ItemStack[] { stack(itemA, 1), stack(itemB, 1) },
                    stack(output, 1)),
                new RecipeCacheTestSupport.CountingShaped(
                    firstCounter,
                    1,
                    1,
                    new ItemStack[] { stack(base, 1) },
                    stack(itemA, 1)));
            File cacheFile = new File(tempDir, "numeric.cache");
            RecipeSnapshot firstSnapshot = RecipeSnapshot.read(firstRecipes, ItemNames.registry(), OreEntries.none());
            RecipeCache.prepare(firstSnapshot, cacheFile, ItemNames.registry(), null);

            testRegistry.assignId(itemA, 12002);
            testRegistry.assignId(itemB, 12001);
            assertEquals(12002, Item.getIdFromItem(itemA));
            assertEquals(12001, Item.getIdFromItem(itemB));

            RecipeCacheTestSupport.Counter secondCounter = new RecipeCacheTestSupport.Counter();
            List<IRecipe> secondRecipes = Arrays.<IRecipe>asList(
                new RecipeCacheTestSupport.CountingShaped(
                    secondCounter,
                    1,
                    1,
                    new ItemStack[] { stack(itemA, 1), stack(itemB, 1) },
                    stack(output, 1)),
                new RecipeCacheTestSupport.CountingShaped(
                    secondCounter,
                    1,
                    1,
                    new ItemStack[] { stack(base, 1) },
                    stack(itemA, 1)));
            RecipeSnapshot secondSnapshot = RecipeSnapshot.read(secondRecipes, ItemNames.registry(), OreEntries.none());
            assertArrayEquals(firstSnapshot.globalFingerprint, secondSnapshot.globalFingerprint);
            RecipeCache second = RecipeCache.prepare(secondSnapshot, cacheFile, ItemNames.registry(), null);
            assertEquals(0, secondCounter.matches, "swapped ids must not rebuild");
            assertEquals(0, secondCounter.results);
            assertTrue(
                second.getReport()
                    .contains("used"),
                second.getReport());
        } finally {
            testRegistry.cleanup();
        }
    }

    @Test
    void damagedCutOffForeignAndOlderFilesAreIgnoredAndRewritten() throws Exception {
        RecipeCacheTestSupport.Names names = new RecipeCacheTestSupport.Names();
        Item base = names.item("test:base");
        Item out = names.item("test:out");
        File cacheFile = new File(tempDir, "damaged.cache");

        RecipeCacheTestSupport.Counter counter = new RecipeCacheTestSupport.Counter();
        List<IRecipe> recipes = Collections.<IRecipe>singletonList(
            new RecipeCacheTestSupport.CountingShaped(
                counter,
                1,
                1,
                new ItemStack[] { stack(base, 1) },
                stack(out, 1)));
        RecipeCache original = RecipeCache
            .prepare(RecipeSnapshot.read(recipes, names, OreEntries.none()), cacheFile, names, null);
        assertEquals(1, counter.matches);
        byte[] valid = Files.readAllBytes(cacheFile.toPath());

        List<byte[]> variants = new ArrayList<byte[]>();
        List<String> expectedWords = new ArrayList<String>();

        variants.add(Arrays.copyOf(valid, 20));
        expectedWords.add("cut off");

        byte[] damaged = valid.clone();
        damaged[damaged.length - 1] ^= 0x5A;
        variants.add(damaged);
        expectedWords.add("damaged");

        byte[] foreign = valid.clone();
        foreign[0] ^= 0x11;
        variants.add(foreign);
        expectedWords.add("foreign");

        byte[] older = valid.clone();
        older[4] = 0;
        older[5] = 0;
        older[6] = 0;
        older[7] = 0;
        variants.add(older);
        expectedWords.add("format version");

        variants.add(new byte[0]);
        expectedWords.add("cut off");

        for (int i = 0; i < variants.size(); i++) {
            Files.write(cacheFile.toPath(), variants.get(i));
            RecipeCacheTestSupport.Counter rebuildCounter = new RecipeCacheTestSupport.Counter();
            List<IRecipe> fresh = Collections.<IRecipe>singletonList(
                new RecipeCacheTestSupport.CountingShaped(
                    rebuildCounter,
                    1,
                    1,
                    new ItemStack[] { stack(base, 1) },
                    stack(out, 1)));
            RecipeCache rebuilt = RecipeCache
                .prepare(RecipeSnapshot.read(fresh, names, OreEntries.none()), cacheFile, names, null);
            assertEquals(1, rebuildCounter.matches, "variant " + i + " must rebuild every recipe");
            assertTrue(
                rebuilt.getReport()
                    .contains("rebuilt"),
                rebuilt.getReport());
            assertTrue(
                rebuilt.getReport()
                    .contains(expectedWords.get(i)),
                "variant " + i + ": " + rebuilt.getReport());
            assertEquals(original.getFingerprint().length, rebuilt.getFingerprint().length);
            assertEquals(
                1,
                rebuilt.recipesFor(ItemKey.of(stack(out, 1)))
                    .size());

            RecipeCacheTestSupport.Counter nextCounter = new RecipeCacheTestSupport.Counter();
            List<IRecipe> nextRecipes = Collections.<IRecipe>singletonList(
                new RecipeCacheTestSupport.CountingShaped(
                    nextCounter,
                    1,
                    1,
                    new ItemStack[] { stack(base, 1) },
                    stack(out, 1)));
            RecipeCache next = RecipeCache
                .prepare(RecipeSnapshot.read(nextRecipes, names, OreEntries.none()), cacheFile, names, null);
            assertEquals(0, nextCounter.matches, "variant " + i + " must write a valid file again");
            assertTrue(
                next.getReport()
                    .contains("used"),
                next.getReport());
        }
    }

    /** Directly fills the headless item registry maps so numeric ids can be assigned and swapped. */
    private static final class TestRegistry {

        private final RegistryNamespaced registry = (RegistryNamespaced) Item.itemRegistry;
        private final ObjectIntIdentityMap ids;
        private final Map names;
        private final Map inverse;
        private final List<Item> addedItems = new ArrayList<Item>();
        private final List<String> addedNames = new ArrayList<String>();

        @SuppressWarnings("unchecked")
        TestRegistry() throws Exception {
            ids = (ObjectIntIdentityMap) field(RegistryNamespaced.class, "underlyingIntegerMap").get(registry);
            names = (Map) field(net.minecraft.util.RegistrySimple.class, "registryObjects").get(registry);
            inverse = (Map) field(RegistryNamespaced.class, "field_148758_b").get(registry);
        }

        private static Field field(Class<?> type, String name) throws Exception {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        }

        void add(Item item, int id, String name) {
            ids.func_148746_a(item, id);
            names.put(name, item);
            inverse.put(item, name);
            addedItems.add(item);
            addedNames.add(name);
        }

        void assignId(Item item, int id) {
            ids.func_148746_a(item, id);
        }

        @SuppressWarnings("unchecked")
        void cleanup() {
            try {
                Map identity = (Map) field(ObjectIntIdentityMap.class, "field_148749_a").get(ids);
                List list = (List) field(ObjectIntIdentityMap.class, "field_148748_b").get(ids);
                for (Item item : addedItems) {
                    identity.remove(item);
                    inverse.remove(item);
                    for (int i = 0; i < list.size(); i++) {
                        if (list.get(i) == item) {
                            list.set(i, null);
                        }
                    }
                }
                for (String name : addedNames) {
                    names.remove(name);
                }
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        }
    }
}
