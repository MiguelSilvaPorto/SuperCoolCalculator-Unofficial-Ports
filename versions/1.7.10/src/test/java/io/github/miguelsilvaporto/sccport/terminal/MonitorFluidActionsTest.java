package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.InventoryStore;
import io.github.miguelsilvaporto.sccport.terminal.fluid.FluidContainerAccess;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluids;

class MonitorFluidActionsTest {

    private static final class FakeFluids implements TerminalFluids {

        final Map<TerminalFluidKey, Long> amounts = new LinkedHashMap<TerminalFluidKey, Long>();
        long capacity = Long.MAX_VALUE;

        @Override
        public Map<TerminalFluidKey, Long> list() {
            return new LinkedHashMap<TerminalFluidKey, Long>(amounts);
        }

        @Override
        public long drain(TerminalFluidKey fluid, long amount, boolean simulate) {
            long have = amounts.containsKey(fluid) ? amounts.get(fluid)
                .longValue() : 0L;
            long moved = Math.min(have, amount);
            if (!simulate && moved > 0L) {
                put(fluid, have - moved);
            }
            return moved;
        }

        @Override
        public long fill(TerminalFluidKey fluid, long amount, boolean simulate) {
            long have = amounts.containsKey(fluid) ? amounts.get(fluid)
                .longValue() : 0L;
            long moved = Math.min(amount, Math.max(0L, capacity - have));
            if (!simulate && moved > 0L) {
                put(fluid, have + moved);
            }
            return moved;
        }

        void put(TerminalFluidKey key, long amount) {
            if (amount <= 0L) {
                amounts.remove(key);
            } else {
                amounts.put(key, Long.valueOf(amount));
            }
        }

        long total() {
            long sum = 0L;
            for (Long value : amounts.values()) {
                sum += value.longValue();
            }
            return sum;
        }
    }

    private static final class FakeAccess implements FluidContainerAccess {

        final Fluid fluid = new Fluid("water");
        final TerminalFluidKey key = TerminalFluidKey.of(fluid);
        final Item emptyBucket = TerminalTestSupport.registeredItem(1);
        final Item waterBucket = TerminalTestSupport.registeredItem(1);
        final Item tank = TerminalTestSupport.registeredItem(1);
        final List<FixedContainer> fixed = new ArrayList<FixedContainer>();

        FakeAccess() {
            fixed.add(new FixedContainer(key, 1000L, new ItemStack(waterBucket, 1), new ItemStack(emptyBucket, 1)));
        }

        @Override
        public List<FixedContainer> fixedContainers(TerminalFluidKey fluid) {
            return fluid != null && fluid.equals(key) ? fixed : Collections.<FixedContainer>emptyList();
        }

        @Override
        public ItemFluid fluidOf(ItemStack stack) {
            if (stack == null || stack.getItem() == null) {
                return null;
            }
            if (stack.getItem() == waterBucket) {
                return new ItemFluid(key, 1000L);
            }
            if (stack.getItem() == tank) {
                NBTTagCompound tag = stack.stackTagCompound;
                if (tag != null && tag.getInteger("amount") > 0) {
                    return new ItemFluid(key, tag.getInteger("amount"));
                }
            }
            return null;
        }

        @Override
        public boolean isFluidContainer(ItemStack stack) {
            if (stack == null || stack.getItem() == null) {
                return false;
            }
            return stack.getItem() == emptyBucket || stack.getItem() == waterBucket || stack.getItem() == tank;
        }

        @Override
        public FillResult fill(ItemStack stack, TerminalFluidKey fluid, long maxAmount, boolean simulate) {
            if (stack == null || fluid == null || !fluid.equals(key) || maxAmount <= 0L) {
                return new FillResult(0L, stack);
            }
            if (stack.getItem() == emptyBucket) {
                if (maxAmount < 1000L) {
                    return new FillResult(0L, stack.copy());
                }
                return new FillResult(1000L, new ItemStack(waterBucket, 1));
            }
            if (stack.getItem() == tank) {
                int have = stack.stackTagCompound == null ? 0 : stack.stackTagCompound.getInteger("amount");
                int space = 2000 - have;
                int moved = (int) Math.min(Math.min(maxAmount, space), Integer.MAX_VALUE);
                if (moved <= 0) {
                    return new FillResult(0L, stack.copy());
                }
                ItemStack result = new ItemStack(tank, 1);
                result.stackTagCompound = new NBTTagCompound();
                result.stackTagCompound.setInteger("amount", have + moved);
                return new FillResult(moved, result);
            }
            return new FillResult(0L, stack.copy());
        }

