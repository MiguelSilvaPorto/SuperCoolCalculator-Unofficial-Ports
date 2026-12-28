/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Wrench facade view adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/FacadeBakedModel.java, client/CableFacadeRenderer.java and client/FacadeTracker.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.material.MapColor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.facade.FacadePositions;
import io.github.miguelsilvaporto.sccport.parts.ItemWrench;

/**
 * Wrench view of covered cables. The player holding a wrench (main hand; 1.7.10 has no
 * off-hand) sees the cable inside instead of its facade everywhere on their own client.
 * Only a change of that state redraws the tracked facade positions; the coloured outline is
 * drawn every frame near the player (at most 32 blocks), like the original.
 */
@SideOnly(Side.CLIENT)
public final class FacadeXray {

    public static final FacadeXray INSTANCE = new FacadeXray();
    private static final int OUTLINE_COLOR = 10135220;
    private static final double OUTLINE_DISTANCE = 32.0D;

    private static World lastWorld;
    private static boolean lastXray;

    private FacadeXray() {}

    public static boolean hidesFacade() {
        Minecraft minecraft = Minecraft.getMinecraft();
        return minecraft != null && hidesFacade(minecraft.thePlayer);
    }

    public static boolean hidesFacade(EntityPlayer player) {
        return player != null && hidesFacade(player.getCurrentEquippedItem());
    }

    public static boolean hidesFacade(ItemStack held) {
        return held != null && held.getItem() instanceof ItemWrench;
    }

    /** Only a change of the held-item state produces positions to mark dirty. */
    public static List<Long> positionsToRedraw(boolean now, boolean previous, List<Long> positions) {
        if (now == previous || positions == null || positions.isEmpty()) {
            return Collections.emptyList();
        }
        return new ArrayList<Long>(positions);
    }

    public static void clear() {
        FacadePositions.clear();
        lastWorld = null;
        lastXray = false;
    }

    public static void tick(Minecraft minecraft) {
        if (minecraft == null) {
            return;
        }
        World world = minecraft.theWorld;
        if (world != lastWorld) {
            lastWorld = world;
            FacadePositions.clear();
            lastXray = hidesFacade(minecraft.thePlayer);
            return;
        }
        boolean now = hidesFacade(minecraft.thePlayer);
        List<Long> dirty = positionsToRedraw(now, lastXray, FacadePositions.snapshot());
        lastXray = now;
        if (world == null || dirty.isEmpty()) {
            return;
        }
        for (Long key : dirty) {
            long value = key.longValue();
            int x = FacadePositions.x(value);
            int y = FacadePositions.y(value);
            int z = FacadePositions.z(value);
            if (world.blockExists(x, y, z)) {
                world.markBlockRangeForRenderUpdate(x, y, z, x, y, z);
            }
        }
    }

    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        try {
            Minecraft minecraft = Minecraft.getMinecraft();
            if (minecraft == null || minecraft.theWorld == null
                || minecraft.thePlayer == null
                || !hidesFacade(minecraft.thePlayer)) {
                return;
            }
            World world = minecraft.theWorld;
            List<Long> positions = FacadePositions.snapshot();
            if (positions.isEmpty()) {
                return;
            }
            EntityLivingBase view = minecraft.renderViewEntity != null ? minecraft.renderViewEntity
                : minecraft.thePlayer;
            float partial = event == null ? 1.0F : event.partialTicks;
            double camX = view.lastTickPosX + (view.posX - view.lastTickPosX) * partial;
            double camY = view.lastTickPosY + (view.posY - view.lastTickPosY) * partial;
            double camZ = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * partial;
            Tessellator tessellator = Tessellator.instance;
            GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
            GL11.glPushMatrix();
            try {
                GL11.glDisable(GL11.GL_TEXTURE_2D);
                GL11.glDisable(GL11.GL_LIGHTING);
                GL11.glDisable(GL11.GL_ALPHA_TEST);
                GL11.glEnable(GL11.GL_BLEND);
                net.minecraft.client.renderer.OpenGlHelper
                    .glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
                GL11.glDisable(GL11.GL_CULL_FACE);
                GL11.glEnable(GL11.GL_DEPTH_TEST);
                GL11.glDepthMask(false);
                GL11.glLineWidth(1.5F);
                tessellator.startDrawing(GL11.GL_LINES);
                for (Long key : positions) {
                    long value = key.longValue();
                    int x = FacadePositions.x(value);
                    int y = FacadePositions.y(value);
                    int z = FacadePositions.z(value);
                    if (!world.blockExists(x, y, z)) {
                        continue;
                    }
                    double dx = x + 0.5D - camX;
                    double dy = y + 0.5D - camY;
                    double dz = z + 0.5D - camZ;
                    if (dx * dx + dy * dy + dz * dz > OUTLINE_DISTANCE * OUTLINE_DISTANCE) {
                        continue;
                    }
                    TileEntityCable cable = BlockCable.cableAt(world, x, y, z);
                    if (cable == null || !cable.hasFacade()) {
                        continue;
                    }
                    Block facade = cable.facadeBlock();
                    if (facade == null) {
                        continue;
                    }
                    int rgb = OUTLINE_COLOR;
                    try {
                        MapColor map = facade.getMapColor(cable.facadeMeta());
                        if (map != null) {
                            rgb = map.colorValue;
                        }
                    } catch (RuntimeException | LinkageError ignored) {
                        rgb = OUTLINE_COLOR;
                    }
                    float red = Math.max(0.25F, ((rgb >> 16) & 255) / 255.0F);
                    float green = Math.max(0.25F, ((rgb >> 8) & 255) / 255.0F);
                    float blue = Math.max(0.25F, (rgb & 255) / 255.0F);
                    tessellator.setColorRGBA_F(red, green, blue, 0.55F);
                    addEdges(tessellator, x + 0.001D - camX, y + 0.001D - camY, z + 0.001D - camZ);
                }
                tessellator.draw();
            } finally {
                GL11.glPopMatrix();
                GL11.glPopAttrib();
            }
        } catch (Throwable ignored) {
            // A HUD/world overlay must never break the game's rendering.
        }
    }

    private static void addEdges(Tessellator tessellator, double x1, double y1, double z1) {
        double x2 = x1 + 0.998D;
        double y2 = y1 + 0.998D;
        double z2 = z1 + 0.998D;
        line(tessellator, x1, y1, z1, x2, y1, z1);
        line(tessellator, x2, y1, z1, x2, y1, z2);
        line(tessellator, x2, y1, z2, x1, y1, z2);
        line(tessellator, x1, y1, z2, x1, y1, z1);
        line(tessellator, x1, y2, z1, x2, y2, z1);
        line(tessellator, x2, y2, z1, x2, y2, z2);
        line(tessellator, x2, y2, z2, x1, y2, z2);
        line(tessellator, x1, y2, z2, x1, y2, z1);
        line(tessellator, x1, y1, z1, x1, y2, z1);
        line(tessellator, x2, y1, z1, x2, y2, z1);
        line(tessellator, x2, y1, z2, x2, y2, z2);
        line(tessellator, x1, y1, z2, x1, y2, z2);
    }

    private static void line(Tessellator tessellator, double x1, double y1, double z1, double x2, double y2,
        double z2) {
        tessellator.addVertex(x1, y1, z1);
        tessellator.addVertex(x2, y2, z2);
    }
}
