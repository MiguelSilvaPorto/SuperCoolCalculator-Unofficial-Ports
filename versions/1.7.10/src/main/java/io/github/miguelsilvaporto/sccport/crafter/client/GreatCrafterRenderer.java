/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Big and Huge Calculation Crafter animation adapted from Super Cool Calculator 1.7.3 by
 * XxRonaldxX (MIT), file de/scc/calculator/client/star/GreatCrafterRenderer.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.crafter.client;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.assembly.CrafterAssembly;
import io.github.miguelsilvaporto.sccport.client.star.StarFx;
import io.github.miguelsilvaporto.sccport.client.star.StarRender;
import io.github.miguelsilvaporto.sccport.crafter.BlockCrafterLattice;
import io.github.miguelsilvaporto.sccport.crafter.BlockCrafterSpire;
import io.github.miguelsilvaporto.sccport.crafter.CrafterBlocks;
import io.github.miguelsilvaporto.sccport.crafter.CrafterJobView;
import io.github.miguelsilvaporto.sccport.crafter.TileEntityGreatCrafter;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/**
 * Tile entity renderer of the Big and Huge Calculation Crafters: build shockwave, corner laser
 * square, ground ring, corner glows and ribbons, focus glows, floating result, orbiting pattern
 * and other jobs, and the ghost preview while the structure is incomplete.
 */
@SideOnly(Side.CLIENT)
public final class GreatCrafterRenderer extends TileEntitySpecialRenderer {

    private static final int BASIC_GLOW = 14722618;

    @Override
    public void renderTileEntityAt(TileEntity entity, double x, double y, double z, float partialTicks) {
        if (!(entity instanceof TileEntityGreatCrafter)) {
            return;
        }
        TileEntityGreatCrafter tile = (TileEntityGreatCrafter) entity;
        World world = tile.getWorldObj();
        if (world == null) {
            return;
        }
        int boundTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_LIGHTING_BIT
                | GL11.GL_FOG_BIT
                | GL11.GL_TEXTURE_BIT
                | GL11.GL_CURRENT_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef((float) x, (float) y, (float) z);
            StarFx.setRenderOrigin(tile.xCoord, tile.yCoord, tile.zCoord);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_FOG);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glShadeModel(GL11.GL_SMOOTH);

            double time = world.getTotalWorldTime() + partialTicks;
            boolean anim = StarRender.anim();
            int size = tile.size();
            if (!tile.isComplete()) {
                renderPreview(tile, size, time);
                return;
            }
            int color = tile.tier() == SccTier.BASIC ? BASIC_GLOW
                : tile.tier()
                    .color() & 0xFFFFFF;
            double focusY = CrafterAssembly.focusY(size);
            List<CrafterJobView> jobs = tile.jobViews();
            boolean working = !jobs.isEmpty();
            long now = world.getTotalWorldTime();
            long formedAt = tile.formedAt();
            if (CrafterAssembly.shockwaveActive(now, formedAt)) {
                double progress = CrafterAssembly.shockwaveProgress(now - formedAt, partialTicks);
                glow(StarFx.SHOCKWAVE);
                StarFx.flat(
                    0.5D,
                    0.42D,
                    0.5D,
                    (float) CrafterAssembly.shockwaveRadius(size, progress),
                    color,
                    (float) CrafterAssembly.shockwaveAlpha(progress),
                    0.0F,
                    0.0F);
            }

            int reach = CrafterAssembly.reach(size);
            float cornerU = (float) CrafterAssembly.cornerBeamU(time, anim);
            glow(StarFx.LASER);
            for (int corner = 0; corner < 4; corner++) {
                int next = (corner + 1) % 4;
                StarFx.ribbon(
                    CrafterAssembly.cornerX(size, corner),
                    CrafterAssembly.cornerY(size),
                    CrafterAssembly.cornerZ(size, corner),
                    CrafterAssembly.cornerX(size, next),
                    CrafterAssembly.cornerY(size),
                    CrafterAssembly.cornerZ(size, next),
                    0.08F,
                    0.08F,
                    color,
                    (float) CrafterAssembly.cornerBeamAlpha(working),
                    color,
                    (float) CrafterAssembly.cornerBeamAlpha(working),
                    cornerU,
                    cornerU + reach * 2.0F);
            }

