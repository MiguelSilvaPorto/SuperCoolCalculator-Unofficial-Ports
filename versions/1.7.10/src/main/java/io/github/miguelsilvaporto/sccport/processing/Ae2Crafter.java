/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Hands orders to the crafting processors of Applied Energistics 2, following
 * Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), compat/ae2/Ae2Craft.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Future;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.google.common.collect.ImmutableSet;

import appeng.api.AEApi;
import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridHost;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.networking.crafting.ICraftingGrid;
import appeng.api.networking.crafting.ICraftingJob;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.security.MachineSource;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IAEStack;
import appeng.api.storage.data.IItemList;
import appeng.api.util.AECableType;
import io.github.miguelsilvaporto.sccport.storage.Ae2Compat;
import io.github.miguelsilvaporto.sccport.storage.ConnectorRef;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Only loaded when Applied Energistics 2 is installed. */
final class Ae2Crafter implements OutsideCrafter {

    /** As many kinds as the original lists. */
    private static final int MAX_KINDS = 2000;

    private final World world;
    private final List<ConnectorRef> connectors;

    Ae2Crafter(World world, List<ConnectorRef> connectors) {
        this.world = world;
        this.connectors = connectors;
    }

    /** One working block for every ME network whose items this network may take out. */
    private Collection<IGridNode> nodes() {
        Map<IGrid, IGridNode> nodes = new LinkedHashMap<IGrid, IGridNode>();
        for (ConnectorRef connector : connectors) {
            if (connector == null || !connector.alive() || !connector.reads()) {
                continue;
            }
            int x = connector.targetX();
            int y = connector.targetY();
            int z = connector.targetZ();
            if (!connector.world()
                .isLoaded(x, y, z)) {
                continue;
            }
            TileEntity tile = connector.world()
                .getTileEntity(x, y, z);
            IGridNode node = Ae2Compat.isNetworkBlock(tile)
                ? Ae2Compat.nodeOf((IGridHost) tile, connector.targetSide())
                : null;
            if (node != null && node.isActive() && node.getGrid() != null && !nodes.containsKey(node.getGrid())) {
                nodes.put(node.getGrid(), node);
            }
        }
        return nodes.values();
    }

    private static ICraftingGrid craftingOf(IGridNode node) {
        return node.getGrid()
            .getCache(ICraftingGrid.class);
    }

    @Override
    public Collection<ItemKey> craftables() {
        Set<ItemKey> kinds = new LinkedHashSet<ItemKey>();
        for (IGridNode node : nodes()) {
            for (IAEStack<?> output : craftingOf(node).getCraftingMultiPatterns()
                .keySet()) {
                if (kinds.size() >= MAX_KINDS) {
                    return kinds;
                }
                if (output instanceof IAEItemStack) {
                    ItemKey key = ItemKey.of(((IAEItemStack) output).getItemStack());
                    if (key != null) {
                        kinds.add(key);
                    }
                }
            }
        }
        return kinds;
    }

    @Override
    public Order begin(ItemKey key, long amount) {
        if (amount <= 0L) {
            return null;
        }
        for (IGridNode node : nodes()) {
            IAEItemStack what = AEApi.instance()
                .storage()
                .createItemStack(key.toStack(1));
            what.setStackSize(amount);
            ICraftingGrid crafting = craftingOf(node);
            if (crafting.getCraftingMultiPatterns()
                .containsKey(what)) {
                return new Handed(world, node, crafting, what);
            }
        }
        return null;
    }

    /** One order in AE2. It asks in the name of the block the connector touches. */
    private static final class Handed implements Order, ICraftingRequester {

        private final IGridNode node;
        private final ICraftingGrid crafting;
        private final IAEItemStack what;
        private final MachineSource source = new MachineSource(this);
        private final Map<ItemKey, Long> missing = new LinkedHashMap<ItemKey, Long>();
        private Future<ICraftingJob> plan;
        private ICraftingLink link;
        private State state = State.PLANNING;
        private long delivered;

