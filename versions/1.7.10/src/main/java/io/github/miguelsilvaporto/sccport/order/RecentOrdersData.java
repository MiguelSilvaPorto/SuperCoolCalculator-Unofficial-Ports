/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Per-player recent order persistence adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * files network/RecentOrders.java and client/RecentOrdersClient.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.WorldSavedData;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;

/** World saved data holding each player's recent orders across restarts (max 18 per player). */
public final class RecentOrdersData extends WorldSavedData {

    public static final String DATA_NAME = "scc_unofficial_recent_orders";

    /** Persistent encoding of an item identity, injectable for tests. */
    public interface KeyCodec {

        String encode(ItemKey key);

        ItemKey decode(String encoded);
    }

    public static final KeyCodec REGISTRY = new KeyCodec() {

        @Override
        public String encode(ItemKey key) {
            return TerminalItemCodec.encodeKey(key);
        }

        @Override
        public ItemKey decode(String encoded) {
            return TerminalItemCodec.decodeKey(encoded);
        }
    };

    private final KeyCodec codec;
    private final Map<String, List<OrderRecentLine>> byPlayer = new LinkedHashMap<String, List<OrderRecentLine>>();

    public RecentOrdersData(String name) {
        this(name, REGISTRY);
    }

    public RecentOrdersData(String name, KeyCodec codec) {
        super(name);
        this.codec = codec == null ? REGISTRY : codec;
    }

    public List<OrderRecentLine> lines(String player) {
        if (player == null) {
            return Collections.emptyList();
        }
        List<OrderRecentLine> lines = byPlayer.get(player);
        return lines == null ? Collections.<OrderRecentLine>emptyList()
            : Collections.unmodifiableList(new ArrayList<OrderRecentLine>(lines));
    }

    public void setLines(String player, List<OrderRecentLine> lines) {
        if (player == null) {
            return;
        }
        List<OrderRecentLine> normalized = OrderRecentHistory.normalize(lines);
        if (normalized.isEmpty()) {
            if (byPlayer.remove(player) != null) {
                markDirty();
            }
            return;
        }
        byPlayer.put(player, normalized);
        markDirty();
    }

    public void record(String player, ItemKey key, long amount) {
        setLines(player, OrderRecentHistory.record(lines(player), key, amount));
    }

    public void forget(String player, ItemKey key) {
        setLines(player, OrderRecentHistory.forget(lines(player), key));
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        byPlayer.clear();
        if (tag == null) {
            return;
        }
        NBTTagList players = tag.getTagList("players", 10);
        for (int i = 0; i < players.tagCount(); i++) {
            NBTTagCompound entry = players.getCompoundTagAt(i);
            String who = entry.getString("who");
            if (who == null || who.isEmpty()) {
                continue;
            }
            List<OrderRecentLine> lines = new ArrayList<OrderRecentLine>();
            NBTTagList orders = entry.getTagList("orders", 10);
            for (int j = 0; j < orders.tagCount() && lines.size() < OrderRecentHistory.MAX; j++) {
                NBTTagCompound order = orders.getCompoundTagAt(j);
                String encoded = order.getString("k");
                ItemKey key = encoded == null || encoded.isEmpty() ? null : codec.decode(encoded);
                long amount = order.getLong("n");
                if (key != null && amount >= 1L) {
                    long clamped = Math.min(OrderLimits.MAX_AMOUNT, amount);
                    try {
                        lines.add(new OrderRecentLine(key, clamped));
                    } catch (IllegalArgumentException ignored) {
                        // Skip malformed rows instead of losing the whole list.
                    }
                }
            }
            List<OrderRecentLine> normalized = OrderRecentHistory.normalize(lines);
            if (!normalized.isEmpty()) {
                byPlayer.put(who, normalized);
            }
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        NBTTagList players = new NBTTagList();
        for (Map.Entry<String, List<OrderRecentLine>> entry : byPlayer.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null
                || entry.getValue()
                    .isEmpty()) {
                continue;
            }
            NBTTagCompound playerTag = new NBTTagCompound();
            playerTag.setString("who", entry.getKey());
            NBTTagList orders = new NBTTagList();
            for (OrderRecentLine line : entry.getValue()) {
                String encoded = codec.encode(line.getKey());
                if (encoded == null || encoded.isEmpty()) {
                    continue;
                }
                NBTTagCompound order = new NBTTagCompound();
                order.setString("k", encoded);
                order.setLong("n", line.getAmount());
                orders.appendTag(order);
                if (orders.tagCount() >= OrderRecentHistory.MAX) {
                    break;
                }
            }
            if (orders.tagCount() > 0) {
                playerTag.setTag("orders", orders);
                players.appendTag(playerTag);
            }
        }
        tag.setTag("players", players);
    }
}
