package io.github.miguelsilvaporto.sccport.block;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import io.github.miguelsilvaporto.sccport.accelerator.BlockJobAccelerator;
import io.github.miguelsilvaporto.sccport.accelerator.client.AcceleratorRenderer;
import io.github.miguelsilvaporto.sccport.breaking.BlockBreakingCalculator;
import io.github.miguelsilvaporto.sccport.breaking.client.BreakingCalculatorRenderer;
import io.github.miguelsilvaporto.sccport.client.CableRenderer;
import io.github.miguelsilvaporto.sccport.client.TransferCalculatorRenderer;
import io.github.miguelsilvaporto.sccport.crafter.BlockCalculationCrafter;
import io.github.miguelsilvaporto.sccport.crafter.BlockCrafterLattice;
import io.github.miguelsilvaporto.sccport.crafter.BlockCrafterSpire;
import io.github.miguelsilvaporto.sccport.crafter.client.CrafterRenderer;
import io.github.miguelsilvaporto.sccport.distributor.BlockStellarDistributor;
import io.github.miguelsilvaporto.sccport.distributor.client.DistributorRenderer;
import io.github.miguelsilvaporto.sccport.logic.BlockLogicCalculator;
import io.github.miguelsilvaporto.sccport.logic.client.LogicCalculatorRenderer;
import io.github.miguelsilvaporto.sccport.parts.BlockItemCollector;
import io.github.miguelsilvaporto.sccport.parts.BlockRedstoneEmitter;
import io.github.miguelsilvaporto.sccport.parts.BlockToggleBus;
import io.github.miguelsilvaporto.sccport.parts.client.PartsBlockRenderer;
import io.github.miguelsilvaporto.sccport.processing.BlockWallProcessingCalculator;
import io.github.miguelsilvaporto.sccport.processing.client.WallProcessingRenderer;
import io.github.miguelsilvaporto.sccport.security.BlockSecurityTerminal;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakeWorld;
import io.github.miguelsilvaporto.sccport.sky.BlockSkyHarvester;
import io.github.miguelsilvaporto.sccport.sky.client.SkyBlockRenderer;
import io.github.miguelsilvaporto.sccport.terminal.BlockMonitor;
import io.github.miguelsilvaporto.sccport.terminal.BlockNetworkAntenna;
import io.github.miguelsilvaporto.sccport.terminal.BlockTerminalPanel;
import io.github.miguelsilvaporto.sccport.terminal.BlockWirelessReceiver;
import io.github.miguelsilvaporto.sccport.terminal.BlockWirelessTransmitter;
import io.github.miguelsilvaporto.sccport.terminal.client.MonitorBlockRenderer;
import io.github.miguelsilvaporto.sccport.terminal.client.TerminalBlockRenderer;
import io.github.miguelsilvaporto.sccport.terminal.client.TerminalPanelRenderer;
import io.github.miguelsilvaporto.sccport.terminal.client.WirelessBlockRenderer;
import io.github.miguelsilvaporto.sccport.tools.BlockEnergizingSocket;
import io.github.miguelsilvaporto.sccport.tools.client.SocketBlockRenderer;

/**
 * The world renderers really draw the planned wires: a linked gap side adds wire vertices, while
 * no neighbour adds none.
 */
class CableWireRenderTest {

    private IIcon oldCable;

    private static IIcon icon() {
        return new IIcon() {

            @Override
            public int getIconWidth() {
                return 16;
            }

            @Override
            public int getIconHeight() {
                return 16;
            }

            @Override
            public float getMinU() {
                return 0.0F;
            }

            @Override
            public float getMaxU() {
                return 1.0F;
            }

            @Override
            public float getInterpolatedU(double value) {
                return (float) value / 16.0F;
            }

            @Override
            public float getMinV() {
                return 0.0F;
            }

            @Override
            public float getMaxV() {
                return 1.0F;
            }

            @Override
            public float getInterpolatedV(double value) {
                return (float) value / 16.0F;
            }

            @Override
            public String getIconName() {
                return "cable_gap_test";
            }
        };
    }

    @BeforeEach
    void setUp() {
        oldCable = BlockIcons.cable;
        BlockIcons.cable = icon();
    }

    @AfterEach
    void tearDown() {
        BlockIcons.cable = oldCable;
    }

