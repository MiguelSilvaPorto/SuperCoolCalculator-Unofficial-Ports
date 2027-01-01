package io.github.miguelsilvaporto.sccport.tag;

import net.minecraft.nbt.NBTTagCompound;

/** Automatic-use rule of a network tag. Default is {@link Kind#NONE}: no rule. */
public final class TagRule {

    public enum Kind {

        /** No rule: this tag is passed over when deciding automatic use. */
        NONE,
        /** Explicitly allowed for automatic use. */
        ALLOW,
        /** Never taken by automatic use. */
        NEVER,
        /** Automatic use must leave at least {@code amount} pieces in the network. */
        KEEP_ITEMS,
        /** A tool may be used only while at least {@code amount} uses remain after use. */
        KEEP_TOOL_USES,
        /** A tool may be used only while at least {@code amount}% durability remains after use. */
        KEEP_TOOL_PERCENT;

        public boolean hasAmount() {
            return this == KEEP_ITEMS || this == KEEP_TOOL_USES || this == KEEP_TOOL_PERCENT;
        }

        public boolean isToolRule() {
            return this == KEEP_TOOL_USES || this == KEEP_TOOL_PERCENT;
        }
    }

    public static final TagRule NONE = new TagRule(Kind.NONE, 0);

    private final Kind kind;
    private final int amount;

    public TagRule(Kind kind, int amount) {
        this.kind = kind == null ? Kind.NONE : kind;
        this.amount = this.kind.hasAmount() ? Math.max(0, amount) : 0;
    }

    public static TagRule allow() {
        return new TagRule(Kind.ALLOW, 0);
    }

    public static TagRule never() {
        return new TagRule(Kind.NEVER, 0);
    }

    public static TagRule keepItems(int pieces) {
        return new TagRule(Kind.KEEP_ITEMS, pieces);
    }

    public static TagRule keepToolUses(int uses) {
        return new TagRule(Kind.KEEP_TOOL_USES, uses);
    }

    public static TagRule keepToolPercent(int percent) {
        return new TagRule(Kind.KEEP_TOOL_PERCENT, Math.max(0, Math.min(100, percent)));
    }

    public Kind getKind() {
        return kind;
    }

    public int getAmount() {
        return amount;
    }

    public boolean isNone() {
        return kind == Kind.NONE;
    }

    public boolean decidesAutomaticUse() {
        return kind != Kind.NONE;
    }

    public NBTTagCompound write() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setByte("kind", (byte) kind.ordinal());
        if (kind.hasAmount()) {
            tag.setInteger("amount", amount);
        }
        return tag;
    }

    public static TagRule read(NBTTagCompound tag) {
        if (tag == null) {
            return NONE;
        }
        int ordinal = tag.getByte("kind") & 0xFF;
        Kind[] kinds = Kind.values();
        Kind kind = ordinal >= 0 && ordinal < kinds.length ? kinds[ordinal] : Kind.NONE;
        int amount = tag.hasKey("amount") ? tag.getInteger("amount") : 0;
        return new TagRule(kind, amount);
    }

    public String toText() {
        switch (kind) {
            case NONE:
                return "none";
            case ALLOW:
                return "allow";
            case NEVER:
                return "never";
            case KEEP_ITEMS:
                return "keep_items:" + amount;
            case KEEP_TOOL_USES:
                return "keep_tool_uses:" + amount;
            case KEEP_TOOL_PERCENT:
                return "keep_tool_percent:" + amount;
            default:
                return "none";
        }
    }

    public static TagRule fromText(String text) {
        if (text == null) {
            return NONE;
        }
        String t = text.trim()
            .toLowerCase(java.util.Locale.ROOT);
        if (t.isEmpty() || "none".equals(t)) {
            return NONE;
        }
        if ("allow".equals(t)) {
            return allow();
        }
        if ("never".equals(t)) {
            return never();
        }
        if (t.startsWith("keep_items:")) {
            return keepItems(parseInt(t.substring("keep_items:".length()), 0));
        }
        if (t.startsWith("keep_tool_uses:")) {
            return keepToolUses(parseInt(t.substring("keep_tool_uses:".length()), 0));
        }
        if (t.startsWith("keep_tool_percent:")) {
            return keepToolPercent(parseInt(t.substring("keep_tool_percent:".length()), 0));
        }
        return NONE;
    }

    private static int parseInt(String text, int fallback) {
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof TagRule)) {
            return false;
        }
        TagRule other = (TagRule) o;
        return kind == other.kind && amount == other.amount;
    }

    @Override
    public int hashCode() {
        return 31 * kind.hashCode() + amount;
    }

    @Override
    public String toString() {
        return toText();
    }
}
