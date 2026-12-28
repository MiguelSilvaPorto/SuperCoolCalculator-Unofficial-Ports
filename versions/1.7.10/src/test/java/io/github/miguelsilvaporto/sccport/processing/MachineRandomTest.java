package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.fluidStack;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;

import org.junit.jupiter.api.Test;

import foreign.test.DistributorTestBlocks;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.BlockStorageConnector;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageConnector;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.distributor.DistributorTestWorld;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/**
 * Orders, cancelling, idle Pull and Drain on machines of several slot layouts, with restarts, reloaded chunks and
 * broken machines in between. Every item and every drop of fluid is counted after every tick, and what the player
 * put into a machine has to stay exactly where it is.
 */
class MachineRandomTest {

    private static final int SEEDS = 400;
    private static final int TICKS = 160;
    private static final int FLUID_PER_RUN = 100;

    static {
        try {
            TileEntity.addMapping(TileEntityProcessingCalculator.class, "scc_test_processing_calculator");
        } catch (IllegalArgumentException alreadyMapped) {
            // Another test class registered the first mapping.
        }
    }

    private static final Item ORE = item("random_ore");
    private static final Item PLATE = item("random_plate");
    private static final Item PRODUCT = item("random_product");
    private static final Item OWN = item("random_own");
    private static final Item GEM = item("random_gem");
    private static final Fluid FLUID = new Fluid("scc_random_test_fluid");
    private static final FluidKey FLUID_KEY = FluidKey.of(FLUID, null);

    private static final TaughtRecipe PRESS = new TaughtRecipe(
        "press",
        TaughtRecipe.ANY_MACHINE,
        key(PLATE),
        1,
        Collections.singletonList(new RecipeIngredient(key(ORE), 1, false)),
        null,
        null,
        Collections.singletonList(new RecipeFluid(FLUID_KEY, FLUID_PER_RUN)),
        false);

    /** One product and eight plates give four products. */
    private static final CraftRecipe TABLE = table();

    private static CraftRecipe table() {
        FluidNames.nameOf(FLUID);
        List<Ingredient> ingredients = new ArrayList<Ingredient>();
        ingredients.add(Ingredient.of(stack(PRODUCT, 1)));
        for (int i = 0; i < 8; i++) {
            ingredients.add(Ingredient.of(stack(PLATE, 1)));
        }
        return CraftRecipe.of(stack(PRODUCT, 4), ingredients);
    }

    /** What an item is worth, so that no recipe changes the sum: 8 + 8 * 3 = 4 * 8. */
    private static long worth(Item item) {
        return item == PRODUCT ? 8L : item == ORE || item == PLATE ? 3L : 0L;
    }

    private static final class Tank extends TileEntity implements IFluidHandler {

        int capacity;
        int amount;

        @Override
        public int fill(ForgeDirection from, FluidStack resource, boolean doFill) {
            if (resource == null || resource.getFluid() != FLUID) {
                return 0;
            }
            int taken = Math.min(resource.amount, capacity - amount);
            if (doFill) {
                amount += taken;
            }
            return taken;
        }

        @Override
        public FluidStack drain(ForgeDirection from, FluidStack resource, boolean doDrain) {
            return resource == null || resource.getFluid() != FLUID ? null : drain(from, resource.amount, doDrain);
        }

        @Override
        public FluidStack drain(ForgeDirection from, int maxDrain, boolean doDrain) {
            int taken = Math.min(maxDrain, amount);
            if (taken <= 0) {
                return null;
            }
            if (doDrain) {
                amount -= taken;
            }
            return fluidStack(FLUID, taken);
        }

        @Override
        public boolean canFill(ForgeDirection from, Fluid fluid) {
            return fluid == FLUID;
        }

        @Override
        public boolean canDrain(ForgeDirection from, Fluid fluid) {
            return fluid == FLUID;
        }

        @Override
        public FluidTankInfo[] getTankInfo(ForgeDirection from) {
            return new FluidTankInfo[] {
                new FluidTankInfo(amount <= 0 ? null : fluidStack(FLUID, amount), capacity) };
        }
    }

    /** The network's fluids. Forge's fluid registry needs a started game, so this takes the place of its tanks. */
    private static final class NetworkTank implements FluidStore {

        final Tank tank;

        NetworkTank(Tank tank) {
            this.tank = tank;
        }

        @Override
        public long getAmount(FluidKey fluid) {
            return FLUID_KEY.equals(fluid) ? tank.amount : 0L;
        }

