package io.github.miguelsilvaporto.sccport.real;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.RealReferenceSolver;
import io.github.miguelsilvaporto.sccport.order.OrderPlanning;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** The six seeded full-pack mismatches: ordered tool steps and least material routes. */
class RealRecipesMismatchTest {

    @BeforeAll
    static void requireRealRecipes() {
        assumeTrue(
            RealRecipes.configuredFolder() != null,
            "scc.real.recipes not set; pass -Pscc.real.recipes=<folder> or set SCC_REAL_RECIPES to run real recipe tests");
        assumeTrue(
            !RealRecipes.configuredCompleteFolder(),
            "legacy network tests require an old receitas-reais folder; scc-gravacao is covered by RealRobotRecordingTest");
    }

    @Test
    void cupronickelWireC3PlanIsOrderedSoEveryToolExistsBeforeUse() {
        assertPlanPassesChecker("C3", 4787);
    }

    @Test
    void stencilTableG1PlanIsOrderedSoEveryToolExistsBeforeUse() {
        assertPlanPassesChecker("G1", 48293);
    }

    @Test
    void energeticSilverDustG2TakesTheCheapestBatch() {
        assertMatchesReference("G2", 14289);
    }

    @Test
    void magneticIronShardC2MatchesReferenceMaterial() {
        assertMatchesReference("C2", 88674);
    }

    @Test
    void electrumShardC2MatchesReferenceMaterial() {
        assertMatchesReference("C2", 88026);
    }

    @Test
    void tinAlloyShardG2MatchesReferenceMaterial() {
        assertMatchesReference("G2", 88296);
    }

    @Test
    void framedDrawersG3PlanKeepsEveryStepOrderedForItsInputs() {
        assertPlanPassesChecker("G3", 4321);
    }

    @Test
    void storageUpgradeG3PlanKeepsEveryStepOrderedForItsInputs() {
        assertPlanPassesChecker("G3", 93101);
    }

    @Test
    void steamCompressorG1PlanKeepsEveryStepOrderedForItsInputs() {
        assertPlanPassesChecker("G1", 6512);
    }

    private static void assertPlanPassesChecker(String networkName, int target) {
        RealRecipes real = RealRecipes.loadConfigured();
        RealRecipes.Network network = real.network(networkName);
        CraftPlan plan = real.plan(networkName, real.key(target), 1, FluidStore.empty());
        assertTrue(plan.isPossible(), describe(real, plan));
        assertNull(
            PlanChecker.check(plan, 1L, network.stock(), FluidStore.empty(), RealRecipes.environment(network)),
            describe(real, plan));
    }

    private static void assertMatchesReference(String networkName, int target) {
        RealRecipes real = RealRecipes.loadConfigured();
        RealRecipes.Network network = real.network(networkName);
        ItemKey key = real.key(target);
        CraftPlan plan = real.plan(networkName, key, 1, FluidStore.empty());
        assertTrue(plan.isPossible(), describe(real, plan));
        assertNull(
            PlanChecker.check(plan, 1L, network.stock(), FluidStore.empty(), RealRecipes.environment(network)),
            describe(real, plan));
        RealReferenceSolver reference = new RealReferenceSolver(
            real,
            OrderPlanning.planningStock(network.stock(), key),
            RealRecipes.environment(network),
            FluidStore.empty());
        RealReferenceSolver.Result result = reference.solve(key, 1L);
        assertTrue(result.possible, describe(real, plan));
        assertTrue(
            plan.getMaterialCost() <= result.materialCost + 1.0e-6D,
            "plan takes " + plan
                .getMaterialCost() + " instead of " + result.materialCost + ": " + describe(real, plan));
    }

    private static String describe(RealRecipes real, CraftPlan plan) {
        StringBuilder builder = new StringBuilder();
        builder.append(
            plan.getTargetKey()
                .toStack(1)
                .getDisplayName())
            .append(" possible=")
            .append(plan.isPossible())
            .append(" material=")
            .append(plan.getMaterialCost())
            .append(" taken=")
            .append(plan.getItemsTaken())
            .append(" left=")
            .append(plan.getItemsLeft());
        for (io.github.miguelsilvaporto.sccport.craft.CraftStep step : plan.getSteps()) {
            builder.append(" | ")
                .append(step.getTimes())
                .append('x')
                .append(
                    step.getRecipe()
                        .getOutputKey()
                        .toStack(1)
                        .getDisplayName())
                .append('@')
                .append(
                    step.getRecipe()
                        .getMachineType());
        }
        return builder.toString();
    }
}
