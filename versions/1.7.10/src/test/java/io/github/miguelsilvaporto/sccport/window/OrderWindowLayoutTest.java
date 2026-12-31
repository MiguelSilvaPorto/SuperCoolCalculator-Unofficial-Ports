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

import io.github.miguelsilvaporto.sccport.lang.GameFontWidths;
import io.github.miguelsilvaporto.sccport.order.client.BlueprintLayout;
import io.github.miguelsilvaporto.sccport.order.client.OrderListLayout;

/**
 * Measures the order list, farm watch and blueprint windows with the real 1.7.10 font widths
 * at the logical screen sizes of a 854x480 and a 1920x1080 window with automatic GUI scale.
 */
class OrderWindowLayoutTest {

    private static final String[] LANG_DOMAINS = { "scc_unofficial", "scc_order" };
    private static final String[] LANGUAGES = { "en_US", "pt_BR" };
    /** Logical sizes of 854x480 at GUI scale 2 and 1920x1080 at GUI scale 4, plus scale 1. */
    private static final int[][] SCREEN_SIZES = { { 427, 240 }, { 480, 270 }, { 854, 480 }, { 960, 540 } };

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

    private static final class Box {

        final String name;
        final int x;
        final int y;
        final int width;
        final int height;

        Box(String name, int x, int y, int width, int height) {
            this.name = name;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }

        boolean overlaps(Box other) {
            if (width <= 0 || height <= 0 || other.width <= 0 || other.height <= 0) {
                return false;
            }
            return x < other.x + other.width && x + width > other.x
                && y < other.y + other.height
                && y + height > other.y;
        }
    }

    @Test
    void allButtonsStayInsideWithoutOverlapOrCutsWithTheRealFont() throws Exception {
        GameFontWidths font = GameFontWidths.shared();
        for (String language : LANGUAGES) {
            LangText text = new LangText(loadLanguage(language));
            for (int[] screen : SCREEN_SIZES) {
                int listW = OrderListLayout.panelWidth(screen[0]);
                int listH = OrderListLayout.panelHeight(screen[1]);
                int blueprintW = BlueprintLayout.panelWidth(screen[0]);
                int blueprintH = BlueprintLayout.panelHeight(screen[1]);
                List<WindowLayout> layouts = new ArrayList<WindowLayout>();
                layouts.add(OrderListLayout.build(font, text, listW, listH));
                layouts.add(OrderListLayout.watch(font, text, listW, listH));
                layouts.add(OrderListLayout.watch(font, text, listW, listH, true));
                layouts.add(BlueprintLayout.build(font, text, blueprintW, blueprintH));
                layouts.add(BlueprintLayout.empty(font, text, blueprintW, blueprintH));
                for (WindowLayout layout : layouts) {
                    checkWindow(layout, layout.width(), layout.height(), language, screen);
                    for (WindowLayout.ButtonBox button : layout.buttons()) {
                        assertFalse(
                            button.cut,
                            layout.name() + " ["
                                + language
                                + " "
                                + screen[0]
                                + "x"
                                + screen[1]
                                + "] cuts button '"
                                + button.id
                                + "': '"
                                + button.shown
                                + "' from '"
                                + button.label
                                + "'");
                    }
                }
            }
        }
    }

    private static void checkWindow(WindowLayout layout, int panelW, int panelH, String language, int[] screen) {
        String where = layout.name() + " [" + language + " " + screen[0] + "x" + screen[1] + "] ";
        List<Box> boxes = new ArrayList<Box>();
        for (WindowLayout.Label label : layout.labels()) {
            assertTrue(
                label.x >= 0 && label.y >= 0 && label.right() <= panelW && label.bottom() <= panelH,
                where + "label outside the window: '"
                    + label.full
                    + "' at "
                    + label.x
                    + ","
                    + label.y
                    + " "
                    + label.width
                    + "x"
                    + label.height);
            boxes.add(new Box(where + "label '" + label.full + "'", label.x, label.y, label.width, label.height));
        }
        for (WindowLayout.ButtonBox button : layout.buttons()) {
            assertTrue(
                button.x >= 0 && button.y >= 0 && button.right() <= panelW && button.bottom() <= panelH,
                where + "button outside the window: '"
                    + button.id
                    + "' at "
                    + button.x
                    + ","
                    + button.y
                    + " "
                    + button.width
                    + "x"
                    + button.height);
            boxes.add(new Box(where + "button '" + button.id + "'", button.x, button.y, button.width, button.height));
        }
        for (int i = 0; i < boxes.size(); i++) {
            for (int j = i + 1; j < boxes.size(); j++) {
                assertFalse(
                    boxes.get(i)
                        .overlaps(boxes.get(j)),
                    boxes.get(i).name + " overlaps "
                        + boxes.get(j).name
                        + " at "
                        + boxes.get(i).x
                        + ","
                        + boxes.get(i).y
                        + " "
                        + boxes.get(i).width
                        + "x"
                        + boxes.get(i).height);
            }
        }
    }

