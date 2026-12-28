package io.github.miguelsilvaporto.sccport.client;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.common.util.ForgeDirection;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.BlockIcons;
import io.github.miguelsilvaporto.sccport.block.BlockStorageConnector;
import io.github.miguelsilvaporto.sccport.block.CableWiring;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.terminal.MonitorKind;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPanelState;

/**
 * ISBRH of the Network Cable and Storage Connector. Draws the cable core and arms and the
 * connector plates/necks with the original textures (Super Cool Calculator 1.7.3, MIT, XxRonaldxX;
 * models cable_core, cable_arm, storage_connector and part_neck_3).
 */
public class CableRenderer implements ISimpleBlockRenderingHandler {

    private final int renderId;

    public CableRenderer(int renderId) {
        this.renderId = renderId;
    }

    @Override
    public int getRenderId() {
        return renderId;
    }

    @Override
    public boolean shouldRender3DInInventory(int modelId) {
        return true;
    }

    @Override
    public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId,
        RenderBlocks renderer) {
        boolean savedAO = renderer.enableAO;
        renderer.enableAO = false;
        try {
            Tessellator tessellator = Tessellator.instance;
            tessellator.setBrightness(block.getMixedBrightnessForBlock(world, x, y, z));
            tessellator.setColorOpaque_F(1.0F, 1.0F, 1.0F);
            if (block instanceof BlockCable) {
                renderCableWorld(world, x, y, z, block, renderer);
            } else if (block instanceof BlockStorageConnector) {
                int facing = BlockStorageConnector.facingAt(world, x, y, z);
                drawModel(x, y, z, PLATE_BOX, PLATE_UV, plateIcons(), facing, true);
                renderConnectorWires(world, x, y, z, facing);
            }
        } finally {
            renderer.enableAO = savedAO;
        }
        return true;
    }

    /**
     * The original counts these arms to the outline of a lone connector but draws only the plate, so it seems to hang
     * loose beside its cable; here the wires are drawn.
     */
    private void renderConnectorWires(IBlockAccess world, int x, int y, int z, int facing) {
        int mask = CableWiring.wiresBehind(CableWiring.armMaskForRender(world, x, y, z), facing);
        if (mask == 0) {
            return;
        }
        IIcon[] icons = cableIcons();
        drawModel(x, y, z, CORE_BOX, CORE_UV, icons, 2, true);
        drawModel(x, y, z, NECK_BOX, NECK_UV, icons, facing, true);
        for (int side = 0; side < 6; side++) {
            if ((mask & (1 << side)) != 0) {
                drawModel(x, y, z, ARM_BOX, ARM_UV, icons, side, true);
            }
        }
    }

    private void renderCableWorld(IBlockAccess world, int x, int y, int z, Block block, RenderBlocks renderer) {
        boolean hasCable = BlockCable.hasCable(world.getBlockMetadata(x, y, z));
        int mask = hasCable ? CableWiring.armMaskForRender(world, x, y, z) : 0;
        IIcon[] cableIcons = cableIcons();
        if (hasCable) {
            drawModel(x, y, z, CORE_BOX, CORE_UV, cableIcons, 2, true);
            for (int side = 0; side < 6; side++) {
                if ((mask & (1 << side)) != 0) {
                    drawModel(x, y, z, ARM_BOX, ARM_UV, cableIcons, side, true);
                }
            }
        }
        TileEntityCable cable = BlockCable.cableAt(world, x, y, z);
        if (cable == null) {
            return;
        }
        ConnectorState[] parts = cable.parts();
        for (int side = 0; side < 6; side++) {
            if (parts[side] == null) {
                continue;
            }
            drawModel(x, y, z, PLATE_BOX, PLATE_UV, plateIcons(), side, true);
            if (hasCable) {
                drawModel(x, y, z, NECK_BOX, NECK_UV, cableIcons, side, true);
            }
        }
        TerminalPanelState[] panels = cable.panels();
        for (int side = 0; side < 6; side++) {
            if (panels == null || side >= panels.length || panels[side] == null) {
                continue;
            }
            TerminalPanelState panel = panels[side];
            if (panel.monitor()) {
                drawModel(x, y, z, MONITOR_PLATE_BOX, MONITOR_PLATE_UV, monitorIcons(panel.monitorKind()), side, true);
                if (hasCable) {
                    drawModel(x, y, z, MONITOR_NECK_BOX, MONITOR_NECK_UV, cableIcons, side, true);
                }
            } else {
                drawModel(x, y, z, PANEL_PLATE_BOX, PANEL_PLATE_UV, panelIcons(panel.crafting()), side, true);
                if (hasCable) {
                    drawModel(x, y, z, PANEL_NECK_BOX, PANEL_NECK_UV, cableIcons, side, true);
                }
            }
        }
    }

    @Override
    public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
        boolean savedAO = renderer.enableAO;
        renderer.enableAO = false;
        GL11.glPushMatrix();
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        try {
            Tessellator tessellator = Tessellator.instance;
            tessellator.startDrawingQuads();
            if (block instanceof BlockCable) {
                IIcon[] cableIcons = cableIcons();
                drawModel(0.0D, 0.0D, 0.0D, CORE_BOX, CORE_UV, cableIcons, 2, false);
                drawModel(0.0D, 0.0D, 0.0D, ARM_BOX, ARM_UV, cableIcons, 4, false);
                drawModel(0.0D, 0.0D, 0.0D, ARM_BOX, ARM_UV, cableIcons, 5, false);
            } else if (block instanceof BlockStorageConnector) {
                drawModel(0.0D, 0.0D, 0.0D, PLATE_BOX, PLATE_UV, plateIcons(), 2, false);
            }
            tessellator.draw();
        } finally {
            GL11.glPopMatrix();
            renderer.enableAO = savedAO;
        }
    }

    // Models of the original, drawn for the north side and turned like its blockstates do. UV per face in texture
    // pixels, order down, up, north, south, west, east; null means no face.
    private static final double[] CORE_BOX = { 6, 6, 6, 10, 10, 10 };
    private static final double[][] CORE_UV = { { 6, 6, 10, 10 }, { 6, 6, 10, 10 }, { 6, 6, 10, 10 }, { 6, 6, 10, 10 },
        { 6, 6, 10, 10 }, { 6, 6, 10, 10 } };
    private static final double[] ARM_BOX = { 6, 6, 0, 10, 10, 6 };
    private static final double[][] ARM_UV = { { 0, 4, 4, 10 }, { 0, 4, 4, 10 }, { 6, 6, 10, 10 }, null, { 0, 0, 6, 4 },
        { 0, 0, 6, 4 } };
    private static final double[] PLATE_BOX = { 1, 1, 0, 15, 15, 3 };
    private static final double[][] PLATE_UV = { { 1, 13, 15, 16 }, { 1, 0, 15, 3 }, { 1, 1, 15, 15 }, { 1, 1, 15, 15 },
        { 13, 1, 16, 15 }, { 0, 1, 3, 15 } };
    private static final double[] NECK_BOX = { 6, 6, 3, 10, 10, 6 };
    private static final double[][] NECK_UV = { { 6, 10, 10, 13 }, { 6, 3, 10, 6 }, { 6, 6, 10, 10 }, { 6, 6, 10, 10 },
        { 3, 6, 6, 10 }, { 10, 6, 13, 10 } };
    private static final double[] MONITOR_PLATE_BOX = { 0, 0, 0, 16, 16, 3 };
    private static final double[][] MONITOR_PLATE_UV = { { 0, 0, 16, 3 }, { 0, 0, 16, 3 }, { 0, 0, 16, 16 },
        { 0, 0, 16, 16 }, { 13, 0, 16, 16 }, { 0, 0, 3, 16 } };
    private static final double[] MONITOR_NECK_BOX = { 5, 5, 3, 11, 11, 11 };
    private static final double[][] MONITOR_NECK_UV = { { 0, 0, 16, 16 }, { 0, 0, 16, 16 }, { 0, 0, 16, 16 },
        { 0, 0, 16, 16 }, { 0, 0, 16, 16 }, { 0, 0, 16, 16 } };
    private static final double[] PANEL_PLATE_BOX = { 2, 2, 0, 14, 14, 2 };
    private static final double[][] PANEL_PLATE_UV = { { 2, 14, 14, 16 }, { 2, 0, 14, 2 }, { 0, 0, 16, 16 },
        { 0, 0, 16, 16 }, { 0, 2, 2, 14 }, { 14, 2, 16, 14 } };
    private static final double[] PANEL_NECK_BOX = { 6, 6, 2, 10, 10, 6 };
    private static final double[][] PANEL_NECK_UV = { { 6, 10, 10, 14 }, { 6, 2, 10, 6 }, { 6, 6, 10, 10 },
        { 6, 6, 10, 10 }, { 2, 6, 6, 10 }, { 10, 6, 14, 10 } };
    private static final float[] SHADE = { 0.5F, 1.0F, 0.8F, 0.8F, 0.6F, 0.6F };

    private static IIcon[] cableIcons() {
        IIcon icon = BlockIcons.cable;
        return new IIcon[] { icon, icon, icon, icon, icon, icon };
    }

    private static IIcon[] plateIcons() {
        return new IIcon[] { BlockIcons.connectorTop, BlockIcons.connectorTop, BlockIcons.connectorFront,
            BlockIcons.connectorBack, BlockIcons.connectorSide, BlockIcons.connectorSide };
    }

    private static IIcon[] panelIcons(boolean crafting) {
        if (crafting) {
            return new IIcon[] { BlockIcons.craftingTerminalBottom, BlockIcons.craftingTerminalTop,
                BlockIcons.craftingTerminalFront, BlockIcons.craftingTerminalBack, BlockIcons.craftingTerminalSideL,
                BlockIcons.craftingTerminalSideR };
        }
        return new IIcon[] { BlockIcons.terminalBottom, BlockIcons.terminalTop, BlockIcons.terminalFront,
            BlockIcons.terminalBack, BlockIcons.terminalSideL, BlockIcons.terminalSideR };
    }

    private static IIcon[] storageMonitorIcons;
    private static IIcon[] craftingMonitorIcons;
    private static IIcon[] calculatorMonitorIcons;

    private static IIcon[] monitorIcons(MonitorKind kind) {
        if (kind == MonitorKind.CRAFTING) {
            if (craftingMonitorIcons == null || craftingMonitorIcons[2] != BlockIcons.craftingMonitorFront) {
                craftingMonitorIcons = new IIcon[] { BlockIcons.craftingMonitorBack, BlockIcons.craftingMonitorTop,
                    BlockIcons.craftingMonitorFront, BlockIcons.craftingMonitorBack, BlockIcons.craftingMonitorSide,
                    BlockIcons.craftingMonitorSide };
            }
            return craftingMonitorIcons;
        }
        if (kind == MonitorKind.CALCULATOR) {
            if (calculatorMonitorIcons == null || calculatorMonitorIcons[2] != BlockIcons.calculatorMonitorFront) {
                calculatorMonitorIcons = new IIcon[] { BlockIcons.calculatorMonitorBack,
                    BlockIcons.calculatorMonitorTop, BlockIcons.calculatorMonitorFront,
                    BlockIcons.calculatorMonitorBack, BlockIcons.calculatorMonitorSide,
                    BlockIcons.calculatorMonitorSide };
            }
            return calculatorMonitorIcons;
        }
        if (storageMonitorIcons == null || storageMonitorIcons[2] != BlockIcons.storageMonitorFront) {
            storageMonitorIcons = new IIcon[] { BlockIcons.storageMonitorBack, BlockIcons.storageMonitorTop,
                BlockIcons.storageMonitorFront, BlockIcons.storageMonitorBack, BlockIcons.storageMonitorSide,
                BlockIcons.storageMonitorSide };
        }
        return storageMonitorIcons;
    }

    /** Draws one model box made for the north side, turned to {@code facing}. The tessellator must be drawing. */
    private static void drawModel(double x, double y, double z, double[] box, double[][] uv, IIcon[] icons, int facing,
        boolean shaded) {
        double x1 = box[0] / 16.0D;
        double y1 = box[1] / 16.0D;
        double z1 = box[2] / 16.0D;
        double x2 = box[3] / 16.0D;
        double y2 = box[4] / 16.0D;
        double z2 = box[5] / 16.0D;
        // Corners of each face as seen from outside: top left, bottom left, bottom right, top right.
        double[][][] faces = { { { x1, y1, z2 }, { x1, y1, z1 }, { x2, y1, z1 }, { x2, y1, z2 } },
            { { x1, y2, z1 }, { x1, y2, z2 }, { x2, y2, z2 }, { x2, y2, z1 } },
            { { x2, y2, z1 }, { x2, y1, z1 }, { x1, y1, z1 }, { x1, y2, z1 } },
            { { x1, y2, z2 }, { x1, y1, z2 }, { x2, y1, z2 }, { x2, y2, z2 } },
            { { x1, y2, z1 }, { x1, y1, z1 }, { x1, y1, z2 }, { x1, y2, z2 } },
            { { x2, y2, z2 }, { x2, y1, z2 }, { x2, y1, z1 }, { x2, y2, z1 } } };
        Tessellator tessellator = Tessellator.instance;
        for (int side = 0; side < 6; side++) {
            if (uv[side] == null || icons[side] == null) {
                continue;
            }
            ForgeDirection normal = turned(ForgeDirection.getOrientation(side), facing);
            tessellator.setNormal(normal.offsetX, normal.offsetY, normal.offsetZ);
            float shade = shaded ? SHADE[normal.ordinal()] : 1.0F;
            tessellator.setColorOpaque_F(shade, shade, shade);
            double[] cornerU = { uv[side][0], uv[side][0], uv[side][2], uv[side][2] };
            double[] cornerV = { uv[side][1], uv[side][3], uv[side][3], uv[side][1] };
            for (int corner = 0; corner < 4; corner++) {
                double[] point = turn(faces[side][corner], facing);
                tessellator.addVertexWithUV(
                    x + point[0],
                    y + point[1],
                    z + point[2],
                    icons[side].getInterpolatedU(cornerU[corner]),
                    icons[side].getInterpolatedV(cornerV[corner]));
            }
        }
    }

    private static double[] turn(double[] p, int facing) {
        switch (facing) {
            case 0:
                return new double[] { p[0], p[2], 1.0D - p[1] };
            case 1:
                return new double[] { p[0], 1.0D - p[2], p[1] };
            case 3:
                return new double[] { 1.0D - p[0], p[1], 1.0D - p[2] };
            case 4:
                return new double[] { p[2], p[1], 1.0D - p[0] };
            case 5:
                return new double[] { 1.0D - p[2], p[1], p[0] };
            default:
                return p;
        }
    }

    private static ForgeDirection turned(ForgeDirection direction, int facing) {
        double[] tip = turn(
            new double[] { 0.5D + direction.offsetX * 0.5D, 0.5D + direction.offsetY * 0.5D,
                0.5D + direction.offsetZ * 0.5D },
            facing);
        for (ForgeDirection candidate : ForgeDirection.VALID_DIRECTIONS) {
            if (candidate.offsetX == (int) Math.round(tip[0] * 2.0D - 1.0D)
                && candidate.offsetY == (int) Math.round(tip[1] * 2.0D - 1.0D)
                && candidate.offsetZ == (int) Math.round(tip[2] * 2.0D - 1.0D)) {
                return candidate;
            }
        }
        return direction;
    }
}
