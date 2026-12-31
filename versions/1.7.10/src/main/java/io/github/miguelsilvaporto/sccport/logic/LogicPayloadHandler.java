/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client handler of chunked server-to-client Logic Calculator payloads. Reassembles and
 * validates here, then hands the complete message to the sided proxy (never client classes in
 * common code). Adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/LogicPayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.logic;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;

/** Reassembles LogicPayload chunks and hands them to the client proxy. */
public final class LogicPayloadHandler implements IMessageHandler<LogicPayload, IMessage> {

    private static final int MAX_PENDING = 32;
    private static final long STALE_MS = 15000L;
    private final Map<Integer, Assembly> pending = new HashMap<Integer, Assembly>();

    private static final class Assembly {

        final int x;
        final int y;
        final int z;
        final int mode;
        final int parts;
        final String[] data;
        int received;
        final long at;

        Assembly(LogicPayload first) {
            x = first.x();
            y = first.y();
            z = first.z();
            mode = first.mode();
            parts = first.parts();
            data = new String[parts];
            at = System.currentTimeMillis();
        }
    }

    @Override
    public IMessage onMessage(LogicPayload message, MessageContext ctx) {
        if (message == null || !message.isValid() || ctx == null || ctx.side != Side.CLIENT) {
            return null;
        }
        int x = 0;
        int y = 0;
        int z = 0;
        int mode = 0;
        String text = null;
        String extra = null;
        synchronized (this) {
            clean();
            Integer key = Integer.valueOf(message.id());
            Assembly assembly = pending.get(key);
            if (assembly == null) {
                if (pending.size() >= MAX_PENDING) {
                    return null;
                }
                assembly = new Assembly(message);
                pending.put(key, assembly);
            }
            if (assembly.x != message.x() || assembly.y != message.y()
                || assembly.z != message.z()
                || assembly.mode != message.mode()
                || assembly.parts != message.parts()) {
                pending.remove(key);
                return null;
            }
            if (assembly.data[message.part()] != null) {
                return null;
            }
            assembly.data[message.part()] = message.data();
            assembly.received++;
            if (assembly.received == assembly.parts) {
                pending.remove(key);
                x = assembly.x;
                y = assembly.y;
                z = assembly.z;
                mode = assembly.mode;
                StringBuilder base64 = new StringBuilder();
                for (String piece : assembly.data) {
                    if (piece == null) {
                        base64 = null;
                        break;
                    }
                    base64.append(piece);
                    if (base64.length() > 1200000) {
                        base64 = null;
                        break;
                    }
                }
                if (base64 != null) {
                    String[] decoded = LogicPayload.decodeBody(base64.toString());
                    if (decoded != null) {
                        text = decoded[0];
                        extra = decoded[1];
                    }
                }
            }
        }
        if (text == null) {
            return null;
        }
        try {
            if (LogicMod.proxy != null) {
                LogicMod.proxy.receivePayload(x, y, z, mode, text, extra == null ? "" : extra);
            }
        } catch (Throwable ignored) {
            // invalid UI state must never disconnect the client
        }
        return null;
    }

    private void clean() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<Integer, Assembly>> iterator = pending.entrySet()
            .iterator();
        while (iterator.hasNext()) {
            Assembly assembly = iterator.next()
                .getValue();
            if (now - assembly.at > STALE_MS) {
                iterator.remove();
            }
        }
    }
}
