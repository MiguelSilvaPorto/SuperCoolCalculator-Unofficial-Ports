/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server side proxy of the network parts; never loads client-only classes.
 */
package io.github.miguelsilvaporto.sccport.parts;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

public class PartsCommonProxy {

    public void preInit() {}

    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        return null;
    }

    /** Client-only screen opening hook for the Network Tool report. */
    public void handleNetworkReport(String text) {}
}
