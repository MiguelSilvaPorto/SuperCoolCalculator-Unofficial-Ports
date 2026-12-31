package io.github.miguelsilvaporto.sccport.fluid;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidContainerItem;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.StorageLogic;

/**
 * Moves fluid between a {@link FluidNetwork} and held/inventory fluid containers (buckets, cells
 * and tank items). The input item and the network are never left in a half-changed state: the
 * quantity moved is measured, any excess is restored, and an inventory result that cannot be
 * placed makes that container's step not happen.
 *
 * <p>
 * {@link Env} is the production Forge stack/container-registry path; tests inject their own stack
 * factory and registry double because Forge's FluidStack constructor needs the game bootstrap.
 */
public final class FluidContainers {

    public static final long BUCKET_AMOUNT = 1000L;
    private static final int MAX_UNITS_PER_CALL = 4096;
    private static final int MAX_RECONCILE_STEPS = 8;

    static final Env DEFAULT = new Env(FluidStackFactory.FORGE, ForgeFluidContainerRegistry.INSTANCE);

    private FluidContainers() {}

    static final class Env {

        final FluidStackFactory stacks;
        final FluidContainerRegistryAccess registry;

        Env(FluidStackFactory stacks, FluidContainerRegistryAccess registry) {
            this.stacks = stacks;
            this.registry = registry;
        }
    }

    public static final class ContainerResult {

        private final long moved;
        private final ItemStack container;

        ContainerResult(long moved, ItemStack container) {
            this.moved = moved;
            this.container = container;
        }

        /** Fluid actually moved in mB. */
        public long getMoved() {
            return moved;
        }

        /** Resulting one-item container stack (a copy); unchanged when moved is zero. */
        public ItemStack getContainer() {
            return container == null ? null : container.copy();
        }
    }

    private static final class ItemFluid {

        final boolean valid;
        final FluidKey key;
        final long amount;

        ItemFluid(boolean valid, FluidKey key, long amount) {
            this.valid = valid;
            this.key = key;
            this.amount = amount;
        }
    }

    private static final class NetOp {

        final boolean fillNetwork;
        final FluidKey key;
        final long amount;

        NetOp(boolean fillNetwork, FluidKey key, long amount) {
            this.fillNetwork = fillNetwork;
            this.key = key;
            this.amount = amount;
        }
    }

    /** Fill one unit of a container from the network. */
    public static ContainerResult fillContainer(ItemStack container, FluidNetwork network, FluidKey fluid,
        long maxAmount, boolean simulate) {
        return fillContainer(container, network, fluid, maxAmount, simulate, DEFAULT);
    }

    /** Same as above, creating FluidStacks with the given factory (tests and alternate fluid registries). */
    public static ContainerResult fillContainer(ItemStack container, FluidNetwork network, FluidKey fluid,
        long maxAmount, boolean simulate, FluidStackFactory stacks) {
        return fillContainer(
            container,
            network,
            fluid,
            maxAmount,
            simulate,
            new Env(stacks == null ? FluidStackFactory.FORGE : stacks, ForgeFluidContainerRegistry.INSTANCE));
    }

    static ContainerResult fillContainer(ItemStack container, FluidNetwork network, FluidKey fluid, long maxAmount,
        boolean simulate, Env env) {
        ItemStack single = unit(container);
        if (single == null || network == null || fluid == null || maxAmount <= 0L) {
            return unchanged(container);
        }
        Env actual = env == null ? DEFAULT : env;
        if (single.getItem() instanceof IFluidContainerItem) {
            return fillFluidItem(
                single,
                (IFluidContainerItem) single.getItem(),
                network,
                fluid,
                maxAmount,
                simulate,
                actual);
        }
        return fillRegistered(single, network, fluid, maxAmount, simulate, actual);
    }

    /** Empty one unit of a container into the network. */
    public static ContainerResult emptyContainer(ItemStack container, FluidNetwork network, long maxAmount,
        boolean simulate) {
        return emptyContainer(container, network, maxAmount, simulate, DEFAULT);
    }

    static ContainerResult emptyContainer(ItemStack container, FluidNetwork network, long maxAmount, boolean simulate,
        Env env) {
        ItemStack single = unit(container);
        if (single == null || network == null || maxAmount <= 0L) {
            return unchanged(container);
        }
        Env actual = env == null ? DEFAULT : env;
        if (single.getItem() instanceof IFluidContainerItem) {
            return emptyFluidItem(single, (IFluidContainerItem) single.getItem(), network, maxAmount, simulate, actual);
        }
        return emptyRegistered(single, network, maxAmount, simulate, actual);
    }