        @Override
        public long drain(FluidKey fluid, long amount, boolean simulate) {
            int taken = (int) Math.min(amount, getAmount(fluid));
            tank.amount -= simulate ? 0 : taken;
            return taken;
        }

        @Override
        public long fill(FluidKey fluid, long amount, boolean simulate) {
            int taken = FLUID_KEY.equals(fluid) ? (int) Math.min(amount, tank.capacity - tank.amount) : 0;
            tank.amount += simulate ? 0 : taken;
            return taken;
        }
    }

    /** Presses ore into plates; some take the ore out of the slot at the start, others at the end. */
    private static final class Press extends SidedTestMachine implements IFluidHandler {

        final Tank tank = new Tank();
        final boolean takesAtStart;
        int left = -1;
        int inside;

        Press(boolean takesAtStart, Slot... kinds) {
            super(kinds);
            this.takesAtStart = takesAtStart;
            tank.capacity = 1000;
            accept(ORE, OWN);
        }

        Press copy() {
            Press copy = new Press(takesAtStart, kinds);
            System.arraycopy(faces, 0, copy.faces, 0, 6);
            copy.throwsOnNull = throwsOnNull;
            for (int i = 0; i < slots.length; i++) {
                copy.slots[i] = slots[i] == null ? null : slots[i].copy();
            }
            copy.left = left;
            copy.inside = inside;
            copy.tank.amount = tank.amount;
            return copy;
        }

        private int slotOf(Slot kind, Item content) {
            for (int i = 0; i < slots.length; i++) {
                if (kinds[i] == kind && (content == null || slots[i] != null && slots[i].getItem() == content)) {
                    return i;
                }
            }
            return -1;
        }

        /** Returns the fluid made. */
        int work(Random random) {
            if (left > 0) {
                left--;
                return 0;
            }
            int input = slotOf(Slot.INPUT, ORE);
            int output = slotOf(Slot.OUTPUT, null);
            boolean room = slots[output] == null
                || slots[output].getItem() == PLATE && slots[output].stackSize < 64;
            if (!room || tank.amount + FLUID_PER_RUN > tank.capacity) {
                return 0;
            }
            if (left < 0) {
                if (input >= 0) {
                    left = random.nextInt(4);
                    if (takesAtStart) {
                        decrStackSize(input, 1);
                        inside = 1;
                    }
                }
                return 0;
            }
            left = -1;
            if (inside == 0) {
                if (input < 0) {
                    return 0;
                }
                decrStackSize(input, 1);
            }
            inside = 0;
            if (slots[output] == null) {
                slots[output] = stack(PLATE, 1);
            } else {
                slots[output].stackSize++;
            }
            tank.amount += FLUID_PER_RUN;
            return FLUID_PER_RUN;
        }

        @Override
        public int fill(ForgeDirection from, FluidStack resource, boolean doFill) {
            return 0;
        }

        @Override
        public FluidStack drain(ForgeDirection from, FluidStack resource, boolean doDrain) {
            return tank.drain(from, resource, doDrain);
        }

        @Override
        public FluidStack drain(ForgeDirection from, int maxDrain, boolean doDrain) {
            return tank.drain(from, maxDrain, doDrain);
        }

        @Override
        public boolean canFill(ForgeDirection from, Fluid fluid) {
            return false;
        }

        @Override
        public boolean canDrain(ForgeDirection from, Fluid fluid) {
            return true;
        }

        @Override
        public FluidTankInfo[] getTankInfo(ForgeDirection from) {
            return tank.getTankInfo(from);
        }
    }

    /** A furnace that always has a fire. */
    private static final class Furnace extends TileEntityFurnace {

        @Override
        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            return slot == 0;
        }

