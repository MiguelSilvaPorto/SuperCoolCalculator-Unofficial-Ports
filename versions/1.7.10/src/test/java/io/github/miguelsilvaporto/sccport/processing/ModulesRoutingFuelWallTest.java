package io.github.miguelsilvaporto.sccport.processing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.controller.ControllerJoin;
import io.github.miguelsilvaporto.sccport.controller.UpgradeGroup;
import io.github.miguelsilvaporto.sccport.controller.EnergyEndpoint;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Routing module sides, supply module fuel, and the wall Processing Calculator form. */
class ModulesRoutingFuelWallTest {

    private static Fluid testFluid(String name) {
        Fluid fluid = new Fluid(name);
        FluidNames.nameOf(fluid);
        return fluid;
    }

    private static FluidKey fluidKey(Fluid fluid) {
        return FluidKey.of(fluid, null);
    }

    @Test
    void allThreeModuleItemsExistAndSettingsKeepTheirBitsFlagsAndSides() {
        ProcessingModuleItem[] all = ProcessingModules.all();
        assertEquals(3, all.length);
        assertNotNull(ProcessingModules.item(ProcessingSettings.MODULE_ROUTING));
        assertNotNull(ProcessingModules.item(ProcessingSettings.MODULE_SUPPLY));
        assertNotNull(ProcessingModules.item(ProcessingSettings.MODULE_PATTERN));
        assertEquals(
            ProcessingSettings.MODULE_ROUTING,
            ProcessingModules.bitOf(new ItemStack(ProcessingModules.ROUTING_MODULE)));
        assertEquals(
            ProcessingSettings.MODULE_SUPPLY,
            ProcessingModules.bitOf(new ItemStack(ProcessingModules.SUPPLY_MODULE)));
        assertEquals(
            ProcessingSettings.MODULE_PATTERN,
            ProcessingModules.bitOf(new ItemStack(ProcessingModules.PATTERN_MODULE)));
        assertEquals("routing_module", ProcessingModules.id(ProcessingSettings.MODULE_ROUTING));
        assertEquals("supply_module", ProcessingModules.id(ProcessingSettings.MODULE_SUPPLY));
        assertEquals("pattern_module", ProcessingModules.id(ProcessingSettings.MODULE_PATTERN));

        ProcessingSettings settings = ProcessingSettings.ofNewCalculator();
        assertTrue(settings.isDefault());
        assertFalse(settings.hasModule(ProcessingSettings.MODULE_ROUTING));
        assertTrue(settings.installModule(ProcessingSettings.MODULE_ROUTING));
        assertTrue(settings.hasModule(ProcessingSettings.MODULE_ROUTING));
        assertFalse(settings.isDefault());
        assertFalse(settings.installModule(ProcessingSettings.MODULE_ROUTING), "already installed");
        assertTrue(settings.installModule(ProcessingSettings.MODULE_SUPPLY));
        assertTrue(settings.supplyModule());
        assertFalse(settings.patternModule());
        assertTrue(settings.removeModule(ProcessingSettings.MODULE_ROUTING));
        assertFalse(settings.hasModule(ProcessingSettings.MODULE_ROUTING));
        assertFalse(settings.removeModule(ProcessingSettings.MODULE_ROUTING), "already removed");
        settings.setFuelKeep(11);
        settings.setFuelFluidKeep(2500);
        settings.setFuelEnergy(true);
        settings.sides()
            .set(
                io.github.miguelsilvaporto.sccport.transfer.SideModes.ITEMS,
                ForgeDirection.NORTH.ordinal(),
                io.github.miguelsilvaporto.sccport.transfer.SideModes.IN);
        settings.sides()
            .set(
                io.github.miguelsilvaporto.sccport.transfer.SideModes.FLUIDS,
                ForgeDirection.EAST.ordinal(),
                io.github.miguelsilvaporto.sccport.transfer.SideModes.FUEL);
        assertTrue(settings.sidesManual());

        NBTTagCompound tag = new NBTTagCompound();
        settings.writeToNBT(tag);
        NBTTagCompound expected = new NBTTagCompound();
        settings.writeToNBT(expected);
        ProcessingSettings restored = new ProcessingSettings();
        restored.readFromNBT(tag);
        NBTTagCompound actual = new NBTTagCompound();
        restored.writeToNBT(actual);
        assertEquals(expected, actual);
        assertTrue(restored.hasModule(ProcessingSettings.MODULE_SUPPLY));
        assertEquals(null, restored.fuelItem());
        assertTrue(restored.fuelEnergy());
        assertEquals(11, restored.fuelKeep());
        assertEquals(2500, restored.fuelFluidKeep());
        assertEquals(
            io.github.miguelsilvaporto.sccport.transfer.SideModes.IN,
            restored.sides()
                .get(io.github.miguelsilvaporto.sccport.transfer.SideModes.ITEMS, ForgeDirection.NORTH.ordinal()));
        assertEquals(
            io.github.miguelsilvaporto.sccport.transfer.SideModes.FUEL,
            restored.sides()
                .get(io.github.miguelsilvaporto.sccport.transfer.SideModes.FLUIDS, ForgeDirection.EAST.ordinal()));
        assertTrue(restored.sidesManual());
        restored.reset();
        assertTrue(restored.isDefault());
        assertFalse(restored.sidesManual());
    }

