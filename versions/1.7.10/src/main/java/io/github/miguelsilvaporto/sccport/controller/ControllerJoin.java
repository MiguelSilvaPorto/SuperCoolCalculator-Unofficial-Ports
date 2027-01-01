/*
 * Join between the controller engine and the rest of the port: upgrades of every Upgradable
 * block, upgrade stones and autocrafting. Adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), NetworkUpgrade and FuelOrders/ItemGraph glue; see
 * licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.controller;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import net.minecraft.block.Block;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import io.github.miguelsilvaporto.sccport.accelerator.BlockJobAccelerator;
import io.github.miguelsilvaporto.sccport.accelerator.JobAccelerators;
import io.github.miguelsilvaporto.sccport.block.BlockTransferCalculator;
import io.github.miguelsilvaporto.sccport.breaking.BlockBreakingCalculator;
import io.github.miguelsilvaporto.sccport.craft.CraftExecutor;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.ExecutionResult;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.PlanEnvironment;
import io.github.miguelsilvaporto.sccport.craft.PlanProblem;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipePreparer;
import io.github.miguelsilvaporto.sccport.craft.RecipeRules;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.crafter.BlockCalculationCrafter;
import io.github.miguelsilvaporto.sccport.crafter.CrafterProxy;
import io.github.miguelsilvaporto.sccport.diagnostics.SccLog;
import io.github.miguelsilvaporto.sccport.fluid.NetworkFluids;
import io.github.miguelsilvaporto.sccport.logic.BlockLogicCalculator;
import io.github.miguelsilvaporto.sccport.order.NetworkPlanner;
import io.github.miguelsilvaporto.sccport.order.OrderServer;
import io.github.miguelsilvaporto.sccport.order.OrderWorker;
import io.github.miguelsilvaporto.sccport.processing.BlockProcessingCalculator;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.fluid.TerminalFluidKey;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.TierUpgrades;
import io.github.miguelsilvaporto.sccport.tier.Upgradable;

/**
 * The single join class that connects the controller engine to the port:
 * <ul>
 * <li>{@link ControllerHooks.TierAccess} sees every block that implements {@link Upgradable},
 * keeps its settings through {@link TierUpgrades#swap} and reports the transfer calculator group
 * and its tier-scaled base power cost;</li>
 * <li>{@link ControllerHooks.StoneAccess} returns the single-step upgrade stones of the tier
 * package;</li>
 * <li>{@link ControllerHooks.AutocraftingProvider} plans read-only with
 * {@link CraftPlanner} and {@link RecipePreparer}, and orders through {@link CraftExecutor} on the
 * live network. Anything the network refuses after a failed craft is tried once more and then
 * dropped at the controller - never silently swallowed.</li>
 * </ul>
 */
public final class ControllerJoin {

    private static final Logger LOG = LogManager.getLogger("scc_unofficial");
    private static final Map<TileEntityCalculatorController, OrderStates> LIVE_ORDERS = Collections
        .synchronizedMap(new WeakHashMap<TileEntityCalculatorController, OrderStates>());

    /** Destination for crafted items that neither storage nor a retry would take back. */
    public interface HomelessSink {

        void drop(ItemKey item, long amount);
    }

    private static final class OrderStates {

        private final Map<ItemKey, Autocrafting.OrderState> states = new ConcurrentHashMap<ItemKey, Autocrafting.OrderState>();
        private final Map<ItemKey, Long> tokens = new ConcurrentHashMap<ItemKey, Long>();
        private final Map<ItemKey, Long> epochs = new ConcurrentHashMap<ItemKey, Long>();
        private final Map<ItemKey, Autocrafting.CraftProbe> failures = new ConcurrentHashMap<ItemKey, Autocrafting.CraftProbe>();
        private final AtomicLong nextToken = new AtomicLong();
        /** Orders that a Calculation Crafter works on. */
        private final Map<ItemKey, java.util.function.BooleanSupplier> queued = new ConcurrentHashMap<ItemKey, java.util.function.BooleanSupplier>();

        synchronized void finishQueued(ItemKey item, long token, java.util.function.BooleanSupplier working) {
            if (isCurrent(item, token)) {
                states.put(item, Autocrafting.OrderState.RUNNING);
                queued.put(item, working);
            }
        }

