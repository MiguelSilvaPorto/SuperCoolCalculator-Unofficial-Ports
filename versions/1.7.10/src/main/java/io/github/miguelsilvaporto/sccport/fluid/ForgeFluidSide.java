package io.github.miguelsilvaporto.sccport.fluid;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;

/** A Forge 1.7.10 {@link IFluidHandler} touched from one side. */
public final class ForgeFluidSide implements FluidSide {

    private static final int MAX_CALLS_PER_SIDE = 64;

    private final IFluidHandler handler;
    private final ForgeDirection side;
    private final FluidStackFactory stacks;

    public ForgeFluidSide(IFluidHandler handler, ForgeDirection side) {
        this(handler, side, FluidStackFactory.FORGE);
    }

    public ForgeFluidSide(IFluidHandler handler, ForgeDirection side, FluidStackFactory stacks) {
        if (handler == null) {
            throw new IllegalArgumentException("handler is missing");
        }
        this.handler = handler;
        this.side = side == null ? ForgeDirection.UNKNOWN : side;
        this.stacks = stacks == null ? FluidStackFactory.FORGE : stacks;
    }

    public IFluidHandler getHandler() {
        return handler;
    }

    public ForgeDirection getSide() {
        return side;
    }

    @Override
    public Object identity() {
        return handler;
    }

    @Override
    public String typeName() {
        return handler.getClass()
            .getName();
    }

    @Override
    public List<TankState> tanks() {
        FluidTankInfo[] info = handler.getTankInfo(side);
        if (info == null || info.length == 0) {
            return Collections.emptyList();
        }
        int count = Math.min(info.length, MAX_TANKS);
        List<TankState> result = new ArrayList<TankState>(count);
        for (int i = 0; i < count; i++) {
            FluidTankInfo tank = info[i];
            if (tank == null) {
                result.add(null);
                continue;
            }
            FluidStack fluid = tank.fluid;
            FluidKey key = fluid == null ? null : FluidKey.of(fluid);
            long amount = fluid == null || key == null ? 0L : fluid.amount;
            result.add(new TankState(key, amount, tank.capacity));
        }
        return result;
    }

    @Override
    public boolean canFill(FluidKey fluid) {
        return fluid != null && handler.canFill(side, fluid.getFluid());
    }

    @Override
    public boolean canDrain(FluidKey fluid) {
        return fluid != null && handler.canDrain(side, fluid.getFluid());
    }

    @Override
    public long fill(FluidKey fluid, long amount, boolean simulate) {
        if (fluid == null || amount <= 0L) {
            return 0L;
        }
        long remaining = amount;
        long total = 0L;
        for (int call = 0; call < MAX_CALLS_PER_SIDE && remaining > 0L; call++) {
            int chunk = (int) Math.min(remaining, Integer.MAX_VALUE);
            int accepted = handler.fill(side, stacks.create(fluid, chunk), !simulate);
            long moved = sanitize(accepted, chunk);
            if (moved <= 0L) {
                break;
            }
            total += moved;
            remaining -= moved;
            if (moved < chunk) {
                break;
            }
        }
        return total;
    }

    @Override
    public long drain(FluidKey fluid, long amount, boolean simulate) {
        if (fluid == null || amount <= 0L) {
            return 0L;
        }
        long remaining = amount;
        long total = 0L;
        for (int call = 0; call < MAX_CALLS_PER_SIDE && remaining > 0L; call++) {
            int chunk = (int) Math.min(remaining, Integer.MAX_VALUE);
            FluidStack drained = handler.drain(side, stacks.create(fluid, chunk), !simulate);
            if (drained == null || drained.amount <= 0 || !fluid.matches(drained)) {
                break;
            }
            long moved = sanitize(drained.amount, chunk);
            if (moved <= 0L) {
                break;
            }
            total += moved;
            remaining -= moved;
            if (moved < chunk) {
                break;
            }
        }
        return total;
    }

    private static long sanitize(int claimed, int requested) {
        if (claimed <= 0) {
            return 0L;
        }
        return Math.min(claimed, requested);
    }
}
