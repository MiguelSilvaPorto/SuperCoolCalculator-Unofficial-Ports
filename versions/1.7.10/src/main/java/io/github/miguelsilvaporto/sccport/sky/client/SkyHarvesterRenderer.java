/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Lens, tower pulse and beam bending adapted from Super Cool Calculator 1.7.3 by XxRonaldxX
 * (MIT), file de/scc/calculator/client/star/SkyHarvesterRenderer.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sky.client;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.sky.LensItem;
import io.github.miguelsilvaporto.sccport.sky.SkyHarvesterCore;
import io.github.miguelsilvaporto.sccport.sky.SkyObject;
import io.github.miguelsilvaporto.sccport.sky.TileEntitySkyHarvester;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/**
 * Client renderer of the single Sky Harvester: the floating lens, the gimbal glow, the hum and
 * the beams that leave the lens, bend away for the Singularity and disappear behind blocks
 * through the normal depth test.
 */
@SideOnly(Side.CLIENT)
public final class SkyHarvesterRenderer extends TileEntitySpecialRenderer {

    private static final double LENGTH = 256.0D;
    private static final ResourceLocation GLOW = new ResourceLocation(
        "scc_unofficial",
        "textures/environment/sky_glow.png");
    private static final ResourceLocation BEAM = new ResourceLocation(
        "scc_unofficial",
        "textures/environment/beam.png");
    private static final Map<Long, Long> LAST_HUM = new HashMap<Long, Long>();

