/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Finds the ME network at a block, following Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * compat/ae2/Ae2Craft.java and Ae2Shared.java. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.storage;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import appeng.api.AEApi;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridHost;
import appeng.api.networking.IGridNode;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.parts.IPart;
import appeng.api.parts.IPartHost;
import appeng.api.storage.ICellProvider;
import appeng.api.storage.IMEInventoryHandler;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.StorageChannel;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IItemList;
import appeng.api.util.DimensionalCoord;
import io.github.miguelsilvaporto.sccport.fluid.FluidSide;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityNetworkAntenna;

/** Only loaded when Applied Energistics 2 is installed. */
public final class Ae2Compat {

    /** Blocks of AE2 that are machines with their own slots; a connector on them means those slots. */
    private static final Set<String> MACHINES = new HashSet<String>(
        Arrays.asList(
            "appeng.tile.misc.TileInscriber",
            "appeng.tile.misc.TileCharger",
            "appeng.tile.misc.TileCellWorkbench",
            "appeng.tile.misc.TileVibrationChamber",
            "appeng.tile.crafting.TileMolecularAssembler"));

    private static final Map<Object, WeakReference<Ae2NetworkStorage>> NETWORKS = new WeakHashMap<Object, WeakReference<Ae2NetworkStorage>>();

    private Ae2Compat() {}

    /** True for a block that joins an ME network and is no machine with slots of its own. */
    public static boolean isNetworkBlock(TileEntity tile) {
        return tile instanceof IGridHost && !(tile instanceof TileEntityNetworkAntenna)
            && !MACHINES.contains(
                tile.getClass()
                    .getName());
    }

    /** Takes items for an ME network, so not from an ME network. */
    public static ItemStack takeOutsideMe(NetworkView view, ItemKey key, int amount, boolean simulate) {
        Ae2NetworkStorage.enter();
        try {
            return view.extract(key, amount, simulate);
        } finally {
            Ae2NetworkStorage.leave();
        }
    }

    /** The ME network this block belongs to, or null when it is no block of one. */
    static BulkStorage networkAt(TileEntity tile, int side) {
        if (!isNetworkBlock(tile)) {
            return null;
        }
        IGrid grid = gridOf((IGridHost) tile, side);
        // AE2 joins its blocks one tick after a chunk loads; until then the block stands for itself.
        Object owner = grid != null ? grid : ownBlock(tile) ? tile : null;
        if (owner == null) {
            return null;
        }
        synchronized (NETWORKS) {
            WeakReference<Ae2NetworkStorage> known = NETWORKS.get(owner);
            Ae2NetworkStorage storage = known == null ? null : known.get();
            if (storage == null) {
                storage = new Ae2NetworkStorage(new WorldLink(grid, tile, side), owner);
                NETWORKS.put(owner, new WeakReference<Ae2NetworkStorage>(storage));
            } else {
                storage.link(WorldLink.class)
                    .touch(tile, side);
            }
            return storage;
        }
    }

    /** The fluids of the ME network this block belongs to, or null. */
    static FluidSide fluidsAt(TileEntity tile, int side) {
        IGridNode node = isNetworkBlock(tile) ? nodeOf((IGridHost) tile, side) : null;
        return node == null || node.getGrid() == null || !node.isActive() ? null : new Ae2Fluids(node);
    }

    private static boolean ownBlock(TileEntity tile) {
        String name = tile.getClass()
            .getName();
        return name.startsWith("appeng.") || name.startsWith("com.glodblock.");
    }

    static IGrid gridOf(IGridHost host, int side) {
        IGridNode node = nodeOf(host, side);
        return node == null ? null : node.getGrid();
    }

    public static IGridNode nodeOf(IGridHost host, int side) {
        IGridNode node = host.getGridNode(ForgeDirection.getOrientation(side));
        if (node == null) {
            node = host.getGridNode(ForgeDirection.UNKNOWN);
        }
        for (int i = 0; node == null && i < 6; i++) {
            node = host.getGridNode(ForgeDirection.getOrientation(i));
        }
        return node;
    }

    /** One block of the ME network that a connector touches. */
    private static final class Anchor {

        final WeakReference<TileEntity> tile;
        final int side;

        Anchor(TileEntity tile, int side) {
            this.tile = new WeakReference<TileEntity>(tile);
            this.side = side;
        }
    }

    private static final class WorldLink implements Ae2NetworkStorage.Link {

        private final WeakReference<IGrid> grid;
        private final List<Anchor> anchors = new ArrayList<Anchor>(2);
        private WeakReference<World> world;
        private long checkedAt = Long.MIN_VALUE;

        WorldLink(IGrid grid, TileEntity tile, int side) {
            this.grid = new WeakReference<IGrid>(grid);
            this.world = new WeakReference<World>(tile.getWorldObj());
            touch(tile, side);
        }

