package io.github.miguelsilvaporto.sccport.distributor.client;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.distributor.BlockStellarDistributor;
import io.github.miguelsilvaporto.sccport.terminal.client.BlockModelRenderer;

/** Block-model renderer of the distributor: plates, corner posts, core and cap/spike. */
@SideOnly(Side.CLIENT)
public final class DistributorRenderer implements ISimpleBlockRenderingHandler {

    private static final double[][] FRAME_BOXES = { BlockModelRenderer.box(0, 13, 0, 16, 16, 16),
        BlockModelRenderer.box(0, 0, 0, 16, 3, 16), BlockModelRenderer.box(0, 3, 0, 3, 13, 3),
        BlockModelRenderer.box(13, 3, 0, 16, 13, 3), BlockModelRenderer.box(0, 3, 13, 3, 13, 16),
        BlockModelRenderer.box(13, 3, 13, 16, 13, 16), BlockModelRenderer.box(3, 3, 3, 13, 13, 13) };
    private static final double[][][] FRAME_UVS = new double[FRAME_BOXES.length][][];

    private static final double[] CAP_BOX = BlockModelRenderer.box(5.5D, 16.0D, 5.5D, 10.5D, 17.0D, 10.5D);
    private static final double[] SPIKE_BOX = BlockModelRenderer.box(7.0D, 17.0D, 7.0D, 9.0D, 21.0D, 9.0D);
    private static final double[][] CAP_UVS = { { 5.5D, 5.5D, 10.5D, 10.5D }, { 5.5D, 5.5D, 10.5D, 10.5D },
        { 1.0D, 7.5D, 6.0D, 8.5D }, { 1.0D, 7.5D, 6.0D, 8.5D }, { 1.0D, 7.5D, 6.0D, 8.5D },
        { 1.0D, 7.5D, 6.0D, 8.5D } };
    private static final double[][] SPIKE_UVS = { { 7.0D, 7.0D, 9.0D, 9.0D }, { 7.0D, 7.0D, 9.0D, 9.0D },
        { 4.0D, 5.0D, 6.0D, 9.0D }, { 4.0D, 5.0D, 6.0D, 9.0D }, { 4.0D, 5.0D, 6.0D, 9.0D },
        { 4.0D, 5.0D, 6.0D, 9.0D } };

    static {
        double[][] full = { { 0.0D, 0.0D, 16.0D, 16.0D }, { 0.0D, 0.0D, 16.0D, 16.0D },
            { 0.0D, 0.0D, 16.0D, 16.0D }, { 0.0D, 0.0D, 16.0D, 16.0D }, { 0.0D, 0.0D, 16.0D, 16.0D },
            { 0.0D, 0.0D, 16.0D, 16.0D } };
        for (int i = 0; i < FRAME_UVS.length; i++) {
            FRAME_UVS[i] = full;
        }
    }

    private final int renderId;

    public DistributorRenderer(int renderId) {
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
        if (!(block instanceof BlockStellarDistributor)) {
            return false;
        }
        BlockStellarDistributor distributor = (BlockStellarDistributor) block;
        boolean savedAO = renderer.enableAO;
        renderer.enableAO = false;
        int brightness = block.getMixedBrightnessForBlock(world, x, y, z);
        try {
            Tessellator tessellator = Tessellator.instance;
            int meta = world.getBlockMetadata(x, y, z);
            boolean active = (meta & BlockStellarDistributor.META_ACTIVE) != 0;
            tessellator.setBrightness(brightness);
            draw(tessellator, distributor, active, x, y, z, true, brightness);
            tessellator.setBrightness(brightness);
        } finally {
            renderer.enableAO = savedAO;
        }
        return true;
    }

    @Override
    public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
        if (!(block instanceof BlockStellarDistributor)) {
            return;
        }
        boolean savedAO = renderer.enableAO;
        renderer.enableAO = false;
        GL11.glPushMatrix();
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        try {
            Tessellator tessellator = Tessellator.instance;
            tessellator.startDrawingQuads();
            draw(tessellator, (BlockStellarDistributor) block, false, 0.0D, 0.0D, 0.0D, false, -1);
            tessellator.draw();
        } finally {
            GL11.glPopMatrix();
            renderer.enableAO = savedAO;
        }
    }

    private static void draw(Tessellator tessellator, BlockStellarDistributor block, boolean active, double ox,
        double oy, double oz, boolean shaded, int brightness) {
        IIcon side = block.iconSide(active);
        IIcon top = block.iconTop(active);
        IIcon bottom = block.iconBottom();
        IIcon core = block.iconCore(active);
        IIcon[] frameIcons = { bottom, top, side, side, side, side };
        for (int i = 0; i < FRAME_BOXES.length; i++) {
            BlockModelRenderer.drawBox(
                tessellator,
                ox,
                oy,
                oz,
                FRAME_BOXES[i],
                FRAME_UVS[i],
                frameIcons,
                2,
                shaded,
                brightness);
        }
        IIcon[] coreIcons = { core, core, core, core, core, core };
        int fullBright = 0xF000F0;
        BlockModelRenderer
            .drawBox(tessellator, ox, oy, oz, CAP_BOX, CAP_UVS, coreIcons, 2, shaded, fullBright);
        BlockModelRenderer
            .drawBox(tessellator, ox, oy, oz, SPIKE_BOX, SPIKE_UVS, coreIcons, 2, shaded, fullBright);
        if (brightness >= 0) {
            tessellator.setBrightness(brightness);
        }
    }
}
