/*
 * Part of Super Cool Calculator (Unofficial Port).
 * One calculator owns a machine while a batch is inside it, so two orders never mix items
 * in the same machine.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;

/** Per-machine owner reservation shared by every adapter of the same tile entity. */
public final class MachineClaims {

    private static final Map<Object, Object> OWNERS = Collections.synchronizedMap(new WeakHashMap<Object, Object>());

    private MachineClaims() {}

    public static Object owner(Object host) {
        if (host == null) {
            return null;
        }
        return OWNERS.get(host);
    }

    public static boolean claim(Object host, Object owner) {
        if (host == null || owner == null) {
            return false;
        }
        synchronized (OWNERS) {
            Object current = OWNERS.get(host);
            if (current == null || Objects.equals(current, owner)) {
                OWNERS.put(host, owner);
                return true;
            }
            return false;
        }
    }

    public static void release(Object host, Object owner) {
        if (host == null || owner == null) {
            return;
        }
        synchronized (OWNERS) {
            if (Objects.equals(OWNERS.get(host), owner)) {
                OWNERS.remove(host);
            }
        }
    }
}