        synchronized Autocrafting.OrderState get(ItemKey item) {
            if (item == null) {
                return Autocrafting.OrderState.NONE;
            }
            Autocrafting.OrderState state = states.get(item);
            if (state == null) {
                return Autocrafting.OrderState.NONE;
            }
            Long epoch = epochs.get(item);
            if ((state == Autocrafting.OrderState.QUEUED || state == Autocrafting.OrderState.RUNNING)
                && (epoch == null || epoch.longValue() != OrderServer.sessionEpoch())) {
                clearLocked(item);
                return Autocrafting.OrderState.NONE;
            }
            java.util.function.BooleanSupplier working = state == Autocrafting.OrderState.RUNNING ? queued.get(item)
                : null;
            if (working != null && !working.getAsBoolean()) {
                queued.remove(item);
                states.put(item, Autocrafting.OrderState.DONE);
                return Autocrafting.OrderState.DONE;
            }
            return state;
        }

        synchronized boolean inFlight(ItemKey item) {
            Autocrafting.OrderState state = get(item);
            return state == Autocrafting.OrderState.QUEUED || state == Autocrafting.OrderState.RUNNING;
        }

        synchronized long begin(ItemKey item) {
            if (item == null || inFlight(item)) {
                return 0L;
            }
            long token = nextToken.incrementAndGet();
            tokens.put(item, Long.valueOf(token));
            epochs.put(item, Long.valueOf(OrderServer.sessionEpoch()));
            states.put(item, Autocrafting.OrderState.QUEUED);
            failures.remove(item);
            return token;
        }

        synchronized boolean isCurrent(ItemKey item, long token) {
            if (item == null) {
                return false;
            }
            Long current = tokens.get(item);
            Autocrafting.OrderState state = states.get(item);
            return current != null && current.longValue() == token
                && (state == Autocrafting.OrderState.QUEUED || state == Autocrafting.OrderState.RUNNING);
        }

        synchronized void finishDone(ItemKey item, long token) {
            if (isCurrent(item, token)) {
                states.put(item, Autocrafting.OrderState.DONE);
            }
        }

        synchronized void finishFailed(ItemKey item, long token) {
            if (isCurrent(item, token)) {
                states.put(item, Autocrafting.OrderState.FAILED);
            }
        }

        synchronized void finishPlanFailure(ItemKey item, long token, Autocrafting.CraftProbe failure) {
            if (isCurrent(item, token)) {
                states.remove(item);
                tokens.remove(item);
                epochs.remove(item);
                if (failure != null) {
                    failures.put(item, failure);
                }
            }
        }

        synchronized void finishStale(ItemKey item, long token) {
            if (isCurrent(item, token)) {
                clearLocked(item);
            }
        }

        synchronized Autocrafting.CraftProbe takeFailure(ItemKey item) {
            return item == null ? null : failures.remove(item);
        }

        synchronized void set(ItemKey item, Autocrafting.OrderState state) {
            if (item == null) {
                return;
            }
            if (state == null || state == Autocrafting.OrderState.NONE) {
                clearLocked(item);
            } else {
                states.put(item, state);
                epochs.put(item, Long.valueOf(OrderServer.sessionEpoch()));
            }
        }

        private void clearLocked(ItemKey item) {
            states.remove(item);
            tokens.remove(item);
            epochs.remove(item);
            queued.remove(item);
        }
    }

    private ControllerJoin() {}

    /** Registers all three joins; called once from {@code SccPort.preInit}. */
    public static void register() {
        ControllerHooks.setTierAccess(new LiveTierAccess());
        ControllerHooks.setStoneAccess(new LiveStoneAccess());
        ControllerHooks.setAutocraftingProvider(new LiveAutocraftingProvider());
    }

    static ControllerTier toController(SccTier tier) {
        return tier == null ? null : ControllerTier.byId(tier.id());
    }

    static SccTier toPort(ControllerTier tier) {
        return tier == null ? null : SccTier.byId(tier.id());
    }

    static UpgradeGroup groupFor(Block block) {
        if (block instanceof BlockTransferCalculator) {
            return UpgradeGroup.TRANSFER;
        }
        if (block instanceof BlockProcessingCalculator) {
            return UpgradeGroup.PROCESSING;
        }
        if (block instanceof BlockBreakingCalculator) {
            return UpgradeGroup.BREAKING;
        }
        if (block instanceof BlockCalculationCrafter) {
            return UpgradeGroup.CRAFTER;
        }
        if (block instanceof Upgradable) {
            return UpgradeGroup.OTHER;
        }
        return null;
    }

