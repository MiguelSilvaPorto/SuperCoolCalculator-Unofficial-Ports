/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Network recipe and material rules adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/RecipeRules.java. Keys, limits, wire/op lines, material order and tag coverage follow
 * the original so the controller tab, the order picker and every planner path agree.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.craft;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.oredict.OreDictionary;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Per-network recipe rules: fixed recipe, ordered recipe types, never-used types or single
 * recipes, machine rules per recipe type and preferred materials. The class is pure and can be
 * copied to a worker thread; the controller tile owns the live instance.
 */
public final class RecipeRules {

    public static final int MAX_RULES = 1000;
    public static final int MAX_ENTRIES = 24;
    public static final int MAX_NEVER = 128;
    public static final int MAX_OP_CHARS = 524288;
    public static final String RECIPE = "=";
    public static final String CAT = "@";
    public static final char MARK = '#';
    public static final String MAT = "~";
    public static final String MAT_ALL = "~*";
    public static final String CRAFTING_TYPE = "minecraft:crafting";
    public static final RecipeRules EMPTY = new RecipeRules();

    /** Converts an item identity to a stable text key and back. */
    public interface KeyCodec {

        String encode(ItemKey key);

        ItemKey decode(String encoded);
    }

    /** Decides whether an item belongs to a material tag (ore dictionary in 1.7.10). */
    public interface TagMatcher {

        boolean matches(ItemKey key, String tag);
    }

    /** Stable Base64 key of item name, damage and NBT, like the terminal item codec. */
    public static final KeyCodec REGISTRY = new KeyCodec() {

        @Override
        public String encode(ItemKey key) {
            if (key == null || key.getItem() == null) {
                return null;
            }
            try {
                String name = ItemNames.registry()
                    .nameOf(key.getItem());
                if (name == null || name.isEmpty()) {
                    return null;
                }
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                DataOutputStream out = new DataOutputStream(bytes);
                out.writeUTF(name);
                out.writeInt(key.getDamage());
                NBTTagCompound tag = key.getTag();
                out.writeBoolean(tag != null);
                if (tag != null) {
                    CompressedStreamTools.write(tag, out);
                }
                out.flush();
                return Base64.getUrlEncoder()
                    .withoutPadding()
                    .encodeToString(bytes.toByteArray());
            } catch (Exception e) {
                return null;
            }
        }

        @Override
        public ItemKey decode(String encoded) {
            if (encoded == null || encoded.isEmpty() || encoded.length() > 65536) {
                return null;
            }
            try {
                byte[] data = Base64.getUrlDecoder()
                    .decode(encoded);
                if (data.length == 0) {
                    return null;
                }
                DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
                String name = in.readUTF();
                net.minecraft.item.Item item = ItemNames.registry()
                    .itemOf(name);
                if (item == null) {
                    return null;
                }
                int damage = in.readInt();
                boolean hasTag = in.readBoolean();
                NBTTagCompound tag = hasTag ? CompressedStreamTools.read(in) : null;
                if (in.read() != -1) {
                    return null;
                }
                ItemStack stack = new ItemStack(item, 1, damage);
                if (tag != null) {
                    stack.stackTagCompound = tag;
                }
                return ItemKey.of(stack);
            } catch (Exception e) {
                return null;
            }
        }
    };

    /** Ore dictionary tag lookup; harmless when no game is bootstrapped. */
    public static final TagMatcher ORE_TAGS = new TagMatcher() {

        @Override
        public boolean matches(ItemKey key, String tag) {
            if (key == null || tag == null || tag.isEmpty()) {
                return false;
            }
            try {
                ItemStack stack = key.toStack(1);
                if (stack == null || stack.getItem() == null) {
                    return false;
                }
                for (ItemStack ore : OreDictionary.getOres(tag, false)) {
                    if (ore != null && matchesStack(ore, stack)) {
                        return true;
                    }
                }
            } catch (Throwable ignored) {
                // Outside a game launch the ore dictionary is not available.
            }
            return false;
        }

        private static boolean matchesStack(ItemStack ore, ItemStack stack) {
            if (ore.getItem() != stack.getItem()) {
                return false;
            }
            if (ore.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
                return true;
            }
            return ore.getItemDamage() == stack.getItemDamage();
        }
    };

    public static final class Rule {

        private final String key;
        private final String pick;
        private final List<String> order;
        private final List<String> never;
        private final String by;
        private final long at;
        private final ItemKey item;

