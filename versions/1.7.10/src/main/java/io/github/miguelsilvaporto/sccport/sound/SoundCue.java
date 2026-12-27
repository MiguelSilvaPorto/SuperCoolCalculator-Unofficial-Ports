/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Sound cue table adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * sound calls in gear/, network/ and client/gear/.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.sound;

/** One original sound play: original event, 1.7.10 target event, volume and pitch. */
public final class SoundCue {

    public final String id;
    public final String original;
    public final String target;
    public final float volume;
    public final float pitch;

    public SoundCue(String id, String original, String target, float volume, float pitch) {
        this.id = id;
        this.original = original;
        this.target = target;
        this.volume = volume;
        this.pitch = pitch;
    }

    public SoundCue withVolume(float next) {
        return new SoundCue(id, original, target, next, pitch);
    }

    public SoundCue withPitch(float next) {
        return new SoundCue(id, original, target, volume, next);
    }

    @Override
    public String toString() {
        return id + " (" + original + " -> " + target + ", " + volume + "/" + pitch + ")";
    }
}
