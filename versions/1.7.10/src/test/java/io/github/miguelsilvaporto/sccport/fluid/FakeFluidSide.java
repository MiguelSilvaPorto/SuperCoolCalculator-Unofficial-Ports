package io.github.miguelsilvaporto.sccport.fluid;

import java.util.ArrayList;
import java.util.List;

/** Controllable fake side for fluid engine tests. */
final class FakeFluidSide implements FluidSide {

    enum Claim {
        NORMAL,
        REQUEST,
        ZERO
    }

    static final class Tank {

        FluidKey fluid;
        long amount;
        long capacity;
        long reportedCapacity;

        Tank(FluidKey fluid, long amount, long capacity) {
            this.fluid = fluid;
            this.amount = amount;
            this.capacity = capacity;
            this.reportedCapacity = capacity;
        }

        Tank reportedCapacity(long value) {
            this.reportedCapacity = value;
            return this;
        }
    }

    final List<Tank> tanks = new ArrayList<Tank>();
    Object identity = this;
    String typeName = getClass().getName();
    Claim fillClaim = Claim.NORMAL;
    Claim drainClaim = Claim.NORMAL;
    long extraOnFill;
    long extraOnDrain;
    boolean allowFill = true;
    boolean allowDrain = true;
    boolean mutateOnSimulate;
    boolean throwOnTanks;
    boolean throwOnCanFill;
    boolean throwOnCanDrain;
    boolean throwBeforeFill;
    boolean throwAfterFill;
    boolean throwBeforeDrain;
    boolean throwAfterDrain;
    boolean throwOnTanksAfterFill;
    int tanksCalls;
    int canFillCalls;
    int canDrainCalls;
    int fillCalls;
    int drainCalls;
    int simulateFillCalls;
    int simulateDrainCalls;
    int mutatingTanksCalls;

    FakeFluidSide identity(Object value) {
        this.identity = value;
        return this;
    }

    FakeFluidSide typeName(String value) {
        this.typeName = value;
        return this;
    }

    Tank addTank(FluidKey fluid, long amount, long capacity) {
        Tank tank = new Tank(fluid, amount, capacity);
        tanks.add(tank);
        return tank;
    }

    Tank addTank(FluidKey fluid, long amount, long capacity, long reportedCapacity) {
        return addTank(fluid, amount, capacity).reportedCapacity(reportedCapacity);
    }

    @Override
    public Object identity() {
        return identity;
    }

    @Override
    public String typeName() {
        return typeName;
    }

    @Override
    public List<TankState> tanks() {
        tanksCalls++;
        if (throwOnTanks || throwOnTanksAfterFill) {
            throw new IllegalStateException("tanks failure");
        }
        List<TankState> result = new ArrayList<TankState>(tanks.size());
        for (Tank tank : tanks) {
            result.add(new TankState(tank.fluid, tank.amount, tank.reportedCapacity));
        }
        return result;
    }

    @Override
    public boolean canFill(FluidKey fluid) {
        canFillCalls++;
        if (throwOnCanFill) {
            throw new IllegalStateException("canFill failure");
        }
        return allowFill;
    }

    @Override
    public boolean canDrain(FluidKey fluid) {
        canDrainCalls++;
        if (throwOnCanDrain) {
            throw new IllegalStateException("canDrain failure");
        }
        return allowDrain;
    }