        Handed(World world, IGridNode node, ICraftingGrid crafting, IAEItemStack what) {
            this.node = node;
            this.crafting = crafting;
            this.what = what;
            this.plan = crafting.beginCraftingJob(world, node.getGrid(), source, what, null);
        }

        @Override
        public State poll() {
            try {
                if (state == State.PLANNING && plan.isDone()) {
                    state = submit(plan.get());
                    plan = null;
                } else if (state == State.RUNNING) {
                    state = link.isCanceled() ? State.FAILED : link.isDone() ? State.DONE : State.RUNNING;
                }
            } catch (InterruptedException e) {
                Thread.currentThread()
                    .interrupt();
                state = State.FAILED;
            } catch (Exception e) {
                OutsideCrafters.report(e);
                state = State.FAILED;
            }
            return state;
        }

        private State submit(ICraftingJob job) {
            if (job == null) {
                return State.FAILED;
            }
            if (job.isSimulation()) {
                findMissing(job);
                return State.MISSING;
            }
            link = crafting.submitJob(job, this, null, false, source);
            if (link != null) {
                return State.RUNNING;
            }
            boolean any = false;
            for (ICraftingCPU cpu : crafting.getCpus()) {
                any = true;
                if (cpu.isBusy() || cpu.getAvailableStorage() >= job.getByteTotal()) {
                    return State.NO_CPU;
                }
            }
            return any ? State.TOO_SMALL : State.NO_CPU;
        }

        @SuppressWarnings("unchecked")
        private void findMissing(ICraftingJob job) {
            IItemList<IAEStack<?>> needed = AEApi.instance()
                .storage()
                .createAEStackList();
            job.populatePlan(needed);
            IStorageGrid stock = node.getGrid()
                .getCache(IStorageGrid.class);
            for (IAEStack<?> each : needed) {
                if (!(each instanceof IAEItemStack) || each.getStackSize() <= 0L) {
                    continue;
                }
                IAEItemStack there = stock.getItemInventory()
                    .getStorageList()
                    .findPrecise((IAEItemStack) each);
                long lacking = each.getStackSize() - (there == null ? 0L : there.getStackSize());
                ItemKey key = lacking <= 0L ? null : ItemKey.of(((IAEItemStack) each).getItemStack());
                if (key != null) {
                    missing.put(key, Long.valueOf(lacking));
                }
            }
        }

        @Override
        public long delivered() {
            return delivered;
        }

        @Override
        public Map<ItemKey, Long> missing() {
            return Collections.unmodifiableMap(missing);
        }

        @Override
        public void cancel() {
            if (plan != null) {
                plan.cancel(true);
                plan = null;
                state = State.FAILED;
            }
            if (link != null && !link.isDone() && !link.isCanceled()) {
                link.cancel();
            }
        }

        // What AE2 asks its customer --------------------------------------------------------------

        @Override
        public ImmutableSet<ICraftingLink> getRequestedJobs() {
            return link == null ? ImmutableSet.<ICraftingLink>of() : ImmutableSet.of(link);
        }

        /** Counts the finished items and leaves them to the ME storage, where this network finds them. */
        private void count(IAEStack<?> items, Actionable mode) {
            if (mode == Actionable.MODULATE && items instanceof IAEItemStack
                && what.isSameType((IAEItemStack) items)) {
                delivered += items.getStackSize();
            }
        }

        @Override
        public IAEStack<?> injectCraftedItems(ICraftingLink from, IAEStack<?> items, Actionable mode) {
            count(items, mode);
            return items;
        }

        @Override
        public IAEItemStack injectCraftedItems(ICraftingLink from, IAEItemStack items, Actionable mode) {
            count(items, mode);
            return items;
        }

        @Override
        public void jobStateChange(ICraftingLink from) {}

        @Override
        public IGridNode getActionableNode() {
            return node;
        }

        @Override
        public IGridNode getGridNode(ForgeDirection side) {
            return node;
        }

        @Override
        public AECableType getCableConnectionType(ForgeDirection side) {
            return AECableType.NONE;
        }

        @Override
        public void securityBreak() {}
    }
}
