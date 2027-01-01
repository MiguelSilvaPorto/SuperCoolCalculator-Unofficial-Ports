package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.window.TextFit;

/** Fixed-width button labels of the new windows must fit in both languages without being cut. */
class TerminalTextFitTest {

    private static final TextFit.Width WIDTH = new TextFit.Width() {

        @Override
        public int of(String text) {
            return text == null ? 0 : text.length() * 5;
        }
    };

    private static final String[][] CASES = {
        // key, button text width, placeholder replacement ("" when none)
        { "scc.gui.hole.one", "26", "" }, { "scc.gui.hole.stack", "42", "" }, { "scc.gui.hole.all", "36", "" },
        { "scc.gui.hole.cancel", "52", "" }, { "scc.gui.hole.confirm", "136", "1.000.000" },
        { "scc.gui.hole.confirm.again", "136", "" }, { "scc.netcheck.refresh", "46", "" },
        { "scc.gui.report.copy", "46", "" }, { "scc.gui.report.close", "36", "" }, { "gui.done", "56", "" },
        { "gui.cancel", "76", "" }, { "scc.hidden.showAll", "76", "" }, { "scc.gui.hole.cancel", "76", "" } };

    private static final String[][] TITLES = { { "scc.netcheck.title", "324" }, { "scc.gui.machines.title", "364" },
        { "scc.gui.recent.title", "224" }, { "scc.hidden.title", "304" }, { "scc.settings.title", "284" } };

    @Test
    void fixedButtonsAndTitlesFitInEnglishAndPortuguese() throws Exception {
        Map<String, String> en = load("assets/scc_terminals/lang/en_US.lang");
        Map<String, String> pt = load("assets/scc_terminals/lang/pt_BR.lang");
        loadInto(en, "assets/scc_unofficial/lang/en_US.lang");
        loadInto(pt, "assets/scc_unofficial/lang/pt_BR.lang");
        loadInto(en, "assets/scc_parts/lang/en_US.lang");
        loadInto(pt, "assets/scc_parts/lang/pt_BR.lang");
        java.util.List<java.util.Map.Entry<String, Map<String, String>>> languages = new java.util.ArrayList<java.util.Map.Entry<String, Map<String, String>>>();
        languages.add(new java.util.AbstractMap.SimpleEntry<String, Map<String, String>>("en_US", en));
        languages.add(new java.util.AbstractMap.SimpleEntry<String, Map<String, String>>("pt_BR", pt));
        for (java.util.Map.Entry<String, Map<String, String>> language : languages) {
            for (String[] entry : CASES) {
                String value = language.getValue()
                    .get(entry[0]);
                assertNotNull(value, "missing " + entry[0]);
                String text = entry[2].isEmpty() ? value : value.replace("%s", entry[2]);
                int width = Integer.parseInt(entry[1]);
                TextFit.Fit fit = TextFit.single(text, width, WIDTH, true);
                assertFalse(fit.cut, language.getKey() + " cuts " + entry[0] + " at " + width + "px: " + text);
            }
            for (String[] entry : TITLES) {
                String text = language.getValue()
                    .get(entry[0]);
                assertNotNull(text, "missing " + entry[0]);
                int width = Integer.parseInt(entry[1]);
                TextFit.Fit fit = TextFit.single(text, width, WIDTH, true);
                assertFalse(fit.cut, language.getKey() + " cuts title " + entry[0] + " at " + width + "px: " + text);
            }
        }
    }

    private static void loadInto(Map<String, String> target, String resource) throws Exception {
        target.putAll(load(resource));
    }

    private static Map<String, String> load(String resource) throws Exception {
        Map<String, String> values = new HashMap<String, String>();
        InputStream stream = TerminalTextFitTest.class.getClassLoader()
            .getResourceAsStream(resource);
        assertNotNull(stream, "missing resource " + resource);
        try {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = stream.read(buffer)) >= 0) {
                out.write(buffer, 0, read);
            }
            for (String line : new String(out.toByteArray(), StandardCharsets.UTF_8).replace("\r\n", "\n")
                .split("\n")) {
                if (line.trim()
                    .isEmpty() || line.startsWith("#")) {
                    continue;
                }
                int eq = line.indexOf('=');
                if (eq > 0) {
                    values.put(line.substring(0, eq), line.substring(eq + 1));
                }
            }
        } finally {
            stream.close();
        }
        return values;
    }
}