            glow(StarFx.SHOCKWAVE);
            StarFx.flat(
                0.5D,
                0.4D,
                0.5D,
                (float) CrafterAssembly.groundRingRadius(size),
                color,
                (float) CrafterAssembly.groundRingAlpha(working),
                (float) CrafterAssembly.groundRingRotation(time, working, anim),
                0.0F);

            for (int corner = 0; corner < 4; corner++) {
                double cx = CrafterAssembly.cornerX(size, corner);
                double cy = CrafterAssembly.cornerY(size);
                double cz = CrafterAssembly.cornerZ(size, corner);
                double pulse = CrafterAssembly.cornerGlowPulse(time, corner);
                glow(StarFx.GLOW);
                StarFx.billboard(
                    cx,
                    cy,
                    cz,
                    (float) CrafterAssembly.cornerGlowRadius(pulse, working),
                    color,
                    (float) CrafterAssembly.cornerGlowAlpha(working),
                    0.0F);
                if (working) {
                    glow(StarFx.LASER);
                    float fromAlpha = (float) CrafterAssembly.cornerRibbonAlpha(pulse, true);
                    float toAlpha = (float) (0.8D * pulse);
                    float u = (float) CrafterAssembly.cornerRibbonU(time, anim);
                    StarFx.ribbon(
                        cx,
                        cy,
                        cz,
                        0.5D,
                        focusY,
                        0.5D,
                        0.11F,
                        0.06F,
                        io.github.miguelsilvaporto.sccport.assembly.AssemblyMath.mix(color, 0xFFFFFF, 0.3F),
                        fromAlpha,
                        0xFFFFFF,
                        toAlpha,
                        u,
                        u + 2.0F);
                }
            }

            double focusPulse = CrafterAssembly.focusGlowPulse(time);
            glow(StarFx.GLOW);
            StarFx.billboard(
                0.5D,
                focusY,
                0.5D,
                (float) CrafterAssembly.focusGlowRadius(size, focusPulse, working),
                color,
                (float) CrafterAssembly.focusGlowAlpha(working),
                0.0F);
            StarFx.flat(0.5D, 0.78D, 0.5D, 0.55F, color, (float) CrafterAssembly.focusFlatAlpha(working), 0.0F, 0.0F);

