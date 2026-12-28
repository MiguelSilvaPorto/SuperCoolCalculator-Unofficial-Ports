/*
 * Part of Super Cool Calculator (Unofficial Port).
 */
package io.github.miguelsilvaporto.sccport.tools;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityHopper;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.Test;

import cofh.api.energy.IEnergyContainerItem;
import cofh.api.energy.IEnergyReceiver;
import io.github.miguelsilvaporto.sccport.tools.ToolsTestSupport.TestPlayer;
import io.github.miguelsilvaporto.sccport.tools.ToolsTestSupport.TestWorld;

class SocketTest {

    private static final class Rod extends Item implements IEnergyContainerItem {

        private final int capacity;

        Rod(int capacity) {
            this.capacity = capacity;
        }

        @Override
        public int receiveEnergy(ItemStack container, int maxReceive, boolean simulate) {
            return 0;
        }

        @Override
        public int extractEnergy(ItemStack container, int maxExtract, boolean simulate) {
            return 0;
        }

        @Override
        public int getEnergyStored(ItemStack container) {
            return 0;
        }

        @Override
        public int getMaxEnergyStored(ItemStack container) {
            return capacity;
        }
    }

    private static final Item ROD = ToolsTestSupport
        .register(new Rod(50000).setUnlocalizedName("rod"), "scc_tools_test:rod");
    private static final Block PLAIN = new Block(Material.iron) {}.setBlockName("socket_plain");

    private static final class Machine extends TileEntity implements IEnergyReceiver {

        long stored;
        long capacity;

        @Override
        public int receiveEnergy(ForgeDirection from, int maxReceive, boolean simulate) {
            assertSame(ForgeDirection.DOWN, from);
            int taken = (int) Math.min(maxReceive, capacity - stored);
            if (!simulate) {
                stored += taken;
            }
            return taken;
        }

        @Override
        public int getEnergyStored(ForgeDirection from) {
            return (int) stored;
        }

        @Override
        public int getMaxEnergyStored(ForgeDirection from) {
            return (int) capacity;
        }

        @Override
        public boolean canConnectEnergy(ForgeDirection from) {
            return from == ForgeDirection.DOWN;
        }
    }

    private static TileEntityEnergizingSocket socket(TestWorld world) {
        TileEntityEnergizingSocket socket = SocketCompat.createTile();
        world.put(0, 0, 0, PLAIN, socket);
        return socket;
    }

    @Test
    void rodsSetRateAndRoomAndExternalPowerKeepsToBoth() {
        TileEntityEnergizingSocket socket = socket(ToolsTestSupport.world());
        assertTrue(socket instanceof IEnergyReceiver);
        assertEquals(0, socket.receiveExternal(1000, false));
        assertTrue(socket.insertRod(new ItemStack(ROD, 5)));
        assertTrue(socket.insertRod(new ItemStack(ROD)));
        assertEquals(2, socket.rodCount());
        assertEquals(100, socket.rate());
        assertEquals(100000, socket.capacity());
        assertEquals(100, socket.receiveExternal(1000, true));
        assertEquals(0, socket.energy());
        assertEquals(100, socket.receiveExternal(1000, false));
        assertEquals(100, socket.energy());
        assertFalse(socket.insertRod(new ItemStack(ToolsTestSupport.DIRT)));
    }

    @Test
    void statesFollowTheOriginalAndNoEnergyIsMade() {
        TestWorld world = ToolsTestSupport.world();
        TileEntityEnergizingSocket socket = socket(world);
        socket.updateEntity();
        assertEquals(SocketState.STATE_NO_RODS, socket.socketStateValue());
        socket.insertRod(new ItemStack(ROD));
        socket.updateEntity();
        assertEquals(SocketState.STATE_NO_TARGET, socket.socketStateValue());
        Machine machine = new Machine();
        world.put(0, 1, 0, PLAIN, machine);
        socket.updateEntity();
        assertEquals(SocketState.STATE_IDLE, socket.socketStateValue());
        machine.capacity = 120;
        socket.updateEntity();
        assertEquals(SocketState.STATE_NO_POWER, socket.socketStateValue());
        for (int i = 0; i < 4; i++) {
            socket.receiveExternal(50, false);
        }
        for (int i = 1; i < 20; i++) {
            socket.updateEntity();
            assertEquals(SocketState.STATE_WARMUP, socket.socketStateValue(), "tick " + i);
            assertEquals(0, machine.stored);
        }
        socket.updateEntity();
        assertEquals(SocketState.STATE_CHARGING, socket.socketStateValue());
        assertEquals(50, machine.stored);
        assertTrue(socket.beaming());
        for (int i = 0; i < 40; i++) {
            socket.updateEntity();
            assertEquals(200, machine.stored + socket.energy());
        }
        assertEquals(120, machine.stored);
        assertFalse(socket.beaming());
        assertEquals(SocketState.STATE_IDLE, socket.socketStateValue());
    }