    @Test
    void sideAndFuelActionsApplyAndRejectForgedArguments() {
        TileEntityProcessingCalculator tile = new TileEntityProcessingCalculator(SccTier.BASIC);
        int north = ForgeDirection.NORTH.ordinal();
        int items = io.github.miguelsilvaporto.sccport.transfer.SideModes.ITEMS;
        int fluids = io.github.miguelsilvaporto.sccport.transfer.SideModes.FLUIDS;
        assertTrue(
            new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.CYCLE_ALL_SIDES, items, 0, 0).applyTo(tile));
        for (int face = 0; face < 6; face++) {
            assertTrue(
                tile.settings()
                    .sides()
                    .input(items, face),
                "cycle all sets every face to input");
        }
        assertTrue(
            new ProcessingActionMessage(
                0,
                0,
                0,
                ProcessingActionMessage.SET_SIDE,
                items,
                north,
                io.github.miguelsilvaporto.sccport.transfer.SideModes.FUEL).applyTo(tile));
        assertTrue(
            tile.settings()
                .sides()
                .fuel(items, north));
        assertTrue(
            new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.CYCLE_SIDE, items, north, 1).applyTo(tile));
        assertEquals(
            io.github.miguelsilvaporto.sccport.transfer.SideModes.BOTH,
            tile.settings()
                .sides()
                .get(items, north),
            "backward from fuel after a set is one step in the cycle table");
        assertTrue(new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.SIDES_OFF, items, 0, 0).applyTo(tile));
        for (int face = 0; face < 6; face++) {
            assertEquals(
                io.github.miguelsilvaporto.sccport.transfer.SideModes.OFF,
                tile.settings()
                    .sides()
                    .get(items, face));
        }
        assertTrue(new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.SIDES_AUTO, items, 0, 0).applyTo(tile));
        assertFalse(
            tile.settings()
                .sides()
                .manual(items));
        assertTrue(
            new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.SET_SIDE, fluids, north, 3).applyTo(tile));
        assertFalse(
            new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.TOGGLE_FUEL_ENERGY, 0, 0, 0).applyTo(tile),
            "nothing to switch without the module");
        tile.settings()
            .installModule(ProcessingSettings.MODULE_SUPPLY);
        assertTrue(
            new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.TOGGLE_FUEL_ENERGY, 0, 0, 0).applyTo(tile));
        assertTrue(
            tile.settings()
                .fuelEnergy());
        assertTrue(
            new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.CHOOSE_FUEL, 0, 0, 0).applyTo(tile));
        for (int id : new int[] { -1, 31999, Integer.MAX_VALUE, Integer.MIN_VALUE }) {
            assertFalse(
                new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.CHOOSE_FUEL, 1, id, 0).applyTo(tile),
                "no such item");
        }
        assertEquals(
            null,
            tile.settings()
                .fuelItem());
        assertTrue(
            new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.ADJUST_FUEL_KEEP, 0, 0, 3).applyTo(tile));
        assertEquals(
            11,
            tile.settings()
                .fuelKeep());
        assertTrue(
            new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.ADJUST_FUEL_KEEP, 0, 0, -100).applyTo(tile));
        assertEquals(
            ProcessingSettings.FUEL_KEEP_MIN,
            tile.settings()
                .fuelKeep());
        for (int i = 0; i < 12; i++) {
            new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.ADJUST_FUEL_KEEP, 0, 0, -1).applyTo(tile);
        }
        assertEquals(
            ProcessingSettings.FUEL_KEEP_MIN,
            tile.settings()
                .fuelKeep());
        assertTrue(
            new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.ADJUST_FUEL_FLUID, 0, 0, 1).applyTo(tile));
        assertEquals(
            1250,
            tile.settings()
                .fuelFluidKeep());

        assertFalse(new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.SET_SIDE, 99, north, 1).applyTo(tile));
        assertFalse(new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.SET_SIDE, items, 6, 1).applyTo(tile));
        assertFalse(
            new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.SET_SIDE, items, north, 99).applyTo(tile));
        assertFalse(new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.SIDES_AUTO, 99, 0, 0).applyTo(tile));
        assertFalse(
            new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.CYCLE_ALL_SIDES, -1, 0, 0).applyTo(tile));
    }

    @Test
    void sideRoutingFiltersSlotsByAccessibleFaceAndBlocksEmptySides() {
        SidedMachine machine = new SidedMachine();
        Item itemA = ProcessingTestSupport.item("route_a");
        Item itemB = ProcessingTestSupport.item("route_b");
        Item itemC = ProcessingTestSupport.item("route_c");
        machine.setInventorySlotContents(1, ProcessingTestSupport.stack(itemB, 3));
        machine.setInventorySlotContents(2, ProcessingTestSupport.stack(itemC, 4));

        InventoryMachineTarget target = new InventoryMachineTarget(
            machine,
            "sided",
            "any",
            machine,
            new int[] { 0, 1 },
            new int[0],
            new int[] { 1, 2 });
        target.routeItems(
            machine,
            new int[] { ForgeDirection.NORTH.ordinal() },
            new int[] { ForgeDirection.SOUTH.ordinal() },
            new int[0]);
        assertEquals(1, target.insertIngredient(ProcessingTestSupport.key(itemA), 1));
        assertEquals(
            0,
            target.insertIngredient(ProcessingTestSupport.key(itemB), 1),
            "slot 1 is not reachable from the north side so it is not an input slot");
        assertNotNull(machine.getStackInSlot(0));
        assertEquals(ProcessingTestSupport.key(itemA), ItemKey.of(machine.getStackInSlot(0)));
        Map<ItemKey, Integer> outputs = target.outputContents();
        assertEquals(1, outputs.size());
        assertEquals(Integer.valueOf(4), outputs.get(ProcessingTestSupport.key(itemC)));
        assertFalse(outputs.containsKey(ProcessingTestSupport.key(itemB)));
        assertEquals(0, target.takeOutput(ProcessingTestSupport.key(itemB), 1));
        assertEquals(2, target.takeOutput(ProcessingTestSupport.key(itemC), 2));
        assertEquals(2, machine.getStackInSlot(2).stackSize);

        InventoryMachineTarget off = new InventoryMachineTarget(
            machine,
            "off",
            "any",
            machine,
            new int[] { 0 },
            new int[0],
            new int[] { 2 });
        off.routeItems(null, new int[0], new int[0], new int[0]);
        assertEquals(0, off.insertIngredient(ProcessingTestSupport.key(itemA), 5));
        assertTrue(
            off.outputContents()
                .isEmpty());
        assertEquals(0, off.takeOutput(ProcessingTestSupport.key(itemC), 1));
        assertEquals(2, machine.getStackInSlot(2).stackSize, "blocked output stays in the machine");

        SidedMachine fuelMachine = new SidedMachine();
        InventoryMachineTarget fueled = new InventoryMachineTarget(
            fuelMachine,
            "fuel",
            "any",
            fuelMachine,
            new int[] { 0 },
            new int[0],
            new int[] { 2 }).fuelSlot(1);
        fueled.routeItems(
            fuelMachine,
            new int[] { ForgeDirection.NORTH.ordinal() },
            new int[] { ForgeDirection.SOUTH.ordinal() },
            new int[] { ForgeDirection.EAST.ordinal() });
        assertTrue(fueled.acceptsFuelItem(ProcessingTestSupport.key(itemA)));
        assertEquals(5, fueled.insertFuelItem(ProcessingTestSupport.key(itemA), 5));
        assertEquals(5, fueled.countFuelItems());
        assertFalse(
            fueled.acceptsFuelItem(ProcessingTestSupport.key(itemB)),
            "fuel slot already holds a different item and cannot accept another type");
        InventoryMachineTarget noFuelSide = new InventoryMachineTarget(
            fuelMachine,
            "nofuel",
            "any",
            fuelMachine,
            new int[] { 0 },
            new int[0],
            new int[] { 2 }).fuelSlot(1);
        noFuelSide.routeItems(
            fuelMachine,
            new int[] { ForgeDirection.NORTH.ordinal() },
            new int[] { ForgeDirection.SOUTH.ordinal() },
            new int[0]);
        assertFalse(noFuelSide.acceptsFuelItem(ProcessingTestSupport.key(itemA)));
        assertEquals(0, noFuelSide.insertFuelItem(ProcessingTestSupport.key(itemA), 1));
    }

    @Test
    void fluidRoutingUsesOnlyTheAllowedFaces() {
        SidedMachine machine = new SidedMachine();
        Fluid fluid = testFluid("scc_route_fluid");
        FluidKey key = fluidKey(fluid);
        InventoryMachineTarget target = new TestInventoryTarget(
            machine,
            "fluid",
            "any",
            machine,
            new int[] { 0 },
            new int[0],
            new int[] { 2 });
        target.routeFluids(new int[] { ForgeDirection.NORTH.ordinal() }, new int[] { ForgeDirection.SOUTH.ordinal() });
        assertTrue(target.acceptsFluids());
        assertEquals(100, target.insertFluid(key, 100));
        assertEquals(ForgeDirection.NORTH.ordinal(), machine.lastFillFace);
        assertEquals(0, target.takeOutputFluid(key, 50));
        assertEquals(ForgeDirection.SOUTH.ordinal(), machine.lastDrainFace);

        target.routeFluids(new int[0], new int[] { ForgeDirection.SOUTH.ordinal() });
        assertFalse(target.acceptsFluids());
        assertEquals(0, target.insertFluid(key, 10));
        assertEquals(0, target.countFluid(key));
        assertTrue(
            target.inputFluids()
                .isEmpty());
    }

    @Test
    void fuelTopUpUsesTheSupplyModuleAndNeverLosesItemsOrFluid() {
        Item coal = ProcessingTestSupport.item("fuel_coal");
        ItemKey coalKey = ProcessingTestSupport.key(coal);
        ProcessingTestSupport.TestStore items = new ProcessingTestSupport.TestStore();
        items.put(coal, 10);
        ProcessingTestSupport.FakeMachine machine = new ProcessingTestSupport.FakeMachine("fuel-fake", "any");
        machine.hasFuelSlot = true;
        ProcessingSettings settings = new ProcessingSettings();
        assertFalse(
            ProcessingFuel.topUp(machine, items, FluidStore.empty(), settings),
            "without the supply module nothing moves");
        assertEquals(10L, items.count(coalKey));
        assertEquals(0, machine.fuelCount);

        assertTrue(settings.installModule(ProcessingSettings.MODULE_SUPPLY));
        assertFalse(
            ProcessingFuel.topUp(machine, items, FluidStore.empty(), settings),
            "without a chosen fuel nothing is burnt");
        Item planks = ProcessingTestSupport.item("fuel_planks");
        items.put(planks, 64);
        settings.setFuelItem(coalKey);
        assertEquals(8, settings.fuelKeep());
        assertTrue(ProcessingFuel.topUp(machine, items, FluidStore.empty(), settings));
        assertEquals(8, machine.fuelCount);
        assertEquals(2L, items.count(coalKey));
        assertFalse(ProcessingFuel.topUp(machine, items, FluidStore.empty(), settings));
        assertEquals(8, machine.fuelCount);
        assertEquals(2L, items.count(coalKey));

        ProcessingTestSupport.FakeMachine small = new ProcessingTestSupport.FakeMachine("fuel-small", "any");
        small.hasFuelSlot = true;
        small.fuelCapacity = 3;
        ProcessingTestSupport.TestStore more = new ProcessingTestSupport.TestStore();
        more.put(coal, 5);
        assertTrue(ProcessingFuel.topUp(small, more, FluidStore.empty(), settings));
        assertEquals(3, small.fuelCount);
        assertEquals(2L, more.count(coalKey), "only what the machine accepts leaves the network");

        ProcessingTestSupport.FakeMachine refusing = new ProcessingTestSupport.FakeMachine("fuel-refusing", "any");
        refusing.hasFuelSlot = true;
        refusing.fuelRefuse = true;
        ProcessingTestSupport.TestStore untouched = new ProcessingTestSupport.TestStore();
        untouched.put(coal, 4);
        assertFalse(ProcessingFuel.topUp(refusing, untouched, FluidStore.empty(), settings));
        assertEquals(4L, untouched.count(coalKey));
        assertEquals(0, refusing.fuelCount);

        assertEquals(
            64L,
            items.count(ProcessingTestSupport.key(planks)),
            "planks burn too, but nobody chose them");
        settings.setFuelFluidKeep(600);
        Fluid fluid = testFluid("scc_fuel_fluid");
        FluidKey key = fluidKey(fluid);
        settings.setFuelFluid(key);
        assertEquals(null, settings.fuelItem(), "one fuel at a time");
        machine.hasFuelSlot = false;
        machine.acceptFluids = true;
        machine.fluids.put(key, 100);
        ProcessingTestSupport.TestFluidStore stored = new ProcessingTestSupport.TestFluidStore();
        stored.put(key, 1000);
        assertTrue(ProcessingFuel.topUp(machine, items, stored, settings));
        assertEquals(Integer.valueOf(600), machine.fluids.get(key));
        assertEquals(500L, stored.getAmount(key));
        assertFalse(ProcessingFuel.topUp(machine, items, stored, settings));
        assertEquals(Integer.valueOf(600), machine.fluids.get(key));
        assertEquals(500L, stored.getAmount(key));

        ProcessingTestSupport.FakeMachine capped = new ProcessingTestSupport.FakeMachine("fuel-capped", "any");
        capped.hasFuelSlot = true;
        capped.acceptFluids = true;
        capped.fluidCapacity = 300;
        capped.fluids.put(key, 100);
        ProcessingTestSupport.TestFluidStore cappedStore = new ProcessingTestSupport.TestFluidStore();
        cappedStore.put(key, 1000);
        assertTrue(ProcessingFuel.topUp(capped, items, cappedStore, settings));
        assertEquals(Integer.valueOf(300), capped.fluids.get(key));
        assertEquals(
            800L,
            cappedStore.getAmount(key),
            "unaccepted fluid goes back to the network: 100 + 1000 = 300 + 800");
        assertEquals(
            1100L,
            capped.fluids.get(key) + cappedStore.getAmount(key),
            "fluid is neither created nor destroyed");

        ProcessingTestSupport.FakeMachine emptyTank = new ProcessingTestSupport.FakeMachine("fuel-empty", "any");
        emptyTank.hasFuelSlot = true;
        emptyTank.acceptFluids = true;
        ProcessingTestSupport.TestFluidStore emptyStore = new ProcessingTestSupport.TestFluidStore();
        emptyStore.put(key, 500);
        assertTrue(ProcessingFuel.topUp(emptyTank, items, emptyStore, settings), "a chosen fluid fills an empty tank");
        assertEquals(0L, emptyStore.getAmount(key));
        assertEquals(Integer.valueOf(500), emptyTank.fluids.get(key));
    }

    /** Takes only whole packets, as a GregTech machine does. */
    private static final class Battery implements EnergyEndpoint {

        long stored;
        final long capacity;
        final long packet;

        Battery(long stored, long capacity, long packet) {
            this.stored = stored;
            this.capacity = capacity;
            this.packet = packet;
        }

        @Override
        public String id() {
            return "battery";
        }

        @Override
        public Kind kind() {
            return Kind.BATTERY;
        }

        @Override
        public long stored() {
            return stored;
        }

        @Override
        public long capacity() {
            return capacity;
        }

        @Override
        public long insert(long amount, boolean simulate) {
            long in = Math.min(amount, capacity - stored) / packet * packet;
            stored += simulate ? 0L : in;
            return in;
        }

        @Override
        public long extract(long amount, boolean simulate) {
            long out = Math.min(amount, stored);
            stored -= simulate ? 0L : out;
            return out;
        }
    }

    @Test
    void energyIsPaidExactlyAndNeverMadeUp() {
        Battery network = new Battery(1000L, 1000000L, 1L);
        Battery machine = new Battery(0L, 10000L, 1L);
        assertEquals(400L, ProcessingFuel.topUpEnergy(machine, network, 400L), "not faster than the tier");
        assertEquals(600L, network.stored);
        assertEquals(600L, ProcessingFuel.topUpEnergy(machine, network, Integer.MAX_VALUE));
        assertEquals(0L, ProcessingFuel.topUpEnergy(machine, network, 400L), "an empty network gives nothing");
        assertEquals(1000L, machine.stored);
        Battery full = new Battery(500L, 500L, 1L);
        assertEquals(0L, ProcessingFuel.topUpEnergy(full, machine, 400L));
        assertEquals(1000L, machine.stored);
        java.util.Random random = new java.util.Random(7L);
        for (int i = 0; i < 2000; i++) {
            Battery from = new Battery(random.nextInt(3000), 1000000L, 1L);
            Battery to = new Battery(random.nextInt(500), 500 + random.nextInt(4000), 1 + random.nextInt(130));
            long before = from.stored + to.stored;
            ProcessingFuel.topUpEnergy(to, from, 1 + random.nextInt(2000));
            assertEquals(before, from.stored + to.stored);
        }
    }

    @Test
    void wallBlocksExistInSixTiersWithoutReplacingTheFullBlockFamily() {
        BlockProcessingCalculator[] full = new BlockProcessingCalculator[SccTier.values().length];
        BlockWallProcessingCalculator[] wall = new BlockWallProcessingCalculator[SccTier.values().length];
        for (SccTier tier : SccTier.values()) {
            full[tier.ordinal()] = new BlockProcessingCalculator(tier);
            wall[tier.ordinal()] = new BlockWallProcessingCalculator(tier);
        }
        for (SccTier tier : SccTier.values()) {
            BlockProcessingCalculator fullBlock = full[tier.ordinal()];
            BlockWallProcessingCalculator wallBlock = wall[tier.ordinal()];
            assertSame(
                fullBlock,
                BlockProcessingCalculator.forTier(tier),
                "wall constructor must not overwrite full family");
            assertSame(wallBlock, BlockWallProcessingCalculator.forTier(tier));
            assertEquals(tier, wallBlock.tier());
            assertEquals(
                "wall_processing_calculator".equals(BlockWallProcessingCalculator.blockName(tier))
                    ? "wall_processing_calculator"
                    : "wall_processing_calculator_" + tier.id(),
                BlockWallProcessingCalculator.blockName(tier));
            assertEquals("tile." + BlockWallProcessingCalculator.blockName(tier), wallBlock.getUnlocalizedName());
            assertFalse(wallBlock.isOpaqueCube());
            assertFalse(wallBlock.renderAsNormalBlock());
            assertTrue(NetworkBlocks.isNetworkBlock(wallBlock));
            TileEntity tile = wallBlock.createNewTileEntity(null, 0);
            assertTrue(tile instanceof TileEntityProcessingCalculator);
            assertEquals(tier, ((TileEntityProcessingCalculator) tile).tier());
            try {
                java.lang.reflect.Method group = ControllerJoin.class.getDeclaredMethod("groupFor", Block.class);
                group.setAccessible(true);
                assertEquals(UpgradeGroup.PROCESSING, group.invoke(null, wallBlock));
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
            for (SccTier target : SccTier.values()) {
                assertSame(wall[target.ordinal()], wallBlock.upgradedBlock(target));
                assertSame(full[target.ordinal()], fullBlock.upgradedBlock(target));
            }
        }
        double[] north = BlockWallProcessingCalculator.panelBox(ForgeDirection.NORTH.ordinal());
        assertEquals(2.0D / 16.0D, north[0], 1.0E-9D);
        assertEquals(2.0D / 16.0D, north[1], 1.0E-9D);
        assertEquals(0.2D / 16.0D, north[2], 1.0E-9D);
        assertEquals(14.0D / 16.0D, north[3], 1.0E-9D);
        assertEquals(14.0D / 16.0D, north[4], 1.0E-9D);
        assertEquals(2.0D / 16.0D, north[5], 1.0E-9D);
        double[] east = BlockWallProcessingCalculator.panelBox(ForgeDirection.EAST.ordinal());
        assertFalse(Math.abs(north[0] - east[0]) < 1.0E-9D, "faces have their own panel boxes");
        assertEquals(
            12,
            ProcessingWallBootstrap.conversionRecipeNames()
                .size());
        assertTrue(
            ProcessingWallBootstrap.conversionRecipeNames()
                .contains("wall_processing_calculator"));
        assertTrue(
            ProcessingWallBootstrap.conversionRecipeNames()
                .contains("processing_calculator_from_wall"));
        assertTrue(
            ProcessingWallBootstrap.conversionRecipeNames()
                .contains("wall_processing_calculator_singularity"));

        BlockWallProcessingCalculator wallBlock = wall[SccTier.BASIC.ordinal()];
        ItemWallProcessingCalculator item = new ItemWallProcessingCalculator(wallBlock);
        @SuppressWarnings("unchecked")
        List<String> tooltip = new java.util.ArrayList<String>();
        item.addInformation(new ItemStack(item, 1), null, tooltip, false);
        assertFalse(tooltip.isEmpty());
        assertTrue(
            tooltip.get(0)
                .contains("wall_processing_calculator"));
    }

    private static final class TestInventoryTarget extends InventoryMachineTarget {

        TestInventoryTarget(Object host, String id, String machineType, net.minecraft.inventory.IInventory inventory,
            int[] inputs, int[] tools, int[] outputs) {
            super(host, id, machineType, inventory, inputs, tools, outputs);
        }

        @Override
        protected FluidStack fluidStack(FluidKey key, int amount) {
            return ProcessingTestSupport.fluidStack(key.getFluid(), amount);
        }
    }

    private static final class SidedMachine extends InventoryBasic implements ISidedInventory, IFluidHandler {

        int lastFillFace = -1;
        int lastDrainFace = -1;

        SidedMachine() {
            super("scc_sided", false, 3);
        }

        @Override
        public int[] getAccessibleSlotsFromSide(int side) {
            if (side == ForgeDirection.NORTH.ordinal()) {
                return new int[] { 0 };
            }
            if (side == ForgeDirection.EAST.ordinal()) {
                return new int[] { 1 };
            }
            if (side == ForgeDirection.SOUTH.ordinal()) {
                return new int[] { 2 };
            }
            return new int[0];
        }

        @Override
        public boolean canInsertItem(int slot, ItemStack stack, int side) {
            return side == ForgeDirection.NORTH.ordinal() && slot == 0
                || side == ForgeDirection.EAST.ordinal() && slot == 1;
        }

        @Override
        public boolean canExtractItem(int slot, ItemStack stack, int side) {
            return side == ForgeDirection.SOUTH.ordinal() && slot == 2
                || side == ForgeDirection.EAST.ordinal() && slot == 1;
        }

        @Override
        public boolean canFill(ForgeDirection from, Fluid fluid) {
            return true;
        }

        @Override
        public boolean canDrain(ForgeDirection from, Fluid fluid) {
            return true;
        }

        @Override
        public int fill(ForgeDirection from, FluidStack resource, boolean doFill) {
            lastFillFace = from == null ? -1 : from.ordinal();
            return resource == null ? 0 : resource.amount;
        }

        @Override
        public FluidStack drain(ForgeDirection from, FluidStack resource, boolean doDrain) {
            lastDrainFace = from == null ? -1 : from.ordinal();
            return null;
        }

        @Override
        public FluidStack drain(ForgeDirection from, int maxDrain, boolean doDrain) {
            lastDrainFace = from == null ? -1 : from.ordinal();
            return null;
        }

        @Override
        public FluidTankInfo[] getTankInfo(ForgeDirection from) {
            return new FluidTankInfo[0];
        }
    }

}
