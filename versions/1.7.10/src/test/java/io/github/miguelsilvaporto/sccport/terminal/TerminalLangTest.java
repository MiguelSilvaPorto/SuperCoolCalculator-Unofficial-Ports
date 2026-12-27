package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class TerminalLangTest {

    private static final List<String> REQUIRED_KEYS = Arrays.asList(
        "scc.settings.on",
        "scc.settings.off",
        "scc.gui.terminal.bar.sort",
        "scc.sort.tip",
        "scc.sort.amount",
        "scc.sort.name",
        "scc.sort.mod",
        "scc.sort.id",
        "scc.sort.recent",
        "scc.gui.terminal.bar.category",
        "scc.gui.terminal.category.tip",
        "scc.gui.terminal.category.all",
        "scc.gui.terminal.category.ores",
        "scc.gui.terminal.category.materials",
        "scc.gui.terminal.category.blocks",
        "scc.gui.terminal.category.gear",
        "scc.gui.terminal.category.food",
        "scc.gui.terminal.category.plants",
        "scc.gui.terminal.category.magic",
        "scc.gui.terminal.category.fluids",
        "scc.gui.terminal.bar.jeisync",
        "scc.jeisync.tip",
        "scc.gui.terminal.bar.remember",
        "scc.gui.terminal.remember.tip",
        "scc.gui.terminal.bar.more",
        "scc.gui.terminal.bar.more.tip",
        "scc.gui.terminal.bar.pinhint",
        "scc.gui.terminal.bar.unpinhint",
        "scc.gui.terminal.filter.title",
        "scc.gui.terminal.filter.tip",
        "scc.gui.terminal.filter.none",
        "scc.gui.terminal.filter.mod",
        "scc.gui.terminal.filter.mod.all",
        "scc.gui.terminal.filter.mod.one",
        "scc.gui.terminal.filter.reset",
        "scc.gui.terminal.filter.reset.tip",
        "scc.gui.terminal.empty.filter",
        "scc.gui.terminal.empty.category",
        "scc.settings.windowFade",
        "scc.gui.terminal.fade.tip",
        "scc.settings.sounds",
        "scc.gui.terminal.sound.tip",
        "scc.gui.terminal.resize.tip",
        "gui.scc_unofficial.terminal.search.tip8",
        "scc.gui.pin.stock",
        "scc.gui.pin.take",
        "scc.gui.pin.tip",
        "scc.gui.pin.tip.off",
        "scc.gui.pin.unpin",
        "scc.gui.window.pin",
        "scc.gui.window.unpin",
        "subtitles.scc.item_stored",
        "subtitles.scc.item_taken");

    @Test
    void englishAndPortugueseHaveEveryRailAndFilterText() throws Exception {
        Map<String, String> english = load("assets/scc_unofficial/lang/en_US.lang");
        Map<String, String> portuguese = load("assets/scc_unofficial/lang/pt_BR.lang");
        List<String> missingEnglish = new ArrayList<String>();
        List<String> missingPortuguese = new ArrayList<String>();
        for (String key : REQUIRED_KEYS) {
            String value = english.get(key);
            if (value == null || value.trim()
                .isEmpty()) {
                missingEnglish.add(key);
            }
            String translated = portuguese.get(key);
            if (translated == null || translated.trim()
                .isEmpty()) {
                missingPortuguese.add(key);
            }
        }
        assertTrue(missingEnglish.isEmpty(), "missing en_US keys: " + missingEnglish);
        assertTrue(missingPortuguese.isEmpty(), "missing pt_BR keys: " + missingPortuguese);
        assertEquals(english.size(), portuguese.size(), "both language files list the same keys");
        assertEquals(english.keySet(), portuguese.keySet());
        for (String key : english.keySet()) {
            assertEquals(
                countPlaceholders(english.get(key)),
                countPlaceholders(portuguese.get(key)),
                "placeholder count differs for " + key);
        }
    }

    private static int countPlaceholders(String text) {
        int count = 0;
        for (int i = 0; i + 1 < text.length(); i++) {
            if (text.charAt(i) == '%' && text.charAt(i + 1) == 's') {
                count++;
            }
        }
        return count;
    }

    private static Map<String, String> load(String resource) throws Exception {
        Map<String, String> values = new HashMap<String, String>();
        ClassLoader loader = TerminalLangTest.class.getClassLoader();
        try (InputStream stream = loader.getResourceAsStream(resource)) {
            if (stream == null) {
                throw new IllegalStateException("missing resource " + resource);
            }
            byte[] bytes = readAll(stream);
            String text = new String(bytes, StandardCharsets.UTF_8);
            for (String line : text.replace("\r\n", "\n")
                .split("\n")) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }
                int equals = trimmed.indexOf('=');
                if (equals > 0) {
                    values.put(trimmed.substring(0, equals), trimmed.substring(equals + 1));
                }
            }
        }
        return values;
    }

    private static byte[] readAll(InputStream stream) throws Exception {
        java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int read;
        while ((read = stream.read(buffer)) >= 0) {
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
    }
}
