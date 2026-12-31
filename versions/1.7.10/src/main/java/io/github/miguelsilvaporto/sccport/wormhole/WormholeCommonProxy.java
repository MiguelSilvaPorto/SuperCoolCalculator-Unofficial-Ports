/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Common proxy of the wormhole feature; client rendering and particles are in wormhole/client.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole;

import java.util.Random;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

/** Server side proxy: no client classes are ever loaded from here. */
public class WormholeCommonProxy {

    public void preInit() {}

    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        return null;
    }

    public void gateParticles(World world, int x, int y, int z, Random random, int color) {}

    public void portalClientTick(WormholePortalEntity portal) {}

    public void handleWindow(WormholeWindowMessage message) {}
}
