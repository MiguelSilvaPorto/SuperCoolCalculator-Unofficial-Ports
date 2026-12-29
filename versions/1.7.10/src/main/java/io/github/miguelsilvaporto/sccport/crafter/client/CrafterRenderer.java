package io.github.miguelsilvaporto.sccport.crafter.client;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.crafter.BlockCalculationCrafter;
import io.github.miguelsilvaporto.sccport.crafter.BlockCrafterLattice;
import io.github.miguelsilvaporto.sccport.crafter.BlockCrafterSpire;
import io.github.miguelsilvaporto.sccport.crafter.BlockGreatCrafter;
import io.github.miguelsilvaporto.sccport.crafter.CrafterMeta;
import io.github.miguelsilvaporto.sccport.terminal.client.BlockModelRenderer;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** ISBRH for the 7-box calculation crafter, 8/4-box great crafter, lattice and spire. */
@SideOnly(Side.CLIENT)
public class CrafterRenderer implements ISimpleBlockRenderingHandler {

    private final int renderId;

    public CrafterRenderer(int renderId) {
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
        if (!(block instanceof BlockCalculationCrafter) && !(block instanceof BlockCrafterLattice)
            && !(block instanceof BlockCrafterSpire)) {
            return false;
        }
        boolean savedAO = renderer.enableAO;
        renderer.enableAO = false;
        try {
            Tessellator tessellator = Tessellator.instance;
            tessellator.setBrightness(block.getMixedBrightnessForBlock(world, x, y, z));
            int meta = world.getBlockMetadata(x, y, z);
            drawBlock(tessellator, x, y, z, block, meta, true);
            io.github.miguelsilvaporto.sccport.client.CableWireRenderer
                .draw(world, x, y, z, block, meta, tessellator, true, -1);
        } finally {
            renderer.enableAO = savedAO;
        }
        return true;
    }

