/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Server side planning for Logic Calculator Order nodes, adapted from Super Cool Calculator
 * 1.7.3 (MIT, XxRonaldxX), network/LogicCalculatorBlockEntity.java (acceptPlan / FuelOrders)
 * and order/OrderServer.java. Plans run on OrderWorker ("Server thread") over a snapshot of the
 * network and are applied back on the server thread.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.logic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;

import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import io.github.miguelsilvaporto.sccport.block.TileEntityStorageTerminal;
import io.github.miguelsilvaporto.sccport.controller.ControllerRules;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.PlanEnvironment;
import io.github.miguelsilvaporto.sccport.craft.PlanProblem;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipePreparer;
import io.github.miguelsilvaporto.sccport.craft.RecipeRules;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.fluid.NetworkFluids;
import io.github.miguelsilvaporto.sccport.order.OrderChoices;
import io.github.miguelsilvaporto.sccport.order.OrderPlanning;
import io.github.miguelsilvaporto.sccport.order.OrderWorker;
import io.github.miguelsilvaporto.sccport.processing.NetworkMachines;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityCraftingTerminal;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityTerminalPanel;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;

/** Server thread planning queue and network helpers for Logic Calculator nodes. */
public final class LogicOrders {

    private static final Logger LOG = LogManager.getLogger("scc_logic");

    private static volatile OrderWorker worker;
    private static final ConcurrentLinkedQueue<Runnable> SERVER_TASKS = new ConcurrentLinkedQueue<Runnable>();

    private LogicOrders() {}

    /** Result of one async planning request; immutable and safe to hand to the server thread. */
    public static final class PlanOutcome {

        private final CraftPlan plan;
        private final String error;

        private PlanOutcome(CraftPlan plan, String error) {
            this.plan = plan;
            this.error = error;
        }

        public static PlanOutcome success(CraftPlan plan) {
            return new PlanOutcome(plan, null);
        }

        public static PlanOutcome failed(String error) {
            return new PlanOutcome(null, error == null || error.isEmpty() ? "norecipe" : error);
        }

        public CraftPlan plan() {
            return plan;
        }

        public String error() {
            return error;
        }
    }

    private static synchronized OrderWorker worker() {
        OrderWorker current = worker;
        if (current == null) {
            current = new OrderWorker("scc-logic", 1);
            worker = current;
        }
        return current;
    }

    public static synchronized void shutdown() {
        OrderWorker current = worker;
        worker = null;
        if (current != null) {
            try {
                current.close();
            } catch (RuntimeException ignored) {
                // server stopping
            }
        }
    }

    /** Queues packet work for the server thread. */
    public static void enqueueServer(Runnable task) {
        if (task != null) {
            SERVER_TASKS.add(task);
        }
    }

    /** Runs queued plan completions and packet tasks on the server thread. */
    public static int tickServer() {
        int count = 0;
        Runnable task;
        while ((task = SERVER_TASKS.poll()) != null) {
            try {
                task.run();
                count++;
            } catch (Throwable failure) {
                LOG.warn("Logic server task failed", failure);
            }
        }
        OrderWorker current = worker;
        if (current != null) {
            count += current.drain();
        }
        return count;
    }

    /** Exposed for tests that need to drain completed jobs. */
    public static int drain() {
        return tickServer();
    }

