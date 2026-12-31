/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client side number formatting of the order list and farm watch windows; packets only carry
 * raw numbers and the client formats them in the language chosen in the game.
 */
package io.github.miguelsilvaporto.sccport.order.client;

import java.util.Locale;

import net.minecraft.client.resources.I18n;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.window.WindowNumbers;
import io.github.miguelsilvaporto.sccport.window.client.ClientLanguage;

/** Formatting helpers shared by the order list, watch and blueprint windows. */
@SideOnly(Side.CLIENT)
public final class OrderFormat {

    private OrderFormat() {}

    public static String number(long value) {
        return WindowNumbers.grouped(value, ClientLanguage.code());
    }

    /** Short form (12k, 1.2M, ...) with the decimal separator of the game language. */
    public static String shortNumber(long value) {
        return shortNumber(value, ClientLanguage.code());
    }

    public static String shortNumber(long value, String languageCode) {
        long abs = value < 0L ? -value : value;
        if (abs < 10000L) {
            return WindowNumbers.grouped(value, languageCode);
        }
        Locale locale = WindowNumbers.localeFor(languageCode);
        double scaled;
        String suffix;
        if (abs >= 1000000000L) {
            scaled = value / 1000000000.0D;
            suffix = "B";
        } else if (abs >= 1000000L) {
            scaled = value / 1000000.0D;
            suffix = "M";
        } else {
            scaled = value / 1000.0D;
            suffix = "k";
        }
        return String.format(locale, "%.1f%s", Double.valueOf(scaled), suffix);
    }

    /** Formatted rate per hour; unknown rates return -1. */
    public static String rateText(long ratePerHour) {
        if (ratePerHour < 0L) {
            return I18n.format("scc.gui.watch.state.idle");
        }
        return I18n.format("scc.gui.watch.rate", shortNumber(ratePerHour));
    }

    /** Status line key after trying to watch the pinned terminal items. */
    public static String pinnedStatusKey(int pinnedCount, int room, int added) {
        if (pinnedCount <= 0) {
            return "scc.gui.watch.pinned.none";
        }
        if (room <= 0) {
            return "scc.msg.watch.full";
        }
        if (added <= 0) {
            return "scc.gui.watch.pinned.already";
        }
        return "scc.gui.watch.pinned.done";
    }
}
