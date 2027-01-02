package io.github.miguelsilvaporto.sccport.order;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.controller.ControllerRules;
import io.github.miguelsilvaporto.sccport.craft.AvailabilityChecker;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.PlanEnvironment;
import io.github.miguelsilvaporto.sccport.craft.RecipeCache;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipePreparer;
import io.github.miguelsilvaporto.sccport.craft.RecipeRules;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.diagnostics.SccLog;
import io.github.miguelsilvaporto.sccport.fluid.NetworkFluids;
import io.github.miguelsilvaporto.sccport.processing.NetworkMachines;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrders;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/**
 * Orders for somebody who is no player, such as an ME network: what can this network build, and build so many of it.
 * Steps for an ME network are left out on both questions. Otherwise SCC and AE2 could wait for each other for ever.
 */
public final class NetworkBuilder {

    public static final int MAX_ORDER = 100000;

    /** The answer to {@link #whatCanBeBuilt}; null when it could not be found out. */
    public interface Found {

        void found(Set<ItemKey> items);
    }

    /** The answer to {@link #build}. */
    public interface Built {

        void built(boolean started);
    }

    private static OrderWorker worker;

    private NetworkBuilder() {}

    private static OrderWorker worker() {
        if (worker == null) {
            worker = new OrderWorker("scc-builder", 1);
        }
        return worker;
    }

    /** Hands finished answers over; call from the server thread. */
    public static void tick() {
        if (worker != null) {
            worker.drain();
        }
    }

    public static void shutdown() {
        if (worker != null) {
            worker.close();
            worker = null;
        }
    }

    private static RecipePreparer recipes() {
        RecipePreparer preparer = RecipePreparer.current();
        return preparer != null && preparer.isReady() && preparer.getCache() != null ? preparer : null;
    }

    /** Asks which items could be ordered right now with what lies in the network. False when it cannot be asked yet. */
    public static boolean whatCanBeBuilt(World world, NetworkView view, final Found answer) {
        RecipePreparer preparer = recipes();
        if (preparer == null) {
            return false;
        }
        final RecipeCache cache = preparer.getCache();
        final Map<ItemKey, Long> stock = OrderReservations.stockForPlanning(world, view, view.list());
        final FluidStore fluids = NetworkFluidStore.snapshot(new NetworkFluids(view));
        final NetworkMachines.Info machines = NetworkMachines.scanOwn(world, view);
        final boolean crafter = io.github.miguelsilvaporto.sccport.crafter.CrafterOrderRouting
            .hasWorkingCrafter(world, view);
        final PlanEnvironment environment = OrderServer.planEnvironment(world, view, machines);
        final RecipeRules rules = ControllerRules.recipeRules(world, view);
        final io.github.miguelsilvaporto.sccport.tag.NetworkTags tags = ControllerRules.networkTags(world, view);
        worker().submit(new OrderWorker.Job<AvailabilityChecker.Result>() {

            @Override
            public AvailabilityChecker.Result run() {
                return AvailableServer.compute(
                    cache,
                    machines,
                    crafter,
                    environment,
                    stock,
                    fluids,
                    rules,
                    tags,
                    new AvailableServer.ComputeToken(),
                    new AvailabilityChecker.Cache());
            }
        }, new OrderWorker.Done<AvailabilityChecker.Result>() {

            @Override
            public void done(AvailabilityChecker.Result result, Throwable error) {
                if (error != null) {
                    SccLog.warning(SccLog.Part.ORDER, "Could not find out what the network can build", error);
                }
                if (error != null || result == null || result.isCancelled()) {
                    answer.found(null);
                    return;
                }
                LinkedHashSet<ItemKey> found = new LinkedHashSet<ItemKey>(result.getAvailable());
                found.addAll(result.getUnconfirmed());
                answer.found(found);
            }
        });
        return true;
    }

    /** Plans an order and starts it. False when it cannot be planned yet. */
    public static boolean build(final World world, NetworkView view, final int x, final int y, final int z,
        final ItemKey item, int amount, final String origin, final Built answer) {
        return build(world, view, x, y, z, Collections.singletonList(item), amount, origin, answer);
    }

    /** Makes one piece of the first of these things that can be made now, and nothing when none can. */
    public static boolean buildFirst(World world, NetworkView view, int x, int y, int z, List<ItemKey> items,
        String origin) {
        return build(world, view, x, y, z, items, 1, origin, started -> {});
    }

    private static boolean build(final World world, NetworkView view, final int x, final int y, final int z,
        final List<ItemKey> items, int amount, final String origin, final Built answer) {
        RecipePreparer preparer = recipes();
        if (preparer == null || amount <= 0) {
            return false;
        }
        final int wanted = Math.min(amount, MAX_ORDER);
        final Map<ItemKey, Long> stock = OrderReservations.stockForPlanning(world, view, view.list());
        final FluidStore fluids = NetworkFluidStore.snapshot(new NetworkFluids(view));
        final NetworkMachines.Info machines = NetworkMachines.scanOwn(world, view);
        final PlanEnvironment environment = OrderServer.planEnvironment(world, view, machines);
        final RecipeRules rules = ControllerRules.recipeRules(world, view);
        final io.github.miguelsilvaporto.sccport.tag.NetworkTags tags = ControllerRules.networkTags(world, view);
        final RecipeSource source = machines.source(preparer);
        worker().submit(new OrderWorker.Job<CraftPlan>() {

            @Override
            public CraftPlan run() {
                CraftPlan plan = null;
                for (ItemKey item : items) {
                    plan = OrderPlanning.planCraft(
                        item.toStack(1),
                        wanted,
                        stock,
                        source,
                        fluids,
                        FluidOption.AUTO,
                        Collections.<ItemKey, Long>emptyMap(),
                        new LinkedHashSet<ItemKey>(machines.heldTools()),
                        machines.selectableCircuitTypes(),
                        RecipeChoices.NONE,
                        environment,
                        rules,
                        tags,
                        null);
                    if (plan != null && plan.isPossible()) {
                        break;
                    }
                }
                return plan;
            }
        }, new OrderWorker.Done<CraftPlan>() {

            @Override
            public void done(CraftPlan plan, Throwable error) {
                if (error != null) {
                    SccLog.warning(SccLog.Part.ORDER, "Could not plan an order of another network", error);
                }
                answer.built(
                    error == null && plan != null
                        && plan.isPossible()
                        && ProcessingOrders.start(world, x, y, z, null, plan, origin) != null);
            }
        });
        return true;
    }
}