        @Override
        public DrainResult drain(ItemStack stack, long maxAmount, boolean simulate) {
            if (stack == null || maxAmount <= 0L) {
                return new DrainResult(0L, null, stack);
            }
            if (stack.getItem() == waterBucket) {
                if (maxAmount < 1000L) {
                    return new DrainResult(0L, key, stack.copy());
                }
                return new DrainResult(1000L, key, new ItemStack(emptyBucket, 1));
            }
            if (stack.getItem() == tank) {
                int have = stack.stackTagCompound == null ? 0 : stack.stackTagCompound.getInteger("amount");
                int moved = (int) Math.min(have, maxAmount);
                if (moved <= 0) {
                    return new DrainResult(0L, null, stack.copy());
                }
                int left = have - moved;
                ItemStack result = left <= 0 ? new ItemStack(tank, 1) : new ItemStack(tank, 1);
                if (left > 0) {
                    result.stackTagCompound = new NBTTagCompound();
                    result.stackTagCompound.setInteger("amount", left);
                }
                return new DrainResult(moved, key, result);
            }
            return new DrainResult(0L, null, stack.copy());
        }
    }

    private final FakeAccess access = new FakeAccess();
    private final FakeFluids network = new FakeFluids();

    private ItemStack waterBucket() {
        return new ItemStack(access.waterBucket, 1);
    }

    private ItemStack emptyBucket() {
        return new ItemStack(access.emptyBucket, 1);
    }

    private ItemStack tankWith(int amount) {
        ItemStack stack = new ItemStack(access.tank, 1);
        stack.stackTagCompound = new NBTTagCompound();
        stack.stackTagCompound.setInteger("amount", amount);
        return stack;
    }

    @Test
    void pouringAHeldBucketStoresTheFluidAndReturnsTheEmptyBucket() {
        TestInventory player = new TestInventory(36);
        player.put(0, waterBucket());
        StorageMonitorState state = new StorageMonitorState();
        MonitorClicks.Result result = MonitorFluidActions.useHeldContainer(access, network, state, player, 0);
        assertNotNull(result);
        assertTrue(result.isChanged());
        assertTrue(state.fluidMode());
        assertEquals(access.key, state.watchedFluid());
        assertEquals(1000L, network.total());
        assertEquals(1000L, state.count());
        assertEquals(
            access.emptyBucket,
            player.getStackInSlot(0)
                .getItem());
        assertNull(result.getOverflow());
        assertEquals(1000L, fluidTotal(player));
    }

    private long fluidTotal(TestInventory player) {
        long sum = network.total();
        for (int slot = 0; slot < player.getSizeInventory(); slot++) {
            FluidContainerAccess.ItemFluid content = access.fluidOf(player.getStackInSlot(slot));
            if (content != null) {
                sum += content.getAmount() * player.getStackInSlot(slot).stackSize;
            }
        }
        return sum;
    }

    @Test
    void aBucketCannotBePouredIntoTooSmallARoomAndStaysInHand() {
        network.capacity = 500L;
        TestInventory player = new TestInventory(36);
        player.put(0, waterBucket());
        StorageMonitorState state = new StorageMonitorState();
        MonitorClicks.Result result = MonitorFluidActions.useHeldContainer(access, network, state, player, 0);
        assertNotNull(result);
        assertEquals("scc.msg.fluid.notank", result.getMessageKey());
        assertEquals(0L, network.total());
        assertEquals(
            access.waterBucket,
            player.getStackInSlot(0)
                .getItem());
        assertEquals(1000L, fluidTotal(player));
    }

    @Test
    void aTankPoursOnlyWhatFitsAndKeepsTheRest() {
        network.capacity = 500L;
        TestInventory player = new TestInventory(36);
        player.put(0, tankWith(1000));
        StorageMonitorState state = new StorageMonitorState();
        MonitorClicks.Result result = MonitorFluidActions.useHeldContainer(access, network, state, player, 0);
        assertNotNull(result);
        assertTrue(result.isChanged());
        assertEquals(500L, network.total());
        assertEquals(
            500L,
            access.fluidOf(player.getStackInSlot(0))
                .getAmount());
        assertEquals(1000L, fluidTotal(player));
    }