    /**
     * Autocrafting over the craft package for one live store and recipe source. Exposed so the
     * controller tests can run the real planner/executor without starting a world.
     */
    public static Autocrafting autocrafting(ItemStore items, RecipeSource source, FluidStore fluids,
        HomelessSink homeless) {
        return autocrafting(items, source, fluids, homeless, RecipeRules.EMPTY);
    }

    /** Same autocrafting seam obeying the network's recipe rules. */
    public static Autocrafting autocrafting(ItemStore items, RecipeSource source, FluidStore fluids,
        HomelessSink homeless, RecipeRules rules) {
        return autocrafting(items, source, fluids, homeless, rules, null);
    }

    /** Test seam: run the same asynchronous autocrafting on an explicit worker. */
    static Autocrafting autocrafting(ItemStore items, RecipeSource source, FluidStore fluids, HomelessSink homeless,
        RecipeRules rules, OrderWorker worker) {
        return new JoinAutocrafting(
            items,
            source,
            fluids == null ? FluidStore.empty() : fluids,
            homeless,
            new OrderStates(),
            rules,
            null,
            worker,
            null);
    }

    private static final class LiveTierAccess implements ControllerHooks.TierAccess {

        @Override
        public ControllerTier tierAt(World world, int x, int y, int z, int side) {
            if (world == null || side >= 0) {
                return null;
            }
            try {
                if (!world.blockExists(x, y, z)) {
                    return null;
                }
                Block block = world.getBlock(x, y, z);
                if (!(block instanceof Upgradable)) {
                    return null;
                }
                return toController(((Upgradable) block).tier());
            } catch (Throwable ignored) {
                return null;
            }
        }

        @Override
        public boolean upgrade(World world, int x, int y, int z, int side, ControllerTier to) {
            if (world == null || world.isRemote || side >= 0 || to == null) {
                return false;
            }
            try {
                if (!world.blockExists(x, y, z)) {
                    return false;
                }
                Block block = world.getBlock(x, y, z);
                if (!(block instanceof Upgradable)) {
                    return false;
                }
                Upgradable upgradable = (Upgradable) block;
                SccTier current = upgradable.tier();
                SccTier target = toPort(to);
                if (current == null || target == null || target.ordinal() <= current.ordinal()) {
                    return false;
                }
                Block next = upgradable.upgradedBlock(target);
                if (next == null || next == block) {
                    return false;
                }
                boolean changed = TierUpgrades.swap(world, x, y, z, next);
                if (changed) {
                    NetworkCache.invalidate(world);
                }
                return changed;
            } catch (Throwable error) {
                LOG.warn("Could not upgrade block at {}, {}, {}: {}", x, y, z, error.toString());
                return false;
            }
        }

        @Override
        public UpgradeGroup groupOf(World world, int x, int y, int z, int side) {
            if (world == null || side >= 0) {
                return null;
            }
            try {
                if (!world.blockExists(x, y, z)) {
                    return null;
                }
                return groupFor(world.getBlock(x, y, z));
            } catch (Throwable ignored) {
                return null;
            }
        }

        @Override
        public int rawCost(Block block) {
            if (block instanceof BlockTransferCalculator) {
                return ((BlockTransferCalculator) block).rawPowerCostHundredths();
            }
            if (block instanceof BlockProcessingCalculator) {
                return ((BlockProcessingCalculator) block).rawPowerCostHundredths();
            }
            if (block instanceof BlockBreakingCalculator) {
                return ((BlockBreakingCalculator) block).rawPowerCostHundredths();
            }
            if (block instanceof BlockLogicCalculator) {
                return 100;
            }
            if (block instanceof BlockCalculationCrafter) {
                return CrafterProxy.rawCost((BlockCalculationCrafter) block, null);
            }
            if (block instanceof BlockJobAccelerator) {
                return JobAccelerators.RAW_COST_HUNDREDTHS;
            }
            if (block instanceof io.github.miguelsilvaporto.sccport.wormhole.BlockWormholeGate) {
                return 300;
            }
            return 0;
        }
    }

    private static final class LiveStoneAccess implements ControllerHooks.StoneAccess {

        @Override
        public ItemKey stoneFor(ControllerTier stepTier) {
            SccTier step = toPort(stepTier);
            if (step == null) {
                return null;
            }
            Item item = TierUpgrades.stepStone(step);
            return item == null ? null : ItemKey.of(new ItemStack(item, 1, 0));
        }
    }

    private static final class LiveAutocraftingProvider implements ControllerHooks.AutocraftingProvider {