    @Test
    void orderListNamesGetTheRemainingWidthInsteadOfFiveLetters() {
        GameFontWidths font = GameFontWidths.shared();
        for (int[] screen : SCREEN_SIZES) {
            int panelW = OrderListLayout.panelWidth(screen[0]);
            int panelH = OrderListLayout.panelHeight(screen[1]);
            int left = OrderListLayout.left(screen[0], panelW);
            int nameWidth = OrderListLayout.nameWidth(left, panelW);
            assertTrue(
                nameWidth >= font.of("Bancada") + 2,
                "order list name column at " + screen[0]
                    + "x"
                    + screen[1]
                    + " is only "
                    + nameWidth
                    + " px, not enough for 'Bancada' ("
                    + font.of("Bancada")
                    + " px)");
            String clipped = TextFit.clip("Bancada de Trabalho", nameWidth, font).shown;
            assertTrue(
                clipped.startsWith("Bancada"),
                "item name is still cut too early at " + screen[0] + "x" + screen[1] + ": " + clipped);
            assertEquals(
                "Diamante",
                TextFit.clip("Diamante", nameWidth, font).shown,
                "short item name must not be cut at " + screen[0] + "x" + screen[1]);
            int statusLeft = OrderListLayout.colStatus(left, panelW);
            int stockRight = OrderListLayout.colStock(left, panelW);
            int amountRight = OrderListLayout.colAmount(left, panelW);
            int rx = OrderListLayout.rx(left, false);
            int panelRight = left + panelW;
            assertTrue(amountRight < stockRight && stockRight < statusLeft && statusLeft < panelRight);
            assertTrue(
                nameWidth == amountRight - rx - 69,
                "the name must use the whole column left of the amount field");
        }
    }

    @Test
    void blueprintMissingColumnDoesNotTouchNoRecipeAndNameUsesLeftoverSpace() throws Exception {
        GameFontWidths font = GameFontWidths.shared();
        for (String language : LANGUAGES) {
            LangText text = new LangText(loadLanguage(language));
            String noRecipe = text.text("scc.gui.blueprint.craft.no");
            int recipeWidth = font.of(noRecipe);
            for (int[] screen : SCREEN_SIZES) {
                int panelW = BlueprintLayout.panelWidth(screen[0]);
                int panelH = BlueprintLayout.panelHeight(screen[1]);
                int left = BlueprintLayout.left(screen[0], panelW);
                int rx = BlueprintLayout.rx(left);
                int right = BlueprintLayout.colRecipe(left, panelW);
                int missing = BlueprintLayout.colMissing(left, panelW);
                int have = BlueprintLayout.colHave(left, panelW);
                int need = BlueprintLayout.colNeed(left, panelW);
                assertTrue(rx < need && need < have && have < missing && missing < right);
                assertTrue(
                    right - missing >= recipeWidth + 4,
                    "blueprint Missing column at " + screen[0]
                        + "x"
                        + screen[1]
                        + " ["
                        + language
                        + "] leaves only "
                        + (right - missing)
                        + " px for '"
                        + noRecipe
                        + "' ("
                        + recipeWidth
                        + " px)");
                int nameWidth = BlueprintLayout.nameWidth(left, panelW);
                assertTrue(nameWidth >= 0, "negative name width at " + screen[0] + "x" + screen[1]);
                if (panelW >= 456) {
                    assertTrue(
                        nameWidth >= 65,
                        "blueprint item name at " + screen[0]
                            + "x"
                            + screen[1]
                            + " is only "
                            + nameWidth
                            + " px; the old 74 px reserve cut it too early");
                }
                assertFalse(
                    TextFit.clip("Diamante", nameWidth, font).shown.isEmpty(),
                    "blueprint item name has no space at " + screen[0] + "x" + screen[1]);
            }
        }
    }

    private static Map<String, String> loadLanguage(String language) throws Exception {
        Map<String, String> values = new HashMap<String, String>();
        for (String domain : LANG_DOMAINS) {
            String resource = "assets/" + domain + "/lang/" + language + ".lang";
            InputStream stream = OrderWindowLayoutTest.class.getClassLoader()
                .getResourceAsStream(resource);
            assertNotNull(stream, "missing resource " + resource);
            String content = read(stream);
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
        stream.close();
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
}
