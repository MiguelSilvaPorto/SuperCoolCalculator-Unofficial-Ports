/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Production host for asynchronous processing orders: live network storage, calculators in
 * the cable network and their front machines, and calculator window progress.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.Collections;
import java.util.List;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.fluid.NetworkFluids;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;

/** Live world implementation of {@link ProcessingOrderHost}. */
public final class WorldOrderHost implements ProcessingOrderHost {

    private final World world;
    private final int anchorX;
    private final int anchorY;
    private final int anchorZ;

    public WorldOrderHost(World world, int anchorX, int anchorY, int anchorZ) {
        this.world = world;
        this.anchorX = anchorX;
        this.anchorY = anchorY;
        this.anchorZ = anchorZ;
    }

    private NetworkView view() {
        if (world == null) {
            return null;
        }
        try {
            if (!world.blockExists(anchorX, anchorY, anchorZ)) {
                return null;
            }
            return NetworkCache.view(world, anchorX, anchorY, anchorZ);
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Override
    public int anchorX() {
        return anchorX;
    }

    @Override
    public int anchorY() {
        return anchorY;
    }

    @Override
    public int anchorZ() {
        return anchorZ;
    }

    @Override
    public ItemStore storage() {
        return view();
    }

    @Override
    public FluidStore fluids() {
        NetworkView current = view();
        if (current == null) {
            return FluidStore.empty();
        }
        final NetworkFluids tanks = new NetworkFluids(current);
        return new FluidStore() {

            @Override
            public long getAmount(FluidKey fluid) {
                if (fluid == null) {
                    return 0L;
                }
                Long amount = tanks.list()
                    .get(TerminalFluidKey.of(fluid.getFluid(), fluid.getTag()));
                return amount == null ? 0L : amount.longValue();
            }

            @Override
            public long drain(FluidKey fluid, long amount, boolean simulate) {
                if (fluid == null || amount <= 0L) {
                    return 0L;
                }
                return tanks.drain(TerminalFluidKey.of(fluid.getFluid(), fluid.getTag()), amount, simulate);
            }

            @Override
            public long fill(FluidKey fluid, long amount, boolean simulate) {
                if (fluid == null || amount <= 0L) {
                    return 0L;
                }
                return tanks.fill(TerminalFluidKey.of(fluid.getFluid(), fluid.getTag()), amount, simulate);
            }
        };
    }

    @Override
    public List<MachineSlot> machines() {
        NetworkView current = view();
        if (current == null) {
            return Collections.emptyList();
        }
        return NetworkMachines.machineSlots(world, current);
    }

    @Override
    public void progress(int x, int y, int z, boolean working, String status, String message, long delivered,
        long target, long runsDone, long runsPlanned) {
        if (world == null || !world.blockExists(x, y, z)) {
            return;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityProcessingCalculator) {
            ((TileEntityProcessingCalculator) tile)
                .setExternalTask(working, status, message, delivered, target, runsDone, runsPlanned);
        }
    }

    @Override
    public void clearProgress(int x, int y, int z) {
        if (world == null || !world.blockExists(x, y, z)) {
            return;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityProcessingCalculator) {
            ((TileEntityProcessingCalculator) tile).clearExternalTask();
        }
    }
}
