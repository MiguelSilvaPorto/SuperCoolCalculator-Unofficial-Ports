/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Plasma Shield charge diamonds adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * client/gear/ExoClient.java (renderShield, diamond). The Exo key bindings of the original
 * need screens and features that are not ported yet, so only the HUD part lives here.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.gear;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.GuiIngameForge;
import net.minecraftforge.client.event.RenderGameOverlayEvent;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.gear.GearEffect;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;

/**
 * Draws the three Plasma Shield diamonds above the air bubbles, to the right of the hotbar,
 * and advances the right-side HUD height by 10 like the original. Only active when a chest
 * with the Plasma Shield effect is worn and the player can be hurt.
 */
@SideOnly(Side.CLIENT)
public final class ExoClient {

    public static final int DIAMONDS = 3;
    public static final int DIAMOND_EDGE = -15984077;
    public static final int DIAMOND_FILLED_CHARGED = -11559937;
    public static final int DIAMOND_FILLED_EMPTY = -10853773;
    public static final int DIAMOND_EMPTY = 1612722240;
    public static final int DIAMOND_SHINE = -1510145;
    public static final int ROW_HEIGHT = 10;

    public ExoClient() {}

    public static int diamondCenterX(int guiWidth, int index) {
        return guiWidth / 2 + 91 - 4 - index * 9;
    }

    public static int diamondCenterY(int guiHeight, int rightHeight) {
        return guiHeight - rightHeight + 4;
    }

    public static int diamondHalfWidth(int row) {
        return 3 - Math.abs(row);
    }

    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Post event) {
        if (event == null || event.type != RenderGameOverlayEvent.ElementType.AIR) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null
            || mc.theWorld == null
            || mc.gameSettings == null
            || mc.gameSettings.hideGUI) {
            return;
        }
        if (mc.playerController != null && mc.playerController.isInCreativeMode()) {
            return;
        }
        EntityPlayer player = mc.thePlayer;
        if (player.capabilities != null && player.capabilities.disableDamage) {
            return;
        }
        ItemStack chest = player.inventory != null && player.inventory.armorInventory.length > 2
            ? player.inventory.armorInventory[2]
            : null;
        if (chest == null || !StellarGear.active(chest, GearEffect.PLASMA_SHIELD)) {
            return;
        }
        int charges = StellarGear.shield(chest);
        boolean powered = StellarGear.energy(chest) > 0;
        int width = event.resolution.getScaledWidth();
        int height = event.resolution.getScaledHeight();
        int rightHeight = GuiIngameForge.right_height;
        int baseX = width / 2 + 91;
        int baseY = height - rightHeight;
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_CURRENT_BIT
                | GL11.GL_TEXTURE_BIT
                | GL11.GL_LIGHTING_BIT
                | GL11.GL_DEPTH_BUFFER_BIT);
        GL11.glPushMatrix();
        try {
            for (int i = 0; i < DIAMONDS; i++) {
                int centerX = baseX - 4 - i * 9;
                int centerY = baseY + 4;
                diamond(centerX, centerY, i < charges, powered);
            }
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
        GuiIngameForge.right_height += ROW_HEIGHT;
    }

    private static void diamond(int cx, int cy, boolean filled, boolean powered) {
        int fillColor = powered ? DIAMOND_FILLED_CHARGED : DIAMOND_FILLED_EMPTY;
        for (int row = -3; row <= 3; row++) {
            int half = diamondHalfWidth(row);
            Gui.drawRect(cx - half - 1, cy + row, cx + half + 2, cy + row + 1, DIAMOND_EDGE);
            if (filled && half > 0) {
                Gui.drawRect(cx - half, cy + row, cx + half + 1, cy + row + 1, fillColor);
            } else if (!filled && half > 0) {
                Gui.drawRect(cx - half, cy + row, cx + half + 1, cy + row + 1, DIAMOND_EMPTY);
            }
        }
        if (filled) {
            Gui.drawRect(cx, cy - 1, cx + 1, cy + 2, DIAMOND_SHINE);
        }
    }
}
