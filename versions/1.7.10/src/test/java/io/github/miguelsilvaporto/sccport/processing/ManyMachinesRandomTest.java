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

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.processing.ManyMachinesTest.MultiHost;
import io.github.miguelsilvaporto.sccport.processing.OneAtATimeTest.FaithfulMachine;
import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.TestFluidStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** One thousand random orders: every item and fluid unit is counted on every tick. */
class ManyMachinesRandomTest {

    @BeforeEach
    void clearShareState() {
        OrderShare.clear();
    }

    @Test
    void thousandRandomOrdersConserveEveryItemAndFluidUnit() {
        Item ingot = item("rand1000_ingot");
        Item rod = item("rand1000_rod");
        Item fluidRod = item("rand1000_fluid_rod");
        Item stick = item("rand1000_stick");
        Fluid water = new Fluid("rand1000_water");
        FluidNames.nameOf(water);
        Fluid steam = new Fluid("rand1000_steam");
        FluidNames.nameOf(steam);
        FluidKey waterKey = FluidKey.of(water, null);
        FluidKey steamKey = FluidKey.of(steam, null);
        TaughtRecipe itemRecipe = new TaughtRecipe(
            "rand1000_item",
            "test:rand1000_machine",
            key(rod),
            1,
            Collections.singletonList(RecipeIngredient.of(stack(ingot, 1), 1)));
        TaughtRecipe fluidRecipe = new TaughtRecipe(
            "rand1000_fluid",
            "test:rand1000_machine",
            key(fluidRod),
            1,
            Collections.singletonList(RecipeIngredient.of(stack(ingot, 1), 1)),
            Collections.singletonList(new RecipeFluid(waterKey, 100)),
            null,
            Collections.singletonList(new RecipeFluid(steamKey, 100)),
            false);
        RecipeSource table = new RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey output) {
                if (key(stick).equals(output)) {
                    return Collections.singletonList(CraftRecipe.of(stack(stick, 1), Ingredient.of(stack(rod, 1))));
                }
                return Collections.emptyList();
            }
        };
        Random random = new Random(0x1000C0DEL);
        for (int order = 0; order < 1000; order++) {
            int kind = random.nextInt(3);
            int amount = 1 + random.nextInt(4);
            int extraIngots = random.nextInt(3);
            int extraWater = random.nextInt(3) * 100;
            Item targetItem = kind == 0 ? rod : kind == 1 ? fluidRod : stick;
            TaughtRecipe recipe = kind == 1 ? fluidRecipe : itemRecipe;
            MachineRecipeSource source = new MachineRecipeSource(
                kind == 2 ? table : RecipeSource.empty(),
                Collections.singletonList(recipe));
            Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
            stock.put(key(ingot), Long.valueOf((long) amount + extraIngots));
            TestFluidStore planningFluids = new TestFluidStore();
            if (kind == 1) {
                planningFluids.put(waterKey, (long) amount * 100L + extraWater);
            }
            CraftPlan plan = CraftPlanner.plan(
                stack(targetItem, 1),
                amount,
                stock,
                source,
                kind == 1 ? planningFluids : FluidStore.empty(),
                FluidOption.AUTO);
            assertTrue(plan.isPossible(), "order " + order + " missing=" + plan.getMissingItems());
            MultiHost host = new MultiHost();
            host.storage.put(ingot, amount + extraIngots);
            if (kind == 1) {
                host.fluids.put(waterKey, (long) amount * 100L + extraWater);
            }
            List<FaithfulMachine> machines = new ArrayList<FaithfulMachine>();
            int count = 1 + random.nextInt(3);
            for (int i = 0; i < count; i++) {
                FaithfulMachine machine = new FaithfulMachine("rand1000_m" + order + "_" + i, "test:rand1000_machine");
                machine.cookTicks = 1 + random.nextInt(4);
                machine.attach(recipe);
                machines.add(machine);
                host.slots.add(new ProcessingOrderHost.MachineSlot(1, 2, i, machine));
            }
            ProcessingOrderJob job = ProcessingOrderJob.create(2000L + order, 10, 64, 0, "player" + (order % 5), plan);
            assertNotNull(job);
            assertTrue(job.begin(host), "order " + order + " begin");
            long itemsBefore = allItems(host, job, machines);
            long fluidsBefore = allFluids(host, job, machines);
            boolean cancelAt = random.nextInt(25) == 0;
            int cancelTick = cancelAt ? random.nextInt(10) : -1;
            int rounds = 0;
            boolean didCancel = false;
            while (!job.isFinished() && rounds++ < 120) {
                if (rounds == cancelTick && !didCancel) {
                    didCancel = job.cancel(host);
                }
                if (random.nextInt(30) == 0 && job.state() == ProcessingOrderJob.State.RUNNING) {
                    ProcessingOrderJob loaded = ProcessingOrderJob.readFromNBT(job.writeToNBT());
                    assertNotNull(loaded);
                    job = loaded;
                    assertEquals(itemsBefore, allItems(host, job, machines), "items after load");
                    assertEquals(fluidsBefore, allFluids(host, job, machines), "fluids after load");
                }
                host.ticks++;
                job.tick(host);
                for (FaithfulMachine machine : machines) {
                    machine.tick();
                    assertTrue(machine.maxRunsInside <= 1, "one run inside a machine at a time");
                }
                assertEquals(
                    itemsBefore,
                    allItems(host, job, machines),
                    "order " + order
                        + " items conserved in round "
                        + rounds
                        + " state "
                        + job.state()
                        + " "
                        + job.message());
                assertEquals(
                    fluidsBefore,
                    allFluids(host, job, machines),
                    "order " + order + " fluids conserved in round " + rounds);
            }
            assertTrue(job.isFinished(), "order " + order + " did not finish: " + job.state() + " " + job.message());
            assertTrue(
                job.state() == ProcessingOrderJob.State.DONE || job.state() == ProcessingOrderJob.State.CANCELLED,
                "order " + order + " state " + job.state() + " " + job.message());
            assertEquals(0L, job.pendingReturnCount(), "order " + order + " no pending items");
            assertTrue(
                job.pendingFluids()
                    .isEmpty(),
                "order " + order + " no pending fluids");
            assertEquals(itemsBefore, allItems(host, job, machines), "order " + order + " final items");
            assertEquals(fluidsBefore, allFluids(host, job, machines), "order " + order + " final fluids");
            if (job.state() == ProcessingOrderJob.State.DONE) {
                assertTrue(
                    host.storage.count(key(targetItem)) >= amount,
                    "order " + order
                        + " delivered "
                        + amount
                        + " of target, have "
                        + host.storage.count(key(targetItem)));
                for (FaithfulMachine machine : machines) {
                    assertTrue(machine.totalItems() == 0, "finished order leaves machines empty");
                    assertTrue(machine.totalFluids() == 0, "finished order leaves fluid tanks empty");
                }
            }
        }
    }

    private static long allItems(MultiHost host, ProcessingOrderJob job, List<FaithfulMachine> machines) {
        long total = 0L;
        for (Long value : host.storage.list()
            .values()) {
            total += value == null ? 0L : value.longValue();
        }
        for (Long value : job.stock()
            .list()
            .values()) {
            total += value == null ? 0L : value.longValue();
        }
        for (Long value : job.pendingItems()
            .values()) {
            total += value == null ? 0L : value.longValue();
        }
        for (FaithfulMachine machine : machines) {
            total += machine.totalItems();
        }
        return total;
    }

    private static long allFluids(MultiHost host, ProcessingOrderJob job, List<FaithfulMachine> machines) {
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
}
