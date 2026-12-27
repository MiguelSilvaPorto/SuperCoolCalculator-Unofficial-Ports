/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Host boundary for an asynchronous processing order: storage, candidate machines and the
 * window progress sink. Tests provide a world-free host; production uses WorldOrderHost.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.List;

import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;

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

        public MachineSlot(int x, int y, int z, MachineTarget target) {
            this(x, y, z, target, new ProcessingSettings(), false);
        }

        public MachineSlot(int x, int y, int z, MachineTarget target, ProcessingSettings settings,
            boolean redstonePowered) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.target = target;
            this.settings = settings == null ? new ProcessingSettings() : settings;
            this.redstonePowered = redstonePowered;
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

    /** Progress shown in the calculator window. */
    void progress(int x, int y, int z, boolean working, String status, String message, long delivered, long target,
        long runsDone, long runsPlanned);

    void clearProgress(int x, int y, int z);
}
