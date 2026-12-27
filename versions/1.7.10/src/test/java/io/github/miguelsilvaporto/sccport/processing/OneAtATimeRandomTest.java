package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.tool;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import net.minecraft.item.Item;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.processing.OneAtATimeTest.FaithfulMachine;
import io.github.miguelsilvaporto.sccport.processing.ProcessingSettings.LockMode;
import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.TestFluidStore;
import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.TestStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;

/**
 * Deterministic random runs over a faithful fake machine. Every recipe changes one item into
 * one item and the same mB of one fluid into another, so the total number of items and the
 * total mB of fluid must be identical before and after every tick. The fake records the
 * largest number of runs that were ever inside the machine at once.
 */
class OneAtATimeRandomTest {

    private static Fluid newFluid(String name) {
        Fluid fluid = new Fluid(name);
        FluidNames.nameOf(fluid);
        return fluid;
    }

    private static TaughtRecipe itemRecipe(String id, Item out, Item in) {
        return new TaughtRecipe(
            id,
            "test:random",
            key(out),
            1,
            Collections.singletonList(RecipeIngredient.of(stack(in, 1), 1)));
    }

    private static TaughtRecipe fluidRecipe(String id, Item out, Item in, Fluid water, Fluid steam) {
        return new TaughtRecipe(
            id,
            "test:random",
            key(out),
            1,
            Collections.singletonList(RecipeIngredient.of(stack(in, 1), 1)),
            Collections.singletonList(new RecipeFluid(FluidKey.of(water, null), 100)),
            null,
            Collections.singletonList(new RecipeFluid(FluidKey.of(steam, null), 100)),
            false);
    }

    private static TaughtRecipe toolRecipe(String id, Item out, Item in, Item toolItem, Item special) {
        return new TaughtRecipe(
            id,
            "test:random",
            key(out),
            1,
            Arrays.asList(RecipeIngredient.of(stack(in, 1), 1), RecipeIngredient.tool(key(toolItem))),
            null,
            null,
            Collections.<RecipeFluid>emptyList(),
            false,
            null,
            key(special),
            -1,
            -1);
    }

    private static long pendingItems(ProcessingEngine engine) {
        long total = 0L;
        for (Long value : engine.pendingItems()
            .values()) {
            total += value == null ? 0L : value.longValue();
        }
        return total;
    }

    private static long pendingFluids(ProcessingEngine engine) {
        long total = 0L;
        for (Long value : engine.pendingFluidItems()
            .values()) {
            total += value == null ? 0L : value.longValue();
        }
        return total;
    }

    private static long totalItems(ItemStore store, FaithfulMachine machine, ProcessingEngine... engines) {
        long total = store.list()
            .values()
            .stream()
            .filter(v -> v != null)
            .mapToLong(Long::longValue)
            .sum();
        total += machine.totalItems();
        for (ProcessingEngine engine : engines) {
            total += pendingItems(engine);
        }
        return total;
    }

    private static long totalFluids(TestFluidStore store, FaithfulMachine machine, ProcessingEngine... engines) {
        long total = store.total() + machine.totalFluids();
        for (ProcessingEngine engine : engines) {
            total += pendingFluids(engine);
        }
        return total;
    }

    private static void offerAndTick(ProcessingEngine engine, FaithfulMachine machine, boolean powered) {
        engine.tickOffers(Collections.singletonList(new ProcessingEngine.Offer(machine, engine.settings(), powered)));
        machine.tick();
    }

    private static void assertNoForeignInStore(TestStore store, TestFluidStore fluids, ProcessingEngine engine,
        ItemKey junkKey, FluidKey junkFluid) {
        assertEquals(0L, store.count(junkKey), "foreign item must never enter the network storage");
        assertEquals(
            0L,
            engine.pendingItems()
                .getOrDefault(junkKey, 0L)
                .longValue(),
            "foreign item must never be pending as ours");
        assertEquals(0L, fluids.getAmount(junkFluid), "foreign fluid must never enter fluid storage");
        assertEquals(
            0L,
            engine.pendingFluidItems()
                .getOrDefault(junkFluid, 0L)
                .longValue(),
            "foreign fluid must never be pending as ours");
    }

