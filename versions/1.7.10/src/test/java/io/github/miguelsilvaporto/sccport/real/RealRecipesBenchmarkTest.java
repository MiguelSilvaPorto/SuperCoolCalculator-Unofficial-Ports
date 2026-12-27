package io.github.miguelsilvaporto.sccport.real;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.PlanEnvironment;
import io.github.miguelsilvaporto.sccport.craft.PlanProblem;
import io.github.miguelsilvaporto.sccport.craft.RealReferenceSolver;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.order.OrderPlanning;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Random-target benchmark against an independent slow recursive reference solver. */
class RealRecipesBenchmarkTest {

    private static final String[] NETWORKS = new String[] { "G1", "G2", "G3", "G4", "C2", "C3", "C5" };

    @BeforeAll
    static void requireRealRecipes() {
        assumeTrue(
            RealRecipes.configuredFolder() != null,
            "scc.real.recipes not set; pass -Pscc.real.recipes=<folder> or set SCC_REAL_RECIPES to run real recipe tests");
    }

    @Test
    void randomTargetsMatchSlowReferenceSolver() {
        RealRecipes real = RealRecipes.loadConfigured();
        int count = intSetting("scc.real.benchmark.count", "SCC_REAL_BENCH_COUNT", 300);
        long seed = longSetting("scc.real.benchmark.seed", "SCC_REAL_BENCH_SEED", 0x5CC7EA1L);
        if (count <= 0) {
            return;
        }
        Map<String, PlanEnvironment> environments = new HashMap<String, PlanEnvironment>();
        Map<String, RealReferenceSolver> solvers = new HashMap<String, RealReferenceSolver>();
        for (String net : NETWORKS) {
            RealRecipes.Network network = real.network(net);
            PlanEnvironment env = environment(network);
            environments.put(net, env);
            solvers.put(
                net,
                new RealReferenceSolver(
                    real,
                    network.stock(),
                    env,
                    FluidStore.empty()));
        }
        List<Target> targets = sample(real, new Random(seed), count);

        // Warm up lazy recipe loading and JIT so the timed pass measures the planner, not the loader.
        int warmIndex = 0;
        for (Target target : targets) {
            progress("warm " + warmIndex++ + " " + target.network + " " + name(target.key));
            plan(real, target, environments.get(target.network));
        }

        long[] times = new long[targets.size()];
        int possible = 0;
        int impossible = 0;
        int possibleAgreement = 0;
        int materialAgreement = 0;
        int possibleMismatches = 0;
        int materialMismatches = 0;
        int limits = 0;
        int slowErrors = 0;
        int nonNoneProblems = 0;
        List<String> samples = new ArrayList<String>();
        for (int i = 0; i < targets.size(); i++) {
            Target target = targets.get(i);
            RealRecipes.Network network = real.network(target.network);
            PlanEnvironment env = environments.get(target.network);
            progress("timed " + i + " " + target.network + " " + name(target.key));
            long start = System.nanoTime();
            CraftPlan plan = plan(real, target, env);
            times[i] = System.nanoTime() - start;
            if (plan.isLimitReached()) {
                limits++;
            }
            if (plan.getProblem() != PlanProblem.NONE) {
                nonNoneProblems++;
            }
            Map<ItemKey, Long> planning = OrderPlanning.planningStock(network.stock(), target.key);
            RealReferenceSolver.Result reference;
            try {
                RealReferenceSolver solver = solvers.get(target.network);
                if (network.stock()
                    .containsKey(target.key)) {
                    solver = new RealReferenceSolver(real, planning, env, FluidStore.empty());
                }
                reference = solver.solve(target.key, 1L);
            } catch (RuntimeException e) {
                slowErrors++;
                if (samples.size() < 12) {
                    samples.add(
                        target.network + " " + name(target.key) + " slow error " + e);
                }
                continue;
            }
            if (plan.isPossible() == reference.possible) {
                possibleAgreement++;
                if (plan.isPossible()) {
                    possible++;
                    double plannerCost = plan.getMaterialCost();
                    double referenceCost = reference.materialCost;
                    double tolerance = 5e-4D * Math.max(1.0D, Math.max(plannerCost, referenceCost));
                    if (Math.abs(plannerCost - referenceCost) <= tolerance) {
                        materialAgreement++;
                    } else {
                        materialMismatches++;
                        if (samples.size() < 12) {
                            samples.add(
                                target.network + " " + name(target.key) + " material planner=" + plannerCost
                                    + " ref=" + referenceCost + " " + describe(plan));
                        }
                    }
                } else {
                    impossible++;
                }
            } else {
                possibleMismatches++;
                if (samples.size() < 12) {
                    samples.add(
                        target.network + " " + name(target.key) + " possible planner=" + plan.isPossible()
                            + " ref=" + reference.possible + " " + describe(plan));
                }
            }
        }

        long[] sortedTimes = times.clone();
        Arrays.sort(sortedTimes);
        long median = sortedTimes[sortedTimes.length / 2];
        long worst = sortedTimes[sortedTimes.length - 1];
        double medianMs = median / 1_000_000.0D;
        double worstMs = worst / 1_000_000.0D;
        String summary = "REAL BENCH targets=" + targets.size()
            + " possible="
            + possible
            + " impossible="
            + impossible
            + " possibleAgreement="
            + possibleAgreement
            + " materialAgreement="
            + materialAgreement
            + " slowErrors="
            + slowErrors
            + " limits="
            + limits
            + " nonNoneProblems="
            + nonNoneProblems
            + " medianMs="
            + String.format(Locale.ROOT, "%.3f", medianMs)
            + " worstMs="
            + String.format(Locale.ROOT, "%.3f", worstMs);
        System.out.println(summary);
        for (String sample : samples) {
            System.out.println("  MISMATCH " + sample);
        }
        assertEquals(0, slowErrors, summary + " samples=" + samples);
        assertEquals(0, possibleMismatches, summary + " samples=" + samples);
        assertEquals(0, materialMismatches, summary + " samples=" + samples);
        assertTrue(limits * 100L < targets.size(), "limits below 1%: " + summary);
        assertTrue(medianMs < 20.0D, "median below 20 ms: " + summary);
        assertTrue(worstMs < 500.0D, "worst below 500 ms: " + summary);
    }

