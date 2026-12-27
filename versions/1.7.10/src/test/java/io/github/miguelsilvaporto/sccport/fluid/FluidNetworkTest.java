package io.github.miguelsilvaporto.sccport.fluid;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.fluid.FakeFluidSide.Claim;

class FluidNetworkTest {

    private static final Fluid WATER = new Fluid("test_water");
    private static final Fluid LAVA = new Fluid("test_lava");
    private static final FluidKey WATER_KEY = FluidKey.of(WATER, null);
    private static final FluidKey LAVA_KEY = FluidKey.of(LAVA, null);
    private static final FluidKey TAGGED_WATER = FluidKey.of(WATER, TestFluids.tag("kind", 7));
    private static final FluidKey OTHER_TAGGED_WATER = FluidKey.of(WATER, TestFluids.tag("kind", 8));

    @Test
    void listsCountsFillsAndDrainsAcrossTanks() {
        FakeFluidSide first = new FakeFluidSide();
        first.addTank(WATER_KEY, 300L, 1000L);
        FakeFluidSide second = new FakeFluidSide();
        second.addTank(WATER_KEY, 100L, 500L);
        second.addTank(LAVA_KEY, 200L, 500L);
        FluidNetwork network = new FluidNetwork();
        assertTrue(network.add(first));
        assertTrue(network.add(second));
        assertEquals(2, network.size());

        Map<FluidKey, Long> listed = network.list();
        assertEquals(2, listed.size());
        assertEquals(Long.valueOf(400L), listed.get(WATER_KEY));
        assertEquals(Long.valueOf(200L), listed.get(LAVA_KEY));
        assertEquals(400L, network.count(WATER_KEY));
        assertEquals(200L, network.count(LAVA_KEY));
        assertEquals(0L, network.count(TAGGED_WATER));

        long simulatedFill = network.fill(WATER_KEY, 500L, true);
        long fill = network.fill(WATER_KEY, 500L, false);
        assertEquals(simulatedFill, fill);
        assertEquals(500L, fill);
        assertEquals(900L, network.count(WATER_KEY));
        assertEquals(200L, second.total(LAVA_KEY));

        long simulatedDrain = network.drain(WATER_KEY, 600L, true);
        long drained = network.drain(WATER_KEY, 600L, false);
        assertEquals(simulatedDrain, drained);
        assertEquals(600L, drained);
        assertEquals(300L, network.count(WATER_KEY));
        assertEquals(200L, network.count(LAVA_KEY));
        assertEquals(200L, second.total(LAVA_KEY));

        assertEquals(0L, network.fill(TAGGED_WATER, 100L, false));
        assertEquals(0L, network.drain(TAGGED_WATER, 100L, false));
    }

    @Test
    void lockToFluidAndNbtFluidsAreDistinct() {
        FakeFluidSide side = new FakeFluidSide();
        side.addTank(WATER_KEY, 500L, 1000L);
        side.addTank(TAGGED_WATER, 300L, 1000L);
        side.addTank(OTHER_TAGGED_WATER, 50L, 1000L);
        side.addTank(LAVA_KEY, 200L, 1000L);
        FluidNetwork network = new FluidNetwork();
        network.add(side);

        assertEquals(
            4,
            network.list()
                .size());
        assertEquals(500L, network.count(WATER_KEY));
        assertEquals(300L, network.count(TAGGED_WATER));
        assertEquals(50L, network.count(OTHER_TAGGED_WATER));
        assertFalse(
            FluidKey.of(WATER, null)
                .equals(FluidKey.of(WATER, new NBTTagCompound())));

        assertEquals(300L, network.drain(TAGGED_WATER, 300L, true));
        assertEquals(300L, network.drain(TAGGED_WATER, 300L, false));
        assertEquals(0L, network.count(TAGGED_WATER));
        assertEquals(50L, network.count(OTHER_TAGGED_WATER));
        assertEquals(500L, network.count(WATER_KEY));

        network.lockTo(TAGGED_WATER);
        assertEquals(0L, network.count(WATER_KEY));
        assertEquals(0L, network.count(OTHER_TAGGED_WATER));
        assertEquals(0L, network.fill(WATER_KEY, 10L, false));
        assertEquals(0L, network.drain(LAVA_KEY, 10L, false));
        assertEquals(0L, network.drain(TAGGED_WATER, 10L, true));

        network.clearLock();
        assertEquals(
            750L,
            network.count(WATER_KEY) + network.count(TAGGED_WATER)
                + network.count(OTHER_TAGGED_WATER)
                + network.count(LAVA_KEY));
        network.lockTo(WATER_KEY);
        Map<FluidKey, Long> lockedList = network.list();
        assertEquals(1, lockedList.size());
        assertEquals(Long.valueOf(500L), lockedList.get(WATER_KEY));
        network.clearLock();

        FluidNode node = new FluidNode(side);
        node.lockTo(OTHER_TAGGED_WATER);
        assertEquals(0L, node.count(TAGGED_WATER));
        assertEquals(50L, node.count(OTHER_TAGGED_WATER));
        assertEquals(0L, node.fill(WATER_KEY, 10L, false));
        assertEquals(50L, node.drain(OTHER_TAGGED_WATER, 50L, false));
        node.clearLock();
        FluidKey current = node.lockToCurrent();
        assertEquals(WATER_KEY, current);
        assertEquals(WATER_KEY, node.getLockedFluid());
        node.lockTo(null);
        assertNull(node.getLockedFluid());
    }

