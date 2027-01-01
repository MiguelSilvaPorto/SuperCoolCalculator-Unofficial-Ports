/*
 * Part of Super Cool Calculator (Unofficial Port).
 * The fluids of an ME network, following Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * compat/ae2/Ae2MeStore.java (Fluids). See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.storage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraftforge.fluids.FluidStack;

import appeng.api.AEApi;
import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.security.BaseActionSource;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.data.IAEFluidStack;
import io.github.miguelsilvaporto.sccport.fluid.FluidKey;
import io.github.miguelsilvaporto.sccport.fluid.FluidSide;
import io.github.miguelsilvaporto.sccport.fluid.TankState;

/** One tank for every fluid on the disks of an ME network, and an empty one for a new fluid. */
final class Ae2Fluids implements FluidSide {

    private static final long ROOM = 1L << 61;

    private final IGridNode node;
    private final IGrid grid;
    private final BaseActionSource source = new BaseActionSource();

    Ae2Fluids(IGridNode node) {
        this.node = node;
        this.grid = node.getGrid();
    }

    /** Null while the network is off, or while AE2 itself is asking through a bus of its own. */
    private IMEMonitor<IAEFluidStack> fluids() {
        if (Ae2NetworkStorage.busy() || !node.isActive() || node.getGrid() != grid) {
            return null;
        }
        IStorageGrid stock = grid.getCache(IStorageGrid.class);
        return stock == null ? null : stock.getFluidInventory();
    }

    /** All connectors on one ME network share its tanks. */
    @Override
    public Object identity() {
        return grid;
    }

    @Override
    public List<TankState> tanks() {
        IMEMonitor<IAEFluidStack> fluids = fluids();
        if (fluids == null) {
            return Collections.emptyList();
        }
        List<TankState> tanks = new ArrayList<TankState>();
        for (IAEFluidStack stack : fluids.getStorageList()) {
            if (tanks.size() >= MAX_TANKS - 1) {
                break;
            }
            FluidStack fluid = stack == null || stack.getStackSize() <= 0L ? null : stack.getFluidStack();
            FluidKey key = fluid == null ? null : FluidKey.of(fluid);
            if (key != null) {
                tanks.add(new TankState(key, stack.getStackSize(), ROOM));
            }
        }
        tanks.add(new TankState(null, 0L, ROOM));
        return tanks;
    }

    private static IAEFluidStack stackOf(FluidKey fluid, long amount) {
        IAEFluidStack stack = AEApi.instance()
            .storage()
            .createFluidStack(fluid.toStack(1));
        stack.setStackSize(amount);
        return stack;
    }

    private static Actionable action(boolean simulate) {
        return simulate ? Actionable.SIMULATE : Actionable.MODULATE;
    }

    @Override
    public long fill(FluidKey fluid, long amount, boolean simulate) {
        IMEMonitor<IAEFluidStack> fluids = fluid == null || amount <= 0L ? null : fluids();
        if (fluids == null) {
            return 0L;
        }
        Ae2NetworkStorage.enter();
        try {
            IAEFluidStack rest = fluids.injectItems(stackOf(fluid, amount), action(simulate), source);
            return amount - (rest == null ? 0L : Math.max(0L, Math.min(amount, rest.getStackSize())));
        } finally {
            Ae2NetworkStorage.leave();
        }
    }

    @Override
    public long drain(FluidKey fluid, long amount, boolean simulate) {
        IMEMonitor<IAEFluidStack> fluids = fluid == null || amount <= 0L ? null : fluids();
        if (fluids == null) {
            return 0L;
        }
        Ae2NetworkStorage.enter();
        try {
            IAEFluidStack taken = fluids.extractItems(stackOf(fluid, amount), action(simulate), source);
            return taken == null ? 0L : Math.max(0L, taken.getStackSize());
        } finally {
            Ae2NetworkStorage.leave();
        }
    }
}
