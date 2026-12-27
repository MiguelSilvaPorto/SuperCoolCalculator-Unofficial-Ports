package io.github.miguelsilvaporto.sccport.forge;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;

import cpw.mods.fml.common.registry.LanguageRegistry;

/**
 * Loads the Star Forge translations shipped in {@code assets/scc_forge/lang/}. The package keeps
 * its texts in its own resource domain so shared language files stay untouched.
 */
public final class ForgeLang {

    private ForgeLang() {}

    public static void register() {
        load("en_US");
        load("pt_BR");
    }

    private static void load(String lang) {
        InputStream stream = ForgeLang.class.getResourceAsStream("/assets/scc_forge/lang/" + lang + ".lang");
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
            // Missing optional translations fall back to the translation keys.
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