    @Test
    void sameTankReachedTwiceCountsOnce() {
        Object masterIdentity = new Object();
        FakeFluidSide firstConnector = new FakeFluidSide().identity(masterIdentity);
        firstConnector.addTank(WATER_KEY, 1000L, 1000L);
        FakeFluidSide secondConnector = new FakeFluidSide().identity(masterIdentity);
        secondConnector.addTank(WATER_KEY, 1000L, 1000L);
        FluidNetwork network = new FluidNetwork();
        assertTrue(network.add(firstConnector));
        assertFalse(network.add(secondConnector));
        assertFalse(network.add(firstConnector));
        assertEquals(1, network.size());
        assertEquals(1000L, network.count(WATER_KEY));
        assertEquals(
            Long.valueOf(1000L),
            network.list()
                .get(WATER_KEY));

        assertEquals(400L, network.drain(WATER_KEY, 400L, true));
        assertEquals(400L, network.drain(WATER_KEY, 400L, false));
        assertEquals(600L, network.count(WATER_KEY));
        assertEquals(600L, firstConnector.total(WATER_KEY));
        assertEquals(1000L, secondConnector.total(WATER_KEY));

        FakeFluidSide other = new FakeFluidSide();
        other.addTank(WATER_KEY, 600L, 1000L);
        network.add(other);
        assertEquals(2, network.size());
        assertEquals(1200L, network.count(WATER_KEY));
    }

    @Test
    void simulationMatchesRealForHonestAndLyingReturnTanks() {
        FakeFluidSide side = new FakeFluidSide();
        side.addTank(null, 0L, 1000L);
        side.fillClaim = Claim.REQUEST;
        side.drainClaim = Claim.REQUEST;
        FluidNetwork network = new FluidNetwork();
        network.add(side);

        long simulated = network.fill(WATER_KEY, 300L, true);
        assertEquals(0, side.fillCalls);
        long real = network.fill(WATER_KEY, 300L, false);
        assertEquals(simulated, real);
        assertEquals(300L, real);
        assertEquals(300L, side.total(WATER_KEY));

        simulated = network.fill(WATER_KEY, 200L, true);
        real = network.fill(WATER_KEY, 200L, false);
        assertEquals(simulated, real);
        assertEquals(200L, real);
        assertEquals(500L, side.total(WATER_KEY));

        side.fillClaim = Claim.ZERO;
        side.drainClaim = Claim.ZERO;
        simulated = network.drain(WATER_KEY, 150L, true);
        real = network.drain(WATER_KEY, 150L, false);
        assertEquals(simulated, real);
        assertEquals(150L, real);
        assertEquals(350L, side.total(WATER_KEY));

        side.mutateOnSimulate = true;
        long before = side.total(WATER_KEY);
        long simOnly = network.drain(WATER_KEY, 50L, true);
        assertEquals(50L, simOnly);
        assertEquals(before, side.total(WATER_KEY));
        assertEquals(0, side.simulateFillCalls);
        assertEquals(0, side.simulateDrainCalls);
        long realOnly = network.drain(WATER_KEY, 50L, false);
        assertEquals(simOnly, realOnly);
        assertEquals(before - 50L, side.total(WATER_KEY));
        assertEquals(0, side.simulateFillCalls);
        assertEquals(0, side.simulateDrainCalls);
    }

