package io.github.miguelsilvaporto.sccport.terminal.client;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.terminal.BlockMonitor;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityMonitor;

/** Draws the sampled job lines on the front face of a standalone Crafting Monitor. */
@SideOnly(Side.CLIENT)
public class MonitorTextRenderer extends TileEntitySpecialRenderer {

    @Override
    public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float partialTicks) {
        if (!(tile instanceof TileEntityMonitor)) {
            return;
        }
        TileEntityMonitor monitor = (TileEntityMonitor) tile;
        if (!monitor.craftingMonitor()) {
            return;
        }
        List<String> lines = monitor.jobLines();
        if (lines.isEmpty()) {
            return;
        }
        World world = tile.getWorldObj();
        FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        if (world == null || font == null || !world.blockExists(tile.xCoord, tile.yCoord, tile.zCoord)) {
            return;
        }
        int facing = BlockMonitor.facingOf(world.getBlockMetadata(tile.xCoord, tile.yCoord, tile.zCoord));
        int maxWidth = 1;
        for (String line : lines) {
            maxWidth = Math.max(maxWidth, font.getStringWidth(line));
        }
        float scale = Math.min(0.0095F, 0.82F / maxWidth);
        float lineHeight = 9.0F * scale;
        float totalHeight = lines.size() * lineHeight;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef((float) x + 0.5F, (float) y + 0.5F, (float) z + 0.5F);
            float angle;
            switch (facing) {
                case 2:
                    angle = 180.0F;
                    break;
                case 4:
                    angle = -90.0F;
                    break;
                case 5:
                    angle = 90.0F;
                    break;
                case 3:
                default:
                    angle = 0.0F;
                    break;
            }
            GL11.glRotatef(angle, 0.0F, 1.0F, 0.0F);
            GL11.glTranslatef(0.0F, 0.0F, 0.515F);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glScalef(scale, scale, 1.0F);
            float startY = -totalHeight / 2.0F / scale;
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i);
                int width = font.getStringWidth(line);
                font.drawStringWithShadow(line, -width / 2, (int) (startY + i * 9.0F), 0xE8F4FF);
            }
        } catch (RuntimeException ignored) {
            // Rendering must never break the client tick.
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }
}
