/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Destination data adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/WormholeTravel.java (Destination).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole;

/** One gate in the destination list, with its price and distance from the departure point. */
public final class WormholeDestination {

    private final int dimension;
    private final int x;
    private final int y;
    private final int z;
    private final String label;
    private final long cost;
    private final int distance;

    public WormholeDestination(int dimension, int x, int y, int z, String label, long cost, int distance) {
        this.dimension = dimension;
        this.x = x;
        this.y = y;
        this.z = z;
        this.label = label == null ? "" : label;
        this.cost = Math.max(0L, cost);
        this.distance = distance;
    }

    public int dimension() {
        return dimension;
    }

    public int x() {
        return x;
    }

    public int y() {
        return y;
    }

    public int z() {
        return z;
    }

    public String label() {
        return label;
    }

    public long cost() {
        return cost;
    }

    public int distance() {
        return distance;
    }

    public boolean isAt(int dim, int px, int py, int pz) {
        return dimension == dim && x == px && y == py && z == pz;
    }

    @Override
    public String toString() {
        return dimension + "@" + x + "," + y + "," + z;
    }
}
