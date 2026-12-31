/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Per-player Star Logbook and statistics storage, adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), network/StarLog.java and network/StarStats.java (SavedData).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.storage.MapStorage;

/** WorldSavedData holding per-player milestone days and statistics counters. */
public final class StarLogStore extends WorldSavedData {

    public static final String DATA_NAME = "scc_cosmos_starlog";

    private final Map<UUID, Map<String, Integer>> logs = new LinkedHashMap<UUID, Map<String, Integer>>();
    private final Map<UUID, Map<String, Long>> stats = new LinkedHashMap<UUID, Map<String, Long>>();

    public StarLogStore(String name) {
        super(name);
    }

    public StarLogStore() {
        super(DATA_NAME);
    }

    public static StarLogStore get(World world) {
        if (world == null) {
            return null;
        }
        MinecraftServer server = MinecraftServer.getServer();
        World storageWorld = world;
        if (server != null && server.worldServers != null
            && server.worldServers.length > 0
            && server.worldServers[0] != null) {
            storageWorld = server.worldServers[0];
        }
        try {
            MapStorage storage = storageWorld.perWorldStorage;
            if (storage == null) {
                return null;
            }
            WorldSavedData loaded = storage.loadData(StarLogStore.class, DATA_NAME);
            if (loaded instanceof StarLogStore) {
                return (StarLogStore) loaded;
            }
            StarLogStore created = new StarLogStore(DATA_NAME);
            storage.setData(DATA_NAME, created);
            return created;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public Map<String, Integer> log(UUID player) {
        Map<String, Integer> map = player == null ? null : logs.get(player);
        return map == null ? new LinkedHashMap<String, Integer>() : map;
    }

    public Map<String, Long> stats(UUID player) {
        Map<String, Long> map = player == null ? null : stats.get(player);
        return map == null ? new LinkedHashMap<String, Long>() : map;
    }

    public boolean hasMilestone(UUID player, String id) {
        return player != null && id != null && log(player).containsKey(id);
    }

    /** Adds a milestone once; returns true when it is new. */
    public boolean record(UUID player, String id, int day) {
        if (player == null || id == null || StarLog.find(id) == null) {
            return false;
        }
        Map<String, Integer> map = logs.get(player);
        if (map == null) {
            map = new LinkedHashMap<String, Integer>();
            logs.put(player, map);
        }
        if (map.containsKey(id)) {
            return false;
        }
        map.put(id, Integer.valueOf(Math.max(0, day)));
        markDirty();
        return true;
    }

    public boolean hasStat(UUID player, String id) {
        return player != null && id != null && stats(player).containsKey(id);
    }

    public void addStat(UUID player, String id, long amount) {
        if (player == null || id == null || amount <= 0L) {
            return;
        }
        Map<String, Long> map = stats.get(player);
        if (map == null) {
            map = new LinkedHashMap<String, Long>();
            stats.put(player, map);
        }
        Long old = map.get(id);
        long sum = (old == null ? 0L : old.longValue()) + amount;
        if (sum < 0L) {
            sum = Long.MAX_VALUE;
        }
        map.put(id, Long.valueOf(sum));
        markDirty();
    }

    public String logText(UUID player) {
        StringBuilder out = new StringBuilder();
        for (Map.Entry<String, Integer> entry : log(player).entrySet()) {
            if (out.length() > 0) {
                out.append(',');
            }
            out.append(entry.getKey())
                .append(':')
                .append(
                    entry.getValue()
                        .intValue());
        }
        return out.toString();
    }

    public String statsText(UUID player) {
        StringBuilder out = new StringBuilder();
        for (Map.Entry<String, Long> entry : stats(player).entrySet()) {
            if (out.length() > 0) {
                out.append(',');
            }
            out.append(entry.getKey())
                .append(':')
                .append(
                    entry.getValue()
                        .longValue());
        }
        return out.toString();
    }

    public static String parseLogLine(String key) {
        int split = key == null ? -1 : key.lastIndexOf(':');
        if (split <= 0) {
            return null;
        }
        try {
            Integer.parseInt(key.substring(split + 1));
            return key.substring(0, split);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    public static Map<String, Integer> parseLog(String text) {
        Map<String, Integer> result = new LinkedHashMap<String, Integer>();
        if (text == null || text.isEmpty()) {
            return result;
        }
        for (String part : text.split(",")) {
            int split = part.lastIndexOf(':');
            if (split <= 0) {
                continue;
            }
            try {
                result.put(part.substring(0, split), Integer.valueOf(Integer.parseInt(part.substring(split + 1))));
            } catch (NumberFormatException ignored) {
                // Ignore a malformed token from a broken packet.
            }
        }
        return result;
    }

    public static Map<String, Long> parseStats(String text) {
        Map<String, Long> result = new LinkedHashMap<String, Long>();
        if (text == null || text.isEmpty()) {
            return result;
        }
        for (String part : text.split(",")) {
            int split = part.lastIndexOf(':');
            if (split <= 0) {
                continue;
            }
            try {
                result.put(part.substring(0, split), Long.valueOf(Long.parseLong(part.substring(split + 1))));
            } catch (NumberFormatException ignored) {
                // Ignore a malformed token from a broken packet.
            }
        }
        return result;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        logs.clear();
        stats.clear();
        if (tag == null) {
            return;
        }
        NBTTagList logList = tag.getTagList("logs", 10);
        for (int i = 0; i < logList.tagCount(); i++) {
            NBTTagCompound entry = logList.getCompoundTagAt(i);
            UUID uuid = parseUuid(entry.getString("id"));
            if (uuid == null) {
                continue;
            }
            NBTTagCompound values = entry.getCompoundTag("v");
            Map<String, Integer> map = new LinkedHashMap<String, Integer>();
            for (Object keyObject : values.func_150296_c()) {
                String key = String.valueOf(keyObject);
                map.put(key, Integer.valueOf(values.getInteger(key)));
            }
            logs.put(uuid, map);
        }
        NBTTagList statList = tag.getTagList("stats", 10);
        for (int i = 0; i < statList.tagCount(); i++) {
            NBTTagCompound entry = statList.getCompoundTagAt(i);
            UUID uuid = parseUuid(entry.getString("id"));
            if (uuid == null) {
                continue;
            }
            NBTTagCompound values = entry.getCompoundTag("v");
            Map<String, Long> map = new LinkedHashMap<String, Long>();
            for (Object keyObject : values.func_150296_c()) {
                String key = String.valueOf(keyObject);
                map.put(key, Long.valueOf(values.getLong(key)));
            }
            stats.put(uuid, map);
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        NBTTagList logList = new NBTTagList();
        for (Map.Entry<UUID, Map<String, Integer>> player : logs.entrySet()) {
            NBTTagCompound entry = new NBTTagCompound();
            entry.setString(
                "id",
                player.getKey()
                    .toString());
            NBTTagCompound values = new NBTTagCompound();
            for (Map.Entry<String, Integer> value : player.getValue()
                .entrySet()) {
                values.setInteger(
                    value.getKey(),
                    value.getValue()
                        .intValue());
            }
            entry.setTag("v", values);
            logList.appendTag(entry);
        }
        tag.setTag("logs", logList);
        NBTTagList statList = new NBTTagList();
        for (Map.Entry<UUID, Map<String, Long>> player : stats.entrySet()) {
            NBTTagCompound entry = new NBTTagCompound();
            entry.setString(
                "id",
                player.getKey()
                    .toString());
            NBTTagCompound values = new NBTTagCompound();
            for (Map.Entry<String, Long> value : player.getValue()
                .entrySet()) {
                values.setLong(
                    value.getKey(),
                    value.getValue()
                        .longValue());
            }
            entry.setTag("v", values);
            statList.appendTag(entry);
        }
        tag.setTag("stats", statList);
    }

    private static UUID parseUuid(String text) {
        try {
            return UUID.fromString(text);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Test helper: unique milestone ids recorded for a player. */
    public Set<String> milestoneIds(UUID player) {
        return log(player).keySet();
    }
}
