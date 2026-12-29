/*
 * Part of Super Cool Calculator (Unofficial Port).
 * ISBRH of the redstone emitter, wall emitter and Toggle Bus. Shapes come from the original
 * 1.7.3 models and cable wiring (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts.client;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.CableWiring;
import io.github.miguelsilvaporto.sccport.parts.BlockItemCollector;
import io.github.miguelsilvaporto.sccport.parts.BlockRedstoneEmitter;
import io.github.miguelsilvaporto.sccport.parts.BlockToggleBus;
import io.github.miguelsilvaporto.sccport.parts.BlockWallRedstoneEmitter;
import io.github.miguelsilvaporto.sccport.terminal.client.BlockModelRenderer;

@SideOnly(Side.CLIENT)
public final class PartsBlockRenderer implements ISimpleBlockRenderingHandler {

    private static final double[] PORT = { 6, 6, 0, 10, 10, 2 };
    private static final double[][] PORT_UV = { { 0, 4, 4, 6 }, { 0, 4, 4, 6 }, { 6, 6, 10, 10 }, null, { 0, 0, 2, 4 },
        { 0, 0, 2, 4 } };
    private static final double[] COLLAR = { 5, 5, 2, 11, 11, 3 };
    private static final double[][] COLLAR_UV = { { 0, 0, 6, 1 }, { 0, 0, 6, 1 }, { 5, 5, 11, 11 }, null,
        { 0, 1, 1, 7 }, { 0, 1, 1, 7 } };

    private static final double[][] WALL_UV = BlockModelRenderer.uvs(
        new double[] { 2, 14, 14, 16 },
        new double[] { 2, 0, 14, 2 },
        new double[] { 0, 0, 16, 16 },
        new double[] { 0, 0, 16, 16 },
        new double[] { 0, 2, 2, 14 },
        new double[] { 14, 2, 16, 14 });

    private final int renderId;

    public PartsBlockRenderer(int renderId) {
        this.renderId = renderId;
    }

    @Override
    public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
        if (!(block instanceof BlockRedstoneEmitter) && !(block instanceof BlockToggleBus)
            && !(block instanceof BlockItemCollector)) {
            return;
        }
        GL11.glPushMatrix();
        GL11.glRotatef(25.0F, 0.0F, 1.0F, 0.0F);
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        try {
            Tessellator tessellator = Tessellator.instance;
            tessellator.startDrawingQuads();
            if (block instanceof BlockToggleBus) {
                IIcon[] icons = ((BlockToggleBus) block).rendererIcons(metadata);
                drawToggle(tessellator, 0.0D, 0.0D, 0.0D, icons, 0, false, -1);
            } else if (block instanceof BlockItemCollector) {
                drawEmitter(
                    tessellator,
                    0.0D,
                    0.0D,
                    0.0D,
                    ((BlockItemCollector) block).rendererIcons(metadata),
                    false,
                    -1);
            } else if (block instanceof BlockWallRedstoneEmitter) {
                drawWall(
                    tessellator,
                    0.0D,
                    0.0D,
                    0.0D,
                    ((BlockWallRedstoneEmitter) block).rendererIcons(metadata),
                    2,
                    false);
            } else {
                drawEmitter(
                    tessellator,
                    0.0D,
                    0.0D,
                    0.0D,
                    ((BlockRedstoneEmitter) block).rendererIcons(metadata),
                    false,
                    -1);
            }
            tessellator.draw();
        } finally {
            GL11.glPopMatrix();
        }
    }

    @Override
    public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId,
        RenderBlocks renderer) {
        int metadata = world.getBlockMetadata(x, y, z);
        int brightness;
        try {
            brightness = block.getMixedBrightnessForBlock(world, x, y, z);
        } catch (Throwable ignored) {
            brightness = 0;
        }
        Tessellator tessellator = Tessellator.instance;
        if (block instanceof BlockItemCollector) {
            drawEmitter(tessellator, x, y, z, ((BlockItemCollector) block).rendererIcons(metadata), true, brightness);
            drawWires(world, x, y, z, block, metadata, tessellator, brightness);
            return true;
        }
        if (block instanceof BlockToggleBus) {
            int mask = CableWiring.armMaskForRender(world, x, y, z);
            drawToggle(tessellator, x, y, z, ((BlockToggleBus) block).rendererIcons(metadata), mask, true, brightness);
            drawWires(world, x, y, z, block, metadata, tessellator, brightness);
            return true;
        }
        if (block instanceof BlockWallRedstoneEmitter) {
            BlockWallRedstoneEmitter wall = (BlockWallRedstoneEmitter) block;
            drawWall(
                tessellator,
                x,
                y,
                z,
                wall.rendererIcons(metadata),
                BlockWallRedstoneEmitter.facingOf(metadata),
                true,
                brightness);
            drawWires(world, x, y, z, block, metadata, tessellator, brightness);
            return true;
        }
        if (block instanceof BlockRedstoneEmitter) {
            drawEmitter(tessellator, x, y, z, ((BlockRedstoneEmitter) block).rendererIcons(metadata), true, brightness);
            drawWires(world, x, y, z, block, metadata, tessellator, brightness);
            return true;
        }
        return false;
    }

    private static void drawWires(IBlockAccess world, double x, double y, double z, Block block, int metadata,
        Tessellator tessellator, int brightness) {
        io.github.miguelsilvaporto.sccport.client.CableWireRenderer.draw(
            world,
            (int) Math.floor(x),
            (int) Math.floor(y),
            (int) Math.floor(z),
            block,
            metadata,
            tessellator,
            true,
            brightness);
    }

    private static void drawEmitter(Tessellator tessellator, double x, double y, double z, IIcon[] icons,
        boolean shaded, int brightness) {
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

    private static void drawWall(Tessellator tessellator, double x, double y, double z, IIcon[] icons, int facing,
        boolean shaded) {
        drawWall(tessellator, x, y, z, icons, facing, shaded, -1);
    }

    private static void drawWall(Tessellator tessellator, double x, double y, double z, IIcon[] icons, int facing,
        boolean shaded, int brightness) {
        double[] box = BlockWallRedstoneEmitter.MODEL_BOX;
        BlockModelRenderer.drawBox(
            tessellator,
            x,
            y,
            z,
            BlockModelRenderer.box(box[0], box[1], box[2], box[3], box[4], box[5]),
            WALL_UV,
            icons,
            facing,
            shaded,
            brightness);
    }

    /** The frame of the Redstone Emitter with own textures, and a short piece of cable to every neighbour. */
    private static void drawToggle(Tessellator tessellator, double x, double y, double z, IIcon[] icons, int mask,
        boolean shaded, int brightness) {
        drawEmitter(tessellator, x, y, z, icons, shaded, brightness);
        IIcon cable = SccPort.cable == null ? null : SccPort.cable.getIcon(2, 0);
        IIcon[] port = { cable, cable, cable, cable, cable, cable };
        IIcon end = icons.length > 6 ? icons[6] : cable;
        IIcon[] collar = { end, end, end, end, end, end };
        for (int side = 0; side < 6; side++) {
            if ((mask & (1 << side)) != 0) {
                BlockModelRenderer.drawBox(tessellator, x, y, z, PORT, PORT_UV, port, side, shaded, brightness);
                BlockModelRenderer.drawBox(tessellator, x, y, z, COLLAR, COLLAR_UV, collar, side, shaded, brightness);
            }
        }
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
