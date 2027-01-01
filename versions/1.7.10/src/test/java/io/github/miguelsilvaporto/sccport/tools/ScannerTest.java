/*
 * Part of Super Cool Calculator (Unofficial Port).
 */
package io.github.miguelsilvaporto.sccport.tools;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageConnector;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;
import io.github.miguelsilvaporto.sccport.tools.ToolsTestSupport.TestPlayer;
import io.github.miguelsilvaporto.sccport.tools.ToolsTestSupport.TestWorld;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

class ScannerTest {

    private static final Block BOX = new Block(Material.wood) {}.setBlockName("scanner_box");
    private static final Fluid OIL = new Fluid("scanner_oil");

    private static final class Box extends TileEntityChest {

        private final ItemStack[] stacks = new ItemStack[27];

        @Override
        public ItemStack getStackInSlot(int index) {
            return stacks[index];
        }

        @Override
        public int getSizeInventory() {
            return stacks.length;
        }
    }

    private static final class Tank extends TileEntity implements IFluidHandler {

        private final ForgeDirection open;

        Tank(ForgeDirection open) {
            this.open = open;
        }

        @Override
        public int fill(ForgeDirection from, FluidStack resource, boolean doFill) {
            throw new AssertionError("the scanner only reads");
        }

        @Override
        public FluidStack drain(ForgeDirection from, FluidStack resource, boolean doDrain) {
            throw new AssertionError("the scanner only reads");
        }

        @Override
        public FluidStack drain(ForgeDirection from, int maxDrain, boolean doDrain) {
            throw new AssertionError("the scanner only reads");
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
        public FluidTankInfo[] getTankInfo(ForgeDirection from) {
            if (from != open) {
                return new FluidTankInfo[0];
            }
            FluidTankInfo half = new FluidTankInfo(oil(1500), 4000);
            return new FluidTankInfo[] { half, new FluidTankInfo(null, 4000), half };
        }
    }

    private static FluidStack oil(int amount) {
        return io.github.miguelsilvaporto.sccport.fluid.FluidTestStacks.stack(OIL, amount);
    }

    private static Box box(TestWorld world, int x, ItemStack... stacks) {
        Box box = new Box();
        System.arraycopy(stacks, 0, box.stacks, 0, stacks.length);
        world.put(x, 0, 0, BOX, box);
        return box;
    }

    private static long count(ScannerContents.Result result, Item item) {
        Long count = result.items()
            .get(ItemKey.of(new ItemStack(item)));
        return count == null ? 0L : count.longValue();
    }

    @Test
    void sumsTheItemsOfABlockLargestFirst() {
        TestWorld world = ToolsTestSupport.world();
        box(
            world,
            0,
            new ItemStack(ToolsTestSupport.PICK),
            new ItemStack(ToolsTestSupport.DIRT, 64),
            null,
            new ItemStack(ToolsTestSupport.DIRT, 6));
        for (int face = -1; face < 6; face++) {
            ScannerContents.Result result = ScannerContents.read(world, 0, 0, 0, -1, face);
            assertTrue(result.found());
            assertEquals(70L, count(result, ToolsTestSupport.DIRT));
            assertEquals(1L, count(result, ToolsTestSupport.PICK));
            assertEquals(
                ToolsTestSupport.DIRT,
                result.items()
                    .keySet()
                    .iterator()
                    .next()
                    .getItem());
        }
    }

    @Test
    void tanksAreReadThroughTheFaceAndWithoutOne() {
        TestWorld world = ToolsTestSupport.world();
        world.put(0, 0, 0, BOX, new Tank(ForgeDirection.UP));
        world.put(1, 0, 0, BOX, new Tank(ForgeDirection.UNKNOWN));
        assertEquals("[3000]", amounts(ScannerContents.read(world, 0, 0, 0, -1, 1)));
        assertEquals("[]", amounts(ScannerContents.read(world, 0, 0, 0, -1, 2)));
        assertTrue(
            ScannerContents.read(world, 0, 0, 0, -1, 2)
                .found(),
            "an empty tank is a tank");
        assertEquals("[3000]", amounts(ScannerContents.read(world, 1, 0, 0, -1, 2)));
    }

    private static String amounts(ScannerContents.Result result) {
        return new ArrayList<Long>(
            result.fluids()
                .values()).toString();
    }

    @Test
    void blocksWithoutStorageAreReported() {
        TestWorld world = ToolsTestSupport.world();
        world.put(0, 0, 0, BOX, null);
        assertFalse(
            ScannerContents.read(world, 0, 0, 0, -1, 1)
                .found());
        TestPlayer player = ToolsTestSupport.player(world);
        assertTrue(new PortableScannerItem().onItemUse(null, player, world, 0, 0, 0, 1, 0, 0, 0));
        assertEquals("[scc.msg.scanner.nothing]", player.actionBars.toString());
        box(world, 0);
        new PortableScannerItem().onItemUse(null, player, world, 0, 0, 0, 1, 0, 0, 0);
        assertEquals(1, player.actionBars.size());
        assertTrue(player.messages.isEmpty());
    }

