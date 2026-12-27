package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import net.minecraft.item.Item;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.FakeMachine;
import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.TestStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Report #180 / rule 7: recipes that consume their own result. */
class SelfConsumingRecipeTest {

    private static TaughtRecipe poisonousPotatoRecipe(Item poisonousPotato, Item potato) {
        return new TaughtRecipe(
            "poisonous_potato",
            "test:crafting",
            key(poisonousPotato),
            4,
            Arrays.asList(
                new RecipeIngredient(key(potato), 8, false),
                new RecipeIngredient(key(poisonousPotato), 1, false)));
    }

    @Test
    void netGainAndRunFormulaUseNetGainNotOutputCount() {
        Item poisonousPotato = item("poisonous_potato");
        Item potato = item("potato");
        TaughtRecipe recipe = poisonousPotatoRecipe(poisonousPotato, potato);
        assertTrue(recipe.selfConsuming());
        assertEquals(3L, recipe.netGainPerRun(), "4 out - 1 seed = +3");
        assertEquals(1L, recipe.runsFor(2L), "need 2: ceil(2 / 3) = 1");
        assertEquals(1L, recipe.runsFor(3L));
        assertEquals(2L, recipe.runsFor(4L), "need 4: ceil(4 / 3) = 2");
        assertEquals(2L, recipe.runsFor(6L));
        assertEquals(4L, recipe.runsFor(10L));
        assertTrue(recipe.usable());
    }

    @Test
    void zeroOrNegativeNetGainIsNeverUsed() {
        Item poisonousPotato = item("poisonous_potato");
        Item potato = item("potato");
        ItemKey out = key(poisonousPotato);
        TaughtRecipe zero = new TaughtRecipe(
            "zero",
            "test:crafting",
            out,
            1,
            Arrays.asList(
                new RecipeIngredient(key(potato), 8, false),
                new RecipeIngredient(out, 1, false)));
        TaughtRecipe loss = new TaughtRecipe(
            "loss",
            "test:crafting",
            out,
            2,
            Arrays.asList(new RecipeIngredient(out, 3, false)));
        assertEquals(0L, zero.netGainPerRun());
        assertFalse(zero.usable());
        assertEquals(-1L, zero.runsFor(1L));
        assertEquals(-1L, loss.netGainPerRun());
        assertFalse(loss.usable());

        TestStore store = new TestStore().put(poisonousPotato, 5)
            .put(potato, 8);
        FakeMachine machine = new FakeMachine("m", "test:crafting").attach(loss, 1);
        ProcessingEngine engine = new ProcessingEngine(store);
        assertFalse(engine.start(loss, 1));
        assertEquals(ProcessingEngine.Status.FAILED_NET_GAIN, engine.status());
        assertEquals(5L, store.count(out), "a recipe with no net gain never moves anything");
        engine.tick(Arrays.<MachineTarget>asList(machine));
        assertEquals(5L, store.count(out));
        assertTrue(machine.inputs.isEmpty());
    }

    @Test
    void oneSeedIsReservedAndCountedAsReturnedAndRunsAreSequential() {
        Item poisonousPotato = item("poisonous_potato");
        Item potato = item("potato");
        TaughtRecipe recipe = poisonousPotatoRecipe(poisonousPotato, potato);
        // Start with one seed and 16 potatoes, order 5: ceil(5 / 3) = 2 runs.
        TestStore store = new TestStore().put(poisonousPotato, 1)
            .put(potato, 16);
        FakeMachine machine = new FakeMachine("m", "test:crafting").attach(recipe, 1);
        ProcessingEngine engine = new ProcessingEngine(store);

        assertTrue(engine.start(recipe, 5L));
        assertEquals(2L, engine.runsPlanned(), "runs = ceil(needed / net gain), not needed / output count");
        engine.tick(Arrays.<MachineTarget>asList(machine));
        // First run took the single seed plus 8 potatoes.
        assertEquals(0L, store.count(key(poisonousPotato)));
        assertEquals(8L, store.count(key(potato)));
        assertEquals(1, machine.countIngredient(key(poisonousPotato)));
        assertEquals(8, machine.countIngredient(key(potato)));

        for (int run = 0; run < 2; run++) {
            while (!engine.isFinished()) {
                machine.tick();
                engine.tick(Arrays.<MachineTarget>asList(machine));
                if (engine.status() == ProcessingEngine.Status.DONE) {
                    break;
                }
            }
        }
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(2L, engine.runsDone());
        assertEquals(6L, engine.delivered(), "2 runs * net gain 3, seed counted as returned");
        assertEquals(7L, store.count(key(poisonousPotato)), "initial seed 1 + net gain 6");
        assertEquals(0L, store.count(key(potato)));
        assertTrue(machine.inputs.isEmpty(), "the seed and potatoes were used, nothing stays behind");
        assertTrue(machine.outputs.isEmpty());
    }

    @Test
    void withoutASeedItFailsWithAClearMessageNamingTheItemAndMovesNothing() {
        Item poisonousPotato = item("poisonous_potato");
        Item potato = item("potato");
        TaughtRecipe recipe = poisonousPotatoRecipe(poisonousPotato, potato);
        TestStore store = new TestStore().put(potato, 8);
        FakeMachine machine = new FakeMachine("m", "test:crafting").attach(recipe, 1);
        ProcessingEngine engine = new ProcessingEngine(store);

        assertTrue(engine.start(recipe, 2L));
        engine.tick(Arrays.<MachineTarget>asList(machine));
        assertTrue(engine.isFinished());
        assertEquals(ProcessingEngine.Status.FAILED_NO_SEED, engine.status());
        assertTrue(
            engine.message()
                .contains("scc_test_poisonous_potato"),
            "message must name the seed item: " + engine.message());
        assertEquals(key(poisonousPotato), engine.problemItem());
        assertEquals(8L, store.count(key(potato)), "no potatoes are taken without a seed");
        assertTrue(machine.inputs.isEmpty());
        assertTrue(machine.tools.isEmpty());
        assertEquals(0L, engine.delivered());
    }

    @Test
    void cancelMidSelfConsumingRecipeLeavesStorageConsistent() {
        Item poisonousPotato = item("poisonous_potato");
        Item potato = item("potato");
        TaughtRecipe recipe = poisonousPotatoRecipe(poisonousPotato, potato);
        TestStore store = new TestStore().put(poisonousPotato, 1)
            .put(potato, 8);
        FakeMachine machine = new FakeMachine("m", "test:crafting").attach(recipe, 2);
        ProcessingEngine engine = new ProcessingEngine(store);
        assertTrue(engine.start(recipe, 2L));
        engine.tick(Arrays.<MachineTarget>asList(machine));
        assertTrue(engine.cancel());
        engine.tick(Arrays.<MachineTarget>asList(machine));
        assertEquals(ProcessingEngine.Status.CANCELLED, engine.status());
        assertTrue(engine.isFinished());
        assertEquals(1L, store.count(key(poisonousPotato)), "seed and potatoes came back untouched");
        assertEquals(8L, store.count(key(potato)));
        assertTrue(machine.inputs.isEmpty());
    }
}
