/*
 * Part of Super Cool Calculator (Unofficial Port).
 * The five sky objects and conjunctions adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * files de/scc/calculator/client/star/StarSkyRenderer.java and de/scc/calculator/star/SkyObject.java.
 * The vanilla sky redraw is taken from Minecraft 1.7.10 RenderGlobal.renderSky.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sky.client;

import java.util.Random;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;
import net.minecraftforge.client.IRenderHandler;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.sky.Conjunctions;
import io.github.miguelsilvaporto.sccport.sky.SkyObject;
import io.github.miguelsilvaporto.sccport.sky.SkyWorld;

/**
 * Overworld sky renderer. Forge 1.7.10 replaces the whole sky when a provider has an
 * IRenderHandler, so this first redraws the vanilla overworld sky with cached display lists
 * (dome, sunrise colours, sun, moon, 1,500 stars, horizon/void) and then layers the five sky
 * objects and conjunction links on top. All GL state is restored.
 */
@SideOnly(Side.CLIENT)
public final class StarSkyRenderer extends IRenderHandler {

    private static final double DISTANCE = 100.0D;
    private static final int SKY_HOLE_FRAMES = 8;
    private static final ResourceLocation SKY_HOLE = tex("sky_black_hole_pixel");
    private static final ResourceLocation PULSAR = tex("sky_pulsar_beam");
    private static final ResourceLocation SPIKE = tex("sky_spike");
    private static final ResourceLocation CORONA = tex("sky_corona");
    private static final ResourceLocation NEBULA = tex("sky_nebula");
    private static final ResourceLocation REMNANT = tex("sky_remnant");
    private static final ResourceLocation FLARE = tex("sky_flare");
    private static final ResourceLocation GLOW = tex("sky_glow");
    private static final ResourceLocation SUN = new ResourceLocation("textures/environment/sun.png");
    private static final ResourceLocation MOON = new ResourceLocation("textures/environment/moon_phases.png");
    private static final ResourceLocation[] CORES = new ResourceLocation[SkyObject.values().length];

    private static int skyList;
    private static int skyList2;
    private static int starList;
    private static boolean listsBuilt;
    private static boolean failed;
    private static Vec3 look = Vec3.createVectorHelper(0.0D, 0.0D, 1.0D);
    private static double halfDiag = Math.PI;

    static {
        for (SkyObject object : SkyObject.values()) {
            CORES[object.ordinal()] = tex("sky_" + object.id());
        }
    }

    private static ResourceLocation tex(String name) {
        return new ResourceLocation("scc_unofficial", "textures/environment/" + name + ".png");
    }

