/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client-side job notice level (all/errors/off), chat filtering and toast admission,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX) client/AutocraftNotices.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.jobs.JobNoticeMessage;
import io.github.miguelsilvaporto.sccport.lang.Localized;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPreferences;
import io.github.miguelsilvaporto.sccport.window.client.ClientLanguage;

/** All/errors/off level of autocraft notices and the chat message it allows. */
@SideOnly(Side.CLIENT)
public final class JobNoticeSettings {

    public static final String ALL = "all";
    public static final String ERRORS = "errors";
    public static final String OFF = "off";
    public static final String[] LEVELS = new String[] { ALL, ERRORS, OFF };

    private JobNoticeSettings() {}

    public static String level() {
        try {
            return TerminalClientConfig.get()
                .getAutocraftNotices();
        } catch (Throwable ignored) {
            return ALL;
        }
    }

    public static void cycle() {
        TerminalPreferences preferences = TerminalClientConfig.get();
        int index = 0;
        while (index < LEVELS.length && !LEVELS[index].equals(preferences.getAutocraftNotices())) {
            index++;
        }
        preferences.setAutocraftNotices(LEVELS[(index + 1) % LEVELS.length]);
        TerminalClientConfig.save();
    }

    public static String label(String level) {
        return I18n.format("scc.settings.autocraftNotices." + (level == null ? ALL : level));
    }

    /** False when the notice level or an already wanted toast hides this chat line. */
    public static boolean allows(boolean failed, boolean toastWanted) {
        return allows(level(), failed, toastWanted);
    }

    public static boolean allows(String level, boolean failed, boolean toastWanted) {
        if (toastWanted) {
            return false;
        }
        if (failed) {
            return !OFF.equals(level);
        }
        return ALL.equals(level);
    }

    /** Strip setting: off hides it; errors shows it only when something is blocked. */
    public static boolean strip(boolean blocked) {
        return strip(level(), blocked);
    }

    public static boolean strip(String level, boolean blocked) {
        if (OFF.equals(level)) {
            return false;
        }
        return !ERRORS.equals(level) || blocked;
    }

    public static void show(JobNoticeMessage message) {
        if (message == null || !message.isValid()) {
            return;
        }
        boolean failed = message.getKind() == JobNoticeMessage.KIND_FAILED;
        if (!allows(failed, JobToast.wanted(failed))) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null) {
            return;
        }
        IChatComponent name = itemName(message.getItem() == null ? null : message.getItem().toStack(1));
        IChatComponent line;
        if (failed) {
            line = new ChatComponentTranslation(
                "scc.msg.job.failed",
                name,
                Localized.chat(message.getReason()));
        } else {
            line = new ChatComponentTranslation(
                "scc.msg.job.done",
                ClientLanguage.grouped(message.getCount()),
                name);
        }
        mc.thePlayer.addChatMessage(line);
    }

    private static IChatComponent itemName(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return new ChatComponentText("?");
        }
        try {
            return stack.func_151000_E();
        } catch (RuntimeException e) {
            return new ChatComponentText(stack.getDisplayName());
        }
    }
}