    /**
     * Snapshots the network and submits a plan job. Must be called on the server thread. Returns
     * false when recipes are not ready or the snapshot failed.
     */
    public static boolean submit(World world, NetworkView view, int x, int y, int z, int nodeId, ItemKey target,
        int amount, List<LogicPlan.RouteEntry> routeEntries, UUID owner) {
        if (world == null || world.isRemote
            || view == null
            || target == null
            || target.getItem() == null
            || amount <= 0
            || nodeId <= 0) {
            return false;
        }
        if (SccSecurity.securityEnabled() && !SccSecurity.mayId(owner, view, SccSecurity.Right.ORDER)) {
            return false;
        }
        RecipePreparer preparer = RecipePreparer.current();
        if (preparer == null || !preparer.isReady()) {
            return false;
        }
        view.keepFresh(owner == null ? view : owner);
        if (view.isDiscovering() && !view.readMissing()) {
            return false;
        }
        final Map<ItemKey, Long> liveStock;
        final FluidStore liveFluids;
        final NetworkMachines.Info machines;
        final RecipeChoices choices;
        final RecipeRules rules;
        final io.github.miguelsilvaporto.sccport.tag.NetworkTags tags;
        final RecipeSource base;
        final RecipeSource source;
        final List<LogicPlan.RouteEntry> routes;
        try {
            liveStock = Collections.unmodifiableMap(
                io.github.miguelsilvaporto.sccport.order.OrderReservations.stockForPlanning(world, view, view.list()));
            liveFluids = fluidSnapshot(view);
            machines = NetworkMachines.scan(world, view);
            base = machines.source(preparer);
            routes = routeEntries == null ? Collections.<LogicPlan.RouteEntry>emptyList()
                : new ArrayList<LogicPlan.RouteEntry>(routeEntries);
            source = routes.isEmpty() ? base : LogicRoute.source(base, machines.machineTypes(), routes);
            RecipeChoices raw = owner == null ? RecipeChoices.NONE : OrderChoices.choicesFor(world, owner);
            choices = stripRouteOutputs(raw, routes);
            rules = ControllerRules.recipeRules(world, view);
            tags = ControllerRules.networkTags(world, view);
        } catch (RuntimeException exception) {
            LOG.warn("Could not snapshot network for logic order", exception);
            return false;
        }
        final Set<String> machineTypes = Collections
            .unmodifiableSet(new LinkedHashSet<String>(machines.machineTypes()));
        final Set<ItemKey> tools = Collections.unmodifiableSet(new LinkedHashSet<ItemKey>(machines.heldTools()));
        final Set<String> circuits = Collections
            .unmodifiableSet(new LinkedHashSet<String>(machines.selectableCircuitTypes()));
        final ItemStack stack = target.toStack(1);
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        final RecipeSource rawBase = base;
        worker().submit(new OrderWorker.Job<PlanOutcome>() {

            @Override
            public PlanOutcome run() {
                if (!routes.isEmpty()) {
                    String unrunnable = LogicRoute.firstUnrunnable(rawBase, machineTypes, routes);
                    if (unrunnable != null) {
                        return PlanOutcome.failed("route\u0001" + unrunnable);
                    }
                }
                try {
                    CraftPlan plan = OrderPlanning.planCraft(
                        stack,
                        amount,
                        liveStock,
                        source,
                        liveFluids,
                        FluidOption.AUTO,
                        liveStock,
                        tools,
                        circuits,
                        choices,
                        PlanEnvironment.DEFAULT,
                        rules,
                        tags,
                        null);
                    if (plan != null && plan.isPossible()) {
                        return PlanOutcome.success(plan);
                    }
                    if (plan == null) {
                        return PlanOutcome.failed("norecipe");
                    }
                    if (plan.getProblem() == PlanProblem.RECIPES_NOT_READY) {
                        return PlanOutcome.failed("noplanner");
                    }
                    String gap = gapText(plan);
                    if (gap != null && !gap.isEmpty()) {
                        return PlanOutcome.failed("missing\u0001" + gap);
                    }
                    return PlanOutcome.failed("norecipe");
                } catch (Throwable failure) {
                    LOG.warn("Logic order plan failed", failure);
                    return PlanOutcome.failed("norecipe");
                }
            }
        }, new OrderWorker.Done<PlanOutcome>() {

            @Override
            public void done(PlanOutcome outcome, Throwable error) {
                deliver(
                    world,
                    x,
                    y,
                    z,
                    nodeId,
                    error != null || outcome == null ? PlanOutcome.failed("norecipe") : outcome);
            }
        });
        return true;
    }

