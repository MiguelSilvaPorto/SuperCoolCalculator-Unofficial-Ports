/*
 * Part of Super Cool Calculator (Unofficial Port).
 * World overlay of the Stellar Distributor: thin animated beams to supplied blocks and the orange
 * breathing range cube, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX)
 * DistributorOverlay and CollectorOverlay.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.distributor.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.distributor.DistributorRow;
import io.github.miguelsilvaporto.sccport.distributor.TileEntityStellarDistributor;
import io.github.miguelsilvaporto.sccport.parts.ItemNetworkTool;

@SideOnly(Side.CLIENT)
public final class DistributorOverlay {

    private static final class Spot {

        final int dim;
        final int x;
        final int y;
        final int z;
        boolean beams;
        boolean range;

        Spot(int dim, int x, int y, int z) {
            this.dim = dim;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        try {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc == null || mc.theWorld == null || mc.thePlayer == null || mc.renderViewEntity == null) {
                return;
            }
            World world = mc.theWorld;
            int playerDim = world.provider == null ? 0 : world.provider.dimensionId;
            List<Spot> spots = collectSpots(mc, world, playerDim);
            if (spots.isEmpty()) {
                return;
            }
            EntityLivingBase view = mc.renderViewEntity;
            double partial = event.partialTicks;
            double camX = view.prevPosX + (view.posX - view.prevPosX) * partial;
            double camY = view.prevPosY + (view.posY - view.prevPosY) * partial;
            double camZ = view.prevPosZ + (view.posZ - view.prevPosZ) * partial;
            boolean drew = false;
            for (Spot spot : spots) {
                if (!world.blockExists(spot.x, spot.y, spot.z)) {
                    continue;
                }
                TileEntity tile = world.getTileEntity(spot.x, spot.y, spot.z);
                if (!(tile instanceof TileEntityStellarDistributor)) {
                    continue;
                }
                TileEntityStellarDistributor distributor = (TileEntityStellarDistributor) tile;
                if (spot.beams) {
                    drawBeams(world, distributor, camX, camY, camZ);
                    drew = true;
                }
                if (spot.range) {
                    int range = distributor.range();
                    if (range > 0) {
                        drawRange(distributor, range, camX, camY, camZ);
                        drew = true;
                    }
                }
            }
            if (drew) {
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            }
        } catch (Throwable ignored) {
            // The world overlay must never break rendering.
        }
    }

    private List<Spot> collectSpots(Minecraft mc, World world, int playerDim) {
        List<Spot> spots = new ArrayList<Spot>();
        if (DistributorClientState.hasOpen && DistributorClientState.openDim == playerDim) {
            Spot spot = new Spot(
                DistributorClientState.openDim,
                DistributorClientState.openX,
                DistributorClientState.openY,
                DistributorClientState.openZ);
            spot.beams = true;
            spot.range = true;
            spots.add(spot);
        }
        if (DistributorClientState.hasPinnedLinks && DistributorClientState.pinnedLinksDim == playerDim) {
            Spot spot = find(
                spots,
                DistributorClientState.pinnedLinksX,
                DistributorClientState.pinnedLinksY,
                DistributorClientState.pinnedLinksZ);
            if (spot == null) {
                spot = new Spot(
                    playerDim,
                    DistributorClientState.pinnedLinksX,
                    DistributorClientState.pinnedLinksY,
                    DistributorClientState.pinnedLinksZ);
                spots.add(spot);
            }
            spot.beams = true;
        }
        if (DistributorClientState.hasPinnedRange && DistributorClientState.pinnedRangeDim == playerDim) {
            Spot spot = find(
                spots,
                DistributorClientState.pinnedRangeX,
                DistributorClientState.pinnedRangeY,
                DistributorClientState.pinnedRangeZ);
            if (spot == null) {
                spot = new Spot(
                    playerDim,
                    DistributorClientState.pinnedRangeX,
                    DistributorClientState.pinnedRangeY,
                    DistributorClientState.pinnedRangeZ);
                spots.add(spot);
            }
            spot.range = true;
        }
        ItemStack held = mc.thePlayer.getCurrentEquippedItem();
        if (held != null && held.getItem() instanceof ItemNetworkTool) {
            int[] bound = ((ItemNetworkTool) held.getItem()).boundPos(held);
            if (bound != null && bound[0] == playerDim) {
                Spot spot = find(spots, bound[1], bound[2], bound[3]);
                if (spot == null) {
                    spot = new Spot(playerDim, bound[1], bound[2], bound[3]);
                    spots.add(spot);
                }
                spot.beams = true;
            }
        }
        return spots;
    }

    private static Spot find(List<Spot> spots, int x, int y, int z) {
        for (Spot spot : spots) {
            if (spot.x == x && spot.y == y && spot.z == z) {
                return spot;
            }
        }
        return null;
    }

    private static void drawBeams(World world, TileEntityStellarDistributor tile, double camX, double camY,
        double camZ) {
        int dim = world.provider == null ? 0 : world.provider.dimensionId;
        List<DistributorRow> rows = tile.shown();
        if (rows == null || rows.isEmpty()) {
            return;
        }
        long time = Minecraft.getSystemTime();
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(-camX, -camY, -camZ);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDepthMask(false);
            Tessellator tessellator = Tessellator.instance;
            tessellator.setBrightness(0xF000F0);
            tessellator.startDrawingQuads();
            int drawn = 0;
            for (DistributorRow row : rows) {
                if (drawn >= 200) {
                    break;
                }
                if (row == null || row.dim != dim) {
                    continue;
                }
                if (row.status != DistributorRow.ST_SUPPLIED && row.status != DistributorRow.ST_FULL
                    && row.status != DistributorRow.ST_SOURCE) {
                    continue;
                }
                double sx = tile.xCoord + 0.5D;
                double sy = tile.yCoord + 0.65D;
                double sz = tile.zCoord + 0.5D;
                double ex = row.x + 0.5D;
                double ey = row.y + 0.5D;
                double ez = row.z + 0.5D;
                double dx = ex - sx;
                double dy = ey - sy;
                double dz = ez - sz;
                if (dx * dx + dy * dy + dz * dz < 0.01D) {
                    continue;
                }
                double mx = (sx + ex) * 0.5D;
                double my = (sy + ey) * 0.5D;
                double mz = (sz + ez) * 0.5D;
                double cx = camX - mx;
                double cy = camY - my;
                double cz = camZ - mz;
                double nx = dy * cz - dz * cy;
                double ny = dz * cx - dx * cz;
                double nz = dx * cy - dy * cx;
                double len = Math.sqrt(nx * nx + ny * ny + nz * nz);
                if (len < 1.0E-5D) {
                    nx = 0.0D;
                    ny = 1.0D;
                    nz = 0.0D;
                    len = 1.0D;
                }
                nx /= len;
                ny /= len;
                nz /= len;
                double pulse = 0.75D + 0.25D * Math.sin(time * 0.004D + row.x * 0.7D + row.z * 0.3D);
                double width = 0.045D * pulse;
                float r;
                float g;
                float b;
                float alpha;
                if (row.status == DistributorRow.ST_SOURCE) {
                    r = 214 / 255.0F;
                    g = 77 / 255.0F;
                    b = 255 / 255.0F;
                    alpha = 0.62F;
                } else if (row.status == DistributorRow.ST_FULL) {
                    r = 208 / 255.0F;
                    g = 174 / 255.0F;
                    b = 174 / 255.0F;
                    alpha = 0.32F;
                } else {
                    r = 1.0F;
                    g = 208 / 255.0F;
                    b = 174 / 255.0F;
                    alpha = 0.66F;
                }
                // Fade towards the far end slightly so the beam has direction.
                tessellator.setColorRGBA_F(r, g, b, alpha);
                tessellator.addVertexWithUV((sx - nx * width) - 0, sy - ny * width, sz - nz * width, 0, 0);
                tessellator.addVertexWithUV(sx + nx * width, sy + ny * width, sz + nz * width, 0, 0);
                tessellator
                    .addVertexWithUV(ex + nx * width * 0.7D, ey + ny * width * 0.7D, ez + nz * width * 0.7D, 0, 0);
                tessellator
                    .addVertexWithUV(ex - nx * width * 0.7D, ey - ny * width * 0.7D, ez - nz * width * 0.7D, 0, 0);
                drawn++;
            }
            tessellator.draw();
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private static void drawRange(TileEntityStellarDistributor tile, int range, double camX, double camY, double camZ) {
        long time = Minecraft.getSystemTime();
        double pulse = 0.55D + 0.45D * Math.sin(time * 0.0035D);
        float alpha = (float) (0.24D + 0.22D * pulse);
        double x1 = tile.xCoord - range;
        double y1 = Math.max(0, tile.yCoord - range);
        double z1 = tile.zCoord - range;
        double x2 = tile.xCoord + range + 1;
        double y2 = Math.min(256, tile.yCoord + range + 1);
        double z2 = tile.zCoord + range + 1;
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(-camX, -camY, -camZ);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDepthMask(false);
            GL11.glLineWidth(2.0F);
            Tessellator tessellator = Tessellator.instance;
            tessellator.setBrightness(0xF000F0);
            tessellator.startDrawing(GL11.GL_LINES);
            tessellator.setColorRGBA_F(1.0F, 0.78F, 0.18F, alpha);
            edge(tessellator, x1, y1, z1, x2, y1, z1);
            edge(tessellator, x2, y1, z1, x2, y1, z2);
            edge(tessellator, x2, y1, z2, x1, y1, z2);
            edge(tessellator, x1, y1, z2, x1, y1, z1);
            edge(tessellator, x1, y2, z1, x2, y2, z1);
            edge(tessellator, x2, y2, z1, x2, y2, z2);
            edge(tessellator, x2, y2, z2, x1, y2, z2);
            edge(tessellator, x1, y2, z2, x1, y2, z1);
            edge(tessellator, x1, y1, z1, x1, y2, z1);
            edge(tessellator, x2, y1, z1, x2, y2, z1);
            edge(tessellator, x2, y1, z2, x2, y2, z2);
            edge(tessellator, x1, y1, z2, x1, y2, z2);
            tessellator.draw();
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private static void edge(Tessellator tessellator, double x1, double y1, double z1, double x2, double y2,
        double z2) {
        tessellator.addVertex(x1, y1, z1);
        tessellator.addVertex(x2, y2, z2);
    }
}