        public Rule(String key, String pick, List<String> order, List<String> never, String by, long at, ItemKey item) {
            this.key = key == null ? "" : key;
            this.pick = pick == null ? "" : pick;
            this.order = order == null ? Collections.<String>emptyList()
                : Collections.unmodifiableList(new ArrayList<String>(order));
            this.never = never == null ? Collections.<String>emptyList()
                : Collections.unmodifiableList(new ArrayList<String>(never));
            this.by = by == null ? "" : by;
            this.at = at;
            this.item = item;
        }

        public String key() {
            return key;
        }

        public String pick() {
            return pick;
        }

        public List<String> order() {
            return order;
        }

        public List<String> never() {
            return never;
        }

        public String by() {
            return by;
        }

        public long at() {
            return at;
        }

        public boolean machineRule() {
            return key.startsWith(CAT);
        }

        public boolean materialRule() {
            return key.startsWith(MAT);
        }

        public String materialTag() {
            return materialRule() && key.startsWith(MAT + MARK) ? key.substring(MAT.length() + 1) : "";
        }

        public String category() {
            return machineRule() ? key.substring(1) : "";
        }

        public ItemKey item() {
            return item;
        }

        public boolean empty() {
            return pick.isEmpty() && order.isEmpty() && never.isEmpty();
        }

        public int rank(String entry) {
            int index = order.indexOf(entry);
            return index < 0 ? Integer.MAX_VALUE : index;
        }
    }

    private final Map<String, Rule> rules = new LinkedHashMap<String, Rule>();
    private final Set<UUID> imported = new LinkedHashSet<UUID>();
    private final KeyCodec codec;
    private final TagMatcher tags;

    public RecipeRules() {
        this(REGISTRY, ORE_TAGS);
    }

    public RecipeRules(KeyCodec codec, TagMatcher tags) {
        this.codec = codec == null ? REGISTRY : codec;
        this.tags = tags == null ? ORE_TAGS : tags;
    }

    public boolean isEmpty() {
        return rules.isEmpty();
    }

    public int size() {
        return rules.size();
    }

    public Collection<Rule> all() {
        return Collections.unmodifiableCollection(rules.values());
    }

    public Rule get(String key) {
        return key == null ? null : rules.get(key);
    }

    public Rule forItem(ItemKey item) {
        if (item == null || rules.isEmpty()) {
            return null;
        }
        String encoded = codec.encode(item);
        return encoded == null ? null : rules.get(encoded);
    }

    public Rule forCategory(String category) {
        if (category == null || rules.isEmpty()) {
            return null;
        }
        return rules.get(CAT + category);
    }

    public boolean forbidsRecipe(ItemKey item, String type) {
        Rule rule = forItem(item);
        return rule != null && type != null
            && rule.never()
                .contains(type);
    }

    public boolean forbidsRecipe(CraftRecipe recipe) {
        if (recipe == null) {
            return false;
        }
        ItemKey output = recipe.getOutputKey();
        return forbidsRecipe(output, recipeType(recipe)) || forbidsRecipeId(output, recipe.getId());
    }

    public static String recipeEntry(String recipeId) {
        return RECIPE + (recipeId == null ? "" : recipeId.replace(",", "%2C"));
    }

    public static boolean isRecipeEntry(String entry) {
        return entry != null && entry.startsWith(RECIPE);
    }

    public static String recipeEntryName(String entry) {
        if (entry == null || !entry.startsWith(RECIPE)) {
            return entry == null ? "" : entry;
        }
        String value = entry.substring(RECIPE.length())
            .replace("%2C", ",");
        int colon = value.indexOf(':');
        return colon >= 0 && colon + 1 < value.length() ? value.substring(colon + 1) : value;
    }

    public boolean forbidsRecipeId(ItemKey item, String recipeId) {
        if (recipeId == null) {
            return false;
        }
        Rule rule = forItem(item);
        return rule != null && !rule.never()
            .isEmpty()
            && rule.never()
                .contains(recipeEntry(recipeId));
    }

    public String preferredRecipe(ItemKey item) {
        Rule rule = forItem(item);
        return rule != null && !rule.pick()
            .isEmpty() ? rule.pick() : null;
    }

    public int categoryRank(ItemKey item, String type) {
        Rule rule = forItem(item);
        return rule == null || type == null ? Integer.MAX_VALUE : rule.rank(type);
    }

    public boolean hasOrder(ItemKey item) {
        Rule rule = forItem(item);
        return rule != null && !rule.order()
            .isEmpty();
    }

