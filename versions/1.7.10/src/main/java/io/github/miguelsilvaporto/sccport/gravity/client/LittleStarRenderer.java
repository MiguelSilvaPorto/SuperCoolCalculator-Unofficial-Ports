/*
 * Part of Super Cool Calculator (Unofficial Port).
 * The Little Star with its glow and the warm light it throws on the walls,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), client/gear/LittleStarRenderer.java and
 * client/gear/LittleStarLight.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gravity.client;

import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.gravity.GravityMod;
import io.github.miguelsilvaporto.sccport.gravity.LittleStarEntity;

@SideOnly(Side.CLIENT)
final class LittleStarRenderer extends Render {

    private static final ResourceLocation CUBE = new ResourceLocation(GravityMod.MODID, "textures/entity/voxel.png");
    private static final ResourceLocation GLOW = new ResourceLocation(
        "scc_unofficial",
        "textures/environment/star_effect_glow.png");
    private static final float UNIT = 0.068F;
    private static final double REACH = 6.0D;
    private static final int WARM = 16762992;
    private static final int HALO = 16762960;
    /** Down, up, north, south, west, east with the strength of each side. */
    private static final double[][] RAYS = { { 0, -1, 0, 1.0D }, { 0, 1, 0, 0.7D }, { 0, 0, -1, 0.8D },
        { 0, 0, 1, 0.8D }, { -1, 0, 0, 0.8D }, { 1, 0, 0, 0.8D } };

    LittleStarRenderer() {
        shadowSize = 0.15F;
        shadowOpaque = 0.4F;
    }

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partial) {
        LittleStarEntity star = (LittleStarEntity) entity;
        float time = star.ticksExisted + partial;
        float dark = darkness(star);
        GlState state = GlState.bright();
        try {
            GL11.glTranslated(x, y, z);
            state.glow();
            bindTexture(GLOW);
            if (dark > 0.05F) {
                pools(star, partial, dark * (0.94F + 0.06F * MathHelper.sin(time * 0.15F)));
            }
            GL11.glTranslatef(0.0F, star.height * 0.5F, 0.0F);
            halo(0.42F + 0.8F * dark + 0.03F * MathHelper.sin(time * 0.15F), 0.45F + 0.2F * dark, time * 0.02F);
            state.solid();
            bindTexture(CUBE);
            float turn = star.prevRenderYawOffset
                + MathHelper.wrapAngleTo180_float(star.renderYawOffset - star.prevRenderYawOffset) * partial;
            GL11.glRotatef(-turn, 0.0F, 1.0F, 0.0F);
            GL11.glRotatef(MathHelper.sin(time * 0.08F) * 8.0F, 0.0F, 0.0F, 1.0F);
            if (star.sitting()) {
                GL11.glScalef(1.0F, 0.92F, 1.0F);
            }
            figure();
        } finally {
            state.restore();
        }
        if (star.hasCustomNameTag() && star == renderManager.field_147941_i) {
            func_147906_a(star, star.getCustomNameTag(), x, y, z, 64);
        }
    }

    /** 0 in the light, 1 in full darkness. */
    static float darkness(int light) {
        return MathHelper.clamp_float((11 - light) / 8.0F, 0.0F, 1.0F);
    }

    private static float darkness(LittleStarEntity star) {
        World world = star.worldObj;
        int x = MathHelper.floor_double(star.posX);
        int y = MathHelper.floor_double(star.posY);
        int z = MathHelper.floor_double(star.posZ);
        int sky = world.getSavedLightValue(EnumSkyBlock.Sky, x, y, z) - world.calculateSkylightSubtracted(1.0F);
        return darkness(Math.max(world.getSavedLightValue(EnumSkyBlock.Block, x, y, z), sky));
    }

    private static int alpha(float value) {
        return Math.max(0, Math.min(255, Math.round(value * 255.0F)));
    }

    private void halo(float size, float strength, float roll) {
        GL11.glPushMatrix();
        GL11.glRotatef(180.0F - renderManager.playerViewY, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(-renderManager.playerViewX, 1.0F, 0.0F, 0.0F);
        GL11.glRotatef((float) Math.toDegrees(roll), 0.0F, 0.0F, 1.0F);
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.setColorRGBA_I(HALO, alpha(strength));
        tessellator.addVertexWithUV(-size, -size, 0.0D, 0.0D, 1.0D);
        tessellator.addVertexWithUV(-size, size, 0.0D, 0.0D, 0.0D);
        tessellator.addVertexWithUV(size, size, 0.0D, 1.0D, 0.0D);
        tessellator.addVertexWithUV(size, -size, 0.0D, 1.0D, 1.0D);
        tessellator.draw();
        GL11.glPopMatrix();
    }

    private static void figure() {
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        for (int[] face : StarFigure.FACES) {
            tessellator.setColorOpaque_I(face[4]);
            int[][] corners = StarFigure.CORNERS[face[3]];
            for (int i = 0; i < 4; i++) {
                tessellator.addVertexWithUV(
                    (face[0] + corners[i][0]) * UNIT,
                    (face[1] + corners[i][1]) * UNIT,
                    (face[2] + corners[i][2]) * UNIT,
                    i == 1 || i == 2 ? 1.0D : 0.0D,
                    i < 2 ? 1.0D : 0.0D);
            }
        }
        tessellator.draw();
    }

    private static void pools(LittleStarEntity star, float partial, float strength) {
        double x = star.lastTickPosX + (star.posX - star.lastTickPosX) * partial;
        double feet = star.lastTickPosY + (star.posY - star.lastTickPosY) * partial;
        double z = star.lastTickPosZ + (star.posZ - star.lastTickPosZ) * partial;
        double y = feet + star.height * 0.5D;
        for (double[] ray : RAYS) {
            MovingObjectPosition hit = star.worldObj.func_147447_a(
                Vec3.createVectorHelper(x, y, z),
                Vec3.createVectorHelper(x + ray[0] * REACH, y + ray[1] * REACH, z + ray[2] * REACH),
                false,
                true,
                false);
            if (hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
                continue;
            }
            double dx = hit.hitVec.xCoord - x;
            double dy = hit.hitVec.yCoord - y;
            double dz = hit.hitVec.zCoord - z;
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double near = 1.0D - distance / REACH;
            if (near <= 0.0D) {
                continue;
            }
            pool(
                dx - ray[0] * 0.02D,
                hit.hitVec.yCoord - feet - ray[1] * 0.02D,
                dz - ray[2] * 0.02D,
                1.6D + distance * 0.7D,
                ray,
                alpha((float) Math.min(1.0D, strength * ray[3] * near * 0.9D)));
        }
    }

    /** A soft patch flat on the wall that the ray has met. */
    private static void pool(double x, double y, double z, double size, double[] ray, int alpha) {
        double ax = ray[0] != 0.0D ? 0.0D : size;
        double az = ray[0] != 0.0D ? size : 0.0D;
        double by = ray[1] != 0.0D ? 0.0D : size;
        double bz = ray[1] != 0.0D ? size : 0.0D;
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.setColorRGBA_I(WARM, alpha);
        tessellator.addVertexWithUV(x - ax, y - by, z - az - bz, 0.0D, 1.0D);
        tessellator.addVertexWithUV(x - ax, y + by, z - az + bz, 0.0D, 0.0D);
        tessellator.addVertexWithUV(x + ax, y + by, z + az + bz, 1.0D, 0.0D);
        tessellator.addVertexWithUV(x + ax, y - by, z + az - bz, 1.0D, 1.0D);
        tessellator.draw();
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return CUBE;
    }
}
