/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Renders the standalone Terminal Panel blocks from the 1.7.3 wall_terminal.json /
 * wall_crafting_terminal.json models (MIT, XxRonaldxX).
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
import io.github.miguelsilvaporto.sccport.terminal.PanelModel;

/** ISBRH of a standalone wall panel: a 12x12x1.8 plate oriented by its facing metadata. */
@SideOnly(Side.CLIENT)
public final class TerminalPanelRenderer implements ISimpleBlockRenderingHandler {

    private static final double[] PLATE = BlockModelRenderer.box(2, 2, 0.2D, 14, 14, 2);
    private static final double[][] PLATE_UV = BlockModelRenderer.uvs(
        new double[] { 2, 14, 14, 16 },
        new double[] { 2, 0, 14, 2 },
        new double[] { 0, 0, 16, 16 },
        new double[] { 0, 0, 16, 16 },
        new double[] { 0, 2, 2, 14 },
        new double[] { 14, 2, 16, 14 });

    private final int renderId;

    public TerminalPanelRenderer(int renderId) {
        this.renderId = renderId;
    }

    @Override
    public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
        if (!(block instanceof PanelModel)) {
            return;
        }
        PanelModel panel = (PanelModel) block;
        GL11.glPushMatrix();
        GL11.glRotatef(25.0F, 0.0F, 1.0F, 0.0F);
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        try {
            Tessellator tessellator = Tessellator.instance;
            tessellator.startDrawingQuads();
            BlockModelRenderer.drawBox(tessellator, 0.0D, 0.0D, 0.0D, PLATE, PLATE_UV, icons(panel), 2, false);
            tessellator.draw();
        } finally {
            GL11.glPopMatrix();
        }
    }

    @Override
    public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId,
        RenderBlocks renderer) {
        if (!(block instanceof PanelModel)) {
            return false;
        }
        PanelModel panel = (PanelModel) block;
        int facing = panel.panelFacing(world.getBlockMetadata(x, y, z));
        int brightness = block.getMixedBrightnessForBlock(world, x, y, z);
        Tessellator tessellator = Tessellator.instance;
        BlockModelRenderer.drawBox(tessellator, x, y, z, PLATE, PLATE_UV, icons(panel), facing, true, brightness);
        io.github.miguelsilvaporto.sccport.client.CableWireRenderer
            .draw(world, x, y, z, block, world.getBlockMetadata(x, y, z), tessellator, true, brightness);
        return true;
    }

    private static IIcon[] icons(PanelModel panel) {
        return new IIcon[] { panel.panelIcon(5), panel.panelIcon(4), panel.panelIcon(0), panel.panelIcon(1),
            panel.panelIcon(2), panel.panelIcon(3) };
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
