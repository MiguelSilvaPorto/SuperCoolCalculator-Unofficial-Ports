/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Easing helper adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), network/Glide.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

/** Eases a shown float toward a target at a fixed speed per second. */
public final class MonitorGlide {

    private float shown = -1.0F;
    private long at;

    public float to(float target, float speed) {
        return to(target, speed, System.currentTimeMillis());
    }

    /** Same as {@link #to(float, float)} with an explicit clock, for tests and deterministic draws. */
    public float to(float target, float speed, long now) {
        if (shown < 0.0F) {
            shown = target;
            at = now;
            return target;
        }
        float elapsed = Math.min(0.25F, Math.max(0.0F, (float) (now - at) / 1000.0F));
        at = now;
        shown = shown + (target - shown) * Math.min(1.0F, speed * elapsed);
        if (Math.abs(target - shown) < 0.002F) {
            shown = target;
        }
        return shown;
    }

    public void reset() {
        shown = -1.0F;
        at = 0L;
    }
}
