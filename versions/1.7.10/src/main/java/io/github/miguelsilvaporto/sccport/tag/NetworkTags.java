package io.github.miguelsilvaporto.sccport.tag;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTSizeTracker;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.oredict.OreDictionary;

import cpw.mods.fml.common.registry.GameRegistry;
import io.github.miguelsilvaporto.sccport.craft.ToolKind;
import io.github.miguelsilvaporto.sccport.craft.ToolLogic;
import io.netty.buffer.ByteBuf;

/** Ordered list of network tags. Stored on the network controller. */
public final class NetworkTags {

    public static final int MAX_TAGS = 256;
    public static final int MAX_ENTRIES_PER_TAG = 256;
    public static final int MAX_NAME = 64;
    public static final int MAX_VALUE = 256;
    private static final long MAX_NBT_BYTES = 32L << 20;

    private final List<NetworkTag> tags = new ArrayList<NetworkTag>();
    private int version;

    public List<NetworkTag> getTags() {
        return Collections.unmodifiableList(tags);
    }

    public int size() {
        return tags.size();
    }

    public int getVersion() {
        return version;
    }

    public NetworkTag get(int index) {
        return index >= 0 && index < tags.size() ? tags.get(index) : null;
    }

    public void clear() {
        if (!tags.isEmpty()) {
            tags.clear();
            version++;
        }
    }

    public boolean add(NetworkTag tag) {
        if (tag == null || tags.size() >= MAX_TAGS) {
            return false;
        }
        tags.add(tag);
        version++;
        return true;
    }

    public void setAll(List<NetworkTag> newTags) {
        tags.clear();
        if (newTags != null) {
            for (int i = 0; i < newTags.size() && tags.size() < MAX_TAGS; i++) {
                NetworkTag tag = newTags.get(i);
                if (tag != null) {
                    tags.add(tag);
                }
            }
        }
        version++;
    }

    public boolean remove(int index) {
        if (index < 0 || index >= tags.size()) {
            return false;
        }
        tags.remove(index);
        version++;
        return true;
    }

    public boolean move(int from, int to) {
        if (from < 0 || from >= tags.size() || to < 0 || to >= tags.size() || from == to) {
            return false;
        }
        NetworkTag tag = tags.remove(from);
        tags.add(to, tag);
        version++;
        return true;
    }

    public void changed() {
        version++;
    }

    /** The first tag in priority order that matches this stack, or null. */
    public NetworkTag firstMatchingTag(ItemStack stack) {
        if (stack == null || stack.getItem() == null || tags.isEmpty()) {
            return null;
        }
        MatchContext ctx = new MatchContext(stack);
        for (int i = 0; i < tags.size(); i++) {
            NetworkTag tag = tags.get(i);
            if (tag.matches(stack, ctx.modId, ctx.oreNames, ctx.displayName)) {
                return tag;
            }
        }
        return null;
    }

    /** Index of the first matching tag in priority order, or -1. */
    public int firstMatchingTagIndex(ItemStack stack) {
        if (stack == null || stack.getItem() == null || tags.isEmpty()) {
            return -1;
        }
        MatchContext ctx = new MatchContext(stack);
        for (int i = 0; i < tags.size(); i++) {
            NetworkTag tag = tags.get(i);
            if (tag.matches(stack, ctx.modId, ctx.oreNames, ctx.displayName)) {
                return i;
            }
        }
        return -1;
    }

    /** All matching tags in priority order. */
    public List<NetworkTag> matchingTags(ItemStack stack) {
        if (stack == null || stack.getItem() == null || tags.isEmpty()) {
            return Collections.emptyList();
        }
        MatchContext ctx = new MatchContext(stack);
        List<NetworkTag> out = null;
        for (int i = 0; i < tags.size(); i++) {
            NetworkTag tag = tags.get(i);
            if (tag.matches(stack, ctx.modId, ctx.oreNames, ctx.displayName)) {
                if (out == null) {
                    out = new ArrayList<NetworkTag>(2);
                }
                out.add(tag);
            }
        }
        return out == null ? Collections.<NetworkTag>emptyList() : out;
    }

    public static final class RuleDecision {

        public final TagRule rule;
        public final NetworkTag tag;
        public final int tagIndex;
        public final List<NetworkTag> losingTags;

