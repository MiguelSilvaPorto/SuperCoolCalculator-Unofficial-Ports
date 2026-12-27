package io.github.miguelsilvaporto.sccport.controller;

import java.util.List;

/**
 * Energy state and bill of one Calculator Controller, ported from SCC 1.7.3
 * {@code CalculatorControllerBlockEntity} energy fields and bill (MIT, XxRonaldxX):
 *
 * <ul>
 * <li>a buffer (`capacity`, default 4,000,000 FE) accepts RF/FE 1:1 from outside (CoFH
 * {@code IEnergyReceiver.receiveEnergy(int, boolean)} shape) up to `transfer` per call;</li>
 * <li>every bill (20 ticks) the cost per tick (in hundredths of FE, {@link #costOf}) is
 * multiplied by 20, charged from the buffer, then from explicit batteries, then from other
 * controllers' buffers; three misses in a row make the controller offline;</li>
 * <li>when power mode is off the network is online and free;</li>
 * <li>a battery is only drained through an explicit {@link EnergySupply} such as
 * {@link BatteryPool} built by the player's choice; machines are never taken for batteries and
 * never drained.</li>
 * </ul>
 *
 * <p>
 * No CoFH class is referenced so the engine builds without the optional RF API; the tile
 * entity exposes the same receiveEnergy/getEnergyStored/getMaxEnergyStored methods 1:1.
 */
public final class ControllerEnergy {

    public static final long BILL_TICKS = 20L;
    public static final int MISS_LIMIT = 3;

    /** Narrow supply seam of the bill: draws only from chosen batteries. */
    public interface EnergySupply {

        long drawBattery(long amount, boolean simulate);

        default void giveBack(long amount) {}
    }

    /** Result of one bill, for the window and for tests. */
    public static final class BillResult {

        public static final BillResult EMPTY = new BillResult(false, 0L, 0L, 0L, 0L, 0L, 0L, true, 0, false);

        private final boolean powerEnabled;
        private final long charge;
        private final long paid;
        private final long fromBuffer;
        private final long fromSupply;
        private final long fromControllers;
        private final long refilled;
        private final boolean online;
        private final int misses;
        private final boolean offlineNow;

        private BillResult(boolean powerEnabled, long charge, long paid, long fromBuffer, long fromSupply,
            long fromControllers, long refilled, boolean online, int misses, boolean offlineNow) {
            this.powerEnabled = powerEnabled;
            this.charge = charge;
            this.paid = paid;
            this.fromBuffer = fromBuffer;
            this.fromSupply = fromSupply;
            this.fromControllers = fromControllers;
            this.refilled = refilled;
            this.online = online;
            this.misses = misses;
            this.offlineNow = offlineNow;
        }

        public boolean powerEnabled() {
            return powerEnabled;
        }

        /** FE due for the last second (cost * 20 / 100). */
        public long charge() {
            return charge;
        }

        /** FE actually paid. */
        public long paid() {
            return paid;
        }

        public long shortfall() {
            return Math.max(0L, charge - paid);
        }

        public long fromBuffer() {
            return fromBuffer;
        }

        public long fromSupply() {
            return fromSupply;
        }

        public long fromControllers() {
            return fromControllers;
        }

        public long refilled() {
            return refilled;
        }

        public boolean online() {
            return online;
        }

        public int misses() {
            return misses;
        }

        /** True on the bill where the third miss turned the controller off. */
        public boolean offlineNow() {
            return offlineNow;
        }
    }

    private int capacity;
    private int transfer;
    private int powerFactor;
    private boolean powerEnabled;

    private long stored;
    private long carry;
    private int misses;
    private boolean online = true;
    private long ratePerTickHundredths;
    private long totalInput;
    private long totalConsumed;
    private long lastRefill;
    private BillResult lastBill = BillResult.EMPTY;

    public ControllerEnergy() {
        this(new ControllerConfig());
    }

    public ControllerEnergy(ControllerConfig config) {
        this.capacity = ControllerConfig.DEFAULT_CONTROLLER_CAPACITY;
        this.transfer = ControllerConfig.DEFAULT_CONTROLLER_TRANSFER;
        this.powerFactor = ControllerConfig.DEFAULT_POWER_FACTOR;
        this.powerEnabled = ControllerConfig.DEFAULT_POWER;
        applyConfig(config == null ? new ControllerConfig() : config);
    }

