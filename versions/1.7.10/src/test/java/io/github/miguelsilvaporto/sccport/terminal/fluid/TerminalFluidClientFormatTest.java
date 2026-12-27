package io.github.miguelsilvaporto.sccport.terminal.fluid;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.util.IIcon;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.terminal.fluid.client.TerminalFluidClientState;
import io.github.miguelsilvaporto.sccport.terminal.fluid.client.TerminalFluidFormat;
import io.github.miguelsilvaporto.sccport.terminal.fluid.client.TerminalFluidIcons;

class TerminalFluidClientFormatTest {

    @Test
    void amountFormatMatchesTheOriginalShortAndTooltipFormats() {
        assertEquals("0", TerminalFluidFormat.shortAmount(0L));
        assertEquals("999", TerminalFluidFormat.shortAmount(999L));
        assertEquals("1K", TerminalFluidFormat.shortAmount(1000L));
        assertEquals("1K", TerminalFluidFormat.shortAmount(1999L));
        assertEquals("1M", TerminalFluidFormat.shortAmount(1000000L));
        assertEquals("1B", TerminalFluidFormat.shortAmount(1000000000L));
        assertEquals("1,000 mB  (1 x bucket)", TerminalFluidFormat.detailAmount(1000L));
        assertEquals("999 mB  (0 x bucket)", TerminalFluidFormat.detailAmount(999L));
        assertEquals("1,234,567 mB  (1,234 x bucket)", TerminalFluidFormat.detailAmount(1234567L));
    }

    @Test
    void tooltipContainsNameAmountTipTankAndOptionalOrder() {
        List<String> lines = TerminalFluidFormat.tooltipLines(
            "Water Bucket",
            1000L,
            "Left click fills a bucket",
            "With a tank on the cursor",
            "Middle click orders it",
            true);
        assertEquals(5, lines.size());
        assertEquals("Water Bucket", lines.get(0));
        assertEquals(TerminalFluidFormat.GRAY + "1,000 mB  (1 x bucket)", lines.get(1));
        assertEquals(TerminalFluidFormat.AQUA + "Left click fills a bucket", lines.get(2));
        assertEquals(TerminalFluidFormat.GRAY + "With a tank on the cursor", lines.get(3));
        assertEquals(TerminalFluidFormat.GREEN + "Middle click orders it", lines.get(4));

        List<String> withoutOrder = TerminalFluidFormat.tooltipLines("Water", 500L, "tip", "tank", "order", false);
        assertEquals(4, withoutOrder.size());
        assertFalse(withoutOrder.contains(TerminalFluidFormat.GREEN + "order"));
        assertEquals(
            "?",
            TerminalFluidFormat.tooltipLines(null, 0L, null, null, null, false)
                .get(0));
    }

    @Test
    void emptyStateUsesTheTranslationAndHasAFallback() {
        assertEquals("No fluids stored.", TerminalFluidFormat.emptyText("No fluids stored."));
        assertEquals("No fluids stored.", TerminalFluidFormat.emptyText(""));
        assertEquals("No fluids stored.", TerminalFluidFormat.emptyText(null));
        assertEquals("scc.gui.terminal.fluid.empty", TerminalFluidFormat.EMPTY_KEY);
    }

    @Test
    void iconCacheRefetchesAfterClearAndSurvivesMissingOrThrowingIcons() {
        CountingFluid counting = new CountingFluid("counting");
        TerminalFluidIcons.clear();
        assertNull(TerminalFluidIcons.iconFor(counting));
        assertEquals(1, counting.iconCalls);
        assertNull(TerminalFluidIcons.iconFor(counting));
        assertEquals(1, counting.iconCalls, "the cached missing icon must not be fetched each frame");
        TerminalFluidIcons.clear();
        assertNull(TerminalFluidIcons.iconFor(counting));
        assertEquals(2, counting.iconCalls, "a texture reload must fetch the icon again");

        ThrowingFluid throwing = new ThrowingFluid("throwing");
        assertNull(TerminalFluidIcons.iconFor(throwing));
        assertEquals(1, throwing.iconCalls);
        assertNull(TerminalFluidIcons.iconFor(null));
        TerminalFluidIcons.clear();
    }