    private static List<Target> sample(RealRecipes real, Random random, int count) {
        List<Target> targets = new ArrayList<Target>(count);
        Set<String> seen = new HashSet<String>();
        int attempts = 0;
        while (targets.size() < count && attempts++ < count * 50) {
            String network = NETWORKS[random.nextInt(NETWORKS.length)];
            RealRecipes.Network net = real.network(network);
            ItemKey key;
            if (random.nextInt(100) < 50) {
                List<ItemKey> stockKeys = new ArrayList<ItemKey>(net.stock()
                    .keySet());
                key = stockKeys.get(random.nextInt(stockKeys.size()));
            } else {
                int line = random.nextInt(real.recipeCount());
                key = real.outputKeyAtLine(line);
            }
            if (key == null) {
                continue;
            }
            String id = network + "|" + key;
            if (!seen.add(id)) {
                continue;
            }
            targets.add(new Target(network, key));
        }
        return targets;
    }

    private static CraftPlan plan(RealRecipes real, Target target, PlanEnvironment env) {
        RealRecipes.Network network = real.network(target.network);
        ItemStack stack = target.key.toStack(1);
        return OrderPlanning.planCraft(
            stack,
            1,
            network.stock(),
            real,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            RecipeChoices.NONE,
            env,
            null);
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

    private static void progress(String text) {
        try (java.io.FileWriter out = new java.io.FileWriter(
            "C:/Users/Miguel Silva Porto/AppData/Local/Temp/bench-progress.txt",
            true)) {
            out.write(text);
            out.write('\n');
        } catch (java.io.IOException ignored) {
            // debug only
        }
    }

    private static int intSetting(String property, String env, int fallback) {
        String value = System.getProperty(property);
        if (value == null || value.trim()
            .isEmpty()) {
            value = System.getenv(env);
        }
        if (value == null || value.trim()
            .isEmpty()) {
            return fallback;
        }
        return Integer.parseInt(value.trim());
    }

    private static long longSetting(String property, String env, long fallback) {
        String value = System.getProperty(property);
        if (value == null || value.trim()
            .isEmpty()) {
            value = System.getenv(env);
        }
        if (value == null || value.trim()
            .isEmpty()) {
            return fallback;
        }
        return Long.parseLong(value.trim());
    }

    private static String describe(CraftPlan plan) {
        StringBuilder builder = new StringBuilder();
        builder.append("steps=")
            .append(plan.getSteps().size())
            .append(" taken=");
        for (Map.Entry<ItemKey, Long> entry : plan.getItemsTaken()
            .entrySet()) {
            builder.append(entry.getValue())
                .append('x')
                .append(name(entry.getKey()))
                .append(',');
        }
        builder.append(" missing=")
            .append(plan.getMissingItems())
            .append(" missingFluids=")
            .append(plan.getMissingFluids());
        for (CraftStep step : plan.getSteps()) {
            builder.append(" | ")
                .append(step.getTimes())
                .append('x')
                .append(name(step.getRecipe()
                    .getOutputKey()))
                .append('@')
                .append(step.getRecipe()
                    .isMachineRecipe() ? step.getRecipe()
                        .getMachineType() : "mesa");
        }
        return builder.toString();
    }

    private static String name(ItemKey key) {
        if (key == null) {
            return "null";
        }
        String display;
        try {
            display = key.toStack(1)
                .getDisplayName();
        } catch (RuntimeException e) {
            display = "?";
        }
        return display + "{" + key.getDamage() + "}";
    }

    private static final class Target {

        final String network;
        final ItemKey key;

        Target(String network, ItemKey key) {
            this.network = network;
            this.key = key;
        }
    }
}