    private static void deliver(World world, int x, int y, int z, int nodeId, PlanOutcome outcome) {
        try {
            if (world == null || world.isRemote) {
                return;
            }
            if (!world.blockExists(x, y, z)) {
                return;
            }
            TileEntity tile = world.getTileEntity(x, y, z);
            if (tile instanceof TileEntityLogicCalculator) {
                ((TileEntityLogicCalculator) tile).applyPlanOutcome(nodeId, outcome, world.getTotalWorldTime());
            }
        } catch (Throwable failure) {
            LOG.warn("Could not deliver logic plan outcome", failure);
        }
    }

    private static RecipeChoices stripRouteOutputs(RecipeChoices choices, List<LogicPlan.RouteEntry> routes) {
        RecipeChoices result = choices == null ? RecipeChoices.NONE : choices;
        if (routes == null || routes.isEmpty()) {
            return result;
        }
        for (LogicPlan.RouteEntry entry : routes) {
            if (entry == null || entry.item() == null
                || !entry.item()
                    .isItem()) {
                continue;
            }
            ItemKey output = entry.item()
                .item();
            if (output != null) {
                result = result.withRecipe(output, null);
            }
        }
        return result;
    }

    private static String gapText(CraftPlan plan) {
        StringBuilder out = new StringBuilder();
        int entries = 0;
        for (Map.Entry<ItemKey, Long> entry : plan.getMissingItems()
            .entrySet()) {
            if (entries >= 4) {
                break;
            }
            ItemKey key = entry.getKey();
            Long amount = entry.getValue();
            if (key == null || amount == null || amount.longValue() <= 0L) {
                continue;
            }
            LogicItemKey encoded = LogicItemKey.ofItem(key);
            if (out.length() > 0) {
                out.append('\u0002');
            }
            out.append(amount.longValue())
                .append("x i:")
                .append(encoded == null ? "?" : encoded.encode());
            entries++;
        }
        for (Map.Entry<FluidKey, Long> entry : plan.getMissingFluids()
            .entrySet()) {
            if (entries >= 4) {
                break;
            }
            FluidKey key = entry.getKey();
            Long amount = entry.getValue();
            if (key == null || amount == null || amount.longValue() <= 0L) {
                continue;
            }
            TerminalFluidKey fluidKey = TerminalFluidKey.of(key.getFluid(), key.getTag());
            LogicItemKey encoded = LogicItemKey.ofFluid(fluidKey);
            if (out.length() > 0) {
                out.append('\u0002');
            }
            out.append(amount.longValue())
                .append("x f:")
                .append(encoded == null ? "?" : encoded.encode());
            entries++;
        }
        return out.toString();
    }

    private static FluidStore fluidSnapshot(NetworkView view) {
        final Map<FluidKey, Long> amounts = new LinkedHashMap<FluidKey, Long>();
        for (Map.Entry<TerminalFluidKey, Long> entry : new NetworkFluids(view).list()
            .entrySet()) {
            TerminalFluidKey key = entry.getKey();
            Long amount = entry.getValue();
            if (key == null || amount == null || amount.longValue() <= 0L) {
                continue;
            }
            FluidKey fluid = FluidKey.of(key.getFluid(), key.getTag());
            if (fluid != null) {
                Long current = amounts.get(fluid);
                amounts.put(fluid, Long.valueOf((current == null ? 0L : current.longValue()) + amount.longValue()));
            }
        }
        return new FluidStore() {

            @Override
            public long getAmount(FluidKey fluid) {
                Long amount = amounts.get(fluid);
                return amount == null ? 0L : Math.max(0L, amount.longValue());
            }

            @Override
            public long drain(FluidKey fluid, long amount, boolean simulate) {
                return simulate ? Math.max(0L, Math.min(amount, getAmount(fluid))) : 0L;
            }

            @Override
            public long fill(FluidKey fluid, long amount, boolean simulate) {
                return 0L;
            }
        };
    }

    /** True for the terminal blocks that satisfy the Order node's "needs a terminal" rule. */
    public static boolean isTerminal(TileEntity tile) {
        return tile instanceof TileEntityStorageTerminal || tile instanceof TileEntityCraftingTerminal
            || tile instanceof TileEntityTerminalPanel;
    }

