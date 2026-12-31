package io.github.miguelsilvaporto.sccport.window;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.cosmos.PlanetariumLayout;
import io.github.miguelsilvaporto.sccport.cosmos.SkySensorLayout;
import io.github.miguelsilvaporto.sccport.cosmos.SkySensorMode;
import io.github.miguelsilvaporto.sccport.cosmos.StarLog;
import io.github.miguelsilvaporto.sccport.cosmos.StarLogLayout;
import io.github.miguelsilvaporto.sccport.cosmos.StarStats;
import io.github.miguelsilvaporto.sccport.orbit.OrbitRole;
import io.github.miguelsilvaporto.sccport.orbit.OrbitWindowLayouts;
import io.github.miguelsilvaporto.sccport.sky.SkyObject;

/** Measures every text of the cosmos and orbit windows in both languages with the game's font widths. */
class CosmosOrbitWindowsTest {

    private static final String[] LANGUAGES = { "en_US", "pt_BR" };
    private static final String[] LANG_DOMAINS = { "scc_unofficial", "scc_cosmos", "scc_orbit", "scc_gravity",
        "scc_sky" };

    /** Same character widths as {@code WindowLayoutTest}; formatting codes take no room. */
    private static final class FontTable implements TextFit.Width {

        private static final String ASCII = " !\"#$%&'()*+,-./0123456789:;<=>?@ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]^_`abcdefghijklmnopqrstuvwxyz{|}~";
        private static final int[] WIDTHS = { 4, 2, 5, 6, 6, 8, 7, 2, 5, 5, 5, 6, 2, 6, 2, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6,
            6, 6, 2, 2, 6, 6, 6, 6, 7, 7, 7, 7, 7, 7, 7, 7, 7, 5, 6, 7, 6, 8, 7, 8, 7, 7, 7, 7, 7, 7, 7, 9, 7, 7, 7, 3,
            5, 3, 7, 6, 3, 6, 6, 6, 6, 6, 5, 6, 6, 3, 4, 6, 3, 7, 6, 6, 6, 6, 5, 6, 5, 6, 6, 7, 6, 6, 6, 5, 3, 5, 7 };

        @Override
        public int of(String text) {
            if (text == null) {
                return 0;
            }
            int width = 0;
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                if (c == '\u00a7') {
                    if (i + 1 < text.length()) {
                        i++;
                    }
                    continue;
                }
                width += charWidth(c);
            }
            return width;
        }

