package io.github.miguelsilvaporto.sccport.tier;

/**
 * Limits of the six storage tiers. Taken from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * {@code de/scc/calculator/network/StorageTier.java}. The original lets a server config override
 * each value; the port starts with the built-in values and leaves the override for the config
 * task.
 */
public enum StorageTier {

    BASIC("basic", 4000L, 4, 4000, 1000000L, 64000L, 40000L, 5000L),
    RED_DWARF("red_dwarf", 16000L, 6, 8000, 4000000L, 256000L, 160000L, 20000L),
    YELLOW_STAR("yellow_star", 64000L, 8, 16000, 16000000L, 1000000L, 640000L, 80000L),
    BLUE_GIANT("blue_giant", 256000L, 10, 32000, 64000000L, 4000000L, 2560000L, 320000L),
    NEUTRON_STAR("neutron_star", 1000000L, 12, 64000, 256000000L, 16000000L, 10240000L, 1280000L),
    SINGULARITY("singularity", -1L, -1, -1, -1L, -1L, -1L, -1L);

    public static final int UNLIMITED = -1;

    public enum Kind {
        ITEM,
        FLUID,
        CHEMICAL,
        ENERGY,
        SOURCE,
        SOUL
    }

    private final String id;
    private final long items;
    private final int tanks;
    private final int perTank;
    private final long energy;
    private final long perChemicalTank;
    private final long source;
    private final long souls;

    StorageTier(String id, long items, int tanks, int perTank, long energy, long perChemicalTank, long source,
        long souls) {
        this.id = id;
        this.items = items;
        this.tanks = tanks;
        this.perTank = perTank;
        this.energy = energy;
        this.perChemicalTank = perChemicalTank;
        this.source = source;
        this.souls = souls;
    }

    public String id() {
        return id;
    }

    public long items() {
        return items;
    }

    public int tanks() {
        return tanks;
    }

    public int perTank() {
        return perTank;
    }

    public long energy() {
        return energy;
    }

    public long perChemicalTank() {
        return perChemicalTank;
    }

    public long source() {
        return source;
    }

    public long souls() {
        return souls;
    }

    public boolean unlimited(Kind kind) {
        switch (kind) {
            case ITEM:
                return items < 0L;
            case FLUID:
                return tanks < 0 || perTank < 0;
            case CHEMICAL:
                return tanks < 0 || perChemicalTank < 0L;
            case ENERGY:
                return energy < 0L;
            case SOURCE:
                return source < 0L;
            case SOUL:
                return souls < 0L;
            default:
                return false;
        }
    }

    /** Total capacity for the kind; -1 means unlimited, like the original {@code total}. */
    public long total(Kind kind) {
        if (unlimited(kind)) {
            return UNLIMITED;
        }
        switch (kind) {
            case ITEM:
                return items;
            case FLUID:
                return (long) tanks * perTank;
            case CHEMICAL:
                return safeTimes(tanks, perChemicalTank);
            case ENERGY:
                return energy;
            case SOURCE:
                return source;
            case SOUL:
                return souls;
            default:
                return 0L;
        }
    }

    private static long safeTimes(long left, long right) {
        return right != 0L && left > Long.MAX_VALUE / right ? Long.MAX_VALUE : left * right;
    }

    public StorageTier next() {
        StorageTier[] all = values();
        return ordinal() + 1 < all.length ? all[ordinal() + 1] : null;
    }

    /** Block name rule from the original: Basic has no suffix, every other tier appends its id. */
    public String blockName(String base) {
        return this == BASIC ? base : base + "_" + id;
    }

    public SccTier tier() {
        return SccTier.values()[ordinal()];
    }

    public static StorageTier matching(SccTier tier) {
        return tier == null ? null : values()[tier.ordinal()];
    }
}
