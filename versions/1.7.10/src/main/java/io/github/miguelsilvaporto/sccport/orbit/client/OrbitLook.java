/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Visibility, position and size of the orbiting satellites on the client,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), client/gear/OrbitLook.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit.client;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.orbit.OrbitClientData;
import io.github.miguelsilvaporto.sccport.orbit.OrbitHide;
import io.github.miguelsilvaporto.sccport.orbit.OrbitPose;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPreferences;
import io.github.miguelsilvaporto.sccport.terminal.client.TerminalClientConfig;

/** The client-side twin of the original OrbitLook rules. */
@SideOnly(Side.CLIENT)
public final class OrbitLook {

    private OrbitLook() {}

    public static boolean visible(EntityPlayer player) {
        if (!OrbitClientData.visualsEnabled || player == null) {
            return false;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.thePlayer == null) {
            return false;
        }
        EntityPlayer camera = minecraft.renderViewEntity instanceof EntityPlayer
            ? (EntityPlayer) minecraft.renderViewEntity
            : minecraft.thePlayer;
        if (player != camera) {
            return !OrbitHide.CLIENT.contains(player.getUniqueID());
        }
        String own = TerminalClientConfig.get()
            .getOrbitOwn();
        if ("never".equals(own)) {
            return false;
        }
        return !"third".equals(own) || minecraft.gameSettings == null || minecraft.gameSettings.thirdPersonView != 0;
    }

    /** Offset relative to the player's feet, including first-person and crouch adjustments. */
    public static double[] offset(EntityPlayer player, int index, int count, float time) {
        Minecraft minecraft = Minecraft.getMinecraft();
        TerminalPreferences preferences = TerminalClientConfig.get();
        String style = preferences.getOrbitStyle();
        EntityPlayer camera = minecraft != null && minecraft.renderViewEntity instanceof EntityPlayer
            ? (EntityPlayer) minecraft.renderViewEntity
            : null;
        boolean ownFirstPerson = player == camera && minecraft != null
            && minecraft.gameSettings != null
            && minecraft.gameSettings.thirdPersonView == 0;
        double[] position = OrbitPose.offset(style, index, count, time, ownFirstPerson);
        float height = player.isSneaking() ? 1.5F : player.height;
        return OrbitPose.crouched(position, height, player.isSneaking());
    }

    public static float scale(int index, float time) {
        TerminalPreferences preferences = TerminalClientConfig.get();
        return OrbitPose.scale(preferences.getOrbitSize(), preferences.getOrbitStyle(), index, time);
    }

}
