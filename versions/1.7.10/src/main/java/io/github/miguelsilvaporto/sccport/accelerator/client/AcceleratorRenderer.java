/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Job Accelerator renderer: the original 13 boxes of job_accelerator.json / job_accelerator_active
 * with per-face side/top/bottom textures and the cable port of cable_port_3.json on connected
 * sides. Drawing follows PartsBlockRenderer and DistributorRenderer.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.accelerator.client;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.accelerator.BlockJobAccelerator;
import io.github.miguelsilvaporto.sccport.block.CableWiring;
import io.github.miguelsilvaporto.sccport.parts.BlockRedstoneEmitter;
import io.github.miguelsilvaporto.sccport.terminal.client.BlockModelRenderer;

@SideOnly(Side.CLIENT)
public final class AcceleratorRenderer implements ISimpleBlockRenderingHandler {

    /** cable_port_3.json: cable stub and port collar, with their explicit UVs. */
    private static final double[] PORT = BlockModelRenderer.box(6, 6, 0, 10, 10, 2);
    private static final double[][] PORT_UV = { { 0, 4, 4, 6 }, { 0, 4, 4, 6 }, { 6, 6, 10, 10 }, null, { 0, 0, 2, 4 },
        { 0, 0, 2, 4 } };
    private static final double[] COLLAR = BlockModelRenderer.box(5, 5, 2, 11, 11, 3);
    private static final double[][] COLLAR_UV = { { 0, 0, 6, 1 }, { 0, 0, 6, 1 }, { 5, 5, 11, 11 }, null,
        { 0, 1, 1, 7 }, { 0, 1, 1, 7 } };

    private final int renderId;

    public AcceleratorRenderer(int renderId) {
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
    public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
        if (!(block instanceof BlockJobAccelerator)) {
            return;
        }
        BlockJobAccelerator accelerator = (BlockJobAccelerator) block;
        GL11.glPushMatrix();
        GL11.glRotatef(25.0F, 0.0F, 1.0F, 0.0F);
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        try {
            Tessellator tessellator = Tessellator.instance;
            tessellator.startDrawingQuads();
            drawBody(tessellator, 0.0D, 0.0D, 0.0D, accelerator.rendererIcons(0), false, -1);
            tessellator.draw();
        } finally {
            GL11.glPopMatrix();
        }
    }

    @Override
    public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId,
        RenderBlocks renderer) {
        if (!(block instanceof BlockJobAccelerator)) {
            return false;
        }
        BlockJobAccelerator accelerator = (BlockJobAccelerator) block;
        int metadata = world.getBlockMetadata(x, y, z);
        int brightness;
        try {
            brightness = block.getMixedBrightnessForBlock(world, x, y, z);
        } catch (Throwable ignored) {
            brightness = 0;
        }
        boolean savedAO = renderer.enableAO;
        renderer.enableAO = false;
        try {
            Tessellator tessellator = Tessellator.instance;
            tessellator.setBrightness(brightness);
            drawBody(tessellator, x, y, z, accelerator.rendererIcons(metadata), true, brightness);
            int mask = CableWiring.armMaskForRender(world, x, y, z);
            drawPorts(tessellator, x, y, z, accelerator, mask, true, brightness);
            tessellator.setBrightness(brightness);
        } finally {
            renderer.enableAO = savedAO;
        }
        return true;
    }

    private static void drawBody(Tessellator tessellator, double x, double y, double z, IIcon[] icons, boolean shaded,
        int brightness) {
        for (double[] box : BlockRedstoneEmitter.MODEL_BOXES) {
            BlockModelRenderer.drawBox(
                tessellator,
                x,
                y,
                z,
                BlockModelRenderer.box(box[0], box[1], box[2], box[3], box[4], box[5]),
                BlockModelRenderer.defaultUvs(box),
                icons,
                2,
                shaded,
                brightness);
        }
    }

    private static void drawPorts(Tessellator tessellator, double x, double y, double z, BlockJobAccelerator block,
        int mask, boolean shaded, int brightness) {
        IIcon cable = block.cableIcon();
        IIcon port = block.cablePortIcon();
        IIcon[] cableIcons = { cable, cable, cable, cable, cable, cable };
        IIcon[] portIcons = { port, port, port, port, port, port };
        for (int side = 0; side < 6; side++) {
            if ((mask & (1 << side)) == 0) {
                continue;
            }
            BlockModelRenderer.drawBox(tessellator, x, y, z, PORT, PORT_UV, cableIcons, side, shaded, brightness);
            BlockModelRenderer.drawBox(tessellator, x, y, z, COLLAR, COLLAR_UV, portIcons, side, shaded, brightness);
        }
    }
}
