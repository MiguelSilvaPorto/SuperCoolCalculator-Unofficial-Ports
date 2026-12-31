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
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.accelerator.BlockJobAccelerator;
import io.github.miguelsilvaporto.sccport.client.CableRenderer;
import io.github.miguelsilvaporto.sccport.client.CableWireRenderer;
import io.github.miguelsilvaporto.sccport.client.FacadeXray;
import io.github.miguelsilvaporto.sccport.client.RenderPass;
import io.github.miguelsilvaporto.sccport.facade.FacadeBlockAccess;
import io.github.miguelsilvaporto.sccport.facade.FacadeHost;
import io.github.miguelsilvaporto.sccport.parts.BlockRedstoneEmitter;
import io.github.miguelsilvaporto.sccport.terminal.client.BlockModelRenderer;

@SideOnly(Side.CLIENT)
public final class AcceleratorRenderer implements ISimpleBlockRenderingHandler {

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
        int pass = RenderPass.current();
        BlockJobAccelerator accelerator = (BlockJobAccelerator) block;
        TileEntity tile = FacadeBlockAccess.tileAt(world, x, y, z);
        Block facade = null;
        if (tile instanceof FacadeHost) {
            FacadeHost host = (FacadeHost) tile;
            if (host.hasFacade() && !FacadeXray.hidesFacade()) {
                facade = host.facadeBlock();
            }
        }
        if (facade != null) {
            boolean can;
            try {
                can = facade.canRenderInPass(pass);
            } catch (RuntimeException | LinkageError ignored) {
                can = false;
            }
            if (pass != 0) {
                return can && CableRenderer.renderFacadeBlock(world, x, y, z, facade, renderer);
            }
            if (!can) {
                return false;
            }
            if (CableRenderer.renderFacadeBlock(world, x, y, z, facade, renderer)) {
                return true;
            }
        }
        if (pass != 0) {
            return false;
        }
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
            CableWireRenderer.draw(world, x, y, z, block, metadata, tessellator, true, brightness);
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

}
