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
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/** Client-side choices of the terminal, stored in the client config folder. */
public final class TerminalPreferences {

    public static final int MAX_QUERY_LENGTH = 64;

    private static final String KEY_SORT = "terminalSort";
    private static final String KEY_CATEGORY = "terminalCategory";
    private static final String KEY_FILTER_MOD = "terminalFilterMod";
    private static final String KEY_NEI_SYNC = "neiSearchSync";
    private static final String KEY_SHOW_CRAFTABLE = "showCraftable";
    private static final String KEY_ONLY_AVAILABLE = "onlyAvailableCraftable";
    private static final String KEY_REMEMBER_SEARCH = "rememberSearch";
    private static final String KEY_LAST_SEARCH = "lastSearch";
    private static final String KEY_PINNED_BAR = "terminalBar";
    private static final String KEY_WINDOW_FADE = "windowFade";
    private static final String KEY_SOUNDS = "sounds";
    private static final String KEY_STAR_ANIMATIONS = "starAnimations";
    private static final String KEY_UPGRADE_PARTICLES = "upgradeParticles";
    private static final String KEY_SEARCH_HISTORY = "searchHistory";
    private static final String KEY_PINNED_ITEMS = "pinnedItems";
    private static final String KEY_WINDOW_POS = "windowPos";
    private static final String KEY_WINDOW_PINNED = "windowPinned";
    private static final String KEY_WINDOW_GUI = "windowGui";
    private static final String KEY_NETWORK_HUM = "networkHum";
    private static final String KEY_JOB_SOUND = "jobSound";
    private static final String KEY_JOB_SOUND_VOLUME = "jobSoundVolume";
    private static final String KEY_JOB_TOAST = "jobToast";
    private static final String KEY_AUTOCRAFT_NOTICES = "autocraftNotices";
    private static final String KEY_SCC_LANGUAGE = "sccLanguage";
    private static final String KEY_GEAR_CHARGE_WARNING = "gearChargeWarning";
    private static final String KEY_STAR_SOUNDS = "starSounds";
    private static final String KEY_WIRELESS_PICK = "wirelessPick";
    private static final String KEY_WIRELESS_PICK_ORDER = "wirelessPickOrder";
    private static final String KEY_PICK_KEEP_TOOLS = "pickKeepTools";
    private static final String KEY_WIRELESS_STORE_AIR = "wirelessStoreAir";
    private static final String KEY_PICK_LOCKED = "pickLockedSlots";
    private static final String KEY_MUTED_SOUNDS = "mutedSounds";
    private static final String KEY_MODULE_HUD = "moduleHud";
    private static final String KEY_MODULE_HUD_POS = "moduleHudPos";
    private static final String KEY_MODULE_FX = "moduleFx";
    private static final String KEY_RECENT_ROW = "terminalRecentRow";
    private static final String KEY_HIDDEN_CRAFTABLES = "hiddenCraftables";
    private static final String KEY_CRAFTING_ROWS = "craftingRows";
    private static final String KEY_COLLAPSED_TAGS = "collapsedTags";

    /** Row counts the crafting terminal layout button cycles through, as in the original. */
    public static final int[] CRAFTING_ROWS = { 2, 3, 4, 5, 6, 8, 10, 12, 14, 16 };
    public static final int MAX_HIDDEN_CRAFTABLES = 4096;
    private static final String KEY_ORBIT_HIDE = "orbitHideFromOthers";
    private static final String KEY_ORBIT_OWN = "orbitOwn";
    private static final String KEY_ORBIT_STYLE = "orbitStyle";
    private static final String KEY_ORBIT_SIZE = "orbitSize";
    private static final String KEY_ORBIT_TRAIL = "orbitTrail";
    private static final String KEY_LITTLE_STAR_GLOW = "littleStarGlow";

    /** Original default jobSoundVolume (JobSounds clamps it to 0..1). */
    public static final float DEFAULT_JOB_SOUND_VOLUME = 0.6F;