    @Test
    void anEmptyContainerInFluidModeIsFilledFromTheNetwork() {
        network.put(access.key, 1500L);
        TestInventory player = new TestInventory(36);
        player.put(0, emptyBucket());
        StorageMonitorState state = new StorageMonitorState();
        state.setWatchedFluid(access.key);
        MonitorClicks.Result result = MonitorFluidActions.useHeldContainer(access, network, state, player, 0);
        assertNotNull(result);
        assertTrue(result.isChanged());
        assertEquals(
            access.waterBucket,
            player.getStackInSlot(0)
                .getItem());
        assertEquals(500L, network.total());
        assertEquals(500L, state.count());
        assertEquals(1500L, fluidTotal(player));
    }

    @Test
    void tooLittleFluidLeavesTheEmptyContainerUntouched() {
        network.put(access.key, 500L);
        TestInventory player = new TestInventory(36);
        player.put(0, emptyBucket());
        StorageMonitorState state = new StorageMonitorState();
        state.setWatchedFluid(access.key);
        MonitorClicks.Result result = MonitorFluidActions.useHeldContainer(access, network, state, player, 0);
        assertNotNull(result);
        assertEquals("scc.msg.fluid.toolittle", result.getMessageKey());
        assertEquals(
            access.emptyBucket,
            player.getStackInSlot(0)
                .getItem());
        assertEquals(500L, network.total());
    }

    @Test
    void bucketFromStorageTakesAnEmptyBucketAndDrainsOneBucket() {
        TestInventory storage = new TestInventory(27);
        storage.put(0, emptyBucket());
        InventoryStore store = new InventoryStore(
            Collections.<net.minecraft.inventory.IInventory>singletonList(storage));
        network.put(access.key, 1000L);
        TestInventory player = new TestInventory(36);
        StorageMonitorState state = new StorageMonitorState();
        state.setWatchedFluid(access.key);
        MonitorClicks.Result result = MonitorFluidActions
            .fillBucketFromStorage(access, network, store, state, player, emptyBucket());
        assertTrue(result.isChanged());
        assertEquals(
            access.waterBucket,
            player.getStackInSlot(0)
                .getItem());
        assertNull(storage.getStackInSlot(0));
        assertEquals(0L, network.total());
        assertEquals(0L, state.count());
        assertEquals(1000L, fluidTotal(player));
    }

    @Test
    void bucketFromStorageWithoutAnEmptyBucketOrFluidChangesNothing() {
        TestInventory storage = new TestInventory(27);
        InventoryStore store = new InventoryStore(
            Collections.<net.minecraft.inventory.IInventory>singletonList(storage));
        network.put(access.key, 1000L);
        TestInventory player = new TestInventory(36);
        StorageMonitorState state = new StorageMonitorState();
        state.setWatchedFluid(access.key);
        MonitorClicks.Result noEmpty = MonitorFluidActions
            .fillBucketFromStorage(access, network, store, state, player, emptyBucket());
        assertEquals("scc.msg.fluid.noempty", noEmpty.getMessageKey());
        assertEquals(1000L, network.total());
        assertNull(player.getStackInSlot(0));

        storage.put(0, emptyBucket());
        network.put(access.key, 999L);
        MonitorClicks.Result tooLittle = MonitorFluidActions
            .fillBucketFromStorage(access, network, store, state, player, emptyBucket());
        assertEquals("scc.msg.fluid.toolittle", tooLittle.getMessageKey());
        assertEquals(999L, network.total());
        assertEquals(
            access.emptyBucket,
            storage.getStackInSlot(0)
                .getItem());
        assertNull(player.getStackInSlot(0));
    }

    @Test
    void fullPlayerInventoryReturnsTheFilledBucketAsOverflowInsteadOfDeletingIt() {
        TestInventory storage = new TestInventory(27);
        storage.put(0, emptyBucket());
        InventoryStore store = new InventoryStore(
            Collections.<net.minecraft.inventory.IInventory>singletonList(storage));
        network.put(access.key, 1000L);
        TestInventory player = new TestInventory(1);
        player.put(0, new ItemStack(TerminalTestSupport.registeredItem(64), 64));
        StorageMonitorState state = new StorageMonitorState();
        state.setWatchedFluid(access.key);
        MonitorClicks.Result result = MonitorFluidActions
            .fillBucketFromStorage(access, network, store, state, player, emptyBucket());
        assertTrue(result.isChanged());
        assertNotNull(result.getOverflow());
        assertEquals(
            access.waterBucket,
            result.getOverflow()
                .getItem());
        assertEquals(0L, network.total());
        assertEquals(
            1000L,
            fluidTotal(player) + access.fluidOf(result.getOverflow())
                .getAmount());
    }
}