    @Test
    void clientStateAcceptsNewerSequencesAndClears() {
        TerminalFluidClientState.clearAll();
        byte[] empty = TerminalFluidCodec.encode(Collections.<TerminalFluidAmount>emptyList());
        TerminalFluidClientState.accept(new TerminalFluidListMessage(1, 2, 3, 1, false, empty));
        assertTrue(
            TerminalFluidClientState.list(1, 2, 3)
                .isEmpty());
        assertTrue(
            TerminalFluidClientState.rows(1, 2, 3)
                .isEmpty());
        assertFalse(TerminalFluidClientState.isLimitReached(1, 2, 3));

        TerminalFluidClientState.accept(new TerminalFluidListMessage(1, 2, 3, 2, true, empty));
        assertTrue(TerminalFluidClientState.isLimitReached(1, 2, 3));
        // Stale sequence is ignored.
        TerminalFluidClientState.accept(new TerminalFluidListMessage(1, 2, 3, 1, false, empty));
        assertTrue(TerminalFluidClientState.isLimitReached(1, 2, 3));
        // Invalid data is ignored without throwing.
        TerminalFluidClientState.accept(new TerminalFluidListMessage(1, 2, 3, 9, false, new byte[] { 1, 2 }));
        assertTrue(TerminalFluidClientState.isLimitReached(1, 2, 3));
        TerminalFluidClientState.clear(1, 2, 3);
        assertTrue(
            TerminalFluidClientState.list(1, 2, 3)
                .isEmpty());
        assertFalse(TerminalFluidClientState.isLimitReached(1, 2, 3));
    }

    @Test
    void fluidLanguageTextsExistInEnglishAndPortuguese() throws Exception {
        List<String> keys = Arrays.asList(
            "scc.gui.terminal.fluid.tip",
            "scc.gui.terminal.fluid.tank",
            "scc.gui.terminal.fluid.order",
            "scc.gui.terminal.fluid.empty",
            "scc.msg.fluid.handfull",
            "scc.msg.fluid.nobucket",
            "scc.msg.fluid.noempty",
            "scc.msg.fluid.noroom",
            "scc.msg.fluid.notank",
            "scc.msg.fluid.ordered",
            "scc.msg.fluid.toolittle");
        Map<String, String> english = load("assets/scc_unofficial/terminal_fluid/lang/en_US.lang");
        Map<String, String> portuguese = load("assets/scc_unofficial/terminal_fluid/lang/pt_BR.lang");
        for (String key : keys) {
            assertNotNull(english.get(key), "missing en_US " + key);
            assertNotNull(portuguese.get(key), "missing pt_BR " + key);
            assertFalse(
                english.get(key)
                    .trim()
                    .isEmpty());
            assertFalse(
                portuguese.get(key)
                    .trim()
                    .isEmpty());
            assertEquals(
                placeholders(english.get(key)),
                placeholders(portuguese.get(key)),
                "placeholder count for " + key);
        }
        assertEquals(english.keySet(), portuguese.keySet());
    }

    private static int placeholders(String text) {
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
        ClassLoader loader = TerminalFluidClientFormatTest.class.getClassLoader();
        InputStream stream = loader.getResourceAsStream(resource);
        assertNotNull(stream, "missing resource " + resource);
        try {
            byte[] buffer = new byte[4096];
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            int read;
            while ((read = stream.read(buffer)) >= 0) {
                out.write(buffer, 0, read);
            }
            String text = new String(out.toByteArray(), StandardCharsets.UTF_8);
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

    private static final class CountingFluid extends Fluid {

        int iconCalls;

        CountingFluid(String name) {
            super(name);
        }

        @Override
        public IIcon getStillIcon() {
            iconCalls++;
            return null;
        }
    }

    private static final class ThrowingFluid extends Fluid {

        int iconCalls;

        ThrowingFluid(String name) {
            super(name);
        }

        @Override
        public IIcon getStillIcon() {
            iconCalls++;
            throw new IllegalStateException("broken icon");
        }
    }

    @Test
    void clientDrawerUsesTheOriginalFallbackColour() {
        assertEquals(
            -12882016,
            io.github.miguelsilvaporto.sccport.terminal.fluid.client.TerminalFluidDrawer.FLUID_FALLBACK);
        assertEquals(
            0x40000000,
            io.github.miguelsilvaporto.sccport.terminal.fluid.client.TerminalFluidDrawer.BORDER_COLOR);
    }

    @Test
    void drawingClassesAreInTheClientSubPackage() {
        assertTrue(
            TerminalFluidFormat.class.getPackage()
                .getName()
                .endsWith(".terminal.fluid.client"));
        assertTrue(
            io.github.miguelsilvaporto.sccport.terminal.fluid.client.TerminalFluidDrawer.class.getPackage()
                .getName()
                .endsWith(".terminal.fluid.client"));
        assertTrue(
            TerminalFluidIcons.class.getPackage()
                .getName()
                .endsWith(".terminal.fluid.client"));
    }
}
