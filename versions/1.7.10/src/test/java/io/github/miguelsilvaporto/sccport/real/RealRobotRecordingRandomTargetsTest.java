package io.github.miguelsilvaporto.sccport.real;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CancellationException;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.PlanEnvironment;
import io.github.miguelsilvaporto.sccport.craft.PlanProblem;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.order.OrderPlanning;
import io.github.miguelsilvaporto.sccport.processing.MachineRecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Three hundred random targets from the complete robot recording, checked end to end. */
class RealRobotRecordingRandomTargetsTest {

    private static final long PLAN_DEADLINE_NANOS = 30_000_000_000L;
    private static final int TARGET_COUNT = 300;

    private static final class WaterStore implements FluidStore {

        @Override
        public long getAmount(FluidKey fluid) {
            return fluid != null && "water".equals(fluid.getName()) ? 1_000_000L : 0L;
        }

        @Override
        public long drain(FluidKey fluid, long amount, boolean simulate) {
            return fluid != null && "water".equals(fluid.getName()) ? Math.min(amount, 1_000_000L) : 0L;
        }

        @Override
        public long fill(FluidKey fluid, long amount, boolean simulate) {
            return 0L;
        }
    }

    @Test
    void threeHundredRandomRecordingTargetsHaveNoWrongPlansOrSlowdowns() {
        assumeTrue(RealRecipes.configuredFolder() != null, "scc.real.recipes not set");
        RealRecipes real = RealRecipes.loadConfigured();
        assumeTrue(real.completeRecording(), "scc.real.recipes is not a complete scc-gravacao recording");
        String age = "HV";
        List<String> machines = real.machineTypesForAge(age);
        RecipeSource source = real.sourceForMachines(machines);
        if (source instanceof MachineRecipeSource) {
            ((MachineRecipeSource) source).recipeGraph();
        }
        PlanEnvironment environment = real.environmentForAge(age);
        List<RealRecipes.RecordedPlan> recorded = real.recordedPlans();
        assertEquals(9, recorded.size(), "robot plans");

        // Warm the machine graph and planner caches before sampling.
        Map<ItemKey, Long> warmStock = new LinkedHashMap<ItemKey, Long>(
            OrderPlanning.planningStock(real.recordedStock(), real.key(recorded.get(0).targetNumber)));
        plan(real, source, environment, machines, real.stack(recorded.get(0).targetNumber), 1L, warmStock);

        List<ItemKey> targets = sample(real);
        double[] wall = new double[targets.size()];
        double[] cpu = new double[targets.size()];
        int possible = 0;
        int impossible = 0;
        int limits = 0;
        int wrong = 0;
        List<String> samples = new ArrayList<String>();
        for (int i = 0; i < targets.size(); i++) {
            ItemKey target = targets.get(i);
            Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>(
                OrderPlanning.planningStock(real.recordedStock(), target));
            long started = System.nanoTime();
            long cpuStarted = java.lang.management.ManagementFactory.getThreadMXBean()
                .getCurrentThreadCpuTime();
            CraftPlan plan;
            try {
                plan = plan(real, source, environment, machines, target.toStack(1), 1L, stock);
            } catch (CancellationException cancelled) {
                wall[i] = (System.nanoTime() - started) / 1_000_000.0D;
                cpu[i] = (java.lang.management.ManagementFactory.getThreadMXBean()
                    .getCurrentThreadCpuTime() - cpuStarted) / 1_000_000.0D;
                wrong++;
                samples.add(name(target) + " cancelled after " + String.format(Locale.ROOT, "%.1f ms", wall[i]));
                continue;
            }
            wall[i] = (System.nanoTime() - started) / 1_000_000.0D;
            cpu[i] = (java.lang.management.ManagementFactory.getThreadMXBean()
                .getCurrentThreadCpuTime() - cpuStarted) / 1_000_000.0D;
            if (plan.isLimitReached()) {
                limits++;
                samples.add(
                    name(target) + " limit "
                        + plan.getProblem()
                        + " "
                        + plan.getMissingItems()
                        + " "
                        + plan.getMissingFluids());
            } else if (plan.isPossible()) {
                possible++;
                String problem = PlanChecker.check(plan, 1L, stock, new WaterStore(), environment);
                if (problem != null) {
                    wrong++;
                    samples.add(name(target) + " " + problem + " | " + describe(plan));
                }
            } else {
                impossible++;
                if (plan.getProblem() != PlanProblem.NONE || !plan.hasMissing()) {
                    wrong++;
                    samples.add(
                        name(target) + " problem="
                            + plan.getProblem()
                            + " missing="
                            + plan.getMissingItems()
                            + " fluids="
                            + plan.getMissingFluids());
                }
            }
        }
        double[] sortedCpu = cpu.clone();
        Arrays.sort(sortedCpu);
        double medianCpu = sortedCpu[sortedCpu.length / 2];
        double p95Cpu = sortedCpu[Math.min(sortedCpu.length - 1, sortedCpu.length * 95 / 100)];
        double worstCpu = sortedCpu[sortedCpu.length - 1];
        int slowCount = 0;
        int unexplained = 0;
        StringBuilder slow = new StringBuilder();
        for (int i = 0; i < targets.size(); i++) {
            if (cpu[i] >= 500.0D) {
                slowCount++;
                Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>(
                    OrderPlanning.planningStock(real.recordedStock(), targets.get(i)));
                long started = System.nanoTime();
                long cpuStarted = java.lang.management.ManagementFactory.getThreadMXBean()
                    .getCurrentThreadCpuTime();
                CraftPlan plan = plan(
                    real,
                    source,
                    environment,
                    machines,
                    targets.get(i)
                        .toStack(1),
                    1L,
                    stock);
                double warmCpu = (java.lang.management.ManagementFactory.getThreadMXBean()
                    .getCurrentThreadCpuTime() - cpuStarted) / 1_000_000.0D;
                double warmWall = (System.nanoTime() - started) / 1_000_000.0D;
                if (warmCpu >= 500.0D) {
                    unexplained++;
                }
                slow.append(
                    String.format(
                        Locale.ROOT,
                        "  SLOW %s possible=%s cpu=%.1f ms wall=%.1f ms warmCpu=%.1f ms warmWall=%.1f ms%n",
                        name(targets.get(i)),
                        plan.isPossible(),
                        cpu[i],
                        wall[i],
                        warmCpu,
                        warmWall));
            }
        }
        String summary = String.format(
            Locale.ROOT,
            "RANDOM RECORDING targets=%d possible=%d impossible=%d wrong=%d limits=%d slow=%d unexplained=%d "
                + "medianCpuMs=%.2f p95CpuMs=%.2f worstCpuMs=%.2f",
            targets.size(),
            possible,
            impossible,
            wrong,
            limits,
            slowCount,
            unexplained,
            medianCpu,
            p95Cpu,
            worstCpu);
        System.out.println(summary);
        System.out.print(slow);
        for (String sample : samples) {
            System.out.println("  WRONG " + sample);
        }
        assertEquals(0, wrong, summary + " " + samples);
        assertEquals(0, limits, summary + " " + samples);
        assertTrue(unexplained == 0, summary + "\n" + slow);
    }

