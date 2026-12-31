package io.github.miguelsilvaporto.sccport.real;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Prints the plans of the documented targets, for docs/research/real-plans.md. */
class RealRecipesSmokeTest {

    @Test
    void printsThePlansOfTheDocumentedTargets() {
        assumeTrue(RealRecipes.configuredFolder() != null, "scc.real.recipes not set; real recipe tests skipped");
        assumeTrue(
            !RealRecipes.configuredCompleteFolder(),
            "legacy network tests require an old receitas-reais folder; scc-gravacao is covered by RealRobotRecordingTest");
        RealRecipes real = RealRecipes.loadConfigured();
        // The first plan of a network reads all its recipes; the times printed are those after it.
        for (String net : System.getProperty("scc.nets", "C2,C3,C5,G1,G2,G3,G4")
            .split(",")) {
            long start = System.nanoTime();
            real.source(real.network(net));
            long read = System.nanoTime();
            real.plan(net, real.key(4041), 1, FluidStore.empty());
            System.out.println(
                "FIRST " + net
                    + " recipes "
                    + (read - start) / 1_000_000
                    + " ms, plan "
                    + (System.nanoTime() - read) / 1_000_000
                    + " ms");
        }
        print(real, "C3", 15941, 4);
        print(real, "C2", 4041, 8);
        print(real, "C5", 4251, 16);
        print(real, "C2", 4777, 8);
        for (int target : new int[] { 4479, 4466 }) {
            for (String net : System.getProperty("scc.gnets", "G1,G2,G3,G4")
                .split(",")) {
                print(real, net, target, 1);
            }
        }
    }

    private static void print(RealRecipes real, String network, int target, int amount) {
        long start = System.nanoTime();
        CraftPlan plan = real.plan(network, real.key(target), amount, FluidStore.empty());
        double ms = (System.nanoTime() - start) / 1e6D;
        assertFalse(plan.isLimitReached(), network + " " + real.info(target).name);
        System.out.println(
            "PLAN " + network
                + " "
                + amount
                + "x "
                + real.info(target).name
                + ": possible="
                + plan.isPossible()
                + " steps="
                + plan.getSteps()
                    .size()
                + String.format(java.util.Locale.ROOT, " in %.1f ms", ms));
        for (CraftStep step : plan.getSteps()) {
            CraftRecipe recipe = step.getRecipe();
            StringBuilder line = new StringBuilder("  ").append(step.getTimes())
                .append("x ")
                .append(describe(recipe.getOutputKey()));
            if (recipe.getOutputCount() > 1) {
                line.append(" (gives ")
                    .append(recipe.getOutputCount())
                    .append(")");
            }
            line.append(" [")
                .append(
                    recipe.isMachineRecipe() ? recipe.getMachineType()
                        .substring(
                            recipe.getMachineType()
                                .lastIndexOf('.') + 1)
                        : "table")
                .append("] <- ")
                .append(describeMap(step.getItemsUsed()));
            if (!step.getFluidUsed()
                .isEmpty()) {
                line.append(" + ")
                    .append(describeFluids(step.getFluidUsed()));
            }
            System.out.println(line);
        }
        System.out.println(
            "  MISSING " + describeMap(plan.getMissingItems()) + "; fluids " + describeFluids(plan.getMissingFluids()));
        System.out.println("  TAKEN " + describeMap(plan.getItemsTaken()));
        System.out.println("  LEFT " + describeMap(plan.getItemsLeft()));
    }

    private static String describeMap(Map<ItemKey, Long> map) {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<ItemKey, Long> entry : map.entrySet()) {
            if (b.length() > 0) {
                b.append(", ");
            }
            b.append(entry.getValue())
                .append("x ")
                .append(describe(entry.getKey()));
        }
        return b.length() == 0 ? "-" : b.toString();
    }

    private static String describeFluids(Map<FluidKey, Long> map) {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<FluidKey, Long> entry : map.entrySet()) {
            if (b.length() > 0) {
                b.append(", ");
            }
            b.append(entry.getValue())
                .append("mB ")
                .append(
                    entry.getKey()
                        .getName());
        }
        return b.length() == 0 ? "-" : b.toString();
    }

    private static String describe(ItemKey key) {
        return key.toStack(1)
            .getDisplayName();
    }
}
