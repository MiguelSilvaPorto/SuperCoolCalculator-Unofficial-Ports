/*
 * Part of Super Cool Calculator (Unofficial Port).
 * The flash of Minecraft 1.21.1 is the light of the firework of 1.7.10: seven blocks wide, four ticks long.
 */
package io.github.miguelsilvaporto.sccport.client.sparks;

import net.minecraft.client.particle.EntityFireworkOverlayFX;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** One big short light. */
@SideOnly(Side.CLIENT)
public final class FlashFX extends EntityFireworkOverlayFX {

    public FlashFX(World world, double x, double y, double z) {
        super(world, x, y, z);
    }
}