        @Override
        public Autocrafting get(World world, NetworkView view, TileEntityCalculatorController controller) {
            if (view == null) {
                return ControllerHooks.NO_AUTOCRAFTING;
            }
            OrderStates states;
            if (controller == null) {
                states = new OrderStates();
            } else {
                synchronized (LIVE_ORDERS) {
                    states = LIVE_ORDERS.get(controller);
                    if (states == null) {
                        states = new OrderStates();
                        LIVE_ORDERS.put(controller, states);
                    }
                }
            }
            return new JoinAutocrafting(
                view,
                RecipePreparer.current(),
                new NetworkFluidStore(view),
                new ControllerDropSink(world, controller),
                states,
                ControllerRules.recipeRules(world, view),
                ControllerRules.networkTags(world, view),
                null,
                world);
        }
    }

    private static final class ControllerDropSink implements HomelessSink {

        private final World world;
        private final TileEntityCalculatorController controller;

        ControllerDropSink(World world, TileEntityCalculatorController controller) {
            this.world = world;
            this.controller = controller;
        }

        @Override
        public void drop(ItemKey item, long amount) {
            World targetWorld = world != null ? world : (controller == null ? null : controller.getWorldObj());
            if (item == null || item.getItem() == null || amount <= 0L) {
                return;
            }
            if (controller == null || targetWorld == null || targetWorld.isRemote) {
                LOG.error(
                    "Could not drop {} x{} at the controller: controller or server world is missing",
                    item.getItem()
                        .getUnlocalizedName(),
                    Long.valueOf(amount));
                return;
            }
            int maxStack = stackLimit(item);
            double x = controller.xCoord + 0.5D;
            double y = controller.yCoord + 0.5D;
            double z = controller.zCoord + 0.5D;
            long remaining = amount;
            while (remaining > 0L) {
                int chunk = (int) Math.min(remaining, maxStack);
                ItemStack stack = item.toStack(chunk);
                if (stack == null || stack.stackSize <= 0) {
                    break;
                }
                EntityItem entity = new EntityItem(targetWorld, x, y, z, stack);
                entity.delayBeforeCanPickup = 0;
                targetWorld.spawnEntityInWorld(entity);
                remaining -= stack.stackSize;
            }
            if (remaining > 0L) {
                LOG.error(
                    "Dropped only {} of {} {} at the controller",
                    Long.valueOf(amount - remaining),
                    Long.valueOf(amount),
                    item.getItem()
                        .getUnlocalizedName());
            }
        }
    }

    private static final class NetworkFluidStore implements FluidStore {

        private final NetworkView view;
        private NetworkFluids fluids;

        NetworkFluidStore(NetworkView view) {
            this.view = view;
        }

        private NetworkFluids fluids() {
            if (fluids == null) {
                fluids = new NetworkFluids(view);
            }
            return fluids;
        }

        @Override
        public long getAmount(FluidKey fluid) {
            if (fluid == null) {
                return 0L;
            }
            Long amount = fluids().list()
                .get(TerminalFluidKey.of(fluid.getFluid(), fluid.getTag()));
            return amount == null ? 0L : Math.max(0L, amount.longValue());
        }

        @Override
        public long drain(FluidKey fluid, long amount, boolean simulate) {
            if (fluid == null || amount <= 0L) {
                return 0L;
            }
            return Math
                .max(0L, fluids().drain(TerminalFluidKey.of(fluid.getFluid(), fluid.getTag()), amount, simulate));
        }

        @Override
        public long fill(FluidKey fluid, long amount, boolean simulate) {
            if (fluid == null || amount <= 0L) {
                return 0L;
            }
            return Math.max(0L, fluids().fill(TerminalFluidKey.of(fluid.getFluid(), fluid.getTag()), amount, simulate));
        }

        /** Immutable copy of the live tanks, safe for the worker thread. */
        FluidStore snapshot() {
            final Map<FluidKey, Long> amounts = new LinkedHashMap<FluidKey, Long>();
            for (Map.Entry<TerminalFluidKey, Long> entry : fluids().list()
                .entrySet()) {
                TerminalFluidKey key = entry.getKey();
                Long value = entry.getValue();
                if (key == null || value == null || value.longValue() <= 0L) {
                    continue;
                }
                amounts.put(FluidKey.of(key.getFluid(), key.getTag()), value);
            }
            final Map<FluidKey, Long> copy = Collections.unmodifiableMap(amounts);
            return new FluidStore() {

                @Override
                public long getAmount(FluidKey fluid) {
                    Long value = copy.get(fluid);
                    return value == null ? 0L : value.longValue();
                }

                @Override
                public long drain(FluidKey fluid, long amount, boolean simulate) {
                    if (!simulate || fluid == null || amount <= 0L) {
                        return 0L;
                    }
                    return Math.max(0L, Math.min(amount, getAmount(fluid)));
                }

                @Override
                public long fill(FluidKey fluid, long amount, boolean simulate) {
                    return 0L;
                }
            };
        }
    }