    /**
     * Fills fillable containers found in the inventory from the network. Each container that can
     * have its result placed is converted; the first result that cannot be placed is not produced.
     * Never drops an item or fluid.
     */
    public static long fillInventory(IInventory inventory, FluidNetwork network, FluidKey fluid, long maxAmount,
        boolean simulate) {
        return fillInventory(inventory, network, fluid, maxAmount, simulate, DEFAULT);
    }

    static long fillInventory(IInventory inventory, FluidNetwork network, FluidKey fluid, long maxAmount,
        boolean simulate, Env env) {
        if (inventory == null || network == null || fluid == null || maxAmount <= 0L) {
            return 0L;
        }
        Env actual = env == null ? DEFAULT : env;
        InventoryCopy copy = InventoryCopy.of(inventory);
        if (copy == null || copy.size() == 0) {
            return 0L;
        }
        FluidNetwork sim = simulatedNetwork(network);
        if (sim.size() == 0) {
            return 0L;
        }
        long remaining = maxAmount;
        long total = 0L;
        int moves = 0;
        List<NetOp> ops = new ArrayList<NetOp>();
        boolean blocked = false;
        while (remaining > 0L && moves < MAX_UNITS_PER_CALL && !blocked) {
            boolean accepted = false;
            for (int slot = 0; slot < copy.size() && remaining > 0L && moves < MAX_UNITS_PER_CALL; slot++) {
                ItemStack stack = copy.getStackInSlot(slot);
                ItemStack single = unit(stack);
                if (single == null) {
                    continue;
                }
                int fillBefore = sim.getFillCursor();
                int drainBefore = sim.getDrainCursor();
                ContainerResult result = fillContainer(single, sim, fluid, remaining, false, actual);
                if (result.getMoved() <= 0L) {
                    continue;
                }
                InventoryCopy trial = copy.copy();
                ItemStack extracted = StorageLogic
                    .extract(Collections.<IInventory>singletonList(trial), single, 1, false);
                ItemStack remainder = null;
                if (extracted != null && extracted.stackSize == 1) {
                    remainder = StorageLogic
                        .insert(Collections.<IInventory>singletonList(trial), result.getContainer(), false);
                }
                if (extracted == null || extracted.stackSize != 1 || remainder != null && remainder.stackSize > 0) {
                    undoSimFill(sim, fluid, result.getMoved(), fillBefore, drainBefore);
                    blocked = true;
                    break;
                }
                copy = trial;
                total += result.getMoved();
                remaining -= result.getMoved();
                moves++;
                ops.add(new NetOp(false, fluid, result.getMoved()));
                accepted = true;
                break;
            }
            if (!accepted && !blocked) {
                break;
            }
        }
        if (total <= 0L) {
            return 0L;
        }
        if (simulate) {
            return total;
        }
        return commitInventory(copy, inventory, network, ops, total);
    }

    /**
     * Empties filled or partially filled containers found in the inventory into the network.
     * Results are placed back into the inventory; a result that cannot be placed is not produced.
     */
    public static long emptyInventory(IInventory inventory, FluidNetwork network, long maxAmount, boolean simulate) {
        return emptyInventory(inventory, network, maxAmount, simulate, DEFAULT);
    }

    static long emptyInventory(IInventory inventory, FluidNetwork network, long maxAmount, boolean simulate, Env env) {
        if (inventory == null || network == null || maxAmount <= 0L) {
            return 0L;
        }
        Env actual = env == null ? DEFAULT : env;
        InventoryCopy copy = InventoryCopy.of(inventory);
        if (copy == null || copy.size() == 0) {
            return 0L;
        }
        FluidNetwork sim = simulatedNetwork(network);
        if (sim.size() == 0) {
            return 0L;
        }
        long remaining = maxAmount;
        long total = 0L;
        int moves = 0;
        List<NetOp> ops = new ArrayList<NetOp>();
        boolean blocked = false;
        while (remaining > 0L && moves < MAX_UNITS_PER_CALL && !blocked) {
            boolean accepted = false;
            for (int slot = 0; slot < copy.size() && remaining > 0L && moves < MAX_UNITS_PER_CALL; slot++) {
                ItemStack stack = copy.getStackInSlot(slot);
                ItemStack single = unit(stack);
                if (single == null) {
                    continue;
                }
                FluidKey key = containerFluidKey(single, actual);
                if (key == null) {
                    continue;
                }
                int fillBefore = sim.getFillCursor();
                int drainBefore = sim.getDrainCursor();
                ContainerResult result = emptyContainer(single, sim, remaining, false, actual);
                if (result.getMoved() <= 0L) {
                    continue;
                }
                InventoryCopy trial = copy.copy();
                ItemStack extracted = StorageLogic
                    .extract(Collections.<IInventory>singletonList(trial), single, 1, false);
                ItemStack remainder = null;
                if (extracted != null && extracted.stackSize == 1) {
                    remainder = StorageLogic
                        .insert(Collections.<IInventory>singletonList(trial), result.getContainer(), false);
                }
                if (extracted == null || extracted.stackSize != 1 || remainder != null && remainder.stackSize > 0) {
                    undoSimEmpty(sim, key, result.getMoved(), fillBefore, drainBefore);
                    blocked = true;
                    break;
                }
                copy = trial;
                total += result.getMoved();
                remaining -= result.getMoved();
                moves++;
                ops.add(new NetOp(true, key, result.getMoved()));
                accepted = true;
                break;
            }
            if (!accepted && !blocked) {
                break;
            }
        }
        if (total <= 0L) {
            return 0L;
        }
        if (simulate) {
            return total;
        }
        return commitInventory(copy, inventory, network, ops, total);
    }

