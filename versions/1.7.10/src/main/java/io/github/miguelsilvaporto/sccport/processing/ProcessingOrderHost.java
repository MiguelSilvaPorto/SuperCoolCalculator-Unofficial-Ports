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

        public MachineSlot(int x, int y, int z, MachineTarget target) {
            this(x, y, z, target, new ProcessingSettings(), false, SccTier.BASIC);
        }

        public MachineSlot(int x, int y, int z, MachineTarget target, ProcessingSettings settings,
            boolean redstonePowered) {
            this(x, y, z, target, settings, redstonePowered, SccTier.BASIC);
        }

        public MachineSlot(int x, int y, int z, MachineTarget target, ProcessingSettings settings,
            boolean redstonePowered, SccTier tier) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.target = target;
            this.settings = settings == null ? new ProcessingSettings() : settings;
            this.redstonePowered = redstonePowered;
            this.tier = tier == null ? SccTier.BASIC : tier;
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
     * True when the calculator chunk at these coordinates is loaded but the machine slot once
     * offered there is gone (calculator broken or turned). False while the chunk is unloaded or
     * when the host cannot tell.
     */
    default boolean machineSlotGone(int x, int y, int z, String machineId) {
        return false;
    }

    /**
     * False only when the chunk holding this ledger machine is known to be unloaded. True for
     * world-free hosts and for a loaded chunk where the machine must be treated as gone.
     */
    default boolean machineLoaded(String machineId) {
        return true;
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

    void clearProgress(int x, int y, int z);
}
