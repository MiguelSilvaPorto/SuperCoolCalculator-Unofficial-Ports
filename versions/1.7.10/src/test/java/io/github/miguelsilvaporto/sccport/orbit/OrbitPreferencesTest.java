package io.github.miguelsilvaporto.sccport.orbit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.miguelsilvaporto.sccport.terminal.TerminalPreferences;

class OrbitPreferencesTest {

    @TempDir
    Path folder;

    @Test
    void defaultsMatchTheOriginalClientConfig() {
        TerminalPreferences preferences = new TerminalPreferences();
        assertFalse(preferences.isOrbitHideFromOthers());
        assertEquals("third", preferences.getOrbitOwn());
        assertEquals("constellation", preferences.getOrbitStyle());
        assertEquals("normal", preferences.getOrbitSize());
        assertTrue(preferences.isOrbitTrail());
        assertTrue(preferences.isLittleStarGlow());
    }

    @Test
    void invalidChoicesFallBackToTheDefaults() {
        TerminalPreferences preferences = new TerminalPreferences();
        preferences.setOrbitOwn("fourth");
        assertEquals("third", preferences.getOrbitOwn());
        preferences.setOrbitStyle("spiral");
        assertEquals("constellation", preferences.getOrbitStyle());
        preferences.setOrbitSize("huge");
        assertEquals("normal", preferences.getOrbitSize());
        preferences.setOrbitOwn("never");
        preferences.setOrbitStyle("halo");
        preferences.setOrbitSize("large");
        assertEquals("never", preferences.getOrbitOwn());
        assertEquals("halo", preferences.getOrbitStyle());
        assertEquals("large", preferences.getOrbitSize());
        assertEquals("third", TerminalPreferences.sanitizeOrbitOwn(null));
        assertEquals("constellation", TerminalPreferences.sanitizeOrbitStyle(null));
        assertEquals("normal", TerminalPreferences.sanitizeOrbitSize(null));
    }

    @Test
    void saveAndLoadRoundTripTheOrbitChoices() throws Exception {
        Path file = folder.resolve("client.properties");
        TerminalPreferences preferences = new TerminalPreferences();
        preferences.setOrbitHideFromOthers(true);
        preferences.setOrbitOwn("always");
        preferences.setOrbitStyle("classic");
        preferences.setOrbitSize("small");
        preferences.setOrbitTrail(false);
        preferences.setLittleStarGlow(false);
        assertTrue(preferences.save(file));
        assertTrue(Files.isRegularFile(file));

        TerminalPreferences loaded = new TerminalPreferences();
        assertTrue(loaded.load(file));
        assertTrue(loaded.isOrbitHideFromOthers());
        assertEquals("always", loaded.getOrbitOwn());
        assertEquals("classic", loaded.getOrbitStyle());
        assertEquals("small", loaded.getOrbitSize());
        assertFalse(loaded.isOrbitTrail());
        assertFalse(loaded.isLittleStarGlow());

        Files.write(
            file,
            "orbitOwn=fourth\norbitStyle=spiral\norbitSize=huge\norbitTrail=maybe\n".getBytes(StandardCharsets.UTF_8));
        TerminalPreferences broken = new TerminalPreferences();
        assertTrue(broken.load(file));
        assertEquals("third", broken.getOrbitOwn());
        assertEquals("constellation", broken.getOrbitStyle());
        assertEquals("normal", broken.getOrbitSize());
        assertTrue(broken.isOrbitTrail());
        assertFalse(broken.isOrbitHideFromOthers());
        assertTrue(broken.isLittleStarGlow());
    }

    @Test
    void loadResetsPreviousInstanceValuesToDefaultsWhenFileIsMissing() {
        TerminalPreferences preferences = new TerminalPreferences();
        preferences.setOrbitHideFromOthers(true);
        preferences.setOrbitOwn("never");
        preferences.setOrbitStyle("halo");
        preferences.setOrbitSize("large");
        preferences.setOrbitTrail(false);
        preferences.setLittleStarGlow(false);
        assertFalse(preferences.load(folder.resolve("missing.properties")));
        assertFalse(preferences.isOrbitHideFromOthers());
        assertEquals("third", preferences.getOrbitOwn());
        assertEquals("constellation", preferences.getOrbitStyle());
        assertEquals("normal", preferences.getOrbitSize());
        assertTrue(preferences.isOrbitTrail());
        assertTrue(preferences.isLittleStarGlow());
    }
}
