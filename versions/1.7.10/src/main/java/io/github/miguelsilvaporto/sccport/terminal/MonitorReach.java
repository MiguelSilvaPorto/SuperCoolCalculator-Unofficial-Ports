/*
 * Part of Super Cool Calculator (Unofficial Port).
 * View distance of the monitor renderer in Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/StorageMonitorRenderer.java / CalculatorMonitorRenderer.java (getViewDistance() == 32).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

/** Remote visibility rule for monitor screen updates. */
public final class MonitorReach {

    public static final double VIEW_DISTANCE = 32.0D;
    public static final double VIEW_DISTANCE_SQR = VIEW_DISTANCE * VIEW_DISTANCE;

    private MonitorReach() {}

    public static boolean canSee(int x, int y, int z, double px, double py, double pz) {
        double dx = px - (x + 0.5D);
        double dy = py - (y + 0.5D);
        double dz = pz - (z + 0.5D);
        return dx * dx + dy * dy + dz * dz <= VIEW_DISTANCE_SQR;
    }
}
