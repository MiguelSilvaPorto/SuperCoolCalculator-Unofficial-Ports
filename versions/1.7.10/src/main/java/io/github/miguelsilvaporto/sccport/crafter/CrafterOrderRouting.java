package io.github.miguelsilvaporto.sccport.crafter;

import java.util.List;

import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Decides whether a planned order goes to a Calculation Crafter, is refused as full, or falls back. */
public final class CrafterOrderRouting {

    private CrafterOrderRouting() {}

    public enum Outcome {
        /** No working crafter on the network: keep the port's direct execution path. */
        NO_CRAFTER,
        /** The plan was stored as a job of the returned tile. */
        ASSIGNED,
        /** Working crafters exist but every job slot is in use. */
        FULL
    }

    public static final class Result {

        private final Outcome outcome;
        private final TileEntityCalculationCrafter tile;

        private Result(Outcome outcome, TileEntityCalculationCrafter tile) {
            this.outcome = outcome;
            this.tile = tile;
        }

        public Outcome outcome() {
            return outcome;
        }

        public TileEntityCalculationCrafter tile() {
            return tile;
        }

        public boolean assigned() {
            return outcome == Outcome.ASSIGNED;
        }

        public boolean full() {
            return outcome == Outcome.FULL;
        }

        public boolean noCrafter() {
            return outcome == Outcome.NO_CRAFTER;
        }
    }

    public static Result route(World world, NetworkView network, CraftPlan plan, String playerName) {
        return routeCrafters(CrafterNetwork.crafters(world, network), plan, playerName);
    }

    /** True when the network has at least one formed crafter that could take a job. */
    public static boolean hasWorkingCrafter(World world, NetworkView network) {
        if (world == null || network == null) {
            return false;
        }
        for (TileEntityCalculationCrafter tile : CrafterNetwork.crafters(world, network)) {
            if (tile != null && tile.capacity() > 0) {
                return true;
            }
        }
        return false;
    }

    /** Pure decision over a known crafter list; unit tests call this directly. */
    public static Result routeCrafters(List<TileEntityCalculationCrafter> crafters, CraftPlan plan, String playerName) {
        if (plan == null || !plan.isPossible()) {
            return new Result(Outcome.NO_CRAFTER, null);
        }
        boolean anyWorking = false;
        if (crafters != null) {
            for (TileEntityCalculationCrafter tile : crafters) {
                if (tile == null || tile.capacity() <= 0) {
                    continue;
                }
                anyWorking = true;
                if (tile.hasFreeSlot() && tile.startPlanJob(plan, playerName)) {
                    return new Result(Outcome.ASSIGNED, tile);
                }
            }
        }
        return new Result(anyWorking ? Outcome.FULL : Outcome.NO_CRAFTER, null);
    }
}
