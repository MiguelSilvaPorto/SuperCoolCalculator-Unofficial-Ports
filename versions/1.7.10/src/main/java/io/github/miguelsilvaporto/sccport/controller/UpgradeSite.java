package io.github.miguelsilvaporto.sccport.controller;

import java.util.Objects;

/**
 * One upgradeable block or cable-bus part, independent of the world. The key has the original's
 * form {@code dimension@blockPosLong@sideOrdinal} (or simply any stable key in tests).
 * Adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), NetworkUpgrade.Candidate/Site.
 */
public final class UpgradeSite {

    private final String key;
    private final UpgradeGroup group;
    private final ControllerTier from;
    private final double distance;
    private final String blockId;

    public UpgradeSite(String key, UpgradeGroup group, ControllerTier from, double distance, String blockId) {
        if (key == null || key.isEmpty()) {
            throw new IllegalArgumentException("key must not be empty");
        }
        if (group == null || from == null) {
            throw new IllegalArgumentException("group and from tier must not be null");
        }
        this.key = key;
        this.group = group;
        this.from = from;
        this.distance = distance;
        this.blockId = blockId == null ? "" : blockId;
    }

    public String key() {
        return key;
    }

    public UpgradeGroup group() {
        return group;
    }

    public ControllerTier from() {
        return from;
    }

    public double distance() {
        return distance;
    }

    public String blockId() {
        return blockId;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof UpgradeSite)) {
            return false;
        }
        return key.equals(((UpgradeSite) obj).key);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(key);
    }

    @Override
    public String toString() {
        return key + "(" + group.id() + "," + from.id() + ")";
    }
}
