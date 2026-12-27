/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Carries a language key and its arguments through server state, NBT and packets without
 * fixing the player's language on the server; the client translates it when it is drawn or
 * shown in chat.
 */
package io.github.miguelsilvaporto.sccport.lang;

import java.util.Locale;

import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.StatCollector;

/** Small encoding helper for localizable messages stored in plain strings. */
public final class Localized {

    private static final char SEP = '\u001f';

    private Localized() {}

    /** Returns a plain key when there are no arguments, otherwise key and arguments separated by US. */
    public static String key(String key, Object... args) {
        if (key == null) {
            return "";
        }
        if (args == null || args.length == 0) {
            return key;
        }
        StringBuilder builder = new StringBuilder(key);
        for (Object arg : args) {
            builder.append(SEP)
                .append(arg == null ? "" : String.valueOf(arg));
        }
        return builder.toString();
    }

    /** True when the text starts with one of the mod's language keys (legacy English is left alone). */
    public static boolean isKey(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        String key = keyOf(text);
        return key.startsWith("scc.") || key.startsWith("scc_");
    }

    public static String keyOf(String text) {
        if (text == null) {
            return "";
        }
        int sep = text.indexOf(SEP);
        return sep >= 0 ? text.substring(0, sep) : text;
    }

    public static String[] argsOf(String text) {
        if (text == null) {
            return new String[0];
        }
        int sep = text.indexOf(SEP);
        if (sep < 0) {
            return new String[0];
        }
        return text.substring(sep + 1)
            .split(String.valueOf(SEP), -1);
    }

    /** Resolves the key and arguments for the current client language; legacy text is returned as is. */
    public static String translate(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        if (!isKey(text)) {
            return text;
        }
        String key = keyOf(text);
        String pattern;
        try {
            pattern = StatCollector.translateToLocal(key);
        } catch (RuntimeException e) {
            pattern = null;
        } catch (LinkageError e) {
            pattern = null;
        }
        if (pattern == null || pattern.isEmpty() || pattern.equals(key)) {
            return text;
        }
        String[] args = argsOf(text);
        if (args.length == 0) {
            return pattern;
        }
        Object[] converted = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            converted[i] = isKey(args[i]) ? translate(args[i]) : args[i];
        }
        try {
            return String.format(Locale.ROOT, pattern, converted);
        } catch (RuntimeException e) {
            return text;
        }
    }

    /** Builds a chat component that the receiving client translates, including nested keyed arguments. */
    public static IChatComponent chat(String text) {
        if (text == null || text.isEmpty()) {
            return new ChatComponentText("");
        }
        if (!isKey(text)) {
            return new ChatComponentText(text);
        }
        String key = keyOf(text);
        String[] args = argsOf(text);
        if (args.length == 0) {
            return new ChatComponentTranslation(key);
        }
        Object[] converted = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            converted[i] = isKey(args[i]) ? chat(args[i]) : args[i];
        }
        return new ChatComponentTranslation(key, converted);
    }
}
