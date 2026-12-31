/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Persisted gate list adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/WormholeGates.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole;

import java.util.List;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.MapStorage;

/** Overworld saved data of every Wormhole Gate (persists while its chunk is unloaded). */
public final class WormholeGates extends WorldSavedData {

    public static final String DATA_NAME = "scc_wormhole_gates";
    private final WormholeGateStore store = new WormholeGateStore();

    public WormholeGates(String name) {
        super(name == null || name.isEmpty() ? DATA_NAME : name);
    }

    /** Reads or creates the overworld store; never loads a chunk or a world. */
    public static WormholeGates get(World world) {
        if (world == null || world.isRemote) {
            return null;
        }
        MapStorage storage = null;
        if (world.provider != null && world.provider.dimensionId == 0) {
            storage = world.perWorldStorage;
        } else {
            MinecraftServer server = serverOf(world);
            if (server != null) {
                WorldServer overworld = server.worldServerForDimension(0);
                if (overworld != null) {
                    storage = overworld.perWorldStorage;
                }
            }
        }
        return fromStorage(storage);
    }

    private static WormholeGates fromStorage(MapStorage storage) {
        if (storage == null) {
            return null;
        }
        try {
            WorldSavedData loaded = storage.loadData(WormholeGates.class, DATA_NAME);
            if (loaded instanceof WormholeGates) {
                return (WormholeGates) loaded;
            }
            WormholeGates created = new WormholeGates(DATA_NAME);
            storage.setData(DATA_NAME, created);
            return created;
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static MinecraftServer serverOf(World world) {
        if (world instanceof WorldServer) {
            try {
                MinecraftServer server = ((WorldServer) world).func_73046_m();
                if (server != null) {
                    return server;
                }
            } catch (Throwable ignored) {
                // fall through to the static server
            }
        }
        try {
            return MinecraftServer.getServer();
        } catch (Throwable ignored) {
            return null;
        }
    }

    public WormholeGateStore.Entry entry(int dimension, int x, int y, int z) {
        return store.entry(dimension, x, y, z);
    }

    public List<WormholeGateStore.Entry> ofNetwork(String network) {
        return store.ofNetwork(network);
    }

    public void put(int dimension, int x, int y, int z, String label, String network) {
        if (store.put(dimension, x, y, z, label, network)) {
            markDirty();
        }
    }

    public void remove(int dimension, int x, int y, int z) {
        if (store.remove(dimension, x, y, z)) {
            markDirty();
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        store.readFromNBT(tag);
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        store.writeToNBT(tag);
    }

    public static String controllerKey(int dimension, int x, int y, int z) {
        return dimension + "@" + x + "," + y + "," + z;
    }

    /** Parses a controller key; returns null for malformed keys. */
    public static WormholeNetworks.Position controllerOf(String key) {
        if (key == null || key.isEmpty()) {
            return null;
        }
        int at = key.lastIndexOf('@');
        if (at <= 0 || at + 1 >= key.length()) {
            return null;
        }
        int dimension;
        try {
            dimension = Integer.parseInt(key.substring(0, at));
        } catch (NumberFormatException exception) {
            return null;
        }
        String[] parts = key.substring(at + 1)
            .split(",");
        if (parts.length != 3) {
            return null;
        }
        try {
            return new WormholeNetworks.Position(
                dimension,
                Integer.parseInt(parts[0]),
                Integer.parseInt(parts[1]),
                Integer.parseInt(parts[2]));
        } catch (NumberFormatException exception) {
            return null;
        }
    }
}
