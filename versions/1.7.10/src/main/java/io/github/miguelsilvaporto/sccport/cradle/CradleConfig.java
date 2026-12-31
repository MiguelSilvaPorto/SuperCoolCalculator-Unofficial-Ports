/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Cradle settings live with the controller settings of the port so /scc and the config file
 * keep working; names and defaults are the original SccServerConfig values.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;

/** Accessors to the Stellar Cradle server settings. */
public final class CradleConfig {

    private CradleConfig() {}

    public static boolean power() {
        return ControllerConfig.get()
            .power();
    }

    public static int speed() {
        return Math.max(
            1,
            ControllerConfig.get()
                .cradleSpeed());
    }

    public static int range() {
        return Math.max(
            0,
            ControllerConfig.get()
                .cradleRange());
    }

    public static int holeMerges() {
        return Math.max(
            0,
            ControllerConfig.get()
                .cradleHoleMerges());
    }

    public static int holeMergeBonus() {
        return Math.max(
            0,
            ControllerConfig.get()
                .cradleHoleMergeBonus());
    }

    public static int foodPerChronon() {
        return Math.max(
            0,
            ControllerConfig.get()
                .cradleFoodPerChronon());
    }

    public static boolean blast() {
        return ControllerConfig.get()
            .cradleBlast();
    }
}