    @Test
    void everyWireRendererDrawsThePlannedWires() {
        int checked = 0;
        for (CableGapsTest.Case testCase : CableGapsTest.cases()) {
            int linkedSide = firstLinkedGapSide(testCase);
            if (linkedSide < 0) {
                continue;
            }
            ISimpleBlockRenderingHandler handler = rendererFor(testCase.block, testCase.meta);
            if (handler == null) {
                continue;
            }
            FakeWorld linked = worldWithTarget(testCase.block, testCase.meta);
            ForgeDirection direction = ForgeDirection.getOrientation(linkedSide);
            linked.put(
                direction.offsetX,
                64 + direction.offsetY,
                direction.offsetZ,
                new BlockCable(),
                BlockCable.META_CABLE);
            FakeWorld plain = worldWithTarget(testCase.block, testCase.meta);
            int withWires = renderVertices(handler, linked, testCase.block, testCase.meta);
            int without = renderVertices(handler, plain, testCase.block, testCase.meta);
            if (testCase.block instanceof BlockStorageConnector) {
                // As in the original a lone connector is its plate; the cable shows once one is put into its block.
                assertEquals(without, withWires, testCase + " side " + linkedSide);
                continue;
            }
            assertTrue(
                withWires > without,
                testCase + " side "
                    + linkedSide
                    + " must draw extra wire vertices ("
                    + withWires
                    + " vs "
                    + without
                    + ")");
            checked++;
        }
        assertTrue(checked >= 25, "must cover every renderer family, checked " + checked);
    }

    @Test
    void plainCableDrawsArmToTheFaceOfACoveredNeighbour() throws Exception {
        FakeWorld world = FakeWorld.create();
        BlockCable plain = new BlockCable();
        world.put(0, 64, 0, plain, BlockCable.META_CABLE, new TileEntityCable(true));
        world.put(1, 64, 0, new BlockCableCovered(), BlockCable.META_CABLE, new TileEntityCable(true));
        Tessellator tessellator = Tessellator.instance;
        try {
            tessellator.startDrawingQuads();
            new CableRenderer(0).renderWorldBlock(world, 0, 64, 0, plain, 0, new RenderBlocks(world));
            int count = vertexCount(tessellator);
            int[] raw = rawBuffer(tessellator);
            boolean reachesFace = false;
            for (int i = 0; i < count; i++) {
                float x = Float.intBitsToFloat(raw[i * 8]);
                float y = Float.intBitsToFloat(raw[i * 8 + 1]);
                float z = Float.intBitsToFloat(raw[i * 8 + 2]);
                if (Math.abs(x - 1.0F) < 1.0E-5F && y >= 64.0F + 6.0F / 16.0F - 1.0E-5F
                    && y <= 64.0F + 10.0F / 16.0F + 1.0E-5F
                    && z >= 6.0F / 16.0F - 1.0E-5F
                    && z <= 10.0F / 16.0F + 1.0E-5F) {
                    reachesFace = true;
                    break;
                }
            }
            assertTrue(reachesFace, "the cable arm must reach the covered cable's face at x=1");
        } finally {
            reset(tessellator);
        }
    }

    @Test
    void acceleratorRendererDrawsTheCoreFromCableWires() throws Exception {
        BlockJobAccelerator accelerator = new BlockJobAccelerator();
        FakeWorld world = worldWithTarget(accelerator, 0);
        world.put(1, 64, 0, new BlockCable(), BlockCable.META_CABLE);
        Tessellator tessellator = Tessellator.instance;
        try {
            tessellator.startDrawingQuads();
            new AcceleratorRenderer(0).renderWorldBlock(world, 0, 64, 0, accelerator, 0, new RenderBlocks(world));
            int count = vertexCount(tessellator);
            int[] raw = rawBuffer(tessellator);
            boolean core = false;
            for (int i = 0; i < count; i++) {
                float x = Float.intBitsToFloat(raw[i * 8]);
                float y = Float.intBitsToFloat(raw[i * 8 + 1]);
                float z = Float.intBitsToFloat(raw[i * 8 + 2]);
                if (Math.abs(x - 6.0F / 16.0F) < 1.0E-5F && Math.abs(y - (64.0F + 6.0F / 16.0F)) < 1.0E-5F
                    && Math.abs(z - 6.0F / 16.0F) < 1.0E-5F) {
                    core = true;
                    break;
                }
            }
            assertTrue(core, "accelerator must draw the shared cable core corner");
        } finally {
            reset(tessellator);
        }
    }

