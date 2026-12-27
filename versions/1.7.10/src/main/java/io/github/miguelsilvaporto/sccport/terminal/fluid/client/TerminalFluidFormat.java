/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Fluid amount and tooltip texts adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * files client/screen/SccGui.java (shortNumber and fluidIcon count), client/screen/NetworkTerminalScreen.java
 * (fluid tooltip) and assets/scc/lang/en_us.json.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.fluid.client;

import java.util.ArrayList;
import java.util.List;

import io.github.miguelsilvaporto.sccport.terminal.MonitorTerminalText;
import io.github.miguelsilvaporto.sccport.terminal.TerminalNumbers;
import io.github.miguelsilvaporto.sccport.window.client.ClientLanguage;

/** Pure fluid drawing texts: slot amount, tooltip lines and empty state. */
public final class TerminalFluidFormat {

    public static final String TIP_KEY = "scc.gui.terminal.fluid.tip";
    public static final String TANK_KEY = "scc.gui.terminal.fluid.tank";
    public static final String ORDER_KEY = "scc.gui.terminal.fluid.order";
    public static final String EMPTY_KEY = "scc.gui.terminal.fluid.empty";
    public static final String AMOUNT_KEY = "scc.gui.terminal.fluid.amount";

    public static final String GRAY = "\u00a77";
    public static final String AQUA = "\u00a7b";
    public static final String GREEN = "\u00a7a";

    private TerminalFluidFormat() {}

    /** Amount printed on the slot icon, as the original shortNumber(amount): 1000 -> "1K". */
    public static String shortAmount(long amount) {
        return TerminalNumbers.shortNumber(amount);
    }

    /** Tooltip amount line, as the original: "1,000 mB (1 x bucket)". */
    public static String detailAmount(long amount) {
        return MonitorTerminalText.translate(
            AMOUNT_KEY,
            "%s mB  (%s x bucket)",
            ClientLanguage.grouped(amount),
            ClientLanguage.grouped(amount / 1000L));
    }

    public static List<String> tooltipLines(String name, long amount, String tip, String tank, String order,
        boolean showOrder) {
        List<String> lines = new ArrayList<String>(5);
        lines.add(name == null ? "?" : name);
        lines.add(GRAY + detailAmount(amount));
        if (tip != null) {
            lines.add(AQUA + tip);
        }
        if (tank != null) {
            lines.add(GRAY + tank);
        }
        if (showOrder && order != null && !order.isEmpty()) {
            lines.add(GREEN + order);
        }
        return lines;
    }

    public static String emptyText(String translated) {
        return translated == null || translated.isEmpty() ? "No fluids stored." : translated;
    }
}
