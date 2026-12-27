/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Looping sound base adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * client/gear/GearLook.java (DrillLoop), client/NetworkHum.java (Loop) and
 * client/star/HarvesterClient.java (Hum).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sound.client;

import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.ITickableSound;
import net.minecraft.client.audio.PositionedSound;
import net.minecraft.util.ResourceLocation;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * A repeating positional sound whose volume, pitch and position follow the game each tick.
 * 1.7.10 calls {@link #update()} every sound tick and re-reads the getters, so subclasses only
 * move, retune or halt the loop.
 */
@SideOnly(Side.CLIENT)
public abstract class LoopSound extends PositionedSound implements ITickableSound {

    private boolean done;

    protected LoopSound(ResourceLocation location) {
        super(location);
        this.repeat = true;
        this.field_147665_h = 0;
        this.field_147666_i = ISound.AttenuationType.LINEAR;
    }

    protected final void moveTo(float x, float y, float z) {
        this.xPosF = x;
        this.yPosF = y;
        this.zPosF = z;
    }

    protected final void tune(float volume, float pitch) {
        this.volume = volume;
        this.field_147663_c = pitch;
    }

    public final void halt() {
        this.done = true;
    }

    public final boolean halted() {
        return done;
    }

    @Override
    public final boolean isDonePlaying() {
        return done;
    }

    @Override
    public final void update() {
        tick();
    }

    protected abstract void tick();
}
