package io.github.miguelsilvaporto.sccport.real;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.PlanEnvironment;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Replays the robot's nine circuit plans from an {@code scc-gravacao} folder. */
class RealRobotRecordingTest {

    private static final long PLAN_DEADLINE_NANOS = 30_000_000_000L;

    private static final class WaterStore implements FluidStore {

        private final Map<FluidKey, Long> amounts = new LinkedHashMap<FluidKey, Long>();

        WaterStore(FluidKey water, long amount) {
            amounts.put(water, Long.valueOf(amount));
        }

        @Override
        public long getAmount(FluidKey fluid) {
            Long value = fluid == null ? null : amounts.get(fluid);
            return value == null ? 0L : value.longValue();
        }

        @Override
        public long drain(FluidKey fluid, long amount, boolean simulate) {
            if (fluid == null || amount <= 0L) {
                return 0L;
            }
            Long value = amounts.get(fluid);
            if (value == null) {
                return 0L;
            }
            long taken = Math.min(amount, value.longValue());
            if (!simulate) {
                amounts.put(fluid, Long.valueOf(value.longValue() - taken));
            }
            return taken;
        }

        @Override
        public long fill(FluidKey fluid, long amount, boolean simulate) {
            if (fluid == null || amount <= 0L) {
                return 0L;
            }
            long given = Math.min(amount, 1_000_000L - getAmount(fluid));
            if (!simulate && given > 0L) {
                amounts.put(fluid, Long.valueOf(getAmount(fluid) + given));
            }
            return given;
        }
    }

