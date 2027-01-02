package io.github.miguelsilvaporto.sccport.storage;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageConnector;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityWirelessReceiver;
import io.github.miguelsilvaporto.sccport.terminal.TileEntityWirelessTransmitter;
import io.github.miguelsilvaporto.sccport.vault.TileEntityVaultStorage;
import io.github.miguelsilvaporto.sccport.wireless.WirelessLink;

/**
 * Breadth-first walk of a network, ported from Super Cool Calculator 1.7.3
 * ({@code de/scc/calculator/network/NetworkScanner.java}): loaded chunks only, at most 4096
 * visited network nodes, cable links into unloaded chunks recorded in the asleep list, and the
 * connectors of cable parts and standalone connector blocks collected into the view.
 */
public final class NetworkScanner {

    public static final int MAX_NODES = 4096;

    private NetworkScanner() {}

    public static NetworkView scan(World world, int x, int y, int z) {
        return world == null ? null : scan(new WorldStorageWorld(world), x, y, z);
    }

    public static NetworkView scan(StorageWorld home, int x, int y, int z) {
        NetworkView view = new NetworkView(home);
        view.setOrigin(x, y, z);
        if (home == null) {
            return view;
        }
        Map<Object, StorageWorld> worlds = new HashMap<Object, StorageWorld>();
        worlds.put(home.worldKey(), home);
        Set<NetworkView.Site> visited = new HashSet<NetworkView.Site>();
        ArrayDeque<NetworkView.Site> queue = new ArrayDeque<NetworkView.Site>();
        NetworkView.Site start = new NetworkView.Site(home.worldKey(), x, y, z);
        visited.add(start);
        queue.add(start);

        while (!queue.isEmpty()) {
            if (visited.size() > MAX_NODES) {
                view.setTruncated();
                break;
            }
            NetworkView.Site current = queue.poll();
            Object worldKey = current.worldKey();
            StorageWorld world = worlds.get(worldKey);
            boolean here = world == home;
            int cx = current.x();
            int cy = current.y();
            int cz = current.z();
            if (!world.isLoaded(cx, cy, cz)) {
                continue;
            }
            if (!world.isNetworkNode(cx, cy, cz)) {
                continue;
            }
            if (!conducts(world, cx, cy, cz)) {
                continue;
            }
            if (here) {
                view.addSite(current);
            } else {
                view.addRemote(world, current);
            }
            addConnectors(world, view, cx, cy, cz);
            addWirelessLinks(world, view, queue, visited, worlds, cx, cy, cz);

            boolean cable = world.isCable(cx, cy, cz);
            for (ForgeDirection direction : ForgeDirection.VALID_DIRECTIONS) {
                int nx = cx + direction.offsetX;
                int ny = cy + direction.offsetY;
                int nz = cz + direction.offsetZ;
                if (!world.isLoaded(nx, ny, nz)) {
                    if (here) {
                        view.addAsleep(nx, ny, nz, cable ? "cable" : "node");
                    } else {
                        view.addRemoteWaiting(world.dimension(), nx, nz);
                    }
                    continue;
                }
                if (!world.isNetworkNode(nx, ny, nz) || !conducts(world, nx, ny, nz)) {
                    continue;
                }
                if (subnetEdge(world, cx, cy, cz, direction, nx, ny, nz)) {
                    continue;
                }
                NetworkView.Site next = new NetworkView.Site(worldKey, nx, ny, nz);
                if (visited.add(next)) {
                    queue.add(next);
                }
            }
        }
        view.sortConnectors();
        return view;
    }