    @Test
    void aConnectorShowsItsOwnTargetNotTheNetwork() {
        TestWorld world = ToolsTestSupport.world();
        box(world, 1, new ItemStack(ToolsTestSupport.DIRT, 5));
        box(world, -1, new ItemStack(ToolsTestSupport.DIRT, 40));
        TileEntityCable cable = new TileEntityCable(true);
        world.put(0, 0, 0, BOX, cable);
        cable.addPart(5, new ConnectorState());
        cable.addPart(4, new ConnectorState());
        assertEquals(5L, count(ScannerContents.read(world, 0, 0, 0, 5, 1), ToolsTestSupport.DIRT));
        assertEquals(40L, count(ScannerContents.read(world, 0, 0, 0, 4, 1), ToolsTestSupport.DIRT));
        assertFalse(
            ScannerContents.read(world, 0, 0, 0, -1, 1)
                .found(),
            "a bare cable holds nothing");
        world.put(2, 0, 0, BOX, new TileEntityStorageConnector(4));
        assertEquals(5L, count(ScannerContents.read(world, 2, 0, 0, -1, 1), ToolsTestSupport.DIRT));
    }

    @Test
    void refreshNeedsALoadedBlockNearbyThatMayBeTouched() {
        TestWorld world = ToolsTestSupport.world();
        box(world, 0);
        TestPlayer player = ToolsTestSupport.player(world);
        player.posX = 16.4D;
        player.posY = 0.5D;
        player.posZ = 0.5D;
        assertTrue(ScannerServer.refresh(player, 0, 0, 0, -1, 1));
        player.posX = 16.6D;
        assertFalse(ScannerServer.refresh(player, 0, 0, 0, -1, 1), "more than 16 blocks away");
        player.posX = 1.0D;
        world.forbidden = true;
        assertFalse(ScannerServer.refresh(player, 0, 0, 0, -1, 1));
        world.forbidden = false;
        world.unloaded = true;
        assertFalse(ScannerServer.refresh(player, 0, 0, 0, -1, 1), "never loads a chunk");
    }

    @Test
    void atMostTwoThousandKindsAndTheLargestStay() {
        Random random = new Random(3L);
        Map<ItemKey, Long> many = new LinkedHashMap<ItemKey, Long>();
        for (int i = 0; i < 2500; i++) {
            ItemStack stack = new ItemStack(ToolsTestSupport.DIRT, 1, i);
            NBTTagCompound tag = new NBTTagCompound();
            tag.setLong("noise", random.nextLong());
            stack.setTagCompound(tag);
            many.put(ItemKey.of(stack), Long.valueOf(i + 1L));
        }
        Map<ItemKey, Long> sorted = ScannerContents.sortItems(many);
        assertEquals(2000, sorted.size());
        List<Long> counts = new ArrayList<Long>(sorted.values());
        assertEquals(2500L, counts.get(0));
        assertEquals(501L, counts.get(1999));

        ScannerContents.Result result = new ScannerContents.Result("t", sorted, null, true);
        assertEquals(
            sorted,
            TerminalItemCodec.decode(ScannerServer.encode(result, ScannerServer.DATA_LIMIT)[0]),
            "a full view goes over whole");
        byte[][] small = ScannerServer.encode(result, 5000);
        assertTrue(small[0].length + small[1].length <= 5000);
        Map<ItemKey, Long> part = TerminalItemCodec.decode(small[0]);
        assertTrue(part.size() > 10);
        assertTrue(part.containsValue(Long.valueOf(2500L)));
    }

    @Test
    void viewSurvivesThePacketAndBrokenOnesAreRefused() {
        ScannerViewMessage view = new ScannerViewMessage(
            -5,
            70,
            9,
            -1,
            3,
            true,
            "Box",
            new byte[] { 1, 2 },
            new byte[1]);
        ByteBuf buffer = Unpooled.buffer();
        view.toBytes(buffer);
        ByteBuf copy = buffer.copy();
        ScannerViewMessage read = new ScannerViewMessage();
        read.fromBytes(buffer);
        assertTrue(read.isValid() && read.isOpen());
        assertEquals(
            "-5 70 9 -1 3 Box 2 1",
            read.x() + " "
                + read.y()
                + " "
                + read.z()
                + " "
                + read.side()
                + " "
                + read.face()
                + " "
                + read.title()
                + " "
                + read.items().length
                + " "
                + read.fluids().length);
        ScannerViewMessage broken = new ScannerViewMessage();
        broken.fromBytes(copy.slice(0, copy.readableBytes() - 1));
        assertFalse(broken.isValid());
    }
}