    public void applyConfig(ControllerConfig config) {
        if (config == null) {
            return;
        }
        setCapacity(config.controllerCapacity());
        setTransfer(config.controllerTransfer());
        setPowerFactor(config.powerFactor());
        setPowerEnabled(config.power());
    }

    public int capacity() {
        return capacity;
    }

    public void setCapacity(int value) {
        capacity = Math
            .max(ControllerConfig.MIN_CONTROLLER_CAPACITY, Math.min(ControllerConfig.MAX_CONTROLLER_CAPACITY, value));
        if (stored > capacity) {
            stored = capacity;
        }
    }

    public int transfer() {
        return transfer;
    }

    public void setTransfer(int value) {
        transfer = Math
            .max(ControllerConfig.MIN_CONTROLLER_TRANSFER, Math.min(ControllerConfig.MAX_CONTROLLER_TRANSFER, value));
    }

    public int powerFactor() {
        return powerFactor;
    }

    public void setPowerFactor(int value) {
        powerFactor = Math.max(ControllerConfig.MIN_POWER_FACTOR, Math.min(ControllerConfig.MAX_POWER_FACTOR, value));
    }

    public boolean powerEnabled() {
        return powerEnabled;
    }

    public void setPowerEnabled(boolean value) {
        if (!value) {
            online = true;
            misses = 0;
            carry = 0L;
        }
        powerEnabled = value;
    }

    public long stored() {
        return stored;
    }

    public void setStored(long value) {
        stored = Math.max(0L, Math.min(capacity, value));
    }

    public long room() {
        return Math.max(0L, capacity - stored);
    }

    /** Effective online state: always true while power mode is off (original {@code online()}). */
    public boolean isOnline() {
        return !powerEnabled || online;
    }

    /** True when the controller went offline after three missed bills (ignores power off). */
    public boolean isPowerOffline() {
        return powerEnabled && !online;
    }

    public int misses() {
        return misses;
    }

    public long totalInput() {
        return totalInput;
    }

    public long totalConsumed() {
        return totalConsumed;
    }

    public long lastRefill() {
        return lastRefill;
    }

    public long ratePerTickHundredths() {
        return ratePerTickHundredths;
    }

    public BillResult lastBill() {
        return lastBill;
    }

    /** Cost of one block per tick in hundredths of FE: raw * factor / 100 (original SccPower.costOf). */
    public static long costOf(int rawCost, int powerFactor) {
        if (rawCost <= 0) {
            return 0L;
        }
        long factor = Math.max(0, powerFactor);
        return Math.max(0L, ((long) rawCost * factor) / 100L);
    }

    /**
     * RF/FE input, one to one. Returns accepted FE; clamped by the transfer limit and free room.
     * Same shape as CoFH 1.7.10 {@code IEnergyReceiver.receiveEnergy(maxReceive, simulate)}.
     */
    public int receiveEnergy(int maxReceive, boolean simulate) {
        if (maxReceive <= 0) {
            return 0;
        }
        long limit = Math.min((long) transfer, room());
        int accepted = (int) Math.min((long) maxReceive, limit);
        if (accepted <= 0) {
            return 0;
        }
        if (!simulate) {
            stored += accepted;
            totalInput += accepted;
        }
        return accepted;
    }

    /** Internal network acceptance: same as receiveEnergy (original {@code Buffer.receiveInternal}). */
    public int receiveInternal(int amount, boolean simulate) {
        return receiveEnergy(amount, simulate);
    }

    /** Direct buffer fill without the transfer clamp, used after a bill from network supply. */
    public long refill(long amount) {
        if (amount <= 0L) {
            return 0L;
        }
        long accepted = Math.min(amount, room());
        stored += accepted;
        return accepted;
    }

    public long consume(long amount) {
        if (amount <= 0L) {
            return 0L;
        }
        long taken = Math.min(amount, stored);
        stored -= taken;
        totalConsumed += taken;
        return taken;
    }

