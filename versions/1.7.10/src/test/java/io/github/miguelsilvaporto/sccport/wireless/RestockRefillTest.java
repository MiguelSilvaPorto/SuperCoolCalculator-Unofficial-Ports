package io.github.miguelsilvaporto.sccport.wireless;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidContainerItem;
import net.minecraftforge.fluids.IFluidHandler;

import org.junit.jupiter.api.Test;

import cofh.api.energy.IEnergyContainerItem;

import io.github.miguelsilvaporto.sccport.block.BlockStorageConnector;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageConnector;
import io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.fluid.FluidKey;
import io.github.miguelsilvaporto.sccport.fluid.FluidStackFactory;
import io.github.miguelsilvaporto.sccport.fluid.FluidTestStacks;
import io.github.miguelsilvaporto.sccport.gear.StellarBladeItem;
import io.github.miguelsilvaporto.sccport.gear.StellarDrillItem;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakePlayer;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakeWorld;
import io.github.miguelsilvaporto.sccport.storage.NetworkScanner;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.TerminalTestSupport;

/** Random fluid and energy refill conserves every millibucket and every FE. */
class RestockRefillTest {

    private static final Item FILLER = TerminalTestSupport.registeredItem(64);
    private static final Fluid WATER = new Fluid("refill_test_water");
    private static final Fluid LAVA = new Fluid("refill_test_lava");
    private static final Fluid[] FLUIDS = { WATER, LAVA };

    private static final FluidStackFactory TEST_STACKS = new FluidStackFactory() {

        @Override
        public FluidStack create(FluidKey fluid, int amount) {
            FluidStack stack = FluidTestStacks.stack(fluid.getFluid(), amount);
            if (fluid.getTag() != null) {
                stack.tag = fluid.getTag();
            }
            return stack;
        }
    };

    private static final class TestTank extends TileEntity implements IFluidHandler {

        final int capacity;
        FluidKey key;
        int amount;

        TestTank(int capacity) {
            this.capacity = capacity;
        }

        void put(FluidKey key, int amount) {
            this.amount = Math.max(0, Math.min(capacity, amount));
            this.key = this.amount <= 0 ? null : key;
        }

        FluidStack stack() {
            return key == null || amount <= 0 ? null : FluidTestStacks.stack(key.getFluid(), amount);
        }

        @Override
        public int fill(ForgeDirection from, FluidStack resource, boolean doFill) {
            if (resource == null || resource.getFluid() == null || resource.amount <= 0) {
                return 0;
            }
            FluidKey resourceKey = FluidKey.of(resource);
            if (resourceKey == null) {
                return 0;
            }
            if (key != null && amount > 0 && !key.equals(resourceKey)) {
                return 0;
            }
            int accepted = Math.min(resource.amount, capacity - amount);
            if (doFill && accepted > 0) {
                key = resourceKey;
                amount += accepted;
            }
            return accepted;
        }

        @Override
        public FluidStack drain(ForgeDirection from, FluidStack resource, boolean doDrain) {
            if (resource == null) {
                return null;
            }
            if (key == null || amount <= 0 || !key.matches(resource)) {
                return null;
            }
            return drain(from, resource.amount, doDrain);
        }

        @Override
        public FluidStack drain(ForgeDirection from, int maxDrain, boolean doDrain) {
            if (key == null || amount <= 0 || maxDrain <= 0) {
                return null;
            }
            int take = Math.min(maxDrain, amount);
            FluidStack out = FluidTestStacks.stack(key.getFluid(), take);
            if (key.getTag() != null) {
                out.tag = key.getTag();
            }
            if (doDrain) {
                amount -= take;
                if (amount <= 0) {
                    amount = 0;
                    key = null;
                }
            }
            return out;
        }

        @Override
        public boolean canFill(ForgeDirection from, Fluid fluid) {
            return fluid != null;
        }

        @Override
        public boolean canDrain(ForgeDirection from, Fluid fluid) {
            return fluid != null;
        }

        @Override
        public FluidTankInfo[] getTankInfo(ForgeDirection from) {
            return new FluidTankInfo[] { new FluidTankInfo(stack(), capacity) };
        }
    }

    private static final class TestFluidItem extends Item implements IFluidContainerItem {

        final Fluid fluid;
        final int capacity;

        TestFluidItem(Fluid fluid, int capacity) {
            this.fluid = fluid;
            this.capacity = capacity;
            setMaxStackSize(1);
        }

        static int amount(ItemStack stack) {
            if (stack == null || stack.stackTagCompound == null
                || !stack.stackTagCompound.hasKey("fluidAmount")) {
                return 0;
            }
            return Math.max(0, stack.stackTagCompound.getInteger("fluidAmount"));
        }

