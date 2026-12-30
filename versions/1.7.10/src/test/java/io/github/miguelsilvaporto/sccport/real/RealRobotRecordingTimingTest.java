package io.github.miguelsilvaporto.sccport.real;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.PlanEnvironment;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.processing.MachineRecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** First-plan and warm-plan time of the nine recorded circuit targets on an idle machine. */
class RealRobotRecordingTimingTest {

    private static final long PLAN_DEADLINE_NANOS = 30_000_000_000L;
    private static final double FIRST_LIMIT_MS = 2000.0D;
    private static final double WARM_LIMIT_MS = 200.0D;
    private static final double IDLE_LOAD = 0.5D;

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
    void plansAllNineRecordedCircuitsColdUnderTwoSecondsAndWarmUnderTwoHundredMilliseconds() {
        assumeTrue(RealRecipes.configuredFolder() != null, "scc.real.recipes not set");
        RealRecipes real = RealRecipes.loadConfigured();
        assumeTrue(real.completeRecording(), "scc.real.recipes is not a complete scc-gravacao recording");
        List<RealRecipes.RecordedPlan> plans = real.recordedPlans();
        assertEquals(9, plans.size(), "robot plans");

        Map<String, RecipeSource> sources = new HashMap<String, RecipeSource>();
        Map<String, PlanEnvironment> environments = new HashMap<String, PlanEnvironment>();
        Map<String, List<String>> machinesByAge = new HashMap<String, List<String>>();
        for (RealRecipes.RecordedPlan recorded : plans) {
            String age = recorded.environmentAge;
            if (!sources.containsKey(age)) {
                List<String> machines = real.machineTypesForAge(age);
                machinesByAge.put(age, machines);
                RecipeSource source = real.sourceForMachines(machines);
                if (source instanceof MachineRecipeSource) {
                    ((MachineRecipeSource) source).recipeGraph();
                }
                sources.put(age, source);
                environments.put(age, real.environmentForAge(age));
            }
        }

        RealRecipes.RecordedPlan firstRecorded = plans.get(0);
        Timed first = plan(
            real,
            sources.get(firstRecorded.environmentAge),
            environments.get(firstRecorded.environmentAge),
            machinesByAge.get(firstRecorded.environmentAge),
            firstRecorded);
        assertTrue(first.plan.isPossible(), firstRecorded.label + " cold " + first.milliseconds + " ms");
        String firstCheck = PlanChecker.check(
            first.plan,
            1L,
            new LinkedHashMap<ItemKey, Long>(real.recordedStock()),
            new WaterStore(),
            environments.get(firstRecorded.environmentAge));
        assertNull(firstCheck, firstRecorded.label + ": " + firstCheck);
        double firstMs = first.milliseconds;
        assertTrue(
            first.cpuMilliseconds < FIRST_LIMIT_MS,
            String.format(
                Locale.ROOT,
                "first recorded circuit used %.1f ms of CPU, more than 2000 ms (wall %.1f ms)",
                first.cpuMilliseconds,
                first.milliseconds));
        double load = systemCpuLoad();
        if (load >= 0.0D && load < IDLE_LOAD) {
            assertTrue(
                first.milliseconds < FIRST_LIMIT_MS,
                String.format(
                    Locale.ROOT,
                    "first recorded circuit took %.1f ms on an idle machine, more than 2000 ms",
                    first.milliseconds));
        }

        double worstWarm = 0.0D;
        double worstCpu = 0.0D;
        String worstLabel = null;
        StringBuilder slow = new StringBuilder();
        for (RealRecipes.RecordedPlan recorded : plans) {
            double[] wallRuns = new double[3];
            double[] cpuRuns = new double[3];
            for (int run = 0; run < 3; run++) {
                Timed warm = plan(
                    real,
                    sources.get(recorded.environmentAge),
                    environments.get(recorded.environmentAge),
                    machinesByAge.get(recorded.environmentAge),
                    recorded);
                assertTrue(warm.plan.isPossible(), recorded.label + " warm " + warm.milliseconds + " ms");
                if (run == 0) {
                    String check = PlanChecker.check(
                        warm.plan,
                        1L,
                        new LinkedHashMap<ItemKey, Long>(real.recordedStock()),
                        new WaterStore(),
                        environments.get(recorded.environmentAge));
                    assertNull(check, recorded.label + ": " + check);
                }
                wallRuns[run] = warm.milliseconds;
                cpuRuns[run] = warm.cpuMilliseconds;
            }
            Arrays.sort(wallRuns);
            Arrays.sort(cpuRuns);
            double warmWall = wallRuns[1];
            double warmCpu = cpuRuns[1];
            if (warmWall > worstWarm) {
                worstWarm = warmWall;
            }
            if (warmCpu > worstCpu) {
                worstCpu = warmCpu;
                worstLabel = recorded.label;
            }
            double warmLimit = load >= 0.0D && load < IDLE_LOAD ? WARM_LIMIT_MS : Double.POSITIVE_INFINITY;
            if (warmCpu >= WARM_LIMIT_MS || warmWall >= warmLimit) {
                slow.append(
                    String.format(
                        Locale.ROOT,
                        "%s medianCpu=%.1f ms medianWall=%.1f ms; ",
                        recorded.label,
                        warmCpu,
                        warmWall));
            }
        }
        assertTrue(
            slow.length() == 0,
            String.format(
                Locale.ROOT,
                "warm circuits took 200 ms or more: %s (first=%.1f ms worstWall=%.1f ms "
                    + "worstCpu=%.1f ms %s load=%.2f)",
                slow,
                firstMs,
                worstWarm,
                worstCpu,
                worstLabel,
                load));
        System.out.println(
            String.format(
                Locale.ROOT,
                "TIMING firstWallMs=%.2f firstCpuMs=%.2f warmMedianWorstWallMs=%.2f "
                    + "warmMedianWorstCpuMs=%.2f warmCpuLabel=%s systemLoad=%.2f",
                firstMs,
                first.cpuMilliseconds,
                worstWarm,
                worstCpu,
                worstLabel,
                load));
    }