    private static ContainerResult fillFluidItem(ItemStack single, IFluidContainerItem item, FluidNetwork network,
        FluidKey fluid, long maxAmount, boolean simulate, Env env) {
        ItemFluid before = readFluid(item, single);
        if (!before.valid || before.key != null && !before.key.equals(fluid)) {
            return unchanged(single);
        }
        long beforeAmount = before.key == null ? 0L : before.amount;
        int capacity = capacity(item, single);
        if (capacity <= 0) {
            return unchanged(single);
        }
        long space = (long) capacity - beforeAmount;
        if (space <= 0L) {
            return unchanged(single);
        }
        long want = Math.min(space, maxAmount);
        long networkAvailable = network.drain(fluid, want, true);
        if (networkAvailable <= 0L) {
            return unchanged(single);
        }
        long fillRequest = Math.min(want, networkAvailable);
        if (fillRequest > Integer.MAX_VALUE) {
            fillRequest = Integer.MAX_VALUE;
        }
        ItemStack work = single.copy();
        try {
            item.fill(work, env.stacks.create(fluid, (int) fillRequest), true);
        } catch (RuntimeException e) {
            return unchanged(single);
        } catch (LinkageError e) {
            return unchanged(single);
        }
        long gained = itemGain(item, work, fluid, beforeAmount);
        if (gained <= 0L) {
            return unchanged(single);
        }
        if (gained > fillRequest) {
            long removed = removeItemFluid(item, work, fluid, gained - fillRequest);
            gained = itemGain(item, work, fluid, beforeAmount);
            if (gained <= 0L || gained > fillRequest || removed < 0L) {
                return unchanged(single);
            }
        }
        if (simulate) {
            return new ContainerResult(gained, work);
        }
        long networkDrained = network.drain(fluid, gained, false);
        if (networkDrained == gained) {
            return new ContainerResult(gained, work);
        }
        long itemGain = gained;
        long netLoss = Math.max(0L, Math.min(networkDrained, gained));
        for (int step = 0; step < MAX_RECONCILE_STEPS && itemGain != netLoss; step++) {
            if (itemGain > netLoss) {
                long removed = removeItemFluid(item, work, fluid, itemGain - netLoss);
                if (removed > 0L) {
                    itemGain -= removed;
                    continue;
                }
                long extra = network.drain(fluid, itemGain - netLoss, false);
                if (extra > 0L) {
                    netLoss += extra;
                    continue;
                }
                break;
            }
            long restored = network.fill(fluid, netLoss - itemGain, false);
            if (restored > 0L) {
                netLoss -= restored;
                continue;
            }
            long added = addItemFluid(item, work, fluid, netLoss - itemGain, env);
            if (added > 0L) {
                itemGain += added;
                continue;
            }
            break;
        }
        if (itemGain == netLoss && itemGain > 0L) {
            return new ContainerResult(itemGain, work);
        }
        long restored = netLoss > 0L ? network.fill(fluid, netLoss, false) : 0L;
        if (restored < netLoss) {
            FluidFailures.logOnce(
                "FluidContainers",
                new IllegalStateException("container fill could not reconcile " + netLoss + " mB"));
        }
        return unchanged(single);
    }

