/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Network key and cross-dimension bridge rules adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/WormholeGates.java, NetworkScanner.java and NetworkView.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityWirelessReceiver;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityWirelessTransmitter;
import io.github.miguelsilvaporto.sccport.wireless.WirelessLink;

/**
 * Walks the loaded parts of a network and the cross-dimension wireless bridges between them.
 * Every world/chunk read checks {@code blockExists} first; no chunk or dimension is ever loaded.
 */
public final class WormholeNetworks {

    public static final int MAX_SEGMENTS = 64;
    public static final int MAX_SITE_READS = 4096;

    /** A dimension + block position. */
    public static final class Position {

        private final int dimension;
        private final int x;
        private final int y;
        private final int z;

        public Position(int dimension, int x, int y, int z) {
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        public int dimension() {
            return dimension;
        }

        public int x() {
            return x;
        }

        public int y() {
            return y;
        }

        public int z() {
            return z;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof Position)) {
                return false;
            }
            Position pos = (Position) other;
            return dimension == pos.dimension && x == pos.x && y == pos.y && z == pos.z;
        }

        @Override
        public int hashCode() {
            int result = dimension;
            result = 31 * result + x;
            result = 31 * result + y;
            result = 31 * result + z;
            return result;
        }

        @Override
        public String toString() {
            return dimension + "@" + x + "," + y + "," + z;
        }
    }

    /** One local scan in one world (a view contains same-dimension nodes and wireless links). */
    public static final class Segment {

        private final World world;
        private final NetworkView view;

        Segment(World world, NetworkView view) {
            this.world = world;
            this.view = view;
        }

        public World world() {
            return world;
        }

        public NetworkView view() {
            return view;
        }
    }

    /** Result of one bounded walk. */
    public static final class Visit {

        private final List<Segment> segments;
        private final List<TileEntityCalculatorController> controllers;
        private final String networkKey;

        Visit(List<Segment> segments, List<TileEntityCalculatorController> controllers) {
            this.segments = Collections.unmodifiableList(segments);
            this.controllers = Collections.unmodifiableList(controllers);
            String best = "";
            for (TileEntityCalculatorController controller : controllers) {
                if (controller == null || controller.getWorldObj() == null) {
                    continue;
                }
                int dim = controller.getWorldObj().provider == null ? 0 : controller.getWorldObj().provider.dimensionId;
                String key = WormholeGates.controllerKey(dim, controller.xCoord, controller.yCoord, controller.zCoord);
                if (best.isEmpty() || key.compareTo(best) < 0) {
                    best = key;
                }
            }
            this.networkKey = best;
        }

        public List<Segment> segments() {
            return segments;
        }

        public List<TileEntityCalculatorController> controllers() {
            return controllers;
        }

        public String networkKey() {
            return networkKey;
        }

        /** Same rule as the original NetworkScanner.checkPower. */
        public boolean online() {
            ControllerConfig config = ControllerConfig.get();
            if (config.requireController() && controllers.isEmpty()) {
                return false;
            }
            if (!config.power()) {
                return true;
            }
            for (TileEntityCalculatorController controller : controllers) {
                if (controller != null && controller.isOnline()) {
                    return true;
                }
            }
            return false;
        }

    }

    private static final Visit EMPTY = new Visit(
        new ArrayList<Segment>(),
        new ArrayList<TileEntityCalculatorController>());

    private WormholeNetworks() {}

    public static Visit empty() {
        return EMPTY;
    }

    public static Visit visit(World world, int x, int y, int z) {
        if (world == null || world.isRemote || world.provider == null || !world.blockExists(x, y, z)) {
            return EMPTY;
        }
        List<Segment> segments = new ArrayList<Segment>();
        List<TileEntityCalculatorController> controllers = new ArrayList<TileEntityCalculatorController>();
        IdentityHashMap<NetworkView, Boolean> seenViews = new IdentityHashMap<NetworkView, Boolean>();
        IdentityHashMap<TileEntityCalculatorController, Boolean> seenControllers = new IdentityHashMap<TileEntityCalculatorController, Boolean>();
        Set<String> seenRoots = new HashSet<String>();
        ArrayDeque<Root> queue = new ArrayDeque<Root>();
        queue.add(new Root(world, x, y, z));
        seenRoots.add(rootKey(world, x, y, z));
        int siteReads = 0;

        while (!queue.isEmpty() && segments.size() < MAX_SEGMENTS && siteReads < MAX_SITE_READS) {
            Root root = queue.poll();
            if (root.world == null || root.world.isRemote || !root.world.blockExists(root.x, root.y, root.z)) {
                continue;
            }
            NetworkView view = NetworkCache.view(root.world, root.x, root.y, root.z);
            if (view == null || seenViews.put(view, Boolean.TRUE) != null) {
                continue;
            }
            segments.add(new Segment(root.world, view));
            for (NetworkView.Site site : view.sites()) {
                if (siteReads >= MAX_SITE_READS) {
                    break;
                }
                siteReads++;
                if (!root.world.blockExists(site.x(), site.y(), site.z())) {
                    continue;
                }
                TileEntity tile = root.world.getTileEntity(site.x(), site.y(), site.z());
                if (tile == null) {
                    continue;
                }
                if (tile instanceof TileEntityCalculatorController) {
                    TileEntityCalculatorController controller = (TileEntityCalculatorController) tile;
                    if (seenControllers.put(controller, Boolean.TRUE) == null) {
                        controllers.add(controller);
                    }
                }
                if (tile instanceof TileEntityWirelessTransmitter) {
                    TileEntityWirelessTransmitter transmitter = (TileEntityWirelessTransmitter) tile;
                    int transmitterDim = root.world.provider == null ? 0 : root.world.provider.dimensionId;
                    for (WirelessLink link : transmitter.knownReceivers()) {
                        if (link == null) {
                            continue;
                        }
                        World target = worldFor(root.world, link.dimension());
                        if (target == null || target.isRemote || !target.blockExists(link.x(), link.y(), link.z())) {
                            continue;
                        }
                        TileEntity remote = target.getTileEntity(link.x(), link.y(), link.z());
                        if (!(remote instanceof TileEntityWirelessReceiver)) {
                            continue;
                        }
                        WirelessLink back = ((TileEntityWirelessReceiver) remote).link();
                        if (back == null || !back
                            .matches(transmitter.xCoord, transmitter.yCoord, transmitter.zCoord, transmitterDim)) {
                            continue;
                        }
                        if (!transmitter.reaches(link.dimension(), link.x() + 0.5D, link.y() + 0.5D, link.z() + 0.5D)) {
                            continue;
                        }
                        enqueue(queue, seenRoots, target, link.x(), link.y(), link.z());
                    }
                }
                if (tile instanceof TileEntityWirelessReceiver) {
                    TileEntityWirelessReceiver receiver = (TileEntityWirelessReceiver) tile;
                    WirelessLink link = receiver.link();
                    if (link == null) {
                        continue;
                    }
                    World target = worldFor(root.world, link.dimension());
                    if (target == null || target.isRemote || !target.blockExists(link.x(), link.y(), link.z())) {
                        continue;
                    }
                    TileEntity remote = target.getTileEntity(link.x(), link.y(), link.z());
                    if (!(remote instanceof TileEntityWirelessTransmitter)) {
                        continue;
                    }
                    TileEntityWirelessTransmitter transmitter = (TileEntityWirelessTransmitter) remote;
                    int receiverDim = root.world.provider == null ? 0 : root.world.provider.dimensionId;
                    if (!transmitter
                        .reaches(receiverDim, receiver.xCoord + 0.5D, receiver.yCoord + 0.5D, receiver.zCoord + 0.5D)) {
                        continue;
                    }
                    enqueue(queue, seenRoots, target, link.x(), link.y(), link.z());
                }
            }
        }
        if (segments.isEmpty() && controllers.isEmpty()) {
            return EMPTY;
        }
        return new Visit(segments, controllers);
    }

    /** Resolves loaded worlds; tests replace this with their in-memory dimensions. */
    interface WorldLookup {

        World find(World current, int dimension);
    }

    static final WorldLookup DIMMANAGER = new WorldLookup() {

        @Override
        public World find(World current, int dimension) {
            if (current != null && current.provider != null && current.provider.dimensionId == dimension) {
                return current;
            }
            try {
                return DimensionManager.getWorld(dimension);
            } catch (Throwable ignored) {
                return null;
            }
        }
    };

    static WorldLookup worldLookup = DIMMANAGER;

    /** Loaded world for a dimension, or null; never initializes a dimension. */
    public static World worldFor(World current, int dimension) {
        return worldLookup.find(current, dimension);
    }

    private static void enqueue(ArrayDeque<Root> queue, Set<String> seen, World world, int x, int y, int z) {
        if (world == null || queue.size() >= MAX_SEGMENTS * 16) {
            return;
        }
        String key = rootKey(world, x, y, z);
        if (seen.add(key)) {
            queue.add(new Root(world, x, y, z));
        }
    }

    private static String rootKey(World world, int x, int y, int z) {
        return System.identityHashCode(world) + ":" + x + ":" + y + ":" + z;
    }

    private static final class Root {

        final World world;
        final int x;
        final int y;
        final int z;

        Root(World world, int x, int y, int z) {
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }
}
