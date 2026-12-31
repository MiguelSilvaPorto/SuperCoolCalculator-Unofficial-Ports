package io.github.miguelsilvaporto.sccport.controller;

import java.util.Locale;

import io.github.miguelsilvaporto.sccport.tier.SccTier;

/**
 * The six star tiers of SCC 1.7.3, in the original order and with the original ids and colours.
 * Adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), de/scc/calculator/network/SccTier.
 *
 * <p>
 * This is the controller package's own copy so that the engine compiles and is tested without
 * the tier package of the other agent; {@code controller-join.md} maps the ids to that package.
 */
public enum ControllerTier {

    BASIC("basic", 9082280, 0),
    RED_DWARF("red_dwarf", 13781050, 16),
    YELLOW_STAR("yellow_star", 15777324, 32),
    BLUE_GIANT("blue_giant", 4161010, 64),
    NEUTRON_STAR("neutron_star", 14215926, 128),
    SINGULARITY("singularity", 16756312, 256);

    private final String id;
    private final int colour;
    private final int rangeBonus;

    ControllerTier(String id, int colour, int rangeBonus) {
        this.id = id;
        this.colour = colour;
        this.rangeBonus = rangeBonus;
    }

    public String id() {
        return id;
    }

    public int colour() {
        return colour;
    }

    public int rangeBonus() {
        SccTier tier = SccTier.byId(id);
        return tier == null ? rangeBonus : tier.rangeBonus();
    }

    public float step() {
        return (float) ordinal() / (values().length - 1);
    }

    public ControllerTier next() {
        ControllerTier[] all = values();
        return ordinal() + 1 < all.length ? all[ordinal() + 1] : null;
    }

    public static ControllerTier byId(String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        String lower = id.toLowerCase(Locale.ROOT);
        for (ControllerTier tier : values()) {
            if (tier.id.equals(lower)) {
                return tier;
            }
        }
        return null;
    }
}
