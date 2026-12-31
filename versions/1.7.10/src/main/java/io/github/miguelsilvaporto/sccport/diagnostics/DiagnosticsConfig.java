/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Settings of the diagnostics log (only the operator chat line is on by default).
 */
package io.github.miguelsilvaporto.sccport.diagnostics;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import net.minecraftforge.common.config.Configuration;

/** Reads the diagnostics settings; {@code faultMessage} is on by default. */
public final class DiagnosticsConfig {

    public static final String CATEGORY = "diagnostics";
    public static final String FAULT_MESSAGE_KEY = "faultMessage";
    public static final boolean DEFAULT_FAULT_MESSAGE = true;

    private static volatile boolean faultMessage = DEFAULT_FAULT_MESSAGE;
    private static volatile String lastLoadError = "";

    private DiagnosticsConfig() {}

    public static void load(File file) {
        faultMessage = DEFAULT_FAULT_MESSAGE;
        lastLoadError = "";
        if (file == null) {
            return;
        }
        try {
            Configuration config = new Configuration(file);
            config.load();
            faultMessage = config.getBoolean(
                FAULT_MESSAGE_KEY,
                CATEGORY,
                DEFAULT_FAULT_MESSAGE,
                "When a fault was written, operators get one short chat line at most every 10 minutes: "
                    + "something in SCC failed, /scc report shows it.");
            if (config.hasChanged()) {
                config.save();
            }
        } catch (Throwable error) {
            lastLoadError = error.toString();
            faultMessage = readPlain(file, DEFAULT_FAULT_MESSAGE);
        }
    }

    /** Outside the game, or when Forge's config cannot read the file, a plain key is still understood. */
    private static boolean readPlain(File file, boolean fallback) {
        if (file == null || !file.isFile()) {
            return fallback;
        }
        try (BufferedReader reader = new BufferedReader(
            new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String text = line.trim();
                if (text.startsWith("#") || text.startsWith("[")) {
                    continue;
                }
                int split = text.indexOf('=');
                if (split <= 0) {
                    continue;
                }
                String name = text.substring(0, split)
                    .trim();
                if (name.length() > 2 && name.charAt(1) == ':') {
                    name = name.substring(2);
                }
                if (!FAULT_MESSAGE_KEY.equalsIgnoreCase(name)) {
                    continue;
                }
                String value = text.substring(split + 1)
                    .trim();
                if ("false".equalsIgnoreCase(value) || "0".equals(value) || "off".equalsIgnoreCase(value)) {
                    return false;
                }
                if ("true".equalsIgnoreCase(value) || "1".equals(value) || "on".equalsIgnoreCase(value)) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
            return fallback;
        }
        return fallback;
    }

    public static boolean faultMessage() {
        return faultMessage;
    }

    public static void setFaultMessageForTests(boolean value) {
        faultMessage = value;
    }

    public static String lastLoadError() {
        return lastLoadError;
    }
}
