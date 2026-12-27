/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Pure Energizing Socket state machine adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * compat/powah/EnergizingSocketBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.tools;

import net.minecraft.item.ItemStack;

/** Testable socket energy/state rules with no Minecraft world dependency. */
public final class SocketState {

    public static final int SLOTS = 8;
    public static final int WARMUP = 20;
    public static final int STATE_NO_RODS = 0;
    public static final int STATE_NO_TARGET = 1;
    public static final int STATE_IDLE = 2;
    public static final int STATE_NO_POWER = 3;
    public static final int STATE_WARMUP = 4;
    public static final int STATE_CHARGING = 5;
    public static final int BEAM_HOLD = 10;

    private long energy;
    private long capacity;
    private long rate;
    private int rodCount;
    private int warm;
    private int state = STATE_NO_RODS;
    private boolean beaming;
    private int beamHold;

    public long energy() {
        return energy;
    }

    public long capacity() {
        return capacity;
    }

    public long rate() {
        return rate;
    }

    public int rodCount() {
        return rodCount;
    }

    public int warm() {
        return warm;
    }

    public int state() {
        return state;
    }

    public boolean beaming() {
        return beaming;
    }

    public int beamHold() {
        return beamHold;
    }

    public void recompute(ItemStack[] rods) {
        long totalRate = 0L;
        long totalCapacity = 0L;
        int count = 0;
        if (rods != null) {
            for (ItemStack stack : rods) {
                if (!SocketRods.isRod(stack)) {
                    continue;
                }
                count++;
                totalCapacity = saturatedAdd(totalCapacity, SocketRods.capacity(stack));
                totalRate = saturatedAdd(totalRate, SocketRods.rate(stack));
            }
        }
        rate = totalRate;
        capacity = totalCapacity;
        rodCount = count;
        if (energy > capacity) {
            energy = capacity;
        }
    }

    /** Restores persisted/synced values; used by NBT loading and description packets. */
    public void restore(long energy, int warm, int state, boolean beaming, long rate, long capacity, int rodCount) {
        this.energy = Math.max(0L, energy);
        this.warm = Math.max(0, Math.min(WARMUP, warm));
        this.state = Math.max(STATE_NO_RODS, Math.min(STATE_CHARGING, state));
        this.rate = Math.max(0L, rate);
        this.capacity = Math.max(0L, capacity);
        this.rodCount = Math.max(0, Math.min(SLOTS, rodCount));
        this.beaming = beaming;
        this.beamHold = beaming ? BEAM_HOLD : 0;
        if (this.energy > this.capacity) {
            this.energy = this.capacity;
        }
    }

    /** Direct configuration for pure tests without CoFH items. */
    public void configure(long rate, long capacity, int rodCount) {
        this.rate = Math.max(0L, rate);
        this.capacity = Math.max(0L, capacity);
        this.rodCount = Math.max(0, Math.min(SLOTS, rodCount));
        if (this.energy > this.capacity) {
            this.energy = this.capacity;
        }
    }

    public int receiveExternal(int maxReceive, boolean simulate) {
        long accepted = acceptedInput(maxReceive);
        if (!simulate && accepted > 0L) {
            energy += accepted;
        }
        return (int) Math.min(Integer.MAX_VALUE, accepted);
    }

    public long acceptedInput(int maxReceive) {
        if (maxReceive <= 0 || capacity <= energy || rate <= 0L) {
            return 0L;
        }
        long room = capacity - energy;
        return Math.min(Math.min(maxReceive, rate), room);
    }

    /**
     * One server tick: draws from the network, updates warmup, fills the receiver above and
     * updates state/beaming. Returns the amount actually accepted by the target this tick.
     */
    public long tick(SocketEnergyTarget target, SocketGrid grid) {
        if (grid != null && capacity > energy && rate > 0L) {
            long want = Math.min(capacity - energy, rate);
            if (want > 0L) {
                long got = grid.drawPower(want);
                if (got > 0L) {
                    energy = saturatedAdd(energy, Math.min(got, want));
                }
                if (energy > capacity) {
                    energy = capacity;
                }
            }
        }

        boolean targetPresent = target != null && target.targetAvailable();
        boolean beamed = false;
        long acceptedByTarget = 0L;
        int nextState;
        if (rodCount == 0 || rate <= 0L) {
            warm = 0;
            nextState = STATE_NO_RODS;
        } else if (!targetPresent) {
            nextState = STATE_NO_TARGET;
        } else {
            boolean canTake = target.targetReady();
            if (canTake && energy > 0L) {
                if (warm < WARMUP) {
                    warm++;
                }
            } else if (warm > 0) {
                warm--;
            }
            if (warm >= WARMUP) {
                long request = Math.min(energy, rate);
                if (request > 0L) {
                    int wanted = (int) Math.min(Integer.MAX_VALUE, request);
                    int can = target.fillTarget(wanted, true);
                    can = Math.max(0, Math.min(wanted, can));
                    if (can > 0) {
                        int real = target.fillTarget(can, false);
                        real = Math.max(0, Math.min(can, real));
                        if (real > 0) {
                            energy -= real;
                            acceptedByTarget = real;
                            beamed = true;
                        }
                    }
                }
            }
            if (!canTake) {
                nextState = STATE_IDLE;
            } else if (energy <= 0L && !beamed) {
                nextState = STATE_NO_POWER;
            } else if (warm < WARMUP) {
                nextState = STATE_WARMUP;
            } else {
                nextState = STATE_CHARGING;
            }
        }
        if (beamed) {
            beamHold = BEAM_HOLD;
        } else if (beamHold > 0) {
            beamHold--;
        }
        beaming = beamHold > 0;
        state = nextState;
        return acceptedByTarget;
    }

    public void dropEnergy(long amount) {
        if (amount > 0L) {
            energy = Math.max(0L, energy - Math.min(energy, amount));
        }
    }

    public void setEnergyForTest(long value) {
        energy = Math.max(0L, Math.min(capacity, value));
    }

    public static long saturatedAdd(long first, long second) {
        if (second > 0L && first > Long.MAX_VALUE - second) {
            return Long.MAX_VALUE;
        }
        return first + second;
    }
}
