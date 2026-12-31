/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Tick schedule of the terminal job list requests.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Decides which tick asks the server for the job list. */
@SideOnly(Side.CLIENT)
final class JobPolling {

    static final int TERMINAL_POLL_TICKS = 20;
    private int ticks;

    /** Returns true when the closed terminal should ask for its strip report. */
    boolean tick(JobsPanel panel) {
        if (panel != null && panel.isOpen()) {
            ticks = 0;
            panel.refresh(true);
            return false;
        }
        ticks++;
        if (ticks >= TERMINAL_POLL_TICKS) {
            ticks = 0;
            return true;
        }
        return false;
    }

    void reset() {
        ticks = 0;
    }
}