    /** Plans with the machines of a live network, or with the given recipes alone where there is no world. */
    private static final class Planner {

        private final NetworkPlanner network;
        private final RecipeSource recipes;
        private final io.github.miguelsilvaporto.sccport.tag.NetworkTags tags;

        Planner(NetworkPlanner network, RecipeSource recipes, io.github.miguelsilvaporto.sccport.tag.NetworkTags tags) {
            this.network = network;
            this.recipes = recipes;
            this.tags = tags;
        }

        RecipeSource source() {
            return network == null ? recipes : network.source();
        }

        CraftPlan plan(ItemStack target, long amount, Map<ItemKey, Long> stock, FluidStore fluids, RecipeRules rules) {
            if (network != null) {
                return network.plan(
                    target,
                    amount,
                    stock,
                    fluids,
                    Collections.<ItemKey, Long>emptyMap(),
                    RecipeChoices.NONE,
                    rules);
            }
            return CraftPlanner.plan(
                target,
                amount,
                stock,
                recipes,
                fluids,
                FluidOption.AUTO,
                Collections.<ItemKey>emptyList(),
                Collections.<ItemKey, Long>emptyMap(),
                Collections.<ItemKey>emptySet(),
                Collections.<String>emptySet(),
                RecipeChoices.NONE,
                PlanEnvironment.DEFAULT,
                rules,
                tags,
                null);
        }
    }

    private static final class JoinAutocrafting implements AsyncAutocrafting {

        private static final Map<ItemKey, Long> NO_ITEMS = Collections.emptyMap();

        private final ItemStore items;
        private final RecipeSource source;
        private final FluidStore fluids;
        private final HomelessSink homeless;
        private final OrderStates states;
        private final RecipeRules rules;
        private final io.github.miguelsilvaporto.sccport.tag.NetworkTags tags;
        private final OrderWorker worker;
        private final World world;
        private Planner planner;

        JoinAutocrafting(ItemStore items, RecipeSource source, FluidStore fluids, HomelessSink homeless,
            OrderStates states, RecipeRules rules, io.github.miguelsilvaporto.sccport.tag.NetworkTags tags,
            OrderWorker worker, World world) {
            this.items = items;
            this.source = source;
            this.fluids = fluids == null ? FluidStore.empty() : fluids;
            this.homeless = homeless;
            this.states = states == null ? new OrderStates() : states;
            this.rules = rules == null ? RecipeRules.EMPTY : rules;
            this.tags = tags;
            this.worker = worker;
            this.world = world;
        }

        /** The machines of the network are looked up only when there is really something to plan. */
        private Planner planner() {
            if (planner == null) {
                NetworkPlanner network = items instanceof NetworkView ? NetworkPlanner.of(world, (NetworkView) items)
                    : null;
                planner = new Planner(network, source, tags);
            }
            return planner;
        }

        @Override
        public boolean hasPlanner() {
            return items != null && source != null && source.isReady();
        }

