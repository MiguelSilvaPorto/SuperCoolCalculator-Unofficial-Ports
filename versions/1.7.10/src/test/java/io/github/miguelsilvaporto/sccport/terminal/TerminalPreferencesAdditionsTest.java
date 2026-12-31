package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TerminalPreferencesAdditionsTest {

    @Test
    void recentRowCraftingRowsAndWirelessSwitchesHaveOriginalDefaults(@TempDir Path directory) {
        TerminalPreferences preferences = new TerminalPreferences();
        assertFalse(preferences.load(directory.resolve("missing.properties")));
        assertTrue(preferences.isRecentRow());
        assertEquals(3, preferences.getCraftingRows());
        assertTrue(preferences.isWirelessPick());
        assertTrue(preferences.isWirelessPickOrder());
        assertTrue(preferences.isPickKeepTools());
        assertEquals(0, preferences.hiddenCraftableCount());
    }

    @Test
    void hiddenCraftablesToggleDeduplicateAndPersist(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("config/scc_unofficial-client.properties");
        TerminalPreferences preferences = new TerminalPreferences();
        int revision = preferences.hiddenRevision();
        preferences.toggleHiddenCraftable("minecraft:stone");
        assertTrue(preferences.isHiddenCraftable("minecraft:stone"));
        assertEquals(revision + 1, preferences.hiddenRevision());
        preferences.toggleHiddenCraftable("minecraft:stone");
        assertFalse(preferences.isHiddenCraftable("minecraft:stone"));

        preferences.toggleHiddenCraftable(" scc_unofficial:cable ");
        preferences.toggleHiddenCraftable("bad id with spaces");
        preferences.toggleHiddenCraftable("bad!id");
        preferences.toggleHiddenCraftable(null);
        assertEquals(1, preferences.hiddenCraftableCount());
        assertTrue(preferences.isHiddenCraftable("scc_unofficial:cable"));
        preferences.toggleHiddenCraftable("scc_unofficial:cable");

        preferences.toggleHiddenCraftable("minecraft:stone");
        preferences.toggleHiddenCraftable("minecraft:dirt");
        assertTrue(preferences.save(file));
        java.util.Properties saved = new java.util.Properties();
        try (java.io.Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            saved.load(reader);
        }
        assertEquals("minecraft:stone,minecraft:dirt", saved.getProperty("hiddenCraftables"));

        TerminalPreferences loaded = new TerminalPreferences();
        loaded.toggleHiddenCraftable("old:value");
        assertTrue(loaded.load(file));
        assertEquals(2, loaded.hiddenCraftableCount());
        assertTrue(loaded.isHiddenCraftable("minecraft:stone"));
        assertTrue(loaded.isHiddenCraftable("minecraft:dirt"));

        loaded.unhideCraftable("minecraft:stone");
        assertFalse(loaded.isHiddenCraftable("minecraft:stone"));
        loaded.unhideCraftable("absent:item");
        assertEquals(1, loaded.hiddenCraftableCount());
        loaded.clearHiddenCraftables();
        assertEquals(0, loaded.hiddenCraftableCount());
    }

    @Test
    void brokenValuesFallBackToDefaultsAndListsAreBounded(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("broken.properties");
        Files.write(
            file,
            ("terminalRecentRow=maybe\ncraftingRows=7\nwirelessPick=?\nwirelessPickOrder=no\npickKeepTools=x\n"
                + "hiddenCraftables=ok,too many,also!bad,,,,dup,dup\n").getBytes(StandardCharsets.UTF_8));
        TerminalPreferences preferences = new TerminalPreferences();
        preferences.setRecentRow(false);
        preferences.setCraftingRows(8);
        preferences.setWirelessPick(false);
        preferences.setWirelessPickOrder(false);
        preferences.setPickKeepTools(false);
        assertTrue(preferences.load(file));
        assertTrue(preferences.isRecentRow());
        assertEquals(3, preferences.getCraftingRows());
        assertTrue(preferences.isWirelessPick());
        assertTrue(preferences.isWirelessPickOrder());
        assertTrue(preferences.isPickKeepTools());
        assertTrue(preferences.isHiddenCraftable("ok"));
        assertTrue(preferences.isHiddenCraftable("dup"));
        assertEquals(2, preferences.hiddenCraftableCount());
    }

    @Test
    void craftingLayoutButtonStepsThroughTheOriginalRowsAndWraps() {
        assertEquals(4, TerminalPreferences.nextCraftingRows(3, 20));
        assertEquals(6, TerminalPreferences.nextCraftingRows(5, 20));
        assertEquals(2, TerminalPreferences.nextCraftingRows(16, 20));
        assertEquals(2, TerminalPreferences.nextCraftingRows(7, 20));
        assertEquals(
            2,
            TerminalPreferences.nextCraftingRows(6, 5),
            "a row count too tall for the screen returns to the smallest");
        assertEquals(12, TerminalPreferences.nextCraftingRows(10, 12));
        assertEquals(2, TerminalPreferences.nextCraftingRows(12, 12));
    }

    @Test
    void craftingRowsAcceptsOnlyTheOriginalList(@TempDir Path directory) {
        TerminalPreferences preferences = new TerminalPreferences();
        for (int allowed : TerminalPreferences.CRAFTING_ROWS) {
            preferences.setCraftingRows(allowed);
            assertEquals(allowed, preferences.getCraftingRows());
        }
        preferences.setCraftingRows(7);
        assertEquals(16, preferences.getCraftingRows());
        preferences.setCraftingRows(1);
        assertEquals(16, preferences.getCraftingRows());
        preferences.setCraftingRows(6);
        assertEquals(6, preferences.getCraftingRows());
        Path file = directory.resolve("rows.properties");
        assertTrue(preferences.save(file));
        TerminalPreferences loaded = new TerminalPreferences();
        assertTrue(loaded.load(file));
        assertEquals(6, loaded.getCraftingRows());
    }
}
