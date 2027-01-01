/*
 * Part of Super Cool Calculator (Unofficial Port).
 * One calculator owns a machine while a batch is inside it, so two orders never mix items
 * in the same machine.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Who works in a machine; shared by every adapter of the same tile entity.
 * <p>
 * One task owns the machine. When it has sent everything it needs and its calculator does not lock, one more task may
 * wait behind it with its ingredients already in the same slots. They are kept apart by counting: the machine uses up
 * what the owner put in first. When the owner lets go, the machine belongs to the task behind it.
 */
public final class MachineClaims {

    /** The ingredients that wait behind the work of the owner. */
    static final class Behind {

        final Object task;
        final ItemKey key;
        final int count;

        Behind(Object task, ItemKey key, int count) {
            this.task = task;
            this.key = key;
            this.count = count;
        }
    }

    private static final class Claim {

        private Object owner;
        /** What a task behind has to make to fit in, null while nothing may be added. */
        private Object open;
        private Behind behind;
        private long keptUntil;
    }

    /** Stands in for an owner that has not come back yet after the world was loaded; its task may still claim. */
    static final Object KEPT = new Object();
    private static final long KEEP_MILLIS = 5000L;

    private static final Map<Object, Claim> CLAIMS = new WeakHashMap<Object, Claim>();

    private MachineClaims() {}

    public static Object owner(Object host) {
        synchronized (CLAIMS) {
            Claim claim = host == null ? null : CLAIMS.get(host);
            if (claim != null && claim.owner == KEPT && System.currentTimeMillis() > claim.keptUntil) {
                CLAIMS.remove(host);
                return null;
            }
            return claim == null ? null : claim.owner;
        }
    }

    public static boolean claim(Object host, Object owner) {
        if (host == null || owner == null) {
            return false;
        }
        synchronized (CLAIMS) {
            Claim claim = CLAIMS.get(host);
            if (claim == null || claim.owner == KEPT) {
                claim = new Claim();
                claim.owner = owner;
                CLAIMS.put(host, claim);
                return true;
            }
            return Objects.equals(claim.owner, owner);
        }
    }

    public static void release(Object host, Object owner) {
        if (host == null || owner == null) {
            return;
        }
        synchronized (CLAIMS) {
            Claim claim = CLAIMS.get(host);
            if (claim == null || !Objects.equals(claim.owner, owner)) {
                return;
            }
            if (claim.behind == null) {
                CLAIMS.remove(host);
                return;
            }
            claim.owner = claim.behind.task;
            claim.behind = null;
            claim.open = null;
        }
    }

    /** A task that waits behind keeps others away until the one ahead is back. */
    static void keep(Object host) {
        synchronized (CLAIMS) {
            Claim claim = host == null ? null : CLAIMS.get(host);
            if (host != null && (claim == null || claim.owner == KEPT)) {
                claim = new Claim();
                claim.owner = KEPT;
                claim.keptUntil = System.currentTimeMillis() + KEEP_MILLIS;
                CLAIMS.put(host, claim);
            }
        }
    }

    /** Nobody is waited for any more. */
    static void giveUp(Object host) {
        release(host, KEPT);
    }

    /** The owner says what may be added behind its work, null for nothing. */
    static void open(Object host, Object owner, Object work) {
        synchronized (CLAIMS) {
            Claim claim = host == null ? null : CLAIMS.get(host);
            if (claim != null && Objects.equals(claim.owner, owner)) {
                claim.open = work;
            }
        }
    }

    static boolean mayJoin(Object host, Object work) {
        synchronized (CLAIMS) {
            Claim claim = host == null ? null : CLAIMS.get(host);
            return claim != null && work != null && claim.behind == null && work.equals(claim.open);
        }
    }

    /** Only for a task that checked {@link #mayJoin} or that waited here before the world was loaded again. */
    static boolean join(Object host, Object task, ItemKey key, int count) {
        synchronized (CLAIMS) {
            Claim claim = host == null ? null : CLAIMS.get(host);
            if (claim == null || claim.behind != null || Objects.equals(claim.owner, task)) {
                return false;
            }
            claim.behind = new Behind(task, key, count);
            return true;
        }
    }

    static void leave(Object host, Object task) {
        synchronized (CLAIMS) {
            Claim claim = host == null ? null : CLAIMS.get(host);
            if (claim != null && claim.behind != null && Objects.equals(claim.behind.task, task)) {
                claim.behind = null;
            }
        }
    }

    static Behind behind(Object host) {
        synchronized (CLAIMS) {
            Claim claim = host == null ? null : CLAIMS.get(host);
            return claim == null ? null : claim.behind;
        }
    }
}