        @Override
        public FluidStack getFluid(ItemStack container) {
            int amount = amount(container);
            return amount <= 0 ? null : FluidTestStacks.stack(fluid, amount);
        }

        @Override
        public int getCapacity(ItemStack container) {
            return capacity;
        }

        @Override
        public int fill(ItemStack container, FluidStack resource, boolean doFill) {
            if (resource == null || resource.getFluid() != fluid || resource.amount <= 0) {
                return 0;
            }
            int have = amount(container);
            int accepted = Math.min(resource.amount, capacity - have);
            if (doFill && accepted > 0) {
                NBTTagCompound tag = container.stackTagCompound == null ? new NBTTagCompound()
                    : (NBTTagCompound) container.stackTagCompound.copy();
                tag.setInteger("fluidAmount", have + accepted);
                container.stackTagCompound = tag;
            }
            return accepted;
        }

        @Override
        public FluidStack drain(ItemStack container, int maxDrain, boolean doDrain) {
            int have = amount(container);
            if (have <= 0 || maxDrain <= 0) {
                return null;
            }
            int take = Math.min(have, maxDrain);
            if (doDrain) {
                int left = have - take;
                if (left <= 0) {
                    container.stackTagCompound = null;
                } else {
                    NBTTagCompound tag = (NBTTagCompound) container.stackTagCompound.copy();
                    tag.setInteger("fluidAmount", left);
                    container.stackTagCompound = tag;
                }
            }
            return FluidTestStacks.stack(fluid, take);
        }

        ItemStack stack(int amount) {
            ItemStack stack = new ItemStack(this, 1, 0);
            if (amount > 0) {
                NBTTagCompound tag = new NBTTagCompound();
                tag.setInteger("fluidAmount", Math.min(capacity, amount));
                stack.stackTagCompound = tag;
            }
            return stack;
        }
    }

    private static final class TestRfItem extends Item implements IEnergyContainerItem {

        final int capacity;

        TestRfItem(int capacity) {
            this.capacity = capacity;
            setMaxStackSize(1);
        }

        static int stored(ItemStack stack) {
            if (stack == null || stack.stackTagCompound == null
                || !stack.stackTagCompound.hasKey("energy")) {
                return 0;
            }
            return Math.max(0, stack.stackTagCompound.getInteger("energy"));
        }

        @Override
        public int receiveEnergy(ItemStack container, int maxReceive, boolean simulate) {
            if (container == null || maxReceive <= 0) {
                return 0;
            }
            int stored = Math.min(capacity, stored(container));
            int accepted = Math.max(0, Math.min(maxReceive, capacity - stored));
            if (!simulate && accepted > 0) {
                NBTTagCompound tag = container.stackTagCompound == null ? new NBTTagCompound()
                    : (NBTTagCompound) container.stackTagCompound.copy();
                tag.setInteger("energy", stored + accepted);
                container.stackTagCompound = tag;
            }
            return accepted;
        }

        @Override
        public int extractEnergy(ItemStack container, int maxExtract, boolean simulate) {
            return 0;
        }

        @Override
        public int getEnergyStored(ItemStack container) {
            return Math.min(capacity, stored(container));
        }

        @Override
        public int getMaxEnergyStored(ItemStack container) {
            return capacity;
        }
    }

    private static long tankFluid(TestTank tank, Fluid fluid) {
        return tank.key != null && tank.key.getFluid() == fluid && tank.amount > 0 ? tank.amount : 0L;
    }

    private static long inventoryFluid(EntityPlayerMP player, Fluid fluid) {
        long total = 0L;
        for (int slot = 0; slot < player.inventory.getSizeInventory(); slot++) {
            ItemStack stack = player.inventory.getStackInSlot(slot);
            if (stack == null || stack.stackSize <= 0 || !(stack.getItem() instanceof TestFluidItem)) {
                continue;
            }
            TestFluidItem item = (TestFluidItem) stack.getItem();
            if (item.fluid == fluid) {
                total += (long) TestFluidItem.amount(stack) * stack.stackSize;
            }
        }
        return total;
    }

