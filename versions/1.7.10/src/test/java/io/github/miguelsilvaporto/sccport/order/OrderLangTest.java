package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class OrderLangTest {

    private static final List<String> REQUIRED_KEYS = Arrays.asList(
        OrderKeys.STATE_NOT_STARTED,
        OrderKeys.STATE_PREPARING,
        OrderKeys.STATE_FAILED,
        OrderKeys.REASON_MISSING,
        OrderKeys.REASON_NO_RECIPE,
        OrderKeys.REASON_TOO_COMPLEX,
        OrderKeys.REASON_FAILED,
        OrderKeys.REASON_BUSY,
        OrderKeys.REASON_EXECUTION,
        OrderKeys.MSG_ORDERED,
        OrderKeys.MSG_FAILED,
        OrderKeys.SUBTITLE_ORDER_PLACED);

    @Test
    void englishAndPortugueseOrderTextsMatch() throws Exception {
        Map<String, String> english = load("assets/scc_order/lang/en_US.lang");
        Map<String, String> portuguese = load("assets/scc_order/lang/pt_BR.lang");
        for (String key : REQUIRED_KEYS) {
            assertNotNull(english.get(key), "missing en_US key " + key);
            assertNotNull(portuguese.get(key), "missing pt_BR key " + key);
            assertTrue(
                !english.get(key)
                    .trim()
                    .isEmpty(),
                "empty en_US key " + key);
            assertTrue(
                !portuguese.get(key)
                    .trim()
                    .isEmpty(),
                "empty pt_BR key " + key);
        }
        assertEquals(english.keySet(), portuguese.keySet());
        assertEquals(english.size(), portuguese.size());
        for (String key : english.keySet()) {
            assertEquals(
                countPlaceholders(english.get(key)),
                countPlaceholders(portuguese.get(key)),
                "placeholder count differs for " + key);
        }
    }

    @Test
    void orderPlacedSoundAssetIsPresent() throws Exception {
        ClassLoader loader = OrderLangTest.class.getClassLoader();
        assertNotNull(loader.getResourceAsStream("assets/scc_unofficial/sounds/order_placed.ogg"));
        String sounds = read("assets/scc_unofficial/sounds.json");
        assertTrue(sounds.contains("\"order_placed\""));
        assertTrue(sounds.contains("scc_unofficial:order_placed"));
        assertTrue(sounds.contains(OrderKeys.SUBTITLE_ORDER_PLACED));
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
        String text = read(resource);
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
        return values;
    }

    private static String read(String resource) throws Exception {
        ClassLoader loader = OrderLangTest.class.getClassLoader();
        InputStream stream = loader.getResourceAsStream(resource);
        if (stream == null) {
            throw new IllegalStateException("missing resource " + resource);
        }
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = stream.read(buffer)) >= 0) {
                output.write(buffer, 0, read);
            }
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            stream.close();
        }
    }
}
