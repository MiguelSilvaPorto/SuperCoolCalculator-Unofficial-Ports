package io.github.miguelsilvaporto.sccport.terminal.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.SccPort;

class SccBasePartsTest {

    @Test
    void resizeGripIsTheOriginalThreeTwoPixelDots() {
        int[][] dots = io.github.miguelsilvaporto.sccport.terminal.TerminalLayout.gripDots(100, 200);
        assertEquals(3, dots.length);
        assertDot(dots[0], 104, 204);
        assertDot(dots[1], 104, 201);
        assertDot(dots[2], 101, 204);
    }

    @Test
    void buttonHoverClickTooltipAndInactiveStateWork() {
        final int[] clicks = new int[1];
        SccButton button = new SccButton("Filter", new Runnable() {

            @Override
            public void run() {
                clicks[0]++;
            }
        }).bounds(10, 20, 14, 15)
            .glyph("funnel")
            .describe("Filters", "No filter", "Tip");
        assertTrue(button.isOver(10, 20));
        assertTrue(button.isOver(23, 34));
        assertFalse(button.isOver(24, 20));
        assertEquals(
            3,
            button.tooltipLines()
                .size());
        assertTrue(button.click(11, 21));
        assertEquals(1, clicks[0]);
        button.active(false);
        assertFalse(button.click(11, 21));
        assertEquals(1, clicks[0]);
    }

    @Test
    void soundResourcesExistWithTheOriginalNames() throws Exception {
        assertEquals(SccPort.MODID, SccSounds.UI_CLICK.getResourceDomain());
        assertEquals("ui_click", SccSounds.UI_CLICK.getResourcePath());
        assertEquals("terminal_open", SccSounds.TERMINAL_OPEN.getResourcePath());
        assertEquals("terminal_close", SccSounds.TERMINAL_CLOSE.getResourcePath());
        assertEquals("item_stored", SccSounds.ITEM_STORED.getResourcePath());
        assertEquals("item_taken", SccSounds.ITEM_TAKEN.getResourcePath());
        ClassLoader loader = SccSounds.class.getClassLoader();
        assertTrue(hasResource(loader, "assets/scc_unofficial/sounds/ui_click.ogg"));
        assertTrue(hasResource(loader, "assets/scc_unofficial/sounds/terminal_open.ogg"));
        assertTrue(hasResource(loader, "assets/scc_unofficial/sounds/terminal_close.ogg"));
        assertTrue(hasResource(loader, "assets/scc_unofficial/sounds/item_stored.ogg"));
        assertTrue(hasResource(loader, "assets/scc_unofficial/sounds/item_taken.ogg"));
        InputStream sounds = loader.getResourceAsStream("assets/scc_unofficial/sounds.json");
        assertTrue(sounds != null, "sounds.json must be present");
        String json = new String(readAll(sounds), java.nio.charset.StandardCharsets.UTF_8);
        sounds.close();
        assertTrue(json.contains("\"item_stored\""));
        assertTrue(json.contains("\"item_taken\""));
        assertTrue(json.contains("subtitles.scc.item_stored"));
        assertTrue(json.contains("subtitles.scc.item_taken"));
    }

    @Test
    void titleShrinksDownToSeventyPercentBeforeEllipsis() {
        assertEquals(1.0F, io.github.miguelsilvaporto.sccport.terminal.TerminalLayout.titleScale(160, 160));
        assertEquals(1.0F, io.github.miguelsilvaporto.sccport.terminal.TerminalLayout.titleScale(160, 120));
        assertEquals(100.0F / 120.0F, io.github.miguelsilvaporto.sccport.terminal.TerminalLayout.titleScale(100, 120));
        assertEquals(0.75F, io.github.miguelsilvaporto.sccport.terminal.TerminalLayout.titleScale(100, 200));
        assertEquals(0.75F, io.github.miguelsilvaporto.sccport.terminal.TerminalLayout.titleScale(100, 1000));
        assertEquals(133, io.github.miguelsilvaporto.sccport.terminal.TerminalLayout.titleTrimWidth(100, 0.75F));
        assertEquals(100, io.github.miguelsilvaporto.sccport.terminal.TerminalLayout.titleTrimWidth(100, 0.0F));
        assertEquals(0.75F, io.github.miguelsilvaporto.sccport.terminal.TerminalLayout.titleScale(0, 20));
    }

    @Test
    void windowPinGlyphAndSoundGateRulesArePresent() {
        assertTrue(SccGui.hasGlyph("pin_big"));
        assertEquals(13, SccGui.glyphWidth("pin_big"));
        assertTrue(
            SccSoundGate.shouldSilence(new net.minecraft.util.ResourceLocation(SccPort.MODID, "item_taken"), false));
        assertTrue(
            SccSoundGate.shouldSilence(new net.minecraft.util.ResourceLocation(SccPort.MODID, "ui_click"), false));
        assertFalse(
            SccSoundGate.shouldSilence(new net.minecraft.util.ResourceLocation(SccPort.MODID, "item_taken"), true));
        assertFalse(
            SccSoundGate.shouldSilence(new net.minecraft.util.ResourceLocation("minecraft", "random.click"), false));
        assertFalse(SccSoundGate.shouldSilence(null, false));
    }

    private static byte[] readAll(InputStream stream) throws Exception {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[1024];
        int read;
        while ((read = stream.read(buffer)) >= 0) {
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    private static void assertDot(int[] dot, int x, int y) {
        assertEquals(x, dot[0]);
        assertEquals(y, dot[1]);
    }

    private static boolean hasResource(ClassLoader loader, String path) {
        InputStream stream = loader.getResourceAsStream(path);
        if (stream == null) {
            return false;
        }
        try {
            stream.close();
        } catch (Exception ignored) {
            // Closing a test resource stream cannot fail meaningfully.
        }
        return true;
    }
}