    @Test
    void tankAddingExtraFluidIsRolledBackAndNotCreated() {
        FakeFluidSide side = new FakeFluidSide();
        side.addTank(null, 0L, 1000L);
        side.extraOnFill = 100L;
        FluidNetwork network = new FluidNetwork();
        network.add(side);

        assertEquals(50L, network.fill(WATER_KEY, 50L, true));
        assertEquals(50L, network.fill(WATER_KEY, 50L, false));
        assertEquals(50L, network.count(WATER_KEY));
        assertEquals(50L, side.total(WATER_KEY));

        side.extraOnFill = 0L;
        side.extraOnDrain = 100L;
        assertEquals(450L, network.fill(WATER_KEY, 450L, false));
        assertEquals(500L, network.count(WATER_KEY));
        long simulated = network.drain(WATER_KEY, 100L, true);
        long real = network.drain(WATER_KEY, 100L, false);
        assertEquals(100L, simulated);
        assertEquals(100L, real);
        assertEquals(400L, network.count(WATER_KEY));
        assertEquals(400L, side.total(WATER_KEY));
    }

    @Test
    void throwingTanksDoNotStopOthersAndConservationHolds() {
        FakeFluidSide beforeThrow = new FakeFluidSide();
        beforeThrow.addTank(null, 0L, 1000L);
        beforeThrow.throwBeforeFill = true;
        FakeFluidSide afterThrow = new FakeFluidSide();
        afterThrow.addTank(null, 0L, 1000L);
        afterThrow.throwAfterFill = true;
        FakeFluidSide good = new FakeFluidSide();
        good.addTank(null, 0L, 1000L);
        FluidNetwork network = new FluidNetwork();
        network.add(beforeThrow, null, 30);
        network.add(afterThrow, null, 20);
        network.add(good, null, 10);

        long simulated = network.fill(WATER_KEY, 900L, true);
        long real = network.fill(WATER_KEY, 900L, false);
        assertEquals(900L, simulated);
        assertEquals(900L, real);
        assertEquals(0L, beforeThrow.total(WATER_KEY));
        assertEquals(900L, afterThrow.total(WATER_KEY));
        assertEquals(0L, good.total(WATER_KEY));
        assertEquals(900L, network.count(WATER_KEY));

        beforeThrow.throwBeforeFill = false;
        afterThrow.throwAfterFill = false;
        beforeThrow.throwBeforeDrain = true;
        afterThrow.throwAfterDrain = true;
        good.throwBeforeDrain = false;
        long drainedSim = network.drain(WATER_KEY, 900L, true);
        long drained = network.drain(WATER_KEY, 900L, false);
        assertEquals(900L, drainedSim);
        assertEquals(900L, drained);
        assertEquals(0L, beforeThrow.total(WATER_KEY) + afterThrow.total(WATER_KEY) + good.total(WATER_KEY));
        assertEquals(0L, network.count(WATER_KEY));

        FakeFluidSide badTanks = new FakeFluidSide().typeName("bad-tanks-test");
        badTanks.throwOnTanks = true;
        FakeFluidSide other = new FakeFluidSide();
        other.addTank(WATER_KEY, 700L, 1000L);
        FluidNetwork second = new FluidNetwork();
        second.add(badTanks);
        second.add(other);
        assertEquals(
            Long.valueOf(700L),
            second.list()
                .get(WATER_KEY));
        assertEquals(700L, second.count(WATER_KEY));
        assertEquals(200L, second.fill(WATER_KEY, 200L, false));
        assertEquals(100L, second.drain(WATER_KEY, 100L, false));
        assertEquals(800L, second.count(WATER_KEY));
        assertEquals(800L, other.total(WATER_KEY));
        assertEquals(1, FluidFailures.logCount("bad-tanks-test"));

        FakeFluidSide throwingFill = new FakeFluidSide();
        throwingFill.addTank(WATER_KEY, 0L, 1000L);
        throwingFill.throwBeforeFill = true;
        FluidNetwork fillFailure = new FluidNetwork();
        fillFailure.add(throwingFill);
        assertEquals(0L, fillFailure.fill(WATER_KEY, 500L, false));
        assertEquals(0L, throwingFill.total(WATER_KEY));

        FakeFluidSide throwingDrain = new FakeFluidSide();
        throwingDrain.addTank(WATER_KEY, 500L, 1000L);
        throwingDrain.throwBeforeDrain = true;
        FluidNetwork drainFailure = new FluidNetwork();
        drainFailure.add(throwingDrain);
        assertEquals(0L, drainFailure.drain(WATER_KEY, 500L, false));
        assertEquals(500L, throwingDrain.total(WATER_KEY));
    }

