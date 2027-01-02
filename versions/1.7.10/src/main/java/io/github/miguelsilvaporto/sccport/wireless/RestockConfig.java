/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Restock settings of the Wireless Terminal adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/RestockConfig.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wireless;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTSizeTracker;
import net.minecraft.nbt.NBTTagCompound;

import io.github.miguelsilvaporto.sccport.storage.ItemFilter;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * What the Wireless Terminal keeps on the player: items, fluids, energy, feeding, magnet and
 * the filters of magnet and feeding. Stored in the terminal item's NBT under {@code scc_restock}
 * and sent as a bounded compact string, as in the original.
 *
 * <p>
 * The original also has {@code quests} (FTB Quests reporting) and {@code repair} (Mending /
 * liquid XP repair). NEITHER exists in Minecraft 1.7.10 / GTNH, so the two flags are kept only
 * so old configs round-trip and no window button is shown for them. See
 * docs/research/wireless-restock.md.
 */
public final class RestockConfig {

    public static final String[] FEED_MODES = new String[] { "no_waste", "when_hurt", "waste_1", "waste_2", "waste_4" };
    public static final int SLOTS = 9;
    public static final int MAX_WANT = 9999;
    public static final int MAX_ENCODED_CHARS = 16384;
    public static final int MAX_FILTER_LENGTH = 200;
    public static final int MAX_KEY_CHARS = 2048;
    private static final int MAX_KEY_BYTES = 1200;

    private static final String TAG = "scc_restock";
    private static final String TAG_FLUIDS = "f";
    private static final String TAG_ENERGY = "e";
    private static final String TAG_QUESTS = "q";
    private static final String TAG_REPAIR = "x";
    private static final String TAG_ROWS = "r";
    private static final String TAG_MAGNET = "m";
    private static final String TAG_MAGNET_BLACK = "mb";
    private static final String TAG_MAGNET_FILTER = "mf";
    private static final String TAG_FEED = "fd";
    private static final String TAG_FEED_BLACK = "fdb";
    private static final String TAG_FEED_FILTER = "fdf";
    private static final String TAG_FEED_MODE = "fdm";
    private static final String TAG_FEED_COOK = "fdc";
    private static final String TAG_FEED_BAD = "fdx";

    public static final RestockConfig EMPTY = new RestockConfig(
        Collections.<Entry>emptyList(),
        false,
        false,
        false,
        false);

    public static final class Entry {

        private final ItemKey key;
        private final int want;

        public Entry(ItemKey key, int want) {
            this.key = key;
            this.want = Math.max(1, Math.min(MAX_WANT, want));
        }

        public ItemKey key() {
            return key;
        }

        public int want() {
            return want;
        }
    }

    private final List<Entry> items;
    private final boolean fluids;
    private final boolean energy;
    private final boolean quests;
    private final boolean repair;
    private final boolean magnet;
    private final boolean magnetBlacklist;
    private final List<String> magnetFilter;
    private final boolean feed;
    private final boolean feedBlacklist;
    private final List<String> feedFilter;
    private final int feedMode;
    /** Lets the network cook food that the player has never eaten. */
    private final boolean feedCook;
    /** Also eats food with a bad effect, like Rotten Flesh. */
    private final boolean feedBad;

    public RestockConfig(List<Entry> items, boolean fluids, boolean energy, boolean quests, boolean repair,
        boolean magnet, boolean magnetBlacklist, List<String> magnetFilter, boolean feed, boolean feedBlacklist,
        List<String> feedFilter, int feedMode) {
        this(
            items,
            fluids,
            energy,
            quests,
            repair,
            magnet,
            magnetBlacklist,
            magnetFilter,
            feed,
            feedBlacklist,
            feedFilter,
            feedMode,
            false,
            false);
    }

