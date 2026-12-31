/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client side server stock feed of the blueprint window: asks the server for the stock of the
 * plan items and renews it on a throttle, so the numbers no longer depend on the terminal
 * screen staying open.
 */
package io.github.miguelsilvaporto.sccport.order.client;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import io.github.miguelsilvaporto.sccport.order.OrderBook;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;

/** Throttled renewal of the server stock snapshot used by the blueprint table. */
public final class BlueprintStockFeed {

    public static final long RENEW_MS = 2000L;

    /** Sends one stock request for the given keys; the screen binds this to the network. */
    public interface Sender {

        boolean request(Collection<ItemKey> keys, int nonce);
    }

    private Map<ItemKey, Long> stock = Collections.emptyMap();
    private int nonce;
    private long askedAt;
    private int revision;

    public boolean due(long now) {
        return askedAt == 0L || now - askedAt >= RENEW_MS;
    }

    /** Forces the next {@link #renew} to send at once, for a changed plan. */
    public void expire() {
        askedAt = 0L;
    }

    public boolean renew(long now, Collection<ItemKey> keys, Sender sender) {
        if (sender == null || keys == null || keys.isEmpty() || !due(now)) {
            return false;
        }
        nonce++;
        askedAt = now;
        sender.request(keys, nonce);
        return true;
    }

    public boolean accept(NBTTagCompound answer) {
        if (answer == null || nonce <= 0 || answer.getInteger("nonce") != nonce) {
            return false;
        }
        Map<ItemKey, Long> next = new LinkedHashMap<ItemKey, Long>();
        NBTTagList items = answer.getTagList("items", 10);
        for (int i = 0; i < items.tagCount() && next.size() < OrderBook.MAX_LINES; i++) {
            NBTTagCompound entry = items.getCompoundTagAt(i);
            String encoded = entry.getString("k");
            if (encoded.isEmpty() || encoded.length() > OrderBook.MAX_KEY_CHARS) {
                continue;
            }
            ItemKey key = TerminalItemCodec.decodeKey(encoded);
            if (key == null) {
                continue;
            }
            next.put(key, Long.valueOf(Math.max(0L, entry.getLong("n"))));
        }
        stock = Collections.unmodifiableMap(next);
        revision++;
        return true;
    }

    public Map<ItemKey, Long> stock() {
        return stock;
    }

    public int revision() {
        return revision;
    }

    public int nonce() {
        return nonce;
    }
}