    public boolean forbidsMachine(String category, String machine) {
        Rule rule = forCategory(category);
        return rule != null && machine != null
            && rule.never()
                .contains(machine);
    }

    public String machinePick(String category) {
        Rule rule = forCategory(category);
        return rule != null && !rule.pick()
            .isEmpty() ? rule.pick() : null;
    }

    public int machineRank(String category, String machine) {
        Rule rule = forCategory(category);
        return rule == null || machine == null ? Integer.MAX_VALUE : rule.rank(machine);
    }

    public boolean hasMachineOrder(String category) {
        Rule rule = forCategory(category);
        return rule != null && !rule.order()
            .isEmpty();
    }

    public boolean hasMaterialRules() {
        if (rules.isEmpty()) {
            return false;
        }
        for (Rule rule : rules.values()) {
            if (rule.materialRule()) {
                return true;
            }
        }
        return false;
    }

    public List<Rule> materialRules() {
        List<Rule> result = new ArrayList<Rule>();
        Rule all = null;
        for (Rule rule : rules.values()) {
            if (rule.materialRule()) {
                if (rule.materialTag()
                    .isEmpty()) {
                    all = rule;
                } else {
                    result.add(rule);
                }
            }
        }
        if (all != null) {
            result.add(all);
        }
        return result;
    }

    /**
     * Preferred material keys among the given ingredient options, in the order the material
     * rules ask for them. Tag lists only cover an option list when at least half of the options
     * belong to the tag, as in the original.
     */
    public List<ItemKey> preferredMaterials(List<ItemKey> options) {
        if (options == null || options.size() < 2 || !hasMaterialRules()) {
            return Collections.emptyList();
        }
        Set<ItemKey> present = new LinkedHashSet<ItemKey>();
        for (ItemKey option : options) {
            if (option != null) {
                present.add(option);
            }
        }
        List<ItemKey> result = new ArrayList<ItemKey>();
        for (Rule rule : materialRules()) {
            String tag = rule.materialTag();
            if (!tag.isEmpty() && !tagCovers(tag, options)) {
                continue;
            }
            for (String encoded : rule.order()) {
                ItemKey decoded = codec.decode(encoded);
                if (decoded != null && present.contains(decoded) && !result.contains(decoded)) {
                    result.add(decoded);
                }
            }
        }
        return result;
    }

    private boolean tagCovers(String tag, List<ItemKey> options) {
        int matched = 0;
        for (ItemKey option : options) {
            if (option != null && tags.matches(option, tag)) {
                matched++;
            }
        }
        return matched > 0 && matched * 2 >= options.size();
    }

    /** Item rule wins over the player's own fixed choice; forbidden recipes are skipped. */
    public List<CraftRecipe> applyTo(ItemKey item, List<CraftRecipe> recipes) {
        if (recipes == null || recipes.isEmpty()) {
            return Collections.emptyList();
        }
        if (item == null || rules.isEmpty()) {
            return recipes;
        }
        List<CraftRecipe> allowed = new ArrayList<CraftRecipe>(recipes.size());
        for (CraftRecipe recipe : recipes) {
            if (recipe == null) {
                continue;
            }
            String type = recipeType(recipe);
            if (forbidsRecipe(item, type) || forbidsRecipeId(item, recipe.getId())) {
                continue;
            }
            String machineType = recipe.getMachineType();
            if (machineType != null && forbidsMachine(machineType, machineType)) {
                continue;
            }
            allowed.add(recipe);
        }
        if (allowed.isEmpty()) {
            return Collections.emptyList();
        }
        String pick = preferredRecipe(item);
        if (pick != null) {
            for (CraftRecipe recipe : allowed) {
                if (pick.equals(recipe.getId())) {
                    return Collections.singletonList(recipe);
                }
            }
        }
        if (hasOrder(item) || hasMachineOrderOnAny(allowed)) {
            final ItemKey ruleItem = item;
            Collections.sort(
                allowed,
                (first, second) -> Integer.compare(recipeRank(ruleItem, first), recipeRank(ruleItem, second)));
        }
        return allowed;
    }

    private boolean hasMachineOrderOnAny(List<CraftRecipe> recipes) {
        for (CraftRecipe recipe : recipes) {
            String type = recipe.getMachineType();
            if (type != null && hasMachineOrder(type)) {
                return true;
            }
        }
        return false;
    }