    private static CraftPlan plan(RealRecipes real, RecipeSource source, PlanEnvironment environment,
        List<String> machines, net.minecraft.item.ItemStack target, long amount, Map<ItemKey, Long> stock) {
        long started = System.nanoTime();
        final long deadline = started + PLAN_DEADLINE_NANOS;
        return CraftPlanner.plan(
            target,
            amount,
            new LinkedHashMap<ItemKey, Long>(stock),
            source,
            new WaterStore(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            new LinkedHashMap<ItemKey, Long>(stock),
            Collections.<ItemKey>emptySet(),
            new LinkedHashSet<String>(machines),
            RecipeChoices.NONE,
            environment,
            () -> System.nanoTime() > deadline);
    }

    private static List<ItemKey> sample(RealRecipes real) {
        Random random = new Random(97287841L);
        LinkedHashSet<ItemKey> seen = new LinkedHashSet<ItemKey>();
        List<ItemKey> targets = new ArrayList<ItemKey>(TARGET_COUNT);
        while (targets.size() < TARGET_COUNT) {
            int line = random.nextInt(real.recipeCount());
            ItemKey key = real.outputKeyAtLine(line);
            if (key != null && seen.add(key)) {
                targets.add(key);
            }
        }
        return targets;
    }

    private static String name(ItemKey key) {
        try {
            return key.toStack(1)
                .getDisplayName();
        } catch (Throwable ignored) {
            return "?";
        }
    }

    private static String describe(CraftPlan plan) {
        StringBuilder builder = new StringBuilder();
        builder.append("steps=")
            .append(
                plan.getSteps()
                    .size());
        for (int i = 0; i < plan.getSteps()
            .size() && i < 12; i++) {
            builder.append(" | ")
                .append(
                    plan.getSteps()
                        .get(i));
        }
        return builder.toString();
    }
}
