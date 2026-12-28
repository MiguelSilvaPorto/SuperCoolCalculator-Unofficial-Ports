/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client-only access to the local player for guarded message sends.
 */
package io.github.miguelsilvaporto.sccport.client;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Client-side helper for the local player; never loaded on a dedicated server. */
@SideOnly(Side.CLIENT)
public final class ClientNetwork {

    private ClientNetwork() {}

    public static EntityPlayer player() {
        Minecraft mc = Minecraft.getMinecraft();
        return mc == null ? null : mc.thePlayer;
    }
}
