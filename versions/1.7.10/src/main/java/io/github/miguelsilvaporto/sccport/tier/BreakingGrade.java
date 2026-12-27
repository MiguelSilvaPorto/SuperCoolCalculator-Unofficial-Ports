package io.github.miguelsilvaporto.sccport.tier;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;

/**
 * The Breaking Calculator's own ladder on top of {@link SccTier}. Taken from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), {@code de/scc/calculator/network/BreakingGrade.java}.
 * The original lets the server change blocks and ticks per tier; these are the built-in values.
 */
public enum BreakingGrade {

    BASIC(1, 0, 40),
    RED_DWARF(1, 1, 20),
    YELLOW_STAR(1, 2, 10),
    BLUE_GIANT(4, 3, 10),
    NEUTRON_STAR(8, 5, 10),
    SINGULARITY(16, 7, 10);

    private final int blocks;
    private final int bonusFortune;
    private final int ticksPerOperation;

    BreakingGrade(int blocks, int bonusFortune, int ticksPerOperation) {
        this.blocks = blocks;
        this.bonusFortune = bonusFortune;
        this.ticksPerOperation = ticksPerOperation;
    }

    public int blocks() {
        return blocks;
    }

    public int bonusFortune() {
        return bonusFortune;
    }

    public int ticksPerOperation() {
        return ticksPerOperation;
    }

    public int configuredBlocks() {
        return Math.max(
            1,
            ControllerConfig.get()
                .breakBlocks(ordinal()));
    }

    public int configuredTicks() {
        return Math.max(
            1,
            ControllerConfig.get()
                .breakTicks(ordinal()));
    }

    public double blocksPerSecond() {
        return configuredBlocks() * 20.0 / Math.max(1, configuredTicks());
    }

    public String blockName() {
        return this == BASIC ? "breaking_calculator" : "breaking_calculator_" + tier().id();
    }

    public SccTier tier() {
        return SccTier.values()[ordinal()];
    }

    public int color() {
        return tier().color();
    }

    public float step() {
        return (float) ordinal() / (values().length - 1);
    }

    public static BreakingGrade of(SccTier tier) {
        return tier == null ? null : values()[tier.ordinal()];
    }
}