    private static boolean conducts(StorageWorld world, int x, int y, int z) {
        try {
            TileEntity tile = world.getTileEntity(x, y, z);
            return !(tile instanceof ConductiveNode) || ((ConductiveNode) tile).conducts();
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                "A block could not be read while scanning a network",
                ignored);
            return true;
        }
    }

    /**
     * A Storage Connector (standalone or a cable part) facing an Interface is a subnet port, not
     * a cable join: the two networks never merge. Mirrors the original SubnetPort.edge().
     */
    private static boolean subnetEdge(StorageWorld world, int x, int y, int z, ForgeDirection direction, int nx, int ny,
        int nz) {
        try {
            TileEntity first = world.getTileEntity(x, y, z);
            TileEntity second = world.getTileEntity(nx, ny, nz);
            if (first instanceof SubnetStorage && faces(second, direction.getOpposite())) {
                return true;
            }
            if (second instanceof SubnetStorage && faces(first, direction)) {
                return true;
            }
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                "A block could not be read while scanning a network",
                ignored);
            // An unreadable neighbour is not a subnet port.
        }
        return false;
    }

    private static boolean faces(TileEntity tile, ForgeDirection towards) {
        if (tile instanceof TileEntityStorageConnector) {
            return ((TileEntityStorageConnector) tile).facing() == towards.ordinal();
        }
        if (tile instanceof TileEntityCable) {
            ConnectorState part = ((TileEntityCable) tile).getPart(towards.ordinal());
            return part != null && part.facing() == towards.ordinal();
        }
        return false;
    }

    private static void addConnectors(StorageWorld world, NetworkView view, int x, int y, int z) {
        TileEntity tile;
        try {
            tile = world.getTileEntity(x, y, z);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                "A block could not be read while scanning a network",
                ignored);
            return;
        }
        if (tile instanceof TileEntityCable) {
            TileEntityCable cable = (TileEntityCable) tile;
            for (int side = 0; side < 6; side++) {
                if (cable.getPart(side) != null) {
                    view.addConnector(cable.connectorRef(world, x, y, z, side));
                }
            }
        } else if (tile instanceof TileEntityStorageConnector) {
            TileEntityStorageConnector connector = (TileEntityStorageConnector) tile;
            view.addConnector(connector.connectorRef(world, x, y, z));
        } else if (tile instanceof TileEntityVaultStorage) {
            // Own storage blocks sit directly on the network and are their own connector.
            TileEntityVaultStorage vault = (TileEntityVaultStorage) tile;
            view.addConnector(vault.connectorRef(world, x, y, z));
        }
    }

    /**
     * Wireless bridge: a loaded receiver reaches its loaded, in-range transmitter and a loaded
     * transmitter reaches its loaded, in-range receivers that still point back. Both ends are
     * enqueued into the same visit set, so their cable networks become one view. Every lookup
     * checks the loaded flag first and never loads a chunk or another dimension. A link may lead into another
     * dimension that is loaded already.
     */
    private static void addWirelessLinks(StorageWorld world, NetworkView view, ArrayDeque<NetworkView.Site> queue,
        Set<NetworkView.Site> visited, Map<Object, StorageWorld> worlds, int x, int y, int z) {
        TileEntity tile;
        try {
            tile = world.getTileEntity(x, y, z);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                "A block could not be read while scanning a network",
                ignored);
            return;
        }
        int dimension = world.dimension();
        if (tile instanceof TileEntityWirelessReceiver) {
            WirelessLink link = ((TileEntityWirelessReceiver) tile).link();
            if (link == null) {
                return;
            }
            StorageWorld there = worldOf(world, worlds, link.dimension());
            TileEntityWirelessTransmitter transmitter = there == null ? null
                : TileEntityWirelessReceiver.resolveTransmitter(there, dimension, x, y, z, link);
            if (transmitter == null && link.dimension() != dimension) {
                view.addRemoteWaiting(link.dimension(), link.x(), link.z());
            }
            if (transmitter != null) {
                enqueue(there.worldKey(), visited, queue, transmitter.xCoord, transmitter.yCoord, transmitter.zCoord);
            }
            return;
        }
        if (tile instanceof TileEntityWirelessTransmitter) {
            TileEntityWirelessTransmitter transmitter = (TileEntityWirelessTransmitter) tile;
            List<WirelessLink> known = transmitter.knownReceivers();
            for (int i = 0; i < known.size(); i++) {
                WirelessLink link = known.get(i);
                if (link == null) {
                    continue;
                }
                StorageWorld there = worldOf(world, worlds, link.dimension());
                if (there == null || !there.isLoaded(link.x(), link.y(), link.z())) {
                    if (link.dimension() != dimension) {
                        view.addRemoteWaiting(link.dimension(), link.x(), link.z());
                    }
                    continue;
                }
                TileEntity remote;
                try {
                    remote = there.getTileEntity(link.x(), link.y(), link.z());
                } catch (Throwable ignored) {
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                        io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                        "A block could not be read while scanning a network",
                        ignored);
                    continue;
                }
                if (!(remote instanceof TileEntityWirelessReceiver)) {
                    continue;
                }
                WirelessLink back = ((TileEntityWirelessReceiver) remote).link();
                if (back == null || back.dimension() != dimension
                    || back.x() != transmitter.xCoord
                    || back.y() != transmitter.yCoord
                    || back.z() != transmitter.zCoord) {
                    continue;
                }
                if (!transmitter.reaches(link.dimension(), link.x() + 0.5D, link.y() + 0.5D, link.z() + 0.5D)) {
                    continue;
                }
                enqueue(there.worldKey(), visited, queue, link.x(), link.y(), link.z());
            }
        }
    }

    private static StorageWorld worldOf(StorageWorld from, Map<Object, StorageWorld> worlds, int dimension) {
        if (from.dimension() == dimension) {
            return from;
        }
        StorageWorld there = from.other(dimension);
        if (there == null) {
            return null;
        }
        StorageWorld known = worlds.get(there.worldKey());
        if (known == null) {
            worlds.put(there.worldKey(), there);
            return there;
        }
        return known;
    }

    private static void enqueue(Object worldKey, Set<NetworkView.Site> visited, ArrayDeque<NetworkView.Site> queue,
        int x, int y, int z) {
        NetworkView.Site site = new NetworkView.Site(worldKey, x, y, z);
        if (visited.add(site)) {
            queue.add(site);
        }
    }
}
