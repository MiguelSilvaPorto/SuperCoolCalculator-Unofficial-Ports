package io.github.miguelsilvaporto.sccport.controller;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Groups of upgradeable blocks in the original priority order; see
 * {@code NetworkUpgrade.Group} of Super Cool Calculator 1.7.3 (MIT, XxRonaldxX).
 */
public enum UpgradeGroup {

    PROCESSING("processing"),
    ADVANCED("advanced"),
    CUSTOM("custom"),
    CRAFTER("crafter"),
    TRANSFER("transfer"),
    BREAKING("breaking"),
    DISTRIBUTOR("distributor"),
    ITEM_STORAGE("item_storage"),
    FLUID_STORAGE("fluid_storage"),
    OTHER_STORAGE("other_storage"),
    OTHER("other");

    private final String id;

    UpgradeGroup(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public static UpgradeGroup byId(String id) {
        if (id == null) {
            return null;
        }
        for (UpgradeGroup group : values()) {
            if (group.id.equals(id)) {
                return group;
            }
        }
        return null;
    }

    /** All groups, in enum (default priority) order. */
    public static List<UpgradeGroup> defaults() {
        List<UpgradeGroup> result = new ArrayList<UpgradeGroup>();
        Collections.addAll(result, values());
        return result;
    }
}
