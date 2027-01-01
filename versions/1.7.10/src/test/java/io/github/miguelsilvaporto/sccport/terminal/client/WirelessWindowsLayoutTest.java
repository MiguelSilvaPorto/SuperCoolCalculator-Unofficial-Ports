package io.github.miguelsilvaporto.sccport.terminal.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.sky.client.QuarrySurveyLayoutTest;
import io.github.miguelsilvaporto.sccport.window.TextFit;

/** Fixed texts of the restock, antenna and transmitter windows fit their boxes in both languages. */
class WirelessWindowsLayoutTest {

    private static final QuarrySurveyLayoutTest.Font FONT = new QuarrySurveyLayoutTest.Font();

    private static Map<String, String> lang(String language) throws IOException {
        Path root = Paths.get("")
            .toAbsolutePath();
        if (!Files.isDirectory(root.resolve("src/main/resources/assets"))) {
            root = root.resolve("versions/1.7.10");
        }
        root = root.resolve("src/main/resources/assets");
        Map<String, String> values = new HashMap<String, String>();
        try (Stream<Path> files = Files.walk(root)) {
            files.filter(
                path -> path.getFileName()
                    .toString()
                    .equals(language + ".lang") && path.getParent() != null
                    && path.getParent()
                        .getFileName()
                        .toString()
                        .equals("lang"))
                .forEach(path -> {
                    try {
                        for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                            int at = line.indexOf('=');
                            if (at > 0 && !line.startsWith("#")) {
                                values.put(line.substring(0, at), line.substring(at + 1));
                            }
                        }
                    } catch (IOException e) {
                        throw new IllegalStateException(e);
                    }
                });
        }
        return values;
    }

    private static void fits(String where, String text, int width, boolean shrink) {
        TextFit.Fit fit = TextFit.single(text, width, FONT, shrink);
        assertFalse(fit.cut, where + " is cut: '" + text + "' needs " + FONT.of(text) + " > " + width);
        if (shrink) {
            assertTrue(fit.scale >= 0.75F, where + " shrunk below 75%: " + fit.scale);
        }
    }

    private static void wraps(String where, String text, int width, int lines) {
        TextFit.Wrapped wrapped = TextFit.wrap(text, width, lines, FONT);
        assertFalse(wrapped.cut, where + " is cut: '" + text + "'");
        for (String line : wrapped.lines) {
            assertTrue(FONT.of(line) <= width, where + " line too wide: " + line);
        }
    }

    private static String substitute(String text, String... args) {
        String result = text == null ? "" : text;
        for (String arg : args) {
            int at = result.indexOf("%s");
            if (at < 0) {
                break;
            }
            result = result.substring(0, at) + arg + result.substring(at + 2);
        }
        return result;
    }

    @Test
    void restockTextsFitTheirBoxes() throws Exception {
        for (String language : new String[] { "en_US", "pt_BR" }) {
            Map<String, String> lang = lang(language);
            fits("restock title", lang.get("scc.gui.restock.title"), 178 - 16, true);
            fits("restock hint", lang.get("scc.gui.restock.hint"), 178 - 8, true);
            assertTrue(FONT.of(lang.get("scc.gui.restock.magnet.row")) <= 48, "magnet row label cut");
            assertTrue(FONT.of(lang.get("scc.gui.restock.feed.row")) <= 48, "feed row label cut");
            assertTrue(FONT.of(lang.get("scc.gui.restock.pattern")) <= 178 - 72, "pattern placeholder cut");
            fits("restock count", lang.get("scc.gui.survey.size") == null ? "9.9K" : "9.9K", 16, false);
            wraps("restock keep tip", substitute(lang.get("scc.gui.restock.keep"), "9999"), 200, 4);
            wraps("restock magnet tip", lang.get("scc.gui.restock.magnet.tip"), 200, 10);
            wraps("restock feed tip", lang.get("scc.gui.restock.feed.tip"), 200, 10);
            wraps("restock fluids tip", lang.get("scc.gui.restock.fluids.tip"), 200, 10);
            wraps("restock energy tip", lang.get("scc.gui.restock.energy.tip"), 200, 10);
            wraps("restock feed mode tip", lang.get("scc.gui.restock.feed.mode.tip"), 200, 10);
            for (String mode : new String[] { "no_waste", "when_hurt", "waste_1", "waste_2", "waste_4" }) {
                wraps("feed mode " + mode, lang.get("scc.gui.restock.feed.mode." + mode), 200, 3);
            }
            wraps("pattern tip", lang.get("scc.gui.connector.filter.pattern.tip"), 200, 8);
            wraps("restock off tip", lang.get("scc.tip.restock.off"), 200, 6);
        }
    }

    @Test
    void antennaTextsFitTheirBoxes() throws Exception {
        for (String language : new String[] { "en_US", "pt_BR" }) {
            Map<String, String> lang = lang(language);
            fits("antenna title", lang.get("scc.gui.antenna.title"), 176 - 16, true);
            fits("antenna range", substitute(lang.get("scc.gui.antenna.range"), "1.000", ""), 176 - 24, true);
            fits("antenna range dimension", lang.get("scc.gui.antenna.range.dimension"), 176 - 24, true);
            fits("antenna range infinite", lang.get("scc.gui.antenna.range.infinite"), 176 - 24, true);
            fits("antenna power", substitute(lang.get("scc.gui.antenna.power"), "999.99 FE/t"), 176 - 16, true);
            fits("antenna hint", lang.get("scc.gui.antenna.hint"), 176 - 16, true);
            wraps("antenna ready", substitute(lang.get("scc.gui.antenna.ready"), "Wireless Terminal"), 176 - 34, 2);
            wraps("antenna no", substitute(lang.get("scc.gui.antenna.no"), "Wireless Terminal"), 176 - 34, 2);
            fits("antenna link", lang.get("scc.gui.antenna.link"), NetworkAntennaScreen.BUTTON_W - 24, true);
            fits("antenna unlink", lang.get("scc.gui.antenna.unlink"), NetworkAntennaScreen.BUTTON_W - 24, true);
            assertTrue(
                NetworkAntennaScreen.BUTTON_X2 + NetworkAntennaScreen.BUTTON_W <= 176 - 8,
                "antenna buttons overlap each other or leave the panel");
            wraps("antenna link tip", lang.get("scc.gui.antenna.link.tip"), 200, 4);
            wraps("antenna unlink tip", lang.get("scc.gui.antenna.unlink.tip"), 200, 4);
            wraps("antenna upgrade remove", lang.get("scc.gui.antenna.upgrade.remove"), 200, 4);
            for (String key : new String[] { "scc.gui.module.state.on", "scc.gui.module.state.off" }) {
                wraps(key, lang.get(key), 200, 2);
            }
        }
    }

    @Test
    void transmitterTextsFitTheirBoxes() throws Exception {
        int panelW = 340;
        int infoW = panelW - (8 + 86 + 8) - 8;
        for (String language : new String[] { "en_US", "pt_BR" }) {
            Map<String, String> lang = lang(language);
            String title = lang.get("block.scc.wireless_transmitter");
            assertNotNull(title, "transmitter title key is missing in " + language);
            String badge = substitute(lang.get("scc.gui.tx.distance"), "999.999");
            assertTrue(
                FONT.of(title) + FONT.of(badge) <= panelW - 16,
                "title and badge overlap: " + FONT.of(title) + "+" + FONT.of(badge) + " > " + (panelW - 16));
            fits(
                "tx where",
                substitute(lang.get("scc.gui.tx.where"), "1.000", "255", "-1.000", "Overworld"),
                infoW,
                true);
            fits("tx range", substitute(lang.get("scc.gui.tx.range.blocks"), "1.000"), infoW, true);
            fits("tx default", lang.get("scc.gui.tx.default.no"), infoW - 8, true);
            int colW = infoW / 3;
            int halfW = infoW / 2;
            fits("tx live", substitute(lang.get("scc.gui.tx.count.live"), "999"), colW - 9, true);
            fits("tx idle", substitute(lang.get("scc.gui.tx.count.idle"), "999"), colW - 9, true);
            fits("tx asleep", substitute(lang.get("scc.gui.tx.count.asleep"), "999"), colW - 9, true);
            fits("tx far", substitute(lang.get("scc.gui.tx.count.far"), "999"), halfW - 9, true);
            fits("tx waiting", substitute(lang.get("scc.gui.tx.count.waiting"), "999"), halfW - 9, true);
            fits("tx list header", substitute(lang.get("scc.gui.tx.list"), "999"), panelW - 16, true);
            int coordsW = 84;
            fits("tx row coords", "1.000, 255, -1.000", coordsW, true);
            fits("tx row coordinates negative", "-1.000, -255, -1.000", coordsW, true);
            fits("tx row dimension", "Overworld", 46, true);
            fits("tx row distance", substitute(lang.get("scc.gui.tx.distance"), "999.999"), 60, true);
            int stateW = (panelW - 22) - (16 + coordsW + 2 + 46 + 2 + 60 + 2);
            for (int code = 0; code <= 4; code++) {
                fits("tx row state " + code, lang.get("scc.gui.tx.state." + code), stateW, true);
            }
            wraps("tx empty", lang.get("scc.gui.tx.list.empty"), panelW - 20, 4);
            wraps("tx unknown", substitute(lang.get("scc.gui.tx.unknown"), "999"), panelW - 20, 2);
            fits("tx default button", lang.get("scc.gui.tx.btn.default.off"), 92 - 24, true);
            fits("tx relink button", substitute(lang.get("scc.gui.tx.btn.relink"), "999"), panelW - 102 - 70 - 4, true);
            fits("tx close button", lang.get("scc.gui.report.close"), 58 - 24, true);
            fits("tx back button", lang.get("scc.gui.tx.back"), 88 - 24, true);
            int dialogW = Math.min(panelW - 40, 260);
            int half = (dialogW - 24) / 2;
            fits("tx confirm yes", lang.get("scc.gui.tx.confirm.yes"), half + 20 - 24, true);
            fits("tx confirm go", substitute(lang.get("scc.gui.tx.confirm.go"), "999"), half + 20 - 24, true);
            fits("tx confirm no", lang.get("scc.gui.tx.confirm.no"), half - 20 - 24, true);
            wraps("tx confirm1", substitute(lang.get("scc.gui.tx.confirm1.text"), "999"), dialogW - 20, 5);
            wraps(
                "tx confirm2",
                substitute(lang.get("scc.gui.tx.confirm2.text"), "999", "1.000", "255", "-1.000"),
                dialogW - 20,
                5);
            wraps("tx result none", lang.get("scc.gui.tx.result.none"), panelW - 20, 3);
            int cellW = (panelW - 16 - 8) / 3;
            for (String key : new String[] { "scc.gui.tx.result.moved", "scc.gui.tx.result.later",
                "scc.gui.tx.result.skipped" }) {
                wraps(key, lang.get(key), cellW - 10 - 27 - 4, 2);
            }
            for (int code = 0; code <= 4; code++) {
                wraps("tx state " + code, lang.get("scc.gui.tx.state." + code), 200, 6);
                wraps("tx state tip " + code, lang.get("scc.gui.tx.state." + code + ".tip"), 200, 8);
            }
            for (int code = 10; code <= 15; code++) {
                wraps("tx result " + code, lang.get("scc.gui.tx.result." + code), 200, 6);
                wraps("tx result tip " + code, lang.get("scc.gui.tx.result." + code + ".tip"), 200, 8);
            }
            for (String key : new String[] { "scc.gui.tx.btn.default.off.tip", "scc.gui.tx.btn.default.on.tip",
                "scc.gui.tx.btn.relink.tip", "scc.gui.tx.nobuild" }) {
                wraps(key, lang.get(key), 200, 10);
            }
        }
    }
}
