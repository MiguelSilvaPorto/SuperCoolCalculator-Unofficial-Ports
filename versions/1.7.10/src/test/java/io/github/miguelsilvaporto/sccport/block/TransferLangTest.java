package io.github.miguelsilvaporto.sccport.block;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class TransferLangTest {

    private static final List<String> REQUIRED_KEYS = Arrays.asList(
        "tile.transfer_calculator.name",
        "tile.transfer_calculator_red_dwarf.name",
        "tile.transfer_calculator_yellow_star.name",
        "tile.transfer_calculator_blue_giant.name",
        "tile.transfer_calculator_neutron_star.name",
        "tile.transfer_calculator_singularity.name",
        "tile.wall_transfer_calculator.name",
        "tile.wall_transfer_calculator_red_dwarf.name",
        "tile.wall_transfer_calculator_yellow_star.name",
        "tile.wall_transfer_calculator_blue_giant.name",
        "tile.wall_transfer_calculator_neutron_star.name",
        "tile.wall_transfer_calculator_singularity.name",
        "scc.tip.transfer_calculator",
        "scc.tip.wall_transfer_calculator",
        "scc.gui.transfer.title",
        "scc.gui.transfer.filter.fluid",
        "scc.gui.transfer.filter.item",
        "scc.gui.transfer.filter.switch",
        "scc.gui.transfer.mode.0",
        "scc.gui.transfer.mode.1",
        "scc.gui.transfer.mode.2",
        "scc.gui.transfer.mode.title",
        "scc.gui.transfer.mode.tip",
        "scc.gui.transfer.redstone.0",
        "scc.gui.transfer.redstone.1",
        "scc.gui.transfer.redstone.2",
        "scc.gui.transfer.redstone.tip",
        "scc.gui.transfer.whitelist",
        "scc.gui.transfer.blacklist",
        "scc.gui.transfer.filtermode.tip",
        "scc.gui.transfer.list.import",
        "scc.gui.transfer.list.export",
        "scc.gui.transfer.list.unused",
        "scc.gui.transfer.rate",
        "scc.gui.transfer.sides",
        "scc.gui.transfer.sides.tip",
        "scc.gui.transfer.sides.legend",
        "scc.gui.transfer.sides.tab.tip",
        "scc.gui.transfer.sides.reset.tip",
        "scc.gui.transfer.side.auto.own",
        "scc.gui.transfer.side.in",
        "scc.gui.transfer.side.out",
        "scc.gui.transfer.side.both",
        "scc.gui.transfer.side.own",
        "scc.gui.transfer.side.tip",
        "scc.gui.transfer.keep",
        "scc.gui.transfer.keep.full",
        "scc.gui.transfer.keep.tip",
        "scc.gui.transfer.leave",
        "scc.gui.transfer.leave.none",
        "scc.gui.transfer.leave.tip",
        "scc.gui.transfer.filter.empty",
        "scc.gui.transfer.filter.exact",
        "scc.gui.transfer.filter.exact.tip",
        "scc.gui.transfer.filter.tagtip",
        "scc.gui.transfer.autocraft.title",
        "scc.gui.transfer.autocraft.tip",
        "scc.gui.transfer.autocraft.on",
        "scc.gui.transfer.autocraft.off",
        "scc.gui.transfer.energy",
        "scc.gui.transfer.energy.title",
        "scc.gui.transfer.energy.tip",
        "scc.gui.transfer.quiet.title",
        "scc.gui.transfer.quiet.on",
        "scc.gui.transfer.quiet.off",
        "scc.gui.transfer.quiet.on.state",
        "scc.gui.transfer.quiet.off.state",
        "scc.gui.transfer.state.working",
        "scc.gui.transfer.state.idle",
        "scc.gui.transfer.state.notarget",
        "scc.gui.transfer.state.nostorage",
        "scc.gui.transfer.state.redstone",
        "scc.gui.transfer.state.storagefull",
        "scc.gui.transfer.state.targetfull",
        "scc.gui.transfer.state.offline",
        "scc.gui.transfer.state.protected",
        "scc.gui.sides.tab.0",
        "scc.gui.sides.tab.1",
        "scc.gui.sides.tab.2",
        "scc.gui.sides.tab.nomek",
        "scc.gui.sides.tab.tip",
        "scc.gui.sides.all",
        "scc.gui.sides.none",
        "scc.gui.sides.off",
        "scc.gui.sides.res.reset",
        "scc.gui.sides.res.auto",
        "scc.gui.sides.res.manual",
        "scc.gui.sides.res.all.tip",
        "scc.gui.sides.res.none.tip",
        "scc.gui.sides.res.reset.tip",
        "scc.side.down",
        "scc.side.up",
        "scc.side.north",
        "scc.side.south",
        "scc.side.west",
        "scc.side.east",
        "scc.gui.connector.filter.clear",
        "scc.gui.connector.filter.deny",
        "scc.gui.connector.filter.deny.tip",
        "scc.gui.filter.title",
        "scc.gui.redstone.title",
        "scc.gui.redstone.state.0",
        "scc.gui.redstone.state.1",
        "scc.gui.redstone.state.2",
        "scc.gui.state.on",
        "scc.gui.state.off");

    @Test
    void englishAndPortugueseHaveEveryTransferTextAndTheSameKeys() throws Exception {
        Map<String, String> english = load("/assets/scc_transfer/lang/en_US.lang");
        Map<String, String> portuguese = load("/assets/scc_transfer/lang/pt_BR.lang");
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
        assertEquals(english.keySet(), portuguese.keySet());
        for (String key : english.keySet()) {
            assertEquals(
                countPlaceholders(english.get(key)),
                countPlaceholders(portuguese.get(key)),
                "placeholder count differs for " + key);
        }
        assertNotNull(english.get("tile.transfer_calculator_red_dwarf.name"));
        assertTrue(
            english.get("scc.gui.transfer.mode.2")
                .toLowerCase()
                .contains("both"));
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
        InputStream stream = TransferLangTest.class.getResourceAsStream(resource);
        assertNotNull(stream, "missing resource " + resource);
        try {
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
        } finally {
            stream.close();
        }
        return values;
    }

    private static byte[] readAll(InputStream stream) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int read;
        while ((read = stream.read(buffer)) >= 0) {
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
    }
}