    private static final class ForeignBag {

        int itemsInInput;
        int itemsInOutput;
        int fluidInInput;
    }

    @Test
    void randomFaithfulRunConservesItemsAndFluidsAndRecordsLargestRunsInside() {
        Random random = new Random(0xC0FFEE1234L);
        for (int seed = 0; seed < 6; seed++) {
            Item a1 = item("rand_a1_" + seed);
            Item b1 = item("rand_b1_" + seed);
            Item a2 = item("rand_a2_" + seed);
            Item b2 = item("rand_b2_" + seed);
            Item a3 = item("rand_a3_" + seed);
            Item b3 = item("rand_b3_" + seed);
            Item a4 = item("rand_a4_" + seed);
            Item b4 = item("rand_b4_" + seed);
            Item screw = tool("rand_screw_" + seed);
            Item lens = item("rand_lens_" + seed);
            Item junk = item("rand_junk_" + seed);
            Fluid water = newFluid("scc_rand_water_" + seed);
            Fluid steam = newFluid("scc_rand_steam_" + seed);
            Fluid junkFluid = newFluid("scc_rand_junk_" + seed);
            FluidKey waterKey = FluidKey.of(water, null);
            FluidKey steamKey = FluidKey.of(steam, null);
            FluidKey junkFluidKey = FluidKey.of(junkFluid, null);
            ItemKey junkKey = key(junk);

            TaughtRecipe r1 = itemRecipe("r1_" + seed, b1, a1);
            TaughtRecipe r2 = itemRecipe("r2_" + seed, b2, a2);
            TaughtRecipe r3 = fluidRecipe("r3_" + seed, b3, a3, water, steam);
            TaughtRecipe r4 = toolRecipe("r4_" + seed, b4, a4, screw, lens);
            List<TaughtRecipe> recipes = Arrays.asList(r1, r2, r3, r4);

            TestStore store = new TestStore();
            store.put(a1, 80);
            store.put(a2, 80);
            store.put(a3, 80);
            store.put(a4, 80);
            store.put(screw, 1);
            store.put(lens, 1);
            TestFluidStore fluids = new TestFluidStore();
            fluids.put(waterKey, 8000);

            FaithfulMachine machine = new FaithfulMachine("m", "test:random");
            for (TaughtRecipe recipe : recipes) {
                machine.attach(recipe);
            }
            machine.cookTicks = 1 + random.nextInt(4);
            machine.inputCapacity = 1 + random.nextInt(4);
            machine.outputCapacity = 1 + random.nextInt(3);
            machine.fluidCapacity = 200 + random.nextInt(300);
            machine.outputFluidCapacity = 100 + random.nextInt(300);

            ProcessingEngine engine = new ProcessingEngine(store);
            engine.setFluidStore(fluids);
            engine.applySettings(new ProcessingSettings());

            long expectedItems = totalItems(store, machine, engine);
            long expectedFluids = totalFluids(fluids, machine, engine);
            assertNotNull(engine);
            assertEquals(expectedItems, totalItems(store, machine, engine));
            assertEquals(expectedFluids, totalFluids(fluids, machine, engine));

            ForeignBag foreign = new ForeignBag();
            int foreignTimer = 0;
            String stop = "";
            int stopTimer = 0;
            int unloadTimer = 0;
            LockMode mode = LockMode.values()[random.nextInt(LockMode.values().length)];
            int batch = 1 + random.nextInt(5);
            engine.settings()
                .setLockMode(mode);
            engine.settings()
                .setBatchMultiplier(batch);
            TaughtRecipe current = recipes.get(random.nextInt(recipes.size()));
            int amount = 1 + random.nextInt(6);
            assertTrue(engine.start(current, amount));
            int maxAllowed = (mode == LockMode.RESULT || mode == LockMode.EMPTY) ? batch : batch + 1;
            boolean powered = false;

            for (int step = 0; step < 180; step++) {
                if (stopTimer > 0) {
                    stopTimer--;
                    if (stopTimer == 0) {
                        stop = "";
                        machine.stopReason = "";
                    }
                } else if (random.nextInt(35) == 0) {
                    String[] stops = { "No power", "Wrong voltage", "Output full", "Maintenance incomplete" };
                    stop = stops[random.nextInt(stops.length)];
                    machine.stopReason = stop;
                    stopTimer = 1 + random.nextInt(4);
                }
                if (unloadTimer > 0) {
                    unloadTimer--;
                    engine.tickOffers(Collections.<ProcessingEngine.Offer>emptyList());
                    assertEquals(expectedItems, totalItems(store, machine, engine), "unloaded item conservation");
                    assertEquals(expectedFluids, totalFluids(fluids, machine, engine), "unloaded fluid conservation");
                    assertNoForeignInStore(store, fluids, engine, junkKey, junkFluidKey);
                    continue;
                }
                if (random.nextInt(40) == 0) {
                    unloadTimer = 1 + random.nextInt(2);
                    continue;
                }
                if (random.nextInt(45) == 0 && foreignTimer == 0
                    && foreign.itemsInInput == 0
                    && foreign.itemsInOutput == 0
                    && foreign.fluidInInput == 0) {
                    int kind = random.nextInt(3);
                    int count = 1 + random.nextInt(2);
                    if (kind == 0) {
                        machine.putInput(stack(junk, count));
                        foreign.itemsInInput = count;
                        expectedItems += count;
                    } else if (kind == 1) {
                        machine.putOutput(stack(junk, count));
                        foreign.itemsInOutput = count;
                        expectedItems += count;
                    } else {
                        int amountFluid = 10 * (1 + random.nextInt(3));
                        machine.putFluid(junkFluidKey, amountFluid);
                        foreign.fluidInInput = amountFluid;
                        expectedFluids += amountFluid;
                    }
                    foreignTimer = 2 + random.nextInt(6);
                } else if (foreignTimer > 0) {
                    foreignTimer--;
                    if (foreignTimer == 0) {
                        if (foreign.itemsInInput > 0) {
                            int removed = machine.takeIngredient(junkKey, foreign.itemsInInput);
                            assertEquals(foreign.itemsInInput, removed, "foreign item stays intact in input");
                            expectedItems -= removed;
                            foreign.itemsInInput = 0;
                        }
                        if (foreign.itemsInOutput > 0) {
                            int removed = machine.takeOutput(junkKey, foreign.itemsInOutput);
                            assertEquals(foreign.itemsInOutput, removed, "foreign item stays intact in output");
                            expectedItems -= removed;
                            foreign.itemsInOutput = 0;
                        }
                        if (foreign.fluidInInput > 0) {
                            int removed = machine.takeFluid(junkFluidKey, foreign.fluidInInput);
                            assertEquals(foreign.fluidInInput, removed, "foreign fluid stays intact");
                            expectedFluids -= removed;
                            foreign.fluidInInput = 0;
                        }
                    }
                }
                if (random.nextInt(70) == 0 && mode == LockMode.REDSTONE) {
                    powered = !powered;
                }
                if (random.nextInt(80) == 0) {
                    // Save/load the engine mid-task (server restart); same machine block stays.
                    NBTTagCompound saved = engine.writeToNBT();
                    ProcessingEngine reloaded = new ProcessingEngine(store);
                    reloaded.setFluidStore(fluids);
                    reloaded.applySettings(engine.settings());
                    reloaded.readFromNBT(saved);
                    engine = reloaded;
                }
                if (random.nextInt(120) == 0 && engine.isActive()) {
                    engine.cancel();
                }
                if (!engine.isActive()) {
                    // Previous task ended; check its bound, then start a fresh one.
                    assertTrue(
                        machine.maxRunsInside <= maxAllowed,
                        "seed " + seed + " mode " + mode + " batch " + batch + " max runs " + machine.maxRunsInside);
                    engine.reset();
                    mode = LockMode.values()[random.nextInt(LockMode.values().length)];
                    batch = 1 + random.nextInt(5);
                    engine.settings()
                        .setLockMode(mode);
                    engine.settings()
                        .setBatchMultiplier(batch);
                    maxAllowed = (mode == LockMode.RESULT || mode == LockMode.EMPTY) ? batch : batch + 1;
                    machine.maxRunsInside = 0;
                    current = recipes.get(random.nextInt(recipes.size()));
                    amount = 1 + random.nextInt(6);
                    powered = random.nextInt(5) == 0;
                    engine.start(current, amount);
                }
                if (engine.isActive()) {
                    engine.tickOffers(
                        Collections.singletonList(new ProcessingEngine.Offer(machine, engine.settings(), powered)));
                    machine.tick();
                    if (machine.maxRunsInside > maxAllowed) {
                        // The active task may still be in its early setup; the final check below.
                    }
                }
                assertEquals(
                    expectedItems,
                    totalItems(store, machine, engine),
                    "items conserved at seed " + seed
                        + " step "
                        + step
                        + " status "
                        + engine.status()
                        + " "
                        + engine.message());
                assertEquals(
                    expectedFluids,
                    totalFluids(fluids, machine, engine),
                    "fluids conserved at seed " + seed + " step " + step);
                assertNoForeignInStore(store, fluids, engine, junkKey, junkFluidKey);
                if (foreign.itemsInInput + foreign.itemsInOutput + foreign.fluidInInput > 0) {
                    int inMachine = machine.inputs.getOrDefault(junkKey, 0) + machine.outputs.getOrDefault(junkKey, 0)
                        + machine.fluids.getOrDefault(junkFluidKey, 0);
                    assertEquals(
                        foreign.itemsInInput + foreign.itemsInOutput + foreign.fluidInInput,
                        inMachine,
                        "foreign items/fluid are never mixed into a run");
                }
            }

            // Finish the current task (clear stalls and foreign objects) and check the bound.
            stop = "";
            machine.stopReason = "";
            foreignTimer = 0;
            if (foreign.itemsInInput > 0) {
                expectedItems -= machine.takeIngredient(junkKey, foreign.itemsInInput);
                foreign.itemsInInput = 0;
            }
            if (foreign.itemsInOutput > 0) {
                expectedItems -= machine.takeOutput(junkKey, foreign.itemsInOutput);
                foreign.itemsInOutput = 0;
            }
            if (foreign.fluidInInput > 0) {
                expectedFluids -= machine.takeFluid(junkFluidKey, foreign.fluidInInput);
                foreign.fluidInInput = 0;
            }
            boolean wasActive = engine.isActive();
            if (wasActive) {
                engine.cancel();
            }
            for (int i = 0; i < 100 && engine.isActive(); i++) {
                machine.stopReason = "";
                engine.tickOffers(
                    Collections.singletonList(new ProcessingEngine.Offer(machine, engine.settings(), false)));
                machine.tick();
            }
            if (wasActive) {
                assertEquals(ProcessingEngine.Status.CANCELLED, engine.status(), "cancel ends the random task");
            } else {
                assertTrue(
                    engine.status() == ProcessingEngine.Status.DONE
                        || engine.status() == ProcessingEngine.Status.CANCELLED,
                    "random task ended as " + engine.status());
            }
            assertEquals(0L, pendingItems(engine), "nothing left pending after cancel");
            assertEquals(0L, pendingFluids(engine), "nothing left pending after cancel");
            assertTrue(machine.maxRunsInside <= maxAllowed, "seed " + seed + " max runs " + machine.maxRunsInside);
            assertEquals(expectedItems, totalItems(store, machine, engine), "seed " + seed + " final items");
            assertEquals(expectedFluids, totalFluids(fluids, machine, engine), "seed " + seed + " final fluids");
            assertNoForeignInStore(store, fluids, engine, junkKey, junkFluidKey);
        }
    }

