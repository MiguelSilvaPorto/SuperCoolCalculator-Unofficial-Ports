/*
 * Part of Super Cool Calculator (Unofficial Port).
 */
package io.github.miguelsilvaporto.sccport.wormhole.client;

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
import io.github.miguelsilvaporto.sccport.client.CableRenderer;
import io.github.miguelsilvaporto.sccport.client.FacadeXray;
import io.github.miguelsilvaporto.sccport.client.RenderPass;
import io.github.miguelsilvaporto.sccport.facade.FacadeBlockAccess;
import io.github.miguelsilvaporto.sccport.facade.FacadeHost;
import io.github.miguelsilvaporto.sccport.terminal.client.BlockModelRenderer;
import io.github.miguelsilvaporto.sccport.wormhole.BlockWormholeGate;

/** Renders the gate body in pass 0 and a covered facade in the passes its block allows. */
@SideOnly(Side.CLIENT)
public final class WormholeGateRenderer implements ISimpleBlockRenderingHandler {

    private final int renderId;

    public WormholeGateRenderer(int renderId) {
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
        if (!(block instanceof BlockWormholeGate)) {
            return;
        }
        IIcon[] icons = new IIcon[6];
        for (int side = 0; side < 6; side++) {
            icons[side] = block.getIcon(side, metadata);
        }
        double[] box = { 0.0D, 0.0D, 0.0D, 16.0D, 16.0D, 16.0D };
        GL11.glPushMatrix();
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        try {
            Tessellator tessellator = Tessellator.instance;
            tessellator.startDrawingQuads();
            BlockModelRenderer.drawBox(
                tessellator,
                0.0D,
                0.0D,
                0.0D,
                BlockModelRenderer.box(box[0], box[1], box[2], box[3], box[4], box[5]),
                BlockModelRenderer.defaultUvs(box),
                icons,
                2,
                false,
                0xF000F0);
            tessellator.draw();
        } finally {
            GL11.glPopMatrix();
        }
    }

    @Override
    public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId,
        RenderBlocks renderer) {
        if (!(block instanceof BlockWormholeGate)) {
            return false;
        }
        int pass = RenderPass.current();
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
        boolean savedAO = renderer.enableAO;
        renderer.enableAO = false;
        try {
            return renderer.renderStandardBlock(block, x, y, z);
        } finally {
            renderer.enableAO = savedAO;
        }
    }
}
