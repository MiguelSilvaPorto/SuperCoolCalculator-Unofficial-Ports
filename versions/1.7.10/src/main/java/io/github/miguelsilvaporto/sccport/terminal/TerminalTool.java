/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Operations of the extra terminal bar buttons: store inventory, network check, machine overview
 * and the black hole dialog.
 */
package io.github.miguelsilvaporto.sccport.terminal;

/** Shared constants of the terminal tool requests. Every value is checked again on the server. */
public final class TerminalTool {

    public static final int OP_STORE_INVENTORY = 0;
    public static final int OP_NET_CHECK = 1;
    public static final int OP_MACHINE_OVERVIEW = 2;
    public static final int OP_HOLE_ASK = 3;
    public static final int OP_HOLE_DUMP = 4;

    public static final int HOLE_NETWORK = 0;
    public static final int HOLE_CARRIED = 1;

    /** Upper bound of an encoded item key or of an argument string. */
    public static final int MAX_TEXT = 2048;
    public static final int MAX_ICON = 160;
    public static final long MAX_AMOUNT = 1_000_000_000_000L;
    public static final int MAX_HOLE_AMOUNT = 100_000_000;

    private TerminalTool() {}

    public static boolean validOp(int op) {
        return op >= OP_STORE_INVENTORY && op <= OP_HOLE_DUMP;
    }

    public static boolean validHoleSource(int source) {
        return source == HOLE_NETWORK || source == HOLE_CARRIED;
    }
}