        @Override
        public CraftProbe plan(ItemKey item, long amount, Map<ItemKey, Long> stock) {
            try {
                if (item == null || item.getItem() == null || amount <= 0L) {
                    return CraftProbe.partial(0L, NO_ITEMS, NO_ITEMS, "invalid crafting request");
                }
                if (source == null) {
                    return CraftProbe.partial(0L, NO_ITEMS, NO_ITEMS, "no recipe planner");
                }
                if (!source.isReady()) {
                    String reason = source.getNotReadyReason();
                    return CraftProbe.partial(
                        0L,
                        NO_ITEMS,
                        NO_ITEMS,
                        reason == null || reason.isEmpty() ? "recipes are not ready" : reason);
                }
                Map<ItemKey, Long> free = copyStock(stock);
                // The amount is always the part that is still missing after the stones already
                // counted by the caller; letting the target's own stock satisfy it would report a
                // craftable part that never adds anything.
                free.remove(item);
                ItemStack target = item.toStack(1);
                CraftPlan full = planner().plan(target, amount, free, fluids, rules);
                if (full != null && full.isPossible()) {
                    return CraftProbe.of(amount, nonNull(full.getItemsTaken()), NO_ITEMS);
                }
                long best = maximumCraftable(target, amount - 1L, free);
                if (best <= 0L) {
                    return CraftProbe.partial(
                        0L,
                        NO_ITEMS,
                        full == null ? NO_ITEMS : nonNull(full.getMissingItems()),
                        reasonOf(full, "cannot craft " + itemName(item)));
                }
                CraftPlan part = planner().plan(target, best, free, fluids, rules);
                Map<ItemKey, Long> consumed = part != null && part.isPossible() ? nonNull(part.getItemsTaken())
                    : NO_ITEMS;
                Map<ItemKey, Long> left = subtract(free, consumed);
                Map<ItemKey, Long> missing = NO_ITEMS;
                long rest = amount - best;
                if (rest > 0L) {
                    CraftPlan remaining = planner().plan(target, rest, left, fluids, rules);
                    missing = remaining == null ? NO_ITEMS : nonNull(remaining.getMissingItems());
                }
                return CraftProbe.partial(best, consumed, missing, "only " + best + " of " + amount + " craftable");
            } catch (Throwable error) {
                return CraftProbe.partial(0L, NO_ITEMS, NO_ITEMS, String.valueOf(error));
            }
        }

        @Override
        public boolean order(ItemKey item, long amount) {
            if (item == null || item.getItem() == null || amount <= 0L || !hasPlanner()) {
                states.set(item, OrderState.NONE);
                return false;
            }
            try {
                if (planner().source()
                    .recipesFor(item)
                    .isEmpty()) {
                    states.set(item, OrderState.NONE);
                    return false;
                }
            } catch (Throwable error) {
                SccLog.warning(
                    SccLog.Part.ORDER,
                    "Could not check autocrafting recipes for " + item + "; order not started",
                    error);
                states.set(item, OrderState.NONE);
                return false;
            }
            return requestOrder(item, amount, null);
        }

        @Override
        public boolean requestOrder(ItemKey item, long amount, Map<ItemKey, Long> stock) {
            if (item == null || item.getItem() == null || amount <= 0L || !hasPlanner()) {
                states.set(item, OrderState.NONE);
                return false;
            }
            if (states.inFlight(item)) {
                return false;
            }
            final Map<ItemKey, Long> live;
            try {
                live = copyStock(items.list());
            } catch (Throwable error) {
                SccLog.warning(
                    SccLog.Part.ORDER,
                    "Could not read network stock for autocrafting " + item + "; order not started",
                    error);
                states.set(item, OrderState.NONE);
                return false;
            }
            final long token = states.begin(item);
            if (token == 0L) {
                return false;
            }
            final Map<ItemKey, Long> free = copyStock(live);
            free.remove(item);
            final Map<ItemKey, Long> planningStock = Collections.unmodifiableMap(free);
            final long targetCount = live.containsKey(item) ? live.get(item)
                .longValue() : 0L;
            final long epoch = OrderServer.sessionEpoch();
            final FluidStore plannedFluids = snapshotFluids(fluids);
            final RecipeRules plannedRules = rules.copy();
            final Planner planner = planner();
            final ItemStack target = item.toStack(1);
            try {
                OrderWorker.Job<CraftPlan> job = new OrderWorker.Job<CraftPlan>() {

                    @Override
                    public CraftPlan run() {
                        return planner.plan(target, amount, planningStock, plannedFluids, plannedRules);
                    }
                };
                OrderWorker.Done<CraftPlan> done = new OrderWorker.Done<CraftPlan>() {

                    @Override
                    public void done(CraftPlan plan, Throwable error) {
                        completeOrder(item, token, epoch, targetCount, plan, error);
                    }
                };
                if (worker != null) {
                    worker.submit(job, done);
                } else {
                    OrderServer.submitControllerJob(job, done);
                }
            } catch (Throwable error) {
                SccLog.warning(SccLog.Part.ORDER, "Could not submit autocrafting plan for " + item, error);
                states.finishPlanFailure(item, token, CraftProbe.cannot(String.valueOf(error)));
                return false;
            }
            return true;
        }

        @Override
        public CraftProbe takePlanFailure(ItemKey item) {
            return states.takeFailure(item);
        }

        @Override
        public OrderState state(ItemKey item) {
            return states.get(item);
        }