    private RestockConfig(List<Entry> items, boolean fluids, boolean energy, boolean quests, boolean repair,
        boolean magnet, boolean magnetBlacklist, List<String> magnetFilter, boolean feed, boolean feedBlacklist,
        List<String> feedFilter, int feedMode, boolean feedCook, boolean feedBad) {
        List<Entry> safeItems = new ArrayList<Entry>(SLOTS);
        if (items != null) {
            for (Entry entry : items) {
                if (entry != null && entry.key() != null && entry.want() > 0 && safeItems.size() < SLOTS) {
                    safeItems.add(entry);
                }
            }
        }
        this.items = Collections.unmodifiableList(safeItems);
        this.fluids = fluids;
        this.energy = energy;
        this.quests = quests;
        this.repair = repair;
        this.magnet = magnet;
        this.magnetBlacklist = magnetBlacklist;
        this.magnetFilter = copyFilters(magnetFilter);
        this.feed = feed;
        this.feedBlacklist = feedBlacklist;
        this.feedFilter = copyFilters(feedFilter);
        this.feedMode = Math.floorMod(feedMode, FEED_MODES.length);
        this.feedCook = feedCook;
        this.feedBad = feedBad;
    }

    public RestockConfig(List<Entry> items, boolean fluids, boolean energy, boolean quests, boolean repair,
        boolean magnet, boolean magnetBlacklist, List<String> magnetFilter) {
        this(
            items,
            fluids,
            energy,
            quests,
            repair,
            magnet,
            magnetBlacklist,
            magnetFilter,
            false,
            false,
            Collections.<String>emptyList(),
            0);
    }

    public RestockConfig(List<Entry> items, boolean fluids, boolean energy, boolean quests, boolean repair) {
        this(
            items,
            fluids,
            energy,
            quests,
            repair,
            false,
            false,
            Collections.<String>emptyList(),
            false,
            false,
            Collections.<String>emptyList(),
            0);
    }

    private static List<String> copyFilters(List<String> input) {
        List<String> result = new ArrayList<String>(SLOTS);
        if (input != null) {
            for (String value : input) {
                if (value != null && !value.trim()
                    .isEmpty() && value.length() <= MAX_FILTER_LENGTH && result.size() < SLOTS) {
                    result.add(value);
                }
            }
        }
        return Collections.unmodifiableList(result);
    }

    public List<Entry> items() {
        return items;
    }

    public boolean fluids() {
        return fluids;
    }

    public boolean energy() {
        return energy;
    }

    public boolean quests() {
        return quests;
    }

    public boolean repair() {
        return repair;
    }

    public boolean magnet() {
        return magnet;
    }

    public boolean magnetBlacklist() {
        return magnetBlacklist;
    }

    public List<String> magnetFilter() {
        return magnetFilter;
    }

    public boolean feed() {
        return feed;
    }

    public boolean feedBlacklist() {
        return feedBlacklist;
    }

    public List<String> feedFilter() {
        return feedFilter;
    }

    public int feedMode() {
        return feedMode;
    }

    public int feedWaste() {
        switch (feedMode) {
            case 2:
                return 1;
            case 3:
                return 2;
            case 4:
                return 4;
            default:
                return 0;
        }
    }

    public boolean feedCook() {
        return feedCook;
    }

    public RestockConfig withFeedCook(boolean on) {
        return new RestockConfig(
            items,
            fluids,
            energy,
            quests,
            repair,
            magnet,
            magnetBlacklist,
            magnetFilter,
            feed,
            feedBlacklist,
            feedFilter,
            feedMode,
            on,
            feedBad);
    }

    public boolean feedBad() {
        return feedBad;
    }

    public RestockConfig withFeedBad(boolean on) {
        return new RestockConfig(
            items,
            fluids,
            energy,
            quests,
            repair,
            magnet,
            magnetBlacklist,
            magnetFilter,
            feed,
            feedBlacklist,
            feedFilter,
            feedMode,
            feedCook,
            on);
    }

    public boolean feedWhenHurt() {
        return feedMode == 1;
    }

    public RestockConfig withFeedMode(int mode) {
        return new RestockConfig(
            items,
            fluids,
            energy,
            quests,
            repair,
            magnet,
            magnetBlacklist,
            magnetFilter,
            feed,
            feedBlacklist,
            feedFilter,
            Math.floorMod(mode, FEED_MODES.length),
            feedCook,
            feedBad);
    }

    public RestockConfig withMagnet(boolean on, boolean blacklist, List<String> filter) {
        return new RestockConfig(
            items,
            fluids,
            energy,
            quests,
            repair,
            on,
            blacklist,
            filter,
            feed,
            feedBlacklist,
            feedFilter,
            feedMode,
            feedCook,
            feedBad);
    }

