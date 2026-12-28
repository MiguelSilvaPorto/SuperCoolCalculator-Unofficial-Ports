package io.github.miguelsilvaporto.sccport.real;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.processing.RecipeFluid;
import io.github.miguelsilvaporto.sccport.processing.RecipeIngredient;
import io.github.miguelsilvaporto.sccport.processing.TaughtRecipe;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Real G2/G4 Vacuum Tube plans with fluid-only melting fixtures. */
class RealFluidRecipeTest {

    @BeforeAll
    static void requireRealRecipes() {
        assumeTrue(RealRecipes.configuredFolder() != null, "scc.real.recipes not set");
        assumeTrue(
            !RealRecipes.configuredCompleteFolder(),
            "legacy network tests require an old receitas-reais folder; scc-gravacao is covered by RealRobotRecordingTest");
    }

    @Test
    void vacuumTubeInG2AndG4UsesFluidStepsFromIngots() {
        RealRecipes real = RealRecipes.loadConfigured();
        for (String net : new String[] { "G2", "G4" }) {
            RealRecipes.Network network = real.network(net);
            List<TaughtRecipe> extra = Arrays
                .asList(melt(real, "molten.steel", 1575, 144), melt(real, "molten.brass", 13451, 144));
            RecipeSource source = real.sourceWith(network, extra);
            Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>(network.stock());
            CraftPlan plan = CraftPlanner.plan(
                real.key(4479)
                    .toStack(1),
                1L,
                stock,
                source,
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey>emptyList(),
                stock,
                Collections.<ItemKey>emptySet(),
                new HashSet<String>(network.machineTypes()),
                RecipeChoices.NONE,
                RealRecipes.environment(network),
                null);
            assertTrue(
                plan.isPossible(),
                net + " possible="
                    + plan.isPossible()
                    + " problem="
                    + plan.getProblem()
                    + " steps="
                    + plan.getSteps()
                        .size()
                    + " missing="
                    + plan.getMissingItems()
                    + " fluids="
                    + plan.getMissingFluids());
            boolean fluidStep = false;
            for (CraftStep step : plan.getSteps()) {
                fluidStep |= step.getRecipe()
                    .getOutput() == null
                    && step.getRecipe()
                        .getFluidOutputKey() != null;
            }
            assertTrue(fluidStep, net + " must produce a fluid step from ingots");
        }
    }

    private static TaughtRecipe melt(RealRecipes real, String fluidName, int ingotNumber, int amount) {
        List<RecipeIngredient> ingredients = new ArrayList<RecipeIngredient>();
        ingredients.add(new RecipeIngredient(real.key(ingotNumber), 1, false));
        List<RecipeFluid> fluidOutputs = new ArrayList<RecipeFluid>();
        fluidOutputs.add(new RecipeFluid(real.fluidKey(fluidName), amount));
        return new TaughtRecipe(
            "fixture:melt:" + fluidName,
            "gregtech:gt.recipe.extractor",
            null,
            0,
            ingredients,
            null,
            null,
            fluidOutputs,
            false,
            null,
            null,
            -1,
            -1);
    }
}