    private static long itemEnergy(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return 0L;
        }
        if (StellarGear.isGear(stack)) {
            return StellarGear.energy(stack);
        }
        if (stack.getItem() instanceof TestRfItem) {
            return TestRfItem.stored(stack);
        }
        return 0L;
    }

    private static long inventoryEnergy(EntityPlayerMP player) {
        long total = 0L;
        for (int slot = 0; slot < player.inventory.getSizeInventory(); slot++) {
            total += itemEnergy(player.inventory.getStackInSlot(slot));
        }
        return total;
    }

    private static void checkStackSane(ItemStack stack) {
        if (stack == null) {
            return;
        }
        assertNotNull(stack.getItem());
        assertTrue(stack.stackSize > 0 && stack.stackSize <= stack.getMaxStackSize());
        if (stack.getItem() instanceof TestRfItem) {
            TestRfItem item = (TestRfItem) stack.getItem();
            int stored = TestRfItem.stored(stack);
            assertTrue(stored >= 0 && stored <= item.capacity);
        }
        if (stack.getItem() instanceof TestFluidItem) {
            TestFluidItem item = (TestFluidItem) stack.getItem();
            int amount = TestFluidItem.amount(stack);
            assertTrue(amount >= 0 && amount <= item.capacity);
        }
        if (StellarGear.isGear(stack)) {
            int energy = StellarGear.energy(stack);
            assertTrue(energy >= 0 && energy <= StellarGear.capacity(stack));
        }
    }

    @Test
    void randomFluidRefillConservesFluidAndItems() {
        Random random = new Random(0x5ECCF1D0L);
        int movedRounds = 0;
        for (int round = 0; round < 100; round++) {
            FakeWorld world = FakeWorld.create();
            TestTank tank = new TestTank(500 + random.nextInt(5000));
            FluidKey base = FluidKey.of(FLUIDS[random.nextInt(FLUIDS.length)], null);
            tank.put(base, random.nextInt(tank.capacity + 1));
            world.put(
                0,
                64,
                0,
                new BlockStorageConnector(),
                0,
                new TileEntityStorageConnector(ForgeDirection.EAST.ordinal()));
            world.put(1, 64, 0, new SecurityTestSupport.TestBlock(Material.iron), 0, tank);
            NetworkView view = NetworkScanner.scan(world, 0, 64, 0);
            assertNotNull(view);
            FakePlayer player = FakePlayer
                .create(world, "Fluid", "60000000-0000-0000-0000-" + String.format("%012d", round), false);
            List<TestFluidItem> items = new ArrayList<TestFluidItem>();
            for (int i = 0; i < 5; i++) {
                items.add(new TestFluidItem(FLUIDS[random.nextInt(FLUIDS.length)], 200 + random.nextInt(1500)));
            }
            Item[] beforeItems = new Item[36];
            int[] beforeSizes = new int[36];
            int[] beforeDamages = new int[36];
            int[] beforeAmounts = new int[36];
            for (int slot = 0; slot < 36; slot++) {
                ItemStack stack = null;
                int roll = random.nextInt(10);
                if (roll < 2) {
                    stack = new ItemStack(FILLER, 1 + random.nextInt(16), 0);
                } else if (roll < 8) {
                    TestFluidItem item = items.get(random.nextInt(items.size()));
                    stack = item.stack(random.nextInt(item.capacity + 1));
                }
                player.inventory.setInventorySlotContents(slot, stack);
                beforeItems[slot] = stack == null ? null : stack.getItem();
                beforeSizes[slot] = stack == null ? 0 : stack.stackSize;
                beforeDamages[slot] = stack == null ? 0 : stack.getItemDamage();
                beforeAmounts[slot] = TestFluidItem.amount(stack);
            }
            long[] beforeFluid = new long[FLUIDS.length];
            for (int i = 0; i < FLUIDS.length; i++) {
                beforeFluid[i] = tankFluid(tank, FLUIDS[i]) + inventoryFluid(player, FLUIDS[i]);
            }
            RestockTicker.fillFluids(player, view, TEST_STACKS);
            boolean moved = false;
            for (int i = 0; i < FLUIDS.length; i++) {
                long after = tankFluid(tank, FLUIDS[i]) + inventoryFluid(player, FLUIDS[i]);
                assertEquals(beforeFluid[i], after, "round " + round + " fluid " + FLUIDS[i].getName());
            }
            for (int slot = 0; slot < 36; slot++) {
                ItemStack stack = player.inventory.getStackInSlot(slot);
                assertEquals(beforeItems[slot], stack == null ? null : stack.getItem(), "slot item " + slot);
                assertEquals(beforeSizes[slot], stack == null ? 0 : stack.stackSize, "slot count " + slot);
                assertEquals(beforeDamages[slot], stack == null ? 0 : stack.getItemDamage(), "slot damage " + slot);
                checkStackSane(stack);
                int now = TestFluidItem.amount(stack);
                assertTrue(now >= beforeAmounts[slot], "fluid disappeared from slot " + slot);
                if (now > beforeAmounts[slot]) {
                    moved = true;
                }
            }
            assertTrue(tank.amount >= 0 && tank.amount <= tank.capacity);
            if (moved) {
                movedRounds++;
            }
        }
        assertTrue(movedRounds > 0, "fluid refill never moved fluid");
        // The deterministic single-container case must actually fill and drain the tank by the same amount.
        FakeWorld world = FakeWorld.create();
        TestTank tank = new TestTank(2000);
        FluidKey water = FluidKey.of(WATER, null);
        tank.put(water, 1500);
        world.put(
            0,
            64,
            0,
            new BlockStorageConnector(),
            0,
            new TileEntityStorageConnector(ForgeDirection.EAST.ordinal()));
        world.put(1, 64, 0, new SecurityTestSupport.TestBlock(Material.iron), 0, tank);
        NetworkView view = NetworkScanner.scan(world, 0, 64, 0);
        FakePlayer player = FakePlayer
            .create(world, "FluidMove", "60000000-0000-0000-0000-000000000099", false);
        TestFluidItem item = new TestFluidItem(WATER, 1000);
        player.inventory.setInventorySlotContents(0, item.stack(0));
        RestockTicker.fillFluids(player, view, TEST_STACKS);
        assertEquals(1000, TestFluidItem.amount(player.inventory.getStackInSlot(0)));
        assertEquals(500, tank.amount);
    }

    @Test
    void randomEnergyRefillConservesEnergyAndItems() {
        Random random = new Random(0x5ECCEE00L);
        int movedRounds = 0;
        for (int round = 0; round < 100; round++) {
            FakeWorld world = FakeWorld.create();
            TileEntityCalculatorController controller = new TileEntityCalculatorController();
            int capacity = 1000 + random.nextInt(200000);
            controller.energy()
                .setCapacity(capacity);
            int stored = random.nextInt(capacity + 1);
            controller.energy()
                .setStored(stored);
            world.put(0, 64, 0, new BlockCalculatorController(), 0, controller);
            NetworkView view = NetworkScanner.scan(world, 0, 64, 0);
            assertNotNull(view);
            FakePlayer player = FakePlayer
                .create(world, "Energy", "61000000-0000-0000-0000-" + String.format("%012d", round), false);
            Item[] beforeItems = new Item[36];
            int[] beforeSizes = new int[36];
            int[] beforeDamages = new int[36];
            long itemBefore = 0L;
            int items = random.nextInt(10);
            for (int i = 0; i < items; i++) {
                int slot = random.nextInt(36);
                if (player.inventory.getStackInSlot(slot) != null) {
                    continue;
                }
                ItemStack stack;
                if (random.nextBoolean()) {
                    boolean drill = random.nextBoolean();
                    int tier = random.nextInt(StellarGear.MAX_TIER + 1);
                    Item item = drill ? new StellarDrillItem() : new StellarBladeItem();
                    stack = new ItemStack(item, 1, tier);
                    StellarGear.setTier(stack, tier);
                    StellarGear.setEnergy(stack, random.nextInt(StellarGear.CAPACITY[tier] + 1));
                } else {
                    int rfCapacity = 1000 + random.nextInt(500000);
                    TestRfItem rf = new TestRfItem(rfCapacity);
                    stack = new ItemStack(rf, 1, 0);
                    int amount = random.nextInt(rfCapacity + 1);
                    if (amount > 0) {
                        NBTTagCompound tag = new NBTTagCompound();
                        tag.setInteger("energy", amount);
                        stack.stackTagCompound = tag;
                    }
                }
                player.inventory.setInventorySlotContents(slot, stack);
            }
            for (int slot = 0; slot < 36; slot++) {
                ItemStack stack = player.inventory.getStackInSlot(slot);
                beforeItems[slot] = stack == null ? null : stack.getItem();
                beforeSizes[slot] = stack == null ? 0 : stack.stackSize;
                beforeDamages[slot] = stack == null ? 0 : stack.getItemDamage();
                itemBefore += itemEnergy(stack);
            }
            long before = controller.energy()
                .stored() + itemBefore;
            RestockTicker.charge(player, view);
            long itemAfter = inventoryEnergy(player);
            long after = controller.energy()
                .stored() + itemAfter;
            assertEquals(before, after, "round " + round + " energy");
            assertTrue(
                controller.energy()
                    .stored() >= 0
                    && controller.energy()
                        .stored() <= capacity);
            for (int slot = 0; slot < 36; slot++) {
                ItemStack stack = player.inventory.getStackInSlot(slot);
                assertEquals(beforeItems[slot], stack == null ? null : stack.getItem(), "slot item " + slot);
                assertEquals(beforeSizes[slot], stack == null ? 0 : stack.stackSize, "slot count " + slot);
                assertEquals(beforeDamages[slot], stack == null ? 0 : stack.getItemDamage(), "slot damage " + slot);
                checkStackSane(stack);
            }
            if (itemAfter > itemBefore) {
                movedRounds++;
            }
        }
        assertTrue(movedRounds > 0, "energy refill never charged anything");
    }
}
