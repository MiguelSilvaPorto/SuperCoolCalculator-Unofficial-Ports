package io.github.miguelsilvaporto.sccport.terminal;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;

/** Client-side choices of the terminal, stored in the client config folder. */
public final class TerminalPreferences {

    public static final int MAX_QUERY_LENGTH = 64;

    private static final String KEY_SORT = "terminalSort";
    private static final String KEY_CATEGORY = "terminalCategory";
    private static final String KEY_FILTER_MOD = "terminalFilterMod";
    private static final String KEY_NEI_SYNC = "neiSearchSync";
    private static final String KEY_REMEMBER_SEARCH = "rememberSearch";
    private static final String KEY_LAST_SEARCH = "lastSearch";
    private static final String KEY_PINNED_BAR = "terminalBar";
    private static final String KEY_WINDOW_FADE = "windowFade";
    private static final String KEY_SOUNDS = "sounds";

    private TerminalSearch.SortMode sortMode = TerminalSearch.SortMode.COUNT;
    private TerminalCategory category = TerminalCategory.ALL;
    private String filterMod = "";
    private boolean neiSync;
    private boolean rememberSearch;
    private String lastSearch = "";
    private List<String> pinnedBar;
    private boolean windowFade = true;
    private boolean sounds = true;

    /** Default bar of the original 1.7.3 terminal. */
    public static List<String> defaultPinnedBar() {
        return new ArrayList<String>(Arrays.asList("sort", "category", "craftable", "available", "jeisync", "jobs"));
    }

    public TerminalSearch.SortMode getSortMode() {
        return sortMode;
    }

    public void setSortMode(TerminalSearch.SortMode sortMode) {
        this.sortMode = sortMode == null ? TerminalSearch.SortMode.COUNT : sortMode;
    }

    public TerminalCategory getCategory() {
        return category;
    }

    public void setCategory(TerminalCategory category) {
        this.category = category == null ? TerminalCategory.ALL : category;
    }

    public String getFilterMod() {
        return filterMod;
    }

    public void setFilterMod(String filterMod) {
        this.filterMod = filterMod == null ? "" : filterMod;
    }

    public boolean isNeiSync() {
        return neiSync;
    }

    public void setNeiSync(boolean neiSync) {
        this.neiSync = neiSync;
    }

    public boolean isRememberSearch() {
        return rememberSearch;
    }

    public void setRememberSearch(boolean rememberSearch) {
        this.rememberSearch = rememberSearch;
    }

    public String getLastSearch() {
        return lastSearch;
    }

    public void setLastSearch(String lastSearch) {
        this.lastSearch = TerminalSearchInput.sanitize(lastSearch, MAX_QUERY_LENGTH);
    }

    /** Whether windows and their rails play the 160 ms opening fade and 420 ms sweep. */
    public boolean isWindowFade() {
        return windowFade;
    }

    public void setWindowFade(boolean windowFade) {
        this.windowFade = windowFade;
    }

    /** Whether SCC interface sounds (buttons, opening and closing) are played. */
    public boolean isSounds() {
        return sounds;
    }

    public void setSounds(boolean sounds) {
        this.sounds = sounds;
    }

    /** Pinned button ids in their resolved order; the default is used until it is changed. */
    public List<String> getPinnedBar() {
        return pinnedBar == null ? defaultPinnedBar() : new ArrayList<String>(pinnedBar);
    }

    public void setPinnedBar(List<String> pinnedBar) {
        this.pinnedBar = pinnedBar == null ? null : new ArrayList<String>(pinnedBar);
    }

    /** Adds an id to the pinned list, or removes it when already pinned. */
    public void togglePinned(String id) {
        if (id == null || id.isEmpty()) {
            return;
        }
        List<String> list = pinnedBar == null ? defaultPinnedBar() : new ArrayList<String>(pinnedBar);
        if (!list.remove(id)) {
            list.add(id);
        }
        pinnedBar = list;
    }