    /** Original {@code spareEnergy}: keeps 10 % of the buffer or one second of draw as reserve. */
    public long spareEnergy(long wanted, boolean simulate) {
        if (wanted <= 0L) {
            return 0L;
        }
        long reserve = Math.max(capacity / 10L, ratePerTickHundredths * 20L / 100L);
        long available = Math.max(0L, stored - reserve);
        long canGive = Math.min(Math.min(wanted, available), Integer.MAX_VALUE);
        if (canGive <= 0L) {
            return 0L;
        }
        if (!simulate) {
            stored -= canGive;
            totalConsumed += canGive;
        }
        return canGive;
    }

    public int getEnergyStored() {
        return (int) Math.min(Integer.MAX_VALUE, stored);
    }

    public int getMaxEnergyStored() {
        return capacity;
    }

    /** A controller buffer never outputs through RF extraction; the network uses spareEnergy. */
    public int extractEnergy(int maxExtract, boolean simulate) {
        return 0;
    }

    public boolean canConnectEnergy() {
        return true;
    }

    /**
     * Bills one second of network draw. {@code ratePerTickHundredths} is the summed cost per
     * tick in hundredths of FE (after the power factor). {@code supply} may be null and is
     * expected to be a {@link BatteryPool} or another explicit battery list; other controllers'
     * buffers help out when present, as in the original.
     */
    public BillResult bill(long ratePerTickHundredths, EnergySupply supply, List<ControllerEnergy> otherControllers) {
        this.ratePerTickHundredths = Math.max(0L, ratePerTickHundredths);
        if (!powerEnabled) {
            online = true;
            misses = 0;
            carry = 0L;
            lastBill = new BillResult(false, 0L, 0L, 0L, 0L, 0L, 0L, true, 0, false);
            return lastBill;
        }
        carry += this.ratePerTickHundredths * BILL_TICKS;
        long charge = Math.min(Integer.MAX_VALUE, carry / 100L);
        if (charge <= 0L) {
            online = true;
            misses = 0;
            lastRefill = refillFromSupply(supply);
            lastBill = new BillResult(true, 0L, 0L, 0L, 0L, 0L, lastRefill, online, 0, false);
            return lastBill;
        }
        long paid = consume(charge);
        long fromBuffer = paid;
        long fromSupply = 0L;
        long fromControllers = 0L;
        if (paid < charge && supply != null) {
            long drawn = supply.drawBattery(charge - paid, false);
            if (drawn < 0L) {
                drawn = 0L;
            }
            if (drawn > charge - paid) {
                drawn = charge - paid;
            }
            fromSupply = drawn;
            paid += drawn;
        }
        if (paid < charge && otherControllers != null) {
            for (ControllerEnergy other : otherControllers) {
                if (paid >= charge) {
                    break;
                }
                if (other == null || other == this) {
                    continue;
                }
                long taken = other.consume(charge - paid);
                fromControllers += taken;
                paid += taken;
            }
        }
        boolean offlineNow = false;
        if (paid >= charge) {
            carry -= paid * 100L;
            online = true;
            misses = 0;
        } else {
            carry = Math.min(carry - paid * 100L, this.ratePerTickHundredths * BILL_TICKS * MISS_LIMIT);
            misses++;
            if (misses >= MISS_LIMIT) {
                if (online) {
                    offlineNow = true;
                }
                online = false;
            }
        }
        lastRefill = refillFromSupply(supply);
        lastBill = new BillResult(
            true,
            charge,
            paid,
            fromBuffer,
            fromSupply,
            fromControllers,
            lastRefill,
            online,
            misses,
            offlineNow);
        return lastBill;
    }

    private long refillFromSupply(EnergySupply supply) {
        long space = room();
        if (space <= 0L || supply == null) {
            lastRefill = 0L;
            return 0L;
        }
        long limit = Math.min(space, (long) transfer * BILL_TICKS);
        long drawn = supply.drawBattery(limit, false);
        if (drawn <= 0L) {
            lastRefill = 0L;
            return 0L;
        }
        if (drawn > limit) {
            drawn = limit;
        }
        long accepted = refill(drawn);
        if (accepted < drawn) {
            supply.giveBack(drawn - accepted);
        }
        lastRefill = accepted;
        return accepted;
    }
}