    @Test
    void tankFillingUpInTheMiddleReportsWhatReallyChanged() {
        FakeFluidSide side = new FakeFluidSide();
        side.addTank(null, 0L, 1000L);
        FluidNetwork network = new FluidNetwork();
        network.add(side);

        assertEquals(800L, network.fill(WATER_KEY, 800L, true));
        side.tanks.get(0).fluid = WATER_KEY;
        side.tanks.get(0).amount = 700L;
        long real = network.fill(WATER_KEY, 800L, false);
        assertEquals(300L, real);
        assertEquals(1000L, side.total(WATER_KEY));
        assertEquals(1000L, network.count(WATER_KEY));

        side.tanks.get(0).amount = 500L;
        long drainSim = network.drain(WATER_KEY, 500L, true);
        side.tanks.get(0).amount = 80L;
        long drainReal = network.drain(WATER_KEY, 500L, false);
        assertEquals(500L, drainSim);
        assertEquals(80L, drainReal);
        assertEquals(0L, side.total(WATER_KEY));
    }

    @Test
    void restrictedEmptyTankOnlyAcceptsItsFluid() {
        FakeFluidSide side = new FakeFluidSide();
        side.addTank(WATER_KEY, 0L, 1000L);
        FluidNetwork network = new FluidNetwork();
        network.add(side);

        assertTrue(
            network.list()
                .isEmpty());
        assertEquals(0L, network.count(WATER_KEY));
        assertEquals(0L, network.fill(LAVA_KEY, 100L, true));
        assertEquals(0L, network.fill(LAVA_KEY, 100L, false));
        assertEquals(0L, side.total(LAVA_KEY));
        assertEquals(100L, network.fill(WATER_KEY, 100L, true));
        assertEquals(100L, network.fill(WATER_KEY, 100L, false));
        assertEquals(100L, side.total(WATER_KEY));
    }

    @Test
    void reportedCapacityLiesStillReturnWhatReallyChanged() {
        FakeFluidSide side = new FakeFluidSide();
        side.addTank(null, 0L, 500L, 1000L);
        FluidNetwork network = new FluidNetwork();
        network.add(side);

        assertEquals(800L, network.fill(WATER_KEY, 800L, true));
        assertEquals(500L, network.fill(WATER_KEY, 800L, false));
        assertEquals(500L, side.total(WATER_KEY));
        assertEquals(500L, network.count(WATER_KEY));
        assertEquals(500L, network.drain(WATER_KEY, 800L, false));
        assertEquals(0L, side.total(WATER_KEY));
    }

    @Test
    void priorityOrderControlsFillAndDrain() {
        FakeFluidSide low = new FakeFluidSide();
        low.addTank(null, 0L, 1000L);
        FakeFluidSide high = new FakeFluidSide();
        high.addTank(null, 0L, 1000L);
        FluidNetwork network = new FluidNetwork();
        network.add(low, "low", 0);
        network.add(high, "high", 10);

        assertEquals(500L, network.fill(WATER_KEY, 500L, false));
        assertEquals(500L, high.total(WATER_KEY));
        assertEquals(0L, low.total(WATER_KEY));

        high.tanks.get(0).amount = 600L;
        low.tanks.get(0).fluid = WATER_KEY;
        low.tanks.get(0).amount = 600L;
        assertEquals(300L, network.drain(WATER_KEY, 300L, false));
        assertEquals(300L, high.total(WATER_KEY));
        assertEquals(600L, low.total(WATER_KEY));
    }

