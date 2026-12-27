package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Star animation and upgrade particle choices in scc_unofficial-client.properties. */
class TerminalSparkPreferencesTest {

    @Test
    void defaultsMatchTheOriginalStarAndUpgradeSettings() {
        TerminalPreferences preferences = new TerminalPreferences();
        assertTrue(preferences.isStarAnimations());
        assertEquals("reduced", preferences.getUpgradeParticles());
    }

    @Test
    void savesAndRestoresStarAndUpgradeParticles(@TempDir Path directory) {
        Path file = directory.resolve("client.properties");
        TerminalPreferences preferences = new TerminalPreferences();
        preferences.setStarAnimations(false);
        preferences.setUpgradeParticles("full");
        assertTrue(preferences.save(file));

        TerminalPreferences loaded = new TerminalPreferences();
        assertTrue(loaded.load(file));
        assertFalse(loaded.isStarAnimations());
        assertEquals("full", loaded.getUpgradeParticles());

        loaded.setUpgradeParticles("off");
        assertTrue(loaded.save(file));
        TerminalPreferences again = new TerminalPreferences();
        assertTrue(again.load(file));
        assertEquals("off", again.getUpgradeParticles());
    }

    @Test
    void unknownUpgradeParticleValuesFallBackToReducedAndMissingKeysToDefaults(@TempDir Path directory)
        throws IOException {
        Path file = directory.resolve("client.properties");
        Files.write(file, "starAnimations=notabool\nupgradeParticles=extreme\n".getBytes(StandardCharsets.UTF_8));
        TerminalPreferences loaded = new TerminalPreferences();
        loaded.setStarAnimations(false);
        loaded.setUpgradeParticles("full");
        assertTrue(loaded.load(file));
        assertTrue(loaded.isStarAnimations());
        assertEquals("reduced", loaded.getUpgradeParticles());

        Path empty = directory.resolve("empty.properties");
        Files.write(empty, new byte[0]);
        TerminalPreferences defaults = new TerminalPreferences();
        defaults.setStarAnimations(false);
        defaults.setUpgradeParticles("off");
        assertTrue(defaults.load(empty));
        assertTrue(defaults.isStarAnimations());
        assertEquals("reduced", defaults.getUpgradeParticles());

        loaded.setUpgradeParticles("anything");
        assertEquals("reduced", loaded.getUpgradeParticles());
        loaded.setUpgradeParticles(null);
        assertEquals("reduced", loaded.getUpgradeParticles());
    }
}