    private static ContainerResult fillRegistered(ItemStack single, FluidNetwork network, FluidKey fluid,
        long maxAmount, boolean simulate, Env env) {
        int capacity;
        ItemStack filled;
        try {
            if (!env.registry.isEmptyContainer(single)) {
                return unchanged(single);
            }
            capacity = env.registry.getContainerCapacity(env.stacks.create(fluid, 1), single);
            if (capacity <= 0 || maxAmount < capacity) {
                return unchanged(single);
            }
            FluidStack probe = env.stacks.create(fluid, capacity);
            if (network.drain(fluid, capacity, true) < capacity) {
                return unchanged(single);
            }
            filled = env.registry.fillFluidContainer(probe, single);
            if (filled == null || filled.stackSize <= 0) {
                return unchanged(single);
            }
            FluidStack actual = env.registry.getFluidForFilledItem(filled);
            FluidKey actualKey = FluidKey.of(actual);
            if (actual == null || actualKey == null || !actualKey.equals(fluid) || actual.amount != capacity) {
                return unchanged(single);
            }
            filled = filled.copy();
            filled.stackSize = 1;
        } catch (RuntimeException e) {
            return unchanged(single);
        } catch (LinkageError e) {
            return unchanged(single);
        }
        if (simulate) {
            return new ContainerResult(capacity, filled);
        }
        long drained = network.drain(fluid, capacity, false);
        if (drained == capacity) {
            return new ContainerResult(capacity, filled);
        }
        if (drained > 0L) {
            long restored = network.fill(fluid, drained, false);
            if (restored < drained) {
                FluidFailures.logOnce(
                    "FluidContainers",
                    new IllegalStateException(
                        "container fill rollback restored " + restored + " of " + drained + " mB"));
            }
        }
        return unchanged(single);
    }

    private static ContainerResult emptyFluidItem(ItemStack single, IFluidContainerItem item, FluidNetwork network,
        long maxAmount, boolean simulate, Env env) {
        ItemFluid before = readFluid(item, single);
        if (!before.valid || before.key == null || before.amount <= 0L) {
            return unchanged(single);
        }
        FluidKey key = before.key;
        long moveLimit = Math.min(before.amount, maxAmount);
        if (moveLimit <= 0L) {
            return unchanged(single);
        }
        long networkSpace = network.fill(key, moveLimit, true);
        if (networkSpace <= 0L) {
            return unchanged(single);
        }
        long request = Math.min(moveLimit, networkSpace);
        if (request > Integer.MAX_VALUE) {
            request = Integer.MAX_VALUE;
        }
        ItemStack work = single.copy();
        long removed = removeItemFluid(item, work, key, request);
        if (removed <= 0L) {
            return unchanged(single);
        }
        if (removed > request) {
            long restored = addItemFluid(item, work, key, removed - request, env);
            removed -= restored;
            if (removed <= 0L || removed > request) {
                return unchanged(single);
            }
        }
        if (simulate) {
            return new ContainerResult(removed, work);
        }
        long networkFilled = network.fill(key, removed, false);
        if (networkFilled == removed) {
            return new ContainerResult(removed, work);
        }
        long itemLoss = removed;
        long netGain = Math.max(0L, Math.min(networkFilled, removed));
        for (int step = 0; step < MAX_RECONCILE_STEPS && itemLoss != netGain; step++) {
            if (itemLoss > netGain) {
                long missing = itemLoss - netGain;
                long restored = addItemFluid(item, work, key, missing, env);
                if (restored > 0L) {
                    itemLoss -= restored;
                    continue;
                }
                long extra = network.fill(key, missing, false);
                if (extra > 0L) {
                    netGain += extra;
                    continue;
                }
                break;
            }
            long excess = netGain - itemLoss;
            long back = network.drain(key, excess, false);
            if (back > 0L) {
                netGain -= back;
                continue;
            }
            long drained = removeItemFluid(item, work, key, excess);
            if (drained > 0L) {
                itemLoss += drained;
                continue;
            }
            break;
        }
        if (itemLoss == netGain && itemLoss > 0L) {
            return new ContainerResult(itemLoss, work);
        }
        long removedNet = netGain > 0L ? network.drain(key, netGain, false) : 0L;
        if (removedNet < netGain) {
            FluidFailures.logOnce(
                "FluidContainers",
                new IllegalStateException("container empty rollback removed " + removedNet + " of " + netGain + " mB"));
        }
        return unchanged(single);
    }