        private int charWidth(char c) {
            int index = ASCII.indexOf(c);
            if (index >= 0 && index < WIDTHS.length) {
                return WIDTHS[index];
            }
            if (c == ' ' || Character.isWhitespace(c) || c == '\n') {
                return 4;
            }
            if (c == '\u2192' || c == '\u2190'
                || c == '\u221e'
                || c == '\u00b1'
                || c == '\u00d7'
                || c == '\u2026'
                || c == '%'
                || c == '\u00b0') {
                return 9;
            }
            if (c == '\u00b7' || c == '\u2022') {
                return 4;
            }
            if (c >= 128) {
                return Character.isUpperCase(c) ? 7 : 6;
            }
            return 6;
        }
    }

    private static final class LangText implements TextSource {

        private final Map<String, String> values;

        LangText(Map<String, String> values) {
            this.values = values;
        }

        @Override
        public String text(String key, Object... args) {
            String value = values.get(key);
            if (value == null) {
                value = key;
            }
            if (args == null || args.length == 0) {
                return value;
            }
            try {
                return String.format(Locale.ROOT, value, args);
            } catch (RuntimeException e) {
                String result = value;
                for (Object arg : args) {
                    int at = result.indexOf("%s");
                    if (at < 0) {
                        break;
                    }
                    result = result.substring(0, at) + arg + result.substring(at + 2);
                }
                return result;
            }
        }
    }

    private static Map<String, String> loadLanguage(String language) throws Exception {
        Map<String, String> values = new HashMap<String, String>();
        for (String domain : LANG_DOMAINS) {
            String resource = "assets/" + domain + "/lang/" + language + ".lang";
            InputStream stream = CosmosOrbitWindowsTest.class.getClassLoader()
                .getResourceAsStream(resource);
            assertNotNull(stream, "missing resource " + resource);
            String content;
            try {
                content = read(stream);
            } finally {
                stream.close();
            }
            for (String line : content.replace("\r\n", "\n")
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

    private static String read(InputStream stream) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int read;
        while ((read = stream.read(buffer)) >= 0) {
            out.write(buffer, 0, read);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private static void fitsUncut(TextFit.Fit fit, TextFit.Width metrics, int maxWidth, String where) {
        assertFalse(fit.cut, where + " still cuts: '" + fit.shown + "'");
        assertTrue(fit.width(metrics) <= maxWidth, where + " overflows " + maxWidth + ": " + fit.width(metrics));
        assertTrue(fit.scale >= TextFit.MIN_SCALE, where + " scales too far: " + fit.scale);
    }

    @Test
    void starLogbookTextsFitInBothLanguages() throws Exception {
        FontTable font = new FontTable();
        for (String language : LANGUAGES) {
            LangText text = new LangText(loadLanguage(language));
            String count = text.text("scc.starlog.count", "1", "33");
            fitsUncut(
                StarLogLayout.title(font, text.text("scc.starlog.title"), count),
                font,
                StarLogLayout.PANEL_W - 16,
                "StarLog title " + language);
            fitsUncut(
                StarLogLayout.count(font, count),
                font,
                StarLogLayout.PANEL_W - 16,
                "StarLog count " + language);
            fitsUncut(
                StarLogLayout.tab(font, text.text("scc.starlog.tab.milestones")),
                font,
                (StarLogLayout.PANEL_W - 20) / 2,
                "StarLog tab " + language);
            fitsUncut(
                StarLogLayout.tab(font, text.text("scc.starlog.tab.stats")),
                font,
                (StarLogLayout.PANEL_W - 20) / 2,
                "StarLog stats tab " + language);
            fitsUncut(
                StarLogLayout.footer(font, text.text("scc.starlog.footer")),
                font,
                StarLogLayout.PANEL_W - 104,
                "StarLog footer " + language);
            fitsUncut(
                StarLogLayout.footer(font, text.text("scc.starlog.stats.footer")),
                font,
                StarLogLayout.PANEL_W - 104,
                "StarLog stats footer " + language);
            String day = text.text("scc.starlog.day", "123");
            for (StarLog.Milestone milestone : StarLog.ALL) {
                String name = text.text("scc.starlog." + milestone.id());
                fitsUncut(
                    StarLogLayout.rowName(font, name, null),
                    font,
                    StarLogLayout.NAME_W,
                    "StarLog name " + milestone.id() + " " + language);
                fitsUncut(
                    StarLogLayout.rowName(font, name, day),
                    font,
                    StarLogLayout.NAME_W,
                    "StarLog name with day " + milestone.id() + " " + language);
                StarLogLayout.Hint hint = StarLogLayout
                    .rowHint(font, text.text("scc.starlog." + milestone.id() + ".hint"));
                assertFalse(hint.cut, "StarLog hint cut for " + milestone.id() + " in " + language);
                assertTrue(hint.lines.size() <= StarLogLayout.HINT_LINES, "too many hint lines for " + milestone.id());
                assertTrue(
                    hint.drawnWidth(font) <= StarLogLayout.HINT_W,
                    "StarLog hint too wide for " + milestone.id() + " in " + language + ": "
                        + hint.drawnWidth(font));
                assertTrue(hint.scale >= StarLogLayout.HINT_MIN_SCALE, "hint scale too small for " + milestone.id());
            }
            String value = "123456";
            for (StarStats.Stat stat : StarStats.ALL) {
                String name = text.text("scc.starlog.stat." + stat.id());
                fitsUncut(
                    StarLogLayout.statName(font, name, value),
                    font,
                    StarLogLayout.NAME_W,
                    "StarLog stat name " + stat.id() + " " + language);
                fitsUncut(
                    StarLogLayout.statValue(font, value),
                    font,
                    120,
                    "StarLog stat value " + stat.id() + " " + language);
            }
        }
    }

    @Test
    void planetariumTextsFitInBothLanguages() throws Exception {
        FontTable font = new FontTable();
        for (String language : LANGUAGES) {
            LangText text = new LangText(loadLanguage(language));
            String summary = text.text("scc.planetarium.total", "12", "100.000", "200.000");
            fitsUncut(
                PlanetariumLayout.summary(font, summary),
                font,
                PlanetariumLayout.SUMMARY_W,
                "Planetarium summary " + language);
            TextFit.Wrapped empty = PlanetariumLayout.empty(font, text.text("scc.planetarium.empty"));
            assertFalse(empty.cut, "Planetarium empty text cut in " + language);
            for (String line : empty.lines) {
                assertTrue(
                    font.of(line) <= PlanetariumLayout.EMPTY_W,
                    "Planetarium empty line too wide in " + language + ": " + line);
            }
            assertTrue(empty.lines.size() * 10 <= PlanetariumLayout.VISIBLE * PlanetariumLayout.ROW_H,
                "Planetarium empty text does not fit its list in " + language);
            String noSwitch = text.text("scc.planetarium.noswitch");
            TextFit.Wrapped wrapped = PlanetariumLayout.noSwitch(font, noSwitch);
            assertFalse(wrapped.cut, "Planetarium no-switch text cut in " + language);
            for (String line : wrapped.lines) {
                assertTrue(
                    font.of(line) <= PlanetariumLayout.RIGHT_W - 8,
                    "Planetarium no-switch line too wide in " + language + ": " + line);
            }
            assertTrue(wrapped.lines.size() * 10 <= 174 - 109, "Planetarium no-switch text reaches the bottom line");
            fitsUncut(
                PlanetariumLayout.info(font, text.text("scc.planetarium.formation")),
                font,
                PlanetariumLayout.RIGHT_W,
                "Planetarium formation " + language);
            fitsUncut(
                PlanetariumLayout.info(font, text.text("scc.planetarium.gadget")),
                font,
                PlanetariumLayout.RIGHT_W,
                "Planetarium gadget " + language);
            for (OrbitRole role : OrbitRole.values()) {
                fitsUncut(
                    PlanetariumLayout.roleTitle(font, text.text("scc.orbit.role." + role.id)),
                    font,
                    PlanetariumLayout.RIGHT_W - 14,
                    "Planetarium role " + role.id + " " + language);
            }
            String stars = text.text("scc.planetarium.stars", "12", "8", "4");
            fitsUncut(
                PlanetariumLayout.stars(font, stars),
                font,
                PlanetariumLayout.W - 12,
                "Planetarium stars " + language);
            fitsUncut(
                PlanetariumLayout.stars(font, text.text("scc.planetarium.stars.none")),
                font,
                PlanetariumLayout.W - 12,
                "Planetarium no stars " + language);
            fitsUncut(
                PlanetariumLayout.listName(font, text.text("scc.tier.neutron_star")),
                font,
                PlanetariumLayout.LIST_NAME_W,
                "Planetarium list name " + language);
            assertTrue(
                PlanetariumLayout.roleY(5) + 8 <= PlanetariumLayout.ROLE_BOTTOM,
                "six role rows must stay above the bottom text");
        }
    }

    @Test
    void skySensorTextsFitInBothLanguages() throws Exception {
        FontTable font = new FontTable();
        for (String language : LANGUAGES) {
            LangText text = new LangText(loadLanguage(language));
            fitsUncut(
                SkySensorLayout.rowLabel(font, text.text("scc.sky_sensor.row.mode")),
                font,
                SkySensorLayout.ROW_LABEL_W,
                "Sky Sensor 'Watch' label " + language);
            fitsUncut(
                SkySensorLayout.rowLabel(font, text.text("scc.sky_sensor.row.star")),
                font,
                SkySensorLayout.ROW_LABEL_W,
                "Sky Sensor star label " + language);
            fitsUncut(
                SkySensorLayout.rowLabel(font, text.text("scc.sky_sensor.row.above")),
                font,
                SkySensorLayout.ROW_LABEL_W,
                "Sky Sensor above label " + language);
            fitsUncut(
                SkySensorLayout.output(font, text.text("scc.sky_sensor.output", "15", "12")),
                font,
                SkySensorLayout.OUTPUT_W,
                "Sky Sensor output " + language);
            TextFit.Fit noSky = SkySensorLayout.noSky(font, text.text("scc.sky_sensor.nosky"));
            assertTrue(
                noSky.width(font) <= SkySensorLayout.W - 16,
                "Sky Sensor no-sky text overflows in " + language);
            for (SkySensorMode mode : SkySensorMode.values()) {
                fitsUncut(
                    SkySensorLayout.centred(font, text.text("scc.sky_sensor.mode." + mode.id())),
                    font,
                    SkySensorLayout.CENTRED_W - 4,
                    "Sky Sensor mode " + mode.id() + " " + language);
                for (SkyObject star : SkyObject.values()) {
                    String starName = text.text(star.nameKey());
                    String desc = text.text(
                        "scc.sky_sensor.mode." + mode.id() + ".desc",
                        "45",
                        starName);
                    SkySensorLayout.Description description = SkySensorLayout.description(font, desc);
                    assertFalse(
                        description.cut,
                        "Sky Sensor description cut for " + mode.id() + "/" + star.id() + " in " + language);
                    assertTrue(
                        description.drawnWidth(font) <= SkySensorLayout.DESC_W,
                        "Sky Sensor description too wide for " + mode.id() + "/" + star.id() + " in " + language);
                    assertTrue(
                        description.lines.size() <= 2,
                        "Sky Sensor description needs more than two lines for " + mode.id() + " in " + language);
                    fitsUncut(
                        SkySensorLayout.now(font, text.text("scc.sky_sensor.now.altitude", starName, "45.0", "60")),
                        font,
                        SkySensorLayout.NOW_W,
                        "Sky Sensor altitude for " + star.id() + " " + language);
                }
            }
        }
    }

    @Test
    void chronoDialAndObservatoryLabelsFitInBothLanguages() throws Exception {
        FontTable font = new FontTable();
        for (String language : LANGUAGES) {
            LangText text = new LangText(loadLanguage(language));
            for (String key : new String[] { "scc.gui.chrono.time", "scc.gui.chrono.weather" }) {
                fitsUncut(TextFit.single(text.text(key), 54, font, true), font, 54, key + " " + language);
            }
            fitsUncut(
                TextFit.single(text.text("scc.gui.chrono.hour", "12:00"), 126, font, true),
                font,
                126,
                "chrono hour " + language);
            fitsUncut(
                TextFit.single(text.text("scc.gui.chrono.used", "12", "3", "45"), 160, font, true),
                font,
                160,
                "chrono used " + language);
            for (String status : new String[] { "idle", "holding", "no_chronon", "no_network", "no_sky", "off",
                "other", "paused", "skipping" }) {
                fitsUncut(
                    TextFit.single(text.text("scc.gui.chrono.status." + status), 160, font, true),
                    font,
                    160,
                    "chrono status " + status + " " + language);
            }
            String covered = text.text("scc.obs.covered", text.text("scc.obs.win.month"))
                + "  "
                + text.text("scc.obs.updated", "12345");
            fitsUncut(
                TextFit.single(covered, 280, font, true),
                font,
                280,
                "observatory footer " + language);
            fitsUncut(
                TextFit.single(text.text("scc.obs.map.hint"), 402, font, true),
                font,
                402,
                "observatory map hint " + language);
            for (String key : new String[] { "scc.obs.groups", "scc.obs.hints", "scc.obs.suggestions", "scc.obs.e.top",
                "scc.obs.e.in", "scc.obs.e.out", "scc.obs.e.bal", "scc.obs.e.fill", "scc.obs.t.util", "scc.obs.t.jobs",
                "scc.obs.t.lead", "scc.obs.t.energy" }) {
                TextFit.Fit fit = TextFit.single(text.text(key), 190, font, true);
                assertTrue(fit.width(font) <= 190, key + " overflows in " + language);
            }
        }
    }

    @Test
    void everyCosmosAndOrbitTooltipTextWrapsInsideTheTooltipWidthInBothLanguages() throws Exception {
        FontTable font = new FontTable();
        int maxWidth = TooltipLayout.maxLineWidth(854);
        for (String language : LANGUAGES) {
            Map<String, String> values = loadLanguage(language);
            for (Map.Entry<String, String> entry : values.entrySet()) {
                String key = entry.getKey();
                if (!(key.startsWith("scc.starlog.") || key.startsWith("scc.planetarium.")
                    || key.startsWith("scc.sky_sensor.")
                    || key.startsWith("scc.gui.chrono.")
                    || key.startsWith("scc.obs.")
                    || key.startsWith("scc.pedestal.")
                    || key.startsWith("scc.orbit.")
                    || key.startsWith("scc.settings.orbit")
                    || key.startsWith("scc.settings.littleStarGlow"))) {
                    continue;
                }
                List<String> wrapped = TooltipLayout.wrap(java.util.Collections.singletonList(entry.getValue()),
                    maxWidth, font);
                assertFalse(wrapped.isEmpty(), "empty wrap for " + key + " in " + language);
                for (String line : wrapped) {
                    assertTrue(
                        font.of(line) <= maxWidth,
                        key + " overflows the tooltip in " + language + ": " + font.of(line) + " > " + maxWidth);
                }
            }
        }
    }

    @Test
    void pedestalTextLinesFitTheShrinkingTextAreaInBothLanguages() throws Exception {
        FontTable font = new FontTable();
        for (String language : LANGUAGES) {
            LangText text = new LangText(loadLanguage(language));
            List<List<String>> scenarios = new ArrayList<List<String>>();
            scenarios.add(
                java.util.Arrays.asList(
                    text.text("scc.pedestal.empty", "4"),
                    text.text("scc.pedestal.locked_i")));
            scenarios.add(
                java.util.Arrays.asList(
                    text.text("scc.orbit.detail.collect", "1", "6"),
                    text.text("scc.orbit.detail.heal", "1", "3"),
                    text.text("scc.orbit.detail.shield", "1", "8"),
                    text.text("scc.orbit.combo.heal_shield"),
                    text.text("scc.orbit.detail.light", "1", "11", "9", "32"),
                    text.text("scc.pedestal.bonus", "35", "20")));
            scenarios.add(
                java.util.Arrays.asList(
                    text.text("scc.orbit.detail.collect", "1", "6"),
                    text.text("scc.orbit.detail.shoot", "1", "1.5", "9"),
                    text.text("scc.orbit.detail.heal", "1", "3"),
                    text.text("scc.orbit.detail.light", "1", "11", "9", "32"),
                    text.text("scc.orbit.detail.shield", "1", "8"),
                    text.text("scc.orbit.detail.repair", "1", "2"),
                    text.text("scc.orbit.detail.comet", "1", "8"),
                    text.text("scc.orbit.detail.magic", "1", "15"),
                    text.text("scc.orbit.combo.shoot_light"),
                    text.text("scc.orbit.combo.heal_shield"),
                    text.text("scc.orbit.full", "20"),
                    text.text("scc.pedestal.extra", "2"),
                    text.text("scc.pedestal.bonus", "35", "20")));
            for (List<String> scenario : scenarios) {
                OrbitWindowLayouts.Pedestal pedestal = OrbitWindowLayouts.pedestal(font, scenario);
                assertFalse(pedestal.lines.isEmpty(), "pedestal loses every line in " + language);
                assertEquals(scenario.get(0), pedestal.lines.get(0), "the first line must stay in " + language);
                assertTrue(pedestal.scale >= OrbitWindowLayouts.PEDESTAL_MIN_SCALE,
                    "pedestal text shrinks too far in " + language);
                assertTrue(
                    pedestal.height <= OrbitWindowLayouts.PEDESTAL_MAX_H + 0.01F,
                    "pedestal text runs through the bottom in " + language + " at scale " + pedestal.scale);
                for (String line : pedestal.lines) {
                    for (String wrapped : TextFit.wrap(
                        line,
                        Math.max(1, (int) Math.floor(OrbitWindowLayouts.PEDESTAL_TEXT_W / pedestal.scale)),
                        64,
                        font).lines) {
                        assertTrue(
                            font.of(wrapped) * pedestal.scale <= OrbitWindowLayouts.PEDESTAL_TEXT_W + 0.01F,
                            "pedestal line wider than its column in " + language);
                    }
                }
            }
        }
    }

    @Test
    void orbitSettingsWindowLabelsDoNotOverlapOrCutInBothLanguages() throws Exception {
        FontTable font = new FontTable();
        for (String language : LANGUAGES) {
            LangText text = new LangText(loadLanguage(language));
            WindowLayout layout = OrbitWindowLayouts.settings(font, text);
            assertEquals(OrbitWindowLayouts.SETTINGS_W, layout.width());
            assertEquals(OrbitWindowLayouts.SETTINGS_H, layout.height());
            for (WindowLayout.Label label : layout.labels()) {
                assertFalse(label.cut, "Orbit settings label cut in " + language + ": '" + label.full + "'");
                assertTrue(
                    label.x >= 0 && label.y >= 0
                        && label.right() <= layout.width()
                        && label.bottom() <= layout.height(),
                    "Orbit settings label outside frame in " + language + ": " + label.full);
            }
            for (WindowLayout.ButtonBox button : layout.buttons()) {
                assertFalse(button.cut, "Orbit settings button cut in " + language + ": '" + button.label + "'");
                assertTrue(
                    button.x >= 0 && button.y >= 0
                        && button.right() <= layout.width()
                        && button.bottom() <= layout.height(),
                    "Orbit settings button outside frame in " + language + ": " + button.id);
            }
            List<WindowLayout.Label> labels = new ArrayList<WindowLayout.Label>(layout.labels());
            for (int i = 0; i < labels.size(); i++) {
                for (int j = i + 1; j < labels.size(); j++) {
                    WindowLayout.Label a = labels.get(i);
                    WindowLayout.Label b = labels.get(j);
                    assertFalse(
                        a.x < b.right() && a.right() > b.x && a.y < b.bottom() && a.bottom() > b.y,
                        "Orbit settings labels overlap in " + language + ": '" + a.full + "' / '" + b.full + "'");
                }
            }
            for (WindowLayout.ButtonBox button : layout.buttons()) {
                for (WindowLayout.Label label : labels) {
                    assertFalse(
                        label.x < button.right() && label.right() > button.x
                            && label.y < button.bottom()
                            && label.bottom() > button.y,
                        "Orbit settings label runs into button in " + language + ": '" + label.full + "'");
                }
            }
        }
    }
}
