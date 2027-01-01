package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidHandler;

import org.junit.jupiter.api.Test;

import foreign.test.DistributorTestBlocks;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.fluid.FluidStackFactory;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/** Machine picker validation, station/port packets and the linked port block behavior. */
class MachinePickerPortTest {

    private static final FluidStackFactory TEST_STACKS = new FluidStackFactory() {

        @Override
        public net.minecraftforge.fluids.FluidStack create(io.github.miguelsilvaporto.sccport.fluid.FluidKey fluid,
            int amount) {
            return ProcessingTestSupport.fluidStack(fluid.getFluid(), amount);
        }
    };

    static final class StorageTile extends TileEntity implements IInventory, IFluidHandler {

        final ItemStack[] slots = new ItemStack[1];
        net.minecraftforge.fluids.Fluid storedFluid;
        int storedAmount;

        private boolean sameFluid(net.minecraftforge.fluids.Fluid a, net.minecraftforge.fluids.Fluid b) {
            return a == b || (a != null && b != null
                && a.getName() != null
                && a.getName()
                    .equals(b.getName()));
        }

        @Override
        public int getSizeInventory() {
            return slots.length;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return slot >= 0 && slot < slots.length ? slots[slot] : null;
        }

        @Override
        public ItemStack decrStackSize(int slot, int count) {
            if (slot < 0 || slot >= slots.length || slots[slot] == null) {
                return null;
            }
            ItemStack stack = slots[slot];
            ItemStack taken;
            if (stack.stackSize <= count) {
                taken = stack;
                slots[slot] = null;
            } else {
                taken = stack.splitStack(count);
            }
            markDirty();
            return taken;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            ItemStack stack = getStackInSlot(slot);
            slots[slot] = null;
            return stack;
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            if (slot >= 0 && slot < slots.length) {
                slots[slot] = stack;
            }
        }

        @Override
        public String getInventoryName() {
            return "scc_test_port";
        }

        @Override
        public boolean hasCustomInventoryName() {
            return false;
        }

        @Override
        public int getInventoryStackLimit() {
            return 64;
        }

        @Override
        public boolean isUseableByPlayer(EntityPlayer player) {
            return true;
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            return true;
        }

        @Override
        public int fill(ForgeDirection from, FluidStack resource, boolean doFill) {
            if (resource == null || resource.getFluid() == null || resource.amount <= 0) {
                return 0;
            }
            if (!sameFluid(storedFluid, resource.getFluid())) {
                if (storedAmount > 0) {
                    return 0;
                }
                storedFluid = resource.getFluid();
            }
            int accepted = Math.min(8000 - storedAmount, resource.amount);
            if (doFill && accepted > 0) {
                storedAmount += accepted;
            }
            return accepted;
        }

        @Override
        public FluidStack drain(ForgeDirection from, FluidStack resource, boolean doDrain) {
            if (resource == null || storedFluid == null || !sameFluid(storedFluid, resource.getFluid())) {
                return null;
            }
            int drained = Math.min(resource.amount, storedAmount);
            if (doDrain && drained > 0) {
                storedAmount -= drained;
                if (storedAmount <= 0) {
                    storedAmount = 0;
                    storedFluid = null;
                }
            }
            return ProcessingTestSupport.fluidStack(storedFluid == null ? resource.getFluid() : storedFluid, drained);
        }

        @Override
        public FluidStack drain(ForgeDirection from, int maxDrain, boolean doDrain) {
            if (storedFluid == null || maxDrain <= 0 || storedAmount <= 0) {
                return null;
            }
            int drained = Math.min(maxDrain, storedAmount);
            if (doDrain) {
                storedAmount -= drained;
                if (storedAmount <= 0) {
                    storedAmount = 0;
                    storedFluid = null;
                }
            }
            return ProcessingTestSupport.fluidStack(storedFluid == null ? null : storedFluid, drained);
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
        public net.minecraftforge.fluids.FluidTankInfo[] getTankInfo(ForgeDirection from) {
            FluidStack stack = storedFluid == null || storedAmount <= 0 ? null
                : ProcessingTestSupport.fluidStack(storedFluid, storedAmount);
            return new net.minecraftforge.fluids.FluidTankInfo[] {
                new net.minecraftforge.fluids.FluidTankInfo(stack, 8000) };
        }
    }