    private static ContainerResult emptyRegistered(ItemStack single, FluidNetwork network, long maxAmount,
        boolean simulate, Env env) {
        FluidKey key;
        long amount;
        ItemStack empty;
        try {
            FluidStack filledFluid = env.registry.getFluidForFilledItem(single);
            if (filledFluid == null || filledFluid.amount <= 0 || filledFluid.getFluid() == null) {
                return unchanged(single);
            }
            key = FluidKey.of(filledFluid);
            if (key == null) {
                return unchanged(single);
            }
            amount = filledFluid.amount;
            if (amount <= 0L || maxAmount < amount) {
                return unchanged(single);
            }
            empty = env.registry.drainFluidContainer(single);
            if (empty == null || empty.stackSize <= 0) {
                return unchanged(single);
            }
            // No-empty registrations use an empty bucket sentinel; only accept an empty
            // container that really fills back into this same filled item.
            ItemStack refilled = env.registry.fillFluidContainer(env.stacks.create(key, (int) amount), empty);
            if (refilled == null || refilled.stackSize <= 0) {
                return unchanged(single);
            }
            FluidStack refilledFluid = env.registry.getFluidForFilledItem(refilled);
            FluidKey refilledKey = FluidKey.of(refilledFluid);
            if (refilledFluid == null || refilledKey == null
                || !refilledKey.equals(key)
                || !sameItem(ItemKey.of(refilled), ItemKey.of(single))) {
                return unchanged(single);
            }
            if (network.fill(key, amount, true) < amount) {
                return unchanged(single);
            }
            empty = empty.copy();
            empty.stackSize = 1;
        } catch (RuntimeException e) {
            return unchanged(single);
        } catch (LinkageError e) {
            return unchanged(single);
        }
        if (simulate) {
            return new ContainerResult(amount, empty);
        }
        long filled = network.fill(key, amount, false);
        if (filled == amount) {
            return new ContainerResult(amount, empty);
        }
        if (filled > 0L) {
            long removed = network.drain(key, filled, false);
            if (removed < filled) {
                FluidFailures.logOnce(
                    "FluidContainers",
                    new IllegalStateException("container empty rollback removed " + removed + " of " + filled + " mB"));
            }
        }
        return unchanged(single);
    }

    private static ItemFluid readFluid(IFluidContainerItem item, ItemStack stack) {
        try {
            FluidStack fluid = item.getFluid(stack);
            if (fluid == null) {
                return new ItemFluid(true, null, 0L);
            }
            if (fluid.amount <= 0 || fluid.getFluid() == null) {
                return new ItemFluid(true, null, 0L);
            }
            FluidKey key = FluidKey.of(fluid);
            if (key == null) {
                return new ItemFluid(false, null, 0L);
            }
            return new ItemFluid(true, key, fluid.amount);
        } catch (RuntimeException e) {
            return new ItemFluid(false, null, 0L);
        } catch (LinkageError e) {
            return new ItemFluid(false, null, 0L);
        }
    }

    private static int capacity(IFluidContainerItem item, ItemStack stack) {
        try {
            return item.getCapacity(stack);
        } catch (RuntimeException e) {
            return 0;
        } catch (LinkageError e) {
            return 0;
        }
    }

    private static long itemGain(IFluidContainerItem item, ItemStack stack, FluidKey fluid, long beforeAmount) {
        ItemFluid after = readFluid(item, stack);
        if (!after.valid || after.key != null && !after.key.equals(fluid)) {
            return -1L;
        }
        long afterAmount = after.key == null ? 0L : after.amount;
        return afterAmount - beforeAmount;
    }

    private static long removeItemFluid(IFluidContainerItem item, ItemStack stack, FluidKey fluid, long want) {
        if (want <= 0L) {
            return 0L;
        }
        ItemFluid before = readFluid(item, stack);
        if (!before.valid || before.key == null || !before.key.equals(fluid) || before.amount <= 0L) {
            return 0L;
        }
        int request = (int) Math.min(want, before.amount);
        if (request <= 0) {
            return 0L;
        }
        try {
            item.drain(stack, request, true);
        } catch (RuntimeException e) {
            return 0L;
        } catch (LinkageError e) {
            return 0L;
        }
        ItemFluid after = readFluid(item, stack);
        if (!after.valid || after.key != null && !after.key.equals(fluid)) {
            return 0L;
        }
        long afterAmount = after.key == null ? 0L : after.amount;
        long removed = before.amount - afterAmount;
        if (removed <= 0L) {
            return 0L;
        }
        return removed;
    }

    private static long addItemFluid(IFluidContainerItem item, ItemStack stack, FluidKey fluid, long want, Env env) {
        if (want <= 0L) {
            return 0L;
        }
        ItemFluid before = readFluid(item, stack);
        if (!before.valid || before.key != null && !before.key.equals(fluid)) {
            return 0L;
        }
        long beforeAmount = before.key == null ? 0L : before.amount;
        int cap = capacity(item, stack);
        long space = (long) cap - beforeAmount;
        if (space <= 0L) {
            return 0L;
        }
        long request = Math.min(Math.min(want, space), Integer.MAX_VALUE);
        if (request <= 0L) {
            return 0L;
        }
        try {
            item.fill(stack, env.stacks.create(fluid, (int) request), true);
        } catch (RuntimeException e) {
            return 0L;
        } catch (LinkageError e) {
            return 0L;
        }
        long gained = itemGain(item, stack, fluid, beforeAmount);
        if (gained <= 0L) {
            return 0L;
        }
        return gained;
    }

