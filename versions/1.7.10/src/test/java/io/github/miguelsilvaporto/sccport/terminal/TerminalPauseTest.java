package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.AbstractMap;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;

import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.BlockStorageConnector;
import io.github.miguelsilvaporto.sccport.block.BlockStorageTerminal;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageConnector;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageTerminal;
import io.github.miguelsilvaporto.sccport.order.AvailableServer;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import sun.misc.Unsafe;

/** A paused stock comparison must stop the window's fluid and order work, and go on afterwards. */
class TerminalPauseTest {

    private static final Unsafe UNSAFE;

    static {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            UNSAFE = (Unsafe) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static final class QuietNetwork extends SimpleNetworkWrapper {

        QuietNetwork() {
            super("scc_terminal_pause_test");
        }

        @Override
        public void sendTo(IMessage message, EntityPlayerMP player) {}

        @Override
        public void sendToAll(IMessage message) {}
    }

    private static final class FakeWorld extends World {

        private Map<Long, Block> blocks;
        private Map<Long, Integer> metadata;
        private Map<Long, TileEntity> tiles;
        long time;

        private FakeWorld() {
            super(null, "", (WorldSettings) null, (WorldProvider) null, null);
        }

        static FakeWorld create() {
            try {
                FakeWorld world = (FakeWorld) UNSAFE.allocateInstance(FakeWorld.class);
                world.blocks = new HashMap<Long, Block>();
                world.metadata = new HashMap<Long, Integer>();
                world.tiles = new HashMap<Long, TileEntity>();
                world.isRemote = false;
                return world;
            } catch (InstantiationException e) {
                throw new IllegalStateException(e);
            }
        }

        private static long key(int x, int y, int z) {
            return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | ((long) y & 0xFFFL);
        }

        void put(int x, int y, int z, Block block, int meta, TileEntity tile) {
            long key = key(x, y, z);
            blocks.put(Long.valueOf(key), block);
            metadata.put(Long.valueOf(key), Integer.valueOf(meta));
            if (tile != null) {
                tile.xCoord = x;
                tile.yCoord = y;
                tile.zCoord = z;
                tile.blockType = block;
                tile.setWorldObj(this);
                tiles.put(Long.valueOf(key), tile);
            }
        }

        @Override
        public boolean blockExists(int x, int y, int z) {
            return blocks.containsKey(Long.valueOf(key(x, y, z)));
        }

        @Override
        public Block getBlock(int x, int y, int z) {
            Block block = blocks.get(Long.valueOf(key(x, y, z)));
            return block == null ? Blocks.air : block;
        }

        @Override
        public int getBlockMetadata(int x, int y, int z) {
            Integer meta = metadata.get(Long.valueOf(key(x, y, z)));
            return meta == null ? 0 : meta.intValue();
        }

        @Override
        public TileEntity getTileEntity(int x, int y, int z) {
            return tiles.get(Long.valueOf(key(x, y, z)));
        }

        @Override
        public long getTotalWorldTime() {
            return time;
        }

        @Override
        protected IChunkProvider createChunkProvider() {
            return null;
        }

        @Override
        protected int func_152379_p() {
            return 0;
        }

        @Override
        public Entity getEntityByID(int id) {
            return null;
        }
    }

    /** An inventory that is slow to scan and a fluid handler that counts how often it is asked. */
    private static final class SlowTank extends TileEntity implements IInventory, IFluidHandler {

        private final ItemStack[] slots = new ItemStack[4];
        int tankInfoCalls;

        @Override
        public int getSizeInventory() {
            return slots.length;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            try {
                Thread.sleep(2L);
            } catch (InterruptedException e) {
                Thread.currentThread()
                    .interrupt();
            }
            return slots[slot];
        }

        @Override
        public ItemStack decrStackSize(int index, int count) {
            return null;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int index) {
            return null;
        }

        @Override
        public void setInventorySlotContents(int index, ItemStack stack) {
            slots[index] = stack;
        }

        @Override
        public String getInventoryName() {
            return "slow_tank";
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
        public void markDirty() {}

        @Override
        public boolean isUseableByPlayer(net.minecraft.entity.player.EntityPlayer player) {
            return true;
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int index, ItemStack stack) {
            return true;
        }

        @Override
        public int fill(ForgeDirection from, FluidStack resource, boolean doFill) {
            return 0;
        }

        @Override
        public FluidStack drain(ForgeDirection from, FluidStack resource, boolean doDrain) {
            return null;
        }

        @Override
        public FluidStack drain(ForgeDirection from, int maxDrain, boolean doDrain) {
            return null;
        }

        @Override
        public boolean canFill(ForgeDirection from, Fluid fluid) {
            return false;
        }

        @Override
        public boolean canDrain(ForgeDirection from, Fluid fluid) {
            return false;
        }

        @Override
        public FluidTankInfo[] getTankInfo(ForgeDirection from) {
            tankInfoCalls++;
            return new FluidTankInfo[0];
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<Object, Object> availableNetworks() throws Exception {
        Field field = AvailableServer.class.getDeclaredField("NETWORKS");
        field.setAccessible(true);
        return (Map<Object, Object>) field.get(null);
    }

    @Test
    void pausedTicksSkipFluidAndOrderWorkAndResumeAfterThePause() throws Exception {
        NetworkCache.clear();
        StockLog.clear();
        AvailableServer.reset();
        SimpleNetworkWrapper previousNetwork = SccPort.network;
        SccPort.network = (SimpleNetworkWrapper) UNSAFE.allocateInstance(QuietNetwork.class);
        try {
            FakeWorld world = FakeWorld.create();
            BlockStorageTerminal terminalBlock = new BlockStorageTerminal();
            BlockStorageConnector connectorBlock = new BlockStorageConnector();
            TileEntityStorageTerminal terminalTile = new TileEntityStorageTerminal();
            TileEntityStorageConnector connectorTile = new TileEntityStorageConnector(ForgeDirection.EAST.ordinal());
            SlowTank tank = new SlowTank();
            world.put(0, 64, 0, terminalBlock, 0, terminalTile);
            world.put(1, 64, 0, connectorBlock, ForgeDirection.EAST.ordinal(), connectorTile);
            world.put(2, 64, 0, Blocks.air, 0, tank);

            EntityPlayerMP player = (EntityPlayerMP) UNSAFE.allocateInstance(EntityPlayerMP.class);
            player.worldObj = world;
            player.inventory = new InventoryPlayer(null);
            ContainerTerminal container = new ContainerTerminal(player, world, 0, 64, 0, false);
            Field serverSide = ContainerTerminal.class.getDeclaredField("serverSide");
            serverSide.setAccessible(true);
            UNSAFE.putBoolean(container, UNSAFE.objectFieldOffset(serverSide), true);
            AvailableServer.playerOpenedTerminal(player, world, 0, 64, 0);

            NetworkView network = NetworkCache.view(world, 0, 64, 0);
            assertNotNull(network);
            StockLog log = StockLog.of(network);
            Map<ItemKey, Long> expensive = new AbstractMap<ItemKey, Long>() {

                @Override
                public Set<Entry<ItemKey, Long>> entrySet() {
                    try {
                        Thread.sleep(12L);
                    } catch (InterruptedException e) {
                        Thread.currentThread()
                            .interrupt();
                    }
                    return Collections.emptySet();
                }
            };
            log.look(expensive, 0L, 0L);
            Field pauseField = StockLog.class.getDeclaredField("pauseUntil");
            pauseField.setAccessible(true);
            long pauseUntil = ((Long) pauseField.get(log)).longValue();
            assertTrue(pauseUntil > 1L, "the expensive comparison must pause: pauseUntil=" + pauseUntil);

            Method checkNetwork = ContainerTerminal.class.getDeclaredMethod("checkNetwork");
            checkNetwork.setAccessible(true);
            Field wanted = ContainerTerminal.class.getDeclaredField("listCheckWanted");
            wanted.setAccessible(true);
            int fluidCalls = tank.tankInfoCalls;
            for (long tick = 1L; tick < pauseUntil; tick++) {
                world.time = tick;
                checkNetwork.invoke(container);
                assertEquals(fluidCalls, tank.tankInfoCalls, "paused tick " + tick + " still polled fluids");
                assertTrue(availableNetworks().isEmpty(), "paused tick " + tick + " still polled orders");
                assertFalse(
                    ((Boolean) wanted.get(container)).booleanValue(),
                    "paused tick " + tick + " still wants the list again next tick");
            }

            world.time = pauseUntil;
            checkNetwork.invoke(container);
            assertTrue(tank.tankInfoCalls > fluidCalls, "fluid list was not polled again after the pause");
            assertEquals(1, availableNetworks().size(), "order availability was not polled again after the pause");
            assertFalse(((Boolean) wanted.get(container)).booleanValue());
        } finally {
            SccPort.network = previousNetwork;
            AvailableServer.reset();
            NetworkCache.clear();
            StockLog.clear();
        }
    }
}