    @Test
    void pickerOptionsValidateKnownCategoriesAndRejectForgedPayloads() {
        assertTrue(MachinePickerOptions.valid("", ""));
        assertTrue(MachinePickerOptions.valid(null, null));
        assertTrue(MachinePickerOptions.valid(FurnaceMachineTarget.TYPE, FurnaceMachineTarget.TYPE));
        assertTrue(MachinePickerOptions.valid(Ae2InscriberTarget.MACHINE_TYPE, Ae2InscriberTarget.MACHINE_TYPE));
        assertTrue(MachinePickerOptions.valid("", TaughtRecipe.ANY_MACHINE));
        assertFalse(MachinePickerOptions.valid("scc_not_a_machine", ""));
        assertFalse(MachinePickerOptions.valid("", "scc_not_a_machine"));
        assertFalse(MachinePickerOptions.valid(FurnaceMachineTarget.TYPE, "scc_not_a_machine"));
        assertFalse(MachinePickerOptions.valid(repeat('a', 200), ""));
        assertFalse(MachinePickerOptions.valid("minecraft:furnace@", ""));
        assertFalse(MachinePickerOptions.valid("minecraft:furnace@x", ""));

        List<String> categories = MachinePickerOptions.categories();
        assertTrue(categories.contains(FurnaceMachineTarget.TYPE));
        assertTrue(categories.contains(Ae2InscriberTarget.MACHINE_TYPE));
        assertTrue(categories.contains(TaughtRecipe.ANY_MACHINE));
        List<MachinePickerOptions.Entry> entries = MachinePickerOptions.entries();
        assertFalse(entries.isEmpty());
        boolean furnace = false;
        for (MachinePickerOptions.Entry entry : entries) {
            if (FurnaceMachineTarget.TYPE.equals(entry.category)) {
                furnace = true;
                assertEquals("minecraft:furnace", entry.machine);
            }
        }
        assertTrue(furnace);
    }

