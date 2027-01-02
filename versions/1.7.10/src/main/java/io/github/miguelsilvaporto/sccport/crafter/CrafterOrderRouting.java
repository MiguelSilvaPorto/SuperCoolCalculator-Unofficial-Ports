package io.github.miguelsilvaporto.sccport.crafter;

import java.util.List;

import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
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

    public static Result route(NetworkView network, CraftPlan plan, String playerName) {
        return routeCrafters(CrafterNetwork.crafters(network), plan, playerName);
    }

    public static Result route(World world, NetworkView network, CraftPlan plan, String playerName) {
        return route(network, plan, playerName);
    }

    /** True when the network has at least one formed crafter that could take a job. */
    public static boolean hasWorkingCrafter(NetworkView network) {
        if (network == null) {
            return false;
        }
        for (TileEntityCalculationCrafter tile : CrafterNetwork.crafters(network)) {
            if (tile != null && tile.capacity() > 0) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasWorkingCrafter(World world, NetworkView network) {
        return hasWorkingCrafter(network);
    }

    /** True when the plan has crafting-table steps: only a Calculation Crafter does those. */
    public static boolean needsCrafter(CraftPlan plan) {
        if (plan != null) {
            for (CraftStep step : plan.getSteps()) {
                if (step != null && step.getRecipe() != null
                    && !step.getRecipe()
                        .isMachineRecipe()) {
                    return true;
                }
            }
        }
        return false;
    }

    /** True when the plan cannot even begin, because it needs a crafter and the network has none. */
    public static boolean lacksCrafter(World world, NetworkView network, CraftPlan plan) {
        return lacksCrafter(network, plan);
    }

    public static boolean lacksCrafter(NetworkView network, CraftPlan plan) {
        return needsCrafter(plan) && !hasWorkingCrafter(network);
    }

    public static World worldOf(NetworkView network) {
        for (NetworkView.Site site : network.sites()) {
            if (site.worldKey() instanceof World) {
                return (World) site.worldKey();
            }
        }
        return null;
    }

    /**
     * Hands work for crafters and machines to the queue, where it is done in its own time. Returns the number of the
     * order,
     * 0 when the queue is full, or -1 when this plan needs neither or there is no queue.
     */
    public static long queue(World world, NetworkView network, int x, int y, int z,
        io.github.miguelsilvaporto.sccport.storage.ItemKey target, long amount, String origin, boolean quiet,
        CraftPlan plan) {
        if (!needsCrafter(plan) && !io.github.miguelsilvaporto.sccport.order.OrderQueue.hasMachineStep(plan)
            || !io.github.miguelsilvaporto.sccport.order.OrderQueue.available(world)) {
            return -1L;
        }
        io.github.miguelsilvaporto.sccport.order.OrderQueue.Request request = new io.github.miguelsilvaporto.sccport.order.OrderQueue.Request();
        request.x = x;
        request.y = y;
        request.z = z;
        request.networkKey = io.github.miguelsilvaporto.sccport.processing.WorldOrderHost.networkKeyOf(network);
        request.target = target;
        request.amount = (int) Math.max(1L, Math.min(1000000L, amount));
        request.ownerName = "";
        request.ownerId = "";
        request.origin = origin;
        request.quiet = quiet;
        request.plan = plan;
        request.view = network;
        io.github.miguelsilvaporto.sccport.order.OrderQueue.Outcome outcome = io.github.miguelsilvaporto.sccport.order.OrderQueue
            .submit(world, request, plan);
        return outcome == io.github.miguelsilvaporto.sccport.order.OrderQueue.Outcome.STARTED
            || outcome == io.github.miguelsilvaporto.sccport.order.OrderQueue.Outcome.QUEUED ? request.assignedId : 0L;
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