    /** First loaded terminal of the network, or null. */
    public static NetworkView.Site terminalSite(World world, NetworkView view) {
        if (world == null || view == null) {
            return null;
        }
        for (NetworkView.Site site : view.sites()) {
            try {
                if (!world.blockExists(site.x(), site.y(), site.z())) {
                    continue;
                }
                TileEntity tile = world.getTileEntity(site.x(), site.y(), site.z());
                if (isTerminal(tile)) {
                    return site;
                }
            } catch (RuntimeException ignored) {
                // skip broken site
            }
        }
        return null;
    }

    /**
     * Known recipes that produce or consume one item on this network, encoded for the route
     * editor. Runs on the server thread for one user interaction only; capped at 64 rows.
     */
    public static String routeRecipes(World world, NetworkView view, String queryText) {
        LogicItemKey query = LogicItemKey.decode(queryText);
        if (query == null || !query.isItem() || query.item() == null) {
            return "";
        }
        RecipePreparer preparer = RecipePreparer.current();
        if (preparer == null || !preparer.isReady()) {
            return "";
        }
        try {
            NetworkMachines.Info info = NetworkMachines.scan(world, view);
            RecipeSource source = info.source(preparer);
            List<LogicRouteInfo.Recipe> rows = new ArrayList<LogicRouteInfo.Recipe>();
            Set<String> seen = new LinkedHashSet<String>();
            addRecipes(rows, seen, source.recipesFor(query.item()), query);
            if (rows.size() < 64) {
                int inspected = 0;
                for (ItemKey output : source.outputKeys()) {
                    if (rows.size() >= 64 || inspected >= 20000) {
                        break;
                    }
                    List<CraftRecipe> recipes = source.recipesFor(output);
                    if (recipes == null) {
                        continue;
                    }
                    for (CraftRecipe recipe : recipes) {
                        if (rows.size() >= 64 || inspected++ >= 20000) {
                            break;
                        }
                        if (recipe != null && !recipeUses(recipe, query.item())) {
                            continue;
                        }
                        addRecipe(rows, seen, recipe, query);
                    }
                }
            }
            return LogicRouteInfo.encodeList(rows);
        } catch (RuntimeException error) {
            LOG.warn("Could not list route recipes", error);
            return "";
        }
    }

    private static void addRecipes(List<LogicRouteInfo.Recipe> rows, Set<String> seen, List<CraftRecipe> recipes,
        LogicItemKey query) {
        if (recipes == null) {
            return;
        }
        for (CraftRecipe recipe : recipes) {
            if (rows.size() >= 64) {
                break;
            }
            addRecipe(rows, seen, recipe, query);
        }
    }

    private static void addRecipe(List<LogicRouteInfo.Recipe> rows, Set<String> seen, CraftRecipe recipe,
        LogicItemKey query) {
        if (recipe == null || rows.size() >= 64) {
            return;
        }
        String key = recipe.getId() + "\u0000" + recipe.getOutputKey();
        if (!seen.add(key)) {
            return;
        }
        LogicRouteInfo.Recipe row = LogicRouteInfo.of(recipe);
        if (row != null && row.uses(query)) {
            rows.add(row);
        }
    }

    private static boolean recipeUses(CraftRecipe recipe, ItemKey query) {
        List<Ingredient> ingredients = recipe.getIngredients();
        if (ingredients == null) {
            return false;
        }
        for (Ingredient ingredient : ingredients) {
            if (ingredient == null) {
                continue;
            }
            for (net.minecraft.item.ItemStack stack : ingredient.getAccepted()) {
                ItemKey key = ItemKey.of(stack);
                if (key != null && key.equals(query)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** True when the view has a site at this position. */
    public static boolean inView(NetworkView view, int x, int y, int z) {
        if (view == null) {
            return false;
        }
        for (NetworkView.Site site : view.sites()) {
            if (site.x() == x && site.y() == y && site.z() == z) {
                return true;
            }
        }
        return false;
    }
}
