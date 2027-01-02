package io.github.miguelsilvaporto.sccport.terminal;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.util.HashMap;
import java.util.Map;

/** The texts of this mod in one of its languages, whatever the language of the game is. */
public final class SccLanguageTexts {

    static final String[] DOMAINS = { "scc_breaking", "scc_cosmos", "scc_cradle", "scc_crafters", "scc_deco",
        "scc_distributor", "scc_forge", "scc_gravity", "scc_guide", "scc_logic", "scc_orbit", "scc_order", "scc_parts",
        "scc_processing", "scc_sky", "scc_terminals", "scc_tools", "scc_transfer", "scc_unofficial", "scc_vault",
        "scc_window", "scc_wormhole" };

    private SccLanguageTexts() {}

    public static Map<String, String> load(String code) {
        Map<String, String> texts = new HashMap<String, String>();
        for (String domain : DOMAINS) {
            InputStream in = SccLanguageTexts.class
                .getResourceAsStream("/assets/" + domain + "/lang/" + code + ".lang");
            if (in == null) {
                continue;
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, Charset.forName("UTF-8")))) {
                for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                    int equals = line.indexOf('=');
                    if (equals > 0 && line.charAt(0) != '#') {
                        texts.put(line.substring(0, equals), line.substring(equals + 1));
                    }
                }
            } catch (IOException e) {
                throw new IllegalStateException("Could not read the texts of " + domain, e);
            }
        }
        return texts;
    }
}
