package io.github.miguelsilvaporto.sccport.order.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.miguelsilvaporto.sccport.terminal.TerminalPreferences;

class OrderPreferencesTest {

    @Test
    void craftableToggleDefaultsOnAndPersistsBetweenRestarts(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("config/scc_unofficial-client.properties");
        TerminalPreferences defaults = new TerminalPreferences();
        assertTrue(defaults.isShowCraftable());
        assertFalse(defaults.load(directory.resolve("missing.properties")));
        assertTrue(defaults.isShowCraftable());

        TerminalPreferences preferences = new TerminalPreferences();
        preferences.setShowCraftable(false);
        assertTrue(preferences.save(file));
        String saved = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        assertTrue(saved.contains("showCraftable=false"));

        TerminalPreferences loaded = new TerminalPreferences();
        assertTrue(loaded.load(file));
        assertFalse(loaded.isShowCraftable());

        loaded.setShowCraftable(true);
        assertTrue(loaded.save(file));
        TerminalPreferences again = new TerminalPreferences();
        assertTrue(again.load(file));
        assertTrue(again.isShowCraftable());

        Files.createDirectories(file.getParent());
        Files.write(file, "sounds=true\n".getBytes(StandardCharsets.UTF_8));
        TerminalPreferences legacy = new TerminalPreferences();
        assertTrue(legacy.load(file));
        assertTrue(legacy.isShowCraftable(), "older config files without the toggle keep craftables shown");
    }

    @Test
    void onlyAvailableToggleDefaultsOnAndPersistsBetweenRestarts(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("config/scc_unofficial-client.properties");
        TerminalPreferences defaults = new TerminalPreferences();
        assertTrue(defaults.isOnlyAvailableCraftable());
        assertTrue(
            defaults.getPinnedBar()
                .contains("available"));

        TerminalPreferences preferences = new TerminalPreferences();
        preferences.setOnlyAvailableCraftable(false);
        assertTrue(preferences.save(file));
        String saved = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        assertTrue(saved.contains("onlyAvailableCraftable=false"));

        TerminalPreferences loaded = new TerminalPreferences();
        assertTrue(loaded.load(file));
        assertFalse(loaded.isOnlyAvailableCraftable());

        Files.createDirectories(file.getParent());
        Files.write(file, "showCraftable=true\n".getBytes(StandardCharsets.UTF_8));
        TerminalPreferences legacy = new TerminalPreferences();
        assertTrue(legacy.load(file));
        assertTrue(legacy.isOnlyAvailableCraftable(), "older config files keep the available filter on");
    }
}
