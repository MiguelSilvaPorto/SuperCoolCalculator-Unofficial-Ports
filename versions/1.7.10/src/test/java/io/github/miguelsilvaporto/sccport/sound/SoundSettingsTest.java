package io.github.miguelsilvaporto.sccport.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.miguelsilvaporto.sccport.terminal.TerminalPreferences;

/** Sound settings added for the original's sound behaviour keep their defaults and persist. */
class SoundSettingsTest {

    @Test
    void defaultsMatchTheOriginalConfig(@TempDir Path directory) {
        TerminalPreferences preferences = new TerminalPreferences();
        assertTrue(preferences.isSounds());
        assertFalse(preferences.isNetworkHum(), "original networkHum default is false");
        assertTrue(preferences.isJobSound());
        assertEquals(0.6F, preferences.getJobSoundVolume(), 1.0E-6F);
        assertTrue(preferences.isGearChargeWarning());
        assertTrue(preferences.isStarSounds());
        assertFalse(preferences.isMuted("terminal_open"));
        assertFalse(preferences.load(directory.resolve("missing.properties")));
        assertFalse(preferences.isNetworkHum());
        assertEquals(0.6F, preferences.getJobSoundVolume(), 1.0E-6F);
    }

    @Test
    void everySoundSettingSurvivesSaveAndLoad(@TempDir Path directory) {
        Path file = directory.resolve("config/scc_unofficial-client.properties");
        TerminalPreferences preferences = new TerminalPreferences();
        preferences.setNetworkHum(true);
        preferences.setJobSound(false);
        preferences.setJobSoundVolume(0.35F);
        preferences.setGearChargeWarning(false);
        preferences.setStarSounds(false);
        preferences.setMuted("terminal_open", true);
        preferences.setMuted("network_hum", true);
        assertTrue(preferences.save(file));

        TerminalPreferences loaded = new TerminalPreferences();
        assertTrue(loaded.load(file));
        assertTrue(loaded.isNetworkHum());
        assertFalse(loaded.isJobSound());
        assertEquals(0.35F, loaded.getJobSoundVolume(), 1.0E-6F);
        assertFalse(loaded.isGearChargeWarning());
        assertFalse(loaded.isStarSounds());
        assertTrue(loaded.isMuted("terminal_open"));
        assertTrue(loaded.isMuted("network_hum"));
        assertFalse(loaded.isMuted("ui_click"));

        loaded.setMuted("terminal_open", false);
        assertFalse(loaded.isMuted("terminal_open"));
        loaded.setJobSoundVolume(4.0F);
        assertEquals(1.0F, loaded.getJobSoundVolume(), 1.0E-6F);
        loaded.setJobSoundVolume(-1.0F);
        assertEquals(0.0F, loaded.getJobSoundVolume(), 1.0E-6F);
    }

    @Test
    void brokenSoundSettingsFallBackToDefaults(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("broken.properties");
        Files.write(
            file,
            ("networkHum=maybe\njobSound=nope\njobSoundVolume=not-a-number\ngearChargeWarning=1\n"
                + "starSounds=?\nmutedSounds=ok,,bad name,ok\n").getBytes(StandardCharsets.UTF_8));
        TerminalPreferences preferences = new TerminalPreferences();
        assertTrue(preferences.load(file));
        assertFalse(preferences.isNetworkHum());
        assertTrue(preferences.isJobSound());
        assertEquals(0.6F, preferences.getJobSoundVolume(), 1.0E-6F);
        assertTrue(preferences.isGearChargeWarning());
        assertTrue(preferences.isStarSounds());
        assertTrue(preferences.isMuted("ok"));
        assertFalse(preferences.isMuted("bad name"));
    }
}