    /** Fluid identity of a filled container item, or null when it is empty/unsupported. */
    private static FluidKey containerFluidKey(ItemStack single, Env env) {
        if (single == null || single.getItem() == null) {
            return null;
        }
        try {
            if (single.getItem() instanceof IFluidContainerItem) {
                FluidStack fluid = ((IFluidContainerItem) single.getItem()).getFluid(single);
                if (fluid == null || fluid.amount <= 0 || fluid.getFluid() == null) {
                    return null;
                }
                return FluidKey.of(fluid);
            }
            FluidStack fluid = env.registry.getFluidForFilledItem(single);
            if (fluid == null || fluid.amount <= 0 || fluid.getFluid() == null) {
                return null;
            }
            return FluidKey.of(fluid);
        } catch (RuntimeException e) {
            return null;
        } catch (LinkageError e) {
            return null;
        }
    }

    private static void undoSimFill(FluidNetwork sim, FluidKey key, long amount, int fillBefore, int drainBefore) {
        if (amount > 0L) {
            sim.fill(key, amount, false);
        }
        sim.setCursors(fillBefore, drainBefore);
    }

    private static void undoSimEmpty(FluidNetwork sim, FluidKey key, long amount, int fillBefore, int drainBefore) {
        if (amount > 0L) {
            sim.drain(key, amount, false);
        }
        sim.setCursors(fillBefore, drainBefore);
    }

    private static long commitInventory(InventoryCopy copy, IInventory inventory, FluidNetwork network, List<NetOp> ops,
        long total) {
        if (!copy.matchesSource()) {
            return 0L;
        }
        int fillBefore = network.getFillCursor();
        int drainBefore = network.getDrainCursor();
        List<NetOp> done = new ArrayList<NetOp>(ops.size());
        for (NetOp op : ops) {
            long actual = op.fillNetwork ? network.fill(op.key, op.amount, false)
                : network.drain(op.key, op.amount, false);
            if (actual > op.amount) {
                actual = op.amount;
            }
            if (actual != op.amount) {
                rollbackNetwork(network, done);
                network.setCursors(fillBefore, drainBefore);
                return 0L;
            }
            done.add(new NetOp(op.fillNetwork, op.key, actual));
        }
        if (!copy.applyTo(inventory)) {
            rollbackNetwork(network, done);
            network.setCursors(fillBefore, drainBefore);
            return 0L;
        }
        return total;
    }

    private static void rollbackNetwork(FluidNetwork network, List<NetOp> done) {
        for (int i = done.size() - 1; i >= 0; i--) {
            NetOp op = done.get(i);
            if (op.fillNetwork) {
                long removed = network.drain(op.key, op.amount, false);
                if (removed < op.amount) {
                    FluidFailures.logOnce(
                        "FluidContainers",
                        new IllegalStateException("network rollback removed " + removed + " of " + op.amount + " mB"));
                }
            } else {
                long restored = network.fill(op.key, op.amount, false);
                if (restored < op.amount) {
                    FluidFailures.logOnce(
                        "FluidContainers",
                        new IllegalStateException(
                            "network rollback restored " + restored + " of " + op.amount + " mB"));
                }
            }
        }
    }

    private static FluidNetwork simulatedNetwork(FluidNetwork source) {
        FluidNetwork sim = new FluidNetwork(source.getWorkLimit());
        sim.lockTo(source.getLockedFluid());
        for (FluidNetwork.Entry entry : source.entries()) {
            FluidNode original = entry.node;
            List<TankState> states = original.snapshotTanks();
            if (states == null) {
                states = Collections.emptyList();
            }
            SimSide side = new SimSide(original.getSide(), original.getIdentity(), states);
            FluidNode node = new FluidNode(side, original.getIdentity());
            node.lockTo(original.getLockedFluid());
            sim.add(node, entry.priority);
        }
        sim.setCursors(source.getFillCursor(), source.getDrainCursor());
        return sim;
    }

