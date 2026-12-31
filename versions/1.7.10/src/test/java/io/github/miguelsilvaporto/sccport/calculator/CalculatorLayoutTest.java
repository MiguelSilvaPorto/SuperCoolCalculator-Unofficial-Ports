package io.github.miguelsilvaporto.sccport.calculator;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.window.TextFit;
import io.github.miguelsilvaporto.sccport.window.TextSource;
import io.github.miguelsilvaporto.sccport.window.WindowLayout;

/** Every label and button of the calculator, picker and analysis windows fits both languages. */
class CalculatorLayoutTest {

    private static final String[] LANGUAGES = { "en_US", "pt_BR" };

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
                    i++;
                    continue;
                }
                int index = ASCII.indexOf(c);
                if (index >= 0 && index < WIDTHS.length) {
                    width += WIDTHS[index];
                } else if (c >= 128) {
                    width += Character.isUpperCase(c) ? 7 : 6;
                } else {
                    width += 6;
                }
            }
            return width;
        }
    }

    private static final class Rect {

        final String name;
        final int x;
        final int y;
        final int width;
        final int height;

        Rect(String name, int x, int y, int width, int height) {
            this.name = name;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }

        boolean overlaps(Rect other) {
            return x < other.x + other.width && x + width > other.x
                && y < other.y + other.height
                && y + height > other.y;
        }
    }

    private static List<WindowLayout> layouts(TextFit.Width metrics, TextSource text, String language) {
        List<WindowLayout> layouts = new ArrayList<WindowLayout>();
        layouts.add(CalculatorLayouts.calculator(metrics, text, language, false, "Iron Ingot", 64L, 64));
        layouts.add(CalculatorLayouts.calculator(metrics, text, language, true, "Iron Ingot", 64L, 64));
        layouts.add(CalculatorLayouts.picker(metrics, text, language, 1234));
        for (int state = 0; state <= 3; state++) {
            layouts.add(CalculatorLayouts.analysis(metrics, text, language, state));
        }
        return layouts;
    }

    @Test
    void everyLabelAndButtonFitsWithoutCuttingOrOverlapInBothLanguages() throws Exception {
        FontTable font = new FontTable();
        for (String language : LANGUAGES) {
            Map<String, String> values = CalculatorTestSupport
                .lang(language, "scc_unofficial", "scc_order", "scc_logic");
            TextSource text = CalculatorTestSupport.text(values);
            for (WindowLayout layout : layouts(font, text, language)) {
                List<Rect> boxes = new ArrayList<Rect>();
                for (WindowLayout.Label label : layout.labels()) {
                    String where = layout.name() + " [" + language + "] label '" + label.full + "'";
                    assertTrue(label.x >= 0 && label.y >= 0, where + " starts outside the frame");
                    assertTrue(
                        label.right() <= layout.width() && label.bottom() <= layout.height(),
                        where + " ends outside the frame");
                    assertFalse(label.cut, where + " is cut to '" + label.shown + "' (" + label.width + " px)");
                    assertTrue(label.scale >= 0.75F, where + " scaled below 0.75: " + label.scale);
                    boxes.add(new Rect(where, label.x, label.y, label.width, label.height));
                }
                for (WindowLayout.ButtonBox button : layout.buttons()) {
                    String where = layout.name() + " [" + language + "] button '" + button.id + "'";
                    assertTrue(button.x >= 0 && button.y >= 0, where + " starts outside the frame");
                    assertTrue(
                        button.right() <= layout.width() && button.bottom() <= layout.height(),
                        where + " ends outside the frame");
                    assertFalse(button.cut, where + " is cut to '" + button.shown + "' (" + button.width + " px)");
                    assertTrue(button.scale >= 0.75F, where + " scaled below 0.75: " + button.scale);
                    boxes.add(new Rect(where, button.x, button.y, button.width, button.height));
                }
                for (int i = 0; i < boxes.size(); i++) {
                    for (int j = i + 1; j < boxes.size(); j++) {
                        assertFalse(
                            boxes.get(i)
                                .overlaps(boxes.get(j)),
                            boxes.get(i).name + " overlaps " + boxes.get(j).name);
                    }
                }
            }
        }
    }

    @Test
    void modeButtonsUseTheirOwnLabelWidthsAtNormalScaleAndAnalysisPercentIsInsideItsBar() throws Exception {
        FontTable font = new FontTable();
        for (String language : LANGUAGES) {
            Map<String, String> values = CalculatorTestSupport
                .lang(language, "scc_unofficial", "scc_order", "scc_logic");
            TextSource text = CalculatorTestSupport.text(values);
            WindowLayout calculator = CalculatorLayouts.calculator(font, text, language, true, "Iron Ingot", 64L, 64);
            for (String id : new String[] { "mode:base", "mode:tree" }) {
                WindowLayout.ButtonBox button = findButton(calculator, id);
                assertTrue(
                    button.width >= font.of(button.label) + 4,
                    id + " [" + language + "] needs " + font.of(button.label) + " px but has " + button.width);
                assertTrue(button.scale >= 1.0F, id + " kept its normal label size");
            }
            assertTrue(CalculatorLayouts.ANALYSIS_BAR_H >= CalculatorLayouts.ANALYSIS_BAR_TEXT_H + 3);
            assertTrue(
                CalculatorLayouts.ANALYSIS_BAR_TEXT_Y + CalculatorLayouts.ANALYSIS_BAR_TEXT_H
                    <= CalculatorLayouts.ANALYSIS_BAR_H - 1);
        }
    }

    @Test
    void layoutsContainTheNamedControlsOfTheOriginalWindows() throws Exception {
        FontTable font = new FontTable();
        Map<String, String> en = CalculatorTestSupport.lang("en_US", "scc_unofficial", "scc_order", "scc_logic");
        TextSource text = CalculatorTestSupport.text(en);
        WindowLayout calculator = CalculatorLayouts.calculator(font, text, "en_US", true, "Iron Ingot", 64L, 64);
        int seen = 0;
        for (WindowLayout.ButtonBox button : calculator.buttons()) {
            if (button.id.equals("preset:1") || button.id.equals("preset:8")
                || button.id.equals("preset:64")
                || button.id.equals("plus")
                || button.id.equals("minus")
                || button.id.equals("pick")
                || button.id.equals("mode:base")
                || button.id.equals("mode:tree")
                || button.id.equals("copy")
                || button.id.equals("inventory")
                || button.id.equals("expand")
                || button.id.equals("collapse")
                || button.id.equals("reset")
                || button.id.equals("analysis")
                || button.id.equals("back")) {
                seen++;
            }
        }
        assertTrue(seen >= 14, "calculator buttons missing: " + seen);
        WindowLayout picker = CalculatorLayouts.picker(font, text, "en_US", 5);
        assertNotNull(findButton(picker, "craftable"));
        WindowLayout analysis = CalculatorLayouts.analysis(font, text, "en_US", 1);
        assertNotNull(findButton(analysis, "start"));
        assertNotNull(findButton(analysis, "clear"));
        assertNotNull(findButton(analysis, "close"));
    }

    private static WindowLayout.ButtonBox findButton(WindowLayout layout, String id) {
        for (WindowLayout.ButtonBox button : layout.buttons()) {
            if (button.id.equals(id)) {
                return button;
            }
        }
        throw new AssertionError("No button '" + id + "' in " + layout.name());
    }
}