    @Test
    void workLimitBoundsCallsWithThousandTanksAndMakesProgress() {
        int count = 1000;
        FakeFluidSide[] sides = new FakeFluidSide[count];
        FluidNetwork network = new FluidNetwork();
        for (int i = 0; i < count; i++) {
            FakeFluidSide side = new FakeFluidSide();
            side.addTank(WATER_KEY, 10L, 10L);
            sides[i] = side;
            assertTrue(network.add(side));
        }
        assertEquals(FluidNetwork.DEFAULT_WORK_LIMIT, network.getWorkLimit());

        long simulated = network.drain(WATER_KEY, 100000L, true);
        assertEquals(FluidNetwork.DEFAULT_WORK_LIMIT * 10L, simulated);
        assertEquals(0, sumDrainCalls(sides));
        assertEquals(0, sumSimulateDrainCalls(sides));
        assertEquals(FluidNetwork.DEFAULT_WORK_LIMIT, sumTankCalls(sides));

        long totalDrained = 0L;
        for (int call = 0; call < 16; call++) {
            long beforeDrain = sumDrainCalls(sides);
            long accepted = network.drain(WATER_KEY, 100000L, false);
            long callDrainCalls = sumDrainCalls(sides) - beforeDrain;
            assertTrue(callDrainCalls <= FluidNetwork.DEFAULT_WORK_LIMIT);
            assertTrue(accepted <= FluidNetwork.DEFAULT_WORK_LIMIT * 10L);
            totalDrained += accepted;
        }
        assertEquals(10000L, totalDrained);
        assertEquals(count, sumDrainCalls(sides));
        assertEquals(0L, sumSimulateDrainCalls(sides));
        assertTrue(sumTankCalls(sides) <= 16 * 2 * FluidNetwork.DEFAULT_WORK_LIMIT + FluidNetwork.DEFAULT_WORK_LIMIT);
        assertEquals(0L, network.count(WATER_KEY));

        int tanksBeforeList = sumTankCalls(sides);
        Map<FluidKey, Long> emptyList = network.list();
        assertTrue(emptyList.isEmpty());
        assertEquals(count, sumTankCalls(sides) - tanksBeforeList);

        int fillBefore = sumFillCalls(sides);
        long simulatedFill = network.fill(WATER_KEY, 100000L, true);
        assertEquals(FluidNetwork.DEFAULT_WORK_LIMIT * 10L, simulatedFill);
        assertEquals(fillBefore, sumFillCalls(sides), "simulation must not call the real side fill");
        long totalFilled = 0L;
        for (int call = 0; call < 16; call++) {
            long before = sumFillCalls(sides);
            long accepted = network.fill(WATER_KEY, 100000L, false);
            assertTrue(sumFillCalls(sides) - before <= FluidNetwork.DEFAULT_WORK_LIMIT);
            totalFilled += accepted;
        }
        assertEquals(10000L, totalFilled);
        assertEquals(count, sumFillCalls(sides) - fillBefore);
        assertEquals(10000L, network.count(WATER_KEY));
    }

    @Test
    void adapterAlsoImplementsTheCraftFluidStoreWithNbtKeys() {
        FakeFluidSide side = new FakeFluidSide();
        side.addTank(TAGGED_WATER, 700L, 1000L);
        side.addTank(WATER_KEY, 300L, 1000L);
        FluidNetwork network = new FluidNetwork();
        network.add(side);
        io.github.miguelsilvaporto.sccport.craft.FluidStore store = new FluidStoreAdapter(network);
        io.github.miguelsilvaporto.sccport.craft.FluidKey tagged = io.github.miguelsilvaporto.sccport.craft.FluidKey
            .of(WATER, TestFluids.tag("kind", 7));
        io.github.miguelsilvaporto.sccport.craft.FluidKey plain = io.github.miguelsilvaporto.sccport.craft.FluidKey
            .of(WATER, null);
        assertEquals(700L, store.getAmount(tagged));
        assertEquals(300L, store.getAmount(plain));
        assertEquals(200L, store.drain(tagged, 200L, true));
        assertEquals(200L, store.drain(tagged, 200L, false));
        assertEquals(500L, store.getAmount(tagged));
        assertEquals(100L, store.fill(tagged, 100L, false));
        assertEquals(600L, store.getAmount(tagged));
        assertEquals(0L, store.getAmount(null));
    }

