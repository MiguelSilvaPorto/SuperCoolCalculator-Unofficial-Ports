/*
 * Part of Super Cool Calculator (Unofficial Port).
 * What only the player's own game does with the Gravity Lift and the gadgets; the server does nothing here.
 */
package io.github.miguelsilvaporto.sccport.gravity;

import net.minecraft.entity.Entity;

public class GravityCommonProxy {

    public void preInit() {}

    public void ride(LiftRide ride) {}

    public void notice(GravityNotices notice) {}

    /** Particles of an open Gravity Grenade. */
    public void swirl(Entity grenade, int tick) {}
}
