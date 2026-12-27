/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Small item-model animation rules copied from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX):
 * SccClientEvents.ease, SccClientSetup wrench spin, GearLook.igniteStage and the bow pull property.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.itemmodel;

/** Pure item model property rules, testable without the client. */
public final class ItemModelRules {

    private ItemModelRules() {}

    /** One step of the terminal open animation: +-0.25 per client tick, clamped to 0..1. */
    public static float easeOpen(float current, boolean open) {
        float next = current + (open ? 0.25F : -0.25F);
        if (next < 0.0F) {
            return 0.0F;
        }
        if (next > 1.0F) {
            return 1.0F;
        }
        return next;
    }

    /** The scc:spin value of the wrench for a tick distance since the last use. */
    public static float wrenchSpin(long elapsedTicks) {
        if (elapsedTicks < 0L || elapsedTicks >= 12L) {
            return 0.0F;
        }
        switch ((int) (elapsedTicks / 3L)) {
            case 0:
                return 0.25F;
            case 1:
                return 0.5F;
            case 2:
                return 0.75F;
            default:
                return 0.0F;
        }
    }

    /** The scc:ignite value of the blade for milliseconds since it was drawn. */
    public static float igniteStage(long elapsedMillis) {
        if (elapsedMillis < 0L) {
            return 0.0F;
        }
        if (elapsedMillis < 90L) {
            return 1.0F;
        }
        if (elapsedMillis < 180L) {
            return 0.5F;
        }
        return 0.0F;
    }

    /** The scc:pull value of a bow: used ticks divided by its draw duration. */
    public static float bowPull(int usedTicks, int drawTicks) {
        if (usedTicks <= 0 || drawTicks <= 0) {
            return 0.0F;
        }
        return (float) usedTicks / (float) drawTicks;
    }
}
