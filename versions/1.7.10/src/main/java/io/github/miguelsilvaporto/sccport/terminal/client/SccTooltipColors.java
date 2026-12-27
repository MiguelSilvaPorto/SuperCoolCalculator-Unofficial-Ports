/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Tooltip colours taken from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file client/SccTooltipColors.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Tooltip background and border colours of the original SCC screens. */
@SideOnly(Side.CLIENT)
public final class SccTooltipColors {

    public static final int BG_TOP = 0xF4141A24;
    public static final int BG_BOTTOM = 0xF40B0F16;
    public static final int BORDER_TOP = 0xC05FC9F8;
    public static final int BORDER_BOTTOM = 0x8033405A;

    private SccTooltipColors() {}
}
