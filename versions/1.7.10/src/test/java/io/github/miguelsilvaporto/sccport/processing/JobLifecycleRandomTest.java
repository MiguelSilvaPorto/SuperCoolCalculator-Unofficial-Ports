package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.item.Item;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.processing.ManyMachinesTest.MultiHost;
import io.github.miguelsilvaporto.sccport.processing.OneAtATimeTest.FaithfulMachine;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Randomized processing orders paused, resumed, reloaded and cancelled in every state. */
class JobLifecycleRandomTest {

    private static long totalFluids(MultiHost host, ProcessingOrderJob job, List<FaithfulMachine> machines) {
        long total = host.fluids.total();
        for (Long value : job.pendingFluids()
            .values()) {
            total += value == null ? 0L : value.longValue();
        }
        for (FaithfulMachine machine : machines) {
            total += machine.totalFluids();
        }
        return total;
    }

    @Test
    void pauseResumeRestartAndCancelConserveEveryItemAndFluid() {
        Random random = new Random(0x5EC0DE135L);
        for (int seed = 0; seed < 20; seed++) {
            Item input = item("life_in_" + seed);
            Item output = item("life_out_" + seed);
            Fluid water = new Fluid("job_life_water_" + seed);
            Fluid steam = new Fluid("job_life_steam_" + seed);
            FluidNames.nameOf(water);
            FluidNames.nameOf(steam);
            FluidKey waterKey = FluidKey.of(water, null);
            FluidKey steamKey = FluidKey.of(steam, null);
            TaughtRecipe recipe = new TaughtRecipe(
                "life_" + seed,
                "test:life_machine",
                key(output),
                1,
                Collections.singletonList(RecipeIngredient.of(stack(input, 1), 1)),
                Collections.singletonList(new RecipeFluid(waterKey, 100)),
                null,
                Collections.singletonList(new RecipeFluid(steamKey, 100)),
                false);
            Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
            stock.put(key(input), 4L);
            MultiHost host = new MultiHost();
            host.storage.put(input, 4);
            host.fluids.put(waterKey, 400);
            RecipeSource source = new MachineRecipeSource(RecipeSource.empty(), Collections.singletonList(recipe));
            CraftPlan plan = CraftPlanner.plan(stack(output, 1), 4L, stock, source, host.fluids, FluidOption.AUTO);
            assertTrue(plan.isPossible(), "fluid plan possible");
            List<FaithfulMachine> machines = new ArrayList<FaithfulMachine>();
            FaithfulMachine machine = new FaithfulMachine("life_machine_" + seed, "test:life_machine");
            machine.cookTicks = 1 + random.nextInt(4);
            machine.attach(recipe);
            machines.add(machine);
            host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, seed, machine));

            ProcessingOrderJob job = ProcessingOrderJob.create(7000L + seed, 10, 64, 0, "player", plan);
            assertNotNull(job);
            assertTrue(job.begin(host), "job begin");
            long itemsBefore = ManyMachinesTest.totalItems(host, job, machines);
            long fluidsBefore = totalFluids(host, job, machines);
            int cancelTick = random.nextInt(4) == 0 ? random.nextInt(18) : -1;
            int pauseAt = random.nextInt(12);
            int resumeAt = pauseAt + 1 + random.nextInt(10);
            boolean paused = false;
            boolean cancelled = false;
            for (int tick = 0; tick < 60 && !job.isFinished(); tick++) {
                if (!paused && tick == pauseAt) {
                    assertTrue(job.setPaused(true));
                    paused = true;
                }
                if (paused && tick == resumeAt) {
                    assertTrue(job.setPaused(false));
                    paused = false;
                }
                if (tick == cancelTick && !cancelled && !job.isFinished()) {
                    assertTrue(job.cancel(host));
                    cancelled = true;
                }
                if (random.nextInt(25) == 0) {
                    ProcessingOrderJob loaded = ProcessingOrderJob.readFromNBT(job.writeToNBT());
                    assertNotNull(loaded);
                    job = loaded;
                }
                host.ticks++;
                job.tick(host);
                for (FaithfulMachine current : machines) {
                    current.tick();
                }
                assertEquals(
                    itemsBefore,
                    ManyMachinesTest.totalItems(host, job, machines),
                    "seed " + seed + " items conserved in tick " + tick + " state " + job.state());
                assertEquals(
                    fluidsBefore,
                    totalFluids(host, job, machines),
                    "seed " + seed + " fluids conserved in tick " + tick + " state " + job.state());
            }
            if (!job.isFinished()) {
                assertTrue(job.cancel(host));
                for (int extra = 0; extra < 60 && !job.isFinished(); extra++) {
                    host.ticks++;
                    job.tick(host);
                    for (FaithfulMachine current : machines) {
                        current.tick();
                    }
                    assertEquals(itemsBefore, ManyMachinesTest.totalItems(host, job, machines));
                    assertEquals(fluidsBefore, totalFluids(host, job, machines));
                }
            }
            assertTrue(job.isFinished(), "seed " + seed + " finished or cancelled");
            assertEquals(0L, job.pendingReturnCount(), "seed " + seed + " nothing pending");
            assertTrue(
                job.pendingFluids()
                    .isEmpty(),
                "seed " + seed + " no pending fluid");
            assertEquals(
                itemsBefore,
                ManyMachinesTest.totalItems(host, job, machines),
                "seed " + seed + " final items");
            assertEquals(fluidsBefore, totalFluids(host, job, machines), "seed " + seed + " final fluids");
        }
    }
}
