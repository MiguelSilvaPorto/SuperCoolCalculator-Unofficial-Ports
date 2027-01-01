/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Host boundary for an asynchronous processing order: storage, candidate machines and the
 * window progress sink. Tests provide a world-free host; production uses WorldOrderHost.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.List;

import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Everything a {@link ProcessingOrderJob} needs from the world, without depending on it. */
public interface ProcessingOrderHost {

    /** A calculator position paired with the machine adapter in front of it. */
    final class MachineSlot {

        public final int x;
        public final int y;
        public final int z;
        public final MachineTarget target;
        public final ProcessingSettings settings;
        public final boolean redstonePowered;
        public final SccTier tier;
        /** Where the machine itself stands; {@link Integer#MIN_VALUE} when the host does not know. */
        public final int machineX;
        public final int machineY;
        public final int machineZ;

        public MachineSlot(int x, int y, int z, MachineTarget target) {
            this(x, y, z, target, new ProcessingSettings(), false, SccTier.BASIC);
        }

        public MachineSlot(int x, int y, int z, MachineTarget target, ProcessingSettings settings,
            boolean redstonePowered) {
            this(x, y, z, target, settings, redstonePowered, SccTier.BASIC);
        }

        public MachineSlot(int x, int y, int z, MachineTarget target, ProcessingSettings settings,
            boolean redstonePowered, SccTier tier) {
            this(
                x,
                y,
                z,
                target,
                settings,
                redstonePowered,
                tier,
                Integer.MIN_VALUE,
                Integer.MIN_VALUE,
                Integer.MIN_VALUE);
        }

        public MachineSlot(int x, int y, int z, MachineTarget target, ProcessingSettings settings,
            boolean redstonePowered, SccTier tier, int machineX, int machineY, int machineZ) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.target = target;
            this.settings = settings == null ? new ProcessingSettings() : settings;
            this.redstonePowered = redstonePowered;
            this.tier = tier == null ? SccTier.BASIC : tier;
            this.machineX = machineX;
            this.machineY = machineY;
            this.machineZ = machineZ;
        }
    }

    /** What stands now at the place of a machine that {@link #machines()} does not offer any more. */
    final class MachineLook {

        public enum Place {
            /** The host cannot tell; the order waits. */
            UNKNOWN,
            /** The chunk of the calculator or of the machine is not loaded; the order waits. */
            UNLOADED,
            /** The chunks are loaded and the machine is not there; its block dropped what was in it. */
            GONE,
            /** The machine stands, but no calculator of this network drives it. */
            STANDING
        }

        public static final MachineLook UNKNOWN = new MachineLook(Place.UNKNOWN, null);
        public static final MachineLook UNLOADED = new MachineLook(Place.UNLOADED, null);
        public static final MachineLook GONE = new MachineLook(Place.GONE, null);

        public final Place place;
        public final MachineTarget target;

        private MachineLook(Place place, MachineTarget target) {
            this.place = place;
            this.target = target;
        }

        public static MachineLook standing(MachineTarget target) {
            return target == null ? GONE : new MachineLook(Place.STANDING, target);
        }
    }

    int anchorX();

    int anchorY();

    int anchorZ();

    /** Network storage at the anchor; may be null while a chunk is not loaded. */
    ItemStore storage();

    /** Network fluid storage for machine recipes with fluids; empty when there is none. */
    default FluidStore fluids() {
        return FluidStore.empty();
    }

    /** ME networks that build items for this network, or null when there are none. */
    default OutsideCrafter outside() {
        return null;
    }

    /**
     * Crafting-table work of an order: the Calculation Crafters of the network do it at their own pace. Asked in every
     * tick with the crafts whose ingredients are there.
     *
     * @return the crafts done for the order since the last call; -1 when the network has no crafter
     */
    default long tableCrafts(long order, long wanted) {
        return wanted;
    }

    /** Calculators with a machine in front, refreshed on each tick. */
    List<MachineSlot> machines();

    /**
     * Stable id of the network this host belongs to, used to share machines fairly between
     * orders. Empty when the host has no network identity (tests and world-free hosts).
     */
    default String networkKey() {
        return "";
    }

    /**
     * World time for cooldowns and fair rotation, or a negative value when the host has no
     * clock (tests and world-free hosts then use the shared logical tick).
     */
    default long worldTicks() {
        return -1L;
    }

    /**
     * Looks for a machine an order has something in, after its calculator stopped offering it. Never loads a chunk.
     * The places are those of the time it was offered, {@link Integer#MIN_VALUE} when they are not known.
     */
    default MachineLook lookForMachine(String machineId, int calculatorX, int calculatorY, int calculatorZ,
        int machineX, int machineY, int machineZ) {
        return MachineLook.UNKNOWN;
    }

    /**
     * Effective Job Accelerators on this order's network (0..8), 0 when the network has no power.
     * World-free test hosts return 0; production reads the live network.
     */
    default int accelerators() {
        return 0;
    }

    /** Progress shown in the calculator window. */
    void progress(int x, int y, int z, boolean working, String status, String message, long delivered, long target,
        long runsDone, long runsPlanned);

    /**
     * Job-window detail synchronised with the calculator window: remaining ticks (-1 when
     * unknown), how many machines work on this calculator's current step, and those machines
     * (name and place). The default is a no-op for world-free hosts.
     */
    default void progressJob(int x, int y, int z, long etaTicks, int stepMachines,
        List<ProcessingOrderJob.MachineUseView> machines) {}

    /** What the machine of this calculator is making, for the picture in its window. */
    default void progressRecipe(int x, int y, int z, TaughtRecipe recipe) {}

    void clearProgress(int x, int y, int z);
}
