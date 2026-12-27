package io.github.miguelsilvaporto.sccport.fluid;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidContainerItem;
import net.minecraftforge.fluids.IFluidHandler;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class FluidContainersTest {

    private static final Fluid WATER = new Fluid("test_container_water");
    private static final Fluid LAVA = new Fluid("test_container_lava");
    private static final FluidKey WATER_KEY = FluidKey.of(WATER, null);
    private static final FluidKey LAVA_KEY = FluidKey.of(LAVA, null);
    private static final FluidKey TAGGED_WATER = FluidKey.of(WATER, TestFluids.tag("container", 9));

    private static final class Fixture {

        final TestContainerRegistry registry;
        final FluidContainers.Env env;
        final Item emptyBucket;
        final Item waterBucket;
        final Item lavaBucket;
        final Item emptyCell;
        final Item waterCell;
        final Item filledPacket;
        final TestFluidContainerItem tankItem;

        Fixture() {
            Item sentinel = new Item().setMaxStackSize(16);
            registry = new TestContainerRegistry(sentinel);
            env = new FluidContainers.Env(TestFluids.FACTORY, registry);
            emptyBucket = new Item().setMaxStackSize(16);
            waterBucket = new Item().setMaxStackSize(1);
            lavaBucket = new Item().setMaxStackSize(1);
            emptyCell = new Item().setMaxStackSize(64);
            waterCell = new Item().setMaxStackSize(64);
            filledPacket = new Item().setMaxStackSize(1);
            registry.register(
                TestFluids.stack(WATER, 1000, null),
                new ItemStack(waterBucket, 1),
                new ItemStack(emptyBucket, 1));
            registry.register(
                TestFluids.stack(LAVA, 1000, null),
                new ItemStack(lavaBucket, 1),
                new ItemStack(emptyBucket, 1));
            registry.register(
                TestFluids.stack(WATER, 1000, null),
                new ItemStack(waterCell, 1),
                new ItemStack(emptyCell, 1));
            registry.register(TestFluids.stack(WATER, 1000, null), new ItemStack(filledPacket, 1), null);
            tankItem = new TestFluidContainerItem(WATER, 1000, true);
        }

        ItemStack emptyBucket() {
            return new ItemStack(emptyBucket, 1);
        }

        ItemStack waterBucket() {
            return new ItemStack(waterBucket, 1);
        }

        ItemStack emptyCell() {
            return new ItemStack(emptyCell, 1);
        }

        ItemStack waterCell() {
            return new ItemStack(waterCell, 1);
        }
    }

    private static long itemFluid(ItemStack stack, Fixture fixture) {
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return 0L;
        }
        long amount = 0L;
        if (stack.getItem() instanceof IFluidContainerItem) {
            FluidStack fluid = ((IFluidContainerItem) stack.getItem()).getFluid(stack);
            if (fluid != null && fluid.amount > 0) {
                amount = fluid.amount;
            }
        } else {
            FluidStack fluid = fixture.registry.getFluidForFilledItem(stack);
            if (fluid != null && fluid.amount > 0) {
                amount = fluid.amount;
            }
        }
        return amount * stack.stackSize;
    }

    private static long inventoryFluid(TestInventory inventory, Fixture fixture) {
        long total = 0L;
        for (int i = 0; i < inventory.getSizeInventory(); i++) {
            total += itemFluid(inventory.get(i), fixture);
        }
        return total;
    }

    private static FluidStack fluidIn(ItemStack stack) {
        if (stack == null || stack.getItem() == null || !(stack.getItem() instanceof IFluidContainerItem)) {
            return null;
        }
        return ((IFluidContainerItem) stack.getItem()).getFluid(stack);
    }

    @Test
    void registryBucketAndCellFillAndEmptyWithSimulationAgreement() {
        Fixture f = new Fixture();
        FakeFluidSide side = new FakeFluidSide();
        side.addTank(WATER_KEY, 3000L, 10000L);
        FluidNetwork network = new FluidNetwork();
        network.add(side);

        ItemStack emptyBucket = f.emptyBucket();
        FluidContainers.ContainerResult sim = FluidContainers
            .fillContainer(emptyBucket, network, WATER_KEY, 1000L, true, f.env);
        assertEquals(1000L, sim.getMoved());
        assertEquals(ItemKey.of(f.waterBucket()), ItemKey.of(sim.getContainer()));
        assertEquals(3000L, network.count(WATER_KEY));
        assertNull(fluidIn(emptyBucket));
        FluidContainers.ContainerResult real = FluidContainers
            .fillContainer(emptyBucket, network, WATER_KEY, 1000L, false, f.env);
        assertEquals(sim.getMoved(), real.getMoved());
        assertEquals(ItemKey.of(f.waterBucket()), ItemKey.of(real.getContainer()));
        assertEquals(2000L, network.count(WATER_KEY));
        assertNull(fluidIn(emptyBucket), "input stack must not be changed");

        FluidContainers.ContainerResult tooSmall = FluidContainers
            .fillContainer(f.emptyBucket(), network, WATER_KEY, 500L, false, f.env);
        assertEquals(0L, tooSmall.getMoved());
        assertEquals(ItemKey.of(f.emptyBucket()), ItemKey.of(tooSmall.getContainer()));
        assertEquals(2000L, network.count(WATER_KEY));

        FluidContainers.ContainerResult emptySim = FluidContainers
            .emptyContainer(f.waterBucket(), network, 1000L, true, f.env);
        FluidContainers.ContainerResult emptyReal = FluidContainers
            .emptyContainer(f.waterBucket(), network, 1000L, false, f.env);
        assertEquals(1000L, emptySim.getMoved());
        assertEquals(emptySim.getMoved(), emptyReal.getMoved());
        assertEquals(ItemKey.of(f.emptyBucket()), ItemKey.of(emptyReal.getContainer()));
        assertEquals(3000L, network.count(WATER_KEY));

        FluidContainers.ContainerResult cellFill = FluidContainers
            .fillContainer(f.emptyCell(), network, WATER_KEY, 1000L, false, f.env);
        assertEquals(1000L, cellFill.getMoved());
        assertEquals(ItemKey.of(f.waterCell()), ItemKey.of(cellFill.getContainer()));
        FluidContainers.ContainerResult cellEmpty = FluidContainers
            .emptyContainer(f.waterCell(), network, 1000L, false, f.env);
        assertEquals(1000L, cellEmpty.getMoved());
        assertEquals(ItemKey.of(f.emptyCell()), ItemKey.of(cellEmpty.getContainer()));

        side.addTank(TAGGED_WATER, 1000L, 1000L);
        assertEquals(
            0L,
            FluidContainers.fillContainer(f.emptyBucket(), network, TAGGED_WATER, 1000L, false, f.env)
                .getMoved());
        assertEquals(1000L, network.count(TAGGED_WATER));
        assertEquals(
            0L,
            FluidContainers
                .fillContainer(
                    f.emptyBucket(),
                    network,
                    FluidKey.of(WATER, TestFluids.tag("other", 1)),
                    1000L,
                    false,
                    f.env)
                .getMoved());
    }

    @Test
    void noEmptyContainerSentinelIsNotTurnedIntoABucket() {
        Fixture f = new Fixture();
        FakeFluidSide side = new FakeFluidSide();
        side.addTank(WATER_KEY, 500L, 500L);
        FluidNetwork network = new FluidNetwork();
        network.add(side);

        ItemStack packet = new ItemStack(f.filledPacket, 1);
        FluidContainers.ContainerResult result = FluidContainers.emptyContainer(packet, network, 1000L, false, f.env);
        assertEquals(0L, result.getMoved());
        assertEquals(ItemKey.of(packet), ItemKey.of(result.getContainer()));
        assertEquals(500L, network.count(WATER_KEY));
        assertEquals(
            0L,
            FluidContainers.emptyContainer(packet, network, 1000L, true, f.env)
                .getMoved());
    }

    @Test
    void tankItemWithPartialContentFillsAndEmptiesConservingFluid() {
        Fixture f = new Fixture();
        FakeFluidSide side = new FakeFluidSide();
        side.addTank(WATER_KEY, 5000L, 5000L);
        FluidNetwork network = new FluidNetwork();
        network.add(side);

        ItemStack emptyTank = new ItemStack(f.tankItem, 1);
        FluidContainers.ContainerResult fillSim = FluidContainers
            .fillContainer(emptyTank, network, WATER_KEY, 400L, true, f.env);
        assertEquals(400L, fillSim.getMoved());
        assertEquals(400, fluidIn(fillSim.getContainer()).amount);
        assertEquals(5000L, network.count(WATER_KEY));
        FluidContainers.ContainerResult fillReal = FluidContainers
            .fillContainer(emptyTank, network, WATER_KEY, 400L, false, f.env);
        assertEquals(fillSim.getMoved(), fillReal.getMoved());
        assertEquals(4600L, network.count(WATER_KEY));
        assertEquals(400, fluidIn(fillReal.getContainer()).amount);

        ItemStack partial = TestFluidContainerItem.filled(f.tankItem, WATER_KEY, 300);
        long beforeTotal = network.count(WATER_KEY) + itemFluid(partial, f);
        FluidContainers.ContainerResult partialSim = FluidContainers
            .fillContainer(partial, network, WATER_KEY, 500L, true, f.env);
        FluidContainers.ContainerResult partialReal = FluidContainers
            .fillContainer(partial, network, WATER_KEY, 500L, false, f.env);
        assertEquals(500L, partialSim.getMoved());
        assertEquals(partialSim.getMoved(), partialReal.getMoved());
        assertEquals(800, fluidIn(partialReal.getContainer()).amount);
        assertEquals(beforeTotal, network.count(WATER_KEY) + itemFluid(partialReal.getContainer(), f));

        long networkBeforeEmpty = network.count(WATER_KEY);
        FluidContainers.ContainerResult emptySim = FluidContainers
            .emptyContainer(partialReal.getContainer(), network, 500L, true, f.env);
        FluidContainers.ContainerResult emptyReal = FluidContainers
            .emptyContainer(partialReal.getContainer(), network, 500L, false, f.env);
        assertEquals(500L, emptySim.getMoved());
        assertEquals(emptySim.getMoved(), emptyReal.getMoved());
        assertEquals(300, fluidIn(emptyReal.getContainer()).amount);
        assertEquals(networkBeforeEmpty + 500L, network.count(WATER_KEY));

        FluidContainers.ContainerResult rest = FluidContainers
            .emptyContainer(emptyReal.getContainer(), network, 500L, false, f.env);
        assertEquals(300L, rest.getMoved());
        assertNull(fluidIn(rest.getContainer()));
        assertEquals(networkBeforeEmpty + 800L, network.count(WATER_KEY));

        FakeFluidSide shortSide = new FakeFluidSide();
        shortSide.addTank(WATER_KEY, 200L, 1000L);
        FluidNetwork shortNetwork = new FluidNetwork();
        shortNetwork.add(shortSide);
        FluidContainers.ContainerResult shortFillSim = FluidContainers
            .fillContainer(new ItemStack(f.tankItem, 1), shortNetwork, WATER_KEY, 1000L, true, f.env);
        FluidContainers.ContainerResult shortFill = FluidContainers
            .fillContainer(new ItemStack(f.tankItem, 1), shortNetwork, WATER_KEY, 1000L, false, f.env);
        assertEquals(200L, shortFillSim.getMoved());
        assertEquals(200L, shortFill.getMoved());
        assertEquals(200, fluidIn(shortFill.getContainer()).amount);
        assertEquals(0L, shortNetwork.count(WATER_KEY));

        FakeFluidSide nearlyFull = new FakeFluidSide();
        nearlyFull.addTank(WATER_KEY, 800L, 1000L);
        FluidNetwork fullNetwork = new FluidNetwork();
        fullNetwork.add(nearlyFull);
        ItemStack filled500 = TestFluidContainerItem.filled(f.tankItem, WATER_KEY, 500);
        FluidContainers.ContainerResult spaceSim = FluidContainers
            .emptyContainer(filled500, fullNetwork, 1000L, true, f.env);
        FluidContainers.ContainerResult spaceReal = FluidContainers
            .emptyContainer(filled500, fullNetwork, 1000L, false, f.env);
        assertEquals(200L, spaceSim.getMoved());
        assertEquals(200L, spaceReal.getMoved());
        assertEquals(300, fluidIn(spaceReal.getContainer()).amount);
        assertEquals(1000L, fullNetwork.count(WATER_KEY));
    }

    @Test
    void lyingAndThrowingTanksAndContainerItemsNeverLoseOrCreateFluid() {
        Fixture f = new Fixture();
        FakeFluidSide side = new FakeFluidSide();
        side.addTank(WATER_KEY, 500L, 1000L);
        side.fillClaim = FakeFluidSide.Claim.REQUEST;
        side.drainClaim = FakeFluidSide.Claim.REQUEST;
        FluidNetwork network = new FluidNetwork();
        network.add(side);

        long before = network.count(WATER_KEY);
        FluidContainers.ContainerResult fillSim = FluidContainers
            .fillContainer(new ItemStack(f.tankItem, 1), network, WATER_KEY, 1000L, true, f.env);
        FluidContainers.ContainerResult fillReal = FluidContainers
            .fillContainer(new ItemStack(f.tankItem, 1), network, WATER_KEY, 1000L, false, f.env);
        assertEquals(500L, fillSim.getMoved());
        assertEquals(fillSim.getMoved(), fillReal.getMoved());
        assertEquals(before, network.count(WATER_KEY) + itemFluid(fillReal.getContainer(), f));
        assertEquals(0L, network.count(WATER_KEY));

        side.fillClaim = FakeFluidSide.Claim.ZERO;
        side.drainClaim = FakeFluidSide.Claim.ZERO;
        side.tanks.get(0).amount = 0L;
        side.tanks.get(0).fluid = null;
        ItemStack filled300 = TestFluidContainerItem.filled(f.tankItem, WATER_KEY, 300);
        long totalBefore = network.count(WATER_KEY) + itemFluid(filled300, f);
        FluidContainers.ContainerResult emptySim = FluidContainers
            .emptyContainer(filled300, network, 1000L, true, f.env);
        FluidContainers.ContainerResult emptyReal = FluidContainers
            .emptyContainer(filled300, network, 1000L, false, f.env);
        assertEquals(300L, emptySim.getMoved());
        assertEquals(emptySim.getMoved(), emptyReal.getMoved());
        assertEquals(totalBefore, network.count(WATER_KEY) + itemFluid(emptyReal.getContainer(), f));
        assertEquals(300L, network.count(WATER_KEY));

        TestFluidContainerItem lieItem = new TestFluidContainerItem(WATER, 1000, true);
        lieItem.lieFillReturn = true;
        lieItem.lieDrainReturn = true;
        FakeFluidSide lieTank = new FakeFluidSide();
        lieTank.addTank(WATER_KEY, 400L, 1000L);
        FluidNetwork lieNetwork = new FluidNetwork();
        lieNetwork.add(lieTank);
        FluidContainers.ContainerResult lieFill = FluidContainers
            .fillContainer(new ItemStack(lieItem, 1), lieNetwork, WATER_KEY, 500L, false, f.env);
        assertEquals(400L, lieFill.getMoved());
        assertEquals(400, fluidIn(lieFill.getContainer()).amount);
        assertEquals(0L, lieNetwork.count(WATER_KEY));
        FluidContainers.ContainerResult lieEmpty = FluidContainers
            .emptyContainer(lieFill.getContainer(), lieNetwork, 500L, false, f.env);
        assertEquals(400L, lieEmpty.getMoved());
        assertEquals(400L, lieNetwork.count(WATER_KEY));
        assertNull(fluidIn(lieEmpty.getContainer()));

        TestFluidContainerItem extraItem = new TestFluidContainerItem(WATER, 1000, true);
        extraItem.extraOnFill = 200L;
        FakeFluidSide extraTank = new FakeFluidSide();
        extraTank.addTank(WATER_KEY, 1000L, 2000L);
        FluidNetwork extraNetwork = new FluidNetwork();
        extraNetwork.add(extraTank);
        FluidContainers.ContainerResult extraFill = FluidContainers
            .fillContainer(new ItemStack(extraItem, 1), extraNetwork, WATER_KEY, 100L, false, f.env);
        assertEquals(100L, extraFill.getMoved());
        assertEquals(100, fluidIn(extraFill.getContainer()).amount);
        assertEquals(900L, extraNetwork.count(WATER_KEY));
        assertEquals(1000L, extraNetwork.count(WATER_KEY) + itemFluid(extraFill.getContainer(), f));

        TestFluidContainerItem extraDrainItem = new TestFluidContainerItem(WATER, 1000, true);
        extraDrainItem.extraOnDrain = 200L;
        FakeFluidSide emptyTank = new FakeFluidSide();
        emptyTank.addTank(WATER_KEY, 0L, 1000L);
        FluidNetwork drainNetwork = new FluidNetwork();
        drainNetwork.add(emptyTank);
        ItemStack filled500 = TestFluidContainerItem.filled(extraDrainItem, WATER_KEY, 500);
        FluidContainers.ContainerResult extraDrain = FluidContainers
            .emptyContainer(filled500, drainNetwork, 200L, false, f.env);
        assertEquals(200L, extraDrain.getMoved());
        assertEquals(300, fluidIn(extraDrain.getContainer()).amount);
        assertEquals(200L, drainNetwork.count(WATER_KEY));
        assertEquals(500L, drainNetwork.count(WATER_KEY) + itemFluid(extraDrain.getContainer(), f));

        TestFluidContainerItem throwingItem = new TestFluidContainerItem(WATER, 1000, true);
        throwingItem.throwOnFill = true;
        FakeFluidSide throwTank = new FakeFluidSide();
        throwTank.addTank(WATER_KEY, 500L, 1000L);
        FluidNetwork throwNetwork = new FluidNetwork();
        throwNetwork.add(throwTank);
        FluidContainers.ContainerResult throwingFill = FluidContainers
            .fillContainer(new ItemStack(throwingItem, 1), throwNetwork, WATER_KEY, 500L, false, f.env);
        assertEquals(0L, throwingFill.getMoved());
        assertEquals(500L, throwNetwork.count(WATER_KEY));
        throwingItem.throwOnFill = false;
        throwingItem.throwOnDrain = true;
        ItemStack throwingFilled = TestFluidContainerItem.filled(throwingItem, WATER_KEY, 500);
        FluidContainers.ContainerResult throwingEmpty = FluidContainers
            .emptyContainer(throwingFilled, throwNetwork, 500L, false, f.env);
        assertEquals(0L, throwingEmpty.getMoved());
        assertEquals(500L, throwNetwork.count(WATER_KEY));

        FakeFluidSide extraTankFill = new FakeFluidSide();
        extraTankFill.addTank(WATER_KEY, 0L, 1000L);
        extraTankFill.extraOnFill = 100L;
        FluidNetwork extraTankNetwork = new FluidNetwork();
        extraTankNetwork.add(extraTankFill);
        FluidContainers.ContainerResult tankExtra = FluidContainers
            .emptyContainer(filled300, extraTankNetwork, 300L, false, f.env);
        assertEquals(300L, tankExtra.getMoved());
        assertEquals(300L, extraTankNetwork.count(WATER_KEY));
        assertEquals(300L, extraTankNetwork.count(WATER_KEY) + itemFluid(tankExtra.getContainer(), f));
    }

    @Test
    void inventoryFillsAndEmptiesStacksOfBucketsAndCells() {
        Fixture f = new Fixture();
        FakeFluidSide side = new FakeFluidSide();
        side.addTank(WATER_KEY, 5000L, 10000L);
        FluidNetwork network = new FluidNetwork();
        network.add(side);

        TestInventory threeBuckets = new TestInventory(3, 64);
        threeBuckets.put(0, f.emptyBucket())
            .put(1, f.emptyBucket())
            .put(2, f.emptyBucket());
        long beforeNetwork = network.count(WATER_KEY);
        long sim = FluidContainers.fillInventory(threeBuckets, network, WATER_KEY, 5000L, true, f.env);
        assertEquals(3000L, sim);
        assertEquals(beforeNetwork, network.count(WATER_KEY));
        assertEquals(0L, inventoryFluid(threeBuckets, f));
        long real = FluidContainers.fillInventory(threeBuckets, network, WATER_KEY, 5000L, false, f.env);
        assertEquals(sim, real);
        assertEquals(beforeNetwork - 3000L, network.count(WATER_KEY));
        for (int i = 0; i < 3; i++) {
            assertEquals(ItemKey.of(f.waterBucket()), ItemKey.of(threeBuckets.get(i)));
        }

        TestInventory stackedBuckets = new TestInventory(2, 64);
        ItemStack eightEmpty = new ItemStack(f.emptyBucket, 8);
        stackedBuckets.put(0, eightEmpty);
        long beforeStack = network.count(WATER_KEY);
        long stackSim = FluidContainers.fillInventory(stackedBuckets, network, WATER_KEY, 4000L, true, f.env);
        long stackReal = FluidContainers.fillInventory(stackedBuckets, network, WATER_KEY, 4000L, false, f.env);
        assertEquals(1000L, stackSim);
        assertEquals(stackSim, stackReal);
        assertEquals(7, stackedBuckets.get(0).stackSize);
        assertEquals(ItemKey.of(f.emptyBucket()), ItemKey.of(stackedBuckets.get(0)));
        assertEquals(ItemKey.of(f.waterBucket()), ItemKey.of(stackedBuckets.get(1)));
        assertEquals(beforeStack - 1000L, network.count(WATER_KEY));

        side.tanks.get(0).amount = 5000L;
        TestInventory cellStack = new TestInventory(2, 64);
        cellStack.put(0, new ItemStack(f.emptyCell, 10));
        long cellSim = FluidContainers.fillInventory(cellStack, network, WATER_KEY, 3000L, true, f.env);
        long cellReal = FluidContainers.fillInventory(cellStack, network, WATER_KEY, 3000L, false, f.env);
        assertEquals(3000L, cellSim);
        assertEquals(cellSim, cellReal);
        assertEquals(7, cellStack.get(0).stackSize);
        assertEquals(ItemKey.of(f.emptyCell()), ItemKey.of(cellStack.get(0)));
        assertEquals(3, cellStack.get(1).stackSize);
        assertEquals(ItemKey.of(f.waterCell()), ItemKey.of(cellStack.get(1)));

        TestInventory waterStack = new TestInventory(2, 64);
        waterStack.put(0, new ItemStack(f.waterBucket, 3));
        FakeFluidSide emptySide = new FakeFluidSide();
        emptySide.addTank(WATER_KEY, 0L, 5000L);
        FluidNetwork emptyNetwork = new FluidNetwork();
        emptyNetwork.add(emptySide);
        long emptySim = FluidContainers.emptyInventory(waterStack, emptyNetwork, 5000L, true, f.env);
        assertEquals(3000L, emptySim);
        assertEquals(0L, emptyNetwork.count(WATER_KEY));
        long emptyReal = FluidContainers.emptyInventory(waterStack, emptyNetwork, 5000L, false, f.env);
        assertEquals(emptySim, emptyReal);
        assertEquals(3000L, emptyNetwork.count(WATER_KEY));
        assertNull(waterStack.get(0));
        assertEquals(3, waterStack.get(1).stackSize);
        assertEquals(ItemKey.of(f.emptyBucket()), ItemKey.of(waterStack.get(1)));
    }

    @Test
    void inventoryDoesNotProduceUnplaceableResultsAndRollsBackFailures() {
        Fixture f = new Fixture();
        FakeFluidSide side = new FakeFluidSide();
        side.addTank(WATER_KEY, 1000L, 1000L);
        FluidNetwork network = new FluidNetwork();
        network.add(side);

        TestInventory oneSlot = new TestInventory(1, 64);
        oneSlot.put(0, new ItemStack(f.emptyBucket, 2));
        assertEquals(0L, FluidContainers.fillInventory(oneSlot, network, WATER_KEY, 1000L, true, f.env));
        assertEquals(0L, FluidContainers.fillInventory(oneSlot, network, WATER_KEY, 1000L, false, f.env));
        assertEquals(2, oneSlot.get(0).stackSize);
        assertEquals(ItemKey.of(f.emptyBucket()), ItemKey.of(oneSlot.get(0)));
        assertEquals(1000L, network.count(WATER_KEY));

        TestInventory blockedEmpty = new TestInventory(2, 64);
        blockedEmpty.put(0, new ItemStack(f.waterBucket, 2));
        blockedEmpty.put(1, new ItemStack(new Item(), 1));
        FakeFluidSide emptySide = new FakeFluidSide();
        emptySide.addTank(WATER_KEY, 0L, 1000L);
        FluidNetwork emptyNetwork = new FluidNetwork();
        emptyNetwork.add(emptySide);
        assertEquals(0L, FluidContainers.emptyInventory(blockedEmpty, emptyNetwork, 1000L, true, f.env));
        assertEquals(0L, FluidContainers.emptyInventory(blockedEmpty, emptyNetwork, 1000L, false, f.env));
        assertEquals(2, blockedEmpty.get(0).stackSize);
        assertEquals(0L, emptyNetwork.count(WATER_KEY));

        TestInventory failing = new TestInventory(2, 64);
        failing.put(0, new ItemStack(f.emptyBucket, 2));
        failing.put(1, null);
        failing.failSetSlot = 1;
        long moved = FluidContainers.fillInventory(failing, network, WATER_KEY, 1000L, false, f.env);
        assertEquals(0L, moved);
        assertEquals(2, failing.get(0).stackSize);
        assertEquals(ItemKey.of(f.emptyBucket()), ItemKey.of(failing.get(0)));
        assertNull(failing.get(1));
        assertEquals(1000L, network.count(WATER_KEY));

        TestInventory ignoring = new TestInventory(2, 64);
        ignoring.put(0, new ItemStack(f.emptyBucket, 2));
        ignoring.put(1, null);
        ignoring.ignoreSet = true;
        long ignored = FluidContainers.fillInventory(ignoring, network, WATER_KEY, 1000L, false, f.env);
        assertEquals(0L, ignored);
        assertEquals(2, ignoring.get(0).stackSize);
        assertEquals(ItemKey.of(f.emptyBucket()), ItemKey.of(ignoring.get(0)));
        assertNull(ignoring.get(1));
        assertEquals(1000L, network.count(WATER_KEY));
    }

    @Test
    void inventoryHandlesSharedTankSpaceAcrossMixedContainersAndPartialTankItems() {
        Fixture f = new Fixture();
        TestFluidContainerItem tank = new TestFluidContainerItem(WATER, 1000, true);
        TestInventory inventory = new TestInventory(2, 64);
        inventory.put(0, TestFluidContainerItem.filled(tank, WATER_KEY, 700));
        inventory.put(1, TestFluidContainerItem.filled(tank, WATER_KEY, 700));
        FakeFluidSide side = new FakeFluidSide();
        side.addTank(WATER_KEY, 0L, 1000L);
        FluidNetwork network = new FluidNetwork();
        network.add(side);
        long before = network.count(WATER_KEY) + inventoryFluid(inventory, f);
        assertEquals(1400L, before);
        long sim = FluidContainers.emptyInventory(inventory, network, 2000L, true, f.env);
        assertEquals(1000L, sim);
        assertEquals(0L, network.count(WATER_KEY));
        assertEquals(1400L, inventoryFluid(inventory, f));
        long real = FluidContainers.emptyInventory(inventory, network, 2000L, false, f.env);
        assertEquals(sim, real);
        assertEquals(1000L, network.count(WATER_KEY));
        assertEquals(400, fluidIn(inventory.get(1)).amount);
        assertNull(fluidIn(inventory.get(0)));
        assertEquals(before, network.count(WATER_KEY) + inventoryFluid(inventory, f));

        TestInventory filling = new TestInventory(2, 64);
        filling.put(0, new ItemStack(tank, 1));
        filling.put(1, new ItemStack(tank, 1));
        FakeFluidSide fillSide = new FakeFluidSide();
        fillSide.addTank(WATER_KEY, 1500L, 2000L);
        FluidNetwork fillNetwork = new FluidNetwork();
        fillNetwork.add(fillSide);
        long fillSim = FluidContainers.fillInventory(filling, fillNetwork, WATER_KEY, 2000L, true, f.env);
        assertEquals(1500L, fillSim);
        long fillReal = FluidContainers.fillInventory(filling, fillNetwork, WATER_KEY, 2000L, false, f.env);
        assertEquals(fillSim, fillReal);
        assertEquals(1000, fluidIn(filling.get(0)).amount);
        assertEquals(500, fluidIn(filling.get(1)).amount);
        assertEquals(0L, fillNetwork.count(WATER_KEY));
        assertEquals(1500L, fillNetwork.count(WATER_KEY) + inventoryFluid(filling, f));
    }

    @Test
    void nbtFluidsStayDistinctInContainers() {
        Fixture f = new Fixture();
        TestFluidContainerItem tank = new TestFluidContainerItem(WATER, 1000, true);
        FakeFluidSide side = new FakeFluidSide();
        side.addTank(TAGGED_WATER, 1000L, 2000L);
        FluidNetwork network = new FluidNetwork();
        network.add(side);

        ItemStack emptyTank = new ItemStack(tank, 1);
        FluidContainers.ContainerResult fill = FluidContainers
            .fillContainer(emptyTank, network, TAGGED_WATER, 300L, false, f.env);
        assertEquals(300L, fill.getMoved());
        FluidStack stored = fluidIn(fill.getContainer());
        assertNotNull(stored);
        assertEquals(300, stored.amount);
        assertEquals(TAGGED_WATER, FluidKey.of(stored));
        assertEquals(700L, network.count(TAGGED_WATER));
        assertEquals(0L, network.count(WATER_KEY));

        FluidContainers.ContainerResult wrong = FluidContainers
            .fillContainer(fill.getContainer(), network, WATER_KEY, 100L, false, f.env);
        assertEquals(0L, wrong.getMoved());
        assertEquals(700L, network.count(TAGGED_WATER));

        FluidContainers.ContainerResult empty = FluidContainers
            .emptyContainer(fill.getContainer(), network, 300L, false, f.env);
        assertEquals(300L, empty.getMoved());
        assertNull(fluidIn(empty.getContainer()));
        assertEquals(1000L, network.count(TAGGED_WATER));
    }

    @Test
    void forgeSideAdapterUsesTouchedSideAndHandlerIdentity() {
        FakeHandler handler = new FakeHandler();
        handler.addTank(ForgeDirection.NORTH, WATER_KEY, 300L, 1000L);
        ForgeFluidSide north = new ForgeFluidSide(handler, ForgeDirection.NORTH, TestFluids.FACTORY);
        ForgeFluidSide south = new ForgeFluidSide(handler, ForgeDirection.SOUTH, TestFluids.FACTORY);
        assertEquals(handler, north.identity());
        assertEquals(
            1,
            north.tanks()
                .size());
        assertEquals(ForgeDirection.NORTH, handler.lastInfoSide);
        assertFalse(south.canFill(WATER_KEY));
        FluidNetwork network = new FluidNetwork();
        assertTrue(network.add(north));
        assertFalse(network.add(south));
        assertEquals(1, network.size());
        assertEquals(
            Long.valueOf(300L),
            network.list()
                .get(WATER_KEY));
        assertEquals(300L, network.count(WATER_KEY));

        handler.blockFill = ForgeDirection.SOUTH;
        assertEquals(0L, south.fill(WATER_KEY, 10L, true));
        assertEquals(100L, network.fill(WATER_KEY, 100L, true));
        assertEquals(300L, network.count(WATER_KEY));
        assertEquals(100L, network.fill(WATER_KEY, 100L, false));
        assertEquals(400L, network.count(WATER_KEY));
        assertEquals(100L, network.drain(WATER_KEY, 100L, true));
        assertEquals(100L, network.drain(WATER_KEY, 100L, false));
        assertEquals(300L, network.count(WATER_KEY));
        assertEquals(ForgeDirection.NORTH, handler.lastFillSide);
        assertEquals(ForgeDirection.NORTH, handler.lastDrainSide);

        List<FluidStack> offered = new ArrayList<FluidStack>();
        offered.add(TestFluids.stack(WATER_KEY, 50));
        assertEquals(WATER_KEY, FluidKey.of(offered.get(0)));
        assertTrue(
            FluidKey.of(TestFluids.stack(WATER_KEY, 1))
                .matches(TestFluids.stack(WATER_KEY, 50)));
    }

    private static final class FakeHandler implements IFluidHandler {

        private final List<FluidKey> keys = new ArrayList<FluidKey>();
        private final List<Long> amounts = new ArrayList<Long>();
        private final List<Long> capacities = new ArrayList<Long>();
        ForgeDirection lastInfoSide;
        ForgeDirection lastFillSide;
        ForgeDirection lastDrainSide;
        ForgeDirection blockFill = ForgeDirection.UNKNOWN;

        void addTank(ForgeDirection side, FluidKey key, long amount, long capacity) {
            keys.add(key);
            amounts.add(Long.valueOf(amount));
            capacities.add(Long.valueOf(capacity));
        }

        @Override
        public int fill(ForgeDirection from, FluidStack resource, boolean doFill) {
            lastFillSide = from;
            if (from == blockFill || resource == null) {
                return 0;
            }
            FluidKey key = FluidKey.of(resource);
            long remaining = resource.amount;
            long total = 0L;
            for (int i = 0; i < keys.size() && remaining > 0L; i++) {
                FluidKey existing = keys.get(i);
                if (existing != null && !existing.equals(key)) {
                    continue;
                }
                long space = capacities.get(i)
                    .longValue()
                    - amounts.get(i)
                        .longValue();
                long add = Math.min(space, remaining);
                if (add > 0L && doFill) {
                    keys.set(i, key);
                    amounts.set(
                        i,
                        Long.valueOf(
                            amounts.get(i)
                                .longValue() + add));
                }
                if (add > 0L) {
                    remaining -= add;
                    total += add;
                }
            }
            return (int) total;
        }

        @Override
        public FluidStack drain(ForgeDirection from, FluidStack resource, boolean doDrain) {
            lastDrainSide = from;
            if (resource == null) {
                return null;
            }
            FluidKey key = FluidKey.of(resource);
            long removed = take(key, resource.amount, doDrain);
            return removed <= 0L ? null : TestFluids.stack(key, (int) removed);
        }

        @Override
        public FluidStack drain(ForgeDirection from, int maxDrain, boolean doDrain) {
            lastDrainSide = from;
            return null;
        }

        private long take(FluidKey key, long max, boolean doDrain) {
            long remaining = max;
            long total = 0L;
            for (int i = 0; i < keys.size() && remaining > 0L; i++) {
                if (keys.get(i) == null || !keys.get(i)
                    .equals(key)) {
                    continue;
                }
                long take = Math.min(
                    amounts.get(i)
                        .longValue(),
                    remaining);
                if (take > 0L && doDrain) {
                    amounts.set(
                        i,
                        Long.valueOf(
                            amounts.get(i)
                                .longValue() - take));
                }
                if (take > 0L) {
                    remaining -= take;
                    total += take;
                }
            }
            return total;
        }

        @Override
        public boolean canFill(ForgeDirection from, Fluid fluid) {
            return from != ForgeDirection.SOUTH;
        }

        @Override
        public boolean canDrain(ForgeDirection from, Fluid fluid) {
            return from != ForgeDirection.SOUTH;
        }

        @Override
        public FluidTankInfo[] getTankInfo(ForgeDirection from) {
            lastInfoSide = from;
            FluidTankInfo[] result = new FluidTankInfo[keys.size()];
            for (int i = 0; i < keys.size(); i++) {
                FluidKey key = keys.get(i);
                FluidStack fluid = key == null ? null
                    : TestFluids.stack(
                        key,
                        amounts.get(i)
                            .intValue());
                result[i] = new FluidTankInfo(
                    fluid,
                    capacities.get(i)
                        .intValue());
            }
            return result;
        }
    }
}