    public RestockConfig withFeed(boolean on, boolean blacklist, List<String> filter) {
        return new RestockConfig(
            items,
            fluids,
            energy,
            quests,
            repair,
            magnet,
            magnetBlacklist,
            magnetFilter,
            on,
            blacklist,
            filter,
            feedMode,
            feedCook,
            feedBad);
    }

    /** True when at least one stock feature that needs the network is selected. */
    public boolean restocks() {
        if (!fluids && !energy && !quests && !repair && !feed) {
            for (Entry entry : items) {
                if (entry.key != null && entry.want > 0) {
                    return true;
                }
            }
            return false;
        }
        return true;
    }

    public boolean active() {
        if (!fluids && !energy
            && !quests
            && !repair
            && !magnet
            && !magnetBlacklist
            && magnetFilter.isEmpty()
            && !feed
            && !feedBlacklist
            && feedFilter.isEmpty()
            && feedMode == 0
            && !feedCook
            && !feedBad) {
            for (Entry entry : items) {
                if (entry.key != null && entry.want > 0) {
                    return true;
                }
            }
            return false;
        }
        return true;
    }

    public static RestockConfig of(ItemStack stack) {
        if (stack == null || stack.getItem() == null
            || stack.stackTagCompound == null
            || !stack.stackTagCompound.hasKey(TAG, 10)) {
            return EMPTY;
        }
        NBTTagCompound root = stack.stackTagCompound.getCompoundTag(TAG);
        ArrayList<Entry> entries = new ArrayList<Entry>(SLOTS);
        for (String line : root.getString(TAG_ROWS)
            .split("\n")) {
            if (line.trim()
                .isEmpty()) {
                continue;
            }
            int split = line.lastIndexOf(' ');
            if (split <= 0 || entries.size() >= SLOTS) {
                continue;
            }
            ItemKey key = decodeKey(line.substring(0, split));
            if (key == null) {
                continue;
            }
            try {
                int want = Integer.parseInt(line.substring(split + 1));
                if (want > 0) {
                    entries.add(new Entry(key, Math.min(MAX_WANT, want)));
                }
            } catch (NumberFormatException ignored) {
                // Malformed line in an old item: skip it.
            }
        }
        return new RestockConfig(
            entries,
            root.getBoolean(TAG_FLUIDS),
            root.getBoolean(TAG_ENERGY),
            root.getBoolean(TAG_QUESTS),
            root.getBoolean(TAG_REPAIR),
            root.getBoolean(TAG_MAGNET),
            root.getBoolean(TAG_MAGNET_BLACK),
            readLines(root.getString(TAG_MAGNET_FILTER)),
            root.getBoolean(TAG_FEED),
            root.getBoolean(TAG_FEED_BLACK),
            readLines(root.getString(TAG_FEED_FILTER)),
            root.hasKey(TAG_FEED_MODE) ? Math.floorMod(root.getInteger(TAG_FEED_MODE), FEED_MODES.length) : 0,
            root.getBoolean(TAG_FEED_COOK),
            root.getBoolean(TAG_FEED_BAD));
    }

    private static List<String> readLines(String text) {
        List<String> result = new ArrayList<String>(SLOTS);
        if (text == null || text.isEmpty()) {
            return result;
        }
        for (String line : text.split("\n")) {
            if (result.size() < SLOTS && validFilter(line)) {
                result.add(line);
            }
        }
        return result;
    }

