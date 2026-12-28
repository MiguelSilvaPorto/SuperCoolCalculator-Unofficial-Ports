/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Energizing Socket TESR adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/powah/EnergizingSocketRenderer.java: floating rods and additive beams.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.tools.client;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.star.StarFx;
import io.github.miguelsilvaporto.sccport.client.star.StarRender;
import io.github.miguelsilvaporto.sccport.terminal.client.TerminalClientConfig;
import io.github.miguelsilvaporto.sccport.tools.ContainerEnergizingSocket;
import io.github.miguelsilvaporto.sccport.tools.SocketRods;
import io.github.miguelsilvaporto.sccport.tools.TileEntityEnergizingSocket;

/** Draws 8 floating rods and, while charging, beams from rods to focus and from focus upward. */
@SideOnly(Side.CLIENT)
public final class SocketTileRenderer extends TileEntitySpecialRenderer {

    public static final float ROD_SCALE = 0.85F;
    public static final float FLOOR = 0.25F;
    public static final double RING = 0.29D;
    public static final double[] ORB = { 0.5D, 1.4D, 0.5D };
    public static final double[] FOCUS = { 0.5D, 0.64D, 0.5D };
    public static final int BEAM_MIX = 10481919;

    @Override
    public void renderTileEntityAt(TileEntity entity, double x, double y, double z, float partialTicks) {
        if (!(entity instanceof TileEntityEnergizingSocket)) {
            return;
        }
        TileEntityEnergizingSocket tile = (TileEntityEnergizingSocket) entity;
        World world = tile.getWorldObj();
        if (world == null) {
            return;
        }
        int previousTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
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
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            double time = world.getTotalWorldTime() + partialTicks;
            boolean animations = TerminalClientConfig.get()
                .isStarAnimations();
            boolean beaming = tile.beaming() && animations;

            if (beaming) {
                int firstColor = -1;
                for (int i = 0; i < ContainerEnergizingSocket.MACHINE_SLOTS; i++) {
                    ItemStack stack = tile.getStackInSlot(i);
                    if (stack == null || stack.stackSize <= 0) {
                        continue;
                    }
                    double angle = (Math.PI / 4.0D) * i + (Math.PI / 8.0D);
                    double rx = 0.5D + Math.cos(angle) * RING;
                    double rz = 0.5D + Math.sin(angle) * RING;
                    double ry = 0.675D;
                    int color = mix(SocketRods.color(stack), BEAM_MIX, 0.5F);
                    float alpha = 0.75F + 0.25F * (float) Math.sin(time * 0.3D + i);
                    float scroll = -(float) time * 0.06F;
                    StarFx.beginGlow();
                    StarFx.bind(StarFx.BEAM);
                    StarFx.ribbon(
                        rx,
                        ry,
                        rz,
                        FOCUS[0],
                        FOCUS[1],
                        FOCUS[2],
                        0.1F,
                        0.14F,
                        color,
                        alpha,
                        color,
                        0.9F * alpha,
                        scroll,
                        scroll + 1.0D);
                    StarFx.ribbon(
                        rx,
                        ry,
                        rz,
                        FOCUS[0],
                        FOCUS[1],
                        FOCUS[2],
                        0.24F,
                        0.3F,
                        color,
                        0.35F * alpha,
                        color,
                        0.3F * alpha,
                        scroll,
                        scroll + 1.0D);
                    StarFx.bind(StarFx.GLOW);
                    StarFx.billboard(rx, ry, rz, 0.18F, color, 0.8F * alpha, (float) time * 0.02F);
                    if (firstColor < 0) {
                        firstColor = color;
                    }
                }
                if (firstColor >= 0) {
                    float pulse = 0.8F + 0.2F * (float) Math.sin(time * 0.25D);
                    float scroll = -(float) time * 0.08F;
                    StarFx.beginGlow();
                    StarFx.bind(StarFx.BEAM);
                    StarFx.ribbon(
                        FOCUS[0],
                        FOCUS[1],
                        FOCUS[2],
                        ORB[0],
                        ORB[1],
                        ORB[2],
                        0.22F,
                        0.16F,
                        firstColor,
                        pulse,
                        firstColor,
                        0.8F * pulse,
                        scroll,
                        scroll + 1.0D);
                    StarFx.ribbon(
                        FOCUS[0],
                        FOCUS[1],
                        FOCUS[2],
                        ORB[0],
                        ORB[1],
                        ORB[2],
                        0.45F,
                        0.35F,
                        firstColor,
                        0.35F * pulse,
                        firstColor,
                        0.25F * pulse,
                        scroll,
                        scroll + 1.0D);
                    StarFx.bind(StarFx.GLOW);
                    StarFx.billboard(
                        FOCUS[0],
                        FOCUS[1],
                        FOCUS[2],
                        0.32F,
                        firstColor,
                        0.85F * pulse,
                        -(float) time * 0.03F);
                }
                GL11.glDisable(GL11.GL_BLEND);
            }

            for (int i = 0; i < ContainerEnergizingSocket.MACHINE_SLOTS; i++) {
                ItemStack stack = tile.getStackInSlot(i);
                if (stack == null || stack.stackSize <= 0) {
                    continue;
                }
                double angle = (Math.PI / 4.0D) * i + (Math.PI / 8.0D);
                double rx = 0.5D + Math.cos(angle) * RING;
                double rz = 0.5D + Math.sin(angle) * RING;
                float yaw = (float) ((time * 2.4D + i * 45.0D) % 360.0D);
                StarRender.drawItem(stack, rx, FLOOR, rz, yaw, ROD_SCALE);
            }
        } finally {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, previousTexture);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    public static int mix(int first, int second, float amount) {
        float t = Math.max(0.0F, Math.min(1.0F, amount));
        int r = Math.round((first >> 16 & 0xFF) + ((second >> 16 & 0xFF) - (first >> 16 & 0xFF)) * t);
        int g = Math.round((first >> 8 & 0xFF) + ((second >> 8 & 0xFF) - (first >> 8 & 0xFF)) * t);
        int b = Math.round((first & 0xFF) + ((second & 0xFF) - (first & 0xFF)) * t);
        return (r & 0xFF) << 16 | (g & 0xFF) << 8 | (b & 0xFF);
    }
}
