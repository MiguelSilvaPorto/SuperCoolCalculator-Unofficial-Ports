/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Power groups and generation sources, as in SCC 1.7.3's SccPowerGrid.
 */
package io.github.miguelsilvaporto.sccport.controller;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Group ids, order and colours used by the controller power tab and load shedding. */
public final class PowerGroups {

    public static final String CABLES = "cables";
    public static final String STORAGE = "storage";
    public static final String TERMINALS = "terminals";
    public static final String WIRELESS = "wireless";
    public static final String LOGISTICS = "logistics";
    public static final String OTHER = "other";
    public static final String HARVESTERS = "harvesters";
    public static final String DISTRIBUTOR = "distributor";
    public static final String CHARGING = "charging";
    public static final String EXPORT = "export";
    public static final String FORGE = "forge";
    public static final String ACCELERATORS = "accelerators";
    public static final String MACHINES = "machines";
    public static final String CRAFTERS = "crafters";
    public static final String DEFENSE = "defense";

    public static final String SRC_CONTROLLER = "controller";
    public static final String SRC_TRANSFER = "transfer";
    public static final String SRC_OTHER = "other";
    public static final String SRC_CRADLE = "stellar_cradle";
    public static final String SRC_PHOTONS = "photons";

    public static final class Group {

        private final String id;
        private final boolean sheddable;
        private final int rank;
        private final int colour;

        private Group(String id, boolean sheddable, int rank, int colour) {
            this.id = id;
            this.sheddable = sheddable;
            this.rank = rank;
            this.colour = colour;
        }

        public String id() {
            return id;
        }

        public boolean sheddable() {
            return sheddable;
        }

        public int rank() {
            return rank;
        }

        public int colour() {
            return colour;
        }
    }

    public static final class Source {

        private final String id;
        private final int colour;

        private Source(String id, int colour) {
            this.id = id;
            this.colour = colour;
        }

        public String id() {
            return id;
        }

        public int colour() {
            return colour;
        }
    }

    private static final Map<String, Group> GROUPS = new LinkedHashMap<String, Group>();
    private static final Map<String, Source> SOURCES = new LinkedHashMap<String, Source>();
    private static final List<String> DEFAULT_ORDER;

    static {
        group(CABLES, false, 0, 0xFF9BE066);
        group(STORAGE, false, 0, 0xFF9B7DFF);
        group(TERMINALS, false, 0, 0xFF7FD4FF);
        group(WIRELESS, false, 0, 0xFF7FE0A0);
        group(LOGISTICS, false, 0, 0xFFD6A85A);
        group(OTHER, false, 0, 0xFF93B1C4);
        group(HARVESTERS, true, 10, 0xFFFFD27A);
        group(DISTRIBUTOR, true, 20, 0xFFFFB34D);
        group(CHARGING, true, 30, 0xFFFFCC2A);
        group(EXPORT, true, 35, 0xFFA4E85A);
        group(FORGE, true, 40, 0xFFF6A13A);
        group(ACCELERATORS, true, 50, 0xFF9AE6FF);
        group(MACHINES, true, 60, 0xFFFF8A2A);
        group(CRAFTERS, true, 70, 0xFF9B99C0);
        group(DEFENSE, false, 0, 0xFFE05A5A);

        source(SRC_CONTROLLER, 0xFFA7D4FF);
        source(SRC_TRANSFER, 0xFFA4E85A);
        source(SRC_OTHER, 0xFF93B1C4);
        source(SRC_CRADLE, 0xFFFFAE58);
        source(SRC_PHOTONS, 0xFFFFE07A);

        List<String> order = new ArrayList<String>();
        for (Group group : GROUPS.values()) {
            if (group.sheddable()) {
                order.add(group.id());
            }
        }
        // Already in insertion order by rank for the default groups, but sort defensively.
        Collections.sort(
            order,
            (a, b) -> Integer.compare(
                GROUPS.get(a)
                    .rank(),
                GROUPS.get(b)
                    .rank()));
        DEFAULT_ORDER = Collections.unmodifiableList(order);
    }

    private PowerGroups() {}

    private static void group(String id, boolean sheddable, int rank, int colour) {
        GROUPS.put(id, new Group(id, sheddable, rank, colour));
    }

    private static void source(String id, int colour) {
        SOURCES.put(id, new Source(id, colour));
    }

    public static Group groupById(String id) {
        return id == null ? null : GROUPS.get(id);
    }

    public static boolean isSheddable(String id) {
        Group group = groupById(id);
        return group != null && group.sheddable();
    }

    public static int groupColour(String id) {
        Group group = groupById(id);
        if (group != null) {
            return group.colour();
        }
        return 0xFF93B1C4;
    }

    public static List<String> defaultOrder() {
        return DEFAULT_ORDER;
    }

    public static Source sourceById(String id) {
        if (id == null) {
            return new Source(SRC_OTHER, 0xFF93B1C4);
        }
        Source source = SOURCES.get(id);
        if (source != null) {
            return source;
        }
        if (id.startsWith("transfer@") || id.startsWith("transfer#")) {
            int offset = Math.floorMod(id.hashCode(), 7) * 14 - 42;
            int r = clamp(155 + offset);
            int g = clamp(224 + offset / 2);
            int b = clamp(138 + offset);
            return new Source(id, 0xFF000000 | (r << 16) | (g << 8) | b);
        }
        int mixed = id.hashCode() & 0x1F1F1F;
        return new Source(id, 0xFF000000 | 0x606060 | mixed);
    }

    public static int sourceColour(String id) {
        return sourceById(id).colour();
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(255, value));
    }
}