        private void completeOrder(final ItemKey item, final long token, final long epoch, final long targetCount,
            final CraftPlan plan, final Throwable error) {
            if (epoch != OrderServer.sessionEpoch()) {
                states.finishStale(item, token);
                return;
            }
            if (!states.isCurrent(item, token)) {
                return;
            }
            if (!hasPlanner()) {
                states.finishStale(item, token);
                return;
            }
            if (error != null) {
                LOG.warn("Could not craft {}: {}", itemName(item), error.toString());
                states.finishPlanFailure(item, token, CraftProbe.cannot(String.valueOf(error)));
                return;
            }
            if (plan == null || !plan.isPossible()) {
                states.finishPlanFailure(
                    item,
                    token,
                    CraftProbe.partial(
                        0L,
                        NO_ITEMS,
                        plan == null ? NO_ITEMS : nonNull(plan.getMissingItems()),
                        reasonOf(plan, "cannot craft " + itemName(item))));
                return;
            }
            final Map<ItemKey, Long> current;
            try {
                current = copyStock(items.list());
            } catch (Throwable listError) {
                SccLog.warning(
                    SccLog.Part.ORDER,
                    "Could not read network stock after autocrafting " + item + "; order discarded",
                    listError);
                states.finishStale(item, token);
                return;
            }
            long nowTarget = current.containsKey(item) ? current.get(item)
                .longValue() : 0L;
            boolean fresh;
            try {
                fresh = nowTarget == targetCount && stillHasInputs(current, plan) && stillHasFluids(plan);
            } catch (Throwable freshError) {
                SccLog.warning(
                    SccLog.Part.ORDER,
                    "Could not check autocrafting inputs for " + item + "; order discarded",
                    freshError);
                fresh = false;
            }
            if (!fresh) {
                // The network changed while the worker was planning; discard the stale answer.
                states.finishStale(item, token);
                return;
            }
            if (items instanceof NetworkView && io.github.miguelsilvaporto.sccport.crafter.CrafterOrderRouting
                .lacksCrafter((NetworkView) items, plan)) {
                states.finishFailed(item, token);
                return;
            }
            if (items instanceof NetworkView && !((NetworkView) items).sites()
                .isEmpty()) {
                final NetworkView network = (NetworkView) items;
                final World world = io.github.miguelsilvaporto.sccport.crafter.CrafterOrderRouting.worldOf(network);
                NetworkView.Site site = network.sites()
                    .iterator()
                    .next();
                final long id = world == null ? -1L
                    : io.github.miguelsilvaporto.sccport.crafter.CrafterOrderRouting.queue(
                        world,
                        network,
                        site.x(),
                        site.y(),
                        site.z(),
                        item,
                        plan.getTargetAmount(),
                        "controller",
                        true,
                        plan);
                if (id > 0L) {
                    states.finishQueued(
                        item,
                        token,
                        () -> io.github.miguelsilvaporto.sccport.order.OrderQueue.alive(world, network, id));
                    return;
                }
                if (id == 0L) {
                    states.finishFailed(item, token);
                    return;
                }
            }
            ExecutionResult result = null;
            try {
                result = CraftExecutor.execute(plan, items, fluids);
            } catch (Throwable executeError) {
                LOG.warn("Could not craft {}: {}", itemName(item), executeError.toString());
                states.finishFailed(item, token);
                return;
            }
            if (result != null && result.isSuccess()) {
                states.finishDone(item, token);
                return;
            }
            if (result != null) {
                returnHomeless(result.getHomeless());
            }
            states.finishFailed(item, token);
        }

        private static FluidStore snapshotFluids(FluidStore live) {
            if (live instanceof NetworkFluidStore) {
                return ((NetworkFluidStore) live).snapshot();
            }
            return live == null ? FluidStore.empty() : live;
        }

        private static boolean stillHasInputs(Map<ItemKey, Long> current, CraftPlan plan) {
            for (Map.Entry<ItemKey, Long> entry : plan.getItemsTaken()
                .entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null) {
                    continue;
                }
                long have = current.containsKey(entry.getKey()) ? current.get(entry.getKey())
                    .longValue() : 0L;
                if (have < entry.getValue()
                    .longValue()) {
                    return false;
                }
            }
            return true;
        }