    @Test
    void randomTwoCalculatorsOnOneMachineStaySeparateAndConserveEverything() {
        Random random = new Random(0x5EED2222L);
        for (int seed = 0; seed < 4; seed++) {
            Item a = item("two_a_" + seed);
            Item b = item("two_b_" + seed);
            Item c = item("two_c_" + seed);
            Item d = item("two_d_" + seed);
            TaughtRecipe first = itemRecipe("first_" + seed, b, a);
            TaughtRecipe second = itemRecipe("second_" + seed, d, c);
            TestStore storeA = new TestStore().put(a, 20);
            TestStore storeB = new TestStore().put(c, 20);
            TestFluidStore emptyA = new TestFluidStore();
            TestFluidStore emptyB = new TestFluidStore();
            FaithfulMachine machine = new FaithfulMachine("m", "test:random").attach(first)
                .attach(second);
            machine.cookTicks = 1 + random.nextInt(3);
            ProcessingEngine engineA = new ProcessingEngine(storeA);
            ProcessingEngine engineB = new ProcessingEngine(storeB);
            engineA.setFluidStore(emptyA);
            engineB.setFluidStore(emptyB);
            int wantA = 3 + random.nextInt(3);
            int wantB = 3 + random.nextInt(3);
            assertTrue(engineA.start(first, wantA));
            assertTrue(engineB.start(second, wantB));
            long expectedItems = totalItems(storeA, machine, engineA) + storeB.total();
            long expectedFluids = totalFluids(emptyA, machine, engineA) + emptyB.total();
            for (int step = 0; step < 220 && (!engineA.isFinished() || !engineB.isFinished()); step++) {
                if (random.nextInt(20) == 0) {
                    machine.stopReason = random.nextBoolean() ? "No power" : "Maintenance incomplete";
                } else if (random.nextInt(6) == 0) {
                    machine.stopReason = "";
                }
                if (random.nextInt(50) == 0) {
                    NBTTagCompound saved = engineA.writeToNBT();
                    ProcessingEngine reloaded = new ProcessingEngine(storeA);
                    reloaded.setFluidStore(emptyA);
                    reloaded.readFromNBT(saved);
                    engineA = reloaded;
                }
                engineA.tickOffers(
                    Collections.singletonList(new ProcessingEngine.Offer(machine, engineA.settings(), false)));
                engineB.tickOffers(
                    Collections.singletonList(new ProcessingEngine.Offer(machine, engineB.settings(), false)));
                machine.tick();
                assertEquals(
                    expectedItems,
                    totalItems(storeA, machine, engineA) + storeB.total() + pendingItems(engineB),
                    "combined items conserved");
                assertEquals(
                    expectedFluids,
                    totalFluids(emptyA, machine, engineA) + emptyB.total() + pendingFluids(engineB),
                    "combined fluids conserved");
                assertTrue(machine.maxRunsInside <= 1, "two calculators share one machine without mixing");
            }
            machine.stopReason = "";
            for (int i = 0; i < 120 && (!engineA.isFinished() || !engineB.isFinished()); i++) {
                engineA.tickOffers(
                    Collections.singletonList(new ProcessingEngine.Offer(machine, engineA.settings(), false)));
                engineB.tickOffers(
                    Collections.singletonList(new ProcessingEngine.Offer(machine, engineB.settings(), false)));
                machine.tick();
            }
            assertEquals(ProcessingEngine.Status.DONE, engineA.status(), engineA.message());
            assertEquals(ProcessingEngine.Status.DONE, engineB.status(), engineB.message());
            assertEquals(20L - wantA, storeA.count(key(a)));
            assertEquals(20L - wantB, storeB.count(key(c)));
            assertEquals(wantA, storeA.count(key(b)));
            assertEquals(wantB, storeB.count(key(d)));
            assertEquals(0L, storeA.count(key(d)), "calculator A never gets B's output");
            assertEquals(0L, storeB.count(key(b)), "calculator B never gets A's output");
            assertEquals(0L, storeA.count(key(c)));
            assertEquals(0L, storeB.count(key(a)));
            assertEquals(0L, pendingItems(engineA) + pendingItems(engineB));
        }
    }
}