    private static ItemStack unit(ItemStack stack) {
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
            return null;
        }
        ItemStack copy = stack.copy();
        copy.stackSize = 1;
        return copy;
    }

    private static ContainerResult unchanged(ItemStack container) {
        return new ContainerResult(0L, container == null ? null : container.copy());
    }

    private static boolean sameItem(ItemKey first, ItemKey second) {
        return first == null ? second == null : first.equals(second);
    }

    private static final class SimTank {

        FluidKey fluid;
        long amount;
        final long capacity;

        SimTank(FluidKey fluid, long amount, long capacity) {
            this.fluid = fluid;
            this.amount = amount;
            this.capacity = capacity;
        }
    }

    private static final class SimSide implements FluidSide {

        private final FluidSide original;
        private final Object identity;
        private final List<SimTank> tanks;

        SimSide(FluidSide original, Object identity, List<TankState> states) {
            this.original = original;
            this.identity = identity;
            this.tanks = new ArrayList<SimTank>(states.size());
            for (TankState state : states) {
                if (state != null) {
                    tanks.add(new SimTank(state.getFluid(), state.getAmount(), state.getCapacity()));
                }
            }
        }

        @Override
        public Object identity() {
            return identity;
        }

        @Override
        public String typeName() {
            return original.typeName();
        }

        @Override
        public List<TankState> tanks() {
            List<TankState> result = new ArrayList<TankState>(tanks.size());
            for (SimTank tank : tanks) {
                result.add(new TankState(tank.fluid, tank.amount, tank.capacity));
            }
            return result;
        }

        @Override
        public boolean canFill(FluidKey fluid) {
            try {
                return original.canFill(fluid);
            } catch (RuntimeException e) {
                return false;
            } catch (LinkageError e) {
                return false;
            }
        }

        @Override
        public boolean canDrain(FluidKey fluid) {
            try {
                return original.canDrain(fluid);
            } catch (RuntimeException e) {
                return false;
            } catch (LinkageError e) {
                return false;
            }
        }

        @Override
        public long fill(FluidKey fluid, long amount, boolean simulate) {
            if (fluid == null || amount <= 0L || !canFill(fluid)) {
                return 0L;
            }
            long remaining = amount;
            long total = 0L;
            for (SimTank tank : tanks) {
                if (remaining <= 0L) {
                    break;
                }
                if (tank.fluid != null && !tank.fluid.equals(fluid)) {
                    continue;
                }
                long space = Math.max(0L, tank.capacity - tank.amount);
                long move = Math.min(space, remaining);
                if (move <= 0L) {
                    continue;
                }
                if (!simulate) {
                    if (tank.amount <= 0L) {
                        tank.fluid = fluid;
                    }
                    tank.amount += move;
                }
                remaining -= move;
                total += move;
            }
            return total;
        }

        @Override
        public long drain(FluidKey fluid, long amount, boolean simulate) {
            if (fluid == null || amount <= 0L || !canDrain(fluid)) {
                return 0L;
            }
            long remaining = amount;
            long total = 0L;
            for (SimTank tank : tanks) {
                if (remaining <= 0L) {
                    break;
                }
                if (tank.fluid == null || !tank.fluid.equals(fluid) || tank.amount <= 0L) {
                    continue;
                }
                long move = Math.min(tank.amount, remaining);
                if (move <= 0L) {
                    continue;
                }
                if (!simulate) {
                    tank.amount -= move;
                    if (tank.amount <= 0L) {
                        tank.amount = 0L;
                    }
                }
                remaining -= move;
                total += move;
            }
            return total;
        }
    }

    private static final class InventoryCopy implements IInventory {

        private final IInventory source;
        private final ItemStack[] originals;
        private ItemStack[] slots;
        private final int stackLimit;
        private final String name;

        private InventoryCopy(IInventory source, ItemStack[] slots, ItemStack[] originals, int stackLimit,
            String name) {
            this.source = source;
            this.slots = slots;
            this.originals = originals;
            this.stackLimit = stackLimit;
            this.name = name;
        }

        static InventoryCopy of(IInventory inventory) {
            try {
                int size = inventory.getSizeInventory();
                if (size < 0) {
                    size = 0;
                }
                int limit = inventory.getInventoryStackLimit();
                if (limit < 0) {
                    limit = 0;
                }
                String name;
                try {
                    name = inventory.getInventoryName();
                } catch (RuntimeException e) {
                    name = "fluid";
                }
                ItemStack[] original = new ItemStack[size];
                for (int i = 0; i < size; i++) {
                    ItemStack stack = inventory.getStackInSlot(i);
                    original[i] = stack == null ? null : stack.copy();
                }
                InventoryCopy copy = new InventoryCopy(inventory, copyStacks(original), original, limit, name);
                return copy;
            } catch (RuntimeException e) {
                FluidFailures.logOnce(
                    inventory == null ? "inventory"
                        : inventory.getClass()
                            .getName(),
                    e);
                return null;
            } catch (LinkageError e) {
                FluidFailures.logOnce(
                    inventory == null ? "inventory"
                        : inventory.getClass()
                            .getName(),
                    e);
                return null;
            }
        }

        InventoryCopy copy() {
            return new InventoryCopy(source, copyStacks(slots), originals, stackLimit, name);
        }

        int size() {
            return slots.length;
        }

        private static ItemStack[] copyStacks(ItemStack[] input) {
            ItemStack[] result = new ItemStack[input.length];
            for (int i = 0; i < input.length; i++) {
                result[i] = input[i] == null ? null : input[i].copy();
            }
            return result;
        }

        boolean matchesSource() {
            try {
                if (source.getSizeInventory() != slots.length) {
                    return false;
                }
                for (int i = 0; i < slots.length; i++) {
                    if (!sameStack(source.getStackInSlot(i), originals[i])) {
                        return false;
                    }
                }
                return true;
            } catch (RuntimeException e) {
                return false;
            } catch (LinkageError e) {
                return false;
            }
        }

        boolean applyTo(IInventory inventory) {
            if (inventory != source) {
                return false;
            }
            boolean[] changed = new boolean[slots.length];
            try {
                for (int i = 0; i < slots.length; i++) {
                    if (sameStack(slots[i], originals[i])) {
                        continue;
                    }
                    changed[i] = true;
                    inventory.setInventorySlotContents(i, slots[i] == null ? null : slots[i].copy());
                    if (!sameStack(inventory.getStackInSlot(i), slots[i])) {
                        restore(changed);
                        return false;
                    }
                }
            } catch (RuntimeException e) {
                FluidFailures.logOnce(
                    inventory.getClass()
                        .getName(),
                    e);
                restore(changed);
                return false;
            } catch (LinkageError e) {
                FluidFailures.logOnce(
                    inventory.getClass()
                        .getName(),
                    e);
                restore(changed);
                return false;
            }
            try {
                inventory.markDirty();
            } catch (RuntimeException e) {
                FluidFailures.logOnce(
                    inventory.getClass()
                        .getName(),
                    e);
            } catch (LinkageError e) {
                FluidFailures.logOnce(
                    inventory.getClass()
                        .getName(),
                    e);
            }
            return true;
        }

        private void restore(boolean[] changed) {
            for (int i = 0; i < changed.length; i++) {
                if (!changed[i]) {
                    continue;
                }
                try {
                    source.setInventorySlotContents(i, originals[i] == null ? null : originals[i].copy());
                } catch (RuntimeException e) {
                    // Best effort rollback.
                } catch (LinkageError e) {
                    // Best effort rollback.
                }
            }
        }

        private static boolean sameStack(ItemStack first, ItemStack second) {
            boolean firstEmpty = first == null || first.getItem() == null || first.stackSize <= 0;
            boolean secondEmpty = second == null || second.getItem() == null || second.stackSize <= 0;
            if (firstEmpty || secondEmpty) {
                return firstEmpty && secondEmpty;
            }
            if (first.stackSize != second.stackSize) {
                return false;
            }
            ItemKey firstKey = ItemKey.of(first);
            ItemKey secondKey = ItemKey.of(second);
            return firstKey == null ? secondKey == null : firstKey.equals(secondKey);
        }

        @Override
        public int getSizeInventory() {
            return slots.length;
        }

        @Override
        public ItemStack getStackInSlot(int index) {
            return index >= 0 && index < slots.length ? slots[index] : null;
        }

        @Override
        public ItemStack decrStackSize(int index, int count) {
            if (index < 0 || index >= slots.length || count <= 0) {
                return null;
            }
            ItemStack stack = slots[index];
            if (stack == null || stack.stackSize <= 0) {
                return null;
            }
            if (stack.stackSize <= count) {
                slots[index] = null;
                return stack;
            }
            ItemStack taken = stack.copy();
            taken.stackSize = count;
            stack.stackSize -= count;
            if (stack.stackSize <= 0) {
                slots[index] = null;
            }
            return taken;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int index) {
            if (index < 0 || index >= slots.length) {
                return null;
            }
            ItemStack stack = slots[index];
            slots[index] = null;
            return stack;
        }

        @Override
        public void setInventorySlotContents(int index, ItemStack stack) {
            if (index < 0 || index >= slots.length) {
                return;
            }
            if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
                slots[index] = null;
            } else {
                slots[index] = stack.copy();
            }
        }

        @Override
        public String getInventoryName() {
            return name;
        }

        @Override
        public boolean hasCustomInventoryName() {
            return false;
        }

        @Override
        public int getInventoryStackLimit() {
            return stackLimit;
        }

        @Override
        public void markDirty() {}

        @Override
        public boolean isUseableByPlayer(EntityPlayer player) {
            return true;
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int index, ItemStack stack) {
            if (source == null) {
                return true;
            }
            try {
                return source.isItemValidForSlot(index, stack);
            } catch (RuntimeException e) {
                return false;
            } catch (LinkageError e) {
                return false;
            }
        }
    }
}