        private boolean stillHasFluids(CraftPlan plan) {
            for (Map.Entry<FluidKey, Long> entry : plan.getFluidUsed()
                .entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null) {
                    continue;
                }
                if (fluids.getAmount(entry.getKey()) < entry.getValue()
                    .longValue()) {
                    return false;
                }
            }
            return true;
        }

        private long maximumCraftable(ItemStack target, long maximum, Map<ItemKey, Long> stock) {
            if (maximum <= 0L) {
                return 0L;
            }
            long low = 0L;
            long high = maximum;
            while (low < high) {
                long span = high - low;
                long mid = low + span / 2L + span % 2L;
                if (possible(target, mid, stock)) {
                    low = mid;
                } else {
                    high = mid - 1L;
                }
            }
            return low;
        }

        private boolean possible(ItemStack target, long amount, Map<ItemKey, Long> stock) {
            CraftPlan plan = planner().plan(target, amount, stock, fluids, rules);
            return plan != null && plan.isPossible();
        }

        private void returnHomeless(Map<ItemKey, Long> homelessItems) {
            if (homelessItems == null || homelessItems.isEmpty()) {
                return;
            }
            for (Map.Entry<ItemKey, Long> entry : homelessItems.entrySet()) {
                ItemKey key = entry.getKey();
                Long value = entry.getValue();
                if (key == null || value == null || value.longValue() <= 0L) {
                    continue;
                }
                long remaining = insertIntoNetwork(key, value.longValue());
                if (remaining > 0L && homeless != null) {
                    try {
                        homeless.drop(key, remaining);
                    } catch (Throwable error) {
                        LOG.error(
                            "Could not drop {} x{} at the controller: {}",
                            itemName(key),
                            Long.valueOf(remaining),
                            error.toString());
                    }
                }
            }
        }

        private long insertIntoNetwork(ItemKey key, long amount) {
            long remaining = amount;
            int maxStack = stackLimit(key);
            while (remaining > 0L) {
                int chunk = (int) Math.min(remaining, maxStack);
                ItemStack stack = key.toStack(chunk);
                if (stack == null || stack.stackSize <= 0) {
                    break;
                }
                int offered = stack.stackSize;
                ItemStack left;
                try {
                    left = items.insert(stack, false);
                } catch (Throwable error) {
                    break;
                }
                int leftCount = left == null ? 0 : Math.max(0, left.stackSize);
                int moved = offered - leftCount;
                if (moved <= 0) {
                    break;
                }
                remaining -= moved;
            }
            return remaining;
        }

        private static Map<ItemKey, Long> copyStock(Map<ItemKey, Long> stock) {
            Map<ItemKey, Long> result = new LinkedHashMap<ItemKey, Long>();
            if (stock == null) {
                return result;
            }
            for (Map.Entry<ItemKey, Long> entry : stock.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null
                    && entry.getValue()
                        .longValue() > 0L) {
                    result.put(entry.getKey(), entry.getValue());
                }
            }
            return result;
        }

        private static Map<ItemKey, Long> nonNull(Map<ItemKey, Long> map) {
            return map == null ? NO_ITEMS : map;
        }

        private static Map<ItemKey, Long> subtract(Map<ItemKey, Long> stock, Map<ItemKey, Long> used) {
            Map<ItemKey, Long> result = new LinkedHashMap<ItemKey, Long>(stock);
            if (used == null) {
                return result;
            }
            for (Map.Entry<ItemKey, Long> entry : used.entrySet()) {
                ItemKey key = entry.getKey();
                Long count = entry.getValue();
                if (key == null || count == null || count.longValue() <= 0L) {
                    continue;
                }
                Long have = result.get(key);
                long left = (have == null ? 0L : have.longValue()) - count.longValue();
                if (left > 0L) {
                    result.put(key, Long.valueOf(left));
                } else {
                    result.remove(key);
                }
            }
            return result;
        }

        private static String reasonOf(CraftPlan plan, String fallback) {
            if (plan == null) {
                return fallback;
            }
            String message = plan.getProblemMessage();
            if (message != null && !message.isEmpty()) {
                return message;
            }
            if (plan.getProblem() != null && plan.getProblem() != PlanProblem.NONE) {
                return plan.getProblem()
                    .name();
            }
            return fallback;
        }

        private static String itemName(ItemKey key) {
            if (key == null || key.getItem() == null) {
                return "unknown item";
            }
            try {
                return key.getItem()
                    .getUnlocalizedName();
            } catch (Throwable ignored) {
                return "unknown item";
            }
        }
    }

    private static int stackLimit(ItemKey key) {
        try {
            ItemStack one = key.toStack(1);
            int limit = one == null ? 0 : one.getMaxStackSize();
            return limit > 0 ? limit : 64;
        } catch (Throwable ignored) {
            return 64;
        }
    }
}
