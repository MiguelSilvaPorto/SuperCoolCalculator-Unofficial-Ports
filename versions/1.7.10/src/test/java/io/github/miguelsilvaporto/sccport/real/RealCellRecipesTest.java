package io.github.miguelsilvaporto.sccport.real;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Machine recipes consume cells as items and name their own empty-cell results. A container
 * callback must not give the empty cell a second time, or the planner promises free cells.
 */
class RealCellRecipesTest {

    private static final int ETHYLENE_CELL = 86450;
    private static final int EMPTY_CELL = 4440;
    private static final int CHLORINE_CELL = 49694;
    private static final int HYDROCHLORIC_ACID_CELL = 49786;

    @BeforeAll
    static void requireRealRecipes() {
        assumeTrue(RealRecipes.configuredFolder() != null, "scc.real.recipes not set");
        assumeTrue(
            !RealRecipes.configuredCompleteFolder(),
            "legacy network tests require an old receitas-reais folder; scc-gravacao is covered by RealRobotRecordingTest");
    }

    @Test
    void chemicalReactorCellRecipeDoesNotReturnASecondEmptyCell() {
        RealRecipes real = RealRecipes.loadConfigured();
        RealRecipes.Network network = real.network("G4");
        ItemKey ethyleneCell = real.key(ETHYLENE_CELL);
        ItemKey emptyCell = real.key(EMPTY_CELL);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(ethyleneCell, Long.valueOf(1L));
        FluidKey hydrogen = real.fluidKey("hydrogen");

        CraftPlan plan = plan(real, network, emptyCell, stock, hydrogen, 2000L);

        assertTrue(
            plan.isPossible(),
            "missing=" + plan.getMissingItems() + " fluids=" + plan.getMissingFluids() + " steps=" + plan.getSteps());
        assertEquals(
            Long.valueOf(1L),
            plan.getItemsTaken()
                .get(ethyleneCell));
        assertEquals(
            Long.valueOf(1L),
            plan.getItemsLeft()
                .get(emptyCell),
            "the recipe already outputs the empty cell; the input cell's container must not add another one");
        assertEquals(
            1L,
            plan.getItemsLeft()
                .get(emptyCell)
                .longValue());
    }

    @Test
    void chemicalReactorCellToCellRecipeDoesNotCreateAnEmptyCell() {
        RealRecipes real = RealRecipes.loadConfigured();
        RealRecipes.Network network = real.network("G4");
        ItemKey chlorineCell = real.key(CHLORINE_CELL);
        ItemKey acidCell = real.key(HYDROCHLORIC_ACID_CELL);
        ItemKey emptyCell = real.key(EMPTY_CELL);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(chlorineCell, Long.valueOf(1L));
        FluidKey hydrogen = real.fluidKey("hydrogen");

        CraftPlan plan = plan(real, network, acidCell, stock, hydrogen, 1000L);

        assertTrue(
            plan.isPossible(),
            "missing=" + plan.getMissingItems() + " fluids=" + plan.getMissingFluids() + " steps=" + plan.getSteps());
        assertEquals(
            Long.valueOf(1L),
            plan.getItemsTaken()
                .get(chlorineCell));
        assertEquals(
            Long.valueOf(1L),
            plan.getItemsLeft()
                .get(acidCell));
        assertFalse(
            plan.getItemsLeft()
                .containsKey(emptyCell),
            "a cell-to-cell machine recipe moves the cell, it does not hand out a second empty cell: "
                + plan.getItemsLeft());
    }

    private static CraftPlan plan(RealRecipes real, RealRecipes.Network network, ItemKey target,
        Map<ItemKey, Long> stock, FluidKey fluid, long amount) {
        FluidStore store = new FluidStore() {

            private long left = amount;

            @Override
            public long getAmount(FluidKey key) {
                return key != null && key.equals(fluid) ? left : 0L;
            }

            @Override
            public long drain(FluidKey key, long take, boolean simulate) {
                if (key == null || !key.equals(fluid) || take <= 0L) {
                    return 0L;
                }
                long got = Math.min(left, take);
                if (!simulate) {
                    left -= got;
                }
                return got;
            }

            @Override
            public long fill(FluidKey key, long give, boolean simulate) {
                return 0L;
            }
        };
        Map<ItemKey, Long> planning = new LinkedHashMap<ItemKey, Long>(stock);
        planning.remove(target);
        return CraftPlanner.plan(
            target.toStack(1),
            1L,
            planning,
            real.source(network),
            store,
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            new HashSet<String>(network.machineTypes()),
            RecipeChoices.NONE,
            RealRecipes.environment(network),
            null);
    }
}
