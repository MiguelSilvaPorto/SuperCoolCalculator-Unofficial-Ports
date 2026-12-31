package io.github.miguelsilvaporto.sccport.processing;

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

/** English and Portuguese texts under assets/scc_processing/lang, as task 31 requires. */
class ProcessingLangTest {

    private static final List<String> REQUIRED = Arrays.asList(
        "tile.processing_calculator.name",
        "tile.processing_calculator_red_dwarf.name",
        "tile.processing_calculator_yellow_star.name",
        "tile.processing_calculator_blue_giant.name",
        "tile.processing_calculator_neutron_star.name",
        "tile.processing_calculator_singularity.name",
        "scc_processing.tip.processing_calculator",
        "scc_processing.gui.title",
        "scc_processing.gui.machine",
        "scc_processing.gui.nomachine",
        "scc_processing.gui.page",
        "scc_processing.gui.progress",
        "scc_processing.gui.progress_eta",
        "scc_processing.gui.eta",
        "scc_processing.gui.step_machines",
        "scc_processing.gui.step_machine",
        "scc_processing.gui.step_more",
        "scc_processing.gui.start",
        "scc_processing.gui.cancel",
        "scc_processing.gui.forget",
        "scc_processing.gui.prev",
        "scc_processing.gui.next",
        "scc_processing.gui.on",
        "scc_processing.gui.off",
        "scc_processing.gui.auto_pull",
        "scc_processing.gui.auto_pull.tip",
        "scc_processing.gui.auto_drain",
        "scc_processing.gui.auto_drain.tip",
        "scc_processing.gui.lock",
        "scc_processing.gui.lock.off",
        "scc_processing.gui.lock.result",
        "scc_processing.gui.lock.empty",
        "scc_processing.gui.lock.redstone",
        "scc_processing.gui.lock.tip",
        "scc_processing.gui.reverse",
        "scc_processing.gui.reverse.tip",
        "scc_processing.gui.batch",
        "scc_processing.gui.batch.tip",
        "scc_processing.gui.priority",
        "scc_processing.gui.priority.tip",
        "scc_processing.gui.tooltip_slot",
        "scc_processing.gui.tooltip_recipe",
        "scc_processing.gui.tooltip_machine",
        "scc_processing.gui.tooltip_fluids",
        "scc_processing.gui.tooltip_fluid_outputs",
        "scc_processing.gui.self_consuming",
        "scc_processing.state.idle",
        "scc_processing.state.preparing",
        "scc_processing.state.waiting_machine",
        "scc_processing.state.waiting_busy",
        "scc_processing.state.waiting_redstone",
        "scc_processing.state.waiting_foreign",
        "scc_processing.state.waiting_stalled",
        "scc_processing.state.waiting_power",
        "scc_processing.state.waiting_voltage",
        "scc_processing.state.waiting_output_full",
        "scc_processing.state.waiting_maintenance",
        "scc_processing.state.machine_full",
        "scc_processing.state.waiting_output",
        "scc_processing.state.pulling",
        "scc_processing.state.returning",
        "scc_processing.state.storage_full",
        "scc_processing.state.done",
        "scc_processing.state.cancelling",
        "scc_processing.state.cancelled",
        "scc_processing.state.failed_net_gain",
        "scc_processing.state.failed_no_seed",
        "scc_processing.state.failed_no_tool",
        "scc_processing.state.failed_missing",
        "scc_processing.state.failed_machine_gone",
        "scc_processing.state.failed",
        "scc_processing.state.failed_impossible",
        "tile.wall_processing_calculator.name",
        "tile.wall_processing_calculator_singularity.name",
        "scc_processing.tip.wall_processing_calculator",
        "item.routing_module.name",
        "item.supply_module.name",
        "scc_processing.tip.routing_module",
        "scc_processing.tip.supply_module",
        "scc_processing.gui.routing.title",
        "scc_processing.gui.routing.items",
        "scc_processing.gui.routing.fluids",
        "scc_processing.gui.routing.side",
        "scc_processing.gui.routing.mode.auto",
        "scc_processing.gui.routing.mode.in",
        "scc_processing.gui.routing.mode.out",
        "scc_processing.gui.routing.mode.both",
        "scc_processing.gui.routing.mode.fuel",
        "scc_processing.gui.routing.mode.off",
        "scc_processing.gui.routing.all_cycle",
        "scc_processing.gui.routing.all_off",
        "scc_processing.gui.routing.all_auto",
        "scc_processing.gui.routing.all_cycle.tip",
        "scc_processing.gui.routing.all_off.tip",
        "scc_processing.gui.routing.all_auto.tip",
        "scc_processing.gui.routing.side.tip",
        "scc_processing.gui.routing.hint",
        "scc_processing.face.down",
        "scc_processing.face.up",
        "scc_processing.face.north",
        "scc_processing.face.south",
        "scc_processing.face.west",
        "scc_processing.face.east",
        "scc_processing.gui.supply.title",
        "scc_processing.gui.supply.fuel",
        "scc_processing.gui.supply.fuel.tip",
        "scc_processing.gui.supply.nofuel",
        "scc_processing.gui.supply.keep",
        "scc_processing.gui.supply.keep_fluid",
        "scc_processing.gui.supply.amount.tip",
        "scc_processing.gui.supply.inside",
        "scc_processing.gui.supply.fe",
        "scc_processing.gui.supply.fe.tip",
        "scc_processing.gui.supply.fe.level",
        "scc_processing.gui.supply.fe.none",
        "scc_processing.gui.supply.hint");

