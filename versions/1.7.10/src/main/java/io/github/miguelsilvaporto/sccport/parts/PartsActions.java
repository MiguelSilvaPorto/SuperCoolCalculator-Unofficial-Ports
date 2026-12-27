/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Action constants shared by the network parts windows and the server handler.
 */
package io.github.miguelsilvaporto.sccport.parts;

public final class PartsActions {

    public static final int INTERFACE_SET_FILTER = 1;
    public static final int INTERFACE_SET_AMOUNT = 2;

    public static final int REQUESTER_SET_ITEM = 20;
    public static final int REQUESTER_SET_AMOUNT = 21;
    public static final int REQUESTER_SET_INTERVAL = 22;
    public static final int REQUESTER_SET_BATCH = 23;
    public static final int REQUESTER_TOGGLE = 24;
    public static final int REQUESTER_CLEAR = 25;
    public static final int REQUESTER_QUIET = 26;
    public static final int REQUESTER_TOGGLE_FLUID = 27;

    public static final int EMITTER_SET_ITEM = 30;
    public static final int EMITTER_SET_AMOUNT = 31;
    public static final int EMITTER_SET_MODE = 32;

    private PartsActions() {}
}
