package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.processing.ManyMachinesTest.MultiHost;
import io.github.miguelsilvaporto.sccport.processing.OneAtATimeTest.FaithfulMachine;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Job Accelerator's "+2 independent steps of an order per accelerator" rule on a real
 * multi-step processing order, including exact item conservation over random sizes/speeds.
 */
class AcceleratorParallelStepsTest {

    private static final int INDEPENDENT_STEPS = 12;

    private ControllerConfig previousConfig;

    @BeforeEach
    void rememberConfig() {
        previousConfig = ControllerConfig.get()
            .copy();
        OrderShare.clear();
    }

    @AfterEach
    void restoreConfig() {
        ControllerConfig.setGlobal(previousConfig);
        OrderShare.clear();
    }

    private static final class Fixture {

        final MultiHost host = new MultiHost();
        final List<FaithfulMachine> machines = new ArrayList<FaithfulMachine>();
        final List<Item> rawItems = new ArrayList<Item>();
        final ProcessingOrderJob job;
        final Item target;
        final int initialItems;

        Fixture(int acceleratorCount) {
            host.accelerators = acceleratorCount;
            List<TaughtRecipe> recipes = new ArrayList<TaughtRecipe>();
            List<ItemStack> outputs = new ArrayList<ItemStack>();
            for (int i = 0; i < INDEPENDENT_STEPS; i++) {
                Item raw = item("accel_raw_" + i);
                rawItems.add(raw);
                Item middle = item("accel_mid_" + i);
                String machineType = "test:accel_step_" + i;
                TaughtRecipe step = new TaughtRecipe(
                    "accel_step_" + i,
                    machineType,
                    key(middle),
                    1,
                    Collections.singletonList(RecipeIngredient.of(stack(raw, 1), 1)));
                recipes.add(step);
                outputs.add(stack(middle, 1));
                host.storage.put(raw, 1);
                FaithfulMachine machine = new FaithfulMachine("accel_machine_" + i, machineType).attach(step);
                machine.cookTicks = 5;
                machines.add(machine);
                host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, i, machine));
            }
            target = item("accel_target");
            TaughtRecipe finalRecipe = new TaughtRecipe(
                "accel_final",
                "test:accel_final",
                key(target),
                INDEPENDENT_STEPS,
                ingredientsOf(outputs));
            recipes.add(finalRecipe);
            FaithfulMachine finalMachine = new FaithfulMachine("accel_final_machine", "test:accel_final")
                .attach(finalRecipe);
            finalMachine.cookTicks = 5;
            machines.add(finalMachine);
            host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, INDEPENDENT_STEPS + 1, finalMachine));

            Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
            for (Item raw : rawItems) {
                stock.put(key(raw), 1L);
            }
            CraftPlan plan = CraftPlanner.plan(
                stack(target, 1),
                INDEPENDENT_STEPS,
                stock,
                new MachineRecipeSource(RecipeSource.empty(), recipes),
                FluidStore.empty(),
                FluidOption.AUTO);
            assertTrue(plan.isPossible(), "plan impossible: " + plan.getMissingItems() + " " + plan.getProblem());
            assertEquals(
                INDEPENDENT_STEPS + 1,
                plan.getSteps()
                    .size(),
                "expected 12 independent intermediate steps and the final step: " + plan.getSteps());
            this.job = ProcessingOrderJob.create(77L, 10, 64, 0, "player", plan);
            assertNotNull(job);
            assertTrue(job.begin(host));
            this.initialItems = INDEPENDENT_STEPS;
        }

        private static List<RecipeIngredient> ingredientsOf(List<ItemStack> stacks) {
            List<RecipeIngredient> list = new ArrayList<RecipeIngredient>();
            for (ItemStack stack : stacks) {
                list.add(RecipeIngredient.of(stack, 1));
            }
            return list;
        }

    }

    private int run(int configuredSteps, int acceleratorCount, boolean randomized) {
        ControllerConfig config = ControllerConfig.get()
            .copy();
        config.setParallelSteps(configuredSteps);
        ControllerConfig.setGlobal(config);
        Fixture fixture = new Fixture(acceleratorCount);
        int expectedLimit = configuredSteps <= 0 ? 1
            : Math.min(32, configuredSteps + 2 * Math.min(8, acceleratorCount));
        int maxDistinctActiveSteps = 0;
        assertTrue(
            fixture.job.steps()
                .size() >= INDEPENDENT_STEPS,
            "order has at least " + INDEPENDENT_STEPS + " machine steps");
        Random random = new Random(4242L + configuredSteps * 31L + acceleratorCount);
        int rounds = 0;
        while (!fixture.job.isFinished() && rounds < 3000) {
            fixture.host.ticks++;
            fixture.job.tick(fixture.host);
            Set<Integer> active = new HashSet<Integer>();
            for (ProcessingOrderJob.MachineUseView use : fixture.job.machineUses()) {
                if (use.stepIndex >= 0) {
                    active.add(Integer.valueOf(use.stepIndex));
                }
            }
            maxDistinctActiveSteps = Math.max(maxDistinctActiveSteps, active.size());
            assertTrue(
                active.size() <= expectedLimit,
                "active steps " + active
                    + " exceed limit "
                    + expectedLimit
                    + " (configured "
                    + configuredSteps
                    + ", accelerators "
                    + acceleratorCount
                    + ")");
            if (randomized && random.nextInt(4) == 0) {
                Collections.shuffle(fixture.machines, random);
            }
            for (FaithfulMachine machine : fixture.machines) {
                machine.tick();
            }
            rounds++;
            assertEquals(
                fixture.initialItems,
                ManyMachinesTest.totalItems(fixture.host, fixture.job, fixture.machines),
                "items conserved at round " + rounds
                    + " (configured "
                    + configuredSteps
                    + ", accelerators "
                    + acceleratorCount
                    + ")");
        }
        assertTrue(fixture.job.isFinished(), "order did not finish in 3000 rounds");
        assertEquals(
            ProcessingOrderJob.State.DONE,
            fixture.job.state(),
            "configured " + configuredSteps + ", accelerators " + acceleratorCount + ": " + fixture.job.message());
        assertEquals(
            fixture.initialItems,
            fixture.host.storage.count(key(fixture.target)),
            "all 12 target items delivered exactly once");
        assertEquals(
            Math.min(expectedLimit, INDEPENDENT_STEPS),
            maxDistinctActiveSteps,
            "limit " + expectedLimit
                + " must be used up to "
                + INDEPENDENT_STEPS
                + " independent steps when configured "
                + configuredSteps
                + " with "
                + acceleratorCount
                + " accelerators");
        for (FaithfulMachine machine : fixture.machines) {
            assertEquals(0, machine.totalItems(), "no item left inside a machine");
        }
        assertTrue(
            fixture.job.stock()
                .isEmpty(),
            "no item left in the order stock");
        assertTrue(
            fixture.job.pendingItems()
                .isEmpty());
        return maxDistinctActiveSteps;
    }

    @Test
    void eachAcceleratorAddsTwoIndependentStepsToTheOrderLimit() {
        assertEquals(1, run(1, 0, false), "configured 1 with no accelerator runs one step at a time");
        assertEquals(3, run(1, 1, false), "one accelerator adds 2 steps");
        assertEquals(5, run(1, 2, false), "two accelerators add 4 steps");
        assertEquals(9, run(5, 2, false));
        assertEquals(12, run(8, 2, false), "limit 12 covers all 12 independent steps");
        assertEquals(12, run(8, 8, false), "the 32 cap still covers all 12 steps");
    }

    @Test
    void zeroConfiguredRunsOneStepEvenWithAccelerators() {
        // parallelSteps(0, placed) is 1: configured 0 means no parallel branches, original behavior.
        assertEquals(1, run(0, 4, false));
    }

    @Test
    void randomizedOrdersConserveEveryItemWithAccelerators() {
        int[][] cases = { { 1, 0 }, { 1, 3 }, { 3, 1 }, { 6, 2 }, { 8, 8 }, { 0, 8 } };
        for (int[] settings : cases) {
            int max = run(settings[0], settings[1], true);
            assertTrue(max >= 1 && max <= 12, "observed " + max);
        }
    }

}
