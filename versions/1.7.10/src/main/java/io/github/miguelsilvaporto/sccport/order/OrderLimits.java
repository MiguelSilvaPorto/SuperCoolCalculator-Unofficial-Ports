package io.github.miguelsilvaporto.sccport.order;

import io.github.miguelsilvaporto.sccport.NetworkMessageGuard;

/** Limits shared by the server validation, the order packets and the planning worker. */
public final class OrderLimits {

    public static final int MAX_AMOUNT = 1000000;
    public static final int MAX_PLAN_BYTES = 30000;
    public static final int MAX_RECENT_BYTES = 30000;
    public static final int MAX_REQUEST_BYTES = NetworkMessageGuard.MAX_BYTES;
    public static final int PLANS_PER_SECOND = 4;
    public static final long PLAN_WINDOW_TICKS = 20L;
    public static final int MAX_TREE_BYTES = 30000;
    public static final int MAX_RECIPES_BYTES = 30000;
    public static final int MAX_INGREDIENT_BYTES = 30000;
    public static final int MAX_TREE_NODES = 2500;
    public static final int MAX_RECIPE_PAGE = 6;
    public static final int MAX_RECIPE_INGREDIENTS = 36;
    public static final int MAX_ACCEPTED_ITEMS = 64;
    public static final int MAX_INGREDIENT_OPTIONS = 256;
    public static final int TREE_REQUESTS_PER_WINDOW = 12;
    public static final int RECIPE_REQUESTS_PER_WINDOW = 6;
    public static final int CHOICE_REQUESTS_PER_WINDOW = 12;
    public static final long REQUEST_WINDOW_TICKS = 20L;
    public static final int MAX_ID_CHARS = 128;

    private OrderLimits() {}
}
