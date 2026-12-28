package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Module HUD of/position/FX preferences follow SccConfig defaults, validation and persistence. */
class TerminalModuleSettingsTest {

    @Test
    void defaultsAreHudOnBottomRightAndEffectsOn(@TempDir Path directory) {
        TerminalPreferences preferences = new TerminalPreferences();
        assertFalse(preferences.load(directory.resolve("missing.properties")));
        assertTrue(preferences.isModuleHud());
        assertEquals("bottom_right", preferences.getModuleHudPos());
        assertTrue(preferences.isModuleFx());
    }

    @Test
    void savesAndRestoresTheThreeModuleChoices(@TempDir Path directory) {
        Path file = directory.resolve("config/scc_unofficial-client.properties");
        TerminalPreferences preferences = new TerminalPreferences();
        preferences.setModuleHud(false);
        preferences.setModuleHudPos("top_left");
        preferences.setModuleFx(false);
        assertTrue(preferences.save(file));

        TerminalPreferences loaded = new TerminalPreferences();
        loaded.setModuleHud(true);
        loaded.setModuleHudPos("bottom_right");
        loaded.setModuleFx(true);
        assertTrue(loaded.load(file));
        assertFalse(loaded.isModuleHud());
        assertEquals("top_left", loaded.getModuleHudPos());
        assertFalse(loaded.isModuleFx());
    }

    @Test
    void allFourCornersAreAcceptedAndAnythingElseFallsBackToBottomRight(@TempDir Path directory) {
        String[] corners = { "top_left", "top_right", "bottom_left", "bottom_right" };
        for (String corner : corners) {
            TerminalPreferences preferences = new TerminalPreferences();
            preferences.setModuleHudPos(corner);
            assertEquals(corner, preferences.getModuleHudPos());
            Path file = directory.resolve("corner.properties");
            assertTrue(preferences.save(file));
            TerminalPreferences loaded = new TerminalPreferences();
            loaded.setModuleHudPos("top_left");
            assertTrue(loaded.load(file));
            assertEquals(corner, loaded.getModuleHudPos());
        }
        TerminalPreferences preferences = new TerminalPreferences();
        preferences.setModuleHudPos("TOP_LEFT");
        assertEquals("bottom_right", preferences.getModuleHudPos());
        preferences.setModuleHudPos("left");
        assertEquals("bottom_right", preferences.getModuleHudPos());
        preferences.setModuleHudPos(null);
        assertEquals("bottom_right", preferences.getModuleHudPos());
        assertEquals("bottom_right", TerminalPreferences.sanitizeCorner("center"));
    }

    @Test
    void brokenValuesInFileFallBackToDefaults(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("broken-module.properties");
        Files.write(
            file,
            "moduleHud=maybe\nmoduleHudPos=somewhere_else\nmoduleFx=maybe\n".getBytes(StandardCharsets.UTF_8));
        TerminalPreferences preferences = new TerminalPreferences();
        preferences.setModuleHud(false);
        preferences.setModuleHudPos("top_right");
        preferences.setModuleFx(false);
        assertTrue(preferences.load(file));
        assertTrue(preferences.isModuleHud());
        assertEquals("bottom_right", preferences.getModuleHudPos());
        assertTrue(preferences.isModuleFx());
    }

    @Test
    void missingFileResetsModuleChoices(@TempDir Path directory) {
        TerminalPreferences preferences = new TerminalPreferences();
        preferences.setModuleHud(false);
        preferences.setModuleHudPos("top_right");
        preferences.setModuleFx(false);
        assertFalse(preferences.load(directory.resolve("absent.properties")));
        assertTrue(preferences.isModuleHud());
        assertEquals("bottom_right", preferences.getModuleHudPos());
        assertTrue(preferences.isModuleFx());
    }
}
