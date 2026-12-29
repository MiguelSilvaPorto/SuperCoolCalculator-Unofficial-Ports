/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Renders the Network Antenna, Wireless Transmitter and Wireless Receiver from the 1.7.3
 * models network_antenna.json, wireless_transmitter[_active].json and
 * wireless_receiver[_active].json (MIT, XxRonaldxX).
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

/** ISBRH of the three wireless buildings. */
@SideOnly(Side.CLIENT)
public final class WirelessBlockRenderer implements ISimpleBlockRenderingHandler {

    public static final int ANTENNA = 0;
    public static final int TRANSMITTER = 1;
    public static final int RECEIVER = 2;

    private final int renderId;
    private final int kind;

    public WirelessBlockRenderer(int renderId, int kind) {
        this.renderId = renderId;
        this.kind = kind;
    }

    private static final double[][] ANTENNA_BOXES = { BlockModelRenderer.box(3, 0, 3, 13, 1.5D, 13),
        BlockModelRenderer.box(7.2D, 1.4D, 7.2D, 8.8D, 15, 8.8D),
        BlockModelRenderer.box(2.5D, 4.6D, 6.6D, 13.5D, 6.2D, 9.4D),
        BlockModelRenderer.box(3.5D, 8.4D, 6.8D, 12.5D, 9.8D, 9.2D),
        BlockModelRenderer.box(4.5D, 11.6D, 7, 11.5D, 12.8D, 9), BlockModelRenderer.box(7, 14.6D, 7, 9, 16, 9),
        BlockModelRenderer.box(6.4D, 5, 6.4D, 9.6D, 11, 9.6D) };

    private static final double[] BASE_BOX = BlockModelRenderer.box(5, 0, 5, 11, 11, 11);
    private static final double[] MAST_BOX = BlockModelRenderer.box(2, 4, 7, 14, 16, 9);

    private static final double[][] BASE_UV = uvs(
        new double[] { 5, 5, 11, 11 },
        new double[] { 5, 5, 11, 11 },
        new double[] { 5, 5, 11, 11 },
        new double[] { 5, 5, 11, 11 },
        new double[] { 5, 5, 11, 11 },
        new double[] { 5, 5, 11, 11 });
    private static final double[][] MAST_UV = uvs(
        new double[] { 2, 7, 14, 9 },
        new double[] { 2, 7, 14, 9 },
        new double[] { 2, 2, 14, 14 },
        new double[] { 2, 2, 14, 14 },
        new double[] { 7, 2, 9, 14 },
        new double[] { 7, 2, 9, 14 });
    private static final double[][] ANTENNA_UV_MAST = uvs(
        new double[] { 8, 0, 16, 8 },
        new double[] { 8, 0, 16, 8 },
        new double[] { 8, 0, 16, 8 },
        new double[] { 8, 0, 16, 8 },
        new double[] { 8, 0, 16, 8 },
        new double[] { 8, 0, 16, 8 });
    private static final double[][] ANTENNA_UV_BASE = uvs(
        new double[] { 8, 8, 16, 16 },
        new double[] { 8, 8, 16, 16 },
        new double[] { 0, 0, 8, 8 },
        new double[] { 0, 0, 8, 8 },
        new double[] { 0, 0, 8, 8 },
        new double[] { 0, 0, 8, 8 });
    private static final double[][] ANTENNA_UV_PART = uvs(
        new double[] { 8, 8, 16, 16 },
        new double[] { 8, 8, 16, 16 },
        new double[] { 8, 8, 16, 16 },
        new double[] { 8, 8, 16, 16 },
        new double[] { 8, 8, 16, 16 },
        new double[] { 8, 8, 16, 16 });

    private static double[][] uvs(double[]... faces) {
        return BlockModelRenderer.uvs(faces);
    }

    @Override
    public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
        GL11.glPushMatrix();
        GL11.glRotatef(25.0F, 0.0F, 1.0F, 0.0F);
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        try {
            Tessellator tessellator = Tessellator.instance;
            tessellator.startDrawingQuads();
            drawDevice(tessellator, 0.0D, 0.0D, 0.0D, false, -1);
            tessellator.draw();
        } finally {
            GL11.glPopMatrix();
        }
    }

    @Override
    public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId,
        RenderBlocks renderer) {
        int meta = world.getBlockMetadata(x, y, z);
        boolean active = (meta & 1) != 0;
        int brightness = block.getMixedBrightnessForBlock(world, x, y, z);
        drawDevice(Tessellator.instance, x, y, z, active, brightness);
        io.github.miguelsilvaporto.sccport.client.CableWireRenderer
            .draw(world, x, y, z, block, meta, Tessellator.instance, true, brightness);
        return true;
    }

    private void drawDevice(Tessellator tessellator, double x, double y, double z, boolean active, int brightness) {
        if (kind == ANTENNA) {
            IIcon[] icons = filled(BlockIcons.antennaParts);
            for (int i = 0; i < ANTENNA_BOXES.length; i++) {
                double[][] uv = i == 0 ? ANTENNA_UV_BASE : i == 1 || i == 6 ? ANTENNA_UV_MAST : ANTENNA_UV_PART;
                BlockModelRenderer
                    .drawBox(tessellator, x, y, z, ANTENNA_BOXES[i], uv, icons, 2, brightness >= 0, brightness);
            }
            return;
        }
        boolean transmitter = kind == TRANSMITTER;
        IIcon side = transmitter ? (active ? BlockIcons.transmitterActive : BlockIcons.transmitterSide)
            : (active ? BlockIcons.receiverActive : BlockIcons.receiverSide);
        IIcon top = transmitter ? BlockIcons.transmitterTop : BlockIcons.receiverTop;
        IIcon bottom = transmitter ? BlockIcons.transmitterBottom : BlockIcons.receiverBottom;
        BlockModelRenderer.drawBox(
            tessellator,
            x,
            y,
            z,
            BASE_BOX,
            BASE_UV,
            new IIcon[] { bottom, top, bottom, bottom, bottom, bottom },
            2,
            brightness >= 0,
            brightness);
        BlockModelRenderer.drawBox(
            tessellator,
            x,
            y,
            z,
            MAST_BOX,
            MAST_UV,
            new IIcon[] { bottom, top, side, side, top, top },
            2,
            brightness >= 0,
            brightness);
    }

    private static IIcon[] filled(IIcon icon) {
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