    @Override
    public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float partialTicks) {
        if (!(tile instanceof TileEntitySkyHarvester)) {
            return;
        }
        World world = tile.getWorldObj();
        if (world == null) {
            return;
        }
        TileEntitySkyHarvester harvester = (TileEntitySkyHarvester) tile;
        SkyHarvesterCore core = harvester.core();
        LensItem lens = core.lens();
        double gameTime = world.getTotalWorldTime() + partialTicks;
        double lensY = y + SkyHarvesterCore.LENS_HEIGHT + Math.sin(gameTime * 0.06D) * 0.03D;
        if (lens != null) {
            renderLens(lens, x + 0.5D, lensY, z + 0.5D, partialTicks, core.beams() != 0);
        }
        int beams = core.beams();
        if (beams != 0) {
            HarvesterGlow.note(beams, world.getTotalWorldTime());
            if (lens != null && !core.beamsHidden() && core.formed()) {
                renderBeams(core, lens, world, x, y, z, partialTicks, gameTime);
                playHum(world, tile, beams);
            }
        }
    }

    private void renderLens(LensItem lens, double x, double y, double z, float partialTicks, boolean active) {
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_LIGHTING_BIT
                | GL11.GL_CURRENT_BIT
                | GL11.GL_TEXTURE_BIT);
        GL11.glPushMatrix();
        int boundTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDepthMask(false);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            int accent = lens.tier() == SccTier.SINGULARITY ? 0xFFA850
                : lens.tier()
                    .color() & 0xFFFFFF;
            // Soft glow sprite behind the lens.
            Minecraft.getMinecraft()
                .getTextureManager()
                .bindTexture(GLOW);
            double pulse = active ? 0.85D + 0.15D * Math.sin(partialTicks * 0.25D + y) : 0.3D;
            double radius = 0.55D * pulse;
            Tessellator tessellator = Tessellator.instance;
            tessellator.startDrawingQuads();
            tessellator.setColorRGBA_F(
                (accent >> 16 & 0xFF) / 255.0F,
                (accent >> 8 & 0xFF) / 255.0F,
                (accent & 0xFF) / 255.0F,
                0.45F);
            double[] right = cameraRight();
            double[] up = cameraUp();
            quadBillboard(tessellator, x, y, z, right, up, radius, 0.0F, 1.0F);
            tessellator.draw();

            // The lens item texture floats with the same slow rotation as the original model.
            IIcon icon = lens.getIconFromDamage(0);
            if (icon != null) {
                Minecraft.getMinecraft()
                    .getTextureManager()
                    .bindTexture(TextureMap.locationItemsTexture);
                GL11.glPushMatrix();
                GL11.glTranslated(x, y, z);
                GL11.glRotatef((float) (RenderManager.instance.playerViewY + 25.0F), 0.0F, 1.0F, 0.0F);
                GL11.glScalef(0.55F, 0.55F, 0.55F);
                tessellator.startDrawingQuads();
                tessellator.setColorRGBA_F(1.0F, 1.0F, 1.0F, 1.0F);
                double r = 0.5D;
                tessellator.addVertexWithUV(-r, -r, 0.0D, icon.getMinU(), icon.getMaxV());
                tessellator.addVertexWithUV(r, -r, 0.0D, icon.getMaxU(), icon.getMaxV());
                tessellator.addVertexWithUV(r, r, 0.0D, icon.getMaxU(), icon.getMinV());
                tessellator.addVertexWithUV(-r, r, 0.0D, icon.getMinU(), icon.getMinV());
                tessellator.draw();
                GL11.glPopMatrix();
            }
        } finally {
            GL11.glDepthMask(true);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, boundTexture);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private void renderBeams(SkyHarvesterCore core, LensItem lens, World world, double x, double y, double z,
        float partialTicks, double gameTime) {
        double turn = SkyObject.turn(world.getWorldTime(), partialTicks);
        float visibility = SkyObject
            .visibility(world.getCelestialAngle(partialTicks), world.getRainStrength(partialTicks));
        double[] origin = { x + 0.5D, y + SkyHarvesterCore.LENS_HEIGHT, z + 0.5D };
        float flow = BeamShape.flow(world.getTotalWorldTime(), partialTicks);
        boolean singularity = lens.tier() == SccTier.SINGULARITY;
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_LIGHTING_BIT
                | GL11.GL_CURRENT_BIT
                | GL11.GL_FOG_BIT
                | GL11.GL_TEXTURE_BIT);
        GL11.glPushMatrix();
        int boundTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        float lightX = OpenGlHelper.lastBrightnessX;
        float lightY = OpenGlHelper.lastBrightnessY;
        try {
            // Beams shine by themselves: no block light, no fog over the added light.
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_FOG);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glEnable(GL11.GL_BLEND);
            // Depth test must stay on so terrain and builds hide the beams exactly as in the original.
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);
            GL11.glShadeModel(GL11.GL_SMOOTH);
            Minecraft.getMinecraft()
                .getTextureManager()
                .bindTexture(BEAM);

            for (SkyObject object : SkyObject.values()) {
                if ((core.beams() & 1 << object.ordinal()) == 0) {
                    continue;
                }
                Vec3 sky = object.direction(turn);
                double[] direction = { sky.xCoord, sky.yCoord, sky.zCoord };
                double heightFactor = object.heightFactor(turn);
                float width = (float) (0.07D + 0.09D * heightFactor);
                float alpha = (float) Math.min(1.0D, 0.45D + 0.4D * heightFactor) * (0.55F + 0.45F * visibility);
                if (object == SkyObject.NEUTRON_STAR) {
                    alpha *= 0.6F + 0.4F * (float) Math.pow(Math.abs(Math.sin(gameTime * Math.PI / 20.0D)), 6.0D);
                }
                if (singularity) {
                    int dark = 0x140A1E;
                    GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                    near(origin, direction, width * 1.6F, width * 2.4F, dark, 0.95F, 0.85F, flow, flow + 6.0F);
                    far(origin, direction, gameTime, object, width * 2.4F, width * 6.0F, dark, 0.85F, flow);
                    GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
                    float fast = flow * 2.0F;
                    near(
                        origin,
                        direction,
                        width * 0.35F,
                        width * 0.5F,
                        object.color,
                        0.9F * alpha,
                        0.6F * alpha,
                        fast,
                        fast + 6.0F);
                    far(
                        origin,
                        direction,
                        gameTime,
                        object,
                        width * 0.5F,
                        width * 1.2F,
                        object.color,
                        0.6F * alpha,
                        fast);
                } else {
                    GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
                    int tinted = mix(object.color, 0xFFFFFF, 0.15F);
                    near(origin, direction, width, width * 1.5F, tinted, alpha, alpha * 0.85F, flow, flow + 6.0F);
                    far(origin, direction, gameTime, object, width * 1.5F, width * 5.0F, tinted, alpha * 0.85F, flow);
                    float slow = flow * 0.5F;
                    near(
                        origin,
                        direction,
                        width * 3.0F,
                        width * 4.0F,
                        object.color,
                        alpha * 0.25F,
                        alpha * 0.15F,
                        slow,
                        slow + 3.0F);
                }
            }
        } finally {
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lightX, lightY);
            GL11.glDepthMask(true);
            GL11.glShadeModel(GL11.GL_FLAT);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, boundTexture);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private static double[] along(double[] origin, double[] direction, double length) {
        return new double[] { origin[0] + direction[0] * length, origin[1] + direction[1] * length,
            origin[2] + direction[2] * length };
    }

    private static void near(double[] origin, double[] direction, float startWidth, float endWidth, int color,
        float startAlpha, float endAlpha, float startV, float endV) {
        ribbon(
            along(origin, direction, 0.22D),
            along(origin, direction, 24.0D),
            startWidth,
            endWidth,
            color,
            startAlpha,
            endAlpha,
            startV,
            endV);
    }

    private static void far(double[] origin, double[] direction, double gameTime, SkyObject object, float startWidth,
        float endWidth, int color, float startAlpha, float flow) {
        double[] from = along(origin, direction, 24.0D);
        float startV = flow + 6.0F;
        float endV = flow + 64.0F;
        if (object != SkyObject.SINGULARITY) {
            double[] to = along(origin, direction, LENGTH);
            ribbon(from, to, startWidth, endWidth, color, startAlpha, 0.0F, startV, endV);
            return;
        }
        // The Singularity beam bends sideways in 10 segments of a sine arch, as in 1.7.3.
        double[] side = BeamShape.side(
            direction,
            Math.abs(direction[1]) > 0.95D ? new double[] { -1.0D, 0.0D, 0.0D } : new double[] { 0.0D, -1.0D, 0.0D });
        double amplitude = 7.0D * (0.75D + 0.25D * Math.sin(gameTime * 0.05D));
        int segments = 10;
        double[] previous = from;
        for (int i = 1; i <= segments; i++) {
            float before = (float) (i - 1) / segments;
            float now = (float) i / segments;
            double bend = Math.sin(now * Math.PI) * amplitude;
            double[] point = along(along(origin, direction, 24.0D + now * (LENGTH - 24.0D)), side, bend);
            ribbon(
                previous,
                point,
                startWidth + (endWidth - startWidth) * before,
                startWidth + (endWidth - startWidth) * now,
                color,
                startAlpha * (1.0F - before),
                startAlpha * (1.0F - now),
                startV + (endV - startV) * before,
                startV + (endV - startV) * now);
            previous = point;
        }
    }

    private static void ribbon(double[] from, double[] to, float startWidth, float endWidth, int color,
        float startAlpha, float endAlpha, float startV, float endV) {
        double[][] corners = BeamShape.ribbon(from, to, startWidth, endWidth);
        if (corners == null) {
            return;
        }
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        vertex(tessellator, corners[0], color, startAlpha, 0.0F, startV);
        vertex(tessellator, corners[1], color, startAlpha, 1.0F, startV);
        vertex(tessellator, corners[2], color, endAlpha, 1.0F, endV);
        vertex(tessellator, corners[3], color, endAlpha, 0.0F, endV);
        tessellator.draw();
    }

    private static void vertex(Tessellator tessellator, double[] point, int color, float alpha, float u, float v) {
        tessellator.setColorRGBA_F(
            (color >> 16 & 0xFF) / 255.0F,
            (color >> 8 & 0xFF) / 255.0F,
            (color & 0xFF) / 255.0F,
            Math.max(0.0F, Math.min(1.0F, alpha)));
        tessellator.addVertexWithUV(point[0], point[1], point[2], u, v);
    }

    private static void quadBillboard(Tessellator tessellator, double x, double y, double z, double[] right,
        double[] up, double radius, float minV, float maxV) {
        tessellator.addVertexWithUV(
            x - right[0] * radius - up[0] * radius,
            y - right[1] * radius - up[1] * radius,
            z - right[2] * radius - up[2] * radius,
            0.0D,
            maxV);
        tessellator.addVertexWithUV(
            x + right[0] * radius - up[0] * radius,
            y + right[1] * radius - up[1] * radius,
            z + right[2] * radius - up[2] * radius,
            1.0D,
            maxV);
        tessellator.addVertexWithUV(
            x + right[0] * radius + up[0] * radius,
            y + right[1] * radius + up[1] * radius,
            z + right[2] * radius + up[2] * radius,
            1.0D,
            minV);
        tessellator.addVertexWithUV(
            x - right[0] * radius + up[0] * radius,
            y - right[1] * radius + up[1] * radius,
            z - right[2] * radius + up[2] * radius,
            0.0D,
            minV);
    }

    private static double[] cameraRight() {
        double yaw = Math.toRadians(RenderManager.instance.playerViewY + 90.0F);
        return new double[] { Math.cos(yaw), 0.0D, Math.sin(yaw) };
    }

    private static double[] cameraUp() {
        double yaw = Math.toRadians(RenderManager.instance.playerViewY);
        double pitch = Math.toRadians(RenderManager.instance.playerViewX);
        return new double[] { -Math.sin(yaw) * Math.sin(pitch), Math.cos(pitch), Math.cos(yaw) * Math.sin(pitch) };
    }

    private static int mix(int from, int to, float amount) {
        int result = 0;
        for (byte shift = 0; shift < 32; shift += 8) {
            int a = from >>> shift & 0xFF;
            int b = to >>> shift & 0xFF;
            result |= Math.round(a + (b - a) * amount) << shift;
        }
        return result;
    }

    private void playHum(World world, TileEntity tile, int beams) {
        long now = world.getTotalWorldTime();
        long key = ((long) tile.xCoord * 73856093L) ^ ((long) tile.yCoord * 19349663L)
            ^ ((long) tile.zCoord * 83492791L);
        Long last = LAST_HUM.get(Long.valueOf(key));
        if (last != null && now - last.longValue() < 18L) {
            return;
        }
        LAST_HUM.put(Long.valueOf(key), Long.valueOf(now));
        float volume = 0.12F + 0.06F * Integer.bitCount(beams);
        world.playSound(
            tile.xCoord + 0.5D,
            tile.yCoord + SkyHarvesterCore.LENS_HEIGHT,
            tile.zCoord + 0.5D,
            "scc_sky:harvester_beam",
            volume,
            1.0F,
            false);
    }
}
