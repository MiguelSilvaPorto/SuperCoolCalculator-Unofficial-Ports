package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TerminalPreferencesTest {

    @Test
    void defaultsMatchTheOriginalTerminal(@TempDir Path directory) {
        TerminalPreferences preferences = new TerminalPreferences();
        assertTrue(preferences.isWindowFade());
        assertTrue(preferences.isSounds());
        assertFalse(preferences.load(directory.resolve("missing.properties")));
        assertEquals(TerminalSearch.SortMode.COUNT, preferences.getSortMode());
        assertEquals(TerminalCategory.ALL, preferences.getCategory());
        assertEquals("", preferences.getFilterMod());
        assertFalse(preferences.isNeiSync());
        assertFalse(preferences.isRememberSearch());
        assertTrue(preferences.isWindowFade());
        assertTrue(preferences.isSounds());
        assertEquals("", preferences.getLastSearch());
        assertEquals(
            Arrays.asList("sort", "category", "craftable", "available", "jeisync", "jobs"),
            preferences.getPinnedBar());
    }

    @Test
    void savesAndRestoresEveryChoiceBetweenRestarts(@TempDir Path directory) {
        Path file = directory.resolve("config/scc_unofficial-client.properties");
        TerminalPreferences preferences = new TerminalPreferences();
        preferences.setSortMode(TerminalSearch.SortMode.RECENT);
        preferences.setCategory(TerminalCategory.MAGIC);
        preferences.setFilterMod("gregtech");
        preferences.setNeiSync(true);
        preferences.setRememberSearch(true);
        preferences.setWindowFade(false);
        preferences.setSounds(false);
        preferences.setLastSearch("iron block");
        preferences.togglePinned("sort");
        preferences.togglePinned("remember");

        assertTrue(preferences.save(file));
        assertTrue(Files.isRegularFile(file));

        TerminalPreferences loaded = new TerminalPreferences();
        assertTrue(loaded.load(file));
        assertEquals(TerminalSearch.SortMode.RECENT, loaded.getSortMode());
        assertEquals(TerminalCategory.MAGIC, loaded.getCategory());
        assertEquals("gregtech", loaded.getFilterMod());
        assertTrue(loaded.isNeiSync());
        assertTrue(loaded.isRememberSearch());
        assertFalse(loaded.isWindowFade());
        assertFalse(loaded.isSounds());
        assertEquals("iron block", loaded.getLastSearch());
        List<String> pinned = loaded.getPinnedBar();
        assertFalse(pinned.contains("sort"));
        assertTrue(pinned.contains("remember"));
    }

    @Test
    void brokenOrUnknownValuesFallBackAndInvalidFileKeepsDefaults(@TempDir Path directory) throws IOException {
        Path file = directory.resolve("broken.properties");
        Files.write(
            file,
            ("terminalSort=no-such-sort\nterminalCategory=no-such-category\nneiSearchSync=maybe\n"
                + "windowFade=maybe\nsounds=maybe\n").getBytes(StandardCharsets.UTF_8));
        TerminalPreferences preferences = new TerminalPreferences();
        preferences.setSortMode(TerminalSearch.SortMode.NAME);
        preferences.setCategory(TerminalCategory.FOOD);
        assertTrue(preferences.load(file));
        assertEquals(TerminalSearch.SortMode.COUNT, preferences.getSortMode());
        assertEquals(TerminalCategory.ALL, preferences.getCategory());
        assertFalse(preferences.isNeiSync());
        assertTrue(preferences.isWindowFade());
        assertTrue(preferences.isSounds());
        assertEquals("", preferences.getLastSearch());

        Path garbage = directory.resolve("garbage.properties");
        Files.write(garbage, new byte[] { 0x00, (byte) 0xFF, 0x10, 0x20 });
        TerminalPreferences fresh = new TerminalPreferences();
        fresh.setFilterMod("kept");
        assertFalse(fresh.load(garbage));
        assertEquals("", fresh.getFilterMod());
        assertEquals(TerminalCategory.ALL, fresh.getCategory());
    }

    @Test
    void togglePinAndQuerySanitizingWorkWithoutWritingPerKeystroke(@TempDir Path directory) throws IOException {
        Path file = directory.resolve("nokey.properties");
        TerminalPreferences preferences = new TerminalPreferences();
        preferences.setLastSearch("first");
        assertFalse(Files.exists(file));
        preferences.setLastSearch("second");
        preferences.setLastSearch("third");
        assertFalse(Files.exists(file), "changing the text must not write the file until saved");
        preferences.setLastSearch("line\nbreak");
        assertEquals("line break", preferences.getLastSearch());
        preferences.setLastSearch("0123456789012345678901234567890123456789012345678901234567890123456789");
        assertEquals(
            64,
            preferences.getLastSearch()
                .length());

        List<String> pinned = new ArrayList<String>(preferences.getPinnedBar());
        pinned.remove("category");
        preferences.setPinnedBar(pinned);
        assertFalse(
            preferences.getPinnedBar()
                .contains("category"));
        preferences.togglePinned("category");
        assertTrue(
            preferences.getPinnedBar()
                .contains("category"));
    }
}
