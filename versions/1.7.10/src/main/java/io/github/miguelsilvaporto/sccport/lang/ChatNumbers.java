/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Chat numbers travel as raw numbers; the receiving client writes them in the game language,
 * like the windows do through WindowNumbers.
 */
package io.github.miguelsilvaporto.sccport.lang;

import java.util.List;

import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;

import io.github.miguelsilvaporto.sccport.window.WindowNumbers;

/** Number arguments that the client formats with its own language. */
public final class ChatNumbers {

    /** Hidden translation key the client chat event replaces with the localized grouped number. */
    public static final String KEY = "scc.chat.number";
    /** Hidden translation key for one decimal place (tenths). */
    public static final String ONE_DECIMAL_KEY = "scc.chat.one_decimal";

    private ChatNumbers() {}

    /** Wraps a number so the server sends its digits and the client formats them. */
    public static IChatComponent number(long value) {
        return new ChatComponentTranslation(KEY, Long.toString(value));
    }

    /** Wraps a number shown with one decimal place; the argument is tenths. */
    public static IChatComponent oneDecimal(long tenths) {
        return new ChatComponentTranslation(ONE_DECIMAL_KEY, Long.toString(tenths));
    }

    /** Replaces every numeric argument with a client-formatted number component. */
    public static Object[] args(Object... args) {
        if (args == null || args.length == 0) {
            return new Object[0];
        }
        Object[] converted = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            Object arg = args[i];
            converted[i] = arg instanceof Number ? number(((Number) arg).longValue()) : arg;
        }
        return converted;
    }

    public static String grouped(long value, String languageCode) {
        return WindowNumbers.grouped(value, languageCode);
    }

    /**
     * Rewrites a received chat component for the given language code: number markers become
     * localized text, styles and click/hover events stay unchanged.
     */
    public static IChatComponent localize(IChatComponent component, String languageCode) {
        if (component == null) {
            return null;
        }
        IChatComponent result;
        if (component instanceof ChatComponentTranslation) {
            ChatComponentTranslation translation = (ChatComponentTranslation) component;
            Object[] args = translation.getFormatArgs();
            if (KEY.equals(translation.getKey()) && args != null && args.length == 1 && numberOf(args[0]) != null) {
                result = new ChatComponentText(grouped(numberOf(args[0]).longValue(), languageCode));
            } else if (ONE_DECIMAL_KEY.equals(translation.getKey()) && args != null
                && args.length == 1
                && numberOf(args[0]) != null) {
                    result = new ChatComponentText(
                        String.format(
                            WindowNumbers.localeFor(languageCode),
                            "%.1f",
                            numberOf(args[0]).longValue() / 10.0D));
                } else {
                    Object[] converted = args == null ? new Object[0] : new Object[args.length];
                    for (int i = 0; args != null && i < args.length; i++) {
                        Object arg = args[i];
                        converted[i] = arg instanceof IChatComponent ? localize((IChatComponent) arg, languageCode)
                            : arg;
                    }
                    result = new ChatComponentTranslation(translation.getKey(), converted);
                }
        } else if (component instanceof ChatComponentText) {
            result = new ChatComponentText(((ChatComponentText) component).getChatComponentText_TextValue());
        } else {
            result = component;
        }
        if (result != component) {
            if (component.getChatStyle() != null) {
                result.setChatStyle(
                    component.getChatStyle()
                        .createShallowCopy());
            }
            List<IChatComponent> siblings = component.getSiblings();
            for (int i = 0; siblings != null && i < siblings.size(); i++) {
                result.appendSibling(localize(siblings.get(i), languageCode));
            }
        } else if (component.getSiblings() != null) {
            List<IChatComponent> siblings = component.getSiblings();
            for (int i = 0; i < siblings.size(); i++) {
                siblings.set(i, localize(siblings.get(i), languageCode));
            }
        }
        return result;
    }

    private static Long numberOf(Object arg) {
        if (arg instanceof Number) {
            return Long.valueOf(((Number) arg).longValue());
        }
        if (arg instanceof IChatComponent) {
            arg = ((IChatComponent) arg).getUnformattedText();
        }
        if (arg == null) {
            return null;
        }
        String text = String.valueOf(arg)
            .trim();
        if (text.isEmpty()) {
            return null;
        }
        try {
            return Long.valueOf(Long.parseLong(text));
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