    public void saveTo(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return;
        }
        NBTTagCompound root = stack.stackTagCompound == null ? new NBTTagCompound()
            : (NBTTagCompound) stack.stackTagCompound.copy();
        if (!active()) {
            root.removeTag(TAG);
        } else {
            NBTTagCompound tag = new NBTTagCompound();
            StringBuilder rows = new StringBuilder(64);
            for (Entry entry : items) {
                if (entry.key == null || entry.want <= 0) {
                    continue;
                }
                String encoded = encodeKey(entry.key);
                if (encoded == null) {
                    continue;
                }
                if (rows.length() > 0) {
                    rows.append('\n');
                }
                rows.append(encoded)
                    .append(' ')
                    .append(Math.min(MAX_WANT, entry.want));
            }
            tag.setString(TAG_ROWS, rows.toString());
            if (fluids) {
                tag.setBoolean(TAG_FLUIDS, true);
            }
            if (energy) {
                tag.setBoolean(TAG_ENERGY, true);
            }
            if (quests) {
                tag.setBoolean(TAG_QUESTS, true);
            }
            if (repair) {
                tag.setBoolean(TAG_REPAIR, true);
            }
            if (magnet) {
                tag.setBoolean(TAG_MAGNET, true);
            }
            if (magnetBlacklist) {
                tag.setBoolean(TAG_MAGNET_BLACK, true);
            }
            if (!magnetFilter.isEmpty()) {
                tag.setString(TAG_MAGNET_FILTER, join(magnetFilter));
            }
            if (feed) {
                tag.setBoolean(TAG_FEED, true);
            }
            if (feedBlacklist) {
                tag.setBoolean(TAG_FEED_BLACK, true);
            }
            if (!feedFilter.isEmpty()) {
                tag.setString(TAG_FEED_FILTER, join(feedFilter));
            }
            if (feedMode != 0) {
                tag.setInteger(TAG_FEED_MODE, feedMode);
            }
            if (feedBad) {
                tag.setBoolean(TAG_FEED_BAD, true);
            }
            if (feedCook) {
                tag.setBoolean(TAG_FEED_COOK, true);
            }
            root.setTag(TAG, tag);
        }
        if (root.hasNoTags()) {
            stack.stackTagCompound = null;
        } else {
            stack.stackTagCompound = root;
        }
    }

    private static String join(List<String> values) {
        StringBuilder builder = new StringBuilder();
        for (String value : values) {
            if (value == null || value.trim()
                .isEmpty()) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append('\n');
            }
            builder.append(value);
        }
        return builder.toString();
    }

    public String encode() {
        StringBuilder out = new StringBuilder(80);
        out.append(fluids ? '1' : '0')
            .append(energy ? '1' : '0')
            .append(quests ? '1' : '0')
            .append(repair ? '1' : '0')
            .append(magnet ? '1' : '0')
            .append(magnetBlacklist ? '1' : '0')
            .append(feed ? '1' : '0')
            .append(feedBlacklist ? '1' : '0')
            .append((char) ('0' + Math.floorMod(feedMode, FEED_MODES.length)))
            .append(feedCook ? '1' : '0')
            .append(feedBad ? '1' : '0');
        for (Entry entry : items) {
            if (entry.key == null || entry.want <= 0) {
                continue;
            }
            String encoded = encodeKey(entry.key);
            if (encoded == null) {
                continue;
            }
            out.append('\n')
                .append(encoded)
                .append(' ')
                .append(Math.min(MAX_WANT, entry.want));
        }
        for (String value : magnetFilter) {
            if (value != null && !value.trim()
                .isEmpty()) {
                out.append('\n')
                    .append('\u0001')
                    .append(value);
            }
        }
        for (String value : feedFilter) {
            if (value != null && !value.trim()
                .isEmpty()) {
                out.append('\n')
                    .append('\u0002')
                    .append(value);
            }
        }
        return out.toString();
    }

    /**
     * Parses a wire config. Returns null when the string is too long, has no valid header or too
     * many lines; bad individual entries and filters are skipped, as in the original.
     */
    public static RestockConfig parse(String text) {
        if (text == null || text.length() < 9 || text.length() > MAX_ENCODED_CHARS) {
            return null;
        }
        String[] lines = text.split("\n", -1);
        if (lines.length > 1 + SLOTS * 3) {
            return null;
        }
        String header = lines[0];
        if (header.length() < 9 || header.length() > 16) {
            return null;
        }
        for (int i = 0; i < 8; i++) {
            char c = header.charAt(i);
            if (c != '0' && c != '1') {
                return null;
            }
        }
        char modeChar = header.charAt(8);
        int mode = Math.floorMod(modeChar - '0', FEED_MODES.length);
        ArrayList<Entry> entries = new ArrayList<Entry>(SLOTS);
        ArrayList<String> magnetFilter = new ArrayList<String>(SLOTS);
        ArrayList<String> feedFilter = new ArrayList<String>(SLOTS);
        for (int i = 1; i < lines.length; i++) {
            String line = lines[i];
            if (line.startsWith("\u0002")) {
                String value = line.substring(1);
                if (feedFilter.size() < SLOTS && validFilter(value)) {
                    feedFilter.add(value);
                }
            } else if (line.startsWith("\u0001")) {
                String value = line.substring(1);
                if (magnetFilter.size() < SLOTS && validFilter(value)) {
                    magnetFilter.add(value);
                }
            } else if (entries.size() < SLOTS) {
                int split = line.lastIndexOf(' ');
                if (split <= 0) {
                    continue;
                }
                ItemKey key = decodeKey(line.substring(0, split));
                if (key == null) {
                    continue;
                }
                try {
                    int want = Integer.parseInt(line.substring(split + 1));
                    if (want > 0) {
                        entries.add(new Entry(key, Math.min(MAX_WANT, want)));
                    }
                } catch (NumberFormatException ignored) {
                    // skip bad entry
                }
            }
        }
        return new RestockConfig(
            entries,
            header.charAt(0) == '1',
            header.charAt(1) == '1',
            header.charAt(2) == '1',
            header.charAt(3) == '1',
            header.charAt(4) == '1',
            header.charAt(5) == '1',
            magnetFilter,
            header.charAt(6) == '1',
            header.charAt(7) == '1',
            feedFilter,
            mode,
            header.length() > 9 && header.charAt(9) == '1',
            header.length() > 10 && header.charAt(10) == '1');
    }

    public static RestockConfig decode(String text) {
        RestockConfig parsed = parse(text);
        return parsed == null ? EMPTY : parsed;
    }

    private static boolean validFilter(String value) {
        if (value == null || value.isEmpty() || value.length() > MAX_FILTER_LENGTH || value.indexOf('\n') >= 0) {
            return false;
        }
        String body = ItemFilter.body(value);
        return body.startsWith("i:") || body.startsWith("t:");
    }

    /**
     * Encodes the identity of one stack: registry name, damage and optional compressed NBT.
     * Returns null for unregistered items, oversized NBT or invalid names.
     */
    public static String encodeKey(ItemKey key) {
        if (key == null || key.getItem() == null) {
            return null;
        }
        String name = Item.itemRegistry.getNameForObject(key.getItem());
        if (name == null || name.isEmpty()
            || name.length() > 160
            || name.indexOf('|') >= 0
            || name.indexOf('\n') >= 0) {
            return null;
        }
        StringBuilder out = new StringBuilder("k1:");
        out.append(name)
            .append('|')
            .append(key.getDamage());
        NBTTagCompound tag = key.getTag();
        if (tag != null && !tag.hasNoTags()) {
            try {
                byte[] compressed = CompressedStreamTools.compress(tag);
                if (compressed.length > MAX_KEY_BYTES) {
                    return null;
                }
                out.append('|')
                    .append(
                        java.util.Base64.getEncoder()
                            .encodeToString(compressed));
            } catch (Exception ignored) {
                return null;
            }
        }
        String encoded = out.toString();
        return encoded.length() <= MAX_KEY_CHARS ? encoded : null;
    }

    public static ItemKey decodeKey(String text) {
        if (text == null || !text.startsWith("k1:") || text.length() > MAX_KEY_CHARS) {
            return null;
        }
        String body = text.substring(3);
        String[] parts = body.split("\\|", 3);
        if (parts.length < 2 || parts[0].isEmpty() || parts[0].length() > 160) {
            return null;
        }
        Item item = (Item) Item.itemRegistry.getObject(parts[0]);
        if (item == null) {
            return null;
        }
        int damage;
        try {
            damage = Integer.parseInt(parts[1]);
        } catch (NumberFormatException ignored) {
            return null;
        }
        if (damage < 0) {
            return null;
        }
        NBTTagCompound tag = null;
        if (parts.length == 3 && !parts[2].isEmpty()) {
            try {
                byte[] bytes = java.util.Base64.getDecoder()
                    .decode(parts[2]);
                if (bytes == null || bytes.length == 0 || bytes.length > MAX_KEY_BYTES) {
                    return null;
                }
                tag = CompressedStreamTools.func_152457_a(bytes, new NBTSizeTracker(1048576L));
            } catch (Exception ignored) {
                return null;
            }
        }
        return ItemKey.adopt(item, damage, tag);
    }
}
