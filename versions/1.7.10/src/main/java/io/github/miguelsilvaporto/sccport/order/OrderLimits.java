package io.github.miguelsilvaporto.sccport.order;

/** Limits shared by the server validation, the order packets and the planning worker. */
public final class OrderLimits {

    public static final int MAX_AMOUNT = 1000000;
    public static final int MAX_PLAN_BYTES = 30000;
    public static final int MAX_RECENT_BYTES = 30000;
    public static final int MAX_REQUEST_BYTES = 32768;
    public static final int PLANS_PER_SECOND = 4;
    public static final long PLAN_WINDOW_TICKS = 20L;

    private OrderLimits() {}
}
