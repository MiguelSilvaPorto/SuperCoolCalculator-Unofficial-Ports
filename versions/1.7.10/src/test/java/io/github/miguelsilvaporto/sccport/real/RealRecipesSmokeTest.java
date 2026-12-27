package io.github.miguelsilvaporto.sccport.real;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.Collections;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.PlanEnvironment;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.order.OrderPlanning;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Temporary diagnostic: print real plans for the targets of the task. */
class RealRecipesSmokeTest {

    @Test
    void debugCopperPlate() {
        assumeTrue(RealRecipes.configuredFolder() != null, "scc.real.recipes not set; real recipe tests skipped");
        RealRecipes real = RealRecipes.loadConfigured();
        System.setProperty("scc.debug.planner", "true");
        long start = System.nanoTime();
        print(real, "G1", 4251, 1);
        System.out.println("ITER " + (System.nanoTime() - start) / 1_000_000 + " ms");
    }

    @Test
    void printReachability() {
        assumeTrue(RealRecipes.configuredFolder() != null, "scc.real.recipes not set; real recipe tests skipped");
        RealRecipes real = RealRecipes.loadConfigured();
        for (String net : new String[] { "G1", "G2", "G4" }) {
            RealRecipes.Network network = real.network(net);
            io.github.miguelsilvaporto.sccport.craft.ReachabilitySource.Reachable r = real.computeReachable(
                network.stock(),
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet(),
                FluidStore.empty(),
                environment(network),
                null);
            System.out.println("REACH " + net);
            for (int num : new int[] { 4479, 4466, 4960, 4777, 4462, 4782, 4961, 4951, 4955, 4956, 11851, 5247,
                4251, 4041, 15864, 15870, 93977, 527, 452, 1575, 4619, 17035, 32307, 62570, 62562 }) {
                System.out.println(
                    "   " + num + " " + real.info(num).name + " key=" + r.contains(real.key(num)) + " templ="
                        + r.containsTemplate(real.stack(num)));
            }
        }
    }

    @Test
    void debugC2Wire() {
        assumeTrue(RealRecipes.configuredFolder() != null, "scc.real.recipes not set; real recipe tests skipped");
        RealRecipes real = RealRecipes.loadConfigured();
        print(real, "C2", 4777, 8);
        print(real, "C2", 4777, 8);
    }

    @Test
    void debugG2Vac() {
        assumeTrue(RealRecipes.configuredFolder() != null, "scc.real.recipes not set; real recipe tests skipped");
        System.setProperty("scc.debug.planner", "true");
        RealRecipes real = RealRecipes.loadConfigured();
        print(real, "G2", 4479, 1);
        print(real, "G2", 4479, 1);
    }

    @Test
    void debugG2Parts() {
        assumeTrue(RealRecipes.configuredFolder() != null, "scc.real.recipes not set; real recipe tests skipped");
        System.setProperty("scc.debug.planner", "true");
        RealRecipes real = RealRecipes.loadConfigured();
        print(real, "G2", 454, 1);
        print(real, "G2", 4961, 1);
        print(real, "G2", 14956, 1);
        print(real, "G2", 93976, 1);
    }

    @Test
    void debugG1Vac() {
        assumeTrue(RealRecipes.configuredFolder() != null, "scc.real.recipes not set; real recipe tests skipped");
        RealRecipes real = RealRecipes.loadConfigured();
        print(real, "G1", 4479, 1);
        print(real, "G1", 4479, 1);
        print(real, "G1", 4479, 1);
    }

    @Test
    void debugSlowSolver() {
        assumeTrue(RealRecipes.configuredFolder() != null, "scc.real.recipes not set; real recipe tests skipped");
        RealRecipes real = RealRecipes.loadConfigured();
        RealRecipes.Network network = real.network("G1");
        io.github.miguelsilvaporto.sccport.craft.RealReferenceSolver solver = new io.github.miguelsilvaporto.sccport.craft.RealReferenceSolver(
            real,
            network.stock(),
            environment(network),
            FluidStore.empty());
        int num = real.numberByName("Steel Hammer Head");
        System.out.println("SLOW lookup number=" + num + " key=" + real.key(num) + " info=" + real.info(num));
        System.out.println("SLOW result=" + solver.solve(real.key(num), 1L).possible + " cost=" + solver.solve(real.key(num), 1L).materialCost);
        System.out.println("SLOW recipes=" + real.recipesFor(real.key(num)).size());
        for (int check : new int[] { 15865, 18518, 3513, 536, 454, 156, 527, 4308, 1575 }) {
            System.out.println(
                "SLOW reach " + check + " " + real.info(check).name + " -> " + solver.debugReachable(real.key(check)));
        }
    }

