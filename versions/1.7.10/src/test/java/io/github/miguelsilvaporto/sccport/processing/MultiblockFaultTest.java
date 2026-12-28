package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import gregtech.test.FakeHatchless.FakeTileCokeOven;
import gregtech.test.FakeMultiTile;
import gregtech.test.FakeMultiTile.FakeBus;
import gregtech.test.FakeMultiTile.FakeHatch;
import gregtech.test.FakeMultiTile.FakePartTile;
import gregtech.test.FakeMultiTile.FakeRecipeMap;
import gregtech.test.FakeMultiTile.FakeSteamMeta;
import gregtech.test.TestMultiTarget;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Faults in the middle of the work of a multiblock. The fakes behave as GregTech does: a broken
 * structure empties all lists, a chunk reload makes new objects and leaves the old ones behind
 * with their content. Only what lies in the objects the world uses now is counted.
 */
class MultiblockFaultTest {

    private static final String TYPE = "gregtech:gt.recipe.chemical_reactor";
    private static final String LINE_TYPE = "gregtech:gt.recipe.fakeAssemblylineProcess";

    private final Item ingot = item("fault_ingot");
    private final Item plate = item("fault_plate");
    private final Item tool = item("Shape_Fault_Tool");
    private final Fluid water = fluid("fault_water");
    private final Fluid steam = fluid("fault_steam");

    private final ProcessingTestSupport.TestStore store = new ProcessingTestSupport.TestStore();
    private final ProcessingTestSupport.TestFluidStore fluids = new ProcessingTestSupport.TestFluidStore();

    @BeforeEach
    void forgetStructures() {
        MultiblockStructure.clearCache();
    }

    private static Fluid fluid(String name) {
        Fluid fluid = new Fluid(name);
        FluidNames.nameOf(fluid);
        return fluid;
    }

    private static FluidKey fkey(Fluid fluid) {
        return FluidKey.of(fluid, null);
    }

    /** One ingot, one tool and water become one plate and as much steam: easy to count. */
    private TaughtRecipe recipe() {
        return new TaughtRecipe(
            "fault",
            TYPE,
            key(plate),
            1,
            Arrays.asList(new RecipeIngredient(key(ingot), 1, false), RecipeIngredient.tool(key(tool))),
            Collections.singletonList(new RecipeFluid(fkey(water), 500)),
            null,
            Collections.singletonList(new RecipeFluid(fkey(steam), 500)),
            false);
    }

    /** A structure in a world: controller, two input buses, output bus and two hatches. */
    private final class Plant {

        final FakeWorldMap world = FakeWorldMap.create();
        FakeMultiTile controller;
        // The first bus is at x = -1, which was once mistaken for "no place known".
        final int[] inputX = { -1, 2 };
        final List<FakeBus> inputs = new ArrayList<FakeBus>();
        FakeBus output;
        FakeHatch inputHatch;
        FakeHatch outputHatch;
        FakeMultiTile secondController;
        int facedBus = -1;
        boolean facedBusRemoved;
        int working;

        Plant() {
            controller = new FakeMultiTile();
            inputs.add(new FakeBus(3));
            inputs.add(new FakeBus(3));
            output = new FakeBus(3);
            inputHatch = new FakeHatch(2000);
            outputHatch = new FakeHatch(2000);
            placeAll();
            form(false);
        }

        private void placeAll() {
            facedBusRemoved = false;
            world.put(0, 64, 0, Blocks.stone, controller);
            controller.meta.tile = controller;
            for (int i = 0; i < inputs.size(); i++) {
                inputs.get(i).tile = part(inputX[i], inputs.get(i));
            }
            output.tile = part(3, output);
            inputHatch.tile = part(4, inputHatch);
            outputHatch.tile = part(5, outputHatch);
        }

        private TileEntity part(int x, Object meta) {
            FakePartTile tile = new FakePartTile(meta);
            world.put(x, 64, 0, Blocks.stone, tile);
            return tile;
        }

        void form(boolean otherOrder) {
            FakeMultiTile.FakeMultiMeta meta = controller.meta;
            meta.mEnergyHatches.add(new Object());
            for (int i = 0; i < inputs.size(); i++) {
                FakeBus bus = inputs.get(otherOrder ? inputs.size() - 1 - i : i);
                meta.mInputBusses.add(bus);
                bus.watchers.add(meta);
            }
            meta.mOutputBusses.add(output);
            output.watchers.add(meta);
            meta.mInputHatches.add(inputHatch);
            inputHatch.watchers.add(meta);
            meta.mOutputHatches.add(outputHatch);
            outputHatch.watchers.add(meta);
            meta.mMachine = true;
        }

        /** MTEMultiBlockBase.clearHatches(): every list is emptied, watchers are removed. */
        void collapse() {
            FakeMultiTile.FakeMultiMeta meta = controller.meta;
            meta.mMachine = false;
            meta.mEnergyHatches.clear();
            meta.mInputBusses.clear();
            meta.mOutputBusses.clear();
            meta.mInputHatches.clear();
            meta.mOutputHatches.clear();
            for (FakeBus bus : inputs) {
                bus.watchers.clear();
            }
            output.watchers.clear();
            inputHatch.watchers.clear();
            outputHatch.watchers.clear();
        }

        /** Chunk unloaded and loaded again: all objects are new, the old ones keep their content. */
        void reload() {
            collapse();
            FakeMultiTile old = controller;
            controller = new FakeMultiTile();
            controller.meta.mProgresstime = old.meta.mProgresstime;
            controller.meta.mMaxProgresstime = old.meta.mMaxProgresstime;
            controller.meta.setInventorySlotContents(1, copy(old.meta.getStackInSlot(1)));
            for (int i = 0; i < inputs.size(); i++) {
                inputs.set(i, copy(inputs.get(i)));
            }
            output = copy(output);
            inputHatch = copy(inputHatch);
            outputHatch = copy(outputHatch);
            placeAll();
            form(false);
        }

