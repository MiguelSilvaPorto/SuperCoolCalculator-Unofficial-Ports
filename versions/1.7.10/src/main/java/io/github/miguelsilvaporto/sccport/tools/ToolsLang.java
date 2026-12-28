/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Language loader for the scc_tools package, same pattern as BreakingLang.
 */
package io.github.miguelsilvaporto.sccport.tools;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;

import cpw.mods.fml.common.registry.LanguageRegistry;

/** Loads assets/scc_tools/lang/{en_US,pt_BR}.lang. */
public final class ToolsLang {

    private ToolsLang() {}

    public static void register() {
        load("en_US");
        load("pt_BR");
    }

    private static void load(String lang) {
        InputStream stream = ToolsLang.class
            .getResourceAsStream("/assets/" + ToolsMod.MODID + "/lang/" + lang + ".lang");
        if (stream == null) {
            return;
        }
        BufferedReader reader = null;
        try {
            reader = new BufferedReader(new InputStreamReader(stream, "UTF-8"));
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isEmpty() || line.charAt(0) == '#') {
                    continue;
                }
                int split = line.indexOf('=');
                if (split <= 0) {
                    continue;
                }
                String key = line.substring(0, split)
                    .trim();
                String value = line.substring(split + 1);
                LanguageRegistry.instance()
                    .addStringLocalization(key, lang, value);
            }
        } catch (IOException ignored) {
            // Missing optional translations fall back to the key.
        } finally {
            if (reader != null) {
                try {
                    reader.close();
                } catch (IOException ignored) {
                    // Closing a classpath stream.
                }
            }
        }
    }
}
