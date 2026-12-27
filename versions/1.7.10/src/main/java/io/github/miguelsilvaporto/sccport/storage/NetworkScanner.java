package io.github.miguelsilvaporto.sccport.storage;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageConnector;
import io.github.miguelsilvaporto.sccport.vault.TileEntityVaultStorage;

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

    public static NetworkView scan(StorageWorld world, int x, int y, int z) {
        NetworkView view = new NetworkView(world);
        if (world == null) {
            return view;
        }
        Object worldKey = world.worldKey();
        Set<NetworkView.Site> visited = new HashSet<NetworkView.Site>();
        ArrayDeque<NetworkView.Site> queue = new ArrayDeque<NetworkView.Site>();
        NetworkView.Site start = new NetworkView.Site(worldKey, x, y, z);
        visited.add(start);
        queue.add(start);

        while (!queue.isEmpty()) {
            if (visited.size() > MAX_NODES) {
                view.setTruncated();
                break;
            }
            NetworkView.Site current = queue.poll();
            int cx = current.x();
            int cy = current.y();
            int cz = current.z();
            if (!world.isLoaded(cx, cy, cz)) {
                continue;
            }
            if (!world.isNetworkNode(cx, cy, cz)) {
                continue;
            }
            view.addSite(current);
            addConnectors(world, view, cx, cy, cz);

            boolean cable = world.isCable(cx, cy, cz);
            for (ForgeDirection direction : ForgeDirection.VALID_DIRECTIONS) {
                int nx = cx + direction.offsetX;
                int ny = cy + direction.offsetY;
                int nz = cz + direction.offsetZ;
                if (!world.isLoaded(nx, ny, nz)) {
                    if (cable) {
                        view.addAsleep(nx, ny, nz, "cable");
                    }
                    continue;
                }
                if (!world.isNetworkNode(nx, ny, nz)) {
                    continue;
                }
                NetworkView.Site next = new NetworkView.Site(worldKey, nx, ny, nz);
                if (visited.add(next)) {
                    queue.add(next);
                }
            }
        }
        return view;
    }

    private static void addConnectors(StorageWorld world, NetworkView view, int x, int y, int z) {
        TileEntity tile;
        try {
            tile = world.getTileEntity(x, y, z);
        } catch (Throwable ignored) {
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
}
