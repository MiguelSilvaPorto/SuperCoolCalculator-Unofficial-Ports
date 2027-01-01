/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Production host for asynchronous processing orders: live network storage, calculators in
 * the cable network and their front machines, and calculator window progress.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.accelerator.JobAccelerators;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.crafter.CrafterNetwork;
import io.github.miguelsilvaporto.sccport.crafter.TileEntityCalculationCrafter;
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
    private final Map<NetworkView, List<MachineSlot>> sharedSlots;
    private NetworkView cachedFluidsView;
    private FluidStore cachedFluids;
    private NetworkView cachedView;
    private boolean viewResolved;

    public WorldOrderHost(World world, int anchorX, int anchorY, int anchorZ) {
        this(world, anchorX, anchorY, anchorZ, new IdentityHashMap<NetworkView, List<MachineSlot>>());
    }

    WorldOrderHost(World world, int anchorX, int anchorY, int anchorZ,
        Map<NetworkView, List<MachineSlot>> sharedSlots) {
        this.world = world;
        this.anchorX = anchorX;
        this.anchorY = anchorY;
        this.anchorZ = anchorZ;
        this.sharedSlots = sharedSlots;
    }

    /** The network of the anchor, looked up once for one tick of the order. */
    NetworkView view() {
        if (viewResolved) {
            return cachedView;
        }
        viewResolved = true;
        if (world == null) {
            return null;
        }
        try {
            if (!world.blockExists(anchorX, anchorY, anchorZ)) {
                return null;
            }
            cachedView = NetworkCache.view(world, anchorX, anchorY, anchorZ);
            return cachedView;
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
    public long worldTicks() {
        return world == null ? -1L : world.getTotalWorldTime();
    }

    private static final Map<NetworkView, String> KEYS = new WeakHashMap<NetworkView, String>();

    /**
     * Name of a cable network: its dimension and its lowest block, the same from wherever the network was scanned and
     * after a restart. Empty when there is no network.
     */
    public static String networkKeyOf(NetworkView view) {
        if (view == null) {
            return "";
        }
        String key = KEYS.get(view);
        if (key == null) {
            NetworkView.Site first = null;
            for (NetworkView.Site site : view.sites()) {
                if (first == null || site.x() < first.x()
                    || site.x() == first.x()
                        && (site.y() < first.y() || site.y() == first.y() && site.z() < first.z())) {
                    first = site;
                }
            }
            if (first == null) {
                key = "";
            } else {
                Object world = first.worldKey();
                World actual = world instanceof World ? (World) world : null;
                String dimension = actual == null ? ""
                    : (actual.provider == null ? "0" : String.valueOf(actual.provider.dimensionId));
                key = dimension + ":" + first.x() + "," + first.y() + "," + first.z();
            }
            KEYS.put(view, key);
        }
        return key;
    }

    @Override
    public String networkKey() {
        return networkKeyOf(view());
    }

    @Override
    public long tableCrafts(long order, long wanted) {
        NetworkView current = view();
        if (current == null) {
            return 0L;
        }
        long done = 0L;
        boolean any = false;
        for (TileEntityCalculationCrafter crafter : CrafterNetwork.crafters(world, current)) {
            if (crafter.capacity() > 0) {
                any = true;
                done += crafter.craftFor(order, Math.max(0L, wanted - done));
            }
        }
        return any ? done : -1L;
    }

    @Override
    public int accelerators() {
        return JobAccelerators.activeCount(view());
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
        if (cachedFluids != null && cachedFluidsView == current) {
            return cachedFluids;
        }
        final NetworkFluids tanks = new NetworkFluids(current);
        cachedFluidsView = current;
        cachedFluids = new FluidStore() {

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
        return cachedFluids;
    }

    @Override
    public OutsideCrafter outside() {
        return OutsideCrafters.of(world, view());
    }

    @Override
    public List<MachineSlot> machines() {
        NetworkView current = view();
        if (current == null) {
            return Collections.emptyList();
        }
        if (sharedSlots != null) {
            List<MachineSlot> cached = sharedSlots.get(current);
            if (cached == null) {
                cached = NetworkMachines.machineSlots(world, current);
                sharedSlots.put(current, cached);
            }
            return cached;
        }
        return NetworkMachines.machineSlots(world, current);
    }

    @Override
    public MachineLook lookForMachine(String machineId, int calculatorX, int calculatorY, int calculatorZ, int machineX,
        int machineY, int machineZ) {
        if (world == null || calculatorX == Integer.MIN_VALUE) {
            return MachineLook.UNKNOWN;
        }
        if (view() == null || !world.blockExists(calculatorX, calculatorY, calculatorZ)) {
            return MachineLook.UNLOADED;
        }
        if (machineX == Integer.MIN_VALUE) {
            // An order from before the place was saved. The calculator may still stand there without a cable.
            TileEntity tile = world.getTileEntity(calculatorX, calculatorY, calculatorZ);
            MachineTarget front = tile instanceof TileEntityProcessingCalculator
                ? ((TileEntityProcessingCalculator) tile).machineInFront()
                : null;
            return front != null && front.id()
                .equals(machineId) ? MachineLook.standing(front) : MachineLook.UNKNOWN;
        }
        if (!world.blockExists(machineX, machineY, machineZ)) {
            return MachineLook.UNLOADED;
        }
        MachineTarget target = NetworkMachines
            .machineAt(world, machineId, calculatorX, calculatorY, calculatorZ, machineX, machineY, machineZ);
        if (target == null && NetworkMachines.sameBlockAt(world, machineId, machineX, machineY, machineZ)) {
            return MachineLook.UNLOADED; // it is there but not ready; to forget it would lose what is inside
        }
        return MachineLook.standing(target);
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
    public void progressJob(int x, int y, int z, long etaTicks, int stepMachines,
        List<ProcessingOrderJob.MachineUseView> machines) {
        if (world == null || !world.blockExists(x, y, z)) {
            return;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityProcessingCalculator)) {
            return;
        }
        StringBuilder lines = new StringBuilder();
        int written = 0;
        if (machines != null) {
            for (ProcessingOrderJob.MachineUseView view : machines) {
                if (view == null || written >= 4) {
                    continue;
                }
                if (view.calculatorX == Integer.MIN_VALUE || view.calculatorY == Integer.MIN_VALUE
                    || view.calculatorZ == Integer.MIN_VALUE) {
                    continue;
                }
                if (lines.length() > 0) {
                    lines.append('\n');
                }
                lines.append(view.machineName == null || view.machineName.isEmpty() ? view.machineId : view.machineName)
                    .append('\t')
                    .append(view.calculatorX)
                    .append('\t')
                    .append(view.calculatorY)
                    .append('\t')
                    .append(view.calculatorZ);
                written++;
            }
        }
        ((TileEntityProcessingCalculator) tile).setExternalJob(etaTicks, stepMachines, lines.toString());
    }

    @Override
    public void progressRecipe(int x, int y, int z, TaughtRecipe recipe) {
        TileEntity tile = world == null || !world.blockExists(x, y, z) ? null : world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityProcessingCalculator) {
            ((TileEntityProcessingCalculator) tile).setExternalRecipe(recipe);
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
