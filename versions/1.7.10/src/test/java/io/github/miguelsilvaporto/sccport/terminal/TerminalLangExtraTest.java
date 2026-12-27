package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class TerminalLangExtraTest {

    private static final List<String> REQUIRED_KEYS = Arrays.asList(
        "tile.crafting_terminal.name",
        "tile.wall_terminal.name",
        "tile.wall_crafting_terminal.name",
        "tile.network_antenna.name",
        "tile.wireless_transmitter.name",
        "tile.wireless_receiver.name",
        "tile.storage_monitor.name",
        "tile.crafting_monitor.name",
        "item.wireless_terminal.name",
        "item.wireless_crafting_terminal.name",
        "scc.gui.crafting_terminal.title",
        "scc.gui.crafting_terminal.clear",
        "scc.gui.crafting_terminal.clear.tip",
        "scc.tip.crafting_terminal",
        "scc.tip.wall_terminal",
        "scc.tip.wall_crafting_terminal",
        "scc.tip.wireless_terminal",
        "scc.tip.wireless_crafting_terminal",
        "scc.tip.network_antenna",
        "scc.tip.wireless.linked",
        "scc.tip.wireless.unlinked",
        "scc.tip.wireless.dimension",
        "scc.msg.wireless.linked",
        "scc.msg.wireless.unlinked",
        "scc.msg.wireless.noantenna",
        "scc.msg.wireless.outofrange",
        "scc.msg.antenna.full",
        "scc.msg.antenna.info",
        "scc.msg.antenna.anywhere",
        "scc.msg.antenna.dimension",
        "scc.msg.transmitter.info",
        "scc.msg.transmitter.bound",
        "scc.msg.receiver.relinked",
        "scc.msg.receiver.info",
        "scc.msg.receiver.unlinked",
        "scc.msg.receiver.cleared",
        "scc.msg.receiver.state.linked",
        "scc.msg.receiver.state.asleep",
        "scc.msg.receiver.state.gone",
        "scc.msg.receiver.state.out_of_range",
        "scc.msg.dimension",
        "scc.tip.storage_monitor",
        "scc.tip.crafting_monitor",
        "scc.msg.monitor.no_watch",
        "scc.msg.monitor.cleared",
        "scc.msg.monitor.empty",
        "scc.msg.monitor.taken",
        "scc.msg.monitor.stored",
        "scc.msg.monitor.stored_part",
        "scc.msg.monitor.full",
        "scc.msg.monitor.no_network",
        "scc.msg.monitor.report");

    @Test
    void englishAndPortugueseHaveEveryTerminalAdditionKeyAndMatchingPlaceholders() throws Exception {
        Map<String, String> english = load("assets/scc_terminals/lang/en_US.lang");
        Map<String, String> portuguese = load("assets/scc_terminals/lang/pt_BR.lang");
        List<String> missingEnglish = new ArrayList<String>();
        List<String> missingPortuguese = new ArrayList<String>();
        for (String key : REQUIRED_KEYS) {
            if (english.get(key) == null || english.get(key)
                .trim()
                .isEmpty()) {
                missingEnglish.add(key);
            }
            if (portuguese.get(key) == null || portuguese.get(key)
                .trim()
                .isEmpty()) {
                missingPortuguese.add(key);
            }
        }
        assertTrue(missingEnglish.isEmpty(), "missing en_US keys: " + missingEnglish);
        assertTrue(missingPortuguese.isEmpty(), "missing pt_BR keys: " + missingPortuguese);
        assertEquals(english.keySet(), portuguese.keySet(), "both language files list the same keys");
        for (String key : english.keySet()) {
            assertEquals(
                countPlaceholders(english.get(key)),
                countPlaceholders(portuguese.get(key)),
                "placeholder count differs for " + key);
        }
        assertNotNull(english.get("tile.crafting_terminal.name"));
        assertNotNull(portuguese.get("tile.crafting_terminal.name"));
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
        ClassLoader loader = TerminalLangExtraTest.class.getClassLoader();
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
