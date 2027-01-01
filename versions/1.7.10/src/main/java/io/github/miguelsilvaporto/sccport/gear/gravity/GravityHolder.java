/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Walking on walls and ceilings, following Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * gear/GravityBoots.java, gear/GravityFrame.java and client/gear/GravityClient.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gear.gravity;

/** What a mixin adds to every player: the side that is down for them. */
public interface GravityHolder {

    /** Ordinal of the ForgeDirection that is down; 0 is the ordinary one. */
    int scc$gravity();

    /** True when the view stays upright and only the body turns. */
    boolean scc$worldLook();

    void scc$setGravity(int side, boolean worldLook);
}