    private static String repeat(char c, int count) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < count; i++) {
            text.append(c);
        }
        return text.toString();
    }

    @Test
    void machinePickAndStationItemPacketsRoundTripAndRejectOversizedBuffers() {
        ByteBuf good = Unpooled.buffer();
        new MachinePickMessage(10, 64, -5, "minecraft:furnace", "minecraft:furnace").toBytes(good);
        MachinePickMessage pick = new MachinePickMessage();
        pick.fromBytes(good);
        assertTrue(pick.isValid());

        MachinePickMessage bad = new MachinePickMessage();
        bad.fromBytes(Unpooled.buffer(2048));
        assertFalse(bad.isValid());

        Item stationItem = item("station_packet_item");
        NBTTagCompound keyTag = RecipeNbt.writeKey(key(stationItem));
        ByteBuf keyed = Unpooled.buffer();
        new StationItemMessage(1, 2, 3, 1, keyTag).toBytes(keyed);
        StationItemMessage keyedRead = new StationItemMessage();
        keyedRead.fromBytes(keyed);
        assertTrue(keyedRead.isValid());

        ByteBuf cleared = Unpooled.buffer();
        new StationItemMessage(1, 2, 3, 0, null).toBytes(cleared);
        StationItemMessage clearedRead = new StationItemMessage();
        clearedRead.fromBytes(cleared);
        assertTrue(clearedRead.isValid());

        StationItemMessage oversized = new StationItemMessage();
        oversized.fromBytes(Unpooled.buffer(5000));
        assertFalse(oversized.isValid());

        ByteBuf malformed = Unpooled.buffer();
        malformed.writeInt(1);
        malformed.writeInt(2);
        malformed.writeInt(3);
        malformed.writeByte(0);
        malformed.writeBoolean(true);
        malformed.writeShort(10);
        StationItemMessage broken = new StationItemMessage();
        broken.fromBytes(malformed);
        assertFalse(broken.isValid());
    }

    @Test
    void portsCycleModesCarryInventoryAndFluidsAndPersist() {
        BlockProcessingCalculator block = new BlockProcessingCalculator(SccTier.BASIC);
        ProcessingTestSupport.registerBlock(block, "scc_unofficial:test_port_calculator");
        FakeWorldMap world = FakeWorldMap.create();
        TileEntityProcessingCalculator tile = new TileEntityProcessingCalculator(SccTier.BASIC);
        tile.setFluidStackFactory(TEST_STACKS);
        world.put(0, 64, 0, block, tile);
        StorageTile storage = new StorageTile();
        world.put(1, 64, 0, DistributorTestBlocks.STONE, storage);

        assertNull(tile.togglePort(1, 0, 0));
        assertEquals(
            1,
            tile.ports()
                .size());
        CustomPort port = tile.ports()
            .get(0);
        assertEquals(1, port.dx());
        assertEquals(0, port.dy());
        assertEquals(0, port.dz());
        assertEquals(ForgeDirection.UP.ordinal(), port.face());
        assertEquals(CustomPort.MODE_BOTH, port.mode());
        assertTrue(tile.portEmpty(0));
        assertTrue(tile.portAcceptsItems(0));

        Item a = item("port_item");
        assertEquals(2, tile.insertPortItem(0, -1, key(a), 2, false));
        assertFalse(tile.portEmpty(0));
        assertEquals(2, tile.countPortItem(0, key(a)));
        assertEquals(1, tile.insertPortItem(0, -1, key(a), 1, true));
        assertEquals(2, tile.countPortItem(0, key(a)), "simulate does not insert");
        assertEquals(1, tile.insertPortItem(0, -1, key(a), 1, false));
        assertEquals(3, tile.countPortItem(0, key(a)));
        assertEquals(0, tile.insertPortItem(1, -1, key(a), 1, false), "bad port index");
        FlowHost.ItemStackHolder holder = tile.extractPortItem(0, key(a), 1, false);
        assertNotNull(holder);
        assertEquals(1, holder.count());
        assertEquals(2, storage.getStackInSlot(0).stackSize);

        Fluid fluid = new Fluid("scc_port_test_fluid");
        FluidNames.nameOf(fluid);
        FluidKey fluidKey = FluidKey.of(fluid, null);
        assertEquals(500, tile.fillPortFluid(0, fluidKey, 500, false));
        assertEquals(500, tile.countPortFluid(0, fluidKey));
        assertEquals(500, tile.fillPortFluid(0, fluidKey, 500, true), "simulate does not change the tank");
        assertEquals(500, tile.drainPortFluid(0, fluidKey, 500, false));
        assertEquals(0, tile.countPortFluid(0, fluidKey));
        assertEquals(0, tile.drainPortFluid(0, fluidKey, 500, false));

        assertEquals("range", tile.togglePort(17, 0, 0));
        world.put(0, 65, 0, block, null);
        assertEquals("own", tile.togglePort(0, 1, 0));
        world.put(0, 64, 2, DistributorTestBlocks.STONE, null);
        assertEquals("noaccess", tile.togglePort(0, 0, 2));

        NBTTagCompound state = tile.captureState();
        TileEntityProcessingCalculator copy = new TileEntityProcessingCalculator(SccTier.BASIC);
        copy.setFluidStackFactory(TEST_STACKS);
        copy.applyState(state);
        assertEquals(
            1,
            copy.ports()
                .size());
        assertEquals(
            1,
            copy.ports()
                .get(0)
                .dx());

        assertNull(tile.togglePort(1, 0, 0));
        assertEquals(
            CustomPort.MODE_IN,
            tile.ports()
                .get(0)
                .mode());
        assertTrue(tile.portAcceptsItems(0), "input-only port accepts inserts");
        assertNull(tile.togglePort(1, 0, 0));
        assertEquals(
            CustomPort.MODE_OUT,
            tile.ports()
                .get(0)
                .mode());
        assertFalse(tile.portAcceptsItems(0), "output-only port refuses inserts");
        assertNull(tile.togglePort(1, 0, 0));
        assertEquals(
            CustomPort.MODE_FUEL,
            tile.ports()
                .get(0)
                .mode());
        assertNull(tile.togglePort(1, 0, 0));
        assertTrue(
            tile.ports()
                .isEmpty());
    }

    @Test
    void portsStopAtSixteenAndRejectUnloadedTargets() {
        BlockProcessingCalculator block = new BlockProcessingCalculator(SccTier.BASIC);
        FakeWorldMap world = FakeWorldMap.create();
        TileEntityProcessingCalculator tile = new TileEntityProcessingCalculator(SccTier.BASIC);
        tile.setFluidStackFactory(TEST_STACKS);
        world.put(0, 64, 0, DistributorTestBlocks.STONE, tile);
        for (int i = 1; i <= 16; i++) {
            world.put(i, 64, 0, DistributorTestBlocks.STONE, new StorageTile());
            assertNull(tile.togglePort(i, 0, 0));
        }
        assertEquals(
            16,
            tile.ports()
                .size());
        world.put(0, 64, 1, DistributorTestBlocks.STONE, new StorageTile());
        assertEquals("full", tile.togglePort(0, 0, 1));

        world.unload(0, 64, 1);
        TileEntityProcessingCalculator other = new TileEntityProcessingCalculator(SccTier.BASIC);
        other.setFluidStackFactory(TEST_STACKS);
        world.put(0, 64, 0, block, other);
        assertEquals("range", other.togglePort(0, 0, 1));
        assertEquals(
            0,
            other.ports()
                .size());
    }
}