    /** Loads the file over the defaults. Missing or broken files keep the defaults. */
    public boolean load(Path path) {
        if (path == null) {
            return false;
        }
        resetToDefaults();
        if (!Files.isRegularFile(path)) {
            return false;
        }
        Properties properties = new Properties();
        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (IOException | RuntimeException e) {
            resetToDefaults();
            return false;
        }
        TerminalSearch.SortMode loadedSort = TerminalSearch.SortMode.byKey(properties.getProperty(KEY_SORT));
        sortMode = loadedSort == null ? TerminalSearch.SortMode.COUNT : loadedSort;
        TerminalCategory loadedCategory = TerminalCategory.byId(properties.getProperty(KEY_CATEGORY));
        category = loadedCategory == null ? TerminalCategory.ALL : loadedCategory;
        filterMod = clean(properties.getProperty(KEY_FILTER_MOD));
        neiSync = readBoolean(properties, KEY_NEI_SYNC, false);
        rememberSearch = readBoolean(properties, KEY_REMEMBER_SEARCH, false);
        lastSearch = TerminalSearchInput.sanitize(properties.getProperty(KEY_LAST_SEARCH), MAX_QUERY_LENGTH);
        windowFade = readBoolean(properties, KEY_WINDOW_FADE, true);
        sounds = readBoolean(properties, KEY_SOUNDS, true);
        String pinned = properties.getProperty(KEY_PINNED_BAR);
        if (pinned == null) {
            pinnedBar = null;
        } else {
            pinnedBar = new ArrayList<String>();
            for (String id : pinned.split(",")) {
                String trimmed = id.trim();
                if (!trimmed.isEmpty()) {
                    pinnedBar.add(trimmed);
                }
            }
        }
        return true;
    }

    /** Writes the choices atomically when the folder can be created. */
    public boolean save(Path path) {
        if (path == null) {
            return false;
        }
        Properties properties = new Properties();
        properties.setProperty(KEY_SORT, sortMode.key());
        properties.setProperty(KEY_CATEGORY, category.id());
        properties.setProperty(KEY_FILTER_MOD, filterMod);
        properties.setProperty(KEY_NEI_SYNC, Boolean.toString(neiSync));
        properties.setProperty(KEY_REMEMBER_SEARCH, Boolean.toString(rememberSearch));
        properties.setProperty(KEY_LAST_SEARCH, TerminalSearchInput.sanitize(lastSearch, MAX_QUERY_LENGTH));
        properties.setProperty(KEY_WINDOW_FADE, Boolean.toString(windowFade));
        properties.setProperty(KEY_SOUNDS, Boolean.toString(sounds));
        if (pinnedBar != null) {
            StringBuilder builder = new StringBuilder();
            for (String id : pinnedBar) {
                if (id == null || id.isEmpty()) {
                    continue;
                }
                if (builder.length() > 0) {
                    builder.append(',');
                }
                builder.append(id);
            }
            properties.setProperty(KEY_PINNED_BAR, builder.toString());
        }
        Path parent = path.toAbsolutePath()
            .getParent();
        Path temporary = parent == null ? path.resolveSibling(path.getFileName() + ".tmp")
            : parent.resolve(path.getFileName() + ".tmp");
        try {
            if (parent != null) {
                Files.createDirectories(parent);
            }
            try (BufferedWriter writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                properties.store(writer, "Super Cool Calculator (Unofficial Port) terminal choices");
            }
            try {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicFailed) {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException | RuntimeException e) {
            try {
                Files.deleteIfExists(temporary);
            } catch (IOException ignored) {
                // Nothing else can be done when the config folder is not writable.
            }
            return false;
        }
    }

    private void resetToDefaults() {
        sortMode = TerminalSearch.SortMode.COUNT;
        category = TerminalCategory.ALL;
        filterMod = "";
        neiSync = false;
        rememberSearch = false;
        lastSearch = "";
        pinnedBar = null;
        windowFade = true;
        sounds = true;
    }

    private static String clean(String value) {
        return value == null ? "" : value.trim();
    }

    private static boolean readBoolean(Properties properties, String key, boolean fallback) {
        String value = properties.getProperty(key);
        if ("true".equalsIgnoreCase(value)) {
            return true;
        }
        if ("false".equalsIgnoreCase(value)) {
            return false;
        }
        return fallback;
    }
}
