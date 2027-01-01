/*
 * Logic and values ported from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt for the original files.
 */
package io.github.miguelsilvaporto.sccport.transfer;

import io.github.miguelsilvaporto.sccport.tier.SccTier;

/**
 * Per-tier numbers of the Transfer Calculator, taken from SCC 1.7.3 {@code SccTier} and
 * {@code TransferCalculatorBlockEntity.batch()}. "Energy per tick" is only a number the block can
 * use later; the pure engine moves items.
 */
public enum TransferTier {

    BASIC("basic", 40, 1, 1000L),
    RED_DWARF("red_dwarf", 20, 2, 8000L),
    YELLOW_STAR("yellow_star", 10, 4, 64000L),
    BLUE_GIANT("blue_giant", 5, 8, 512000L),
    NEUTRON_STAR("neutron_star", 2, 16, 9007199254740991L),
    SINGULARITY("singularity", 1, 64, 9007199254740991L);

    public static final long UNLIMITED_ENERGY = 9007199254740991L;
    public static final int BASE_BATCH = 32;
    public static final int DEFAULT_WORMHOLE_CAP = 16384;

    private final String id;
    private final int ticksPerOperation;
    private final int parallelJobs;
    private final long energyPerTick;

    TransferTier(String id, int ticksPerOperation, int parallelJobs, long energyPerTick) {
        this.id = id;
        this.ticksPerOperation = ticksPerOperation;
        this.parallelJobs = parallelJobs;
        this.energyPerTick = energyPerTick;
    }

    public String id() {
        return id;
    }

    private SccTier portTier() {
        return SccTier.byId(id);
    }

    public int ticksPerOperation() {
        SccTier tier = portTier();
        return tier == null ? ticksPerOperation : tier.ticksPerOperation();
    }

    public int parallelJobs() {
        SccTier tier = portTier();
        return tier == null ? parallelJobs : tier.parallelJobs();
    }

    public long energyPerTick() {
        SccTier tier = portTier();
        return tier == null ? energyPerTick : tier.energyRate();
    }

    public int itemsPerPass() {
        return itemsPerPass(DEFAULT_WORMHOLE_CAP);
    }

    /**
     * Items one work call may move. All tiers use 32 * parallel jobs; Singularity uses the wormhole
     * cap instead, with the same floor of 32 as 1.7.3.
     */
    public int itemsPerPass(int wormholeCap) {
        if (this == SINGULARITY) {
            return Math.max(BASE_BATCH, wormholeCap);
        }
        return BASE_BATCH * parallelJobs();
    }

    /** Returns null for an unknown id so callers can keep their current tier. */
    public static TransferTier byId(String id) {
        if (id == null) {
            return null;
        }
        for (TransferTier tier : values()) {
            if (tier.id.equals(id)) {
                return tier;
            }
        }
        return null;
    }
}
