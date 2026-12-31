package io.github.miguelsilvaporto.sccport.storage;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraftforge.oredict.OreDictionary;

/**
 * Filter of a Storage Connector. Ported from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * {@code de/scc/calculator/network/ItemFilter.java}. In 1.7.10 item tags do not exist, so
 * {@code t:} entries match the Forge ore dictionary instead. Entries are strings:
 * {@code i:<item id>}, {@code t:<ore name or glob>}, {@code x:<item id>|<damage>|<base64 NBT>};
 * a leading {@code !} excludes what the entry matches.
 */
public final class ItemFilter {

    public static final int SLOTS = 9;
    public static final int MAX_LENGTH = 200;
    public static final int EXACT_MAX_LENGTH = 8000;
    public static final int CONNECTOR_SLOTS = 27;

    public interface ItemLookup {

        Item byId(String id);
    }

    public interface OreLookup {

        List<String> namesOf(ItemStack stack);
    }

    private static final ItemLookup DEFAULT_ITEMS = new ItemLookup() {

        @Override
        public Item byId(String id) {
            return itemOf(id);
        }
    };

    private static final OreLookup DEFAULT_ORES = new OreLookup() {

        @Override
        public List<String> namesOf(ItemStack stack) {
            return defaultOreNames(stack);
        }
    };

    private final String[] entries;
    private final ItemLookup items;
    private final OreLookup ores;
    private boolean blacklist;
    private Map<Item, Boolean> cache = new IdentityHashMap<Item, Boolean>();
    private Map<Item, Boolean> preferred = new IdentityHashMap<Item, Boolean>();
    private List<Rule> rules;
    private Set<Item> exactItems;
    private boolean oreRulesKnown;
    private boolean hasOreRules;
    private int stamp;

    public ItemFilter() {
        this(SLOTS);
    }

    public ItemFilter(int slots) {
        this(slots, DEFAULT_ITEMS, DEFAULT_ORES);
    }

    ItemFilter(int slots, ItemLookup items, OreLookup ores) {
        this.entries = new String[Math.max(1, slots)];
        this.items = items == null ? DEFAULT_ITEMS : items;
        this.ores = ores == null ? DEFAULT_ORES : ores;
    }

    public int size() {
        return entries.length;
    }

    public String entry(int slot) {
        return slot >= 0 && slot < entries.length ? entries[slot] : null;
    }

    public void set(int slot, String entry) {
        if (slot < 0 || slot >= entries.length) {
            return;
        }
        if (entry != null && (entry.trim()
            .isEmpty() || entry.length() > maxLength(entry))) {
            entry = null;
        }
        entries[slot] = entry;
        changed();
    }

    public boolean blacklist() {
        return blacklist;
    }

    public void setBlacklist(boolean value) {
        blacklist = value;
        changed();
    }

    public boolean isEmpty() {
        for (String entry : entries) {
            if (entry != null) {
                return false;
            }
        }
        return true;
    }

    public int firstFree() {
        for (int i = 0; i < entries.length; i++) {
            if (entries[i] == null) {
                return i;
            }
        }
        return -1;
    }

    public static int maxLength(String entry) {
        String body = body(entry);
        return body != null && body.startsWith("x:") ? EXACT_MAX_LENGTH : MAX_LENGTH;
    }

    private void changed() {
        cache = new IdentityHashMap<Item, Boolean>();
        preferred = new IdentityHashMap<Item, Boolean>();
        rules = null;
        exactItems = null;
        oreRulesKnown = false;
        hasOreRules = false;
        stamp++;
    }

    private boolean oreRulesPresent() {
        if (!oreRulesKnown) {
            if (rules == null) {
                rules = compile();
            }
            boolean found = false;
            for (Rule rule : rules) {
                if (rule.orePattern != null) {
                    found = true;
                    break;
                }
            }
            hasOreRules = found;
            oreRulesKnown = true;
        }
        return hasOreRules;
    }

    public int stamp() {
        return stamp;
    }

