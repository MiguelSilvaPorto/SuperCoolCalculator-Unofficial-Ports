/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Tracks the terminal screen whose container is still open, so the terminal stays reachable
 * while a child window (including NEI's recipe screen) is drawn over it.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Registry of the terminal behind child windows and the child-versus-close decision. */
@SideOnly(Side.CLIENT)
public final class TerminalScreens {

    public interface Tracked {

        boolean matchesTerminal(int x, int y, int z);
    }

    private static Tracked open;

    private TerminalScreens() {}

    public static void opened(Tracked screen) {
        if (screen != null) {
            open = screen;
        }
    }

    public static void closed(Tracked screen) {
        if (screen != null && open == screen) {
            open = null;
        }
    }

    public static void clear() {
        open = null;
    }

    public static Tracked behind(int x, int y, int z) {
        Tracked screen = open;
        return screen != null && screen.matchesTerminal(x, y, z) ? screen : null;
    }

    /** True when the terminal was replaced by another screen while its own container stays open. */
    public static boolean replacedByChild(Object screenContainer, Object openContainer) {
        return screenContainer != null && screenContainer == openContainer;
    }
}