    /** Rank used by the planner and recipe picker: item type order, then machine type order. */
    public int recipeRank(ItemKey item, CraftRecipe recipe) {
        if (recipe == null) {
            return Integer.MAX_VALUE;
        }
        int itemRank = hasOrder(item) ? categoryRank(item, recipeType(recipe)) : Integer.MAX_VALUE;
        int machineRank = Integer.MAX_VALUE;
        String machineType = recipe.getMachineType();
        if (machineType != null) {
            if (hasMachineOrder(machineType)) {
                machineRank = machineRank(machineType, machineType);
            }
            String machinePick = machinePick(machineType);
            if (machinePick != null && machinePick.equals(machineType)) {
                machineRank = Math.min(machineRank, -1);
            }
        }
        return Math.min(itemRank, machineRank);
    }

    public static String recipeType(CraftRecipe recipe) {
        if (recipe == null) {
            return CRAFTING_TYPE;
        }
        String type = recipe.getMachineType();
        return type == null || type.isEmpty() ? CRAFTING_TYPE : type;
    }

    /**
     * Applies one op line. Returns null when accepted or a message key when refused
     * ("bad", "full").
     */
    public String apply(String op, String by, long at) {
        if (op == null || op.isEmpty() || op.length() > MAX_OP_CHARS) {
            return "bad";
        }
        String[] parts = op.split("\t", -1);
        if (parts.length < 2 || parts[1].isEmpty() || parts[1].length() > 4000) {
            return "bad";
        }
        String key = parts[1];
        if ("del".equals(parts[0])) {
            rules.remove(key);
            return null;
        }
        Rule current = rules.get(key);
        if (current == null && rules.size() >= MAX_RULES) {
            return "full";
        }
        String pick = current == null ? "" : current.pick();
        List<String> order = current == null ? new ArrayList<String>() : new ArrayList<String>(current.order());
        List<String> never = current == null ? new ArrayList<String>() : new ArrayList<String>(current.never());
        String value = parts.length > 2 ? parts[2] : "";
        switch (parts[0]) {
            case "pick":
                pick = value;
                if (!pick.isEmpty() && key.startsWith(CAT)) {
                    never.remove(pick);
                } else if (!pick.isEmpty()) {
                    never.remove(recipeEntry(pick));
                }
                break;
            case "front":
                if (!valid(value)) {
                    return "bad";
                }
                order.remove(value);
                order.add(0, value);
                never.remove(value);
                break;
            case "move": {
                if (!valid(value)) {
                    return "bad";
                }
                int index = order.indexOf(value);
                int direction = parts.length > 3 && parts[3].startsWith("-") ? -1 : 1;
                if (index < 0) {
                    order.add(value);
                    never.remove(value);
                } else {
                    int target = Math.max(0, Math.min(order.size() - 1, index + direction));
                    order.remove(index);
                    order.add(target, value);
                }
                break;
            }
            case "unrank":
                order.remove(value);
                break;
            case "never": {
                if (!valid(value)) {
                    return "bad";
                }
                boolean on = parts.length > 3 && "1".equals(parts[3]);
                if (on) {
                    if (!never.contains(value)) {
                        never.add(value);
                    }
                    order.remove(value);
                    if (key.startsWith(CAT) && value.equals(pick)) {
                        pick = "";
                    }
                    if (!pick.isEmpty() && value.equals(recipeEntry(pick))) {
                        pick = "";
                    }
                } else {
                    never.remove(value);
                }
                break;
            }
            default:
                return "bad";
        }
        if (order.size() > MAX_ENTRIES || never.size() > MAX_NEVER) {
            return "full";
        }
        ItemKey item = codec.decode(key);
        Rule next = new Rule(key, pick, order, never, by, at, item);
        if (next.empty()) {
            rules.remove(key);
        } else {
            rules.put(key, next);
        }
        return null;
    }

    private static boolean valid(String value) {
        return value != null && !value.isEmpty() && value.length() <= 512 && value.indexOf(',') < 0;
    }

    /**
     * One-time import of a player's stored choices. Returns the number imported, or -1 when
     * this player already imported once on this controller.
     */
    public int importFrom(UUID player, String text, String by, long at) {
        if (player == null || !imported.add(player)) {
            return -1;
        }
        if (text == null || text.isEmpty()) {
            return 0;
        }
        String[] lines = text.split("\n");
        if (lines.length > 2000) {
            return 0;
        }
        int count = 0;
        for (String line : lines) {
            if (line.length() > MAX_OP_CHARS) {
                continue;
            }
            String[] parts = line.split("\t", -1);
            if (parts.length >= 3 && "pick".equals(parts[0])
                && !parts[1].isEmpty()
                && !parts[2].isEmpty()
                && !rules.containsKey(parts[1])
                && apply(line, by, at) == null
                && rules.containsKey(parts[1])) {
                count++;
            }
        }
        return count;
    }