        void touch(TileEntity tile, int side) {
            for (Iterator<Anchor> it = anchors.iterator(); it.hasNext();) {
                Anchor anchor = it.next();
                TileEntity there = anchor.tile.get();
                if (there == null || there.isInvalid()) {
                    it.remove();
                } else if (there == tile && anchor.side == side) {
                    return;
                }
            }
            anchors.add(new Anchor(tile, side));
            if (tile.getWorldObj() != null) {
                world = new WeakReference<World>(tile.getWorldObj());
            }
        }

        @Override
        public IMEMonitor<IAEItemStack> items() {
            IGrid now = grid.get();
            if (now == null) {
                return null;
            }
            for (Anchor anchor : anchors) {
                TileEntity tile = anchor.tile.get();
                if (tile == null || tile.isInvalid()) {
                    continue;
                }
                IGridNode node = nodeOf((IGridHost) tile, anchor.side);
                if (node != null && node.isActive() && node.getGrid() == now) {
                    IStorageGrid stock = now.getCache(IStorageGrid.class);
                    return stock == null ? null : stock.getItemInventory();
                }
            }
            return null;
        }

        @Override
        public IAEItemStack stackOf(ItemKey key, long amount) {
            IAEItemStack stack = AEApi.instance()
                .storage()
                .createItemStack(key.toStack(1));
            stack.setStackSize(amount);
            return stack;
        }

        @Override
        public long now() {
            World at = world.get();
            return at == null ? 0L : at.getTotalWorldTime();
        }

        /** A cable was cut or joined: the connectors have to look again at what they touch. */
        @Override
        public void check() {
            long now = now();
            if (now == checkedAt) {
                return;
            }
            checkedAt = now;
            IGrid mine = grid.get();
            for (Iterator<Anchor> it = anchors.iterator(); it.hasNext();) {
                Anchor anchor = it.next();
                TileEntity tile = anchor.tile.get();
                if (tile == null || tile.isInvalid()) {
                    it.remove();
                    continue;
                }
                if (gridOf((IGridHost) tile, anchor.side) != mine) {
                    it.remove();
                    NetworkCache.invalidate(tile.getWorldObj());
                }
            }
        }

        @Override
        public Map<ItemKey, Long> sharedWith(Set<Object> direct) {
            Map<ItemKey, Long> shared = new HashMap<ItemKey, Long>();
            IGrid now = grid.get();
            if (now == null) {
                return shared;
            }
            for (Class<? extends IGridHost> type : now.getMachinesClasses()) {
                // Storage buses, also those of add-ons: a part that shows AE2 the content of another block.
                if (!IPart.class.isAssignableFrom(type) || !ICellProvider.class.isAssignableFrom(type)) {
                    continue;
                }
                for (IGridNode node : now.getMachines(type)) {
                    if (node.isActive() && readsOneOf(node, direct)) {
                        addContent((ICellProvider) node.getMachine(), shared);
                    }
                }
            }
            return shared;
        }

        @SuppressWarnings({ "rawtypes", "unchecked" })
        private static void addContent(ICellProvider bus, Map<ItemKey, Long> shared) {
            for (IMEInventoryHandler handler : bus.getCellArray(StorageChannel.ITEMS)) {
                IItemList<IAEItemStack> seen = handler.getAvailableItems(
                    AEApi.instance()
                        .storage()
                        .createItemList());
                for (IAEItemStack stack : seen) {
                    ItemKey key = stack == null || stack.getStackSize() <= 0L ? null : ItemKey.of(stack.getItemStack());
                    if (key != null) {
                        Long old = shared.get(key);
                        shared.put(key, Long.valueOf((old == null ? 0L : old.longValue()) + stack.getStackSize()));
                    }
                }
            }
        }

        /** The side of its cable a part sits on, or null. */
        private static ForgeDirection sideOf(IPartHost host, Object part) {
            for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
                if (host.getPart(side) == part) {
                    return side;
                }
            }
            return null;
        }

        private static boolean readsOneOf(IGridNode node, Set<Object> direct) {
            DimensionalCoord at = node.getGridBlock()
                .getLocation();
            World world = at == null ? null : at.getWorld();
            TileEntity host = world == null || !world.blockExists(at.x, at.y, at.z) ? null
                : world.getTileEntity(at.x, at.y, at.z);
            ForgeDirection to = host instanceof IPartHost ? sideOf((IPartHost) host, node.getMachine()) : null;
            if (to == null) {
                return false;
            }
            StorageAccess.Storage storage = StorageAccess.at(
                new WorldStorageWorld(host.getWorldObj()),
                host.xCoord + to.offsetX,
                host.yCoord + to.offsetY,
                host.zCoord + to.offsetZ,
                to.getOpposite()
                    .ordinal());
            if (storage == null) {
                return false;
            }
            Object identity = storage.bulk()
                .getStorageIdentity();
            for (Object each : direct) {
                if (each == identity) {
                    return true;
                }
            }
            return false;
        }
    }
}