        public RuleDecision(TagRule rule, NetworkTag tag, int tagIndex, List<NetworkTag> losingTags) {
            this.rule = rule == null ? TagRule.NONE : rule;
            this.tag = tag;
            this.tagIndex = tagIndex;
            this.losingTags = losingTags == null ? Collections.<NetworkTag>emptyList() : losingTags;
        }

        public boolean hasRule() {
            return rule != null && rule.decidesAutomaticUse();
        }
    }

    /**
     * Finds the deciding rule for a stack: the first matching tag in priority order that has a rule.
     * Tags without a rule are passed over. Matching tags with rules below the winner are reported as
     * losers.
     */
    public RuleDecision decide(ItemStack stack) {
        if (stack == null || stack.getItem() == null || tags.isEmpty()) {
            return new RuleDecision(TagRule.NONE, null, -1, Collections.<NetworkTag>emptyList());
        }
        MatchContext ctx = new MatchContext(stack);
        NetworkTag winner = null;
        int winnerIndex = -1;
        TagRule winnerRule = TagRule.NONE;
        List<NetworkTag> losers = null;
        for (int i = 0; i < tags.size(); i++) {
            NetworkTag tag = tags.get(i);
            if (!tag.matches(stack, ctx.modId, ctx.oreNames, ctx.displayName)) {
                continue;
            }
            TagRule rule = tag.getRule();
            if (!rule.decidesAutomaticUse()) {
                continue;
            }
            if (winner == null) {
                winner = tag;
                winnerIndex = i;
                winnerRule = rule;
            } else {
                if (losers == null) {
                    losers = new ArrayList<NetworkTag>(2);
                }
                losers.add(tag);
            }
        }
        return new RuleDecision(
            winnerRule,
            winner,
            winnerIndex,
            losers == null ? Collections.<NetworkTag>emptyList() : losers);
    }

    /** How many items may be taken automatically from a stack of {@code available} items. */
    public long allowedAutoTake(ItemStack stack, long available) {
        if (available <= 0L) {
            return 0L;
        }
        RuleDecision decision = decide(stack);
        TagRule rule = decision.rule;
        switch (rule.getKind()) {
            case NONE:
            case ALLOW:
                return available;
            case NEVER:
                return 0L;
            case KEEP_ITEMS:
                return Math.max(0L, available - (long) rule.getAmount());
            case KEEP_TOOL_USES:
            case KEEP_TOOL_PERCENT:
                return allowedToolUses(stack, available, rule);
            default:
                return available;
        }
    }

    /**
     * For tool stacks, counts how many uses may be spent automatically across {@code available}
     * copies, keeping the rule's reserve on each copy (the last remaining uses/percent).
     */
    public long allowedToolUses(ItemStack stack, long available, TagRule rule) {
        if (stack == null || stack.getItem() == null || available <= 0L) {
            return 0L;
        }
        if (rule == null || !rule.decidesAutomaticUse()) {
            ToolKind kind = ToolLogic.describeKnown(stack);
            long per = remainingUses(stack, kind);
            if (per == ToolUses.UNKNOWN) {
                return available; // unknown: do not block, treat as one use per item conservatively
            }
            if (per == ToolUses.UNLIMITED) {
                return ToolUses.UNLIMITED;
            }
            return multiplySaturating(available, per);
        }
        if (rule.getKind() == TagRule.Kind.NEVER) {
            return 0L;
        }
        if (rule.getKind() == TagRule.Kind.ALLOW || rule.getKind() == TagRule.Kind.NONE) {
            return allowedToolUses(stack, available, (TagRule) null);
        }
        if (rule.getKind() == TagRule.Kind.KEEP_ITEMS) {
            long allowedCopies = Math.max(0L, available - (long) rule.getAmount());
            return allowedToolUses(stack, allowedCopies, (TagRule) null);
        }
        ToolKind kind = ToolLogic.describeKnown(stack);
        long per = remainingUses(stack, kind);
        if (per == ToolUses.UNKNOWN) {
            // Can't measure wear: be conservative by not auto-using.
            return 0L;
        }
        if (per == ToolUses.UNLIMITED) {
            return ToolUses.UNLIMITED;
        }
        long perAllowed = allowedUsesFromRemaining(stack, kind, per, rule);
        return multiplySaturating(available, perAllowed);
    }