    @Override
    public void render(float partialTicks, WorldClient world, Minecraft mc) {
        if (failed || world == null || mc == null) {
            return;
        }
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_TEXTURE_BIT
                | GL11.GL_LIGHTING_BIT
                | GL11.GL_CURRENT_BIT
                | GL11.GL_FOG_BIT
                | GL11.GL_ALPHA_TEST);
        GL11.glPushMatrix();
        int boundTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            ensureLists(mc);
            drawVanillaSky(partialTicks, world, mc);
            drawObjects(partialTicks, world, mc);
        } catch (Throwable error) {
            failed = true;
            SccPort.LOG.warn("Sky renderer switched off after an error: {}", error.toString());
        } finally {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, boundTexture);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
            GL11.glDepthMask(true);
            GL11.glEnable(GL11.GL_CULL_FACE);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    // ------------------------------------------------------------------ vanilla sky redraw

    private static void ensureLists(Minecraft mc) {
        if (listsBuilt) {
            return;
        }
        listsBuilt = true;
        starList = GLAllocation.generateDisplayLists(3);
        skyList = starList + 1;
        skyList2 = starList + 2;
        GL11.glPushMatrix();
        GL11.glNewList(starList, GL11.GL_COMPILE);
        renderStars();
        GL11.glEndList();
        GL11.glPopMatrix();

        Tessellator tessellator = Tessellator.instance;
        byte step = 64;
        int count = 256 / step + 2;
        float height = 16.0F;
        GL11.glNewList(skyList, GL11.GL_COMPILE);
        for (int x = -step * count; x <= step * count; x += step) {
            for (int z = -step * count; z <= step * count; z += step) {
                tessellator.startDrawingQuads();
                tessellator.addVertex(x, height, z);
                tessellator.addVertex(x + step, height, z);
                tessellator.addVertex(x + step, height, z + step);
                tessellator.addVertex(x, height, z + step);
                tessellator.draw();
            }
        }
        GL11.glEndList();

        height = -16.0F;
        GL11.glNewList(skyList2, GL11.GL_COMPILE);
        tessellator.startDrawingQuads();
        for (int x = -step * count; x <= step * count; x += step) {
            for (int z = -step * count; z <= step * count; z += step) {
                tessellator.addVertex(x + step, height, z);
                tessellator.addVertex(x, height, z);
                tessellator.addVertex(x, height, z + step);
                tessellator.addVertex(x + step, height, z + step);
            }
        }
        tessellator.draw();
        GL11.glEndList();
    }

    private static void renderStars() {
        Random random = new Random(10842L);
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        for (int i = 0; i < 1500; i++) {
            double x = random.nextFloat() * 2.0F - 1.0F;
            double y = random.nextFloat() * 2.0F - 1.0F;
            double z = random.nextFloat() * 2.0F - 1.0F;
            double size = 0.15F + random.nextFloat() * 0.1F;
            double length = x * x + y * y + z * z;
            if (length < 1.0D && length > 0.01D) {
                length = 1.0D / Math.sqrt(length);
                x *= length;
                y *= length;
                z *= length;
                double px = x * 100.0D;
                double py = y * 100.0D;
                double pz = z * 100.0D;
                double angle = Math.atan2(x, z);
                double sin = Math.sin(angle);
                double cos = Math.cos(angle);
                double tilt = Math.atan2(Math.sqrt(x * x + z * z), y);
                double sinTilt = Math.sin(tilt);
                double cosTilt = Math.cos(tilt);
                double spin = random.nextDouble() * Math.PI * 2.0D;
                double sinSpin = Math.sin(spin);
                double cosSpin = Math.cos(spin);
                for (int corner = 0; corner < 4; corner++) {
                    double a = 0.0D;
                    double b = ((corner & 2) - 1) * size;
                    double c = ((corner + 1 & 2) - 1) * size;
                    double d = b * cosSpin - c * sinSpin;
                    double e = c * cosSpin + b * sinSpin;
                    double f = d * sinTilt + a * cosTilt;
                    double g = a * sinTilt - d * cosTilt;
                    double h = g * sin - e * cos;
                    double k = e * sin + g * cos;
                    tessellator.addVertex(px + h, py + f, pz + k);
                }
            }
        }
        tessellator.draw();
    }

    private static void drawVanillaSky(float partialTicks, WorldClient world, Minecraft mc) {
        EntityLivingBase view = mc.renderViewEntity != null ? mc.renderViewEntity : mc.thePlayer;
        if (view == null) {
            return;
        }
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        Vec3 sky = world.getSkyColor(view, partialTicks);
        float red = (float) sky.xCoord;
        float green = (float) sky.yCoord;
        float blue = (float) sky.zCoord;
        if (mc.gameSettings.anaglyph) {
            float average = (red * 30.0F + green * 59.0F + blue * 11.0F) / 100.0F;
            float greenMix = (red * 30.0F + green * 70.0F) / 100.0F;
            float blueMix = (red * 30.0F + blue * 70.0F) / 100.0F;
            red = average;
            green = greenMix;
            blue = blueMix;
        }
        GL11.glColor3f(red, green, blue);
        Tessellator tessellator = Tessellator.instance;
        GL11.glDepthMask(false);
        GL11.glEnable(GL11.GL_FOG);
        GL11.glColor3f(red, green, blue);
        GL11.glCallList(skyList);
        GL11.glDisable(GL11.GL_FOG);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        RenderHelper.disableStandardItemLighting();
        float celestial = world.getCelestialAngle(partialTicks);
        float[] sunrise = world.provider.calcSunriseSunsetColors(celestial, partialTicks);
        if (sunrise != null) {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glShadeModel(GL11.GL_SMOOTH);
            GL11.glPushMatrix();
            GL11.glRotatef(90.0F, 1.0F, 0.0F, 0.0F);
            GL11.glRotatef(
                MathHelper.sin(world.getCelestialAngleRadians(partialTicks)) < 0.0F ? 180.0F : 0.0F,
                0.0F,
                0.0F,
                1.0F);
            GL11.glRotatef(90.0F, 0.0F, 0.0F, 1.0F);
            float r = sunrise[0];
            float g = sunrise[1];
            float b = sunrise[2];
            tessellator.startDrawing(6);
            tessellator.setColorRGBA_F(r, g, b, sunrise[3]);
            tessellator.addVertex(0.0D, 100.0D, 0.0D);
            int segments = 16;
            tessellator.setColorRGBA_F(sunrise[0], sunrise[1], sunrise[2], 0.0F);
            for (int i = 0; i <= segments; i++) {
                float angle = (float) i * (float) Math.PI * 2.0F / segments;
                float sin = MathHelper.sin(angle);
                float cos = MathHelper.cos(angle);
                tessellator.addVertex(sin * 120.0F, cos * 120.0F, -cos * 40.0F * sunrise[3]);
            }
            tessellator.draw();
            GL11.glPopMatrix();
            GL11.glShadeModel(GL11.GL_FLAT);
        }
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        GL11.glPushMatrix();
        float rain = 1.0F - world.getRainStrength(partialTicks);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, rain);
        GL11.glRotatef(-90.0F, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(celestial * 360.0F, 1.0F, 0.0F, 0.0F);
        float size = 30.0F;
        mc.getTextureManager()
            .bindTexture(SUN);
        tessellator.startDrawingQuads();
        tessellator.addVertexWithUV(-size, 100.0D, -size, 0.0D, 0.0D);
        tessellator.addVertexWithUV(size, 100.0D, -size, 1.0D, 0.0D);
        tessellator.addVertexWithUV(size, 100.0D, size, 1.0D, 1.0D);
        tessellator.addVertexWithUV(-size, 100.0D, size, 0.0D, 1.0D);
        tessellator.draw();
        size = 20.0F;
        mc.getTextureManager()
            .bindTexture(MOON);
        int phase = world.getMoonPhase();
        int mx = phase % 4;
        int my = phase / 4 % 2;
        float u0 = mx / 4.0F;
        float v0 = my / 2.0F;
        float u1 = (mx + 1) / 4.0F;
        float v1 = (my + 1) / 2.0F;
        tessellator.startDrawingQuads();
        tessellator.addVertexWithUV(-size, -100.0D, size, u1, v1);
        tessellator.addVertexWithUV(size, -100.0D, size, u0, v1);
        tessellator.addVertexWithUV(size, -100.0D, -size, u0, v0);
        tessellator.addVertexWithUV(-size, -100.0D, -size, u1, v0);
        tessellator.draw();
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        float starBrightness = world.getStarBrightness(partialTicks) * rain;
        if (starBrightness > 0.0F) {
            GL11.glColor4f(starBrightness, starBrightness, starBrightness, starBrightness);
            GL11.glCallList(starList);
        }
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glEnable(GL11.GL_FOG);
        GL11.glPopMatrix();
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glColor3f(0.0F, 0.0F, 0.0F);
        double playerY = view.prevPosY + (view.posY - view.prevPosY) * partialTicks;
        double horizon = playerY - world.getHorizon();
        if (horizon < 0.0D) {
            GL11.glPushMatrix();
            GL11.glTranslatef(0.0F, 12.0F, 0.0F);
            GL11.glCallList(skyList2);
            GL11.glPopMatrix();
            float f8 = 1.0F;
            float f9 = -((float) (horizon + 65.0D));
            float f10 = -f8;
            tessellator.startDrawingQuads();
            tessellator.setColorRGBA_I(0, 255);
            tessellator.addVertex(-f8, f9, f8);
            tessellator.addVertex(f8, f9, f8);
            tessellator.addVertex(f8, f10, f8);
            tessellator.addVertex(-f8, f10, f8);
            tessellator.addVertex(-f8, f10, -f8);
            tessellator.addVertex(f8, f10, -f8);
            tessellator.addVertex(f8, f9, -f8);
            tessellator.addVertex(-f8, f9, -f8);
            tessellator.addVertex(f8, f10, -f8);
            tessellator.addVertex(f8, f10, f8);
            tessellator.addVertex(f8, f9, f8);
            tessellator.addVertex(f8, f9, -f8);
            tessellator.addVertex(-f8, f9, -f8);
            tessellator.addVertex(-f8, f9, f8);
            tessellator.addVertex(-f8, f10, f8);
            tessellator.addVertex(-f8, f10, -f8);
            tessellator.addVertex(-f8, f10, -f8);
            tessellator.addVertex(-f8, f10, f8);
            tessellator.addVertex(f8, f10, f8);
            tessellator.addVertex(f8, f10, -f8);
            tessellator.draw();
        }
        if (world.provider.isSkyColored()) {
            GL11.glColor3f(red * 0.2F + 0.04F, green * 0.2F + 0.04F, blue * 0.6F + 0.1F);
        } else {
            GL11.glColor3f(red, green, blue);
        }
        GL11.glPushMatrix();
        GL11.glTranslatef(0.0F, -((float) (horizon - 16.0D)), 0.0F);
        GL11.glCallList(skyList2);
        GL11.glPopMatrix();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDepthMask(true);
    }

    // ------------------------------------------------------------------ the five objects

    private static void drawObjects(float partialTicks, WorldClient world, Minecraft mc) {
        if (!SkyWorld.isSkyWorld(world)) {
            return;
        }
        EntityLivingBase view = mc.renderViewEntity != null ? mc.renderViewEntity : mc.thePlayer;
        if (view == null) {
            return;
        }
        float timeOfDay = world.getCelestialAngle(partialTicks);
        float rain = world.getRainStrength(partialTicks);
        float visibility = SkyObject.visibility(timeOfDay, rain);
        if (visibility <= 0.01F) {
            return;
        }
        // The original skips the objects when the camera is under a fluid (FogType.NONE check).
        if (view.isInWater() || view.handleLavaMovement()) {
            return;
        }
        float night = Math.min(1.0F, world.getStarBrightness(partialTicks) * 2.0F) * (1.0F - rain);
        double time = (world.getTotalWorldTime() % 240000L) + partialTicks;
        double turn = SkyObject.turn(world.getWorldTime(), partialTicks);
        look = view.getLook(partialTicks);
        halfDiag = Math.atan(
            Math.sqrt(2.0D)
                * Math.tan(Math.toRadians(Math.max(30.0F, Math.min(110.0F, mc.gameSettings.fovSetting))) / 2.0D));
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glDepthMask(false);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glShadeModel(GL11.GL_FLAT);
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_MODE, GL11.GL_MODULATE);

        for (SkyObject object : SkyObject.values()) {
            Vec3 direction = object.direction(turn);
            double dirY = Math.max(0.0D, direction.yCoord);
            float alpha = visibility * (float) Math.min(1.0D, 0.55D + dirY * 1.6D);
            float air = (float) Math.pow(1.0D - Math.min(1.0D, dirY * 2.2D), 2.0D);
            float twinkle = 1.0F + (0.04F + 0.16F * air) * (float) (Math.sin(time * 0.31D + object.ordinal() * 4.1D)
                * Math.sin(time * 0.173D + object.ordinal()));
            SkyLayer layer = new SkyLayer(mc, direction, object, alpha, time, air, twinkle, night);
            if (HarvesterGlow.lit(object, world.getTotalWorldTime())) {
                additive();
                float pulse = 0.7F + 0.3F * (float) Math.sin(time * 0.15D + object.ordinal());
                if (object == SkyObject.SINGULARITY) {
                    layer.flat(GLOW, object.size * 2.3F * (0.9F + 0.1F * pulse), 0.0F, alpha * 0.3F * pulse, 0xFFAE58);
                } else {
                    layer.flat(GLOW, object.size * 2.8F * pulse, 0.0F, alpha * 0.45F, object.color);
                }
            }
            switch (object) {
                case RED_DWARF:
                    drawRedDwarf(layer);
                    break;
                case YELLOW_STAR:
                    drawYellowStar(layer);
                    break;
                case BLUE_GIANT:
                    drawBlueGiant(layer);
                    break;
                case NEUTRON_STAR:
                    drawPulsar(layer, world.getMoonPhase() == 0);
                    break;
                case SINGULARITY:
                    drawSingularity(layer);
                    break;
                default:
                    break;
            }
        }
        drawConjunctions(mc, turn, world.getWorldTime(), visibility, night, time);
    }

    private static void drawConjunctions(Minecraft mc, double turn, long dayTime, float visibility, float night,
        double time) {
        for (Conjunctions.Event event : Conjunctions.active(dayTime)) {
            Vec3 a = event.a()
                .direction(turn);
            Vec3 b = event.b()
                .direction(turn);
            Vec3 center = a.addVector(b.xCoord, b.yCoord, b.zCoord)
                .normalize();
            double dot = Math.max(-1.0D, Math.min(1.0D, a.dotProduct(b)));
            double separation = Math.acos(dot);
            double envelope = 1.0D - Math.abs(dayTime - event.peak()) / 6000.0D;
            envelope = Math.max(0.0D, Math.min(1.0D, envelope));
            float env = (float) (0.35D + 0.65D * envelope * envelope * (3.0D - 2.0D * envelope));
            float pulse = 0.85F + 0.15F * (float) Math.sin(time * 0.08D);
            SkyLayer layer = new SkyLayer(mc, center, event.a(), visibility, time, 0.0F, 1.0F, night);
            additive();
            float radius = (float) (Math.tan(separation / 2.0D) * 100.0D) + (event.a().size + event.b().size) * 0.5F;
            Vec3 between = b.addVector(-a.xCoord, -a.yCoord, -a.zCoord);
            float angle = (float) Math.atan2(between.dotProduct(layer.top), between.dotProduct(layer.right));
            int mixed = StarFxMix.mix(event.a().color, event.b().color, 0.5F);
            layer.flat(GLOW, radius * 2.0F * pulse, 0.0F, Math.min(1.0F, layer.faint(0.75F) * env), mixed);
            layer.stretched(
                GLOW,
                radius * 1.45F,
                radius * 0.55F,
                angle,
                Math.min(1.0F, layer.faint(1.0F) * env * pulse),
                0xFFF3C8);
            layer.stretched(
                GLOW,
                radius * 1.1F,
                radius * 0.22F,
                angle,
                Math.min(1.0F, layer.faint(0.9F) * env),
                0xFFFFFF);
        }
    }

    private static void drawRedDwarf(SkyLayer layer) {
        additive();
        layer.flat(GLOW, layer.size() * 2.2F, 0.0F, layer.alpha * 0.3F, 0xFF4A28);
        layer.core(layer.size() * layer.twinkle, layer.alpha);
        double cycle = 600.0D;
        double progress = layer.time % cycle / cycle;
        if (progress < 0.1D) {
            float pulse = (float) Math.sin(progress / 0.1D * Math.PI);
            double angle = Math.floor(layer.time / cycle) * 2.39996D;
            float offset = layer.size() * 0.62F;
            Vec3 shift = scale(layer.right, Math.cos(angle) * offset).addVector(
                layer.top.xCoord * Math.sin(angle) * offset,
                layer.top.yCoord * Math.sin(angle) * offset,
                layer.top.zCoord * Math.sin(angle) * offset);
            layer.at(
                FLARE,
                shift,
                layer.size() * 0.34F * (0.6F + 0.4F * pulse),
                (float) (angle - Math.PI / 2.0D),
                layer.alpha * pulse,
                0xFFFFFF);
        }
    }

    private static void drawYellowStar(SkyLayer layer) {
        additive();
        layer.flat(GLOW, layer.size() * 2.6F, 0.0F, layer.alpha * 0.28F, 0xFFD24A);
        layer.flat(CORONA, layer.size() * 1.55F, (float) (layer.time * 0.0012D), layer.faint(0.55F), 0xFFFFFF);
        spikes(layer, 2, 0.785F, layer.size() * 2.6F, layer.faint(0.45F), 0xFFF0C0);
        layer.core(layer.size() * layer.twinkle, layer.alpha);
    }

    private static void drawBlueGiant(SkyLayer layer) {
        additive();
        float pulse = 1.0F + 0.045F * (float) Math.sin(layer.time * Math.PI * 2.0D / 200.0D);
        layer.flat(NEBULA, layer.size() * 2.8F, (float) (layer.time * 3.0E-4D), layer.faint(0.3F), 0xFFFFFF);
        layer.flat(GLOW, layer.size() * 2.3F * pulse, 0.0F, layer.alpha * 0.32F, 0x6FA2FF);
        spikes(layer, 3, 0.26F, layer.size() * 3.0F, layer.faint(0.55F), 0xDDE8FF);
        layer.core(layer.size() * pulse * layer.twinkle, layer.alpha);
    }

    private static void drawPulsar(SkyLayer layer, boolean fullMoon) {
        additive();
        layer.flat(REMNANT, layer.size() * 5.0F, (float) (-layer.time * 5.0E-4D), layer.faint(0.3F), 0xFFFFFF);
        double period = fullMoon ? 40.0D : 50.0D;
        double wave = 0.5D + 0.5D * Math.sin(layer.time / period * Math.PI * 2.0D);
        float pulse = (float) (wave * wave * (3.0D - 2.0D * wave));
        layer.flat(GLOW, layer.size() * (2.0F + 0.25F * pulse), 0.0F, layer.alpha * (0.4F + 0.12F * pulse), 0xCFE4FF);
        spikes(layer, 2, 0.3F, layer.size() * 2.2F, layer.faint(0.26F + 0.08F * pulse), 0xFFFFFF);
        layer.core(layer.size() * (1.0F + 0.05F * pulse), Math.min(1.0F, layer.alpha * (0.92F + 0.08F * pulse)));
        double angle = layer.time / (fullMoon ? 600.0D : 900.0D) * Math.PI * 2.0D + 0.6D;
        for (int i = 0; i < 2; i++) {
            beam(layer, PULSAR, angle + i * Math.PI, 18.0F, 2.0F, layer.faint(0.45F + 0.12F * pulse), 0xE6F4FF);
        }
    }

    private static void drawSingularity(SkyLayer layer) {
        if (!layer.inView(15.0F)) {
            return;
        }
        normal();
        int frame = (int) ((long) (layer.time / 5.0D) % SKY_HOLE_FRAMES);
        layer.frame(SKY_HOLE, 15.0F, 9.375F, 0.0F, frame, SKY_HOLE_FRAMES, layer.alpha);
    }

    private static void spikes(SkyLayer layer, int count, float baseAngle, float length, float alpha, int color) {
        float adjusted = length * (0.85F + 0.3F * (layer.twinkle - 1.0F) * 3.0F);
        for (int i = 0; i < count; i++) {
            float angle = baseAngle + (float) (Math.PI * i / count);
            layer.stretched(SPIKE, adjusted, layer.size() * 0.09F, angle, alpha, color);
        }
    }

    private static void additive() {
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
    }

    private static void normal() {
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
    }

    private static Vec3 scale(Vec3 value, double factor) {
        return Vec3.createVectorHelper(value.xCoord * factor, value.yCoord * factor, value.zCoord * factor);
    }

    private static Vec3[] basis(Vec3 direction) {
        Vec3 up = Math.abs(direction.yCoord) > 0.98D ? Vec3.createVectorHelper(0.0D, 0.0D, -1.0D)
            : Vec3.createVectorHelper(0.0D, 1.0D, 0.0D);
        Vec3 right = up.crossProduct(direction)
            .normalize();
        Vec3 top = direction.crossProduct(right)
            .normalize();
        return new Vec3[] { right, top };
    }

    private static void beam(SkyLayer layer, ResourceLocation texture, double angle, float length, float endHalfWidth,
        float alpha, int color) {
        Vec3 along = scale(layer.right, Math.cos(angle)).addVector(
            layer.top.xCoord * Math.sin(angle),
            layer.top.yCoord * Math.sin(angle),
            layer.top.zCoord * Math.sin(angle));
        Vec3 side = scale(layer.top, Math.cos(angle)).addVector(
            -layer.right.xCoord * Math.sin(angle),
            -layer.right.yCoord * Math.sin(angle),
            -layer.right.zCoord * Math.sin(angle));
        Vec3 end = layer.center.addVector(along.xCoord * length, along.yCoord * length, along.zCoord * length);
        Vec3 startA = layer.center.addVector(
            -side.xCoord * endHalfWidth * 0.15D,
            -side.yCoord * endHalfWidth * 0.15D,
            -side.zCoord * endHalfWidth * 0.15D);
        Vec3 startB = layer.center.addVector(
            side.xCoord * endHalfWidth * 0.15D,
            side.yCoord * endHalfWidth * 0.15D,
            side.zCoord * endHalfWidth * 0.15D);
        Vec3 endA = end.addVector(side.xCoord * endHalfWidth, side.yCoord * endHalfWidth, side.zCoord * endHalfWidth);
        Vec3 endB = end
            .addVector(-side.xCoord * endHalfWidth, -side.yCoord * endHalfWidth, -side.zCoord * endHalfWidth);
        layer.bind(texture, false);
        int argb = StarFxMix.argb(layer.tint(color), Math.min(1.0F, alpha));
        GL11.glBegin(GL11.GL_QUADS);
        layer.vertex(startA, 0.0F, 1.0F, argb);
        layer.vertex(startB, 1.0F, 1.0F, argb);
        layer.vertex(endA, 1.0F, 0.0F, argb);
        layer.vertex(endB, 0.0F, 0.0F, argb);
        GL11.glEnd();
    }

    private static final class SkyLayer {

        private final Minecraft mc;
        private final SkyObject object;
        private final float alpha;
        private final double time;
        private final float air;
        private final float twinkle;
        private final float night;
        private final Vec3 center;
        final Vec3 right;
        final Vec3 top;

        SkyLayer(Minecraft mc, Vec3 direction, SkyObject object, float alpha, double time, float air, float twinkle,
            float night) {
            this.mc = mc;
            this.object = object;
            this.alpha = alpha;
            this.time = time;
            this.air = air;
            this.twinkle = twinkle;
            this.night = night;
            this.center = scale(direction, DISTANCE);
            Vec3[] basis = basis(direction);
            this.right = basis[0];
            this.top = basis[1];
        }

        float size() {
            return object.size;
        }

        float faint(float factor) {
            return alpha * factor * (0.15F + 0.85F * night);
        }

        int tint(int color) {
            float k = air * 0.55F;
            int r = color >> 16 & 0xFF;
            int g = color >> 8 & 0xFF;
            int b = color & 0xFF;
            r = Math.round(r + (255 - r) * k * 0.2F);
            g = Math.round(g * (1.0F - k * 0.35F));
            b = Math.round(b * (1.0F - k * 0.6F));
            return r << 16 | g << 8 | b;
        }

        void core(float halfSize, float alpha) {
            int frame = (int) ((time / 7.0D + object.ordinal() * 3) % 4.0D);
            quad(
                CORES[object.ordinal()],
                center,
                right,
                top,
                halfSize,
                halfSize,
                0.0F,
                0.0F,
                1.0F,
                frame / 4.0F,
                (frame + 1) / 4.0F,
                alpha,
                tint(0xFFFFFF));
        }

        void flat(ResourceLocation texture, float halfSize, float rotation, float alpha, int color) {
            quad(texture, center, right, top, halfSize, halfSize, rotation, 0.0F, 1.0F, 0.0F, 1.0F, alpha, tint(color));
        }

        void stretched(ResourceLocation texture, float halfWidth, float halfHeight, float rotation, float alpha,
            int color) {
            quad(
                texture,
                center,
                right,
                top,
                halfWidth,
                halfHeight,
                rotation,
                0.0F,
                1.0F,
                0.0F,
                1.0F,
                alpha,
                tint(color));
        }

        void frame(ResourceLocation texture, float halfWidth, float halfHeight, float rotation, int frame, int frames,
            float alpha) {
            quad(
                texture,
                center,
                right,
                top,
                halfWidth,
                halfHeight,
                rotation,
                1.0F,
                0.0F,
                (float) frame / frames,
                (float) (frame + 1) / frames,
                alpha,
                tint(0xFFFFFF));
        }

        boolean inView(float radius) {
            Vec3 normalized = center.normalize();
            double dot = Math.max(-1.0D, Math.min(1.0D, normalized.dotProduct(look)));
            double angle = Math.acos(dot);
            return angle < halfDiag + Math.atan(radius * 1.3D / 100.0D);
        }

        void at(ResourceLocation texture, Vec3 offset, float halfSize, float rotation, float alpha, int color) {
            Vec3 shifted = center.addVector(offset.xCoord, offset.yCoord, offset.zCoord);
            quad(
                texture,
                shifted,
                right,
                top,
                halfSize,
                halfSize,
                rotation,
                0.0F,
                1.0F,
                0.0F,
                1.0F,
                alpha,
                tint(color));
        }

        void bind(ResourceLocation texture, boolean nearest) {
            mc.getTextureManager()
                .bindTexture(texture);
            GL11.glTexParameteri(
                GL11.GL_TEXTURE_2D,
                GL11.GL_TEXTURE_MIN_FILTER,
                nearest ? GL11.GL_NEAREST : GL11.GL_LINEAR);
            GL11.glTexParameteri(
                GL11.GL_TEXTURE_2D,
                GL11.GL_TEXTURE_MAG_FILTER,
                nearest ? GL11.GL_NEAREST : GL11.GL_LINEAR);
        }

        void vertex(Vec3 point, float u, float v, int argb) {
            GL11.glTexCoord2f(u, v);
            GL11.glColor4ub(
                (byte) (argb >> 16 & 0xFF),
                (byte) (argb >> 8 & 0xFF),
                (byte) (argb & 0xFF),
                (byte) (argb >>> 24 & 0xFF));
            GL11.glVertex3d(point.xCoord, point.yCoord, point.zCoord);
        }

        private void quad(ResourceLocation texture, Vec3 center, Vec3 right, Vec3 top, float halfWidth,
            float halfHeight, float rotation, float u0, float u1, float v0, float v1, float alpha, int color) {
            float cos = (float) Math.cos(rotation);
            float sin = (float) Math.sin(rotation);
            Vec3 vx = scale(
                scale(right, cos).addVector(top.xCoord * sin, top.yCoord * sin, top.zCoord * sin),
                halfWidth);
            Vec3 vy = scale(
                scale(top, cos).addVector(-right.xCoord * sin, -right.yCoord * sin, -right.zCoord * sin),
                halfHeight);
            bind(texture, texture == SKY_HOLE);
            int argb = StarFxMix.argb(color, Math.max(0.0F, Math.min(1.0F, alpha)));
            GL11.glBegin(GL11.GL_QUADS);
            vertex(add(add(center, vx, -1.0F), vy, -1.0F), u0, v1, argb);
            vertex(add(add(center, vx, 1.0F), vy, -1.0F), u1, v1, argb);
            vertex(add(add(center, vx, 1.0F), vy, 1.0F), u1, v0, argb);
            vertex(add(add(center, vx, -1.0F), vy, 1.0F), u0, v0, argb);
            GL11.glEnd();
        }

        private static Vec3 add(Vec3 a, Vec3 b, float signB) {
            return Vec3.createVectorHelper(
                a.xCoord + b.xCoord * signB,
                a.yCoord + b.yCoord * signB,
                a.zCoord + b.zCoord * signB);
        }
    }

    private static final class StarFxMix {

        private StarFxMix() {}

        static int argb(int rgb, float alpha) {
            int a = Math.max(0, Math.min(255, Math.round(alpha * 255.0F)));
            return a << 24 | rgb & 0xFFFFFF;
        }

        static int mix(int from, int to, float amount) {
            float clamped = Math.max(0.0F, Math.min(1.0F, amount));
            int result = 0;
            for (int shift = 0; shift < 24; shift += 8) {
                int a = from >>> shift & 0xFF;
                int b = to >>> shift & 0xFF;
                result |= Math.round(a + (b - a) * clamped) << shift;
            }
            return result & 0xFFFFFF;
        }
    }
}
