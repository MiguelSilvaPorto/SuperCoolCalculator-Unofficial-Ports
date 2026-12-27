/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Drill spin, head phase and heat state adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), client/gear/GearLook.java (spinFrame).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.itemmodel;

/**
 * Spin state of one drill holding entity. The numbers, acceleration and heat rates are the
 * constants of the original GearLook.spinFrame.
 */
public final class DrillSpinState {

    private static final float SPIN_MAX = 0.025F;
    private static final float ACCEL_ACTIVE = 1.00000005E-4F;
    private static final float ACCEL_IDLE = 4.1666666E-5F;
    private static final float HEAT_UP_PER_MS = 1.0F / 1500.0F;
    private static final float HEAT_DOWN_PER_MS = 1.0F / 2000.0F;

    public float phase;
    public float speed;
    public float heat;
    public long last;

    /** Advances by the wall clock delta (at most 100 ms) and returns frame 0..8. */
    public int update(long nowMillis, boolean active) {
        long delta = Math.min(100L, nowMillis - last);
        last = nowMillis;
        if (delta > 0L) {
            float accel = active ? ACCEL_ACTIVE : ACCEL_IDLE;
            speed = active ? Math.min(SPIN_MAX, speed + accel * (float) delta)
                : Math.max(0.0F, speed - accel * (float) delta);
            phase = (phase + speed * (float) delta) % 4.0F;
            heat = active ? Math.min(1.0F, heat + (float) delta * HEAT_UP_PER_MS)
                : Math.max(0.0F, heat - (float) delta * HEAT_DOWN_PER_MS);
        }
        if (speed <= 0.0F) {
            return 0;
        }
        return 1 + (int) phase + (heat > 0.6F ? 4 : 0);
    }

    /** Value of the original item property: frame / 8.0F. */
    public float property(long nowMillis, boolean active) {
        return update(nowMillis, active) / 8.0F;
    }
}