    private TerminalSearch.SortMode sortMode = TerminalSearch.SortMode.COUNT;
    private TerminalCategory category = TerminalCategory.ALL;
    private String filterMod = "";
    private boolean neiSync;
    private boolean showCraftable = true;
    private boolean onlyAvailableCraftable = true;
    private boolean rememberSearch;
    private String lastSearch = "";
    private List<String> pinnedBar;
    private boolean windowFade = true;
    private boolean sounds = true;
    private boolean starAnimations = true;
    private String upgradeParticles = "reduced";
    private List<String> searchHistory = new ArrayList<String>();
    private List<String> pinnedItems = new ArrayList<String>();
    private Map<String, String> windowPos = new LinkedHashMap<String, String>();
    private List<String> windowPinned = new ArrayList<String>();
    private Map<String, Integer> windowGui = new LinkedHashMap<String, Integer>();
    private boolean networkHum;
    private boolean jobSound = true;
    private float jobSoundVolume = DEFAULT_JOB_SOUND_VOLUME;
    private boolean jobToast = true;
    private String autocraftNotices = "all";
    private String sccLanguage = "game";
    private boolean gearChargeWarning = true;
    private boolean starSounds = true;
    private boolean wirelessPick = true;
    private boolean wirelessPickOrder = true;
    private boolean pickKeepTools = true;
    private boolean wirelessStoreAir = true;
    private int pickLockedSlots;
    private List<String> mutedSounds = new ArrayList<String>();
    private boolean moduleHud = true;
    private String moduleHudPos = "bottom_right";
    private boolean moduleFx = true;
    private boolean recentRow = true;
    private List<String> hiddenCraftables = new ArrayList<String>();
    private int hiddenRevision;
    private int craftingRows = 3;
    private Set<String> collapsedTags = new LinkedHashSet<String>();
    private boolean orbitHideFromOthers;
    private String orbitOwn = "third";
    private String orbitStyle = "constellation";
    private String orbitSize = "normal";
    private boolean orbitTrail = true;
    private boolean littleStarGlow = true;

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

    /** Whether craftable items with no stock are listed in the terminal grid. */
    public boolean isShowCraftable() {
        return showCraftable;
    }

    public void setShowCraftable(boolean showCraftable) {
        this.showCraftable = showCraftable;
    }

    /** Whether craftable extras are limited to items whose ingredients are available now. */
    public boolean isOnlyAvailableCraftable() {
        return onlyAvailableCraftable;
    }

