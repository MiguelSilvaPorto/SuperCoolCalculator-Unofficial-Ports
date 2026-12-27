/*
 * Energy inlet budget of the Transfer Calculator, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), TransferCalculatorBlockEntity.inlet and serverTick inletBudget/fedTicks; see
 * licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.transfer;

/**
 * Inlet state of the energy mode: each server tick it resets the budget to the tier's energy
 * rate, accepts RF/FE 1:1 into the network up to that budget, and keeps {@code fedTicks} at 40
 * after feeding so the calculator does not immediately push the same energy back through the
 * front face into the block in front.
 */
public final class TransferEnergyInlet {

    public static final int FED_TICKS = 40;

    private final TransferSettings settings;
    private TransferTier tier;
    private long budget;
    private int fedTicks;

    public TransferEnergyInlet(TransferSettings settings, TransferTier tier) {
        this.settings = settings == null ? new TransferSettings() : settings;
        this.tier = tier == null ? TransferTier.BASIC : tier;
    }

    /** Called once per server tick before work, mirroring serverTick's inletBudget reset. */
    public void beginTick() {
        budget = tier.energyPerTick();
        if (fedTicks > 0) {
            fedTicks--;
        }
    }

    public void reset() {
        budget = 0L;
        fedTicks = 0;
    }

    public void setTier(TransferTier tier) {
        if (tier != null) {
            this.tier = tier;
        }
    }

    public long budget() {
        return budget;
    }

    public int fedTicks() {
        return fedTicks;
    }

    public boolean fedRecently() {
        return fedTicks > 0;
    }

    /**
     * Accepts up to {@code maxReceive} RF/FE into the network, bounded by the remaining tick
     * budget. Simulation never consumes budget or sets fedTicks. Returns the amount accepted.
     */
    public int receive(TransferEnergy.Node network, int maxReceive, boolean simulate) {
        if (network == null || maxReceive <= 0 || !settings.energyMode()) {
            return 0;
        }
        long limit = Math.min((long) maxReceive, Math.max(0L, budget));
        if (limit <= 0L) {
            return 0;
        }
        long simulated;
        try {
            simulated = network.receive(limit, true);
        } catch (Throwable ignored) {
            return 0;
        }
        simulated = Math.min(limit, Math.max(0L, simulated));
        if (simulated <= 0L) {
            return 0;
        }
        if (simulate) {
            return (int) Math.min(Integer.MAX_VALUE, simulated);
        }
        long fed;
        try {
            fed = network.receive(simulated, false);
        } catch (Throwable ignored) {
            return 0;
        }
        fed = Math.min(simulated, Math.max(0L, fed));
        if (fed <= 0L) {
            return 0;
        }
        budget = Math.max(0L, budget - fed);
        fedTicks = FED_TICKS;
        return (int) Math.min(Integer.MAX_VALUE, fed);
    }
}