    public RecipeRules copy() {
        RecipeRules copy = new RecipeRules(codec, tags);
        copy.rules.putAll(rules);
        copy.imported.addAll(imported);
        return copy;
    }

    private static String enc(String value) {
        try {
            return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8.name());
        } catch (Exception e) {
            return "";
        }
    }

    private static String dec(String value) {
        try {
            return URLDecoder.decode(value, StandardCharsets.UTF_8.name());
        } catch (Exception e) {
            return "";
        }
    }

    private static List<String> list(String value) {
        if (value == null || value.isEmpty()) {
            return Collections.emptyList();
        }
        List<String> result = new ArrayList<String>();
        for (String part : value.split(",")) {
            if (!part.isEmpty()) {
                result.add(part);
            }
        }
        return result;
    }

    public String encode() {
        StringBuilder out = new StringBuilder();
        for (Rule rule : rules.values()) {
            if (out.length() > 0) {
                out.append('\n');
            }
            out.append(enc(rule.key()))
                .append('|')
                .append(enc(rule.pick()))
                .append('|')
                .append(enc(String.join(",", rule.order())))
                .append('|')
                .append(enc(String.join(",", rule.never())))
                .append('|')
                .append(enc(rule.by()))
                .append('|')
                .append(rule.at());
        }
        return out.toString();
    }

    public static RecipeRules decode(String text) {
        return decode(text, REGISTRY, ORE_TAGS);
    }

    public static RecipeRules decode(String text, KeyCodec codec, TagMatcher tags) {
        RecipeRules result = new RecipeRules(codec, tags);
        if (text == null || text.isEmpty()) {
            return result;
        }
        if (text.length() > 5_000_000) {
            text = text.substring(0, 5_000_000);
        }
        for (String line : text.split("\n")) {
            result.readLine(line);
        }
        return result;
    }

    private void readLine(String line) {
        if (line == null || line.length() > 200000) {
            return;
        }
        String[] parts = line.split("\\|", -1);
        if (parts.length >= 4) {
            String key = dec(parts[0]);
            if (!key.isEmpty() && key.length() <= 4000 && rules.size() < MAX_RULES) {
                long at = 0L;
                if (parts.length > 5) {
                    try {
                        at = Long.parseLong(parts[5]);
                    } catch (NumberFormatException ignored) {
                        at = 0L;
                    }
                }
                List<String> order = list(dec(parts[2]));
                List<String> never = list(dec(parts[3]));
                if (order.size() > MAX_ENTRIES || never.size() > MAX_NEVER) {
                    return;
                }
                Rule rule = new Rule(
                    key,
                    dec(parts[1]),
                    order,
                    never,
                    parts.length > 4 ? dec(parts[4]) : "",
                    at,
                    codec.decode(key));
                if (!rule.empty()) {
                    rules.put(key, rule);
                }
            }
        }
    }

    public void wireMarks(StringBuilder out) {
        for (Rule rule : rules.values()) {
            if (out.length() > 0) {
                out.append(' ');
            }
            out.append(MARK)
                .append(enc(rule.key()))
                .append('|')
                .append(enc(rule.pick()))
                .append('|')
                .append(enc(String.join(",", rule.order())))
                .append('|')
                .append(enc(String.join(",", rule.never())));
        }
    }

    public void readMark(String mark) {
        if (mark != null && mark.length() > 1 && mark.charAt(0) == MARK) {
            readLine(mark.substring(1));
        }
    }

    public String importedText() {
        StringBuilder out = new StringBuilder();
        for (UUID id : imported) {
            if (out.length() > 0) {
                out.append(',');
            }
            out.append(id);
        }
        return out.toString();
    }

    public void readImported(String text) {
        imported.clear();
        if (text == null || text.isEmpty()) {
            return;
        }
        for (String part : text.split(",")) {
            try {
                imported.add(UUID.fromString(part));
            } catch (IllegalArgumentException ignored) {
                // Skip one broken id instead of dropping the rest.
            }
        }
    }

    public void loadFrom(RecipeRules other) {
        rules.clear();
        imported.clear();
        if (other != null) {
            rules.putAll(other.rules);
            imported.addAll(other.imported);
        }
    }
}