        void work() {
            ItemStack in = getStackInSlot(0);
            ItemStack out = getStackInSlot(2);
            if (in == null || in.getItem() != ORE
                || out != null && (out.getItem() != PLATE || out.stackSize >= 64)) {
                return;
            }
            decrStackSize(0, 1);
            setInventorySlotContents(2, stack(PLATE, out == null ? 1 : out.stackSize + 1));
        }
    }

    /** What the player left in a machine. */
    private static final class Own {

        final int machine;
        final int slot;
        final Item item;
        final int count;

        Own(int machine, int slot, Item item, int count) {
            this.machine = machine;
            this.slot = slot;
            this.item = item;
            this.count = count;
        }
    }

    private static final class Totals {

        long pressed;
        long finished;
        long cancelled;
        long failed;
        long pulled;
        long drained;
        long broken;
        long restarts;
        long own;
    }

    private static final class Run {

        final int seed;
        final Random random;
        final Totals totals;
        final DistributorTestWorld world = DistributorTestWorld.create();
        final SidedTestMachine storage = new SidedTestMachine(openSlots(18));
        final Tank tank = new Tank();
        final FluidStore fluids = new NetworkTank(tank);
        final TileEntity[] machines = new TileEntity[3];
        final TileEntityProcessingCalculator[] calculators = new TileEntityProcessingCalculator[4];
        final List<Own> owns = new ArrayList<Own>();
        long ground;
        long groundFluid;
        long made;
        long worth;

        Run(int seed, Totals totals) {
            this.seed = seed;
            this.random = new Random(seed * 7919L + 17L);
            this.totals = totals;
        }

        private static SidedTestMachine.Slot[] openSlots(int size) {
            SidedTestMachine.Slot[] kinds = new SidedTestMachine.Slot[size];
            java.util.Arrays.fill(kinds, SidedTestMachine.Slot.INPUT);
            return kinds;
        }

        void put(int machine, TileEntity tile) {
            machines[machine] = tile;
            world.putTile(2 * machine + 1, 64, 5, DistributorTestBlocks.STONE, 0, tile);
        }

        void calculator(int index, NBTTagCompound saved) {
            TileEntityProcessingCalculator tile = new TileEntityProcessingCalculator(SccTier.BASIC);
            boolean above = index == 3;
            int facing = (above ? ForgeDirection.DOWN : ForgeDirection.EAST).ordinal();
            int x = above ? 1 : 2 * index;
            int y = above ? 65 : 64;
            if (saved != null) {
                tile.readFromNBT(saved);
            }
            world.putTile(
                x,
                y,
                5,
                new BlockProcessingCalculator(SccTier.BASIC),
                BlockProcessingCalculator.metadata(facing, false),
                tile);
            tile.engine()
                .setFluidStore(fluids);
            calculators[index] = tile;
        }

        TileEntity newMachine(int index) {
            int layout = random.nextInt(6);
            SidedTestMachine.Slot in = SidedTestMachine.Slot.INPUT;
            SidedTestMachine.Slot out = SidedTestMachine.Slot.OUTPUT;
            SidedTestMachine.Slot closed = SidedTestMachine.Slot.CLOSED;
            boolean start = random.nextBoolean();
            if (layout == 4) {
                Furnace furnace = new Furnace();
                own(furnace, index, 1, GEM, 1 + random.nextInt(9));
                if (random.nextInt(5) == 0) {
                    own(furnace, index, 0, OWN, 1 + random.nextInt(9));
                }
                return furnace;
            }
            if (layout == 5) {
                IdlePullWorldTest.Crate crate = new IdlePullWorldTest.Crate();
                int used = random.nextInt(9);
                for (int i = 0; i <= used; i++) {
                    own(crate, index, 8 - i, OWN, 1 + random.nextInt(64));
                }
                return crate;
            }
            Press press;
            if (layout == 0) {
                press = new Press(start, in, out);
            } else if (layout == 1) {
                press = new Press(start, in, in, out, closed);
            } else if (layout == 2) {
                press = new Press(start, in, out, closed);
                for (int face = 0; face < 6; face++) {
                    press.faces[face] = new int[] { 2 };
                }
                press.faces[ForgeDirection.UP.ordinal()] = new int[] { 0 };
                press.faces[ForgeDirection.DOWN.ordinal()] = new int[] { 1 };
            } else {
                press = new Press(start, out, in, in, closed);
                press.throwsOnNull = true;
            }
            for (int slot = 0; slot < press.kinds.length; slot++) {
                if (press.kinds[slot] == closed) {
                    own(press, index, slot, GEM, 1);
                } else if (press.kinds[slot] == in && random.nextInt(6) == 0) {
                    own(press, index, slot, OWN, 1 + random.nextInt(20));
                }
            }
            return press;
        }

        void own(IInventory tile, int machine, int slot, Item item, int count) {
            tile.setInventorySlotContents(slot, stack(item, count));
            owns.add(new Own(machine, slot, item, count));
            totals.own++;
        }

        void build() {
            world.emptySavedData();
            world.loadChunk(-1, 0);
            world.loadChunk(0, -1);
            storage.accept(ORE, PLATE, PRODUCT, OWN, GEM);
            storage.slots[0] = stack(ORE, 64);
            storage.slots[1] = stack(ORE, 1 + random.nextInt(64));
            storage.slots[2] = stack(PRODUCT, 1 + random.nextInt(3));
            if (random.nextInt(4) == 0) {
                // hardly any room: results have to wait where they are
                for (int slot = 4; slot < storage.slots.length; slot++) {
                    storage.slots[slot] = stack(GEM, 64);
                }
            }
            tank.capacity = random.nextInt(4) == 0 ? 250 : 100000;
            int south = ForgeDirection.SOUTH.ordinal();
            world.putTile(0, 64, 7, DistributorTestBlocks.STONE, 0, storage);
            world.putTile(0, 64, 6, new BlockStorageConnector(), south, new TileEntityStorageConnector(south));
            for (int x = 1; x < 6; x++) {
                world.putBlock(x, 64, 6, new BlockCable(), BlockCable.META_CABLE);
            }
            world.putBlock(1, 65, 6, new BlockCable(), BlockCable.META_CABLE);
            for (int i = 0; i < 3; i++) {
                put(i, newMachine(i));
            }
            for (int i = 0; i < 4; i++) {
                calculator(i, null);
                ProcessingSettings settings = calculators[i].settings();
                boolean crate = machines[i % 3] instanceof IdlePullWorldTest.Crate;
                if (random.nextInt(5) == 0) {
                    settings.setAutoPull(false);
                } else if (!crate && random.nextBoolean()) {
                    settings.setAutoPull(true);
                }
                settings.setAutoDrain(random.nextBoolean());
                settings.setBatchMultiplier(1 + random.nextInt(4));
                settings.setPriority(random.nextInt(3));
            }
            worth = worthNow();
        }

        long worthOf(Map<ItemKey, Long> items) {
            long sum = 0L;
            for (Map.Entry<ItemKey, Long> entry : items.entrySet()) {
                sum += worth(
                    entry.getKey()
                        .getItem())
                    * entry.getValue();
            }
            return sum;
        }

        long worthOf(IInventory inventory) {
            long sum = 0L;
            for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
                ItemStack stack = inventory.getStackInSlot(slot);
                if (stack != null) {
                    assertTrue(stack.stackSize > 0 && stack.stackSize <= 64, "seed " + seed + " stack " + stack);
                    sum += worth(stack.getItem()) * stack.stackSize;
                }
            }
            return sum;
        }

        long worthNow() {
            long sum = ground + worthOf(storage);
            for (TileEntity machine : machines) {
                sum += worthOf((IInventory) machine);
                if (machine instanceof Press) {
                    sum += 3L * ((Press) machine).inside;
                }
            }
            for (TileEntityProcessingCalculator calculator : calculators) {
                sum += worthOf(
                    calculator.engine()
                        .pendingItems());
            }
            for (ProcessingOrderJob job : ProcessingOrders.jobs(world)) {
                sum += worthOf(
                    job.stock()
                        .list())
                    + worthOf(
                        job.engine()
                            .pendingItems());
            }
            return sum;
        }

        long fluidNow() {
            long sum = groundFluid + tank.amount;
            for (TileEntity machine : machines) {
                sum += machine instanceof Press ? ((Press) machine).tank.amount : 0;
            }
            for (TileEntityProcessingCalculator calculator : calculators) {
                for (Long amount : calculator.engine()
                    .pendingFluidItems()
                    .values()) {
                    sum += amount;
                }
            }
            for (ProcessingOrderJob job : ProcessingOrders.jobs(world)) {
                for (Long amount : job.engine()
                    .pendingFluidItems()
                    .values()) {
                    sum += amount;
                }
            }
            return sum;
        }

        void check(String after) {
            String where = "seed " + seed + " after " + after;
            assertEquals(worth, worthNow(), where);
            assertEquals(made, fluidNow(), where + ", fluid");
            for (Own own : owns) {
                ItemStack stack = ((IInventory) machines[own.machine]).getStackInSlot(own.slot);
                String what = where + ", own item in slot " + own.slot + " of " + machines[own.machine].getClass();
                assertTrue(stack != null && stack.getItem() == own.item, what);
                assertEquals(own.count, stack.stackSize, what);
            }
        }

        void order() {
            if (ProcessingOrders.jobs(world)
                .size() >= 3) {
                return;
            }
            Item target = random.nextBoolean() ? PLATE : PRODUCT;
            Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
            for (ItemStack stack : storage.slots) {
                if (stack != null) {
                    stock.merge(ItemKey.of(stack), (long) stack.stackSize, Long::sum);
                }
            }
            Long seeds = stock.remove(key(target));
            RecipeSource tables = output -> key(PRODUCT).equals(output) ? Collections.singletonList(TABLE)
                : Collections.<CraftRecipe>emptyList();
            CraftPlan plan = CraftPlanner.plan(
                stack(target, 1),
                1 + random.nextInt(12),
                stock,
                new MachineRecipeSource(tables, Collections.singletonList(PRESS)),
                FluidStore.empty(),
                FluidOption.AUTO,
                Collections.<ItemKey>emptyList(),
                seeds == null ? Collections.<ItemKey, Long>emptyMap() : Collections.singletonMap(key(target), seeds),
                Collections.<ItemKey>emptySet());
            if (plan.isPossible() && !plan.getSteps()
                .isEmpty()) {
                ProcessingOrders.start(world, 2, 64, 6, null, plan);
            }
        }

        /** The chunk of a machine is loaded again: another object, the old one still shows its content. */
        void reload(int index) {
            TileEntity old = machines[index];
            if (old instanceof Press) {
                put(index, ((Press) old).copy());
                return;
            }
            IInventory from = (IInventory) old;
            IInventory to = old instanceof Furnace ? new Furnace() : new IdlePullWorldTest.Crate();
            for (int slot = 0; slot < from.getSizeInventory(); slot++) {
                ItemStack stack = from.getStackInSlot(slot);
                to.setInventorySlotContents(slot, stack == null ? null : stack.copy());
            }
            put(index, (TileEntity) to);
        }

        /** The player breaks a machine, everything in it drops, and places another one. */
        void breakMachine(int index) {
            TileEntity old = machines[index];
            ground += worthOf((IInventory) old);
            if (old instanceof Press) {
                ground += 3L * ((Press) old).inside;
                groundFluid += ((Press) old).tank.amount;
            }
            old.invalidate();
            for (int i = owns.size() - 1; i >= 0; i--) {
                if (owns.get(i).machine == index) {
                    owns.remove(i);
                }
            }
            TileEntity next = newMachine(index);
            put(index, next);
            if (next instanceof IdlePullWorldTest.Crate) {
                for (int i = 0; i < 4; i++) {
                    if (i % 3 == index) {
                        calculators[i].settings()
                            .readFromNBT(null);
                    }
                }
            }
            totals.broken++;
        }

        void restart() {
            NBTTagCompound orders = new NBTTagCompound();
            ProcessingOrders.SavedData saved = (ProcessingOrders.SavedData) world.perWorldStorage
                .loadData(ProcessingOrders.SavedData.class, "scc_processing_orders");
            if (saved != null) {
                saved.writeToNBT(orders);
            }
            world.emptySavedData();
            ProcessingOrders.SavedData loaded = new ProcessingOrders.SavedData("scc_processing_orders");
            loaded.readFromNBT(orders);
            world.perWorldStorage.setData("scc_processing_orders", loaded);
            for (int i = 0; i < 3; i++) {
                reload(i);
            }
            for (int i = 0; i < 4; i++) {
                NBTTagCompound tag = new NBTTagCompound();
                calculators[i].writeToNBT(tag);
                calculator(i, tag);
            }
            totals.restarts++;
        }

        /** As {@link ProcessingOrders#tickWorld}, with the tank of this test for the fluids. */
        void tickOrders() {
            final WorldOrderHost real = new WorldOrderHost(world, 2, 64, 6);
            ProcessingOrderHost host = new ProcessingOrderHost() {

                @Override
                public int anchorX() {
                    return real.anchorX();
                }

                @Override
                public int anchorY() {
                    return real.anchorY();
                }

                @Override
                public int anchorZ() {
                    return real.anchorZ();
                }

                @Override
                public io.github.miguelsilvaporto.sccport.storage.ItemStore storage() {
                    return real.storage();
                }

                @Override
                public FluidStore fluids() {
                    return fluids;
                }

                @Override
                public List<MachineSlot> machines() {
                    return real.machines();
                }

                @Override
                public void progress(int x, int y, int z, boolean working, String status, String message,
                    long delivered, long target, long runsDone, long runsPlanned) {
                    real.progress(x, y, z, working, status, message, delivered, target, runsDone, runsPlanned);
                }

                @Override
                public void clearProgress(int x, int y, int z) {
                    real.clearProgress(x, y, z);
                }
            };
            ProcessingOrders.SavedData data = (ProcessingOrders.SavedData) world.perWorldStorage
                .loadData(ProcessingOrders.SavedData.class, "scc_processing_orders");
            for (ProcessingOrderJob job : new ArrayList<ProcessingOrderJob>(ProcessingOrders.jobs(world))) {
                job.tick(host);
                if (job.isFinished()) {
                    data.store.remove(job);
                }
            }
        }

        void tick(boolean ordersToo) {
            if (ordersToo) {
                List<ProcessingOrderJob> before = new ArrayList<ProcessingOrderJob>(ProcessingOrders.jobs(world));
                tickOrders();
                check("the orders");
                for (ProcessingOrderJob job : before) {
                    totals.finished += job.state() == ProcessingOrderJob.State.DONE ? 1 : 0;
                    totals.cancelled += job.state() == ProcessingOrderJob.State.CANCELLED ? 1 : 0;
                    totals.failed += job.state() == ProcessingOrderJob.State.FAILED ? 1 : 0;
                }
            }
            long plates = worthOf(storage);
            int fluid = tank.amount;
            for (TileEntityProcessingCalculator calculator : calculators) {
                calculator.updateEntity();
            }
            totals.pulled += worthOf(storage) > plates ? 1 : 0;
            totals.drained += tank.amount > fluid ? 1 : 0;
            check("the calculators");
            for (TileEntity machine : machines) {
                if (machine instanceof Press) {
                    int now = ((Press) machine).work(random);
                    made += now;
                    totals.pressed += now / FLUID_PER_RUN;
                } else if (machine instanceof Furnace) {
                    ((Furnace) machine).work();
                }
            }
            check("the machines");
        }

        void play() {
            build();
            for (int tick = 0; tick < TICKS; tick++) {
                int event = random.nextInt(100);
                if (event < 12) {
                    order();
                } else if (event < 15) {
                    ProcessingOrders.cancelAll(world);
                } else if (event < 18) {
                    restart();
                } else if (event < 21) {
                    reload(random.nextInt(3));
                } else if (event < 23) {
                    breakMachine(random.nextInt(3));
                }
                check("event " + event + " in tick " + tick);
                // The calculators may have their turn before the orders, also right after a restart.
                tick(random.nextInt(4) != 0);
            }
            ProcessingOrders.cancelAll(world);
            // Without room for what it holds an order may not end, so there is room now.
            tank.capacity = 1000000;
            for (int slot = 4; slot < storage.slots.length; slot++) {
                if (storage.slots[slot] != null && storage.slots[slot].getItem() == GEM) {
                    storage.slots[slot] = null;
                }
            }
            for (int i = 0; i < 200 && !ProcessingOrders.jobs(world)
                .isEmpty(); i++) {
                tick(true);
            }
            for (ProcessingOrderJob job : ProcessingOrders.jobs(world)) {
                ProcessingEngine engine = job.engine();
                throw new AssertionError(
                    "seed " + seed
                        + ": a cancelled order gives everything back and ends, but "
                        + job.state()
                        + ", engine "
                        + engine.status()
                        + " \""
                        + engine.message()
                        + "\" in "
                        + engine.reservedMachineId()
                        + ", stock "
                        + job.stock()
                            .list());
            }
            check("the end");
        }
    }

    @Test
    void nothingIsLostDoubledOrTakenFromThePlayer() {
        Totals totals = new Totals();
        List<String> faults = new ArrayList<String>();
        for (int seed = 0; seed < SEEDS; seed++) {
            try {
                new Run(seed, totals).play();
            } catch (AssertionError fault) {
                faults.add(fault.getMessage());
            }
        }
        assertTrue(
            faults.isEmpty(),
            faults.size() + " seeds failed: " + faults.subList(0, Math.min(8, faults.size())));
        String seen = "pressed " + totals.pressed
            + ", finished "
            + totals.finished
            + ", cancelled "
            + totals.cancelled
            + ", failed "
            + totals.failed
            + ", pulled "
            + totals.pulled
            + ", drained "
            + totals.drained
            + ", broken "
            + totals.broken
            + ", restarts "
            + totals.restarts
            + ", own "
            + totals.own;
        System.out.println("MachineRandomTest: " + seen);
        assertTrue(
            totals.pressed > SEEDS && totals.finished > SEEDS
                && totals.cancelled > SEEDS / 2
                && totals.pulled > SEEDS / 8
                && totals.drained > SEEDS / 8
                && totals.broken > SEEDS
                && totals.restarts > SEEDS,
            seen);
    }
}
