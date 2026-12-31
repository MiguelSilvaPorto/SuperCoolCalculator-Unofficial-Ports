package io.github.miguelsilvaporto.sccport.tier;

import java.util.Locale;

/**
 * The six steps of the star ladder. Values, order, colours and aliases are taken from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), {@code de/scc/calculator/network/SccTier.java} and
 * {@code x/data/scc/scc_balance/tier/*.json}.
 */
public enum SccTier {

    BASIC("basic", 40, 1, 1000L, 0, 0x8a95a8),
    RED_DWARF("red_dwarf", 20, 2, 8000L, 16, 0xd2483a),
    YELLOW_STAR("yellow_star", 10, 4, 64000L, 32, 0xf0be2c),
    BLUE_GIANT("blue_giant", 5, 8, 512000L, 64, 0x3f7df2),
    NEUTRON_STAR("neutron_star", 2, 16, 0L, 128, 0xd8eaf6),
    SINGULARITY("singularity", 1, 64, 0L, 256, 0xffae58);

    /** The effective rate for "0 = unlimited" in the original ({@code TierValues.energyRate}). */
    public static final long UNLIMITED_ENERGY_RATE = 9007199254740991L;

    private final String id;
    private final int builtInTicksPerOperation;
    private final int builtInParallelJobs;
    private final long builtInEnergyPerTick;
    private final int builtInRangeBonus;
    private final int color;
    private volatile int ticksPerOperation;
    private volatile int parallelJobs;
    private volatile long energyPerTick;
    private volatile int rangeBonus;

    SccTier(String id, int ticksPerOperation, int parallelJobs, long energyPerTick, int rangeBonus, int color) {
        this.id = id;
        this.builtInTicksPerOperation = ticksPerOperation;
        this.builtInParallelJobs = parallelJobs;
        this.builtInEnergyPerTick = energyPerTick;
        this.builtInRangeBonus = rangeBonus;
        this.color = color;
        this.ticksPerOperation = ticksPerOperation;
        this.parallelJobs = parallelJobs;
        this.energyPerTick = energyPerTick;
        this.rangeBonus = rangeBonus;
    }

    /**
     * Applies the server settings the same way original {@code SccBalance.withConfig} did:
     * positive ticks/jobs and non-negative energy/range override the tier, anything else keeps
     * the built-in value. Running machines read these fields every tick, so changes apply at once.
     */
    public void applyBalance(long ticks, long jobs, long energy, long range) {
        ticksPerOperation = ticks > 0L ? (int) Math.min(72000L, ticks) : builtInTicksPerOperation;
        parallelJobs = jobs > 0L ? (int) Math.min(4096L, jobs) : builtInParallelJobs;
        energyPerTick = energy >= 0L ? Math.min(UNLIMITED_ENERGY_RATE, energy) : builtInEnergyPerTick;
        rangeBonus = range >= 0L ? (int) Math.min(1000000L, range) : builtInRangeBonus;
    }

    /** Restores the values from the mod's balance table. */
    public void resetBalance() {
        applyBalance(-1L, -1L, -1L, -1L);
    }

    public String id() {
        return id;
    }

    public int ticksPerOperation() {
        return ticksPerOperation;
    }

    public int parallelJobs() {
        return parallelJobs;
    }

    /** Raw balance value; 0 means unlimited (see {@link #energyRate()}). */
    public long energyPerTick() {
        return energyPerTick;
    }

    /**
     * Effective rate as returned by the original {@code SccTier.energyRate}: a non-positive
     * balance value becomes the largest safe long-ish value used for unlimited.
     */
    public long energyRate() {
        return energyPerTick <= 0L ? UNLIMITED_ENERGY_RATE : energyPerTick;
    }

    public int rangeBonus() {
        return rangeBonus;
    }

    public int color() {
        return color;
    }

    public float step() {
        return (float) ordinal() / (values().length - 1);
    }

    public boolean isSingularity() {
        return this == SINGULARITY;
    }

    public SccTier next() {
        SccTier[] all = values();
        return ordinal() + 1 < all.length ? all[ordinal() + 1] : null;
    }

    /**
     * The aliases accepted by the original {@code SccTier.byId}. They were used by old balance
     * files and command strings, not by item ids (which always use {@link #id()}).
     */
    public static SccTier byId(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        for (SccTier tier : values()) {
            if (tier.id.equals(value) || tier.name()
                .equalsIgnoreCase(value)) {
                return tier;
            }
        }
        switch (value.toLowerCase(Locale.ROOT)) {
            case "iron":
                return RED_DWARF;
            case "gold":
                return YELLOW_STAR;
            case "diamond":
                return BLUE_GIANT;
            case "netherite":
                return NEUTRON_STAR;
            case "infinite":
            case "allthemodium":
            case "vibranium":
            case "unobtainium":
                return SINGULARITY;
            default:
                return null;
        }
    }
}