    private static int firstLinkedGapSide(CableGapsTest.Case testCase) {
        for (int side = 0; side < 6; side++) {
            ForgeDirection direction = ForgeDirection.getOrientation(side);
            FakeWorld world = worldWithTarget(testCase.block, testCase.meta);
            world.put(
                direction.offsetX,
                64 + direction.offsetY,
                direction.offsetZ,
                new BlockCable(),
                BlockCable.META_CABLE);
            if (CableWires.plan(testCase.block, testCase.meta, world, 0, 64, 0).armMask != 0) {
                return side;
            }
        }
        return -1;
    }

    private static FakeWorld worldWithTarget(Block block, int meta) {
        FakeWorld world = FakeWorld.create();
        world.put(0, 64, 0, block, meta);
        return world;
    }

    private static ISimpleBlockRenderingHandler rendererFor(Block block, int meta) {
        if (block instanceof BlockStorageConnector) {
            return new CableRenderer(0);
        }
        if (block instanceof BlockTerminalPanel || block instanceof BlockSecurityTerminal) {
            return new TerminalPanelRenderer(0);
        }
        if (block instanceof BlockMonitor) {
            return new MonitorBlockRenderer(0);
        }
        if (block instanceof BlockRedstoneEmitter || block instanceof BlockItemCollector
            || block instanceof BlockToggleBus) {
            return new PartsBlockRenderer(0);
        }
        if (block instanceof BlockNetworkAntenna) {
            return new WirelessBlockRenderer(0, WirelessBlockRenderer.ANTENNA);
        }
        if (block instanceof BlockWirelessReceiver) {
            return new WirelessBlockRenderer(0, WirelessBlockRenderer.RECEIVER);
        }
        if (block instanceof BlockWirelessTransmitter) {
            return new WirelessBlockRenderer(0, WirelessBlockRenderer.TRANSMITTER);
        }
        if (block instanceof io.github.miguelsilvaporto.sccport.block.BlockTransferCalculator) {
            return new TransferCalculatorRenderer(0);
        }
        if (block instanceof BlockStorageTerminal) {
            return new TerminalBlockRenderer(0);
        }
        if (block instanceof BlockLogicCalculator) {
            return new LogicCalculatorRenderer(0);
        }
        if (block instanceof BlockBreakingCalculator) {
            return new BreakingCalculatorRenderer(0);
        }
        if (block instanceof BlockCalculationCrafter || block instanceof BlockCrafterLattice
            || block instanceof BlockCrafterSpire) {
            return new CrafterRenderer(0);
        }
        if (block instanceof BlockStellarDistributor) {
            return new DistributorRenderer(0);
        }
        if (block instanceof BlockEnergizingSocket) {
            return new SocketBlockRenderer(0);
        }
        if (block instanceof BlockWallProcessingCalculator) {
            return new WallProcessingRenderer(0);
        }
        if (block instanceof BlockSkyHarvester) {
            return BlockSkyHarvester.isFormed(meta) ? new SkyBlockRenderer(0) : null;
        }
        if (block instanceof BlockJobAccelerator) {
            return new AcceleratorRenderer(0);
        }
        return null;
    }

    private static int renderVertices(ISimpleBlockRenderingHandler handler, FakeWorld world, Block block, int meta) {
        Tessellator tessellator = Tessellator.instance;
        try {
            tessellator.startDrawingQuads();
            handler.renderWorldBlock(world, 0, 64, 0, block, 0, new RenderBlocks(world));
            return vertexCount(tessellator);
        } catch (Exception e) {
            throw new AssertionError(e);
        } finally {
            reset(tessellator);
        }
    }

    private static int vertexCount(Tessellator tessellator) throws Exception {
        Field field = Tessellator.class.getDeclaredField("vertexCount");
        field.setAccessible(true);
        return field.getInt(tessellator);
    }

    private static int[] rawBuffer(Tessellator tessellator) throws Exception {
        Field field = Tessellator.class.getDeclaredField("rawBuffer");
        field.setAccessible(true);
        return (int[]) field.get(tessellator);
    }

    private static void reset(Tessellator tessellator) {
        try {
            Field field = Tessellator.class.getDeclaredField("isDrawing");
            field.setAccessible(true);
            field.setBoolean(tessellator, false);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }
}
