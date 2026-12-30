/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Crosshair line with the role and number of the multiblock bus/hatch being looked at while
 * holding the Processing Calculator or the Network Tool.
 */
package io.github.miguelsilvaporto.sccport.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.event.world.WorldEvent;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.processing.MultiblockProbe;
import io.github.miguelsilvaporto.sccport.processing.ProcessingClientState;
import io.github.miguelsilvaporto.sccport.processing.ProcessingNetwork;
import io.github.miguelsilvaporto.sccport.terminal.client.SccGui;

/** Draws the cached server answer for the block under the crosshair. */
@SideOnly(Side.CLIENT)
public final class MultiblockNumberHud {

    private static final long REQUEST_INTERVAL_MS = 500L;

    private int lastDimension = Integer.MIN_VALUE;
    private int lastX;
    private int lastY;
    private int lastZ;
    private long lastRequestMs;

    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.currentScreen != null
            || minecraft.thePlayer == null
            || minecraft.theWorld == null) {
            return;
        }
        EntityPlayer player = minecraft.thePlayer;
        ItemStack held = player.getCurrentEquippedItem();
        if (!MultiblockProbe.isProbeTool(held)) {
            forget();
            return;
        }
        MovingObjectPosition hit = minecraft.objectMouseOver;
        if (hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
            forget();
            return;
        }
        World world = minecraft.theWorld;
        int x = hit.blockX;
        int y = hit.blockY;
        int z = hit.blockZ;
        if (!world.blockExists(x, y, z)) {
            forget();
            return;
        }
        int dimension = world.provider == null ? 0 : world.provider.dimensionId;
        long now = Minecraft.getSystemTime();
        boolean changed = dimension != lastDimension || x != lastX || y != lastY || z != lastZ;
        if (changed) {
            lastDimension = dimension;
            lastX = x;
            lastY = y;
            lastZ = z;
            lastRequestMs = 0L;
        }
        if (changed || now - lastRequestMs >= REQUEST_INTERVAL_MS) {
            lastRequestMs = now;
            ProcessingNetwork.sendProbe(x, y, z);
        }
        ProcessingClientState.Probe probe = ProcessingClientState.probe(world, x, y, z);
        if (probe == null) {
            return;
        }
        List<String> lines = new ArrayList<String>(2);
        if (!probe.roleId.isEmpty()) {
            String role = tr("scc_processing.role." + probe.roleId);
            if (probe.number > 0) {
                lines.add(
                    StatCollector.translateToLocalFormatted(
                        "scc_processing.hud.bus_header",
                        role,
                        Integer.valueOf(probe.number)));
            } else {
                lines.add(role);
            }
        }
        if (!probe.stateKey.isEmpty()) {
            String state = tr(probe.stateKey);
            if (!state.isEmpty() && !state.equals(probe.stateKey)) {
                lines.add(state);
            }
        }
        if (!lines.isEmpty()) {
            draw(event, minecraft.fontRenderer, lines);
        }
    }

    private void forget() {
        lastDimension = Integer.MIN_VALUE;
        lastX = 0;
        lastY = 0;
        lastZ = 0;
        lastRequestMs = 0L;
    }

    private static String tr(String key) {
        return StatCollector.translateToLocal(key);
    }

    private static void draw(RenderGameOverlayEvent.Post event, FontRenderer font, List<String> lines) {
        if (font == null || lines == null || lines.isEmpty()) {
            return;
        }
        int width = 0;
        for (String line : lines) {
            width = Math.max(width, font.getStringWidth(line));
        }
        int scaledWidth = event.resolution.getScaledWidth();
        int scaledHeight = event.resolution.getScaledHeight();
        int x = (scaledWidth - width) / 2;
        int y = scaledHeight / 2 + 16;
        int boundTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_CURRENT_BIT
                | GL11.GL_LIGHTING_BIT
                | GL11.GL_TEXTURE_BIT
                | GL11.GL_LINE_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            Gui.drawRect(x - 4, y - 3, x + width + 4, y + lines.size() * 10 + 1, 0x90000000);
            int lineY = y;
            for (int i = 0; i < lines.size(); i++) {
                font.drawStringWithShadow(lines.get(i), x, lineY, i == 0 ? SccGui.ACCENT : 0xE6F7FF);
                lineY += 10;
            }
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, boundTexture);
        }
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        if (event.world != null && event.world.isRemote) {
            forget();
        }
    }
}
