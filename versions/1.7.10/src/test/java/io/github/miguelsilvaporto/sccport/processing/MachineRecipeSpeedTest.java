package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Speed of the one-per-machine-type output index and lazy building. */
class MachineRecipeSpeedTest {

    @Test
    void fiftyThousandRecipesPlanTwoHundredStepsUnderFiftyMilliseconds() {
        Item base = item("speed_base");
        Item finalItem = item("speed_final");
        Item fillerOut = item("speed_filler_out");
        Item[] intermediate = new Item[199];
        for (int i = 0; i < intermediate.length; i++) {
            intermediate[i] = item("speed_mid_" + i);
        }
        List<TaughtRecipe> recipes = new ArrayList<TaughtRecipe>(50000);
        for (int i = 0; i < intermediate.length; i++) {
            recipes.add(
                new TaughtRecipe(
                    "mid_" + i,
                    "test:bench",
                    key(intermediate[i]),
                    1,
                    Arrays.asList(RecipeIngredient.of(key(base), 1))));
        }
        List<RecipeIngredient> finalInputs = new ArrayList<RecipeIngredient>(intermediate.length);
        for (Item item : intermediate) {
            finalInputs.add(RecipeIngredient.of(key(item), 1));
        }
        recipes.add(new TaughtRecipe("final", "test:bench", key(finalItem), 1, finalInputs));
        RecipeIngredient fillerInput = RecipeIngredient.of(key(base), 1);
        for (int i = recipes.size(); i < 50000; i++) {
            recipes.add(
                new TaughtRecipe(
                    "filler_" + i,
                    "test:bench",
                    key(fillerOut),
                    1,
                    Arrays.asList(fillerInput)));
        }
        assertEquals(50000, recipes.size());

        MachineRecipeSource source = new MachineRecipeSource(RecipeSource.empty(), recipes);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(base), 1000L);
        // Warm up the planner code paths once, then measure the 200-step plan.
        CraftPlan warm = CraftPlanner.plan(
            stack(finalItem, 1),
            1L,
            stock,
            source,
            FluidStore.empty(),
            FluidOption.AUTO);
        assertTrue(warm.isPossible(), "missing=" + warm.getMissingItems());
        assertEquals(200, warm.getSteps()
            .size());

        long start = System.nanoTime();
        CraftPlan plan = CraftPlanner.plan(
            stack(finalItem, 1),
            1L,
            stock,
            source,
            FluidStore.empty(),
            FluidOption.AUTO);
        long elapsedNanos = System.nanoTime() - start;
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        assertEquals(200, plan.getSteps()
            .size());
        assertEquals(
            199L,
            plan.getItemsTaken()
                .get(key(base))
                .longValue());
        assertTrue(
            elapsedNanos < 50_000_000L,
            "200-step plan over 50,000 recipes took " + (elapsedNanos / 1_000_000.0D) + " ms");
    }

    @Test
    void machineTypeIndexesAreBuiltOnceAndOnlyWhenPlanning() {
        MachineRecipeCatalog.clear();
        String type = "test:lazy_machine";
        NetworkMachines.Info info = new NetworkMachines.Info();
        info.addMachineType(type);
        RecipeSource source = info.source(RecipeSource.empty());
        assertFalse(
            MachineRecipeCatalog.isCached(type),
            "network scan/source creation must not build machine indexes on the server thread");
        assertEquals(0, MachineRecipeCatalog.buildCount(type));
        assertTrue(source.isReady());
        assertEquals(0, MachineRecipeCatalog.buildCount(type));

        Item out = item("lazy_out");
        assertTrue(source.recipesFor(key(out))
            .isEmpty());
        assertTrue(MachineRecipeCatalog.isCached(type));
        assertEquals(1, MachineRecipeCatalog.buildCount(type));
        source.recipesFor(key(out));
        source.recipesFor(key(out));
        assertEquals(1, MachineRecipeCatalog.buildCount(type), "the index is built once per type");
        MachineRecipeCatalog.clear();
        assertEquals(0, MachineRecipeCatalog.buildCount(type));
    }

    @Test
    void indexedSourceAnswersByOutputWithoutWalkingOtherRecipes() {
        Item wanted = item("index_wanted");
        Item other = item("index_other");
        List<TaughtRecipe> recipes = new ArrayList<TaughtRecipe>();
        for (int i = 0; i < 1000; i++) {
            recipes.add(
                new TaughtRecipe(
                    "other_" + i,
                    "test:index",
                    key(other),
                    1,
                    Arrays.asList(RecipeIngredient.of(key(other), 1))));
        }
        recipes.add(
            new TaughtRecipe(
                "wanted",
                "test:index",
                key(wanted),
                1,
                Arrays.asList(RecipeIngredient.of(key(other), 1))));
        MachineRecipeSource source = new MachineRecipeSource(RecipeSource.empty(), recipes);
        assertEquals(
            1,
            source.recipesFor(key(wanted))
                .size());
        assertEquals(
            1000,
            source.recipesFor(key(other))
                .size());
        assertEquals(
            0,
            source.recipesFor(key(item("index_missing")))
                .size());
    }
}
