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
        assertTrue(
            preferences.getSearchHistory()
                .isEmpty());
        assertTrue(
            preferences.getPinnedItems()
                .isEmpty());
        assertFalse(preferences.isWindowPinned("GuiTerminal"));
        assertEquals(0, preferences.getWindowOffset("GuiTerminal")[0]);
        assertEquals(0, preferences.getWindowOffset("GuiTerminal")[1]);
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
    void savesSearchHistoryPinnedItemsAndWindowPositionBetweenRestarts(@TempDir Path directory) {
        Path file = directory.resolve("config/scc_unofficial-client.properties");
        TerminalPreferences preferences = new TerminalPreferences();
        preferences.setSearchHistory(Arrays.asList("iron block", "gold, ingot", "busca \u00e7\u00e3o", "iron block"));
        List<String> pins = new ArrayList<String>();
        for (int i = 0; i < 20; i++) {
            pins.add(
                "encoded-item-key-" + i
                    + "-"
                    + "012345678901234567890123456789012345678901234567890123456789012345678901234567890");
        }
        preferences.setPinnedItems(pins);
        preferences.setWindowOffset("GuiTerminal", -12, 34);
        preferences.setWindowPinned("GuiTerminal", true);
        preferences.setWindowGuiScale("GuiTerminal", 2);
        preferences.setWindowOffset("StorageConnector", 5, -6);
        preferences.setWindowPinned("StorageConnector", true);

        assertTrue(preferences.save(file));
        TerminalPreferences loaded = new TerminalPreferences();
        assertTrue(loaded.load(file));
        List<String> history = loaded.getSearchHistory();
        assertEquals(Arrays.asList("iron block", "gold, ingot", "busca \u00e7\u00e3o"), history);
        List<String> loadedPins = loaded.getPinnedItems();
        assertEquals(18, loadedPins.size());
        assertEquals(pins.get(0), loadedPins.get(0));
        assertEquals(pins.get(17), loadedPins.get(17));
        assertTrue(
            loadedPins.get(0)
                .length() > 64,
            "long encoded item keys survive");
        assertTrue(loaded.isWindowPinned("GuiTerminal"));
        assertEquals(-12, loaded.getWindowOffset("GuiTerminal")[0]);
        assertEquals(34, loaded.getWindowOffset("GuiTerminal")[1]);
        assertEquals(2, loaded.getWindowGuiScale("GuiTerminal"));
        assertEquals(0, loaded.getWindowGuiScale("Other"));
        assertTrue(loaded.isWindowPinned("StorageConnector"));
        assertEquals(5, loaded.getWindowOffset("StorageConnector")[0]);
        assertEquals(-6, loaded.getWindowOffset("StorageConnector")[1]);

        loaded.resetWindow("GuiTerminal");
        assertFalse(loaded.isWindowPinned("GuiTerminal"));
        assertEquals(0, loaded.getWindowOffset("GuiTerminal")[0]);
        assertEquals(0, loaded.getWindowOffset("GuiTerminal")[1]);
        assertEquals(0, loaded.getWindowGuiScale("GuiTerminal"));
        assertTrue(loaded.isWindowPinned("StorageConnector"), "reset is per window");
        assertTrue(loaded.save(file));
        TerminalPreferences afterReset = new TerminalPreferences();
        assertTrue(afterReset.load(file));
        assertFalse(afterReset.isWindowPinned("GuiTerminal"));
        assertEquals(0, afterReset.getWindowGuiScale("GuiTerminal"));
        assertTrue(afterReset.isWindowPinned("StorageConnector"));
        assertEquals(0, preferences.getWindowGuiScale(null));
        assertEquals(0, preferences.getWindowGuiScale(""));
        preferences.setWindowGuiScale("GuiTerminal", 0);
        assertEquals(0, preferences.getWindowGuiScale("GuiTerminal"));
        preferences.setWindowGuiScale("GuiTerminal", -4);
        assertEquals(0, preferences.getWindowGuiScale("GuiTerminal"));
        preferences.setWindowGuiScale("GuiTerminal", 3);
        preferences.setWindowGuiScale("Other", 4);
        assertEquals(3, preferences.getWindowGuiScale("GuiTerminal"));
        assertEquals(4, preferences.getWindowGuiScale("Other"));
    }

    @Test
    void historyWindowAndPinDefaultsRecoverFromBrokenValues(@TempDir Path directory) throws IOException {
        Path file = directory.resolve("broken-extra.properties");
        Files.write(
            file,
            ("searchHistory=@@not-base64@@,aGVsbG8\n" + "pinnedItems=one,,two,one\n"
                + "windowPos=GuiTerminal:notx,1;Other:4,5;Broken\n"
                + "windowPinned=GuiTerminal,GuiTerminal\n"
                + "windowGui=GuiTerminal:2;Other:many;Zero:0;Broken:;:-1\n").getBytes(StandardCharsets.UTF_8));
        TerminalPreferences preferences = new TerminalPreferences();
        assertTrue(preferences.load(file));
        assertEquals(2, preferences.getWindowGuiScale("GuiTerminal"));
        assertEquals(0, preferences.getWindowGuiScale("Other"));
        assertEquals(0, preferences.getWindowGuiScale("Zero"));
        assertEquals(0, preferences.getWindowGuiScale("Broken"));
        assertEquals(Arrays.asList("hello"), preferences.getSearchHistory());
        assertEquals(Arrays.asList("one", "two"), preferences.getPinnedItems());
        assertEquals(0, preferences.getWindowOffset("GuiTerminal")[0]);
        assertEquals(0, preferences.getWindowOffset("GuiTerminal")[1]);
        assertEquals(4, preferences.getWindowOffset("Other")[0]);
        assertEquals(5, preferences.getWindowOffset("Other")[1]);
        assertTrue(preferences.isWindowPinned("GuiTerminal"));
        preferences.setWindowOffset("Other", 0, 0);
        assertEquals(2, preferences.getWindowGuiScale("GuiTerminal"));
        assertEquals(0, preferences.getWindowGuiScale("Other"));
        assertEquals(0, preferences.getWindowOffset("Other")[0]);
        assertEquals(0, preferences.getWindowOffset("Other")[1]);
        preferences.setSearchHistory(null);
        assertTrue(
            preferences.getSearchHistory()
                .isEmpty());
        preferences.setPinnedItems(null);
        assertTrue(
            preferences.getPinnedItems()
                .isEmpty());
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

    @Test
    void jobToastAndNoticeLevelDefaultPersistAndSanitize(@TempDir Path directory) {
        Path file = directory.resolve("config/scc_unofficial-client.properties");
        TerminalPreferences preferences = new TerminalPreferences();
        assertTrue(preferences.isJobToast());
        assertEquals("all", preferences.getAutocraftNotices());
        preferences.setJobToast(false);
        preferences.setAutocraftNotices("errors");
        assertTrue(preferences.save(file));

        TerminalPreferences loaded = new TerminalPreferences();
        assertTrue(loaded.load(file));
        assertFalse(loaded.isJobToast());
        assertEquals("errors", loaded.getAutocraftNotices());
        loaded.setAutocraftNotices("bogus");
        assertEquals("all", loaded.getAutocraftNotices());
        loaded.setAutocraftNotices("off");
        assertEquals("off", loaded.getAutocraftNotices());
        assertFalse(loaded.load(directory.resolve("missing.properties")));
        assertTrue(loaded.isJobToast());
        assertEquals("all", loaded.getAutocraftNotices());
    }
}
