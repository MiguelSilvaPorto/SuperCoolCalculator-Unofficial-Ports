package io.github.miguelsilvaporto.sccport.jobs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** Measures every JobsPanel button in both languages at the minimum and maximum panel size. */
class JobsPanelLayoutTest {

    private static final String[] LANGUAGES = { "en_US", "pt_BR" };
    private static final String ASCII = " !\"#$%&'()*+,-./0123456789:;<=>?@ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]^_`abcdefghijklmnopqrstuvwxyz{|}~";
    private static final int[] WIDTHS = { 4, 2, 5, 6, 6, 8, 7, 2, 5, 5, 5, 6, 2, 6, 2, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6,
        6, 2, 2, 6, 6, 6, 6, 7, 7, 7, 7, 7, 7, 7, 7, 7, 5, 6, 7, 6, 8, 7, 8, 7, 7, 7, 7, 7, 7, 7, 9, 7, 7, 7, 3, 5, 3,
        7, 6, 3, 6, 6, 6, 6, 6, 5, 6, 6, 3, 4, 6, 3, 7, 6, 6, 6, 6, 5, 6, 5, 6, 6, 7, 6, 6, 6, 5, 3, 5, 7 };

    private static int width(String text) {
        int result = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\u00a7') {
                continue;
            }
            int index = ASCII.indexOf(c);
            if (index >= 0 && index < WIDTHS.length) {
                result += WIDTHS[index];
            } else if (Character.isWhitespace(c)) {
                result += 4;
            } else if (c == '\u00b7') {
                result += 4;
            } else {
                result += Character.isUpperCase(c) ? 7 : 6;
            }
        }
        return result;
    }

    private static Map<String, String> language(String code) throws Exception {
        Map<String, String> values = new HashMap<String, String>();
        for (String domain : new String[] { "scc_unofficial", "scc_parts" }) {
            String resource = "assets/" + domain + "/lang/" + code + ".lang";
            InputStream stream = JobsPanelLayoutTest.class.getClassLoader()
                .getResourceAsStream(resource);
            assertTrue(stream != null, "missing language resource " + resource);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = stream.read(buffer)) >= 0) {
                out.write(buffer, 0, read);
            }
            stream.close();
            for (String line : new String(out.toByteArray(), StandardCharsets.UTF_8).replace("\r\n", "\n")
                .split("\n")) {
                int equals = line.indexOf('=');
                if (equals > 0) {
                    values.put(line.substring(0, equals), line.substring(equals + 1));
                }
            }
        }
        return values;
    }

    private static String text(Map<String, String> values, String key, Object... args) {
        String value = values.get(key);
        assertTrue(value != null, "missing key " + key);
        if (args == null || args.length == 0) {
            return value;
        }
        return String.format(Locale.ROOT, value, args);
    }

    @Test
    void everyButtonLabelFitsBothLanguagesAtMinimumAndMaximumPanelSize() throws Exception {
        for (String code : LANGUAGES) {
            final Map<String, String> values = language(code);
            JobsPanelLayout.Text text = new JobsPanelLayout.Text() {

                @Override
                public String text(String key, Object... args) {
                    return JobsPanelLayoutTest.text(values, key, args);
                }
            };
            for (boolean detail : new boolean[] { false, true }) {
                for (boolean paused : new boolean[] { false, true }) {
                    for (boolean onStop : new boolean[] { false, true }) {
                        for (int panelWidth : new int[] { JobsPanelLayout.MIN_W, JobsPanelLayout.MAX_W }) {
                            int panelHeight = panelWidth == JobsPanelLayout.MIN_W ? JobsPanelLayout.MIN_H
                                : JobsPanelLayout.MAX_H;
                            List<JobsPanelLayout.Button> buttons = JobsPanelLayout
                                .buttons(text, 10, 20, panelWidth, panelHeight, onStop, detail, paused, 0, true);
                            for (JobsPanelLayout.Button button : buttons) {
                                String where = code + " button " + button.id + " at " + panelWidth;
                                assertTrue(button.x >= 10 && button.y >= 20, where + " starts outside");
                                assertTrue(
                                    button.x + button.width <= 10 + panelWidth,
                                    where + " ends outside horizontally");
                                assertTrue(
                                    button.y + button.height <= 20 + panelHeight,
                                    where + " ends outside vertically");
                                int available = button.icon == null ? button.width - 4 : button.width - 6 - 18;
                                int label = width(button.label);
                                assertTrue(
                                    label <= available,
                                    where + " cuts label '" + button.label + "' (" + label + " > " + available + ")");
                                assertFalse(button.label.isEmpty(), where + " has an empty label");
                            }
                            for (int i = 0; i < buttons.size(); i++) {
                                for (int j = i + 1; j < buttons.size(); j++) {
                                    JobsPanelLayout.Button a = buttons.get(i);
                                    JobsPanelLayout.Button b = buttons.get(j);
                                    boolean overlap = a.x < b.x + b.width && a.x + a.width > b.x
                                        && a.y < b.y + b.height
                                        && a.y + a.height > b.y;
                                    assertFalse(
                                        overlap,
                                        code + " buttons " + a.id + " and " + b.id + " overlap at " + panelWidth);
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    void titleAndSummaryFitSideBySideWithoutOverlapAtMinimumWidth() throws Exception {
        for (String code : LANGUAGES) {
            Map<String, String> values = language(code);
            String title = text(values, "scc.gui.jobs.title");
            String summary = text(values, "scc.gui.jobs.summary3", "3", "2", "1");
            int total = 6 + width(title) + 6 + width(summary) + 8;
            assertTrue(
                total <= JobsPanelLayout.MIN_W,
                code + " title+summary needs " + total + " px, minimum panel is " + JobsPanelLayout.MIN_W);
        }
    }

    @Test
    void panelSizeMatchesTheOriginalAtSmallAndLargeScreens() {
        assertEquals(300, JobsPanelLayout.panelWidth(320));
        assertEquals(430, JobsPanelLayout.panelWidth(854));
        assertEquals(430, JobsPanelLayout.panelWidth(1920));
        assertEquals(210, JobsPanelLayout.panelHeight(240));
        assertEquals(320, JobsPanelLayout.panelHeight(480));
    }
}