    @Test
    void plansAllNineRecordedCircuitsAndPassesPlanChecker() throws IOException {
        assumeTrue(RealRecipes.configuredFolder() != null, "scc.real.recipes not set");
        RealRecipes real = RealRecipes.loadConfigured();
        assumeTrue(real.completeRecording(), "scc.real.recipes is not a complete scc-gravacao recording");
        long bytes = 0L;
        try (Stream<Path> files = Files.walk(real.folder())) {
            for (Path file : (Iterable<Path>) files::iterator) {
                if (Files.isRegularFile(file)) {
                    bytes += Files.size(file);
                }
            }
        }
        assertTrue(bytes > 0L && bytes < 60L * 1024L * 1024L, "scc-gravacao size in bytes=" + bytes);
        for (String name : new String[] { "formato.tsv", "itens.tsv", "receitas.tsv.gz", "modelos.tsv.gz",
            "oredict.tsv", "estoque.tsv", "maquinas.tsv", "circuitos.tsv", "planos.tsv" }) {
            assertTrue(
                Files.exists(
                    real.folder()
                        .resolve(name)),
                "missing recording file " + name);
        }
        assertTrue(real.recordedModelCount() > 0, "recorded machine models");
        assertFalse(
            real.recordedMachines()
                .isEmpty(),
            "recorded machine list");
        assertFalse(
            real.recordedOreDictionary()
                .isEmpty(),
            "recorded ore dictionary");
        List<RealRecipes.RecordedPlan> plans = real.recordedPlans();
        assertEquals(9, plans.size(), "robot plans");
        Map<String, RealRecipes.RecordedPlanResult> results = new HashMap<String, RealRecipes.RecordedPlanResult>();
        for (RealRecipes.RecordedPlanResult result : real.recordedPlanResults()) {
            results.put(result.label, result);
        }
        Map<String, RecipeSource> sources = new HashMap<String, RecipeSource>();
        Map<String, PlanEnvironment> environments = new HashMap<String, PlanEnvironment>();
        StringBuilder failures = new StringBuilder();
        for (RealRecipes.RecordedPlan recorded : plans) {
            RealRecipes.RecordedPlanResult recordedResult = results.get(recorded.label);
            List<String> machines = real.machineTypesForAge(recorded.environmentAge);
            RecipeSource source = sources.get(recorded.environmentAge);
            if (source == null) {
                source = real.sourceForMachines(machines);
                sources.put(recorded.environmentAge, source);
            }
            PlanEnvironment environment = environments.get(recorded.environmentAge);
            if (environment == null) {
                environment = real.environmentForAge(recorded.environmentAge);
                environments.put(recorded.environmentAge, environment);
            }
            Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>(real.recordedStock());
            long started = System.nanoTime();
            final long deadline = started + PLAN_DEADLINE_NANOS;
            CraftPlan plan;
            try {
                plan = CraftPlanner.plan(
                    real.stack(recorded.targetNumber),
                    recorded.amount,
                    stock,
                    source,
                    new WaterStore(real.fluidKey("water"), 1_000_000L),
                    FluidOption.AUTO,
                    Collections.<ItemKey>emptyList(),
                    new LinkedHashMap<ItemKey, Long>(real.recordedStock()),
                    Collections.<ItemKey>emptySet(),
                    new LinkedHashSet<String>(machines),
                    RecipeChoices.NONE,
                    environment,
                    () -> System.nanoTime() > deadline);
            } catch (CancellationException cancelled) {
                String failure = String.format(
                    Locale.ROOT,
                    "%s cancelled after %.1f ms",
                    recorded.label,
                    (System.nanoTime() - started) / 1_000_000.0D);
                System.out.println("ROBOT FAIL " + failure);
                failures.append('\n')
                    .append(failure);
                continue;
            }
            double milliseconds = (System.nanoTime() - started) / 1_000_000.0D;
            String problem = plan.isPossible()
                ? PlanChecker.check(
                    plan,
                    1L,
                    new LinkedHashMap<ItemKey, Long>(real.recordedStock()),
                    new WaterStore(real.fluidKey("water"), 1_000_000L),
                    environment)
                : "missingItems=" + plan
                    .getMissingItems() + " missingFluids=" + plan.getMissingFluids() + " problem=" + plan.getProblem();
            if (!plan.isPossible() || problem != null) {
                String failure = String.format(
                    Locale.ROOT,
                    "%s possible=%s steps=%d ms=%.1f %s",
                    recorded.label,
                    plan.isPossible(),
                    plan.getSteps()
                        .size(),
                    milliseconds,
                    problem);
                System.out.println("ROBOT FAIL " + failure);
                failures.append('\n')
                    .append(failure);
                continue;
            }
            if (recordedResult != null && recordedResult.possible) {
                assertEquals(
                    recordedResult.stepCount,
                    plan.getSteps()
                        .size(),
                    recorded.label + " steps");
                assertEquals(
                    recordedResult.stepCount,
                    recordedResult.steps.size(),
                    recorded.label + " recorded step lines");
                for (int i = 0; i < recordedResult.steps.size(); i++) {
                    RealRecipes.RecordedStep expected = recordedResult.steps.get(i);
                    CraftStep actual = plan.getSteps()
                        .get(i);
                    assertEquals(expected.index, i, recorded.label + " step order");
                    assertEquals(expected.times, actual.getTimes(), recorded.label + " step " + i + " times");
                    assertEquals(
                        expected.recipeId,
                        actual.getRecipe()
                            .getId(),
                        recorded.label + " step " + i + " recipe");
                    assertEquals(
                        expected.machine,
                        actual.getRecipe()
                            .isMachineRecipe()
                                ? actual.getRecipe()
                                    .getMachineType()
                                : "mesa",
                        recorded.label + " step " + i + " machine");
                    assertEquals(
                        expected.outputCount,
                        actual.getRecipe()
                            .getOutputCount(),
                        recorded.label + " step " + i + " output count");
                    if (expected.outputNumber >= 0) {
                        assertEquals(
                            real.key(expected.outputNumber),
                            actual.getRecipe()
                                .getOutputKey(),
                            recorded.label + " step " + i + " output");
                    }
                }
            }
            System.out.println(
                String.format(
                    Locale.ROOT,
                    "ROBOT %s possible=%s steps=%d ms=%.1f",
                    recorded.label,
                    plan.isPossible(),
                    plan.getSteps()
                        .size(),
                    milliseconds));
        }
        assertTrue(failures.length() == 0, "failed robot plans:" + failures);
    }
}