        private FakeBus copy(FakeBus old) {
            FakeBus copy = new FakeBus(old.normalSlots());
            for (int slot = 0; slot < old.getSizeInventory(); slot++) {
                copy.setInventorySlotContents(slot, copy(old.getStackInSlot(slot)));
            }
            return copy;
        }

        private ItemStack copy(ItemStack old) {
            return old == null ? null : old.copy();
        }

        private FakeHatch copy(FakeHatch old) {
            FakeHatch copy = new FakeHatch(old.capacity);
            if (old.fluid != null) {
                copy.setTankFluid(old.fluid.getFluid(), old.fluid.amount);
            }
            return copy;
        }

        void loaded(boolean loaded, int... places) {
            for (int x : places) {
                if (loaded) {
                    world.load(x, 64, 0);
                } else {
                    world.unload(x, 64, 0);
                }
            }
        }

        /** What a calculator in front of the controller offers, made anew each tick as in the game. */
        List<MachineTarget> offered() {
            if (!world.blockExists(0, 64, 0) || world.getTileEntity(0, 64, 0) == null) {
                return Collections.emptyList();
            }
            if (facedBus >= 0) {
                FakeBus bus = inputs.get(facedBus);
                if (bus.tile instanceof TileEntity) {
                    TileEntity tile = (TileEntity) bus.tile;
                    if (world.blockExists(tile.xCoord, tile.yCoord, tile.zCoord)
                        && world.getTileEntity(tile.xCoord, tile.yCoord, tile.zCoord) == tile
                        && !tile.isInvalid()) {
                        return Collections.<MachineTarget>singletonList(
                            TestMultiTarget.wrapPart((FakePartTile) bus.tile, "plant", TYPE, controller.map));
                    }
                }
                return Collections.emptyList();
            }
            return Collections.<MachineTarget>singletonList(TestMultiTarget.wrap(controller, "plant"));
        }

        void removeFacedBus() {
            if (facedBus >= 0) {
                world.remove(inputX[facedBus], 64, 0);
                facedBusRemoved = true;
            }
        }

        void clearSecondControllers() {
            if (secondController != null) {
                for (FakeBus bus : inputs) {
                    for (int i = bus.watchers.size() - 1; i >= 0; i--) {
                        if (bus.watchers.get(i) == secondController.meta) {
                            bus.watchers.remove(i);
                        }
                    }
                }
                secondController = null;
            }
        }

        void shareInputBus(int index) {
            clearSecondControllers();
            FakeMultiTile other = new FakeMultiTile();
            world.put(9, 64, 0, Blocks.stone, other);
            other.meta.tile = other;
            other.meta.mEnergyHatches.add(new Object());
            other.meta.mInputBusses.add(inputs.get(index));
            other.meta.mOutputBusses.add(new FakeBus(2));
            inputs.get(index).watchers.add(other.meta);
            secondController = other;
        }

        /** One step of the machine itself: take one recipe, later put out its results. */
        void work() {
            FakeMultiTile.FakeMultiMeta meta = controller.meta;
            if (!meta.mMachine || !world.blockExists(0, 64, 0)) {
                return;
            }
            if (working > 0) {
                output.setInventorySlotContents(0, stack(plate, countIn(output, plate) + working));
                outputHatch.setTankFluid(steam, amount(outputHatch) + 500 * working);
                working = 0;
                meta.mProgresstime = 0;
                meta.mMaxProgresstime = 0;
                return;
            }
            FakeBus withIngot = null;
            boolean hasTool = false;
            for (FakeBus bus : inputs) {
                if (bus.tile != null && !LiveTiles.current(bus.tile)) {
                    continue;
                }
                if (withIngot == null && countIn(bus, ingot) > 0) {
                    withIngot = bus;
                }
                if (countIn(bus, tool) > 0) {
                    hasTool = true;
                }
            }
            if (withIngot != null && hasTool && amount(inputHatch) >= 500) {
                takeOne(withIngot, ingot);
                inputHatch.setTankFluid(water, inputHatch.fluid.amount - 500);
                working = 1;
                meta.mProgresstime = 1;
                meta.mMaxProgresstime = 20;
                return;
            }
        }

        long items() {
            long total = working;
            for (FakeBus bus : inputs) {
                total += countIn(bus, ingot) + countIn(bus, tool) + countIn(bus, plate);
            }
            return total + countIn(output, plate);
        }

        long fluidAmount() {
            return 500L * working + amount(inputHatch) + amount(outputHatch);
        }
    }

    private static int amount(FakeHatch hatch) {
        return hatch.fluid == null ? 0 : hatch.fluid.amount;
    }

