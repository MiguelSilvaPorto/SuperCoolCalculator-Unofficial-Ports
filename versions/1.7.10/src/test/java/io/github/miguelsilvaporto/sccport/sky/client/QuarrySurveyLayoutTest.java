package io.github.miguelsilvaporto.sccport.sky.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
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

import io.github.miguelsilvaporto.sccport.window.TextFit;

/** Every fixed text of the Quarry Survey window fits its box in English and Portuguese. */
public class QuarrySurveyLayoutTest {

    private static final Font FONT = new Font();

    public static final class Font implements TextFit.Width {

        @Override
        public int of(String text) {
            if (text == null) {
                return 0;
            }
            int width = 0;
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                if (c == '\u00a7' && i + 1 < text.length()) {
                    i++;
                    continue;
                }
                if (c == ' ') {
                    width += 4;
                } else if ("il!.,:;|'`".indexOf(c) >= 0) {
                    width += 2;
                } else if (c == 'l' || c == '\u00ed') {
                    width += 3;
                } else if (c == 't' || c == 'I') {
                    width += 4;
                } else if (c == 'f' || c == 'k') {
                    width += 5;
                } else {
                    width += 6;
                }
            }
            return width;
        }
    }

    static Map<String, String> lang(String language) throws IOException {
        Path root = moduleRoot().resolve("src/main/resources/assets");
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

    static Path moduleRoot() {
        Path direct = Paths.get("")
            .toAbsolutePath();
        if (Files.isDirectory(direct.resolve("src/main/resources/assets"))) {
            return direct;
        }
        Path nested = direct.resolve("versions/1.7.10");
        if (Files.isDirectory(nested.resolve("src/main/resources/assets"))) {
            return nested;
        }
        throw new IllegalStateException("Cannot find module root from " + direct);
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

    private static void texts(Map<String, String> lang) {
        for (int field = 0; field < 6; field++) {
            String label = lang.get("scc.gui.quarry.f." + field);
            assertFalse(label == null || label.isEmpty(), "missing field label " + field);
            assertTrue(
                FONT.of(label) <= QuarrySurveyScreen.LABEL_W,
                "field label cut: " + label + " needs " + FONT.of(label) + " > " + QuarrySurveyScreen.LABEL_W);
            wraps("field tip " + field, lang.get("scc.gui.quarry.f." + field + ".tip"), 200, 6);
        }
        fits("offset heading", lang.get("scc.gui.survey.offset"), 120, false);
        fits("size heading", lang.get("scc.gui.survey.size"), 120, false);
        fits("value", "-1000", QuarrySurveyScreen.NUM_W - 4, false);
        String tier = "Singularity";
        if (lang.containsKey("scc.tier.singularity")) {
            tier = lang.get("scc.tier.singularity");
        }
        int infoW = 300 - 16;
        // Build the real lines with the longest plausible numbers.
        String linked = lang.get("scc.gui.survey.linked");
        linked = substitute(linked, tier, "1.000", "255", "-1.000");
        fits("linked numbers", linked, infoW, true);
        fits("limits", substitute(lang.get("scc.gui.survey.limits"), "512", "512", "384"), infoW, true);
        fits("area", substitute(lang.get("scc.gui.survey.area"), "512", "512", "384", "255", "0"), infoW, true);
        fits("hint", lang.get("scc.gui.survey.hint"), infoW, true);
        fits("reset button", lang.get("scc.gui.survey.reset"), 120 - 6 - 18, true);
        fits("close button", lang.get("scc.gui.report.close"), 60 - 6 - 18, true);
        wraps("reset tip", lang.get("scc.gui.survey.reset.tip"), 200, 6);
        wraps("step tip", lang.get("scc.gui.survey.step"), 200, 6);
        wraps("map tip", lang.get("scc.gui.survey.map.tip"), 200, 6);
        wraps("range tip", substitute(lang.get("scc.gui.survey.range"), "-512", "512"), 200, 3);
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
    void englishAndPortugueseSurveyTextsFitTheirBoxes() throws Exception {
        for (String language : new String[] { "en_US", "pt_BR" }) {
            texts(lang(language));
        }
    }

    @Test
    void layoutStaysInsideTheSmallestAndLargestPanels() {
        for (int screenWidth : new int[] { 320, 427, 854, 1920 }) {
            int width = QuarrySurveyScreen.panelWidth(screenWidth);
            int left = QuarrySurveyScreen.panelLeft(screenWidth);
            assertTrue(width <= 300 && width >= 20);
            assertTrue(left >= 10);
            assertTrue(left + width <= screenWidth - 10, "panel overflows " + screenWidth);
            assertTrue(left + QuarrySurveyScreen.MAP_X + QuarrySurveyScreen.MAP_W <= left + width);
            int top = QuarrySurveyScreen.panelTop(240);
            assertTrue(top >= 10);
            assertTrue(top + QuarrySurveyScreen.panelHeight(240) <= 230);
            assertTrue(
                QuarrySurveyScreen.rowY(top, 2) + QuarrySurveyScreen.ROW_H <= top + 79,
                "offset rows overlap the size heading");
            assertTrue(
                QuarrySurveyScreen.rowY(top, 5) + QuarrySurveyScreen.ROW_H <= top + 138,
                "size rows overlap the info lines");
            assertTrue(
                top + 138 + 4 * 11 <= top + QuarrySurveyScreen.panelHeight(240) - 20,
                "info lines overlap the buttons");
        }
    }
}