    @Test
    void englishAndPortugueseHaveEveryProcessingTextAndTheSameKeys() throws Exception {
        Map<String, String> english = load("/assets/scc_processing/lang/en_US.lang");
        Map<String, String> portuguese = load("/assets/scc_processing/lang/pt_BR.lang");
        List<String> missingEnglish = new ArrayList<String>();
        List<String> missingPortuguese = new ArrayList<String>();
        for (String key : REQUIRED) {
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
        assertNotNull(english.get("tile.processing_calculator_red_dwarf.name"));
        assertTrue(
            english.get("scc_processing.tip.processing_calculator")
                .toLowerCase()
                .contains("machine"));
    }

    @Test
    void lockSettingHasNamePictureAndBlockingTooltipInBothLanguages() throws Exception {
        Map<String, String> english = load("/assets/scc_processing/lang/en_US.lang");
        Map<String, String> portuguese = load("/assets/scc_processing/lang/pt_BR.lang");
        assertEquals("Lock", english.get("scc_processing.gui.lock"));
        assertEquals("Trava", portuguese.get("scc_processing.gui.lock"));
        for (String key : Arrays.asList(
            "scc_processing.gui.lock.off",
            "scc_processing.gui.lock.result",
            "scc_processing.gui.lock.empty",
            "scc_processing.gui.lock.redstone")) {
            assertTrue(
                english.get(key) != null && !english.get(key)
                    .trim()
                    .isEmpty(),
                "missing " + key);
            assertTrue(
                portuguese.get(key) != null && !portuguese.get(key)
                    .trim()
                    .isEmpty(),
                "missing pt " + key);
        }
        assertTrue(
            english.get("scc_processing.gui.lock.tip")
                .toLowerCase()
                .contains("blocking mode"),
            english.get("scc_processing.gui.lock.tip"));
        assertTrue(
            portuguese.get("scc_processing.gui.lock.tip")
                .toLowerCase()
                .contains("modo de bloqueio"),
            portuguese.get("scc_processing.gui.lock.tip"));
        assertTrue(io.github.miguelsilvaporto.sccport.client.SccIcons.has("lock_open"));
        assertTrue(io.github.miguelsilvaporto.sccport.client.SccIcons.has("lock_result"));
        assertTrue(io.github.miguelsilvaporto.sccport.client.SccIcons.has("lock_empty"));
        assertTrue(io.github.miguelsilvaporto.sccport.client.SccIcons.has("lock_signal"));
        assertTrue(
            english.get("scc_processing.gui.batch.tip")
                .toLowerCase()
                .contains("at once"));
        assertTrue(
            portuguese.get("scc_processing.gui.batch.tip")
                .toLowerCase()
                .contains("de uma vez"));
    }

    @Test
    void jobWindowShowsEtaMachineCountNameAndPlaceInBothLanguages() throws Exception {
        Map<String, String> english = load("/assets/scc_processing/lang/en_US.lang");
        Map<String, String> portuguese = load("/assets/scc_processing/lang/pt_BR.lang");
        assertTrue(
            english.get("scc_processing.gui.eta")
                .contains("%s"));
        assertTrue(
            portuguese.get("scc_processing.gui.eta")
                .contains("%s"));
        assertTrue(
            english.get("scc_processing.gui.step_machines")
                .contains("machines"));
        assertTrue(
            portuguese.get("scc_processing.gui.step_machines")
                .contains("máquinas"));
        assertEquals(
            countPlaceholders(english.get("scc_processing.gui.step_machine")),
            countPlaceholders(portuguese.get("scc_processing.gui.step_machine")));
        Map<String, String> partsEnglish = load("/assets/scc_parts/lang/en_US.lang");
        Map<String, String> partsPortuguese = load("/assets/scc_parts/lang/pt_BR.lang");
        for (String key : Arrays.asList(
            "scc.gui.tool.jobs.count",
            "scc.gui.tool.job.order",
            "scc.gui.tool.job.eta",
            "scc.gui.tool.job.eta.unknown",
            "scc.gui.tool.job.step",
            "scc.gui.tool.job.step.default",
            "scc.gui.tool.job.machine",
            "scc.gui.tool.job.more",
            "scc.gui.tool.job.orders_more")) {
            assertNotNull(partsEnglish.get(key), "missing en " + key);
            assertNotNull(partsPortuguese.get(key), "missing pt " + key);
            assertEquals(
                countPlaceholders(partsEnglish.get(key)),
                countPlaceholders(partsPortuguese.get(key)),
                "placeholder count differs for " + key);
        }
        assertTrue(
            partsEnglish.get("scc.gui.tool.job.step")
                .contains("%s machines"));
        assertTrue(
            partsPortuguese.get("scc.gui.tool.job.step")
                .contains("%s máquinas"));
        assertTrue(
            partsEnglish.get("scc.gui.tool.job.machine")
                .contains(" at "));
        assertTrue(
            partsPortuguese.get("scc.gui.tool.job.machine")
                .contains(" em "));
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

    private static Map<String, String> load(String path) throws Exception {
        InputStream in = ProcessingLangTest.class.getResourceAsStream(path);
        assertNotNull(in, "missing resource " + path);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = in.read(buffer)) >= 0) {
                out.write(buffer, 0, read);
            }
            Map<String, String> map = new HashMap<String, String>();
            for (String raw : new String(out.toByteArray(), StandardCharsets.UTF_8).split("\\r?\\n")) {
                String line = raw.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                int eq = line.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                map.put(line.substring(0, eq), line.substring(eq + 1));
            }
            return map;
        } finally {
            in.close();
        }
    }
}
