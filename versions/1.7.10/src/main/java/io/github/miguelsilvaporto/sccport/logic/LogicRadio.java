/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Radio values between Logic Calculators, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/LogicRadio.java. The port has no FTB Teams dependency, so the scope
 * is the block owner's UUID only; channels still cross networks and dimensions on one server.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.logic;

import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import net.minecraft.server.MinecraftServer;

public final class LogicRadio {

    public static final int FRESH = 25;
    private static final Object GLOBAL = new Object();
    private static final Map<Object, Map<String, Map<String, Sent>>> CHANNELS = new WeakHashMap<Object, Map<String, Map<String, Sent>>>();

    private LogicRadio() {}

    public static String scope(UUID owner) {
        return owner == null ? null : "p" + owner.toString();
    }

    private static Object serverKey(MinecraftServer server) {
        return server == null ? GLOBAL : server;
    }

    private static String key(String scope, String channel) {
        return scope + '\u0000'
            + channel.trim()
                .toLowerCase(Locale.ROOT);
    }

    public static synchronized void send(MinecraftServer server, String scope, String channel, String sender,
        long value, long now) {
        if (scope == null || channel == null
            || channel.trim()
                .isEmpty()) {
            return;
        }
        Map<String, Map<String, Sent>> scopes = CHANNELS.get(serverKey(server));
        if (scopes == null) {
            scopes = new java.util.HashMap<String, Map<String, Sent>>();
            CHANNELS.put(serverKey(server), scopes);
        }
        String key = key(scope, channel);
        Map<String, Sent> senders = scopes.get(key);
        if (senders == null) {
            senders = new java.util.HashMap<String, Sent>();
            scopes.put(key, senders);
        }
        senders.put(sender == null ? "" : sender, new Sent(value, now));
    }

    public static synchronized long read(MinecraftServer server, String scope, String channel, long now) {
        Map<String, Map<String, Sent>> scopes = CHANNELS.get(serverKey(server));
        if (scopes == null || scope == null
            || channel == null
            || channel.trim()
                .isEmpty()) {
            return 0L;
        }
        Map<String, Sent> senders = scopes.get(key(scope, channel));
        if (senders == null) {
            return 0L;
        }
        long result = 0L;
        boolean any = false;
        Iterator<Map.Entry<String, Sent>> iterator = senders.entrySet()
            .iterator();
        while (iterator.hasNext()) {
            Sent sent = iterator.next()
                .getValue();
            if (sent.at() > now) {
                continue;
            }
            if (now - sent.at() <= FRESH) {
                result = any ? Math.max(result, sent.value()) : sent.value();
                any = true;
            } else {
                iterator.remove();
            }
        }
        if (senders.isEmpty()) {
            scopes.remove(key(scope, channel));
        }
        return result;
    }

    public static synchronized int senders(MinecraftServer server, String scope, String channel, long now) {
        Map<String, Map<String, Sent>> scopes = CHANNELS.get(serverKey(server));
        if (scopes == null || scope == null
            || channel == null
            || channel.trim()
                .isEmpty()) {
            return 0;
        }
        Map<String, Sent> senders = scopes.get(key(scope, channel));
        if (senders == null) {
            return 0;
        }
        int count = 0;
        for (Sent sent : senders.values()) {
            if (now - sent.at() <= FRESH && sent.at() <= now) {
                count++;
            }
        }
        return count;
    }

    /** Drops all radio state; called when a server stops and by tests. */
    public static synchronized void clear() {
        CHANNELS.clear();
    }

    private static final class Sent {

        final long value;
        final long at;

        Sent(long value, long at) {
            this.value = value;
            this.at = at;
        }

        long value() {
            return value;
        }

        long at() {
            return at;
        }
    }
}