    @Test
    void smallCustomWorkLimitAndAdapterForAutocrafting() {
        FakeFluidSide side = new FakeFluidSide();
        side.addTank(WATER_KEY, 0L, 1000L);
        side.addTank(TAGGED_WATER, 0L, 1000L);
        side.addTank(LAVA_KEY, 0L, 1000L);
        FluidNetwork network = new FluidNetwork(2);
        network.add(side);

        FluidStoreAdapter adapter = new FluidStoreAdapter(network);
        assertEquals(0L, adapter.getAmount(WATER_KEY));
        assertEquals(200L, adapter.fill(WATER_KEY, 200L, true));
        assertEquals(0L, adapter.getAmount(WATER_KEY));
        assertEquals(200L, adapter.fill(WATER_KEY, 200L, false));
        assertEquals(200L, adapter.getAmount(WATER_KEY));
        assertEquals(100L, adapter.drain(WATER_KEY, 100L, true));
        assertEquals(200L, adapter.getAmount(WATER_KEY));
        assertEquals(100L, adapter.drain(WATER_KEY, 100L, false));
        assertEquals(100L, adapter.getAmount(WATER_KEY));

        FluidKey filled = network.lockToCurrent();
        assertNotNull(filled);
        assertEquals(WATER_KEY, filled);
        assertEquals(100L, adapter.getAmount(WATER_KEY));
        assertEquals(0L, adapter.getAmount(TAGGED_WATER));
        assertEquals(0L, adapter.fill(TAGGED_WATER, 10L, false));
        network.clearLock();
        assertEquals(10L, adapter.fill(TAGGED_WATER, 10L, false));
        assertEquals(10L, adapter.getAmount(TAGGED_WATER));
        assertEquals(0L, adapter.getAmount(LAVA_KEY));
    }

    private static int sumDrainCalls(FakeFluidSide[] sides) {
        int total = 0;
        for (FakeFluidSide side : sides) {
            total += side.drainCalls;
        }
        return total;
    }

    private static int sumSimulateDrainCalls(FakeFluidSide[] sides) {
        int total = 0;
        for (FakeFluidSide side : sides) {
            total += side.simulateDrainCalls;
        }
        return total;
    }

    private static int sumFillCalls(FakeFluidSide[] sides) {
        int total = 0;
        for (FakeFluidSide side : sides) {
            total += side.fillCalls;
        }
        return total;
    }

    private static int sumTankCalls(FakeFluidSide[] sides) {
        int total = 0;
        for (FakeFluidSide side : sides) {
            total += side.tanksCalls;
        }
        return total;
    }

    @Test
    void fluidThatOnlyGoesInIsNotShown() {
        FakeFluidSide vat = new FakeFluidSide();
        vat.addTank(WATER_KEY, 3000L, 8000L);
        vat.allowDrain = false;
        FluidNetwork network = new FluidNetwork();
        network.add(vat);
        assertTrue(
            network.list()
                .isEmpty());
        assertEquals(0L, network.count(WATER_KEY));
        assertEquals(0L, vat.simulateDrainCalls);
        assertEquals(500L, network.fill(WATER_KEY, 500L, false));
        assertEquals(3500L, vat.total(WATER_KEY));
    }

    @Test
    void endlessTankGivesButOnlyWhatItSays() {
        FluidSide endless = new FluidSide() {

            @Override
            public Object identity() {
                return this;
            }

            @Override
            public String typeName() {
                return "endless";
            }

            @Override
            public java.util.List<TankState> tanks() {
                return java.util.Collections
                    .singletonList(new TankState(WATER_KEY, Integer.MAX_VALUE, Integer.MAX_VALUE));
            }

            @Override
            public boolean canFill(FluidKey fluid) {
                return true;
            }

            @Override
            public boolean canDrain(FluidKey fluid) {
                return true;
            }

            @Override
            public long fill(FluidKey fluid, long amount, boolean simulate) {
                return amount;
            }

            @Override
            public long drain(FluidKey fluid, long amount, boolean simulate) {
                return Math.min(amount, 1000L);
            }
        };
        FluidNetwork network = new FluidNetwork();
        network.add(endless);
        assertEquals(1000L, network.drain(WATER_KEY, 1000L, false));
        assertEquals(1000L, network.drain(WATER_KEY, 5000L, false));

        FakeFluidSide liar = new FakeFluidSide();
        liar.addTank(LAVA_KEY, 0L, 1000L);
        liar.drainClaim = Claim.REQUEST;
        FluidNetwork other = new FluidNetwork();
        other.add(liar);
        assertEquals(0L, other.drain(LAVA_KEY, 1000L, false));
    }
}
