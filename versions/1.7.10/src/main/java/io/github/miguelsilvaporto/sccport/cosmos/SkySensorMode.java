/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Mode list of the Sky Sensor from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * cosmos/SkySensorBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.Locale;

/** The nine sky events a Sensor can watch. */
public enum SkySensorMode {

    CONJUNCTION(false),
    STAR_ABOVE(true),
    STAR_PEAK(true),
    METEOR(false),
    SHOWER(false),
    NIGHT(false),
    DAY(false),
    NEW_MOON(false),
    HARVEST(true);

    public final boolean usesStar;

    SkySensorMode(boolean usesStar) {
        this.usesStar = usesStar;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static SkySensorMode byId(int index) {
        SkySensorMode[] all = values();
        return all[Math.floorMod(index, all.length)];
    }
}
