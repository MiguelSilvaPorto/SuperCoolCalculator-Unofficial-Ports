package io.github.miguelsilvaporto.sccport.order;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Sliding-window limit of four order plan requests per second (20 game ticks) for each player.
 * Players are kept weakly so leaving a game does not keep them alive.
 */
public final class OrderRateLimit {

    private final int maxRequests;
    private final long windowTicks;
    private final Map<Object, ArrayDeque<Long>> times = new WeakHashMap<Object, ArrayDeque<Long>>();

    public OrderRateLimit() {
        this(OrderLimits.PLANS_PER_SECOND, OrderLimits.PLAN_WINDOW_TICKS);
    }

    public OrderRateLimit(int maxRequests, long windowTicks) {
        if (maxRequests <= 0) {
            throw new IllegalArgumentException("maxRequests");
        }
        if (windowTicks <= 0L) {
            throw new IllegalArgumentException("windowTicks");
        }
        this.maxRequests = maxRequests;
        this.windowTicks = windowTicks;
    }

    /** Returns whether one plan is allowed now and, when allowed, records it. */
    public synchronized boolean allow(Object player, long nowTicks) {
        if (player == null) {
            return false;
        }
        ArrayDeque<Long> queue = times.get(player);
        if (queue == null) {
            queue = new ArrayDeque<Long>();
            times.put(player, queue);
        }
        if (!queue.isEmpty() && nowTicks < queue.peekLast()
            .longValue()) {
            // A new world or a reset world time starts a fresh window.
            queue.clear();
        }
        while (!queue.isEmpty() && nowTicks - queue.peekFirst()
            .longValue() >= windowTicks) {
            queue.pollFirst();
        }
        if (queue.size() >= maxRequests) {
            return false;
        }
        queue.addLast(Long.valueOf(nowTicks));
        return true;
    }

    public synchronized void clear() {
        times.clear();
    }
}