    @Test
    void printObservedTargets() {
        assumeTrue(RealRecipes.configuredFolder() != null, "scc.real.recipes not set; real recipe tests skipped");
        long startLoad = System.nanoTime();
        RealRecipes real = RealRecipes.loadConfigured();
        System.out.println(
            "REAL load: " + real.itemCount() + " items, " + real.recipeCount() + " recipe lines, "
                + (System.nanoTime() - startLoad) / 1_000_000 + " ms");

        print(real, "C3", 15941, 4);
        print(real, "C2", 4041, 8);
        print(real, "C5", 4251, 16);
        print(real, "C2", 4777, 8);
        for (String net : new String[] { "G1", "G2", "G3", "G4" }) {
            print(real, net, 4479, 1);
            print(real, net, 4466, 1);
        }
    }

    private static PlanEnvironment environment(RealRecipes.Network network) {
        if (network.machineTypes()
            .isEmpty()) {
            return PlanEnvironment.builder()
                .noMachines()
                .build();
        }
        PlanEnvironment.Builder builder = PlanEnvironment.builder();
        for (String machine : network.machineTypes()) {
            builder.machine(machine, 1, 32L, true);
        }
        return builder.build();
    }

    private static void print(RealRecipes real, String networkName, int targetNumber, int amount) {
        RealRecipes.Network network = real.network(networkName);
        Map<ItemKey, Long> stock = network.stock();
        ItemStack target = real.stack(targetNumber, 1);
        long start = System.nanoTime();
        CraftPlan plan;
        try {
            plan = OrderPlanning.planCraft(
                target,
                amount,
                stock,
                real,
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet(),
                io.github.miguelsilvaporto.sccport.craft.RecipeChoices.NONE,
                environment(network),
                null);
        } catch (Throwable t) {
            System.out.println(
                "PLAN " + networkName + " " + amount + "x " + real.info(targetNumber).name + " CRASH " + t);
            t.printStackTrace(System.out);
            return;
        }
        long ms = (System.nanoTime() - start) / 1_000_000;
        System.out.println(
            "PLAN " + networkName + " " + amount + "x " + real.info(targetNumber).name + ": possible="
                + plan.isPossible() + " problem=" + plan.getProblem() + " steps=" + plan.getSteps()
                    .size() + " in " + ms + " ms");
        for (CraftStep step : plan.getSteps()) {
            CraftRecipe recipe = step.getRecipe();
            String kind = recipe.isMachineRecipe() ? recipe.getMachineType() : "mesa";
            System.out.println(
                "    " + step.getTimes() + "x -> " + describe(recipe.getOutputKey())
                    + " [" + kind + "] used=" + describeMap(step.getItemsUsed())
                    + (recipe.getTools()
                        .isEmpty() ? ""
                            : " tools=" + recipe.getTools()
                                .size())
                    + (recipe.getFluidInputs()
                        .isEmpty() ? ""
                            : " fluids=" + describeFluids(recipe.getFluidInputs()))
                    + (step.getToolUses()
                        .isEmpty() ? "" : " toolUses=" + step.getToolUses())
                    + (step.getFluidUsed()
                        .isEmpty() ? "" : " fluidUsed=" + describeFluids(step.getFluidUsed())));
        }
        if (!plan.getMissingItems()
            .isEmpty() || !plan.getMissingFluids()
                .isEmpty()) {
            System.out.println(
                "    MISSING " + describeMap(plan.getMissingItems()) + " fluids=" + describeFluids(
                    plan.getMissingFluids()));
        }
        System.out.println(
            "    TAKEN " + describeMap(plan.getItemsTaken()) + " LEFT " + describeMap(plan.getItemsLeft()));
        System.out.println("    TOOLS " + plan.getTools());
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
                .append(entry.getKey()
                    .getName());
        }
        return b.length() == 0 ? "-" : b.toString();
    }

    private static String describe(ItemKey key) {
        if (key == null) {
            return "null";
        }
        ItemStack stack = key.toStack(1);
        String registry;
        try {
            registry = String.valueOf(Item.itemRegistry.getNameForObject(key.getItem()));
        } catch (RuntimeException e) {
            registry = "?";
        }
        return stack.getDisplayName() + " {" + registry + ":" + key.getDamage() + "}";
    }
}