    @Test
    void chargingSendsAboutOnePacketASecond() {
        TestWorld world = ToolsTestSupport.world();
        TileEntityEnergizingSocket socket = socket(world);
        socket.insertRod(new ItemStack(ROD));
        Machine machine = new Machine();
        machine.capacity = Integer.MAX_VALUE;
        world.put(0, 1, 0, PLAIN, machine);
        for (int i = 0; i < 100; i++) {
            socket.receiveExternal(40, false);
            socket.updateEntity();
        }
        world.updates = 0;
        for (int i = 0; i < 200; i++) {
            socket.receiveExternal(40, false);
            socket.updateEntity();
        }
        assertTrue(world.updates <= 10, world.updates + " packets in ten seconds");
    }

    @Test
    void contentSurvivesARestartInTheMiddleOfWork() {
        TestWorld world = ToolsTestSupport.world();
        TileEntityEnergizingSocket socket = socket(world);
        for (int i = 0; i < 8; i++) {
            socket.insertRod(new ItemStack(ROD));
        }
        assertFalse(socket.insertRod(new ItemStack(ROD)), "eight at most");
        socket.receiveExternal(400, false);
        Machine machine = new Machine();
        machine.capacity = 1000;
        world.put(0, 1, 0, PLAIN, machine);
        for (int i = 0; i < 7; i++) {
            socket.updateEntity();
        }
        NBTTagCompound tag = new NBTTagCompound();
        socket.writeState(tag);
        world.unloaded = true;
        TileEntityEnergizingSocket loaded = SocketCompat.createTile();
        loaded.setWorldObj(world);
        loaded.readState(tag);
        loaded.validate();
        assertEquals(7, loaded.warm(), "goes on warming up where it stopped");
        assertEquals(400, loaded.energy());
        assertEquals(8, loaded.rodCount());
        assertEquals(400, loaded.energy());
        world.unloaded = false;
        assertEquals(
            8,
            loaded.drainRods()
                .size());
        assertEquals(
            0,
            loaded.drainRods()
                .size());
    }

    @Test
    void hoppersOnlyPutRodsIn() {
        TileEntityEnergizingSocket socket = socket(ToolsTestSupport.world());
        ItemStack three = new ItemStack(ROD, 3);
        ItemStack rest = TileEntityHopper.func_145889_a(socket, three, 1);
        assertNull(rest);
        assertEquals(3, socket.rodCount());
        ItemStack dirt = TileEntityHopper.func_145889_a(socket, new ItemStack(ToolsTestSupport.DIRT, 2), 1);
        assertEquals(2, dirt.stackSize);
        for (int slot : socket.getAccessibleSlotsFromSide(0)) {
            assertFalse(socket.canExtractItem(slot, socket.getStackInSlot(slot), 0));
        }
        // A pipe that asks nobody keeps its items inside the block, not in the void.
        socket.setInventorySlotContents(7, new ItemStack(ToolsTestSupport.DIRT, 9));
        int dirtOut = 0;
        for (ItemStack stack : socket.drainRods()) {
            dirtOut += stack.getItem() == ToolsTestSupport.DIRT ? stack.stackSize : 0;
        }
        assertEquals(9, dirtOut);
    }

    private static int rods(TestPlayer player, TileEntityEnergizingSocket socket) {
        int count = 0;
        for (ItemStack stack : player.inventory.mainInventory) {
            count += stack == null ? 0 : stack.stackSize;
        }
        for (int i = 0; i < 8; i++) {
            count += socket.getStackInSlot(i) == null ? 0 : socket.getStackInSlot(i).stackSize;
        }
        for (ItemStack stack : player.dropped) {
            count += stack.stackSize;
        }
        return count + (player.inventory.getItemStack() == null ? 0 : player.inventory.getItemStack().stackSize);
    }

    @Test
    void randomClicksKeepEveryRodAndOnePerSlot() {
        for (int seed = 0; seed < 40; seed++) {
            Random random = new Random(seed);
            TestWorld world = ToolsTestSupport.world();
            TileEntityEnergizingSocket socket = socket(world);
            TestPlayer player = ToolsTestSupport.player(world);
            for (int i = 0; i < 36; i++) {
                player.inventory.mainInventory[i] = random.nextBoolean() ? null
                    : new ItemStack(ROD, 1 + random.nextInt(64));
            }
            int before = rods(player, socket);
            ContainerEnergizingSocket container = new ContainerEnergizingSocket(
                player.inventory,
                socket,
                world,
                0,
                0,
                0);
            for (int step = 0; step < 300; step++) {
                int mode = new int[] { 0, 0, 1, 1, 2, 4, 6 }[random.nextInt(7)];
                container.slotClick(
                    random.nextInt(ContainerEnergizingSocket.SLOT_COUNT),
                    mode == 2 ? random.nextInt(9) : random.nextInt(2),
                    mode,
                    player);
                assertEquals(before, rods(player, socket), "seed " + seed + " step " + step);
                for (int i = 0; i < 8; i++) {
                    assertTrue(socket.getStackInSlot(i) == null || socket.getStackInSlot(i).stackSize == 1);
                }
            }
        }
    }

    @Test
    void windowPlacesOfTheOriginal() {
        assertEquals("14,22 32,22 14,40 128,22 146,40", at(0) + " " + at(1) + " " + at(2) + " " + at(4) + " " + at(7));
    }

    private static String at(int rod) {
        return ContainerEnergizingSocket.rodX(rod) + "," + ContainerEnergizingSocket.rodY(rod);
    }
}
