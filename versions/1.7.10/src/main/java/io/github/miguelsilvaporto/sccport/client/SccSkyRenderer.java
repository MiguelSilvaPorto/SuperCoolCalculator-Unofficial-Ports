package io.github.miguelsilvaporto.sccport.client;

import java.nio.FloatBuffer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.WorldProvider;
import net.minecraftforge.client.IRenderHandler;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GLContext;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.sky.Conjunctions;
import io.github.miguelsilvaporto.sccport.sky.SkyDebugState;
import io.github.miguelsilvaporto.sccport.sky.SkyObject;
import io.github.miguelsilvaporto.sccport.sky.SkyRenderMath;
import io.github.miguelsilvaporto.sccport.sky.SkySettings;

/**
 * Client sky pass for the five objects of Super Cool Calculator 1.7.3. The IRenderHandler replaces the vanilla sky,
 * so it first delegates to the normal sky renderer and then draws the SCC objects on top.
 *
 * <p>
 * Ported from Super Cool Calculator 1.7.3 (MIT) by XxRonaldxX: StarSkyRenderer.java and StarFx.java. See
 * licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
@SideOnly(Side.CLIENT)
public final class SccSkyRenderer extends IRenderHandler {

    private static final String DOMAIN = "scc_unofficial";
    private static final SkyObject[] OBJECTS = SkyObject.values();

    private static final ResourceLocation GLOW = tex("sky_glow");
    private static final ResourceLocation NEBULA = tex("sky_nebula");
    private static final ResourceLocation REMNANT = tex("sky_remnant");
    private static final ResourceLocation CORONA = tex("sky_corona");
    private static final ResourceLocation FLARE = tex("sky_flare");
    private static final ResourceLocation SPIKE = tex("sky_spike");
    private static final ResourceLocation PULSAR = tex("sky_pulsar_beam");
    private static final ResourceLocation SKY_HOLE = tex("sky_black_hole_pixel");
    private static final ResourceLocation[] CORE_TEXTURES = { tex("sky_red_dwarf"), tex("sky_yellow_star"),
        tex("sky_blue_giant"), tex("sky_neutron_star") };

    private static final int WHITE = 16777215;
    private static final int COLOR_RED_GLOW = 16730664;
    private static final int COLOR_YELLOW_GLOW = 16765514;
    private static final int COLOR_YELLOW_SPIKE = 16773312;
    private static final int COLOR_BLUE_GLOW = 7316223;
    private static final int COLOR_BLUE_SPIKE = 14543103;
    private static final int COLOR_NEUTRON_GLOW = 13624575;
    private static final int COLOR_NEUTRON_BEAM = 15135999;
    private static final int COLOR_CONJUNCTION_CENTER = 16774088;

    private final IRenderHandler delegate;
    private boolean inVanillaCall;

    private final double[] objectDir = new double[3];
    private final double[] dirA = new double[3];
    private final double[] dirB = new double[3];
    private final double[] conjunctionCenter = new double[3];
    private final double[] look = new double[3];
    private final FloatBuffer projectionMatrix = BufferUtils.createFloatBuffer(16);
    private double lookX = 0.0;
    private double lookY = 0.0;
    private double lookZ = 1.0;
    private double halfDiagonal = Math.PI;

    private final GlState preVanillaState = new GlState();
    private final GlState drawState = new GlState();
    private final SkyLayer layer = new SkyLayer();

    public SccSkyRenderer(IRenderHandler delegate) {
        this.delegate = delegate;
    }

    IRenderHandler getDelegate() {
        return delegate;
    }

    private static ResourceLocation tex(String name) {
        return new ResourceLocation(DOMAIN, "textures/environment/" + name + ".png");
    }

    @Override
    public void render(float partialTicks, WorldClient world, Minecraft mc) {
        if (world == null || mc == null) {
            return;
        }
        if (inVanillaCall) {
            return;
        }
        try {
            renderInternal(partialTicks, world, mc);
        } catch (Throwable t) {
            try {
                SkyManager.onRenderFailure(world.provider, this, t);
            } catch (Throwable ignored) {
                // A sky failure must never crash the game.
            }
        }
    }

    private void renderInternal(float partialTicks, WorldClient world, Minecraft mc) {
        SkyManager.setPartialTicks(partialTicks);
        WorldProvider provider = world.provider;
        if (provider == null) {
            return;
        }

        // Draw the normal sky with our handler temporarily removed so renderSky cannot call us again.
        preVanillaState.capture();
        boolean vanillaOk = false;
        inVanillaCall = true;
        try {
            provider.setSkyRenderer(delegate);
            mc.renderGlobal.renderSky(partialTicks);
            vanillaOk = true;
        } finally {
            inVanillaCall = false;
            provider.setSkyRenderer(this);
            if (!vanillaOk) {
                try {
                    preVanillaState.restore();
                } catch (Throwable ignored) {
                    // Best effort on a failing vanilla sky pass; the original exception is reported above.
                }
            }
        }

        if (SkyManager.isFailed()) {
            provider.setSkyRenderer(delegate);
            return;
        }

        SkySettings settings = SccClientConfig.get();
        if (!settings.isEnabled() || !settings.isDimensionAllowed(provider.dimensionId)) {
            return;
        }

        drawState.capture();
        try {
            if (drawState.activeTexture != GL13.GL_TEXTURE0) {
                GL13.glActiveTexture(GL13.GL_TEXTURE0);
            }
            drawObjects(partialTicks, world, mc, settings);
        } finally {
            drawState.restore();
        }
    }

    private void drawObjects(float partialTicks, WorldClient world, Minecraft mc, SkySettings settings) {
        long dayTime = world.getWorldTime();
        double turn = SkyObject.turn(dayTime, partialTicks);
        float visibility = SkyObject
            .visibility(world.getCelestialAngle(partialTicks), world.getRainStrength(partialTicks))
            * settings.brightnessFactor();
        if (visibility <= 0.01F) {
            return;
        }
        float rain = world.getRainStrength(partialTicks);
        float night = Math.min(1.0F, world.getStarBrightness(partialTicks) * 2.0F) * (1.0F - rain);
        double time = SkyDebugState.animationTime(world.getTotalWorldTime(), partialTicks);

        updateLook(mc, partialTicks);
        projectionMatrix.clear();
        GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, projectionMatrix);
        halfDiagonal = SkyRenderMath.halfDiagonal(projectionMatrix.get(0), projectionMatrix.get(5));

        GL11.glDisable(GL11.GL_FOG);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDepthMask(false);

        // Vertices use the current camera-relative model-view matrix; no matrix is pushed, changed or popped.
        boolean fullMoon = SkyObject.moonPhase(dayTime) == 0;
        for (int i = 0; i < OBJECTS.length; i++) {
            SkyObject object = OBJECTS[i];
            object.direction(turn, objectDir);
            double dirY = Math.max(0.0, objectDir[1]);
            float air = SkyRenderMath.air(dirY);
            float twinkle = SkyRenderMath.twinkle(time, object.ordinal(), air);
            float alpha = SkyRenderMath.alpha(visibility, dirY);
            layer.set(objectDir, object, alpha, time, air, twinkle, night);

            switch (object) {
                case RED_DWARF:
                    drawRedDwarf(mc);
                    break;
                case YELLOW_STAR:
                    drawYellowStar(mc);
                    break;
                case BLUE_GIANT:
                    drawBlueGiant(mc);
                    break;
                case NEUTRON_STAR:
                    drawPulsar(mc, fullMoon);
                    break;
                case SINGULARITY:
                    drawSingularity(mc);
                    break;
                default:
                    break;
            }
        }

        drawConjunctions(mc, dayTime, turn, visibility, night, time);
    }

    private void updateLook(Minecraft mc, float partialTicks) {
        EntityLivingBase view = mc.renderViewEntity != null ? mc.renderViewEntity : mc.thePlayer;
        if (view != null) {
            float yaw = view.prevRotationYaw + (view.rotationYaw - view.prevRotationYaw) * partialTicks;
            float pitch = view.prevRotationPitch + (view.rotationPitch - view.prevRotationPitch) * partialTicks;
            SkyRenderMath.directionForLook(yaw, pitch, look);
        } else {
            look[0] = 0.0;
            look[1] = 0.0;
            look[2] = 1.0;
        }
        lookX = look[0];
        lookY = look[1];
        lookZ = look[2];
    }

    private void drawRedDwarf(Minecraft mc) {
        additive();
        layer.flat(mc, GLOW, layer.size * 2.2F, 0.0F, layer.a * 0.3F, COLOR_RED_GLOW);
        layer.core(mc, CORE_TEXTURES[SkyObject.RED_DWARF.ordinal()], layer.size * layer.twinkle, layer.a);
        double phase = SkyRenderMath.redDwarfFlarePhase(layer.time);
        if (phase < 0.1) {
            float pulse = SkyRenderMath.redDwarfFlarePulse(phase);
            double angle = SkyRenderMath.redDwarfFlareAngle(layer.time);
            float offset = layer.size * 0.62F;
            double offsetX = layer.rx * Math.cos(angle) * offset + layer.tx * Math.sin(angle) * offset;
            double offsetY = layer.ry * Math.cos(angle) * offset + layer.ty * Math.sin(angle) * offset;
            double offsetZ = layer.rz * Math.cos(angle) * offset + layer.tz * Math.sin(angle) * offset;
            layer.at(
                mc,
                FLARE,
                offsetX,
                offsetY,
                offsetZ,
                layer.size * 0.34F * (0.6F + 0.4F * pulse),
                (float) (angle - Math.PI / 2.0),
                layer.a * pulse,
                WHITE);
        }
    }

    private void drawYellowStar(Minecraft mc) {
        additive();
        layer.flat(mc, GLOW, layer.size * 2.6F, 0.0F, layer.a * 0.28F, COLOR_YELLOW_GLOW);
        layer.flat(mc, CORONA, layer.size * 1.55F, (float) (layer.time * 0.0012), layer.faint(0.55F), WHITE);
        spikes(mc, 2, 0.785F, layer.size * 2.6F, layer.faint(0.45F), COLOR_YELLOW_SPIKE);
        layer.core(mc, CORE_TEXTURES[SkyObject.YELLOW_STAR.ordinal()], layer.size * layer.twinkle, layer.a);
    }

    private void drawBlueGiant(Minecraft mc) {
        additive();
        float pulse = SkyRenderMath.blueGiantPulse(layer.time);
        layer.flat(mc, NEBULA, layer.size * 2.8F, (float) (layer.time * 3.0E-4), layer.faint(0.3F), WHITE);
        layer.flat(mc, GLOW, layer.size * 2.3F * pulse, 0.0F, layer.a * 0.32F, COLOR_BLUE_GLOW);
        spikes(mc, 3, 0.26F, layer.size * 3.0F, layer.faint(0.55F), COLOR_BLUE_SPIKE);
        layer.core(mc, CORE_TEXTURES[SkyObject.BLUE_GIANT.ordinal()], layer.size * pulse * layer.twinkle, layer.a);
    }

    private void drawPulsar(Minecraft mc, boolean fullMoon) {
        additive();
        layer.flat(mc, REMNANT, layer.size * 5.0F, (float) (-layer.time * 5.0E-4), layer.faint(0.3F), WHITE);
        float pulse = SkyRenderMath.pulsarPulse(layer.time, fullMoon);
        layer.flat(
            mc,
            GLOW,
            layer.size * (2.0F + 0.25F * pulse),
            0.0F,
            layer.a * (0.4F + 0.12F * pulse),
            COLOR_NEUTRON_GLOW);
        spikes(mc, 2, 0.3F, layer.size * 2.2F, layer.faint(0.26F + 0.08F * pulse), WHITE);
        layer.core(
            mc,
            CORE_TEXTURES[SkyObject.NEUTRON_STAR.ordinal()],
            layer.size * (1.0F + 0.05F * pulse),
            Math.min(1.0F, layer.a * (0.92F + 0.08F * pulse)));
        double beamAngle = layer.time / (fullMoon ? 600.0 : 900.0) * Math.PI * 2.0 + 0.6;
        for (int i = 0; i < 2; i++) {
            beam(
                mc,
                PULSAR,
                beamAngle + i * Math.PI,
                18.0F,
                2.0F,
                layer.faint(0.45F + 0.12F * pulse),
                COLOR_NEUTRON_BEAM);
        }
    }

    private void drawSingularity(Minecraft mc) {
        float width = 15.0F;
        if (SkyRenderMath.inView(layer.dx, layer.dy, layer.dz, lookX, lookY, lookZ, halfDiagonal, width)) {
            normal();
            int frame = SkyRenderMath.singularityFrame(layer.time);
            layer.frame(mc, SKY_HOLE, width, 9.375F, 0.0F, frame, SkyRenderMath.SINGULARITY_FRAMES, layer.a);
        }
    }

    private void spikes(Minecraft mc, int count, float startAngle, float halfLength, float alpha, int color) {
        float length = halfLength * (0.85F + 0.3F * (layer.twinkle - 1.0F) * 3.0F);
        for (int i = 0; i < count; i++) {
            float angle = startAngle + (float) (Math.PI * i / count);
            layer.stretched(mc, SPIKE, length, layer.size * 0.09F, angle, alpha, color);
        }
    }

    private void beam(Minecraft mc, ResourceLocation texture, double angle, float length, float width, float alpha,
        int color) {
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        double dirX = layer.rx * cos + layer.tx * sin;
        double dirY = layer.ry * cos + layer.ty * sin;
        double dirZ = layer.rz * cos + layer.tz * sin;
        double sideX = layer.tx * cos - layer.rx * sin;
        double sideY = layer.ty * cos - layer.ry * sin;
        double sideZ = layer.tz * cos - layer.rz * sin;
        double endX = layer.cx + dirX * length;
        double endY = layer.cy + dirY * length;
        double endZ = layer.cz + dirZ * length;
        float startWidth = width * 0.15F;
        int argb = SkyRenderMath.argb(layer.tint(color), Math.min(1.0F, Math.max(0.0F, alpha)));

        bindTexture(mc, texture);
        setColor(argb);
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glTexCoord2f(0.0F, 1.0F);
        GL11.glVertex3d(layer.cx - sideX * startWidth, layer.cy - sideY * startWidth, layer.cz - sideZ * startWidth);
        GL11.glTexCoord2f(1.0F, 1.0F);
        GL11.glVertex3d(layer.cx + sideX * startWidth, layer.cy + sideY * startWidth, layer.cz + sideZ * startWidth);
        GL11.glTexCoord2f(1.0F, 0.0F);
        GL11.glVertex3d(endX + sideX * width, endY + sideY * width, endZ + sideZ * width);
        GL11.glTexCoord2f(0.0F, 0.0F);
        GL11.glVertex3d(endX - sideX * width, endY - sideY * width, endZ - sideZ * width);
        GL11.glEnd();
    }

    private void drawConjunctions(Minecraft mc, long dayTime, double turn, float visibility, float night, double time) {
        for (int i = 0; i < Conjunctions.pairCount(); i++) {
            SkyObject a = Conjunctions.pairA(i);
            SkyObject b = Conjunctions.pairB(i);
            long peak = Conjunctions.nextPeak(a, b, dayTime);
            if (!Conjunctions.isActive(peak, dayTime)) {
                continue;
            }

            a.direction(turn, dirA);
            b.direction(turn, dirB);
            SkyRenderMath.normalize(dirA[0] + dirB[0], dirA[1] + dirB[1], dirA[2] + dirB[2], conjunctionCenter);
            double separation = SkyRenderMath.separation(dirA[0], dirA[1], dirA[2], dirB[0], dirB[1], dirB[2]);
            float env = SkyRenderMath.conjunctionEnvelope(dayTime, peak);
            float pulse = SkyRenderMath.conjunctionPulse(time);
            layer.set(conjunctionCenter, a, visibility, time, 0.0F, 1.0F, night);
            additive();

            float radius = SkyRenderMath.conjunctionRadius(separation, a, b);
            double diffX = dirB[0] - dirA[0];
            double diffY = dirB[1] - dirA[1];
            double diffZ = dirB[2] - dirA[2];
            float angle = (float) Math.atan2(
                diffX * layer.tx + diffY * layer.ty + diffZ * layer.tz,
                diffX * layer.rx + diffY * layer.ry + diffZ * layer.rz);
            int mixed = SkyRenderMath.mix(a.color, b.color, 0.5F);
            layer.flat(mc, GLOW, radius * 2.0F * pulse, 0.0F, Math.min(1.0F, layer.faint(0.75F) * env), mixed);
            layer.stretched(
                mc,
                GLOW,
                radius * 1.45F,
                radius * 0.55F,
                angle,
                Math.min(1.0F, layer.faint(1.0F) * env * pulse),
                COLOR_CONJUNCTION_CENTER);
            layer.stretched(
                mc,
                GLOW,
                radius * 1.1F,
                radius * 0.22F,
                angle,
                Math.min(1.0F, layer.faint(0.9F) * env),
                WHITE);
        }
    }

    private static void additive() {
        OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_SRC_ALPHA, GL11.GL_ONE);
    }

    private static void normal() {
        OpenGlHelper.glBlendFunc(
            GL11.GL_SRC_ALPHA,
            GL11.GL_ONE_MINUS_SRC_ALPHA,
            GL11.GL_SRC_ALPHA,
            GL11.GL_ONE_MINUS_SRC_ALPHA);
    }

    private static void bindTexture(Minecraft mc, ResourceLocation texture) {
        mc.getTextureManager()
            .bindTexture(texture);
        if (texture == GLOW || texture == NEBULA || texture == REMNANT) {
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        } else if (texture == SKY_HOLE) {
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_CLAMP);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_CLAMP);
        }
    }

    private static void setColor(int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        GL11.glColor4ub((byte) r, (byte) g, (byte) b, (byte) a);
    }

    /** Mutable per-layer state reused every frame: no per-quad or per-object allocation. */
    private final class SkyLayer {

        double dx;
        double dy;
        double dz;
        double cx;
        double cy;
        double cz;
        double rx;
        double ry;
        double rz;
        double tx;
        double ty;
        double tz;
        float a;
        double time;
        float air;
        float twinkle;
        float night;
        float size;
        int ordinal;
        final double[] right = new double[3];
        final double[] top = new double[3];

        void set(double[] dir, SkyObject object, float alpha, double time, float air, float twinkle, float night) {
            this.dx = dir[0];
            this.dy = dir[1];
            this.dz = dir[2];
            this.cx = dir[0] * SkyRenderMath.DISTANCE;
            this.cy = dir[1] * SkyRenderMath.DISTANCE;
            this.cz = dir[2] * SkyRenderMath.DISTANCE;
            SkyRenderMath.basis(dir[0], dir[1], dir[2], right, top);
            this.rx = right[0];
            this.ry = right[1];
            this.rz = right[2];
            this.tx = top[0];
            this.ty = top[1];
            this.tz = top[2];
            this.a = alpha;
            this.time = time;
            this.air = air;
            this.twinkle = twinkle;
            this.night = night;
            this.size = object.size;
            this.ordinal = object.ordinal();
        }

        float faint(float factor) {
            return SkyRenderMath.faint(a, factor, night);
        }

        int tint(int color) {
            return SkyRenderMath.tint(color, air);
        }

        void core(Minecraft mc, ResourceLocation texture, float halfSize, float alpha) {
            int frame = SkyRenderMath.coreFrame(time, ordinal);
            quad(
                mc,
                texture,
                cx,
                cy,
                cz,
                halfSize,
                halfSize,
                0.0F,
                SkyRenderMath.CORE_U0,
                SkyRenderMath.CORE_U1,
                SkyRenderMath.coreV0(frame),
                SkyRenderMath.coreV1(frame),
                alpha,
                WHITE);
        }

        void flat(Minecraft mc, ResourceLocation texture, float halfSize, float rotation, float alpha, int color) {
            quad(
                mc,
                texture,
                cx,
                cy,
                cz,
                halfSize,
                halfSize,
                rotation,
                SkyRenderMath.FLAT_U0,
                SkyRenderMath.FLAT_U1,
                SkyRenderMath.FLAT_V0,
                SkyRenderMath.FLAT_V1,
                alpha,
                color);
        }

        void stretched(Minecraft mc, ResourceLocation texture, float halfWidth, float halfHeight, float rotation,
            float alpha, int color) {
            quad(
                mc,
                texture,
                cx,
                cy,
                cz,
                halfWidth,
                halfHeight,
                rotation,
                SkyRenderMath.FLAT_U0,
                SkyRenderMath.FLAT_U1,
                SkyRenderMath.FLAT_V0,
                SkyRenderMath.FLAT_V1,
                alpha,
                color);
        }

        void frame(Minecraft mc, ResourceLocation texture, float halfWidth, float halfHeight, float rotation,
            int frameIndex, int frameCount, float alpha) {
            quad(
                mc,
                texture,
                cx,
                cy,
                cz,
                halfWidth,
                halfHeight,
                rotation,
                SkyRenderMath.SINGULARITY_U0,
                SkyRenderMath.SINGULARITY_U1,
                frameIndex / (float) frameCount,
                (frameIndex + 1) / (float) frameCount,
                alpha,
                WHITE);
        }

        void at(Minecraft mc, ResourceLocation texture, double offsetX, double offsetY, double offsetZ, float halfSize,
            float rotation, float alpha, int color) {
            quad(
                mc,
                texture,
                cx + offsetX,
                cy + offsetY,
                cz + offsetZ,
                halfSize,
                halfSize,
                rotation,
                SkyRenderMath.FLAT_U0,
                SkyRenderMath.FLAT_U1,
                SkyRenderMath.FLAT_V0,
                SkyRenderMath.FLAT_V1,
                alpha,
                color);
        }

        void quad(Minecraft mc, ResourceLocation texture, double centerX, double centerY, double centerZ,
            float halfWidth, float halfHeight, float rotation, float u0, float u1, float v0, float v1, float alpha,
            int color) {
            double cos = Math.cos(rotation);
            double sin = Math.sin(rotation);
            double xAxisX = (rx * cos + tx * sin) * halfWidth;
            double xAxisY = (ry * cos + ty * sin) * halfWidth;
            double xAxisZ = (rz * cos + tz * sin) * halfWidth;
            double yAxisX = (tx * cos - rx * sin) * halfHeight;
            double yAxisY = (ty * cos - ry * sin) * halfHeight;
            double yAxisZ = (tz * cos - rz * sin) * halfHeight;
            int argb = SkyRenderMath.argb(tint(color), Math.min(1.0F, Math.max(0.0F, alpha)));

            bindTexture(mc, texture);
            setColor(argb);
            GL11.glBegin(GL11.GL_QUADS);
            GL11.glTexCoord2f(u0, v1);
            GL11.glVertex3d(centerX - xAxisX - yAxisX, centerY - xAxisY - yAxisY, centerZ - xAxisZ - yAxisZ);
            GL11.glTexCoord2f(u1, v1);
            GL11.glVertex3d(centerX + xAxisX - yAxisX, centerY + xAxisY - yAxisY, centerZ + xAxisZ - yAxisZ);
            GL11.glTexCoord2f(u1, v0);
            GL11.glVertex3d(centerX + xAxisX + yAxisX, centerY + xAxisY + yAxisY, centerZ + xAxisZ + yAxisZ);
            GL11.glTexCoord2f(u0, v0);
            GL11.glVertex3d(centerX - xAxisX + yAxisX, centerY - xAxisY + yAxisY, centerZ - xAxisZ + yAxisZ);
            GL11.glEnd();
        }
    }

    /** Explicit snapshot of the GL state this pass changes, restored in finally even after an exception. */
    private static final class GlState {

        private final FloatBuffer colorBuffer = BufferUtils.createFloatBuffer(16); // LWJGL refuses less than 16
        boolean blend;
        boolean cull;
        boolean fog;
        boolean alphaTest;
        boolean texture2d;
        boolean lighting;
        boolean depthTest;
        boolean depthMask;
        int blendSrc;
        int blendDst;
        int blendSrcAlpha;
        int blendDstAlpha;
        float colorR;
        float colorG;
        float colorB;
        float colorA;
        float textureS;
        float textureT;
        float textureR;
        float textureQ;
        int activeTexture;
        int textureBinding;

        void capture() {
            blend = GL11.glIsEnabled(GL11.GL_BLEND);
            cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
            fog = GL11.glIsEnabled(GL11.GL_FOG);
            alphaTest = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
            texture2d = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
            lighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
            depthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
            depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);

            activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
            if (activeTexture != GL13.GL_TEXTURE0) {
                GL13.glActiveTexture(GL13.GL_TEXTURE0);
            }
            textureBinding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            colorBuffer.clear();
            GL11.glGetFloat(GL11.GL_CURRENT_TEXTURE_COORDS, colorBuffer);
            textureS = colorBuffer.get(0);
            textureT = colorBuffer.get(1);
            textureR = colorBuffer.get(2);
            textureQ = colorBuffer.get(3);
            if (activeTexture != GL13.GL_TEXTURE0) {
                GL13.glActiveTexture(activeTexture);
            }

            colorBuffer.clear();
            GL11.glGetFloat(GL11.GL_CURRENT_COLOR, colorBuffer);
            colorR = colorBuffer.get(0);
            colorG = colorBuffer.get(1);
            colorB = colorBuffer.get(2);
            colorA = colorBuffer.get(3);

            if (GLContext.getCapabilities().OpenGL14) {
                blendSrc = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
                blendDst = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
                blendSrcAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
                blendDstAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
            } else {
                blendSrc = GL11.glGetInteger(GL11.GL_BLEND_SRC);
                blendDst = GL11.glGetInteger(GL11.GL_BLEND_DST);
                blendSrcAlpha = blendSrc;
                blendDstAlpha = blendDst;
            }
        }

        void restore() {
            if (activeTexture != GL13.GL_TEXTURE0) {
                GL13.glActiveTexture(GL13.GL_TEXTURE0);
            }
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, textureBinding);
            GL11.glTexCoord4f(textureS, textureT, textureR, textureQ);
            if (activeTexture != GL13.GL_TEXTURE0) {
                GL13.glActiveTexture(activeTexture);
            }
            GL11.glColor4f(colorR, colorG, colorB, colorA);
            OpenGlHelper.glBlendFunc(blendSrc, blendDst, blendSrcAlpha, blendDstAlpha);
            GL11.glDepthMask(depthMask);
            setEnabled(GL11.GL_BLEND, blend);
            setEnabled(GL11.GL_CULL_FACE, cull);
            setEnabled(GL11.GL_FOG, fog);
            setEnabled(GL11.GL_ALPHA_TEST, alphaTest);
            setEnabled(GL11.GL_TEXTURE_2D, texture2d);
            setEnabled(GL11.GL_LIGHTING, lighting);
            setEnabled(GL11.GL_DEPTH_TEST, depthTest);
        }

        private static void setEnabled(int cap, boolean enabled) {
            if (enabled) {
                GL11.glEnable(cap);
            } else {
                GL11.glDisable(cap);
            }
        }
    }
}
