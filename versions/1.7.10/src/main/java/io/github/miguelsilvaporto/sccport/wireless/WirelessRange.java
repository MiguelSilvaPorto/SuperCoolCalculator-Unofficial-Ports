/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Range rules of the Network Antenna and Wireless Transmitter adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), network/NetworkAntennaBlockEntity.java,
 * WirelessTransmitterBlockEntity.java and SccPower.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wireless;

import net.minecraft.nbt.NBTTagCompound;

/** Shared wireless range, upgrade and power-cost rules for antennas and transmitters. */
public final class WirelessRange {

    public static final int BASE_RANGE = 32;
    public static final int RANGE_PER_UPGRADE = 32;
    public static final int MAX_RANGE_UPGRADES = 8;
    public static final int BASE_COST_HUNDREDTHS = 200;
    public static final int REACH_PER_RANGE = 400;
    public static final int REACH_INFINITE = 4000;
    public static final int REACH_DIMENSIONAL = 9600;

    private int rangeUpgrades;
    private boolean infinite;
    private boolean dimensional;

    public int rangeUpgrades() {
        return rangeUpgrades;
    }

    public boolean infinite() {
        return infinite;
    }

    public boolean dimensional() {
        return dimensional;
    }

    public int range() {
        return BASE_RANGE + rangeUpgrades * RANGE_PER_UPGRADE;
    }

    public boolean addRangeUpgrade() {
        if (rangeUpgrades >= MAX_RANGE_UPGRADES) {
            return false;
        }
        rangeUpgrades++;
        return true;
    }

    public boolean addInfiniteUpgrade() {
        if (infinite) {
            return false;
        }
        infinite = true;
        return true;
    }

    public boolean addDimensionalUpgrade() {
        if (dimensional) {
            return false;
        }
        dimensional = true;
        return true;
    }

    public int takeRangeUpgrades() {
        int taken = rangeUpgrades;
        rangeUpgrades = 0;
        return taken;
    }

    public boolean takeInfiniteUpgrade() {
        if (!infinite) {
            return false;
        }
        infinite = false;
        return true;
    }

    public boolean takeDimensionalUpgrade() {
        if (!dimensional) {
            return false;
        }
        dimensional = false;
        return true;
    }

    /**
     * True when this device at {@code source} reaches a target in {@code targetDim}.
     * Dimensional wins over infinite; wrong dimensions never match without it; infinite means
     * the whole own dimension; otherwise the radius is {@link #range()} blocks.
     */
    public boolean reaches(int sourceDim, double sourceX, double sourceY, double sourceZ, int targetDim, double targetX,
        double targetY, double targetZ) {
        if (dimensional) {
            return true;
        }
        if (sourceDim != targetDim) {
            return false;
        }
        if (infinite) {
            return true;
        }
        double dx = sourceX - targetX;
        double dy = sourceY - targetY;
        double dz = sourceZ - targetZ;
        double limit = range();
        return dx * dx + dy * dy + dz * dz <= limit * limit;
    }

    /** Reach cost in hundredths of FE per tick, as in SccPower.reachCost. */
    public int reachCostHundredths() {
        if (dimensional) {
            return REACH_DIMENSIONAL;
        }
        if (infinite) {
            return REACH_INFINITE;
        }
        return Math.max(0, rangeUpgrades) * REACH_PER_RANGE;
    }

    /** Raw power cost in hundredths of FE per tick (base 200 + reach cost). */
    public int powerCostHundredths() {
        return BASE_COST_HUNDREDTHS + reachCostHundredths();
    }

    public void writeToNBT(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        tag.setInteger("range", rangeUpgrades);
        tag.setBoolean("infinite", infinite);
        tag.setBoolean("dimensional", dimensional);
    }

    public void readFromNBT(NBTTagCompound tag) {
        if (tag == null) {
            rangeUpgrades = 0;
            infinite = false;
            dimensional = false;
            return;
        }
        rangeUpgrades = Math.max(0, Math.min(MAX_RANGE_UPGRADES, tag.getInteger("range")));
        infinite = tag.getBoolean("infinite");
        dimensional = tag.getBoolean("dimensional");
    }
}