    private static int countIn(IInventory inventory, Item item) {
        int count = 0;
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack != null && stack.getItem() == item) {
                count += stack.stackSize;
            }
        }
        return count;
    }

    private static void takeOne(IInventory inventory, Item item) {
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack != null && stack.getItem() == item && stack.stackSize > 0) {
                inventory
                    .setInventorySlotContents(slot, stack.stackSize == 1 ? null : stack(item, stack.stackSize - 1));
                return;
            }
        }
    }

    private ProcessingEngine engine() {
        ProcessingEngine engine = new ProcessingEngine(store);
        engine.setFluidStore(fluids);
        return engine;
    }

    private void stock(int runs) {
        store.put(ingot, runs);
        store.put(tool, 1);
        fluids.put(fkey(water), 500 * runs);
    }

    private ProcessingEngine loadedRound(Plant plant, int runs) {
        stock(runs);
        ProcessingEngine engine = engine();
        assertTrue(engine.start(recipe(), runs));
        engine.tick(plant.offered());
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status(), engine.message());
        assertEquals(1, countIn(plant.inputs.get(0), ingot));
        assertEquals(500, amount(plant.inputHatch));
        return engine;
    }

    private void finish(Plant plant, ProcessingEngine engine) {
        for (int i = 0; i < 60 && engine.isActive(); i++) {
            plant.work();
            engine.tick(plant.offered());
        }
    }

    private void assertAllReturned(Plant plant, ProcessingEngine engine, int runs) {
        assertTrue(engine.isFinished(), engine.status() + " " + engine.message());
        assertEquals(ProcessingEngine.Status.CANCELLED, engine.status());
        assertEquals(runs, store.count(key(ingot)));
        assertEquals(1, store.count(key(tool)));
        assertEquals(500L * runs, fluids.getAmount(fkey(water)));
        assertEquals(0, plant.items(), "nothing may be left behind in the machine");
        assertEquals(0, plant.fluidAmount());
    }

    @Test
    void reloadedChunkWithNewObjectsGoesOnAndNeverUsesTheOldOnes() {
        Plant plant = new Plant();
        ProcessingEngine engine = loadedRound(plant, 2);
        plant.reload();
        finish(plant, engine);
        assertEquals(ProcessingEngine.Status.DONE, engine.status(), engine.message());
        assertEquals(2, store.count(key(plate)));
        assertEquals(0, store.count(key(ingot)));
        assertEquals(1000L, fluids.getAmount(fkey(steam)));
        assertEquals(1, plant.items() + store.count(key(tool)), "the tool exists once");
    }

    @Test
    void cancelAfterReloadTakesFromTheNewObjectsOnce() {
        Plant plant = new Plant();
        ProcessingEngine engine = loadedRound(plant, 2);
        plant.reload();
        assertTrue(engine.cancel());
        for (int i = 0; i < 5; i++) {
            engine.tick(plant.offered());
        }
        assertAllReturned(plant, engine, 2);
    }

    @Test
    void ghostCircuitIsRestoredOnTheReloadedBusNotTheOldOne() {
        Plant plant = new Plant();
        Item circuit = item("programmed_circuit");
        FakeBus bus = plant.inputs.get(0);
        bus.setInventorySlotContents(bus.getCircuitSlot(), stack(circuit, 0, 7));
        TaughtRecipe ghost = new TaughtRecipe(
            "fault-ghost",
            TYPE,
            key(plate),
            1,
            Arrays.asList(new RecipeIngredient(key(ingot), 1, false), RecipeIngredient.tool(key(tool))),
            Collections.singletonList(new RecipeFluid(fkey(water), 500)),
            null,
            Collections.singletonList(new RecipeFluid(fkey(steam), 500)),
            false,
            key(circuit, 2),
            null,
            -1,
            -1);
        stock(1);
        ProcessingEngine engine = engine();
        assertTrue(engine.start(ghost, 1));
        engine.tick(plant.offered());
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status(), engine.message());
        assertEquals(
            key(circuit, 2),
            ItemKey.of(bus.getStackInSlot(bus.getCircuitSlot())));
        FakeBus old = bus;
        FakeBus fresh = plant.copy(old);
        plant.inputs.set(0, fresh);
        fresh.tile = plant.part(plant.inputX[0], fresh);
        assertTrue(engine.cancel());
        for (int i = 0; i < 5; i++) {
            engine.tick(plant.offered());
        }
        assertTrue(engine.isFinished(), engine.status() + " " + engine.message());
        ItemStack restored = fresh.getStackInSlot(fresh.getCircuitSlot());
        assertNotNull(restored, "the player's previous ghost selection is restored on the live bus");
        assertEquals(key(circuit, 7), ItemKey.of(restored));
        assertEquals(0, restored.stackSize);
    }

    @Test
    void reloadOfOneBusAloneNeverFillsOrEmptiesTheOldBus() {
        Plant plant = new Plant();
        ProcessingEngine engine = loadedRound(plant, 1);
        // Only the chunk of the bus was loaded again; GregTech still lists the old object.
        FakeBus old = plant.inputs.get(0);
        FakeBus fresh = plant.copy(old);
        plant.inputs.set(0, fresh);
        fresh.tile = plant.part(plant.inputX[0], fresh);
        assertTrue(engine.cancel());
        for (int i = 0; i < 5; i++) {
            engine.tick(plant.offered());
        }
        assertAllReturned(plant, engine, 1);
        assertEquals(1, countIn(old, ingot), "the old object is not touched");
    }

    @Test
    void brokenStructureKeepsTheLedgerAndCancelStillReturnsEverything() {
        Plant plant = new Plant();
        ProcessingEngine engine = loadedRound(plant, 1);
        plant.collapse();
        for (int i = 0; i < 5; i++) {
            engine.tick(plant.offered());
        }
        assertTrue(engine.isActive());
        assertTrue(
            engine.message()
                .contains("not_formed"),
            engine.message());
        assertTrue(engine.cancel());
        for (int i = 0; i < 5; i++) {
            engine.tick(plant.offered());
        }
        assertAllReturned(plant, engine, 1);
    }

    @Test
    void repairedStructureWithOtherNumbersGoesOnByItself() {
        Plant plant = new Plant();
        ProcessingEngine engine = loadedRound(plant, 2);
        plant.collapse();
        engine.tick(plant.offered());
        engine.tick(plant.offered());
        plant.form(true);
        finish(plant, engine);
        assertEquals(ProcessingEngine.Status.DONE, engine.status(), engine.message());
        assertEquals(2, store.count(key(plate)));
        assertEquals(0, store.count(key(ingot)));
    }

    @Test
    void restartWithABrokenStructureStillReturnsEverything() {
        Plant plant = new Plant();
        ProcessingEngine engine = loadedRound(plant, 1);
        NBTTagCompound saved = engine.writeToNBT();
        plant.reload();
        plant.collapse();
        ProcessingEngine restarted = engine();
        restarted.readFromNBT(saved);
        restarted.tick(plant.offered());
        assertTrue(restarted.cancel());
        for (int i = 0; i < 5; i++) {
            restarted.tick(plant.offered());
        }
        assertAllReturned(plant, restarted, 1);
    }

    @Test
    void restoredCancelWithoutAControllerReturnsItemsFromTheLedgerCoordinates() {
        Plant plant = new Plant();
        ProcessingEngine engine = loadedRound(plant, 1);
        NBTTagCompound saved = engine.writeToNBT();
        plant.collapse();
        plant.world.remove(0, 64, 0);
        // The calculator faces the first bus; its controller is gone, so the offered target
        // is an orphan with no machine type.
        FakePartTile front = (FakePartTile) plant.inputs.get(0).tile;
        TestMultiTarget orphan = TestMultiTarget.wrapPart(front, "plant", null, null);
        assertNull(orphan.structure());
        ProcessingEngine restarted = engine();
        restarted.readFromNBT(saved);
        assertTrue(restarted.cancel());
        for (int i = 0; i < 5 && restarted.isActive(); i++) {
            restarted.tick(Collections.<MachineTarget>singletonList(orphan));
        }
        assertAllReturned(plant, restarted, 1);
    }

    @Test
    void restoredOrderWithoutAControllerFinishesAndReturnsItems() {
        Plant plant = new Plant();
        ProcessingEngine engine = loadedRound(plant, 1);
        NBTTagCompound saved = engine.writeToNBT();
        plant.collapse();
        plant.world.remove(0, 64, 0);
        FakePartTile front = (FakePartTile) plant.inputs.get(0).tile;
        TestMultiTarget orphan = TestMultiTarget.wrapPart(front, "plant", null, null);
        ProcessingEngine restarted = engine();
        restarted.readFromNBT(saved);
        for (int i = 0; i < 5 && restarted.isActive(); i++) {
            restarted.tick(Collections.<MachineTarget>singletonList(orphan));
        }
        assertTrue(restarted.isFinished(), restarted.status() + " " + restarted.message());
        assertEquals(ProcessingEngine.Status.FAILED_MACHINE_GONE, restarted.status());
        assertEquals(1, store.count(key(ingot)));
        assertEquals(1, store.count(key(tool)));
        assertEquals(500L, fluids.getAmount(fkey(water)));
        assertEquals(0, plant.items());
        assertEquals(0, plant.fluidAmount());
    }

    @Test
    void cancelWaitsWhileOnlyOneBusIsUnloaded() {
        Plant plant = new Plant();
        ProcessingEngine engine = loadedRound(plant, 1);
        plant.loaded(false, plant.inputX[0]);
        assertTrue(engine.cancel());
        for (int i = 0; i < 5; i++) {
            engine.tick(plant.offered());
        }
        assertEquals(ProcessingEngine.Status.CANCELLING, engine.status());
        assertEquals(0, store.count(key(ingot)));
        plant.loaded(true, plant.inputX[0]);
        for (int i = 0; i < 5; i++) {
            engine.tick(plant.offered());
        }
        assertAllReturned(plant, engine, 1);
    }

    @Test
    void resultsAreNeverTakenFromAnOldOutputBus() {
        Plant plant = new Plant();
        ProcessingEngine engine = loadedRound(plant, 1);
        plant.work();
        plant.work();
        // The chunk of the output bus alone was loaded again; the list still has the old object.
        FakeBus old = plant.output;
        plant.output = plant.copy(old);
        plant.output.tile = plant.part(3, plant.output);
        for (int i = 0; i < 5; i++) {
            engine.tick(plant.offered());
        }
        assertEquals(1, countIn(old, plate), "the old object is not touched");
        assertEquals(1, store.count(key(plate)) + countIn(plant.output, plate));
        // GregTech looks at its structure again and lists the bus in use.
        plant.collapse();
        plant.form(false);
        finish(plant, engine);
        assertEquals(ProcessingEngine.Status.DONE, engine.status(), engine.message());
        assertEquals(1, store.count(key(plate)));
    }

    @Test
    void theOrderPausesWithTheReasonWhileAPartIsUnloaded() {
        Plant plant = new Plant();
        ProcessingEngine engine = loadedRound(plant, 2);
        plant.work();
        plant.work();
        // The energy, a bus without our items or anything else of the structure is enough.
        plant.loaded(false, plant.inputX[1]);
        for (int i = 0; i < 5; i++) {
            engine.tick(plant.offered());
        }
        assertTrue(
            engine.message()
                .contains("chunk_unloaded"),
            engine.message());
        assertEquals(1, countIn(plant.output, plate));
        assertEquals(1, store.count(key(ingot)), "no new round in a machine that is only half there");
        plant.loaded(true, plant.inputX[1]);
        finish(plant, engine);
        assertEquals(ProcessingEngine.Status.DONE, engine.status(), engine.message());
        assertEquals(2, store.count(key(plate)));
    }

    @Test
    void aBrokenBusReturnsOnlyWhatIsLeft() {
        Plant plant = new Plant();
        ProcessingEngine engine = loadedRound(plant, 1);
        plant.collapse();
        plant.world.remove(plant.inputX[0], 64, 0);
        assertTrue(engine.cancel());
        for (int i = 0; i < 5; i++) {
            engine.tick(plant.offered());
        }
        assertTrue(engine.isFinished(), engine.status() + " " + engine.message());
        assertEquals(0, store.count(key(ingot)), "the bus dropped it, it must not come a second time");
        assertEquals(500L, fluids.getAmount(fkey(water)), "the hatch is still there");
    }

    @Test
    void aRemovedControllerKeepsTheLedgerUntilTheBusChunkLoads() {
        Plant plant = new Plant();
        ProcessingEngine engine = loadedRound(plant, 1);
        plant.collapse();
        plant.loaded(false, plant.inputX[0]);
        plant.world.remove(0, 64, 0);
        engine.tick(plant.offered());
        assertTrue(engine.isActive(), engine.status() + " " + engine.message());
        assertEquals(0, store.count(key(ingot)));
        assertEquals(0, store.count(key(tool)));

        plant.loaded(true, plant.inputX[0]);
        for (int i = 0; i < 5 && engine.isActive(); i++) {
            engine.tick(plant.offered());
        }
        assertTrue(engine.isFinished(), engine.status() + " " + engine.message());
        assertEquals(ProcessingEngine.Status.FAILED_MACHINE_GONE, engine.status());
        assertEquals(1, store.count(key(ingot)));
        assertEquals(1, store.count(key(tool)));
        assertEquals(500L, fluids.getAmount(fkey(water)));
        assertEquals(0, plant.items());
        assertEquals(0, plant.fluidAmount());
    }

    @Test
    void aBrokenControllerLeavesNothingBehindInTheBuses() {
        Plant plant = new Plant();
        ProcessingEngine engine = loadedRound(plant, 1);
        plant.collapse();
        plant.world.remove(0, 64, 0);
        for (int i = 0; i < 5; i++) {
            engine.tick(plant.offered());
        }
        // The calculator sees no machine any more; the order may wait or end, never lose or double.
        if (engine.isActive()) {
            engine.cancel();
            for (int i = 0; i < 5; i++) {
                engine.tick(plant.offered());
            }
        }
        assertEquals(1, store.count(key(ingot)) + countIn(plant.inputs.get(0), ingot));
        assertEquals(1, store.count(key(ingot)));
        assertEquals(500L, fluids.getAmount(fkey(water)));
    }

    @Test
    void removingTheFacedBusStillLetsCancelReturnTheOtherParts() {
        Plant plant = new Plant();
        stock(1);
        ProcessingEngine engine = engine();
        assertTrue(engine.start(recipe(), 1));
        // The calculator faces the second bus, which holds nothing; the items are in the
        // first bus and the input hatch.
        TestMultiTarget byBus = TestMultiTarget
            .wrapPart((FakePartTile) plant.inputs.get(1).tile, "by-bus", TYPE, plant.controller.map);
        engine.tick(Collections.<MachineTarget>singletonList(byBus));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status(), engine.message());
        assertEquals(1, countIn(plant.inputs.get(0), ingot));
        assertTrue(engine.cancel());
        plant.world.remove(plant.inputX[1], 64, 0);
        for (int i = 0; i < 5; i++) {
            engine.tick(Collections.<MachineTarget>emptyList());
        }
        assertAllReturned(plant, engine, 1);
    }

    @Test
    void whatABusDoesNotGiveBackIsNotReturnedASecondTime() {
        Plant plant = new Plant();
        stock(1);
        ProcessingEngine engine = engine();
        assertTrue(engine.start(recipe(), 1));
        TestMultiTarget target = TestMultiTarget.wrap(plant.controller, "plant");
        target.afterPlan = () -> {
            plant.inputs.get(0).keepsItems = true;
            plant.inputHatch.failRealFill = true;
        };
        engine.tick(Collections.<MachineTarget>singletonList(target));
        assertEquals(1, store.count(key(ingot)) + countIn(plant.inputs.get(0), ingot));
        assertEquals(1, store.count(key(tool)) + countIn(plant.inputs.get(0), tool));
        assertEquals(500L, fluids.getAmount(fkey(water)) + amount(plant.inputHatch));
        plant.inputs.get(0).keepsItems = false;
        target.afterPlan = null;
        assertTrue(engine.cancel());
        for (int i = 0; i < 5; i++) {
            engine.tick(plant.offered());
        }
        assertAllReturned(plant, engine, 1);
    }

    @Test
    void aBusThatSwallowsNothingSilentlyIsNotCountedAsFilled() {
        Plant plant = new Plant();
        stock(1);
        ProcessingEngine engine = engine();
        assertTrue(engine.start(recipe(), 1));
        TestMultiTarget target = TestMultiTarget.wrap(plant.controller, "plant");
        target.afterPlan = () -> plant.inputs.get(0).ignoresWrites = true;
        engine.tick(Collections.<MachineTarget>singletonList(target));
        assertEquals(1, store.count(key(ingot)));
        assertEquals(1, store.count(key(tool)));
    }

    /** An assembly line of seven buses; slots 3 and 7 hold the same item. */
    private FakeMultiTile line(List<FakeBus> buses, FakeBus output) {
        FakeMultiTile tile = new FakeMultiTile();
        tile.meta.availableRecipeMaps.clear();
        tile.meta.availableRecipeMaps.add(new FakeRecipeMap("gt.recipe.fakeAssemblylineProcess"));
        tile.meta.mEnergyHatches.add(new Object());
        for (int i = 0; i < 7; i++) {
            FakeBus bus = new FakeBus(2);
            buses.add(bus);
            tile.meta.mInputBusses.add(bus);
        }
        tile.meta.mOutputBusses.add(output);
        return tile;
    }

    private TaughtRecipe lineRecipe(Item[] parts) {
        List<RecipeIngredient> slots = new ArrayList<RecipeIngredient>();
        for (int i = 0; i < 7; i++) {
            slots.add(new RecipeIngredient(key(parts[i == 6 ? 2 : i]), i + 1, false));
        }
        return new TaughtRecipe("line", LINE_TYPE, key(plate), 1, slots, null, null, null, false);
    }

    @Test
    void failureAtEachSingleBusOfALineReturnsEverything() {
        Item[] parts = new Item[6];
        for (int i = 0; i < parts.length; i++) {
            parts[i] = item("fault_part_" + i);
        }
        TaughtRecipe recipe = lineRecipe(parts);
        for (int broken = 0; broken < 7; broken++) {
            List<FakeBus> buses = new ArrayList<FakeBus>();
            FakeMultiTile tile = line(buses, new FakeBus(2));
            TestMultiTarget target = TestMultiTarget.wrap(tile, "line-" + broken, LINE_TYPE, null);
            target.heldRecipes = Collections.singletonList(recipe);
            ProcessingTestSupport.TestStore stock = new ProcessingTestSupport.TestStore();
            for (int i = 0; i < 6; i++) {
                stock.put(parts[i], i + 1 + (i == 2 ? 7 : 0));
            }
            FakeBus failing = buses.get(broken);
            target.afterPlan = () -> failing.failWrites = true;
            ProcessingEngine engine = new ProcessingEngine(stock);
            assertTrue(engine.start(recipe, 1));
            engine.tick(Collections.<MachineTarget>singletonList(target));
            for (FakeBus bus : buses) {
                for (Item part : parts) {
                    assertEquals(0, countIn(bus, part), "bus " + broken + " failed");
                }
            }
            assertEquals(28L, stock.total(), "bus " + broken + " failed");

            // The same order goes on when the bus works again, each item in its own bus.
            target.afterPlan = null;
            failing.failWrites = false;
            engine.tick(Collections.<MachineTarget>singletonList(target));
            for (int i = 0; i < 7; i++) {
                assertEquals(i + 1, countIn(buses.get(i), parts[i == 6 ? 2 : i]), "bus " + i);
            }
        }
    }

    @Test
    void aDataStickInTheControllerIsNoForeignItemAndIsNeverTaken() {
        Item[] parts = new Item[6];
        for (int i = 0; i < parts.length; i++) {
            parts[i] = item("stick_part_" + i);
        }
        TaughtRecipe recipe = lineRecipe(parts);
        List<FakeBus> buses = new ArrayList<FakeBus>();
        FakeMultiTile tile = line(buses, new FakeBus(2));
        Item stick = item("gt_data_stick");
        tile.meta.setInventorySlotContents(1, stack(stick, 1));
        TestMultiTarget target = TestMultiTarget.wrap(tile, "stick", LINE_TYPE, null);
        target.heldRecipes = Collections.singletonList(recipe);
        for (int i = 0; i < 6; i++) {
            store.put(parts[i], i + 1 + (i == 2 ? 7 : 0));
        }
        ProcessingEngine engine = engine();
        assertTrue(engine.start(recipe, 1));
        engine.tick(Collections.<MachineTarget>singletonList(target));
        assertEquals(ProcessingEngine.Status.WAITING_OUTPUT, engine.status(), engine.message());
        assertTrue(engine.cancel());
        engine.tick(Collections.<MachineTarget>singletonList(target));
        assertEquals(1, countIn(tile.meta, stick));
        assertEquals(0, target.takeIngredient(key(stick), 1));
    }

    @Test
    void onlyTheTwoRealAssemblyLinesNeedAnOrder() {
        for (String name : new String[] { "gg.recipe.componentassemblyline", "bw.recipe.cal",
            "gg.recipe.precise_assembler" }) {
            FakeMultiTile tile = new FakeMultiTile();
            assertFalse(
                TestMultiTarget.wrap(tile, name, "gregtech:" + name, new FakeRecipeMap(name))
                    .orderedInputs(),
                name);
            assertFalse(GregTechRecipes.isAssemblyLineMap(new FakeRecipeMap(name)), name);
        }
        assertTrue(
            TestMultiTarget.wrap(new FakeMultiTile(), "line", LINE_TYPE, null)
                .orderedInputs());
    }

    @Test
    void twoCalculatorsOnOneStructureShareOneClaim() {
        Plant plant = new Plant();
        ProcessingEngine first = loadedRound(plant, 1);
        store.put(ingot, 1);
        store.put(tool, 1);
        fluids.put(fkey(water), 500);
        ProcessingEngine second = engine();
        TestMultiTarget byBus = TestMultiTarget
            .wrapPart((FakePartTile) plant.inputs.get(1).tile, "by-bus", TYPE, plant.controller.map);
        assertTrue(second.start(recipe(), 1));
        for (int i = 0; i < 3; i++) {
            second.tick(Collections.<MachineTarget>singletonList(byBus));
        }
        assertEquals(1, store.count(key(ingot)), "the second order must not put anything in");
        assertEquals(1, countIn(plant.inputs.get(0), ingot) + countIn(plant.inputs.get(1), ingot));
        assertFalse(second.hasMachine());
        finish(plant, first);
        assertEquals(ProcessingEngine.Status.DONE, first.status());
    }

    @Test
    void aBusMovedToAnotherMachineIsNotShared() {
        Plant plant = new Plant();
        assertNotNull(
            TestMultiTarget.wrap(plant.controller, "old")
                .structure());
        FakeBus bus = plant.inputs.get(0);
        plant.collapse();
        FakeMultiTile other = new FakeMultiTile();
        plant.world.put(9, 64, 0, Blocks.stone, other);
        other.meta.tile = other;
        other.meta.mInputBusses.add(bus);
        bus.watchers.add(other.meta);
        MultiblockStructure.Resolution found = MultiblockStructure.resolve(bus.tile, bus);
        assertNull(found.problem);
        assertEquals(other.meta, found.structure.controllerMeta());
    }

    @Test
    void circuitInTheControllerSlotMustMatchTheRecipeCircuit() {
        Plant plant = new Plant();
        Item circuit = item("programmed_circuit");
        plant.controller.meta.setInventorySlotContents(1, stack(circuit, 1, 7));
        TaughtRecipe ghost = new TaughtRecipe(
            "fault-controller-circuit",
            TYPE,
            key(plate),
            1,
            Arrays.asList(new RecipeIngredient(key(ingot), 1, false), RecipeIngredient.tool(key(tool))),
            Collections.singletonList(new RecipeFluid(fkey(water), 500)),
            null,
            Collections.singletonList(new RecipeFluid(fkey(steam), 500)),
            false,
            key(circuit, 2),
            null,
            -1,
            -1);
        TestMultiTarget target = TestMultiTarget.wrap(plant.controller, "plant");
        String refusal = target.refusal(ghost);
        assertNotNull(refusal);
        assertTrue(refusal.contains("controller_circuit") || refusal.contains("other_circuit"), refusal);

        stock(1);
        ProcessingEngine engine = engine();
        assertTrue(engine.start(ghost, 1));
        engine.tick(plant.offered());
        assertEquals(ProcessingEngine.Status.FAILED_IMPOSSIBLE, engine.status(), engine.message());
        assertEquals(key(circuit, 7), ItemKey.of(plant.controller.meta.getStackInSlot(1)));
        assertEquals(1, store.count(key(ingot)));
        assertEquals(0, countIn(plant.inputs.get(0), ingot));
        assertEquals(0, countIn(plant.inputs.get(0), tool));

        plant.controller.meta.setInventorySlotContents(1, stack(circuit, 1, 2));
        assertNull(target.refusal(ghost));
    }

    @Test
    void anotherCircuitInAnotherBusIsRefusedWithoutInputSeparation() {
        Plant plant = new Plant();
        FakeBus other = plant.inputs.get(1);
        other.setInventorySlotContents(other.getCircuitSlot(), stack(item("programmed_circuit"), 0, 7));
        TestMultiTarget target = TestMultiTarget.wrap(plant.controller, "plant");
        String refusal = target.refusal(recipe());
        assertNotNull(refusal);
        assertTrue(refusal.contains("other_circuit"), refusal);
        plant.controller.meta.inputSeparation = true;
        assertNull(target.refusal(recipe()));
    }

    @Test
    void aSteamMachineUsesItsOwnListsAndSteamInsteadOfEnergy() {
        FakeMultiTile tile = new FakeMultiTile();
        FakeSteamMeta meta = new FakeSteamMeta();
        tile.meta = meta;
        FakeBus in = new FakeBus(2, false);
        FakeBus out = new FakeBus(2);
        meta.mSteamInputs.add(in);
        meta.mSteamOutputs.add(out);
        TaughtRecipe simple = new TaughtRecipe(
            "steam",
            TYPE,
            key(plate),
            1,
            Collections.singletonList(new RecipeIngredient(key(ingot), 1, false)));
        TestMultiTarget target = TestMultiTarget.wrap(tile, "steam");
        assertTrue(
            target.refusal(simple)
                .contains("no_steam_hatch"));
        meta.mSteamInputFluids.add(new Object());
        assertNull(target.refusal(simple));
        store.put(ingot, 1);
        ProcessingEngine engine = engine();
        assertTrue(engine.start(simple, 1));
        meta.steam = 0;
        engine.tick(Collections.<MachineTarget>singletonList(target));
        assertEquals(1, store.count(key(ingot)), "nothing leaves the network without steam");
        assertTrue(
            engine.message()
                .contains("no_power"),
            engine.message());
        meta.steam = 1000;
        engine.tick(Collections.<MachineTarget>singletonList(target));
        assertEquals(1, countIn(in, ingot));
    }

    @Test
    void anIdleRailcraftOvenIsNotBusy() {
        FakeTileCokeOven oven = new FakeTileCokeOven();
        oven.totalCookTime = 3600;
        MachineTarget target = HatchlessMultiblockTarget.wrap(oven, "oven");
        assertFalse(target.busy());
        oven.cookTime = 5;
        assertTrue(target.busy());
    }

    @Test
    void aReloadedOvenIsNotEmptiedThroughItsOldObject() {
        FakeWorldMap world = FakeWorldMap.create();
        FakeTileCokeOven old = new FakeTileCokeOven();
        world.put(0, 64, 0, Blocks.stone, old);
        TaughtRecipe coke = new TaughtRecipe(
            "coke",
            "railcraft:coke_oven",
            key(plate),
            1,
            Collections.singletonList(new RecipeIngredient(key(ingot), 1, false)));
        store.put(ingot, 1);
        ProcessingEngine engine = engine();
        assertTrue(engine.start(coke, 1));
        engine.tick(Collections.<MachineTarget>singletonList(HatchlessMultiblockTarget.wrap(old, "oven")));
        assertEquals(1, countIn(old.entity, ingot), engine.message());
        FakeTileCokeOven fresh = new FakeTileCokeOven();
        fresh.entity.setInventorySlotContents(0, stack(ingot, 1));
        world.put(0, 64, 0, Blocks.stone, fresh);
        assertTrue(engine.cancel());
        for (int i = 0; i < 4; i++) {
            engine.tick(Collections.<MachineTarget>singletonList(HatchlessMultiblockTarget.wrap(fresh, "oven")));
        }
        assertEquals(1, store.count(key(ingot)));
        assertEquals(0, countIn(fresh.entity, ingot));
        assertEquals(1, countIn(old.entity, ingot));
    }

    @Test
    void anotherModeIsOfferedAndRestoredAfterwards() {
        Plant plant = new Plant();
        FakeRecipeMap second = new FakeRecipeMap("gt.recipe.second");
        plant.controller.meta.availableRecipeMaps.add(second);
        TaughtRecipe other = new TaughtRecipe(
            "other-mode",
            "gregtech:gt.recipe.second",
            key(plate),
            1,
            Collections.singletonList(new RecipeIngredient(key(ingot), 1, false)));
        TestMultiTarget target = TestMultiTarget.wrap(plant.controller, "plant");
        assertFalse(StructuredTarget.matches(other, target), "a machine that cannot change offers one map only");
        plant.controller.meta.supportsMachineModeSwitch = true;
        assertTrue(StructuredTarget.matches(other, target));
        store.put(ingot, 1);
        ProcessingEngine engine = engine();
        assertTrue(engine.start(other, 1));
        engine.tick(plant.offered());
        assertEquals(1, plant.controller.meta.machineMode, engine.message());
        assertEquals(1, countIn(plant.inputs.get(0), ingot));
        assertTrue(engine.cancel());
        engine.tick(plant.offered());
        assertEquals(0, plant.controller.meta.machineMode);
        assertEquals(1, store.count(key(ingot)));
    }

    @Test
    void aKeptToolTakenOutByThePlayerDoesNotBlockTheNextOrder() {
        Plant plant = new Plant();
        ProcessingEngine engine = loadedRound(plant, 1);
        finish(plant, engine);
        assertEquals(ProcessingEngine.Status.DONE, engine.status(), engine.message());
        assertEquals(1, countIn(plant.inputs.get(0), tool), "lock mode Result keeps the tool in the bus");
        takeOne(plant.inputs.get(0), tool);
        stock(1);
        ProcessingSettings settings = new ProcessingSettings();
        settings.setLockMode(ProcessingSettings.LockMode.EMPTY);
        engine.applySettings(settings);
        assertTrue(engine.start(recipe(), 1));
        engine.tick(plant.offered());
        finish(plant, engine);
        assertEquals(ProcessingEngine.Status.DONE, engine.status(), engine.message());
        assertEquals(1, store.count(key(tool)));
    }

    @Test
    void thousandRandomFaultSequencesKeepEveryItemAndDrop() {
        Random random = new Random(63L);
        int reloads = 0;
        int cancelled = 0;
        int done = 0;
        int failed = 0;
        Item circuit = item("programmed_circuit");
        for (int round = 0; round < 1000; round++) {
            MultiblockStructure.clearCache();
            ProcessingTestSupport.TestStore items = new ProcessingTestSupport.TestStore();
            ProcessingTestSupport.TestFluidStore tanks = new ProcessingTestSupport.TestFluidStore();
            int runs = 1 + random.nextInt(3);
            items.put(ingot, runs);
            items.put(tool, 1);
            tanks.put(fkey(water), 500 * runs);
            Plant plant = new Plant();
            ProcessingEngine engine = new ProcessingEngine(items);
            engine.setFluidStore(tanks);
            if (random.nextBoolean()) {
                ProcessingSettings settings = new ProcessingSettings();
                settings.setRepeatSame(true);
                engine.applySettings(settings);
                plant.controller.meta.parallel = 2;
            }
            assertTrue(engine.start(recipe(), runs));
            // An order that finds a broken machine before anything moved is refused, not paused.
            engine.tick(plant.offered());
            boolean cancel = false;
            boolean anyBusRemoved = false;
            StringBuilder history = new StringBuilder();
            for (int step = 0; step < 40; step++) {
                int action = random.nextInt(18);
                history.append(action)
                    .append(' ');
                if (action == 0) {
                    plant.reload();
                    reloads++;
                } else if (action == 1) {
                    plant.collapse();
                } else if (action == 2 && !plant.controller.meta.mMachine) {
                    plant.form(random.nextBoolean());
                } else if (action == 3) {
                    plant.loaded(false, plant.inputX[random.nextInt(2)]);
                } else if (action == 4) {
                    plant.loaded(false, 0, 4, 5);
                } else if (action == 5) {
                    plant.loaded(true, -1, 0, 2, 3, 4, 5);
                } else if (action == 6) {
                    plant.reload();
                } else if (action == 7 && step > 5 && random.nextInt(3) == 0) {
                    cancel |= engine.cancel();
                } else if (action < 11) {
                    plant.work();
                } else if (action == 14) {
                    if (plant.facedBus < 0) {
                        plant.facedBus = random.nextInt(2);
                    } else if (!plant.facedBusRemoved) {
                        plant.removeFacedBus();
                        anyBusRemoved = true;
                    }
                } else if (action == 15) {
                    plant.shareInputBus(random.nextInt(2));
                } else if (action == 16) {
                    plant.controller.meta.setInventorySlotContents(1, stack(circuit, 1, 7));
                } else if (action == 17) {
                    int target = random.nextInt(2);
                    FakeBus dest = plant.inputs.get(target);
                    for (int slot = 0; slot < dest.getCircuitSlot(); slot++) {
                        if (dest.getStackInSlot(slot) == null) {
                            ItemStack moved = items.extract(key(tool), 1, false);
                            if (moved != null) {
                                dest.setInventorySlotContents(slot, moved);
                            } else {
                                FakeBus source = plant.inputs.get(1 - target);
                                for (int sourceSlot = 0; sourceSlot < source.getCircuitSlot(); sourceSlot++) {
                                    ItemStack stack = source.getStackInSlot(sourceSlot);
                                    if (stack != null && key(tool).matches(stack)) {
                                        ItemStack one = stack.copy();
                                        one.stackSize = 1;
                                        source.setInventorySlotContents(
                                            sourceSlot,
                                            stack.stackSize == 1 ? null
                                                : stack(tool, stack.stackSize - 1));
                                        dest.setInventorySlotContents(slot, one);
                                        break;
                                    }
                                }
                            }
                            break;
                        }
                    }
                }
                engine.tick(plant.offered());
                // Server restart after every step: the saved order must resume on its own.
                NBTTagCompound saved = engine.writeToNBT();
                engine = new ProcessingEngine(items);
                engine.setFluidStore(tanks);
                engine.readFromNBT(saved);
                String where = "round " + round + " step " + step + ": " + history + engine.status();
                long pending = 0L;
                for (Long value : engine.pendingItems()
                    .values()) {
                    pending += value;
                }
                assertEquals(runs + 1, items.total() + plant.items() + pending, where);
                long pendingFluid = 0L;
                for (Long value : engine.pendingFluidItems()
                    .values()) {
                    pendingFluid += value;
                }
                assertEquals(500L * runs, tanks.total() + plant.fluidAmount() + pendingFluid, where);
            }
            plant.loaded(true, -1, 0, 2, 3, 4, 5);
            if (!plant.controller.meta.mMachine) {
                plant.form(false);
            }
            if (plant.facedBusRemoved) {
                plant.reload();
            }
            plant.clearSecondControllers();
            // The player clears the foreign circuit before the last runs.
            plant.controller.meta.setInventorySlotContents(1, null);
            for (int i = 0; i < 80 && engine.isActive(); i++) {
                plant.work();
                engine.tick(plant.offered());
            }
            assertTrue(engine.isFinished(), "round " + round + ": " + history + engine.status() + engine.message());
            if (engine.status() == ProcessingEngine.Status.DONE) {
                done++;
                assertEquals(runs, items.count(key(plate)), history.toString());
            } else if (engine.status() == ProcessingEngine.Status.CANCELLED) {
                cancelled++;
                if (!anyBusRemoved) {
                    assertEquals(
                        0,
                        countIn(plant.inputs.get(0), ingot) + countIn(plant.inputs.get(1), ingot),
                        history.toString());
                }
            } else {
                failed++;
                assertTrue(
                    ProcessingEngine.isFailure(engine.status()),
                    "round " + round + ": " + history + engine.status() + engine.message());
            }
        }
        assertTrue(
            reloads > 1000 && cancelled > 100 && done > 100 && failed > 0,
            reloads + " " + cancelled + " " + done + " " + failed);
    }
}
