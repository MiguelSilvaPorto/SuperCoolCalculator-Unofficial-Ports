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
        OrderKeys.REASON_QUEUE_FULL,
        OrderKeys.REASON_EXECUTION,
        OrderKeys.REASON_FLUID_STORAGE,
        OrderKeys.MSG_ORDERED,
        OrderKeys.MSG_FAILED,
        OrderKeys.SUBTITLE_ORDER_PLACED,
        "scc.gui.order.title",
        "scc.gui.order.amount",
        "scc.gui.order.confirm",
        "scc.gui.order.cancel",
        "scc.gui.order.max",
        "scc.gui.order.max.tip",
        "scc.gui.order.set.tip",
        "scc.gui.order.add.tip",
        "scc.gui.order.sub.tip",
        "scc.gui.order.confirm.wait",
        "scc.gui.order.preview.wait",
        "scc.gui.order.preview.working",
        "scc.gui.order.preview.line",
        "scc.gui.order.preview.step.one",
        "scc.gui.order.preview.step.many",
        "scc.gui.order.preview.craft.one",
        "scc.gui.order.preview.craft.many",
        "scc.gui.order.preview.tools",
        "scc.gui.order.preview.fluids",
        "scc.gui.order.preview.none",
        "scc.gui.order.cost.stored",
        "scc.gui.order.cost.crafted",
        "scc.gui.order.cost.missing",
        "scc.gui.order.missing.names",
        "scc.gui.order.missing.more",
        "scc.gui.amount.math.tip",
        "scc.gui.amount.math.invalid",
        "scc.gui.amount.math.result",
        "scc.gui.amount.math.capped",
        "scc.gui.amount.wheel.tip",
        "scc.gui.terminal.bar.craftable",
        "scc.gui.terminal.craftable.tip",
        "scc.gui.terminal.bar.available",
        "scc.gui.terminal.available.tip",
        "scc.gui.terminal.craftable",
        "scc.gui.terminal.order.middle",
        "scc.gui.terminal.order.tip",
        "scc.gui.terminal.recent.tip",
        "scc.gui.terminal.recent.remove",
        "scc.gui.recent.amount",
        "scc.gui.recent.shift",
        OrderKeys.CHOICE_DROPPED,
        "scc.gui.order.tree.tip",
        "scc.gui.order.missing.pinned",
        "scc.gui.tree.title",
        "scc.gui.tree.close",
        "scc.gui.tree.fixed",
        "scc.gui.tree.option.fixed",
        "scc.gui.tree.option.tip",
        "scc.gui.tree.kind.missing",
        "scc.gui.tree.kind.storage",
        "scc.gui.tree.legend.craft",
        "scc.gui.tree.legend.missing",
        "scc.gui.tree.legend.storage",
        "scc.gui.tree.need",
        "scc.gui.tree.runs",
        "scc.gui.tree.part.tip",
        "scc.gui.tree.split.tip",
        "scc.gui.tree.repeat",
        "scc.gui.tree.tool",
        "scc.gui.tree.tool.tip",
        "scc.gui.tree.wish",
        "scc.gui.tree.pick.title",
        "scc.gui.tree.pick.auto",
        "scc.gui.tree.pick.auto.tip",
        "scc.gui.tree.pick.card.chosen",
        "scc.gui.tree.pick.card.tip",
        "scc.gui.tree.pick.fixed",
        "scc.gui.tree.pick.planned",
        "scc.gui.tree.pick.need",
        "scc.gui.tree.pick.have",
        "scc.gui.tree.pick.craft",
        "scc.gui.tree.pick.missing",
        "scc.gui.tree.pick.any",
        "scc.gui.tree.pick.makes",
        "scc.gui.tree.pick.hint",
        "scc.gui.tree.pick.tip",
        "scc.gui.tree.pick.tip.one",
        "scc.gui.tree.swap.tip",
        "scc.gui.tree.swap.tip2",
        "scc.gui.tree.variant.tip",
        "scc.gui.tree.variant.tip2",
        "scc.gui.choice.any",
        "scc.gui.choice.any.tip",
        "scc.gui.choice.pick.tip");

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
        assertEquals("Only with ingredients", english.get("scc.gui.terminal.bar.available"));
        assertEquals(
            "Only show craftable items whose ingredients are actually available",
            english.get("scc.gui.terminal.available.tip"));
        assertEquals("Só com ingredientes", portuguese.get("scc.gui.terminal.bar.available"));
        assertEquals(
            "Mostra só itens fabricáveis cujos ingredientes estão realmente disponíveis",
            portuguese.get("scc.gui.terminal.available.tip"));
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