    /** How many uses may be spent from one tool copy with the given remaining uses. */
    public static long allowedUsesFromRemaining(ItemStack stack, ToolKind kind, long remaining, TagRule rule) {
        if (remaining <= 0L) {
            return 0L;
        }
        if (remaining == ToolUses.UNLIMITED) {
            return ToolUses.UNLIMITED;
        }
        if (rule == null || !rule.decidesAutomaticUse()
            || rule.getKind() == TagRule.Kind.ALLOW
            || rule.getKind() == TagRule.Kind.NONE) {
            return remaining;
        }
        if (rule.getKind() == TagRule.Kind.NEVER) {
            return 0L;
        }
        if (rule.getKind() == TagRule.Kind.KEEP_ITEMS) {
            // Keep-items on a tool: treat each tool copy as one piece.
            return remaining; // caller must handle piece count separately
        }
        long reserve = 0L;
        if (rule.getKind() == TagRule.Kind.KEEP_TOOL_USES) {
            reserve = Math.max(0L, (long) rule.getAmount());
        } else if (rule.getKind() == TagRule.Kind.KEEP_TOOL_PERCENT) {
            long max = maxUses(stack, kind, remaining);
            reserve = (long) Math.ceil(max * (Math.max(0, Math.min(100, rule.getAmount())) / 100.0D));
        }
        return Math.max(0L, remaining - reserve);
    }

    /** Remaining uses on one tool stack, or special values from {@link ToolUses}. */
    public static long remainingUses(ItemStack stack, ToolKind kind) {
        if (kind == null) {
            kind = ToolLogic.describeKnown(stack);
        }
        if (kind == null) {
            return ToolUses.UNKNOWN;
        }
        if (kind.getMode() == ToolKind.WearMode.REUSABLE) {
            return ToolUses.UNLIMITED;
        }
        if (kind.getMode() == ToolKind.WearMode.ONE_USE) {
            return 1L;
        }
        long r = ToolLogic.remainingUses(stack, kind);
        return r < 0L ? ToolUses.UNKNOWN : r;
    }

    /** Max uses for percent calculation. Falls back to remaining+damage heuristic where possible. */
    public static long maxUses(ItemStack stack, ToolKind kind, long remaining) {
        if (stack == null) {
            return Math.max(0L, remaining);
        }
        if (kind == null) {
            kind = ToolLogic.describeKnown(stack);
        }
        if (kind != null && kind.getMode() == ToolKind.WearMode.DAMAGE_WEAR) {
            try {
                return Math.max(remaining, (long) stack.getMaxDamage() + 1L);
            } catch (Throwable ignored) {
                return Math.max(0L, remaining);
            }
        }
        // NBT wear (GT): read MaxDamage from GT.ToolStats when present.
        if (stack.stackTagCompound != null && stack.stackTagCompound.hasKey("GT.ToolStats", 10)) {
            net.minecraft.nbt.NBTTagCompound stats = stack.stackTagCompound.getCompoundTag("GT.ToolStats");
            if (stats.hasKey("MaxDamage")) {
                long max = stats.getLong("MaxDamage");
                if (max > 0L) {
                    return max;
                }
            }
        }
        // Fallback: remaining is the best we know (percent reserve becomes absolute).
        return Math.max(1L, remaining);
    }

    private static long multiplySaturating(long a, long b) {
        if (a <= 0L || b <= 0L) {
            return 0L;
        }
        if (a > Long.MAX_VALUE / b) {
            return Long.MAX_VALUE;
        }
        return a * b;
    }

    public NBTTagCompound write() {
        NBTTagCompound tag = new NBTTagCompound();
        NBTTagList list = new NBTTagList();
        for (int i = 0; i < tags.size(); i++) {
            list.appendTag(
                tags.get(i)
                    .write());
        }
        tag.setTag("tags", list);
        tag.setInteger("version", version);
        return tag;
    }

