/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Layout and texts follow SccHelp.java of Super Cool Calculator 1.7.3 (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.event.ClickEvent;
import net.minecraft.event.HoverEvent;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;

import io.github.miguelsilvaporto.sccport.controller.ControllerCommandLogic;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;

/** {@code /scc help}: every command the sender may use, translated by the client, to click on. */
final class SccHelp {

    /** Id, syntax, example and who may use it. */
    static final String[][] TOPICS = { { "network", "/scc network [x y z]", "/scc network", "all" },
        { "settings", "/scc <setting> [value|on|off]", "/scc powerFactor 50", "op" },
        { "power", "/scc power [on|off]", "/scc power off", "op" }, { "list", "/scc list", "/scc list", "op" },
        { "status", "/scc status", "/scc status", "op" }, { "report", "/scc report", "/scc report", "op" },
        { "trust", "/scc trust <player> [rights]", "/scc trust Steve take,order", "owner" },
        { "untrust", "/scc untrust <player>", "/scc untrust Steve", "owner" },
        { "rights", "/scc rights", "/scc rights", "owner" },
        { "guide", "/scc guide [chapter] [head]", "/scc guide quarry", "all" },
        { "order", "/scc order <item> [amount]", "/scc order minecraft:iron_ingot 64", "all" },
        { "reloadconfig", "/scc reloadconfig", "/scc reloadconfig", "op" },
        { "orbitvisuals", "/scc orbitvisuals [status|on|off]", "/scc orbitvisuals status", "op" },
        { "doctor", "/scc doctor", "/scc doctor", "op" }, { "selftest", "/scc selftest", "/scc selftest", "op" },
        { "unstick", "/scc unstick", "/scc unstick", "op" }, { "drain", "/scc drain [chunks]", "/scc drain 4", "op" },
        { "profile", "/scc profile [on|off|reset]", "/scc profile on", "op" },
        { "meteor", "/scc meteor [x y z]", "/scc meteor", "op" },
        { "sky", "/scc sky [conjunction|shower]", "/scc sky", "op" } };

    private SccHelp() {}

    /** @param word what follows {@code /scc help}, or null */
    static List<IChatComponent> lines(String word, boolean operator) {
        List<IChatComponent> lines = new ArrayList<IChatComponent>();
        if (word == null || word.isEmpty()) {
            overview(lines, operator);
            return lines;
        }
        if (operator && "settings".equalsIgnoreCase(word)) {
            lines.add(text(EnumChatFormatting.AQUA, "scc.help.settings.title", Integer.valueOf(1), Integer.valueOf(1)));
            for (String name : ControllerCommandLogic.names()) {
                setting(lines, name);
            }
            lines.add(text(EnumChatFormatting.DARK_GRAY, "scc.help.settings.file"));
            return lines;
        }
        for (String[] topic : TOPICS) {
            if (topic[0].equalsIgnoreCase(word) && may(topic, operator)) {
                lines.add(text(EnumChatFormatting.AQUA, "scc.help.head", topic[0]));
                lines.add(text(EnumChatFormatting.WHITE, "scc.help.syntax", topic[1]));
                lines.add(text(EnumChatFormatting.GRAY, "scc.help.cmd." + topic[0] + ".more"));
                IChatComponent example = text(EnumChatFormatting.YELLOW, "scc.help.example", topic[2]);
                lines.add(suggest(example, topic[2]));
                lines.add(
                    text(
                        EnumChatFormatting.DARK_GRAY,
                        "scc.help.who",
                        new ChatComponentTranslation("scc.help.perm." + topic[3])));
                return lines;
            }
        }
        for (String name : ControllerCommandLogic.names()) {
            if (operator && name.equalsIgnoreCase(word)) {
                lines.add(text(EnumChatFormatting.AQUA, "scc.help.head", name));
                setting(lines, name);
                return lines;
            }
        }
        lines.add(text(EnumChatFormatting.RED, "scc.help.unknown", word));
        return lines;
    }

    static String[] suggestions(boolean operator) {
        List<String> words = new ArrayList<String>();
        for (String[] topic : TOPICS) {
            if (may(topic, operator)) {
                words.add(topic[0]);
            }
        }
        if (operator) {
            for (String name : ControllerCommandLogic.names()) {
                if (!words.contains(name)) {
                    words.add(name);
                }
            }
        }
        return words.toArray(new String[0]);
    }

    /** What a click puts in the chat line: the command up to its first argument. */
    static String fill(String[] topic) {
        if ("settings".equals(topic[0])) {
            return "/scc ";
        }
        int end = topic[1].indexOf(" [");
        return end < 0 ? topic[1] : topic[1].substring(0, end) + " ";
    }

    private static boolean may(String[] topic, boolean operator) {
        return operator || !"op".equals(topic[3]);
    }

    private static void overview(List<IChatComponent> lines, boolean operator) {
        lines.add(text(EnumChatFormatting.AQUA, "scc.help.title"));
        for (String[] topic : TOPICS) {
            if (!may(topic, operator)) {
                continue;
            }
            IChatComponent line = new ChatComponentText("");
            line.appendSibling(
                suggest(colour(new ChatComponentText(topic[1]), EnumChatFormatting.YELLOW), fill(topic)));
            line.appendSibling(colour(new ChatComponentText(" - "), EnumChatFormatting.DARK_GRAY));
            line.appendSibling(text(EnumChatFormatting.GRAY, "scc.help.cmd." + topic[0]));
            line.appendSibling(new ChatComponentText(" "));
            IChatComponent details = text(EnumChatFormatting.AQUA, "scc.help.details");
            details.getChatStyle()
                .setChatClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/scc help " + topic[0]))
                .setChatHoverEvent(
                    new HoverEvent(
                        HoverEvent.Action.SHOW_TEXT,
                        new ChatComponentTranslation("scc.help.cmd." + topic[0] + ".more")));
            line.appendSibling(details);
            lines.add(line);
        }
        lines.add(text(EnumChatFormatting.DARK_GRAY, operator ? "scc.help.footer.op" : "scc.help.footer"));
    }

    private static void setting(List<IChatComponent> lines, String name) {
        IChatComponent line = suggest(
            colour(new ChatComponentText(name), EnumChatFormatting.YELLOW),
            "/scc " + name + " ");
        IChatComponent whole = new ChatComponentText("");
        whole.appendSibling(line);
        whole.appendSibling(new ChatComponentText(" "));
        String range = ControllerCommandLogic.range(name);
        whole.appendSibling(
            text(
                EnumChatFormatting.GRAY,
                "scc.help.settings.values",
                ControllerCommandLogic.value(ControllerConfig.get(), name),
                ControllerCommandLogic.value(new ControllerConfig(), name),
                range == null ? new ChatComponentTranslation("scc.help.settings.onoff") : range));
        lines.add(whole);
        IChatComponent meaning = colour(new ChatComponentText("   "), EnumChatFormatting.DARK_GRAY);
        meaning.appendSibling(text(EnumChatFormatting.DARK_GRAY, "scc.help.setting." + name));
        lines.add(meaning);
    }

    private static IChatComponent text(EnumChatFormatting colour, String key, Object... arguments) {
        return colour(new ChatComponentTranslation(key, arguments), colour);
    }

    private static IChatComponent colour(IChatComponent component, EnumChatFormatting colour) {
        component.getChatStyle()
            .setColor(colour);
        return component;
    }

    private static IChatComponent suggest(IChatComponent component, String command) {
        component.getChatStyle()
            .setChatClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, command))
            .setChatHoverEvent(
                new HoverEvent(HoverEvent.Action.SHOW_TEXT, new ChatComponentTranslation("scc.help.suggest.tip")));
        return component;
    }
}