    @Override
    public long fill(FluidKey fluid, long amount, boolean simulate) {
        fillCalls++;
        if (simulate) {
            simulateFillCalls++;
        }
        if (throwBeforeFill) {
            throw new IllegalStateException("fill failure before");
        }
        long remaining = amount;
        long normalAdded = 0L;
        if (!simulate || mutateOnSimulate) {
            mutatingTanksCalls++;
        }
        for (Tank tank : tanks) {
            if (remaining <= 0L) {
                break;
            }
            if (tank.fluid != null && !tank.fluid.equals(fluid)) {
                continue;
            }
            long space = Math.max(0L, tank.capacity - tank.amount);
            long add = Math.min(space, remaining);
            if (!simulate || mutateOnSimulate) {
                if (add > 0L) {
                    if (tank.amount <= 0L) {
                        tank.fluid = fluid;
                    }
                    tank.amount += add;
                }
            }
            if (add > 0L) {
                remaining -= add;
                normalAdded += add;
                if (simulate && !mutateOnSimulate) {
                    continue;
                }
            }
        }
        if (!simulate || mutateOnSimulate) {
            if (extraOnFill > 0L) {
                addExtra(fluid, extraOnFill, capacityTotal());
            }
        }
        if (!simulate && throwAfterFill) {
            throw new IllegalStateException("fill failure after");
        }
        long claimed = normalAdded;
        if (fillClaim == Claim.REQUEST) {
            claimed = amount;
        } else if (fillClaim == Claim.ZERO) {
            claimed = 0L;
        }
        return claimed;
    }

    @Override
    public long drain(FluidKey fluid, long amount, boolean simulate) {
        drainCalls++;
        if (simulate) {
            simulateDrainCalls++;
        }
        if (throwBeforeDrain) {
            throw new IllegalStateException("drain failure before");
        }
        long remaining = amount;
        long normalRemoved = 0L;
        if (!simulate || mutateOnSimulate) {
            mutatingTanksCalls++;
        }
        for (Tank tank : tanks) {
            if (remaining <= 0L) {
                break;
            }
            if (tank.fluid == null || !tank.fluid.equals(fluid) || tank.amount <= 0L) {
                continue;
            }
            long take = Math.min(tank.amount, remaining);
            if (!simulate || mutateOnSimulate) {
                tank.amount -= take;
                if (tank.amount <= 0L) {
                    tank.amount = 0L;
                }
            }
            if (take > 0L) {
                remaining -= take;
                normalRemoved += take;
                if (simulate && !mutateOnSimulate) {
                    continue;
                }
            }
        }
        if ((!simulate || mutateOnSimulate) && extraOnDrain > 0L) {
            Tank tank = firstMatching(fluid);
            if (tank != null) {
                long remove = Math.min(tank.amount, extraOnDrain);
                tank.amount -= remove;
                if (tank.amount <= 0L) {
                    tank.amount = 0L;
                }
            }
        }
        if (!simulate && throwAfterDrain) {
            throw new IllegalStateException("drain failure after");
        }
        long claimed = normalRemoved;
        if (drainClaim == Claim.REQUEST) {
            claimed = amount;
        } else if (drainClaim == Claim.ZERO) {
            claimed = 0L;
        }
        return claimed;
    }

    long total() {
        long total = 0L;
        for (Tank tank : tanks) {
            total += tank.amount;
        }
        return total;
    }

    long total(FluidKey key) {
        long total = 0L;
        for (Tank tank : tanks) {
            if (key.equals(tank.fluid)) {
                total += tank.amount;
            }
        }
        return total;
    }

    long space(FluidKey key) {
        long space = 0L;
        for (Tank tank : tanks) {
            if (tank.fluid == null || key.equals(tank.fluid)) {
                space += Math.max(0L, tank.capacity - tank.amount);
            }
        }
        return space;
    }

    private long capacityTotal() {
        long capacity = 0L;
        for (Tank tank : tanks) {
            capacity += tank.capacity;
        }
        return capacity;
    }

    private void addExtra(FluidKey key, long extra, long capacity) {
        Tank tank = firstMatching(key);
        if (tank == null) {
            for (Tank candidate : tanks) {
                if (candidate.fluid == null) {
                    tank = candidate;
                    tank.fluid = key;
                    break;
                }
            }
        }
        if (tank == null) {
            return;
        }
        long space = Math.max(0L, tank.capacity - tank.amount);
        tank.amount += Math.min(space, extra);
    }

    private Tank firstMatching(FluidKey key) {
        for (Tank tank : tanks) {
            if (tank.fluid != null && tank.fluid.equals(key) && tank.amount > 0L) {
                return tank;
            }
        }
        return null;
    }
}
