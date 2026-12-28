package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.Test;

import gregtech.test.FakeMultiTile;
import gregtech.test.FakeMultiTile.FakeBus;
import gregtech.test.FakeMultiTile.FakeHatch;
import gregtech.test.FakeMultiTile.FakePartTile;
import gregtech.test.TestMultiTarget;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;

/**
 * Cost of one server tick for 50 multiblocks with 16 hatches each, as the calculator and the
 * order jobs resolve and refresh them. This is a timing test: run it alone on the machine.
 */
class MultiblockPerformanceTest {

    private static final String TYPE = "gregtech:gt.recipe.chemical_reactor";
    private static final int MACHINES = 50;
    private static final int PARTS = 16;
    private static final int WARMUP = 100;
    private static final int MEASURED = 120;

    private final FakeWorldMap world = FakeWorldMap.create();
    private final List<FakeMultiTile> controllers = new ArrayList<FakeMultiTile>();
    private final List<FakePartTile> firstBusTiles = new ArrayList<FakePartTile>();
    private final List<FakePartTile> allPartTiles = new ArrayList<FakePartTile>();
    private TaughtRecipe recipe;

    private void build() {
        Item ingot = item("perf_ingot");
        Item plate = item("perf_plate");
        Fluid water = new Fluid("perf_water");
        FluidNames.nameOf(water);
        recipe = new TaughtRecipe(
            "perf",
            TYPE,
            key(plate),
            1,
            Collections.singletonList(new RecipeIngredient(key(ingot), 1, false)),
            Collections.singletonList(new RecipeFluid(FluidKey.of(water, null), 50)),
            null,
            null,
            false);
        for (int machine = 0; machine < MACHINES; machine++) {
            FakeMultiTile controller = new FakeMultiTile();
            int baseX = machine * 40;
            world.put(baseX, 64, 0, Blocks.stone, controller);
            controller.meta.tile = controller;
            controller.meta.mEnergyHatches.add(new Object());
            for (int part = 0; part < PARTS; part++) {
                Object meta;
                if (part < 8) {
                    FakeBus bus = new FakeBus(4);
                    controller.meta.mInputBusses.add(bus);
                    meta = bus;
                } else if (part < 14) {
                    FakeHatch hatch = new FakeHatch(8000);
                    controller.meta.mInputHatches.add(hatch);
                    meta = hatch;
                } else if (part == 14) {
                    FakeBus bus = new FakeBus(4);
                    controller.meta.mOutputBusses.add(bus);
                    meta = bus;
                } else {
                    FakeHatch hatch = new FakeHatch(8000);
                    controller.meta.mOutputHatches.add(hatch);
                    meta = hatch;
                }
                FakePartTile tile = new FakePartTile(meta);
                world.put(baseX + 1 + part, 64, 0, Blocks.stone, tile);
                if (meta instanceof FakeBus) {
                    ((FakeBus) meta).tile = tile;
                    ((FakeBus) meta).watchers.add(controller.meta);
                } else {
                    ((FakeHatch) meta).tile = tile;
                    ((FakeHatch) meta).watchers.add(controller.meta);
                }
                allPartTiles.add(tile);
                if (part == 0) {
                    firstBusTiles.add(tile);
                }
            }
            controllers.add(controller);
        }
    }

    final long[] times = new long[6];

    private void tickAll() {
        for (int machine = 0; machine < MACHINES; machine++) {
            FakeMultiTile controller = controllers.get(machine);
            long t = System.nanoTime();
            TestMultiTarget target = TestMultiTarget.wrap(controller, "perf-" + machine);
            times[0] += System.nanoTime() - t;
            t = System.nanoTime();
            target.available();
            times[1] += System.nanoTime() - t;
            t = System.nanoTime();
            target.stallReason(recipe);
            times[3] += System.nanoTime() - t;
            t = System.nanoTime();
            TestMultiTarget part = TestMultiTarget
                .wrapPart(firstBusTiles.get(machine), "perf-part-" + machine, TYPE, controller.map);
            times[4] += System.nanoTime() - t;
            t = System.nanoTime();
            part.available();
            times[5] += System.nanoTime() - t;
        }
    }

    private long probes() {
        long total = 0;
        for (FakeMultiTile controller : controllers) {
            total += controller.metaProbes;
        }
        for (FakePartTile part : allPartTiles) {
            total += part.metaProbes;
        }
        return total;
    }

    @Test
    void fiftyMultiblocksWithSixteenHatchesEachStayBelowHalfAMillisecondPerTick() {
        build();
        for (int i = 0; i < WARMUP; i++) {
            tickAll();
        }
        java.util.Arrays.fill(times, 0L);
        long beforeProbes = probes();
        long start = System.nanoTime();
        for (int i = 0; i < MEASURED; i++) {
            tickAll();
        }
        long elapsed = System.nanoTime() - start;
        long probesAfter = probes();
        double msPerTick = elapsed / 1_000_000.0 / MEASURED;
        double probesPerTick = (probesAfter - beforeProbes) / (double) MEASURED;
        System.out.println(
            "PERF ms/tick=" + msPerTick
                + " probes/tick="
                + probesPerTick
                + " worldLoaded="
                + world.blockExists(0, 64, 0)
                + " wrap="
                + (times[0] / 1000000.0 / MEASURED)
                + " avail="
                + (times[1] / 1000000.0 / MEASURED)
                + " stall="
                + (times[3] / 1000000.0 / MEASURED)
                + " wrapPart="
                + (times[4] / 1000000.0 / MEASURED)
                + " partAvail="
                + (times[5] / 1000000.0 / MEASURED));
        assertTrue(probesPerTick <= 0.0, "getMetaTileEntity probes per tick: " + probesPerTick);
        assertTrue(msPerTick < 0.5, "milliseconds per tick: " + msPerTick);
    }
}
