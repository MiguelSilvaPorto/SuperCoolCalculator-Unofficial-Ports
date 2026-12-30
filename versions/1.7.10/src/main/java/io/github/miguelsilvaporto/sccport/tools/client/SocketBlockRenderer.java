/*
 * Part of Super Cool Calculator (Unofficial Port).
 * ISBRH of the Energizing Socket, exact 1.7.3 model boxes and textures.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.tools.client;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.terminal.client.BlockModelRenderer;
import io.github.miguelsilvaporto.sccport.tools.BlockEnergizingSocket;

/** Draws the socket base, four pillars and open rim with the five copied textures. */
@SideOnly(Side.CLIENT)
public final class SocketBlockRenderer implements ISimpleBlockRenderingHandler {

    private static final double[] BASE = BlockModelRenderer.box(0, 0, 0, 16, 4, 16);
    private static final double[] PILLAR_1 = BlockModelRenderer.box(0, 4, 0, 3, 12, 3);
    private static final double[] PILLAR_2 = BlockModelRenderer.box(13, 4, 0, 16, 12, 3);
    private static final double[] PILLAR_3 = BlockModelRenderer.box(0, 4, 13, 3, 12, 16);
    private static final double[] PILLAR_4 = BlockModelRenderer.box(13, 4, 13, 16, 12, 16);
    private static final double[] RIM_N = BlockModelRenderer.box(0, 12, 0, 16, 16, 4);
    private static final double[] RIM_S = BlockModelRenderer.box(0, 12, 12, 16, 16, 16);
    private static final double[] RIM_W = BlockModelRenderer.box(0, 12, 4, 4, 16, 12);
    private static final double[] RIM_E = BlockModelRenderer.box(12, 12, 4, 16, 16, 12);
    private static final double[][] BASE_UV = BlockModelRenderer.defaultUvs(BASE);
    private static final double[][] RIM_UV_N = BlockModelRenderer.defaultUvs(RIM_N);
    private static final double[][] RIM_UV_S = BlockModelRenderer.defaultUvs(RIM_S);
    private static final double[][] RIM_UV_W = BlockModelRenderer.defaultUvs(RIM_W);
    private static final double[][] RIM_UV_E = BlockModelRenderer.defaultUvs(RIM_E);

    private static final double[][] PILLAR_UV_1 = BlockModelRenderer.defaultUvs(PILLAR_1);
    private static final double[][] PILLAR_UV_2 = BlockModelRenderer.defaultUvs(PILLAR_2);
    private static final double[][] PILLAR_UV_3 = BlockModelRenderer.defaultUvs(PILLAR_3);
    private static final double[][] PILLAR_UV_4 = BlockModelRenderer.defaultUvs(PILLAR_4);

    private final int renderId;

    public SocketBlockRenderer(int renderId) {
        this.renderId = renderId;
    }

    @Override
    public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
        if (!(block instanceof BlockEnergizingSocket)) {
            return;
        }
        GL11.glPushMatrix();
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        try {
            Tessellator tessellator = Tessellator.instance;
            tessellator.startDrawingQuads();
            drawBoxes(tessellator, 0.0D, 0.0D, 0.0D, false, 0xF000F0);
            tessellator.draw();
        } finally {
            GL11.glPopMatrix();
        }
    }

    @Override
    public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId,
        RenderBlocks renderer) {
        if (!(block instanceof BlockEnergizingSocket)) {
            return false;
        }
        boolean savedAO = renderer.enableAO;
        renderer.enableAO = false;
        try {
            int brightness = block.getMixedBrightnessForBlock(world, x, y, z);
            Tessellator tessellator = Tessellator.instance;
            tessellator.setBrightness(brightness);
            drawBoxes(tessellator, x, y, z, true, brightness);
            io.github.miguelsilvaporto.sccport.client.CableWireRenderer
                .draw(world, x, y, z, block, world.getBlockMetadata(x, y, z), tessellator, true, brightness);
            return true;
        } finally {
            renderer.enableAO = savedAO;
        }
    }

    private static void drawBoxes(Tessellator tessellator, double ox, double oy, double oz, boolean shaded,
        int brightness) {
        IIcon side = BlockEnergizingSocket.sideIcon();
        IIcon top = BlockEnergizingSocket.topIcon();
        IIcon bottom = BlockEnergizingSocket.bottomIcon();
        IIcon pillar = BlockEnergizingSocket.pillarIcon();
        IIcon floor = BlockEnergizingSocket.floorIcon();
        IIcon[] baseIcons = { bottom, floor, side, side, side, side };
        BlockModelRenderer.drawBox(tessellator, ox, oy, oz, BASE, BASE_UV, baseIcons, 0, shaded, brightness);
        IIcon[] pillarIcons = { null, null, pillar, pillar, pillar, pillar };
        BlockModelRenderer.drawBox(tessellator, ox, oy, oz, PILLAR_1, PILLAR_UV_1, pillarIcons, 0, shaded, brightness);
        BlockModelRenderer.drawBox(tessellator, ox, oy, oz, PILLAR_2, PILLAR_UV_2, pillarIcons, 0, shaded, brightness);
        BlockModelRenderer.drawBox(tessellator, ox, oy, oz, PILLAR_3, PILLAR_UV_3, pillarIcons, 0, shaded, brightness);
        BlockModelRenderer.drawBox(tessellator, ox, oy, oz, PILLAR_4, PILLAR_UV_4, pillarIcons, 0, shaded, brightness);
        IIcon[] rimIcons = { side, top, side, side, side, side };
        BlockModelRenderer.drawBox(tessellator, ox, oy, oz, RIM_N, RIM_UV_N, rimIcons, 0, shaded, brightness);
        BlockModelRenderer.drawBox(tessellator, ox, oy, oz, RIM_S, RIM_UV_S, rimIcons, 0, shaded, brightness);
        BlockModelRenderer.drawBox(tessellator, ox, oy, oz, RIM_W, RIM_UV_W, rimIcons, 0, shaded, brightness);
        BlockModelRenderer.drawBox(tessellator, ox, oy, oz, RIM_E, RIM_UV_E, rimIcons, 0, shaded, brightness);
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
