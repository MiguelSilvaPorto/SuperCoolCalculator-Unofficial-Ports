package io.github.miguelsilvaporto.sccport.distributor;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ChatStyle;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import io.github.miguelsilvaporto.sccport.notice.SccNotices;

/** Small translation helpers for distributor reasons, rules and chat messages. */
public final class DistributorText {

    private DistributorText() {}

    public static String ruleName(String englishRule) {
        if (englishRule == null) {
            return StatCollector.translateToLocal("scc.gui.distributor.rule.auto");
        }
        String value = englishRule.trim();
        if ("always machine".equals(value)) {
            return StatCollector.translateToLocal("scc.gui.distributor.rule.machine");
        }
        if ("always battery".equals(value)) {
            return StatCollector.translateToLocal("scc.gui.distributor.rule.battery");
        }
        if ("never".equals(value)) {
            return StatCollector.translateToLocal("scc.gui.distributor.rule.never");
        }
        return StatCollector.translateToLocal("scc.gui.distributor.rule.auto");
    }

    /** Maps the classifier/skip English reason into a localized line for the row tooltip. */
    public static String reason(String reason) {
        if (reason == null || reason.isEmpty()) {
            return "";
        }
        String lower = reason.toLowerCase();
        String key;
        if (lower.contains("over the tier limit")) {
            key = "scc.gui.distributor.reason.limit";
        } else if (lower.contains("excluded")) {
            key = "scc.gui.distributor.reason.excluded";
        } else if (lower.contains("not loaded")) {
            key = "scc.gui.distributor.reason.unloaded";
        } else if (lower.contains("outside") || lower.contains("range")) {
            key = "scc.gui.distributor.reason.range";
        } else if (lower.contains("own") || lower.contains("scc block")) {
            key = "scc.gui.distributor.reason.own";
        } else if (lower.contains("cannot receive") || lower.contains("no fe")) {
            key = "scc.gui.distributor.reason.no_fe";
        } else if (lower.contains("network source")) {
            key = "scc.gui.distributor.reason.network";
        } else if (lower.contains("never")) {
            key = "scc.gui.distributor.reason.never";
        } else if (lower.contains("other network") || lower.contains("ignored")) {
            key = "scc.gui.distributor.reason.other_network";
        } else if (lower.contains("linked")) {
            key = "scc.gui.distributor.reason.linked";
        } else if (lower.contains("battery")) {
            key = "scc.gui.distributor.reason.battery";
        } else if (lower.contains("small buffer") || lower.contains("own buffer")
            || lower.contains("not a battery")
            || lower.contains("machine")) {
                key = "scc.gui.distributor.reason.machine";
            } else if (lower.contains("decide")) {
                key = "scc.gui.distributor.reason.alone";
            } else {
                return "";
            }
        String translated = StatCollector.translateToLocal(key);
        return translated == null || translated.equals(key) ? "" : translated;
    }

    public static void tell(EntityPlayer player, String key, EnumChatFormatting color, Object... args) {
        if (player == null) {
            return;
        }
        try {
            ChatComponentTranslation message = new ChatComponentTranslation(
                key,
                io.github.miguelsilvaporto.sccport.lang.ChatNumbers.args(args));
            message.setChatStyle(new ChatStyle().setColor(color == null ? EnumChatFormatting.GOLD : color));
            SccNotices.actionBar(player, message);
        } catch (Throwable ignored) {
            // A message must never break an interaction.
        }
    }

    public static String tr(String key) {
        return StatCollector.translateToLocal(key);
    }

    public static String tr(String key, Object... args) {
        return StatCollector.translateToLocalFormatted(key, args);
    }
}