    /** The tags as they travel; compressed, with a whole number as length. */
    void writeTo(ByteBuf buf) {
        try {
            byte[] bytes = CompressedStreamTools.compress(write());
            buf.writeInt(bytes.length);
            buf.writeBytes(bytes);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Tags from outside: kept within the limits. */
    static NetworkTags readFrom(ByteBuf buf) throws IOException {
        int length = buf.readInt();
        if (length < 0 || length > buf.readableBytes()) {
            throw new IOException("Bad tag length");
        }
        byte[] bytes = new byte[length];
        buf.readBytes(bytes);
        NetworkTags out = read(CompressedStreamTools.func_152457_a(bytes, new NBTSizeTracker(MAX_NBT_BYTES)));
        for (int i = 0; i < out.tags.size(); i++) {
            out.tags.set(
                i,
                out.tags.get(i)
                    .withinLimits());
        }
        return out;
    }

    public static NetworkTags read(NBTTagCompound tag) {
        NetworkTags out = new NetworkTags();
        if (tag == null) {
            return out;
        }
        NBTTagList list = tag.getTagList("tags", 10);
        for (int i = 0; i < list.tagCount() && out.tags.size() < MAX_TAGS; i++) {
            NetworkTag t = NetworkTag.read(list.getCompoundTagAt(i));
            if (t != null) {
                out.tags.add(t);
            }
        }
        out.version = tag.hasKey("version") ? tag.getInteger("version") : 0;
        return out;
    }

    public String toExportText() {
        StringBuilder sb = new StringBuilder();
        sb.append("# SCC network tags v1\n");
        for (int i = 0; i < tags.size(); i++) {
            NetworkTag tag = tags.get(i);
            sb.append("tag|")
                .append(escape(tag.getName()))
                .append('|')
                .append(Integer.toHexString(tag.getColor() & 0xFFFFFF))
                .append('|')
                .append(
                    tag.getRule()
                        .toText())
                .append('|')
                .append(TagEntry.itemToText(tag.getIcon()))
                .append('\n');
            List<TagEntry> entries = tag.getEntries();
            for (int j = 0; j < entries.size(); j++) {
                sb.append("entry|")
                    .append(
                        escape(
                            entries.get(j)
                                .toText()))
                    .append('\n');
            }
        }
        sb.append("end\n");
        return sb.toString();
    }

    public static NetworkTags fromImportText(String text) {
        NetworkTags out = new NetworkTags();
        if (text == null) {
            return out;
        }
        String[] lines = text.split("\\r?\\n");
        NetworkTag current = null;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            if (line.startsWith("tag|")) {
                String[] parts = split(line, 5);
                String name = parts.length > 1 ? unescape(parts[1]) : "";
                int color = parseHex(parts.length > 2 ? parts[2] : "ffffff", 0xFFFFFF);
                TagRule rule = parts.length > 3 ? TagRule.fromText(unescape(parts[3])) : TagRule.NONE;
                ItemStack icon = parts.length > 4 ? TagEntry.itemFromText(unescape(parts[4])) : null;
                current = new NetworkTag(name, icon, color, rule);
                out.add(current);
            } else if (line.startsWith("entry|") && current != null) {
                String[] parts = split(line, 2);
                TagEntry entry = parts.length > 1 ? TagEntry.fromText(unescape(parts[1])) : null;
                if (entry != null && current.getEntries()
                    .size() < MAX_ENTRIES_PER_TAG) {
                    current.addEntry(entry);
                }
            } else if ("end".equals(line)) {
                current = null;
            }
        }
        if (out.tags.size() > 0) {
            out.version++;
        }
        return out;
    }

    private static String escape(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        return text.replace("\\", "\\\\")
            .replace("|", "\\p")
            .replace("\n", "\\n")
            .replace("\r", "\\r");
    }

    private static String unescape(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\' && i + 1 < text.length()) {
                char n = text.charAt(i + 1);
                if (n == '\\') {
                    sb.append('\\');
                    i++;
                    continue;
                }
                if (n == 'p') {
                    sb.append('|');
                    i++;
                    continue;
                }
                if (n == 'n') {
                    sb.append('\n');
                    i++;
                    continue;
                }
                if (n == 'r') {
                    sb.append('\r');
                    i++;
                    continue;
                }
            }
            sb.append(c);
        }
        return sb.toString();
    }

    private static String[] split(String text, int limit) {
        List<String> parts = new ArrayList<String>(limit);
        int start = 0;
        for (int i = 0; i < text.length() && parts.size() < limit - 1; i++) {
            if (text.charAt(i) == '|') {
                parts.add(text.substring(start, i));
                start = i + 1;
            }
        }
        parts.add(start <= text.length() ? text.substring(start) : "");
        return parts.toArray(new String[parts.size()]);
    }

    private static int parseHex(String text, int fallback) {
        if (text == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(text.trim(), 16) & 0xFFFFFF;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public static final class ToolUses {

        public static final long UNKNOWN = -1L;
        public static final long UNLIMITED = Long.MAX_VALUE;

        private ToolUses() {}
    }

    /** Cached per-match context so we don't recompute mod/ores/name per tag. */
    private static final class MatchContext {

        final String modId;
        final List<String> oreNames;
        final String displayName;

        MatchContext(ItemStack stack) {
            this.modId = modIdOf(stack);
            this.oreNames = oreNamesOf(stack);
            this.displayName = displayNameOf(stack);
        }
    }

    public static String modIdOf(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return "";
        }
        try {
            GameRegistry.UniqueIdentifier id = GameRegistry.findUniqueIdentifierFor(stack.getItem());
            if (id != null && id.modId != null) {
                return id.modId;
            }
        } catch (Throwable ignored) {
            // Mod id lookup may fail for unusual items.
        }
        String reg = Item.itemRegistry.getNameForObject(stack.getItem());
        if (reg == null) {
            return "";
        }
        int colon = reg.indexOf(':');
        return colon > 0 ? reg.substring(0, colon) : "minecraft";
    }

    public static List<String> oreNamesOf(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return Collections.emptyList();
        }
        try {
            int[] ids = OreDictionary.getOreIDs(stack);
            if (ids == null || ids.length == 0) {
                return Collections.emptyList();
            }
            List<String> names = new ArrayList<String>(ids.length);
            for (int i = 0; i < ids.length; i++) {
                String name = OreDictionary.getOreName(ids[i]);
                if (name != null && !name.isEmpty()) {
                    names.add(name);
                }
            }
            return names;
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
    }

    public static String displayNameOf(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return "";
        }
        try {
            String name = stack.getDisplayName();
            return name == null ? "" : name;
        } catch (Throwable ignored) {
            return "";
        }
    }

    /**
     * Default mod-provided tag set (own port addition). Can be created by the player with one button.
     *
     * @param text gives the names in the language of the player
     */
    public static NetworkTags defaultSet(java.util.function.Function<String, String> text) {
        NetworkTags tags = new NetworkTags();
        NetworkTag tools = new NetworkTag(text.apply("scc.gui.tags.default.tools"), null, 0x6B8E9C, TagRule.NONE);
        tools.addEntry(TagEntry.search(true, "wrench"));
        tools.addEntry(TagEntry.search(true, "hammer"));
        tools.addEntry(TagEntry.search(true, "screwdriver"));
        tools.addEntry(TagEntry.search(true, "saw"));
        tools.addEntry(TagEntry.search(true, "file"));
        tools.addEntry(TagEntry.search(true, "crowbar"));
        tools.addEntry(TagEntry.search(true, "wire cutter"));
        tools.addEntry(TagEntry.search(true, "mortar"));
        tags.add(tools);

        NetworkTag ores = new NetworkTag(text.apply("scc.gui.tags.default.ores"), null, 0x8A7A5A, TagRule.NONE);
        ores.addEntry(TagEntry.oreDict(true, "ore*"));
        tags.add(ores);

        NetworkTag ingots = new NetworkTag(text.apply("scc.gui.tags.default.ingots"), null, 0xC0C0C0, TagRule.NONE);
        ingots.addEntry(TagEntry.oreDict(true, "ingot*"));
        tags.add(ingots);

        NetworkTag storage = new NetworkTag(text.apply("scc.gui.tags.default.storage"), null, 0x4A90D9, TagRule.NONE);
        storage.addEntry(TagEntry.mod(true, "AppliedEnergistics2"));
        storage.addEntry(TagEntry.search(true, "chest"));
        storage.addEntry(TagEntry.search(true, "barrel"));
        storage.addEntry(TagEntry.search(true, "drawer"));
        tags.add(storage);
        return tags;
    }
}
