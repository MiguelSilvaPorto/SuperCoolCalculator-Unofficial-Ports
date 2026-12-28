package io.github.miguelsilvaporto.sccport.controller;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.ControllerTabsTestSupport.Font;
import io.github.miguelsilvaporto.sccport.controller.ControllerTabsTestSupport.Lang;
import io.github.miguelsilvaporto.sccport.window.TooltipLayout;

/** Every tooltip of the controller tabs stays inside the screen at the smallest window. */
class ControllerTabsTooltipTest {

    private static final Font FONT = new Font();
    private static final String[] PREFIXES = new String[] { "scc.gui.rules.", "scc.gui.reciperules.",
        "scc.gui.material.", "scc.gui.controller.", "scc.gui.connector.", "scc.gui.compress.", "scc.constellation.",
        "scc.gui.pick.", "scc.gui.material." };

    private static boolean selected(String key) {
        boolean prefix = false;
        for (String p : PREFIXES) {
            if (key.startsWith(p)) {
                prefix = true;
                break;
            }
        }
        return prefix && (key.contains(".tip") || key.startsWith("scc.gui.compress.mode.")
            || key.startsWith("scc.constellation.kind.")
            || key.startsWith("scc.constellation.state.")
            || key.startsWith("scc.constellation.reason.")
            || key.equals("scc.gui.connector.filter.pattern"));
    }

    private static String sample(String template) {
        String arg = "Sample 999";
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < template.length(); i++) {
            char c = template.charAt(i);
            if (c == '%' && i + 1 < template.length()) {
                char next = template.charAt(i + 1);
                if (next == '%') {
                    out.append('%');
                    i++;
                    continue;
                }
                int j = i + 1;
                while (j < template.length() && "0123456789$.-+ ,#".indexOf(template.charAt(j)) >= 0) {
                    j++;
                }
                if (j < template.length()) {
                    out.append(arg);
                    i = j;
                    continue;
                }
            }
            out.append(c);
        }
        return out.toString();
    }

    @Test
    void everyControllerTooltipStaysInsideTheSmallestScreenInBothLanguages() {
        int[][] screens = new int[][] { { 320, 240 }, { 854, 480 } };
        for (String language : new String[] { "en_US", "pt_BR" }) {
            Lang lang = new Lang(language);
            for (Map.Entry<String, String> entry : lang.all()
                .entrySet()) {
                if (!selected(entry.getKey())) {
                    continue;
                }
                String text = sample(entry.getValue());
                if (entry.getKey()
                    .equals("scc.gui.connector.filter.pattern")) {
                    assertFalse(text.indexOf('*') >= 0, "placeholder still uses an asterisk: " + text);
                    assertTrue(FONT.of(text) <= 108, "placeholder too wide: " + text);
                    continue;
                }
                for (int[] screen : screens) {
                    int[][] mouse = new int[][] { { 0, 0 }, { screen[0] - 1, 0 }, { 0, screen[1] - 1 },
                        { screen[0] - 1, screen[1] - 1 } };
                    for (int[] at : mouse) {
                        TooltipLayout.Placement place = TooltipLayout.place(
                            Collections.singletonList("\u00a77" + text),
                            screen[0],
                            screen[1],
                            at[0],
                            at[1],
                            FONT);
                        String where = entry.getKey() + " " + language + " at " + Arrays.toString(at);
                        assertTrue(place.backgroundLeft >= 0, where + " past left: " + place.backgroundLeft);
                        assertTrue(place.backgroundTop >= 0, where + " past top: " + place.backgroundTop);
                        assertTrue(place.backgroundRight <= screen[0], where + " past right: " + place.backgroundRight);
                        assertTrue(
                            place.backgroundBottom <= screen[1],
                            where + " past bottom: " + place.backgroundBottom);
                        int max = TooltipLayout.maxLineWidth(screen[0]);
                        for (String line : place.lines) {
                            assertTrue(FONT.of(line) <= max, where + " line too wide: " + FONT.of(line) + " > " + max);
                        }
                    }
                }
            }
        }
    }
}