            if (working) {
                ItemStack result = jobs.get(0)
                    .renderStack();
                if (result != null && result.stackSize > 0 && result.getItem() != null) {
                    StarRender.drawItem(
                        result,
                        0.5D,
                        CrafterAssembly.resultItemY(size, time),
                        0.5D,
                        (float) CrafterAssembly.resultItemRotation(time, anim),
                        CrafterAssembly.resultItemScale(size));
                }
                List<ItemStack> pattern = tile.patternStacks();
                int patternCount = 0;
                for (ItemStack stack : pattern) {
                    if (stack != null && stack.stackSize > 0 && stack.getItem() != null) {
                        patternCount++;
                    }
                }
                if (patternCount > 0) {
                    double radius = CrafterAssembly.patternOrbitRadius(size, time);
                    int dense = 0;
                    for (ItemStack stack : pattern) {
                        if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
                            continue;
                        }
                        double angle = CrafterAssembly.patternAngle(time, dense, patternCount, anim);
                        double px = 0.5D + Math.cos(angle) * radius;
                        double pz = 0.5D + Math.sin(angle) * radius;
                        double py = CrafterAssembly.patternY(size, time, dense, anim);
                        StarRender.drawItem(
                            stack,
                            px,
                            py,
                            pz,
                            (float) CrafterAssembly.patternRotation(time, dense, anim),
                            CrafterAssembly.patternScale(size, time, anim));
                        dense++;
                    }
                    double flash = CrafterAssembly.patternFlashProgress(time, anim);
                    if (!Double.isNaN(flash)) {
                        glow(StarFx.GLOW);
                        StarFx.billboard(
                            0.5D,
                            focusY,
                            0.5D,
                            CrafterAssembly.patternFlashRadius(flash),
                            0xFFFFFF,
                            CrafterAssembly.patternFlashAlpha(flash),
                            0.0F);
                    }
                }
                int others = Math.min(12, jobs.size() - 1);
                double otherRadius = CrafterAssembly.otherItemOrbitRadius(size);
                float otherScale = CrafterAssembly.otherItemScale(size);
                for (int i = 0; i < others; i++) {
                    ItemStack stack = jobs.get(i + 1)
                        .renderStack();
                    if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
                        continue;
                    }
                    double angle = CrafterAssembly.otherItemAngle(time, i, others, anim);
                    double px = 0.5D + Math.cos(angle) * otherRadius;
                    double pz = 0.5D + Math.sin(angle) * otherRadius;
                    double py = CrafterAssembly.otherItemY(size, time, i, anim);
                    StarRender.drawItem(
                        stack,
                        px,
                        py,
                        pz,
                        (float) CrafterAssembly.otherItemRotation(time, i, anim),
                        otherScale);
                    glow(StarFx.GLOW);
                    StarFx.ribbon(px, py, pz, 0.5D, focusY, 0.5D, 0.05F, 0.02F, color, 0.35F, color, 0.05F, 0.0D, 1.0D);
                }
            }
        } finally {
            GL11.glShadeModel(GL11.GL_FLAT);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, boundTexture);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private static void glow(net.minecraft.util.ResourceLocation texture) {
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glDepthMask(false);
        GL11.glShadeModel(GL11.GL_SMOOTH);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        StarFx.beginGlow();
        StarFx.bind(texture);
    }

    private static void renderPreview(TileEntityGreatCrafter tile, int size, double time) {
        World world = tile.getWorldObj();
        if (world == null
            || !StarRender.playerNear(tile.xCoord + 0.5D, tile.yCoord + 0.5D, tile.zCoord + 0.5D, 576.0D)) {
            return;
        }
        Item latticeItem = CrafterBlocks.LATTICE == null ? null : Item.getItemFromBlock(CrafterBlocks.LATTICE);
        Item spireItem = CrafterBlocks.SPIRE == null ? null : Item.getItemFromBlock(CrafterBlocks.SPIRE);
        Block coreBlock = world.blockExists(tile.xCoord, tile.yCoord, tile.zCoord)
            ? world.getBlock(tile.xCoord, tile.yCoord, tile.zCoord)
            : null;
        Item coreItem = coreBlock == null ? null : Item.getItemFromBlock(coreBlock);
        if (!StarRender.playerHolds(latticeItem, spireItem, coreItem)) {
            return;
        }
        float alpha = CrafterAssembly.previewAlpha(time);
        double[] latticeBox = { 0.0D, 0.0D, 0.0D, 1.0D, 1.0D, 1.0D };
        double[] spireBox = { 0.25D, 0.0D, 0.25D, 0.75D, 1.0D, 0.75D };
        int reach = CrafterAssembly.reach(size);
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                int bx = tile.xCoord + dx;
                int bz = tile.zCoord + dz;
                if (!world.blockExists(bx, tile.yCoord, bz)) {
                    continue;
                }
                Block block = world.getBlock(bx, tile.yCoord, bz);
                if (block instanceof BlockCrafterLattice) {
                    continue;
                }
                if (block != null && (block == Blocks.air || block.isReplaceable(world, bx, tile.yCoord, bz))) {
                    StarRender.ghost("crafter_lattice", dx, 0.0D, dz, alpha, latticeBox);
                }
            }
        }
        int pillar = CrafterAssembly.pillarHeight(size);
        for (int dx = -reach; dx <= reach; dx += reach * 2) {
            for (int dz = -reach; dz <= reach; dz += reach * 2) {
                for (int dy = 1; dy <= pillar; dy++) {
                    int bx = tile.xCoord + dx;
                    int by = tile.yCoord + dy;
                    int bz = tile.zCoord + dz;
                    if (!world.blockExists(bx, by, bz)) {
                        continue;
                    }
                    Block block = world.getBlock(bx, by, bz);
                    if (block instanceof BlockCrafterSpire) {
                        continue;
                    }
                    if (block != null && (block == Blocks.air || block.isReplaceable(world, bx, by, bz))) {
                        StarRender.ghost("crafter_spire", dx, dy, dz, alpha * 0.85F, spireBox);
                    }
                }
            }
        }
    }
}