    private static Timed plan(RealRecipes real, RecipeSource source, PlanEnvironment environment, List<String> machines,
        RealRecipes.RecordedPlan recorded) {
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>(real.recordedStock());
        long started = System.nanoTime();
        long cpuStarted = java.lang.management.ManagementFactory.getThreadMXBean()
            .getCurrentThreadCpuTime();
        final long deadline = started + PLAN_DEADLINE_NANOS;
        CraftPlan plan = CraftPlanner.plan(
            real.stack(recorded.targetNumber),
            recorded.amount,
            stock,
            source,
            new WaterStore(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            new LinkedHashMap<ItemKey, Long>(real.recordedStock()),
            Collections.<ItemKey>emptySet(),
            new LinkedHashSet<String>(machines),
            RecipeChoices.NONE,
            environment,
            () -> System.nanoTime() > deadline);
        return new Timed(
            plan,
            (System.nanoTime() - started) / 1_000_000.0D,
            (java.lang.management.ManagementFactory.getThreadMXBean()
                .getCurrentThreadCpuTime() - cpuStarted) / 1_000_000.0D);
    }

    private static double systemCpuLoad() {
        try {
            java.lang.management.OperatingSystemMXBean bean = java.lang.management.ManagementFactory
                .getOperatingSystemMXBean();
            Class<?> type = Class.forName("com.sun.management.OperatingSystemMXBean");
            if (type.isInstance(bean)) {
                String[] names = new String[] { "getCpuLoad", "getSystemCpuLoad" };
                for (String name : names) {
                    try {
                        java.lang.reflect.Method method = type.getMethod(name);
                        Object value = method.invoke(bean);
                        if (value instanceof Number) {
                            double load = ((Number) value).doubleValue();
                            if (load >= 0.0D && load <= 1.0D) {
                                return load;
                            }
                        }
                    } catch (NoSuchMethodException ignored) {
                        // Next method name.
                    }
                }
            }
        } catch (ReflectiveOperationException | LinkageError ignored) {
            // The load is only an extra check on an idle machine.
        }
        return -1.0D;
    }

    private static final class Timed {

        final CraftPlan plan;
        final double milliseconds;
        final double cpuMilliseconds;

        Timed(CraftPlan plan, double milliseconds, double cpuMilliseconds) {
            this.plan = plan;
            this.milliseconds = milliseconds;
            this.cpuMilliseconds = cpuMilliseconds;
        }
    }
}