    public void setOnlyAvailableCraftable(boolean onlyAvailableCraftable) {
        this.onlyAvailableCraftable = onlyAvailableCraftable;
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

    /** Whether the star machines and sky objects animate and show their star particles. */
    public boolean isStarAnimations() {
        return starAnimations;
    }

    public void setStarAnimations(boolean starAnimations) {
        this.starAnimations = starAnimations;
    }

    /** Client upgrade particle mode: full, reduced or off (original default reduced). */
    public String getUpgradeParticles() {
        return upgradeParticles;
    }

    public void setUpgradeParticles(String upgradeParticles) {
        if ("full".equals(upgradeParticles) || "reduced".equals(upgradeParticles) || "off".equals(upgradeParticles)) {
            this.upgradeParticles = upgradeParticles;
        } else {
            this.upgradeParticles = "reduced";
        }
    }

    /** Original SccConfig.networkHum: off by default, the hum can be switched on separately. */
    public boolean isNetworkHum() {
        return networkHum;
    }

    public void setNetworkHum(boolean networkHum) {
        this.networkHum = networkHum;
    }

    /** Original SccConfig.jobSound: short chime when a job ends. */
    public boolean isJobSound() {
        return jobSound;
    }

    public void setJobSound(boolean jobSound) {
        this.jobSound = jobSound;
    }

    /** Original SccConfig.jobSoundVolume, clamped to 0..1 (default 0.6). */
    public float getJobSoundVolume() {
        return jobSoundVolume;
    }

    public void setJobSoundVolume(float value) {
        jobSoundVolume = Float.isNaN(value) ? DEFAULT_JOB_SOUND_VOLUME : Math.max(0.0F, Math.min(1.0F, value));
    }

    /** Original SccConfig.jobToast: show a toast when an order finishes or fails. */
    public boolean isJobToast() {
        return jobToast;
    }

    public void setJobToast(boolean jobToast) {
        this.jobToast = jobToast;
    }

    /** Original SccConfig.autocraftNotices: all, errors or off. */
    public String getAutocraftNotices() {
        return autocraftNotices;
    }

    public void setAutocraftNotices(String value) {
        autocraftNotices = normalizeNotices(value);
    }

    private static String normalizeNotices(String value) {
        if ("errors".equals(value) || "off".equals(value)) {
            return value;
        }
        return "all";
    }

    /** The language of this mod's texts: "game", or one of the languages it ships. */
    public String getSccLanguage() {
        return sccLanguage;
    }

    public void setSccLanguage(String value) {
        sccLanguage = "pt_BR".equals(value) || "en_US".equals(value) ? value : "game";
    }

    /** Original SccConfig.gearChargeWarning: low battery warning below 10 %, default on. */
    public boolean isGearChargeWarning() {
        return gearChargeWarning;
    }

    public void setGearChargeWarning(boolean gearChargeWarning) {
        this.gearChargeWarning = gearChargeWarning;
    }

    /** Middle click takes a block from the network, as SccConfig.wirelessPick. */
    public boolean isWirelessPick() {
        return wirelessPick;
    }

    public void setWirelessPick(boolean value) {
        wirelessPick = value;
    }

    /** ... and opens the order window when there is none. */
    public boolean isWirelessPickOrder() {
        return wirelessPickOrder;
    }

    public void setWirelessPickOrder(boolean value) {
        wirelessPickOrder = value;
    }

    /** Tools stay in the hotbar when a block is picked. */
    public boolean isPickKeepTools() {
        return pickKeepTools;
    }

    public void setPickKeepTools(boolean value) {
        pickKeepTools = value;
    }

    /** Middle click in the air stores the held stack. */
    public boolean isWirelessStoreAir() {
        return wirelessStoreAir;
    }

    public void setWirelessStoreAir(boolean value) {
        wirelessStoreAir = value;
    }

    /** One bit for every hotbar slot that picking leaves alone. */
    public int getPickLockedSlots() {
        return pickLockedSlots;
    }

    public void setPickLockedSlots(int value) {
        pickLockedSlots = value & 511;
    }

    /** Original SccConfig.starSounds: Star Forge and Sky Harvester sounds, default on. */
    public boolean isStarSounds() {
        return starSounds;
    }

    public void setStarSounds(boolean starSounds) {
        this.starSounds = starSounds;
    }

    /** Original SccConfig.mutedSounds: names of SCC events silenced one by one. */
    public boolean isMuted(String sound) {
        return sound != null && mutedSounds.contains(sound);
    }

    public void setMuted(String sound, boolean muted) {
        if (sound == null) {
            return;
        }
        String cleaned = sound.trim();
        if (cleaned.isEmpty() || cleaned.length() > 64 || !cleaned.matches("[A-Za-z0-9_.-]+")) {
            return;
        }
        mutedSounds.remove(cleaned);
        if (muted && mutedSounds.size() < 64) {
            mutedSounds.add(cleaned);
        }
    }

    public List<String> getMutedSounds() {
        return new ArrayList<String>(mutedSounds);
    }

    /** Original SccConfig.moduleHud: the small module strip on the screen, default on. */
    public boolean isModuleHud() {
        return moduleHud;
    }

    public void setModuleHud(boolean moduleHud) {
        this.moduleHud = moduleHud;
    }

    /** Original SccConfig.moduleHudPos: top_left, top_right, bottom_left or bottom_right. */
    public String getModuleHudPos() {
        return moduleHudPos;
    }

    public void setModuleHudPos(String moduleHudPos) {
        this.moduleHudPos = sanitizeCorner(moduleHudPos);
    }

    /** Original SccConfig.moduleFx: speed, jump and armour glint particles, default on. */
    public boolean isModuleFx() {
        return moduleFx;
    }

    public void setModuleFx(boolean moduleFx) {
        this.moduleFx = moduleFx;
    }

    /** Original SccConfig.terminalRecentRow: show the last orders row above the pinned items. */
    public boolean isRecentRow() {
        return recentRow;
    }

    public void setRecentRow(boolean recentRow) {
        this.recentRow = recentRow;
    }

    /** Item registry names completely hidden from the craftable extras of the terminal. */
    public List<String> getHiddenCraftables() {
        return new ArrayList<String>(hiddenCraftables);
    }

    public boolean isHiddenCraftable(String itemId) {
        return itemId != null && hiddenCraftables.contains(itemId);
    }

    public int hiddenCraftableCount() {
        return hiddenCraftables.size();
    }

    /** Bumped whenever the hidden list changes, so open terminals reload their craftables. */
    public int hiddenRevision() {
        return hiddenRevision;
    }

    public void toggleHiddenCraftable(String itemId) {
        String cleaned = cleanItemId(itemId);
        if (cleaned == null) {
            return;
        }
        if (!hiddenCraftables.remove(cleaned) && hiddenCraftables.size() < MAX_HIDDEN_CRAFTABLES) {
            hiddenCraftables.add(cleaned);
        }
        hiddenRevision++;
    }

    public void unhideCraftable(String itemId) {
        String cleaned = cleanItemId(itemId);
        if (cleaned != null && hiddenCraftables.remove(cleaned)) {
            hiddenRevision++;
        }
    }

    public void clearHiddenCraftables() {
        if (!hiddenCraftables.isEmpty()) {
            hiddenCraftables.clear();
            hiddenRevision++;
        }
    }

    private static String cleanItemId(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty() || trimmed.length() > 128) {
            return null;
        }
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (!(c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z'
                || c >= '0' && c <= '9'
                || c == '_'
                || c == '-'
                || c == '.'
                || c == ':')) {
                return null;
            }
        }
        return trimmed;
    }

    /** Rows of the crafting terminal, one of {@link #CRAFTING_ROWS}. */
    public int getCraftingRows() {
        return craftingRows;
    }

    public void setCraftingRows(int rows) {
        for (int allowed : CRAFTING_ROWS) {
            if (allowed == rows) {
                craftingRows = rows;
                return;
            }
        }
    }

    /** Collapsed network-tag group names in the terminal grid, remembered per player. */
    public Set<String> collapsedTags() {
        return new LinkedHashSet<String>(collapsedTags);
    }

    public boolean isTagCollapsed(String name) {
        return name != null && collapsedTags.contains(name);
    }

    public void setTagCollapsed(String name, boolean collapsed) {
        if (name == null || name.isEmpty()) {
            return;
        }
        if (collapsed) {
            collapsedTags.add(name);
        } else {
            collapsedTags.remove(name);
        }
    }

    /** Next row count for the crafting terminal layout button; falls back to the smallest when it would not fit. */
    public static int nextCraftingRows(int current, int maxRows) {
        int next = CRAFTING_ROWS[0];
        for (int i = 0; i < CRAFTING_ROWS.length; i++) {
            if (CRAFTING_ROWS[i] == current) {
                next = CRAFTING_ROWS[(i + 1) % CRAFTING_ROWS.length];
                break;
            }
        }
        return next > maxRows ? CRAFTING_ROWS[0] : next;
    }

    public static String sanitizeCorner(String value) {
        if ("top_left".equals(value) || "top_right".equals(value)
            || "bottom_left".equals(value)
            || "bottom_right".equals(value)) {
            return value;
        }
        return "bottom_right";
    }

    /** Original SccConfig.orbitHideFromOthers: other players do not see your orbiting satellites. */
    public boolean isOrbitHideFromOthers() {
        return orbitHideFromOthers;
    }

    public void setOrbitHideFromOthers(boolean orbitHideFromOthers) {
        this.orbitHideFromOthers = orbitHideFromOthers;
    }

    /** Original SccConfig.orbitOwn: own constellation satellites in never, third or always. */
    public String getOrbitOwn() {
        return orbitOwn;
    }

    public void setOrbitOwn(String orbitOwn) {
        this.orbitOwn = sanitizeOrbitOwn(orbitOwn);
    }

    public static String sanitizeOrbitOwn(String value) {
        if ("never".equals(value) || "always".equals(value) || "third".equals(value)) {
            return value;
        }
        return "third";
    }

    /** Original SccConfig.orbitStyle: classic, constellation or halo. */
    public String getOrbitStyle() {
        return orbitStyle;
    }

    public void setOrbitStyle(String orbitStyle) {
        this.orbitStyle = sanitizeOrbitStyle(orbitStyle);
    }

    public static String sanitizeOrbitStyle(String value) {
        if ("classic".equals(value) || "halo".equals(value) || "constellation".equals(value)) {
            return value;
        }
        return "constellation";
    }

    /** Original SccConfig.orbitSize: small, normal or large. */
    public String getOrbitSize() {
        return orbitSize;
    }

    public void setOrbitSize(String orbitSize) {
        this.orbitSize = sanitizeOrbitSize(orbitSize);
    }

    public static String sanitizeOrbitSize(String value) {
        if ("small".equals(value) || "large".equals(value) || "normal".equals(value)) {
            return value;
        }
        return "normal";
    }

    /** Original SccConfig.orbitTrail: satellite light trails, default on. */
    public boolean isOrbitTrail() {
        return orbitTrail;
    }

    public void setOrbitTrail(boolean orbitTrail) {
        this.orbitTrail = orbitTrail;
    }

    /** Original SccConfig.littleStarGlow: the Little Star companion's own glow, default on. */
    public boolean isLittleStarGlow() {
        return littleStarGlow;
    }

    public void setLittleStarGlow(boolean littleStarGlow) {
        this.littleStarGlow = littleStarGlow;
    }

    /** Search history of the terminal, newest first. */
    public List<String> getSearchHistory() {
        return new ArrayList<String>(searchHistory);
    }

    public void setSearchHistory(List<String> searchHistory) {
        this.searchHistory = normalizeTextList(searchHistory, TerminalSearchField.HISTORY_MAX);
    }

    /** Encoded keys of the pinned storage items, in PinStore order. */
    public List<String> getPinnedItems() {
        return new ArrayList<String>(pinnedItems);
    }

    public void setPinnedItems(List<String> pinnedItems) {
        this.pinnedItems = normalizeEncodedList(pinnedItems, TerminalPins.MAX);
    }

    public boolean isWindowPinned(String windowKey) {
        return windowKey != null && !windowKey.isEmpty() && windowPinned.contains(windowKey);
    }

    public void setWindowPinned(String windowKey, boolean pinned) {
        if (windowKey == null || windowKey.isEmpty()) {
            return;
        }
        if (!pinned) {
            windowPinned.remove(windowKey);
        } else if (!windowPinned.contains(windowKey)) {
            windowPinned.add(windowKey);
        }
    }

    /** Saved offset from the centred position of a window, or {0, 0}. */
    public int[] getWindowOffset(String windowKey) {
        if (windowKey != null && !windowKey.isEmpty()) {
            String value = windowPos.get(windowKey);
            if (value != null) {
                int comma = value.indexOf(',');
                if (comma > 0) {
                    try {
                        return new int[] { Integer.parseInt(
                            value.substring(0, comma)
                                .trim()),
                            Integer.parseInt(
                                value.substring(comma + 1)
                                    .trim()) };
                    } catch (NumberFormatException ignored) {
                        // A broken entry means the original centred position.
                    }
                }
            }
        }
        return new int[] { 0, 0 };
    }

    public void setWindowOffset(String windowKey, int x, int y) {
        if (windowKey == null || windowKey.isEmpty()) {
            return;
        }
        if (x == 0 && y == 0) {
            windowPos.remove(windowKey);
        } else {
            windowPos.put(windowKey, x + "," + y);
        }
    }

    public void resetWindow(String windowKey) {
        if (windowKey == null || windowKey.isEmpty()) {
            return;
        }
        windowPos.remove(windowKey);
        windowPinned.remove(windowKey);
        windowGui.remove(windowKey);
    }

    /** Saved GUI scale for this window key; 0 means as set by the player. */
    public int getWindowGuiScale(String windowKey) {
        if (windowKey == null || windowKey.isEmpty()) {
            return 0;
        }
        Integer scale = windowGui.get(windowKey);
        return scale == null ? 0 : Math.max(0, scale.intValue());
    }

    public void setWindowGuiScale(String windowKey, int scale) {
        if (windowKey == null || windowKey.isEmpty()) {
            return;
        }
        if (scale <= 0) {
            windowGui.remove(windowKey);
        } else {
            windowGui.put(windowKey, Integer.valueOf(scale));
        }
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
        showCraftable = readBoolean(properties, KEY_SHOW_CRAFTABLE, true);
        onlyAvailableCraftable = readBoolean(properties, KEY_ONLY_AVAILABLE, true);
        rememberSearch = readBoolean(properties, KEY_REMEMBER_SEARCH, false);
        lastSearch = TerminalSearchInput.sanitize(properties.getProperty(KEY_LAST_SEARCH), MAX_QUERY_LENGTH);
        windowFade = readBoolean(properties, KEY_WINDOW_FADE, true);
        sounds = readBoolean(properties, KEY_SOUNDS, true);
        starAnimations = readBoolean(properties, KEY_STAR_ANIMATIONS, true);
        setUpgradeParticles(properties.getProperty(KEY_UPGRADE_PARTICLES));
        networkHum = readBoolean(properties, KEY_NETWORK_HUM, false);
        jobSound = readBoolean(properties, KEY_JOB_SOUND, true);
        jobSoundVolume = readFloat(properties, KEY_JOB_SOUND_VOLUME, DEFAULT_JOB_SOUND_VOLUME, 0.0F, 1.0F);
        jobToast = readBoolean(properties, KEY_JOB_TOAST, true);
        autocraftNotices = normalizeNotices(properties.getProperty(KEY_AUTOCRAFT_NOTICES));
        setSccLanguage(properties.getProperty(KEY_SCC_LANGUAGE));
        gearChargeWarning = readBoolean(properties, KEY_GEAR_CHARGE_WARNING, true);
        starSounds = readBoolean(properties, KEY_STAR_SOUNDS, true);
        wirelessPick = readBoolean(properties, KEY_WIRELESS_PICK, true);
        wirelessPickOrder = readBoolean(properties, KEY_WIRELESS_PICK_ORDER, true);
        pickKeepTools = readBoolean(properties, KEY_PICK_KEEP_TOOLS, true);
        wirelessStoreAir = readBoolean(properties, KEY_WIRELESS_STORE_AIR, true);
        setPickLockedSlots((int) readFloat(properties, KEY_PICK_LOCKED, 0.0F, 0.0F, 511.0F));
        moduleHud = readBoolean(properties, KEY_MODULE_HUD, true);
        moduleHudPos = sanitizeCorner(properties.getProperty(KEY_MODULE_HUD_POS));
        moduleFx = readBoolean(properties, KEY_MODULE_FX, true);
        recentRow = readBoolean(properties, KEY_RECENT_ROW, true);
        hiddenCraftables = new ArrayList<String>();
        for (String id : splitComma(properties.getProperty(KEY_HIDDEN_CRAFTABLES))) {
            String cleaned = cleanItemId(id);
            if (cleaned != null && !hiddenCraftables.contains(cleaned)
                && hiddenCraftables.size() < MAX_HIDDEN_CRAFTABLES) {
                hiddenCraftables.add(cleaned);
            }
        }
        hiddenRevision++;
        craftingRows = 3;
        String rowsText = properties.getProperty(KEY_CRAFTING_ROWS);
        if (rowsText != null) {
            try {
                int parsed = Integer.parseInt(rowsText.trim());
                for (int allowed : CRAFTING_ROWS) {
                    if (allowed == parsed) {
                        craftingRows = parsed;
                    }
                }
            } catch (NumberFormatException ignored) {
                // keep the default
            }
        }
        orbitHideFromOthers = readBoolean(properties, KEY_ORBIT_HIDE, false);
        orbitOwn = sanitizeOrbitOwn(properties.getProperty(KEY_ORBIT_OWN));
        orbitStyle = sanitizeOrbitStyle(properties.getProperty(KEY_ORBIT_STYLE));
        orbitSize = sanitizeOrbitSize(properties.getProperty(KEY_ORBIT_SIZE));
        orbitTrail = readBoolean(properties, KEY_ORBIT_TRAIL, true);
        littleStarGlow = readBoolean(properties, KEY_LITTLE_STAR_GLOW, true);
        collapsedTags.clear();
        for (String value : decodeStringTokens(properties.getProperty(KEY_COLLAPSED_TAGS))) {
            if (value != null && !value.isEmpty()) {
                collapsedTags.add(value);
            }
        }
        mutedSounds = new ArrayList<String>();
        for (String sound : splitComma(properties.getProperty(KEY_MUTED_SOUNDS))) {
            setMuted(sound, true);
        }
        searchHistory = decodeSearchHistory(properties.getProperty(KEY_SEARCH_HISTORY));
        pinnedItems = normalizeEncodedList(splitComma(properties.getProperty(KEY_PINNED_ITEMS)), TerminalPins.MAX);
        windowPos = decodeWindowPos(properties.getProperty(KEY_WINDOW_POS));
        windowPinned = normalizeTextList(splitComma(properties.getProperty(KEY_WINDOW_PINNED)), Integer.MAX_VALUE);
        windowGui = decodeWindowGui(properties.getProperty(KEY_WINDOW_GUI));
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
        properties.setProperty(KEY_SHOW_CRAFTABLE, Boolean.toString(showCraftable));
        properties.setProperty(KEY_ONLY_AVAILABLE, Boolean.toString(onlyAvailableCraftable));
        properties.setProperty(KEY_REMEMBER_SEARCH, Boolean.toString(rememberSearch));
        properties.setProperty(KEY_LAST_SEARCH, TerminalSearchInput.sanitize(lastSearch, MAX_QUERY_LENGTH));
        properties.setProperty(KEY_WINDOW_FADE, Boolean.toString(windowFade));
        properties.setProperty(KEY_SOUNDS, Boolean.toString(sounds));
        properties.setProperty(KEY_STAR_ANIMATIONS, Boolean.toString(starAnimations));
        properties.setProperty(KEY_UPGRADE_PARTICLES, upgradeParticles);
        properties.setProperty(KEY_NETWORK_HUM, Boolean.toString(networkHum));
        properties.setProperty(KEY_JOB_SOUND, Boolean.toString(jobSound));
        properties.setProperty(KEY_JOB_SOUND_VOLUME, Float.toString(jobSoundVolume));
        properties.setProperty(KEY_JOB_TOAST, Boolean.toString(jobToast));
        properties.setProperty(KEY_AUTOCRAFT_NOTICES, autocraftNotices);
        properties.setProperty(KEY_SCC_LANGUAGE, sccLanguage);
        properties.setProperty(KEY_GEAR_CHARGE_WARNING, Boolean.toString(gearChargeWarning));
        properties.setProperty(KEY_STAR_SOUNDS, Boolean.toString(starSounds));
        properties.setProperty(KEY_WIRELESS_PICK, Boolean.toString(wirelessPick));
        properties.setProperty(KEY_WIRELESS_PICK_ORDER, Boolean.toString(wirelessPickOrder));
        properties.setProperty(KEY_PICK_KEEP_TOOLS, Boolean.toString(pickKeepTools));
        properties.setProperty(KEY_WIRELESS_STORE_AIR, Boolean.toString(wirelessStoreAir));
        properties.setProperty(KEY_PICK_LOCKED, Integer.toString(pickLockedSlots));
        properties.setProperty(KEY_MUTED_SOUNDS, joinList(mutedSounds));
        properties.setProperty(KEY_MODULE_HUD, Boolean.toString(moduleHud));
        properties.setProperty(KEY_MODULE_HUD_POS, moduleHudPos);
        properties.setProperty(KEY_MODULE_FX, Boolean.toString(moduleFx));
        properties.setProperty(KEY_RECENT_ROW, Boolean.toString(recentRow));
        properties.setProperty(KEY_HIDDEN_CRAFTABLES, joinList(hiddenCraftables));
        properties.setProperty(KEY_CRAFTING_ROWS, Integer.toString(craftingRows));
        properties.setProperty(KEY_ORBIT_HIDE, Boolean.toString(orbitHideFromOthers));
        properties.setProperty(KEY_ORBIT_OWN, orbitOwn);
        properties.setProperty(KEY_ORBIT_STYLE, orbitStyle);
        properties.setProperty(KEY_ORBIT_SIZE, orbitSize);
        properties.setProperty(KEY_ORBIT_TRAIL, Boolean.toString(orbitTrail));
        properties.setProperty(KEY_LITTLE_STAR_GLOW, Boolean.toString(littleStarGlow));
        properties.setProperty(KEY_COLLAPSED_TAGS, encodeStringTokens(new ArrayList<String>(collapsedTags)));
        properties.setProperty(KEY_SEARCH_HISTORY, encodeSearchHistory());
        properties.setProperty(KEY_PINNED_ITEMS, joinList(pinnedItems));
        properties.setProperty(KEY_WINDOW_POS, encodeWindowPos());
        properties.setProperty(KEY_WINDOW_PINNED, joinList(windowPinned));
        properties.setProperty(KEY_WINDOW_GUI, encodeWindowGui());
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
        showCraftable = true;
        onlyAvailableCraftable = true;
        rememberSearch = false;
        lastSearch = "";
        pinnedBar = null;
        windowFade = true;
        sounds = true;
        starAnimations = true;
        upgradeParticles = "reduced";
        networkHum = false;
        jobSound = true;
        jobSoundVolume = DEFAULT_JOB_SOUND_VOLUME;
        jobToast = true;
        autocraftNotices = "all";
        sccLanguage = "game";
        gearChargeWarning = true;
        starSounds = true;
        wirelessPick = true;
        wirelessPickOrder = true;
        pickKeepTools = true;
        wirelessStoreAir = true;
        pickLockedSlots = 0;
        moduleHud = true;
        moduleHudPos = "bottom_right";
        moduleFx = true;
        recentRow = true;
        hiddenCraftables = new ArrayList<String>();
        hiddenRevision++;
        craftingRows = 3;
        orbitHideFromOthers = false;
        orbitOwn = "third";
        orbitStyle = "constellation";
        orbitSize = "normal";
        orbitTrail = true;
        littleStarGlow = true;
        mutedSounds = new ArrayList<String>();
        searchHistory = new ArrayList<String>();
        pinnedItems = new ArrayList<String>();
        windowPos = new LinkedHashMap<String, String>();
        windowPinned = new ArrayList<String>();
        windowGui = new LinkedHashMap<String, Integer>();
        collapsedTags.clear();
    }

    private static String encodeStringTokens(List<String> values) {
        StringBuilder builder = new StringBuilder();
        if (values == null) {
            return "";
        }
        for (String value : values) {
            if (value == null || value.isEmpty()) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append(',');
            }
            builder.append(
                Base64.getUrlEncoder()
                    .withoutPadding()
                    .encodeToString(value.getBytes(StandardCharsets.UTF_8)));
        }
        return builder.toString();
    }

    private static List<String> decodeStringTokens(String raw) {
        List<String> result = new ArrayList<String>();
        if (raw == null) {
            return result;
        }
        for (String token : raw.split(",", -1)) {
            String trimmed = token.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            try {
                result.add(
                    new String(
                        Base64.getUrlDecoder()
                            .decode(trimmed),
                        StandardCharsets.UTF_8));
            } catch (RuntimeException ignored) {
                // Skip broken entries from old or hand-edited config files.
            }
        }
        return result;
    }

    private String encodeSearchHistory() {
        return encodeStringTokens(searchHistory);
    }

    private static List<String> decodeSearchHistory(String raw) {
        List<String> result = new ArrayList<String>();
        if (raw == null) {
            return result;
        }
        for (String token : raw.split(",", -1)) {
            String trimmed = token.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            try {
                String decoded = new String(
                    Base64.getUrlDecoder()
                        .decode(trimmed),
                    java.nio.charset.StandardCharsets.UTF_8);
                addNormalized(result, decoded, TerminalSearchField.HISTORY_MAX);
            } catch (IllegalArgumentException ignored) {
                // A broken history entry is skipped instead of failing the whole file.
            }
        }
        return result;
    }

    private String encodeWindowPos() {
        StringBuilder builder = new StringBuilder();
        for (Map.Entry<String, String> entry : windowPos.entrySet()) {
            if (entry.getKey() == null || entry.getKey()
                .isEmpty() || entry.getValue() == null) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append(';');
            }
            builder.append(entry.getKey())
                .append(':')
                .append(entry.getValue());
        }
        return builder.toString();
    }

    private String encodeWindowGui() {
        StringBuilder builder = new StringBuilder();
        for (Map.Entry<String, Integer> entry : windowGui.entrySet()) {
            if (entry.getKey() == null || entry.getKey()
                .isEmpty()
                || entry.getValue() == null
                || entry.getValue()
                    .intValue() <= 0) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append(';');
            }
            builder.append(entry.getKey())
                .append(':')
                .append(
                    entry.getValue()
                        .intValue());
        }
        return builder.toString();
    }

    private static Map<String, Integer> decodeWindowGui(String raw) {
        Map<String, Integer> result = new LinkedHashMap<String, Integer>();
        if (raw == null) {
            return result;
        }
        for (String token : raw.split(";", -1)) {
            String trimmed = token.trim();
            int colon = trimmed.indexOf(':');
            if (colon <= 0 || colon == trimmed.length() - 1) {
                continue;
            }
            String key = trimmed.substring(0, colon)
                .trim();
            String value = trimmed.substring(colon + 1)
                .trim();
            if (key.isEmpty()) {
                continue;
            }
            try {
                int scale = Integer.parseInt(value);
                if (scale > 0) {
                    result.put(key, Integer.valueOf(scale));
                }
            } catch (NumberFormatException ignored) {
                // A broken scale entry is skipped instead of failing the whole file.
            }
        }
        return result;
    }

    private static Map<String, String> decodeWindowPos(String raw) {
        Map<String, String> result = new LinkedHashMap<String, String>();
        if (raw == null) {
            return result;
        }
        for (String token : raw.split(";", -1)) {
            String trimmed = token.trim();
            int colon = trimmed.indexOf(':');
            if (colon <= 0 || colon == trimmed.length() - 1) {
                continue;
            }
            String key = trimmed.substring(0, colon)
                .trim();
            String value = trimmed.substring(colon + 1)
                .trim();
            int comma = value.indexOf(',');
            if (key.isEmpty() || comma <= 0) {
                continue;
            }
            try {
                Integer.parseInt(
                    value.substring(0, comma)
                        .trim());
                Integer.parseInt(
                    value.substring(comma + 1)
                        .trim());
            } catch (NumberFormatException ignored) {
                continue;
            }
            result.put(key, value);
        }
        return result;
    }

    private static String joinList(List<String> values) {
        StringBuilder builder = new StringBuilder();
        if (values == null) {
            return "";
        }
        for (String value : values) {
            if (value == null || value.isEmpty()) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append(',');
            }
            builder.append(value);
        }
        return builder.toString();
    }

    private static List<String> splitComma(String raw) {
        List<String> result = new ArrayList<String>();
        if (raw == null) {
            return result;
        }
        for (String token : raw.split(",", -1)) {
            result.add(token);
        }
        return result;
    }

    private static List<String> normalizeTextList(List<String> values, int max) {
        List<String> result = new ArrayList<String>();
        if (values == null || max <= 0) {
            return result;
        }
        Set<String> seen = new LinkedHashSet<String>();
        for (String value : values) {
            if (value == null) {
                continue;
            }
            String normalized = TerminalSearchInput.sanitize(value, MAX_QUERY_LENGTH)
                .trim();
            if (!normalized.isEmpty() && seen.add(normalized) && result.size() < max) {
                result.add(normalized);
            }
        }
        return result;
    }

    /** Keeps an entry inside the search history limit while loading. */
    private static List<String> normalizeEncodedList(List<String> values, int max) {
        List<String> result = new ArrayList<String>();
        if (values == null || max <= 0) {
            return result;
        }
        Set<String> seen = new LinkedHashSet<String>();
        for (String value : values) {
            if (value == null) {
                continue;
            }
            String trimmed = value.trim();
            if (!trimmed.isEmpty() && seen.add(trimmed) && result.size() < max) {
                result.add(trimmed);
            }
        }
        return result;
    }

    /** Keeps an entry inside the search history limit while loading. */
    private static void addNormalized(List<String> result, String value, int max) {
        if (result.size() >= max || value == null) {
            return;
        }
        String normalized = TerminalSearchInput.sanitize(value, MAX_QUERY_LENGTH)
            .trim();
        if (!normalized.isEmpty() && !result.contains(normalized)) {
            result.add(normalized);
        }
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

    private static float readFloat(Properties properties, String key, float fallback, float min, float max) {
        String value = properties.getProperty(key);
        if (value == null) {
            return fallback;
        }
        try {
            float parsed = Float.parseFloat(value.trim());
            if (Float.isNaN(parsed) || Float.isInfinite(parsed)) {
                return fallback;
            }
            return Math.max(min, Math.min(max, parsed));
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }
}
