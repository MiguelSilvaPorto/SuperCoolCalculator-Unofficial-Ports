package io.github.miguelsilvaporto.sccport.fluid;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidContainerItem;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class FluidRandomTest {

    private static final int STEPS = 1500;
    private static final long SEED = 0x5CC0FFEEL;

    private static final Fluid WATER = new Fluid("random_water");
    private static final Fluid LAVA = new Fluid("random_lava");
    private static final FluidKey WATER_KEY = FluidKey.of(WATER, null);
    private static final FluidKey TAGGED_WATER = FluidKey.of(WATER, TestFluids.tag("random", 1));
    private static final FluidKey LAVA_KEY = FluidKey.of(LAVA, null);
    private static final FluidKey TAGGED_LAVA = FluidKey.of(LAVA, TestFluids.tag("random", 2));

    private static final class World {

        final FluidKey[] keys = { WATER_KEY, TAGGED_WATER, LAVA_KEY, TAGGED_LAVA };
        final TestContainerRegistry registry;
        final FluidContainers.Env env;
        final Item emptyBucket;
        final Item waterBucket;
        final Item lavaBucket;
        final Item emptyCell;
        final Item waterCell;
        final Item lavaCell;
        final TestFluidContainerItem tank;
        final List<FakeFluidSide> sides = new ArrayList<FakeFluidSide>();
        final FluidNetwork network;
        int movedByDirectFill;
        int movedByDirectDrain;
        int movedByFillContainer;
        int movedByEmptyContainer;
        int movedByFillInventory;
        int movedByEmptyInventory;
        int listChecks;
        int lockChecks;
        int nonzeroMoves;

        World(long seed) {
            Item sentinel = new Item().setMaxStackSize(16);
            registry = new TestContainerRegistry(sentinel);
            env = new FluidContainers.Env(TestFluids.FACTORY, registry);
            emptyBucket = new Item().setMaxStackSize(16);
            waterBucket = new Item().setMaxStackSize(1);
            lavaBucket = new Item().setMaxStackSize(1);
            emptyCell = new Item().setMaxStackSize(64);
            waterCell = new Item().setMaxStackSize(64);
            lavaCell = new Item().setMaxStackSize(64);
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
            registry
                .register(TestFluids.stack(LAVA, 1000, null), new ItemStack(lavaCell, 1), new ItemStack(emptyCell, 1));
            tank = new TestFluidContainerItem(WATER, 1000, true);
            network = new FluidNetwork(3);

            FakeFluidSide regular = new FakeFluidSide();
            regular.addTank(WATER_KEY, 300L, 2000L);
            regular.addTank(LAVA_KEY, 100L, 1000L);
            sides.add(regular);
            network.add(regular);

            FakeFluidSide lyingClaims = new FakeFluidSide();
            lyingClaims.fillClaim = FakeFluidSide.Claim.REQUEST;
            lyingClaims.drainClaim = FakeFluidSide.Claim.ZERO;
            lyingClaims.addTank(TAGGED_WATER, 150L, 1500L);
            sides.add(lyingClaims);
            network.add(lyingClaims);

            FakeFluidSide throwingAfter = new FakeFluidSide();
            throwingAfter.throwAfterFill = true;
            throwingAfter.throwAfterDrain = true;
            throwingAfter.addTank(null, 0L, 1200L);
            sides.add(throwingAfter);
            network.add(throwingAfter);

            FakeFluidSide noTanks = new FakeFluidSide();
            noTanks.throwOnTanks = true;
            noTanks.typeName = "random-throwing-tanks";
            noTanks.addTank(null, 0L, 100L);
            sides.add(noTanks);
            network.add(noTanks);

            FakeFluidSide small = new FakeFluidSide();
            small.addTank(WATER_KEY, 0L, 500L);
            small.addTank(LAVA_KEY, 0L, 500L);
            sides.add(small);
            network.add(small);

            FakeFluidSide tagged = new FakeFluidSide();
            tagged.addTank(TAGGED_LAVA, 70L, 800L);
            sides.add(tagged);
            network.add(tagged);
        }

        void run() {
            Random random = new Random(SEED);
            for (int step = 0; step < STEPS; step++) {
                int action = random.nextInt(12);
                switch (action) {
                    case 0:
                    case 1:
                    case 2:
                        directFill(random);
                        break;
                    case 3:
                    case 4:
                        directDrain(random);
                        break;
                    case 5:
                        checkList(random);
                        break;
                    case 6:
                        checkLock(random);
                        break;
                    case 7:
                    case 8:
                        fillSingleContainer(random);
                        break;
                    case 9:
                        emptySingleContainer(random);
                        break;
                    case 10:
                        fillRandomInventory(random);
                        break;
                    default:
                        emptyRandomInventory(random);
                        break;
                }
                checkTanksSane();
            }
            assertTrue(movedByDirectFill > 0, "no direct fill moved");
            assertTrue(movedByDirectDrain > 0, "no direct drain moved");
            assertTrue(movedByFillContainer > 0, "no container fill moved");
            assertTrue(movedByEmptyContainer > 0, "no container empty moved");
            assertTrue(movedByFillInventory > 0, "no inventory fill moved");
            assertTrue(movedByEmptyInventory > 0, "no inventory empty moved");
            assertTrue(listChecks > 0, "no list checks");
            assertTrue(lockChecks > 0, "no lock checks");
            assertTrue(nonzeroMoves > 0, "no nonzero moves");
        }

        private void directFill(Random random) {
            FluidKey key = keys[random.nextInt(keys.length)];
            long amount = 1L + random.nextInt(2000);
            long before = physicalTotal();
            long simulated = network.fill(key, amount, true);
            assertEquals(before, physicalTotal(), "simulation changed tanks");
            long real = network.fill(key, amount, false);
            assertEquals(simulated, real);
            assertEquals(before + real, physicalTotal());
            assertTrue(real >= 0L && real <= amount);
            if (real > 0L) {
                movedByDirectFill++;
                nonzeroMoves++;
            }
        }

        private void directDrain(Random random) {
            FluidKey key = keys[random.nextInt(keys.length)];
            long amount = 1L + random.nextInt(2000);
            long before = physicalTotal();
            long simulated = network.drain(key, amount, true);
            assertEquals(before, physicalTotal(), "simulation changed tanks");
            long real = network.drain(key, amount, false);
            assertEquals(simulated, real);
            assertEquals(before - real, physicalTotal());
            assertTrue(real >= 0L && real <= amount);
            if (real > 0L) {
                movedByDirectDrain++;
                nonzeroMoves++;
            }
        }

        private void checkList(Random random) {
            Map<FluidKey, Long> expected = new LinkedHashMap<FluidKey, Long>();
            FluidKey locked = network.getLockedFluid();
            for (FakeFluidSide side : sides) {
                for (FakeFluidSide.Tank tank : side.tanks) {
                    if (tank.fluid == null || tank.amount <= 0L) {
                        continue;
                    }
                    if (locked != null && !locked.equals(tank.fluid)) {
                        continue;
                    }
                    Long current = expected.get(tank.fluid);
                    expected.put(tank.fluid, Long.valueOf((current == null ? 0L : current.longValue()) + tank.amount));
                }
            }
            assertEquals(expected, network.list());
            for (FluidKey key : keys) {
                assertEquals(
                    expected.containsKey(key) ? expected.get(key)
                        .longValue() : 0L,
                    network.count(key));
            }
            listChecks++;
        }

        private void checkLock(Random random) {
            if (random.nextBoolean()) {
                network.lockTo(keys[random.nextInt(keys.length)]);
            } else {
                network.clearLock();
            }
            checkList(random);
            lockChecks++;
        }

        private void fillSingleContainer(Random random) {
            FluidKey key = keys[random.nextInt(keys.length)];
            long limit = 1L + random.nextInt(1500);
            boolean inputFilled = random.nextInt(4) == 0;
            ItemStack input = randomContainer(random, inputFilled, 1);
            input.stackSize = 1;
            long beforePhysical = physicalTotal();
            long beforeTotal = beforePhysical + itemFluid(input);
            ItemKey beforeKey = ItemKey.of(input);

            FluidContainers.ContainerResult simulated = FluidContainers
                .fillContainer(input, network, key, limit, true, env);
            assertEquals(beforePhysical, physicalTotal(), "container simulation changed network");
            assertEquals(beforeKey, ItemKey.of(input), "container simulation changed input");

            FluidContainers.ContainerResult real = FluidContainers
                .fillContainer(input, network, key, limit, false, env);
            assertEquals(simulated.getMoved(), real.getMoved(), "container fill simulation/real disagree");
            assertEquals(beforeKey, ItemKey.of(input), "container fill changed input");
            assertTrue(real.getMoved() >= 0L && real.getMoved() <= limit);
            assertEquals(beforeTotal, physicalTotal() + itemFluid(real.getContainer()));
            if (real.getMoved() > 0L) {
                movedByFillContainer++;
                nonzeroMoves++;
            }
        }

        private void emptySingleContainer(Random random) {
            long limit = 1L + random.nextInt(1500);
            ItemStack input = randomContainer(random, true, 1);
            input.stackSize = 1;
            long beforePhysical = physicalTotal();
            long beforeTotal = beforePhysical + itemFluid(input);
            ItemKey beforeKey = ItemKey.of(input);

            FluidContainers.ContainerResult simulated = FluidContainers
                .emptyContainer(input, network, limit, true, env);
            assertEquals(beforePhysical, physicalTotal(), "container simulation changed network");
            assertEquals(beforeKey, ItemKey.of(input), "container simulation changed input");

            FluidContainers.ContainerResult real = FluidContainers.emptyContainer(input, network, limit, false, env);
            assertEquals(simulated.getMoved(), real.getMoved(), "container empty simulation/real disagree");
            assertEquals(beforeKey, ItemKey.of(input), "container empty changed input");
            assertTrue(real.getMoved() >= 0L && real.getMoved() <= limit);
            assertEquals(beforeTotal, physicalTotal() + itemFluid(real.getContainer()));
            if (real.getMoved() > 0L) {
                movedByEmptyContainer++;
                nonzeroMoves++;
            }
        }

        private void fillRandomInventory(Random random) {
            TestInventory inventory = randomInventory(random);
            FluidKey key = keys[random.nextInt(keys.length)];
            long limit = 1L + random.nextInt(3000);
            long beforePhysical = physicalTotal();
            long beforeInventory = inventoryFluid(inventory);
            ItemStack[] beforeSlots = inventory.snapshot();

            long simulated = FluidContainers.fillInventory(inventory, network, key, limit, true, env);
            assertEquals(beforePhysical, physicalTotal(), "inventory simulation changed network");
            assertInventoryEquals(beforeSlots, inventory);
            long real = FluidContainers.fillInventory(inventory, network, key, limit, false, env);
            assertEquals(simulated, real, "inventory fill simulation/real disagree");
            assertTrue(real >= 0L && real <= limit);
            assertEquals(beforePhysical + beforeInventory, physicalTotal() + inventoryFluid(inventory));
            if (real > 0L) {
                movedByFillInventory++;
                nonzeroMoves++;
            }
        }

        private void emptyRandomInventory(Random random) {
            TestInventory inventory = randomInventory(random);
            long limit = 1L + random.nextInt(3000);
            long beforePhysical = physicalTotal();
            long beforeInventory = inventoryFluid(inventory);
            ItemStack[] beforeSlots = inventory.snapshot();

            long simulated = FluidContainers.emptyInventory(inventory, network, limit, true, env);
            assertEquals(beforePhysical, physicalTotal(), "inventory simulation changed network");
            assertInventoryEquals(beforeSlots, inventory);
            long real = FluidContainers.emptyInventory(inventory, network, limit, false, env);
            assertEquals(simulated, real, "inventory empty simulation/real disagree");
            assertTrue(real >= 0L && real <= limit);
            assertEquals(beforePhysical + beforeInventory, physicalTotal() + inventoryFluid(inventory));
            if (real > 0L) {
                movedByEmptyInventory++;
                nonzeroMoves++;
            }
        }

        private TestInventory randomInventory(Random random) {
            int size = 1 + random.nextInt(4);
            TestInventory inventory = new TestInventory(size, 64);
            for (int slot = 0; slot < size; slot++) {
                if (random.nextInt(5) == 0) {
                    continue;
                }
                boolean filled = random.nextInt(3) == 0;
                int count = 1 + random.nextInt(3);
                inventory.put(slot, randomContainer(random, filled, count));
            }
            return inventory;
        }

        private ItemStack randomContainer(Random random, boolean filled, int count) {
            int choice = random.nextInt(filled ? 6 : 5);
            ItemStack stack;
            int actualCount = count;
            if (filled) {
                switch (choice) {
                    case 0:
                        stack = new ItemStack(waterBucket, 1);
                        actualCount = 1;
                        break;
                    case 1:
                        stack = new ItemStack(lavaBucket, 1);
                        actualCount = 1;
                        break;
                    case 2:
                        stack = new ItemStack(waterCell, 1);
                        break;
                    case 3:
                        stack = new ItemStack(lavaCell, 1);
                        break;
                    default:
                        stack = TestFluidContainerItem
                            .filled(tank, keys[random.nextInt(keys.length)], 1 + random.nextInt(900));
                        actualCount = 1;
                        break;
                }
            } else {
                switch (choice) {
                    case 0:
                    case 1:
                        stack = new ItemStack(emptyBucket, 1);
                        actualCount = Math.min(actualCount, 16);
                        break;
                    case 2:
                    case 3:
                        stack = new ItemStack(emptyCell, 1);
                        actualCount = Math.min(actualCount, 64);
                        break;
                    default:
                        stack = new ItemStack(tank, 1);
                        actualCount = 1;
                        break;
                }
            }
            stack.stackSize = Math.max(1, actualCount);
            return stack;
        }

        private long physicalTotal() {
            long total = 0L;
            for (FakeFluidSide side : sides) {
                total += side.total();
            }
            return total;
        }

        private long itemFluid(ItemStack stack) {
            if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
                return 0L;
            }
            long amount = 0L;
            if (stack.getItem() instanceof IFluidContainerItem) {
                FluidStack fluid = ((IFluidContainerItem) stack.getItem()).getFluid(stack);
                if (fluid != null) {
                    amount = Math.max(0, fluid.amount);
                }
            } else {
                FluidStack fluid = registry.getFluidForFilledItem(stack);
                if (fluid != null) {
                    amount = Math.max(0, fluid.amount);
                }
            }
            return amount * stack.stackSize;
        }

        private long inventoryFluid(TestInventory inventory) {
            long total = 0L;
            for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
                total += itemFluid(inventory.get(slot));
            }
            return total;
        }

        private void assertInventoryEquals(ItemStack[] before, TestInventory inventory) {
            assertEquals(before.length, inventory.getSizeInventory());
            for (int slot = 0; slot < before.length; slot++) {
                ItemStack old = before[slot];
                ItemStack now = inventory.get(slot);
                if (old == null) {
                    assertTrue(now == null || now.stackSize <= 0);
                } else {
                    assertEquals(old.stackSize, now.stackSize);
                    assertEquals(ItemKey.of(old), ItemKey.of(now));
                }
            }
        }

        private void checkTanksSane() {
            for (FakeFluidSide side : sides) {
                for (FakeFluidSide.Tank tank : side.tanks) {
                    assertTrue(tank.amount >= 0L, "negative amount");
                    assertTrue(tank.amount <= tank.capacity, "over capacity");
                }
            }
        }
    }

    @Test
    void fifteenHundredRandomStepsConserveFluid() {
        World world = new World(SEED);
        world.run();
    }
}