    public boolean mayPrefer() {
        return !blacklist && !isEmpty();
    }

    public boolean accepts(ItemStack stack) {
        if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
            return false;
        }
        if (isEmpty()) {
            return true;
        }
        Item item = stack.getItem();
        if (exactFor(item) || oreRulesPresent()) {
            return decide(item, stack);
        }
        Boolean cached = cache.get(item);
        if (cached == null) {
            cached = Boolean.valueOf(decide(item, stack));
            cache.put(item, cached);
        }
        return cached.booleanValue();
    }

    /** Same decision as {@link #accepts(ItemStack)} without building or copying an ItemStack. */
    public boolean acceptsKey(ItemKey key) {
        if (key == null || key.getItem() == null) {
            return false;
        }
        if (isEmpty()) {
            return true;
        }
        Item item = key.getItem();
        if (exactFor(item) || oreRulesPresent()) {
            return decideKey(item, key);
        }
        Boolean cached = cache.get(item);
        if (cached == null) {
            cached = Boolean.valueOf(decideKey(item, key));
            cache.put(item, cached);
        }
        return cached.booleanValue();
    }

    private boolean decideKey(Item item, ItemKey key) {
        if (rules == null) {
            rules = compile();
        }
        boolean hasPositive = false;
        boolean matchedPositive = false;
        for (Rule rule : rules) {
            if (!rule.forItems()) {
                continue;
            }
            if (!rule.deny) {
                hasPositive = true;
            }
            if (hitsKey(rule, item, key)) {
                if (rule.deny) {
                    return blacklist;
                }
                matchedPositive = true;
            }
        }
        boolean allowed = matchedPositive || !hasPositive;
        return blacklist != allowed;
    }

    private boolean hitsKey(Rule rule, Item item, ItemKey key) {
        if (rule.item != null) {
            if (rule.item != item) {
                return false;
            }
            if (!rule.exact) {
                return true;
            }
            if (key.getDamage() != rule.exactDamage) {
                return false;
            }
            NBTTagCompound tag = key.rawTag();
            if (rule.exactTag == null) {
                return tag == null;
            }
            return rule.exactTag.equals(tag);
        }
        if (rule.orePattern == null) {
            return false;
        }
        List<String> names;
        try {
            names = ores.namesOf(key.toStack(1));
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Filter entry could not be read",
                ignored);
            return false;
        }
        if (names == null) {
            return false;
        }
        for (String name : names) {
            if (name != null && rule.orePattern.matcher(name)
                .matches()) {
                return true;
            }
        }
        return false;
    }

    private boolean exactFor(Item item) {
        if (exactItems == null) {
            if (rules == null) {
                rules = compile();
            }
            exactItems = Collections.newSetFromMap(new IdentityHashMap<Item, Boolean>());
            for (Rule rule : rules) {
                if (rule.exact && rule.item != null) {
                    exactItems.add(rule.item);
                }
            }
        }
        return !exactItems.isEmpty() && exactItems.contains(item);
    }

    public boolean acceptsItem(Item item) {
        if (item == null) {
            return false;
        }
        if (isEmpty()) {
            return true;
        }
        Boolean cached = cache.get(item);
        if (cached == null) {
            cached = Boolean.valueOf(decide(item, null));
            cache.put(item, cached);
        }
        return cached.booleanValue();
    }

    public boolean prefers(ItemStack stack) {
        if (blacklist || isEmpty() || stack == null || stack.stackSize <= 0 || !accepts(stack)) {
            return false;
        }
        Item item = stack.getItem();
        if (exactFor(item)) {
            if (rules == null) {
                rules = compile();
            }
            for (Rule rule : rules) {
                if (!rule.deny && hits(rule, item, stack)) {
                    return true;
                }
            }
            return false;
        }
        boolean variable = oreRulesPresent();
        Boolean cached = variable ? null : preferred.get(item);
        if (cached != null) {
            return cached.booleanValue();
        }
        if (rules == null) {
            rules = compile();
        }
        boolean result = false;
        for (Rule rule : rules) {
            if (!rule.deny && hits(rule, item, stack)) {
                result = true;
                break;
            }
        }
        if (!variable) {
            preferred.put(item, Boolean.valueOf(result));
        }
        return result;
    }

    private boolean decide(Item item, ItemStack stack) {
        if (rules == null) {
            rules = compile();
        }
        boolean hasPositive = false;
        boolean matchedPositive = false;
        for (Rule rule : rules) {
            if (!rule.forItems()) {
                continue;
            }
            if (!rule.deny) {
                hasPositive = true;
            }
            if (hits(rule, item, stack)) {
                if (rule.deny) {
                    return blacklist;
                }
                matchedPositive = true;
            }
        }
        boolean allowed = matchedPositive || !hasPositive;
        return blacklist != allowed;
    }

    private boolean hits(Rule rule, Item item, ItemStack stack) {
        if (rule.item != null) {
            if (rule.item != item) {
                return false;
            }
            if (!rule.exact) {
                return true;
            }
            if (stack == null) {
                return true;
            }
            if (stack.getItemDamage() != rule.exactDamage) {
                return false;
            }
            NBTTagCompound tag = stack.stackTagCompound;
            if (rule.exactTag == null) {
                return tag == null;
            }
            return rule.exactTag.equals(tag);
        }
        if (rule.orePattern == null) {
            return false;
        }
        ItemStack probe = stack;
        if (probe == null) {
            probe = new ItemStack(item, 1, 0);
        }
        List<String> names;
        try {
            names = ores.namesOf(probe);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Filter entry could not be read",
                ignored);
            return false;
        }
        if (names == null) {
            return false;
        }
        for (String name : names) {
            if (name != null && rule.orePattern.matcher(name)
                .matches()) {
                return true;
            }
        }
        return false;
    }

    private List<Rule> compile() {
        List<Rule> compiled = new ArrayList<Rule>(entries.length);
        for (String entry : entries) {
            Rule rule = parse(entry);
            if (rule != null) {
                compiled.add(rule);
            }
        }
        return compiled;
    }

    private Rule parse(String entry) {
        if (entry == null) {
            return null;
        }
        boolean deny = entry.startsWith("!");
        String body = deny ? entry.substring(1) : entry;
        if (body.length() < 3) {
            return null;
        }
        if (body.startsWith("x:")) {
            return parseExact(body, deny);
        }
        String rest = body.substring(2);
        int at = rest.indexOf('@');
        if (at >= 0) {
            rest = rest.substring(0, at);
        }
        if (rest.trim()
            .isEmpty()) {
            return null;
        }
        if (body.startsWith("i:")) {
            Item item = items.byId(rest);
            return item == null ? null : new Rule(item, null, false, deny, 0, null);
        }
        if (body.startsWith("t:")) {
            return new Rule(null, glob(rest), false, deny, 0, null);
        }
        return null;
    }

    private Rule parseExact(String body, boolean deny) {
        String rest = body.substring(2);
        int first = rest.indexOf('|');
        String id = first < 0 ? rest : rest.substring(0, first);
        int damage = 0;
        NBTTagCompound tag = null;
        if (first >= 0) {
            int second = rest.indexOf('|', first + 1);
            String damageText = second < 0 ? rest.substring(first + 1) : rest.substring(first + 1, second);
            try {
                damage = Integer.parseInt(damageText);
            } catch (NumberFormatException ignored) {
                return null;
            }
            if (second >= 0) {
                String encoded = rest.substring(second + 1);
                if (!encoded.isEmpty()) {
                    tag = decodeTag(encoded);
                    if (tag == null) {
                        return null;
                    }
                }
            }
        }
        Item item = items.byId(id);
        return item == null ? null : new Rule(item, null, true, deny, damage, tag);
    }

    private static Pattern glob(String pattern) {
        String[] parts = pattern.split("\\*", -1);
        if (parts.length == 1) {
            return Pattern.compile(Pattern.quote(pattern));
        }
        StringBuilder regex = new StringBuilder(pattern.length() + 16);
        if (!parts[0].isEmpty()) {
            regex.append(Pattern.quote(parts[0]));
        }
        for (int i = 1; i < parts.length - 1; i++) {
            if (!parts[i].isEmpty()) {
                regex.append("(?>.*?")
                    .append(Pattern.quote(parts[i]))
                    .append(')');
            }
        }
        regex.append(".*");
        String last = parts[parts.length - 1];
        if (!last.isEmpty()) {
            regex.append(Pattern.quote(last));
        }
        return Pattern.compile(regex.toString(), Pattern.DOTALL);
    }

    public boolean hasItemRules() {
        if (rules == null) {
            rules = compile();
        }
        for (Rule rule : rules) {
            if (rule.forItems()) {
                return true;
            }
        }
        return false;
    }

    public static String itemEntry(Item item) {
        String id = itemId(item);
        return id == null ? null : "i:" + id;
    }

    /** The entry for an item somebody chose: coal and charcoal are two items although they share a name. */
    public static String chosenEntry(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return null;
        }
        return stack.getItem()
            .getHasSubtypes() ? exactEntry(stack) : itemEntry(stack.getItem());
    }

    public static String exactEntry(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return null;
        }
        return exactEntry(stack, itemId(stack.getItem()));
    }

    static String exactEntry(ItemStack stack, String id) {
        if (stack == null || stack.getItem() == null || id == null || id.isEmpty()) {
            return null;
        }
        String encoded = encodeTag(stack.stackTagCompound);
        String entry = "x:" + id + "|" + stack.getItemDamage() + (encoded == null ? "" : "|" + encoded);
        return entry.length() > EXACT_MAX_LENGTH ? "i:" + id : entry;
    }

    public static String tagEntry(String pattern, Item icon) {
        if (pattern == null) {
            return null;
        }
        String iconId = icon == null ? null : itemId(icon);
        return "t:" + pattern + (iconId == null ? "" : "@" + iconId);
    }

    public static String tagEntry(String pattern) {
        return tagEntry(pattern, null);
    }

    public static boolean denied(String entry) {
        return entry != null && entry.startsWith("!");
    }

    public static String body(String entry) {
        if (entry == null) {
            return null;
        }
        return entry.startsWith("!") ? entry.substring(1) : entry;
    }

    public static String flip(String entry) {
        if (entry != null && !entry.trim()
            .isEmpty()) {
            return entry.startsWith("!") ? entry.substring(1) : "!" + entry;
        }
        return entry;
    }

    public static Item iconOf(String entry) {
        String body = body(entry);
        if (body == null || body.length() < 3) {
            return null;
        }
        if (body.startsWith("x:")) {
            String rest = body.substring(2);
            int bar = rest.indexOf('|');
            return itemOf(bar < 0 ? rest : rest.substring(0, bar));
        }
        if (body.startsWith("i:")) {
            return itemOf(body.substring(2));
        }
        if (body.startsWith("t:")) {
            String rest = body.substring(2);
            int at = rest.indexOf('@');
            return at < 0 ? null : itemOf(rest.substring(at + 1));
        }
        return null;
    }

    public static String tagOf(String entry) {
        String body = body(entry);
        if (body == null || !body.startsWith("t:")) {
            return null;
        }
        String rest = body.substring(2);
        int at = rest.indexOf('@');
        return at >= 0 ? rest.substring(0, at) : rest;
    }

    public static Item itemOf(String id) {
        if (id == null || id.trim()
            .isEmpty()) {
            return null;
        }
        String name = id;
        if (!name.contains(":")) {
            name = "minecraft:" + name;
        }
        try {
            Object found = Item.itemRegistry.getObject(name);
            if (found instanceof Item) {
                return (Item) found;
            }
            if (!id.contains(":")) {
                found = Item.itemRegistry.getObject(id);
                if (found instanceof Item) {
                    return (Item) found;
                }
            }
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Filter entry could not be read",
                ignored);
            return null;
        }
        return null;
    }

    public static String itemId(Item item) {
        if (item == null) {
            return null;
        }
        try {
            return Item.itemRegistry.getNameForObject(item);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Filter entry could not be read",
                ignored);
            return null;
        }
    }

    /** Ore dictionary names of an item, sorted; used by the filter screen to cycle entries. */
    public static List<String> tagsOf(Item item) {
        if (item == null) {
            return Collections.emptyList();
        }
        List<String> names = new ArrayList<String>(defaultOreNames(new ItemStack(item, 1, 0)));
        Collections.sort(names);
        return names;
    }

    private static List<String> defaultOreNames(ItemStack stack) {
        List<String> names = new ArrayList<String>();
        if (stack == null || stack.getItem() == null) {
            return names;
        }
        try {
            int[] ids = OreDictionary.getOreIDs(stack);
            if (ids == null) {
                return names;
            }
            for (int id : ids) {
                String name = OreDictionary.getOreName(id);
                if (name != null && !"Unknown".equals(name)) {
                    names.add(name);
                }
            }
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.STORAGE,
                "Filter entry could not be read",
                ignored);
            return names;
        }
        return names;
    }

    private static String encodeTag(NBTTagCompound tag) {
        if (tag == null) {
            return null;
        }
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            CompressedStreamTools.write(tag, out);
            out.flush();
            return Base64.getEncoder()
                .encodeToString(bytes.toByteArray());
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }

    private static NBTTagCompound decodeTag(String encoded) {
        try {
            byte[] bytes = Base64.getDecoder()
                .decode(encoded);
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes));
            return CompressedStreamTools.read(in);
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }

    public void save(NBTTagCompound tag) {
        NBTTagList list = new NBTTagList();
        int last = -1;
        for (int i = 0; i < entries.length; i++) {
            if (entries[i] != null) {
                last = i;
            }
        }
        int count = last < 0 ? 0 : Math.max(Math.min(SLOTS, entries.length), last + 1);
        for (int i = 0; i < count; i++) {
            list.appendTag(new NBTTagString(entries[i] == null ? "" : entries[i]));
        }
        if (last >= 0) {
            tag.setTag("filter", list);
        }
        if (blacklist) {
            tag.setBoolean("filterBlacklist", true);
        }
    }

    public void load(NBTTagCompound tag) {
        Arrays.fill(entries, null);
        if (tag != null) {
            NBTTagList list = tag.getTagList("filter", 8);
            for (int i = 0; i < Math.min(entries.length, list.tagCount()); i++) {
                String entry = list.getStringTagAt(i);
                entries[i] = entry == null || entry.isEmpty() ? null : entry;
            }
            blacklist = tag.getBoolean("filterBlacklist");
        } else {
            blacklist = false;
        }
        changed();
    }

    private final class Rule {

        private final Item item;
        private final Pattern orePattern;
        private final boolean exact;
        private final boolean deny;
        private final int exactDamage;
        private final NBTTagCompound exactTag;

        private Rule(Item item, Pattern orePattern, boolean exact, boolean deny, int exactDamage,
            NBTTagCompound exactTag) {
            this.item = item;
            this.orePattern = orePattern;
            this.exact = exact;
            this.deny = deny;
            this.exactDamage = exactDamage;
            this.exactTag = exactTag;
        }

        private boolean forItems() {
            return item != null || orePattern != null;
        }
    }

    @Override
    public boolean equals(Object obj) {
        if (!(obj instanceof ItemFilter)) {
            return false;
        }
        ItemFilter other = (ItemFilter) obj;
        return blacklist == other.blacklist && Arrays.equals(entries, other.entries);
    }

    @Override
    public int hashCode() {
        return Objects.hash(Boolean.valueOf(blacklist), Arrays.hashCode(entries));
    }
}
