/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Shooting star streaks of meteor showers adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/cosmos/ShootingStars.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos.client;

import java.util.Random;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.MinecraftForge;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.cosmos.MeteorShowers;
import io.github.miguelsilvaporto.sccport.sky.SkyWorld;

/** Draws a few short streaks across the night sky while a shower is under way. */
@SideOnly(Side.CLIENT)
public final class ShootingStars {

    private static final ShootingStars INSTANCE = new ShootingStars();
    private static boolean registered;

    private long lastWorldTime = Long.MIN_VALUE;

    private static final class Streak {

        float azimuth;
        float elevation;
        float length;
        float phase;
        float speed;
        int life;
        int age;
    }

    private final Streak[] active = new Streak[2];

    private ShootingStars() {}

    public static void register() {
        if (!registered) {
            registered = true;
            MinecraftForge.EVENT_BUS.register(INSTANCE);
        }
    }

    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.theWorld == null || mc.thePlayer == null) {
            return;
        }
        if (!SkyWorld.isSkyWorld(mc.theWorld) || !MeteorShowers.active(mc.theWorld.getWorldTime())) {
            return;
        }
        long now = mc.theWorld.getTotalWorldTime();
        if (now - lastWorldTime >= 5L) {
            lastWorldTime = now;
            spawn(mc.theWorld.rand);
        }
        render(mc, event);
    }

    private void spawn(Random source) {
        if (active[0] == null) {
            Streak s = new Streak();
            s.azimuth = source.nextFloat() * 360.0F;
            s.elevation = 30.0F + source.nextFloat() * 45.0F;
            s.length = 14.0F + source.nextFloat() * 16.0F;
            s.speed = 1.2F + source.nextFloat() * 1.4F;
            s.life = 12 + source.nextInt(14);
            active[0] = s;
        } else if (active[1] == null && source.nextInt(4) == 0) {
            Streak s = new Streak();
            s.azimuth = source.nextFloat() * 360.0F;
            s.elevation = 35.0F + source.nextFloat() * 40.0F;
            s.length = 10.0F + source.nextFloat() * 12.0F;
            s.speed = 1.5F + source.nextFloat() * 1.2F;
            s.life = 10 + source.nextInt(10);
            active[1] = s;
        }
    }

    private void render(Minecraft mc, RenderWorldLastEvent event) {
        GL11.glPushMatrix();
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        GL11.glDepthMask(false);
        GL11.glTranslatef(0.0F, 0.0F, 0.0F);
        Tessellator tess = Tessellator.instance;
        for (Streak streak : active) {
            if (streak == null) {
                continue;
            }
            float t = streak.age / (float) streak.life;
            float alpha = (float) Math.sin(Math.PI * Math.min(1.0F, t * 1.4F));
            double az = Math.toRadians(streak.azimuth);
            double el = Math.toRadians(streak.elevation);
            double radius = 90.0D;
            double x = Math.cos(el) * Math.sin(az) * radius;
            double y = Math.sin(el) * radius;
            double z = Math.cos(el) * Math.cos(az) * radius;
            double dirX = Math.cos(el) * Math.sin(az + 0.4D);
            double dirY = -0.35D;
            double dirZ = Math.cos(el) * Math.cos(az + 0.4D);
            double len = streak.length * t;
            tess.startDrawingQuads();
            tess.setColorRGBA_F(1.0F, 0.93F, 0.75F, alpha);
            tess.addVertex(x, y, z);
            tess.addVertex(x + dirX * 0.8D, y + dirY * 0.8D, z + dirZ * 0.8D);
            tess.setColorRGBA_F(1.0F, 0.85F, 0.65F, 0.0F);
            tess.addVertex(x + dirX * len, y + dirY * len, z + dirZ * len);
            tess.addVertex(x + dirX * (len - 0.8D), y + dirY * (len - 0.8D), z + dirZ * (len - 0.8D));
            tess.draw();
            streak.age++;
            if (streak.age >= streak.life) {
                if (streak == active[0]) {
                    active[0] = null;
                } else {
                    active[1] = null;
                }
            }
        }
        GL11.glDepthMask(true);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glPopMatrix();
    }
}
