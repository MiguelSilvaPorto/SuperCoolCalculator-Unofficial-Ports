package io.github.miguelsilvaporto.sccport.real;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.RealReferenceSolver;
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
        assumeTrue(
            !RealRecipes.configuredCompleteFolder(),
            "legacy network tests require an old receitas-reais folder; scc-gravacao is covered by RealRobotRecordingTest");
    }

    /**
     * Half of the targets are things the network can make, half any item of the recording. Every
     * possible plan is carried out by {@link PlanChecker}; its material is compared with the best way
     * of the slow solver and with the least any way can take.
     */
    @Test
    void randomTargetsMatchSlowReferenceSolver() {
        RealRecipes real = RealRecipes.loadConfigured();
        int count = intSetting("scc.real.benchmark.count", "SCC_REAL_BENCH_COUNT", 600);
        long seed = longSetting("scc.real.benchmark.seed", "SCC_REAL_BENCH_SEED", 0x5CC7EA1L);
        Map<String, RealReferenceSolver> solvers = new HashMap<String, RealReferenceSolver>();
        for (String net : NETWORKS) {
            solvers.put(net, solver(real, net, null));
            // Reads the recipes of the network; later plans use the same graph, as in the game.
            real.plan(net, real.key(4041), 1, FluidStore.empty());
        }
        List<Target> targets = sample(real, solvers, new Random(seed), count);
        long[] times = new long[targets.size()];
        int possible = 0;
        int limits = 0;
        int wrong = 0;
        int undecided = 0;
        int least = 0;
        int cheaper = 0;
        List<String> samples = new ArrayList<String>();
        for (int i = 0; i < targets.size(); i++) {
            Target target = targets.get(i);
            long start = System.nanoTime();
            CraftPlan plan = real.plan(target.network, target.key, 1, FluidStore.empty());
            times[i] = System.nanoTime() - start;
            if (times[i] > 200_000_000L) {
                System.out.println("  SLOW " + times[i] / 1_000_000 + " ms " + target + " " + plan.isPossible());
            }
            if (plan.isLimitReached()) {
                limits++;
                samples.add(target + " " + plan.getProblem());
                continue;
            }
            RealRecipes.Network network = real.network(target.network);
            Map<ItemKey, Long> stock = OrderPlanning.planningStock(network.stock(), target.key);
            RealReferenceSolver solver = network.stock()
                .containsKey(target.key) ? solver(real, target.network, target.key) : solvers.get(target.network);
            RealReferenceSolver.Result reference = null;
            try {
                reference = solver.solve(target.key, 1L);
            } catch (IllegalStateException tooMany) {
                undecided++;
            }
            String problem = null;
            if (plan.isPossible()) {
                possible++;
                double cost = plan.getMaterialCost();
                double bound = solver.leastCost(target.key);
                problem = PlanChecker.check(plan, 1L, stock, FluidStore.empty(), RealRecipes.environment(network));
                if (problem == null && cost < bound * (1.0D - 1e-6D)) {
                    problem = "cheaper than any way can be: " + cost + " < " + bound;
                }
                if (cost <= bound * (1.0D + 1e-6D)) {
                    least++;
                } else if (problem == null && reference != null) {
                    if (cost > reference.materialCost * 1.001D) {
                        problem = "takes " + cost + " instead of " + reference.materialCost;
                    } else if (cost < reference.materialCost * 0.999D) {
                        cheaper++;
                    }
                }
            } else if (reference != null && reference.possible) {
                problem = "is possible with " + reference.materialCost;
            } else if (!plan.hasMissing()) {
                problem = "does not say what is missing";
            }
            if (problem != null) {
                wrong++;
                samples.add(target + " " + problem + " | " + describe(plan));
            }
        }
        long[] sorted = times.clone();
        Arrays.sort(sorted);
        double median = sorted[sorted.length / 2] / 1e6D;
        double p95 = sorted[Math.min(sorted.length - 1, sorted.length * 95 / 100)] / 1e6D;
        double worst = sorted[sorted.length - 1] / 1e6D;
        String summary = "REAL BENCH seed=" + seed
            + " targets="
            + targets.size()
            + " possible="
            + possible
            + " impossible="
            + (targets.size() - possible - limits)
            + " wrong="
            + wrong
            + " limits="
            + limits
            + " provenLeastMaterial="
            + least
            + " cheaperThanReference="
            + cheaper
            + " referenceGaveUp="
            + undecided
            + String.format(Locale.ROOT, " medianMs=%.2f p95Ms=%.2f worstMs=%.2f", median, p95, worst);
        System.out.println(summary);
        for (String sample : samples) {
            System.out.println("  MISMATCH " + sample);
        }
        assertTrue(targets.size() >= 300 || count < 300, summary);
        assertEquals(0, wrong, summary + " " + samples);
        assertTrue(limits * 100 < targets.size(), summary + " " + samples);
        if (booleanSetting("scc.real.benchmark.timing", "SCC_REAL_BENCH_TIMING", false)) {
            assertTrue(median < 20.0D, "median below 20 ms: " + summary);
            assertTrue(p95 < 200.0D, "p95 below 200 ms: " + summary);
            assertTrue(worst < 500.0D, "worst below 500 ms: " + summary);
        }
    }

    private static RealReferenceSolver solver(RealRecipes real, String net, ItemKey without) {
        RealRecipes.Network network = real.network(net);
        return new RealReferenceSolver(
            real,
            OrderPlanning.planningStock(network.stock(), without),
            RealRecipes.environment(network),
            FluidStore.empty());
    }

    private static List<Target> sample(RealRecipes real, Map<String, RealReferenceSolver> solvers, Random random,
        int count) {
        List<Target> targets = new ArrayList<Target>(count);
        Set<String> seen = new HashSet<String>();
        while (targets.size() < count) {
            String network = NETWORKS[random.nextInt(NETWORKS.length)];
            ItemKey key = real.outputKeyAtLine(random.nextInt(real.recipeCount()));
            if (key == null || targets.size() % 2 == 0 && !solvers.get(network)
                .debugReachable(key) || !seen.add(network + key)) {
                continue;
            }
            targets.add(new Target(network, key));
        }
        return targets;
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

    private static boolean booleanSetting(String property, String env, boolean fallback) {
        String value = System.getProperty(property);
        if (value == null || value.trim()
            .isEmpty()) {
            value = System.getenv(env);
        }
        if (value == null || value.trim()
            .isEmpty()) {
            return fallback;
        }
        return Boolean.parseBoolean(value.trim());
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
            .append(
                plan.getSteps()
                    .size())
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
                .append(
                    name(
                        step.getRecipe()
                            .getOutputKey()))
                .append('@')
                .append(
                    step.getRecipe()
                        .isMachineRecipe()
                            ? step.getRecipe()
                                .getMachineType()
                            : "mesa");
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

        @Override
        public String toString() {
            return network + " " + name(key);
        }
    }
}
