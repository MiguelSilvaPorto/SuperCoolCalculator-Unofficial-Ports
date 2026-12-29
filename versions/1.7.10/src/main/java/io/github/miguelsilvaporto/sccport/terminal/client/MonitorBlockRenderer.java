/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Renders the standalone Storage Monitor and Crafting Monitor from the 1.7.3
 * storage_monitor.json / crafting_monitor.json models (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.block.BlockIcons;
import io.github.miguelsilvaporto.sccport.terminal.BlockMonitor;
import io.github.miguelsilvaporto.sccport.terminal.MonitorKind;

/** ISBRH of a standalone wall monitor: full 16x16x3 plate plus its mounting neck. */
@SideOnly(Side.CLIENT)
public final class MonitorBlockRenderer implements ISimpleBlockRenderingHandler {

    private static final double[] PLATE = BlockModelRenderer.box(0, 0, 0, 16, 16, 3);
    private static final double[][] PLATE_UV = BlockModelRenderer.uvs(
        new double[] { 0, 0, 16, 3 },
        new double[] { 0, 0, 16, 3 },
        new double[] { 0, 0, 16, 16 },
        new double[] { 0, 0, 16, 16 },
        new double[] { 13, 0, 16, 16 },
        new double[] { 0, 0, 3, 16 });
    private static final double[] NECK = BlockModelRenderer.box(5, 5, 3, 11, 11, 11);
    private static final double[][] NECK_UV = BlockModelRenderer.uvs(
        new double[] { 0, 0, 16, 16 },
        new double[] { 0, 0, 16, 16 },
        new double[] { 0, 0, 16, 16 },
        new double[] { 0, 0, 16, 16 },
        new double[] { 0, 0, 16, 16 },
        new double[] { 0, 0, 16, 16 });

    private final int renderId;

    public MonitorBlockRenderer(int renderId) {
        this.renderId = renderId;
    }

    @Override
    public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
        if (!(block instanceof BlockMonitor)) {
            return;
        }
        GL11.glPushMatrix();
        GL11.glRotatef(25.0F, 0.0F, 1.0F, 0.0F);
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        try {
            Tessellator tessellator = Tessellator.instance;
            tessellator.startDrawingQuads();
            drawMonitor(tessellator, 0.0D, 0.0D, 0.0D, 2, (BlockMonitor) block, -1, false);
            tessellator.draw();
        } finally {
            GL11.glPopMatrix();
        }
    }

    @Override
    public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId,
        RenderBlocks renderer) {
        if (!(block instanceof BlockMonitor)) {
            return false;
        }
        BlockMonitor monitor = (BlockMonitor) block;
        int facing = BlockMonitor.facingOf(world.getBlockMetadata(x, y, z));
        int brightness = block.getMixedBrightnessForBlock(world, x, y, z);
        drawMonitor(Tessellator.instance, x, y, z, facing, monitor, brightness, true);
        io.github.miguelsilvaporto.sccport.client.CableWireRenderer
            .draw(world, x, y, z, block, world.getBlockMetadata(x, y, z), Tessellator.instance, true, brightness);
        return true;
    }

    private static void drawMonitor(Tessellator tessellator, double x, double y, double z, int facing,
        BlockMonitor monitor, int brightness, boolean shaded) {
        BlockModelRenderer
            .drawBox(tessellator, x, y, z, PLATE, PLATE_UV, icons(monitor.monitorKind()), facing, shaded, brightness);
        if (shaded) {
            BlockModelRenderer.drawBox(tessellator, x, y, z, NECK, NECK_UV, cableIcons(), facing, true, brightness);
        }
    }

    private static IIcon[] storageIcons;
    private static IIcon[] craftingIcons;
    private static IIcon[] calculatorIcons;

    private static IIcon[] icons(MonitorKind kind) {
        if (kind == MonitorKind.CRAFTING) {
            if (craftingIcons == null || craftingIcons[2] != BlockIcons.craftingMonitorFront) {
                craftingIcons = new IIcon[] { BlockIcons.craftingMonitorBack, BlockIcons.craftingMonitorTop,
                    BlockIcons.craftingMonitorFront, BlockIcons.craftingMonitorBack, BlockIcons.craftingMonitorSide,
                    BlockIcons.craftingMonitorSide };
            }
            return craftingIcons;
        }
        if (kind == MonitorKind.CALCULATOR) {
            if (calculatorIcons == null || calculatorIcons[2] != BlockIcons.calculatorMonitorFront) {
                calculatorIcons = new IIcon[] { BlockIcons.calculatorMonitorBack, BlockIcons.calculatorMonitorTop,
                    BlockIcons.calculatorMonitorFront, BlockIcons.calculatorMonitorBack,
                    BlockIcons.calculatorMonitorSide, BlockIcons.calculatorMonitorSide };
            }
            return calculatorIcons;
        }
        if (storageIcons == null || storageIcons[2] != BlockIcons.storageMonitorFront) {
            storageIcons = new IIcon[] { BlockIcons.storageMonitorBack, BlockIcons.storageMonitorTop,
                BlockIcons.storageMonitorFront, BlockIcons.storageMonitorBack, BlockIcons.storageMonitorSide,
                BlockIcons.storageMonitorSide };
        }
        return storageIcons;
    }

    private static IIcon[] cableIcons() {
        IIcon icon = BlockIcons.cable;
        return new IIcon[] { icon, icon, icon, icon, icon, icon };
    }

    @Override
    public boolean shouldRender3DInInventory(int modelId) {
        return true;
    }

    @Override
    public int getRenderId() {
        return renderId;
    }
}