    @Override
    public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
        if (!(block instanceof BlockCalculationCrafter) && !(block instanceof BlockCrafterLattice)
            && !(block instanceof BlockCrafterSpire)) {
            return;
        }
        boolean savedAO = renderer.enableAO;
        renderer.enableAO = false;
        GL11.glPushMatrix();
        GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
        try {
            Tessellator tessellator = Tessellator.instance;
            tessellator.startDrawingQuads();
            drawBlock(tessellator, 0.0D, 0.0D, 0.0D, block, metadata, false);
            tessellator.draw();
        } finally {
            GL11.glPopMatrix();
            renderer.enableAO = savedAO;
        }
    }

    private static void drawBlock(Tessellator tessellator, double ox, double oy, double oz, Block block, int meta,
        boolean shaded) {
        if (block instanceof BlockGreatCrafter) {
            BlockGreatCrafter great = (BlockGreatCrafter) block;
            drawGreat(
                tessellator,
                ox,
                oy,
                oz,
                great.tier(),
                CrafterMeta.formed(meta),
                CrafterMeta.active(meta),
                shaded);
        } else if (block instanceof BlockCalculationCrafter) {
            drawCalculation(
                tessellator,
                ox,
                oy,
                oz,
                ((BlockCalculationCrafter) block).tier(),
                CrafterMeta.active(meta),
                shaded);
        } else if (block instanceof BlockCrafterLattice) {
            drawLattice(tessellator, ox, oy, oz, CrafterMeta.formed(meta), shaded);
        } else if (block instanceof BlockCrafterSpire) {
            drawSpire(tessellator, ox, oy, oz, CrafterMeta.formed(meta), shaded);
        }
    }

    private static void drawCalculation(Tessellator tessellator, double ox, double oy, double oz, SccTier tier,
        boolean active, boolean shaded) {
        IIcon side = CrafterIcons.side(tier, active);
        IIcon top = CrafterIcons.top(tier, active);
        IIcon base = CrafterIcons.side(tier, false);
        // Inner faces show one flat pixel of the side texture, as in the model of the original.
        double[] left = { 0, 10, 1, 11 };
        double[] right = { 15, 10, 16, 11 };
        part(
            tessellator,
            ox,
            oy,
            oz,
            b(0, 13, 0, 16, 16, 16),
            side,
            top,
            side,
            shaded,
            new double[] { 2, 0, 3, 1 },
            null,
            null,
            null,
            null,
            null);
        part(
            tessellator,
            ox,
            oy,
            oz,
            b(0, 0, 0, 16, 3, 16),
            side,
            side,
            base,
            shaded,
            null,
            new double[] { 2, 15, 3, 16 },
            null,
            null,
            null,
            null);
        part(
            tessellator,
            ox,
            oy,
            oz,
            b(0, 3, 0, 3, 13, 3),
            side,
            null,
            null,
            shaded,
            null,
            null,
            null,
            left,
            null,
            right);
        part(
            tessellator,
            ox,
            oy,
            oz,
            b(13, 3, 0, 16, 13, 3),
            side,
            null,
            null,
            shaded,
            null,
            null,
            null,
            right,
            left,
            null);
        part(
            tessellator,
            ox,
            oy,
            oz,
            b(0, 3, 13, 3, 13, 16),
            side,
            null,
            null,
            shaded,
            null,
            null,
            right,
            null,
            null,
            left);
        part(
            tessellator,
            ox,
            oy,
            oz,
            b(13, 3, 13, 16, 13, 16),
            side,
            null,
            null,
            shaded,
            null,
            null,
            left,
            null,
            right,
            null);
        box(tessellator, ox, oy, oz, 3, 3, 3, 13, 13, 13, side, top, base, shaded);
    }

    private static double[] b(double x1, double y1, double z1, double x2, double y2, double z2) {
        return BlockModelRenderer.box(x1, y1, z1, x2, y2, z2);
    }

    /** A box with own UV for some faces, order down, up, north, south, west, east. */
    private static void part(Tessellator tessellator, double ox, double oy, double oz, double[] box, IIcon side,
        IIcon top, IIcon bottom, boolean shaded, double[]... own) {
        double[][] uv = BlockModelRenderer.defaultUvs(box);
        for (int i = 0; i < 6; i++) {
            if (own[i] != null) {
                uv[i] = own[i];
            }
        }
        IIcon[] icons = { bottom, top, side, side, side, side };
        BlockModelRenderer.drawBox(tessellator, ox, oy, oz, box, uv, icons, 2, shaded);
    }

    private static void drawGreat(Tessellator tessellator, double ox, double oy, double oz, SccTier tier,
        boolean formed, boolean active, boolean shaded) {
        IIcon side = CrafterIcons.side(tier, active);
        IIcon top = CrafterIcons.top(tier, active);
        IIcon plate = CrafterIcons.PLATE;
        IIcon trim = CrafterIcons.TRIM;
        IIcon steel = CrafterIcons.STEEL;
        IIcon tread = CrafterIcons.TREAD;
        if (!formed) {
            box(tessellator, ox, oy, oz, 0, 0, 0, 16, 4, 16, plate, plate, plate, shaded);
            box(tessellator, ox, oy, oz, 2, 4, 2, 14, 14, 14, side, top, null, shaded);
            box(tessellator, ox, oy, oz, 1, 7, 1, 15, 10, 15, trim, trim, trim, shaded);
            box(tessellator, ox, oy, oz, 0, 4, 0, 3, 16, 3, steel, steel, null, shaded);
            box(tessellator, ox, oy, oz, 13, 4, 0, 16, 16, 3, steel, steel, null, shaded);
            box(tessellator, ox, oy, oz, 0, 4, 13, 3, 16, 16, steel, steel, null, shaded);
            box(tessellator, ox, oy, oz, 13, 4, 13, 16, 16, 16, steel, steel, null, shaded);
            box(tessellator, ox, oy, oz, 3, 14, 3, 13, 16, 13, trim, top, trim, shaded);
        } else {
            box(tessellator, ox, oy, oz, 0, 0, 0, 16, 4, 16, plate, plate, plate, shaded);
            box(tessellator, ox, oy, oz, 0, 4, 0, 16, 6, 16, trim, tread, null, shaded);
            box(tessellator, ox, oy, oz, 3, 6, 3, 13, 10, 13, side, top, plate, shaded);
            box(tessellator, ox, oy, oz, 2, 10, 2, 14, 12, 14, trim, top, trim, shaded);
        }
    }

    private static void drawLattice(Tessellator tessellator, double ox, double oy, double oz, boolean formed,
        boolean shaded) {
        IIcon plate = CrafterIcons.PLATE;
        IIcon trim = CrafterIcons.TRIM;
        IIcon vent = CrafterIcons.VENT;
        IIcon grid = CrafterIcons.GRID != null ? CrafterIcons.GRID : CrafterIcons.TOP.get(SccTier.BASIC);
        IIcon tread = CrafterIcons.TREAD;
        box(tessellator, ox, oy, oz, 0, 0, 0, 16, 4, 16, plate, plate, plate, shaded);
        if (formed) {
            box(tessellator, ox, oy, oz, 0, 4, 0, 16, 6, 16, trim, tread, plate, shaded);
        } else {
            box(tessellator, ox, oy, oz, 1, 4, 1, 15, 12, 15, vent, plate, plate, shaded);
            box(tessellator, ox, oy, oz, 0, 12, 0, 16, 16, 16, trim, grid, plate, shaded);
        }
    }

    private static void drawSpire(Tessellator tessellator, double ox, double oy, double oz, boolean formed,
        boolean shaded) {
        IIcon steel = CrafterIcons.STEEL;
        IIcon trim = CrafterIcons.TRIM;
        IIcon crystal = CrafterIcons.CRYSTAL;
        if (formed) {
            box(tessellator, ox, oy, oz, 5, -10, 5, 11, 0, 11, steel, steel, steel, shaded);
            box(tessellator, ox, oy, oz, 3, -10, 3, 13, -8, 13, trim, trim, trim, shaded);
        }
        box(tessellator, ox, oy, oz, 4, 0, 4, 12, 3, 12, trim, trim, trim, shaded);
        box(tessellator, ox, oy, oz, 5, 3, 5, 11, 13, 11, steel, steel, steel, shaded);
        box(tessellator, ox, oy, oz, 4, 13, 4, 12, 16, 12, trim, trim, trim, shaded);
        box(tessellator, ox, oy, oz, 4.5D, 5, 6.5D, 11.5D, 11, 9.5D, crystal, crystal, crystal, shaded);
        box(tessellator, ox, oy, oz, 6.5D, 5, 4.5D, 9.5D, 11, 11.5D, crystal, crystal, crystal, shaded);
    }

    private static void box(Tessellator tessellator, double ox, double oy, double oz, double x1, double y1, double z1,
        double x2, double y2, double z2, IIcon side, IIcon top, IIcon bottom, boolean shaded) {
        double[] box = BlockModelRenderer.box(x1, y1, z1, x2, y2, z2);
        IIcon[] icons = { bottom, top, side, side, side, side };
        BlockModelRenderer.drawBox(tessellator, ox, oy, oz, box, BlockModelRenderer.defaultUvs(box), icons, 2, shaded);
    }
}
