package io.github.miguelsilvaporto.sccport.tag;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import io.github.miguelsilvaporto.sccport.craft.ToolLogic;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** One content entry of a network tag. */
public final class TagEntry {

    public enum Type {
        ITEM,
        MOD,
        OREDICT,
        SEARCH
    }

    private final boolean include;
    private final Type type;
    /** For ITEM: normalized stack (count 1). For others: the raw string value. */
    private final ItemStack item;
    private final String value;

    private TagEntry(boolean include, Type type, ItemStack item, String value) {
        this.include = include;
        this.type = type == null ? Type.ITEM : type;
        this.item = item == null ? null : copyOne(item);
        this.value = value == null ? "" : value.trim();
    }

    public static TagEntry item(boolean include, ItemStack stack) {
        return new TagEntry(include, Type.ITEM, normalizeForMatch(stack), null);
    }

    public static TagEntry mod(boolean include, String modId) {
        return new TagEntry(include, Type.MOD, null, modId);
    }

    public static TagEntry oreDict(boolean include, String name) {
        return new TagEntry(include, Type.OREDICT, null, name);
    }

    public static TagEntry search(boolean include, String word) {
        return new TagEntry(include, Type.SEARCH, null, word);
    }

    public boolean isInclude() {
        return include;
    }

    public Type getType() {
        return type;
    }

    public ItemStack getItem() {
        return item == null ? null : copyOne(item);
    }

    public String getValue() {
        return value;
    }

    /** Matches a concrete stack. {@code modId} and {@code oreNames} are supplied by the caller. */
    public boolean matches(ItemStack stack, String modId, java.util.List<String> oreNames, String displayName) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        switch (type) {
            case ITEM:
                return matchesItem(stack);
            case MOD:
                return value != null && !value.isEmpty() && value.equalsIgnoreCase(modId == null ? "" : modId);
            case OREDICT:
                if (value == null || value.isEmpty() || oreNames == null) {
                    return false;
                }
                java.util.regex.Pattern orePattern = null;
                if (value.indexOf('*') >= 0) {
                    orePattern = io.github.miguelsilvaporto.sccport.storage.ItemFilter.glob(value);
                }
                for (int i = 0; i < oreNames.size(); i++) {
                    String ore = oreNames.get(i);
                    if (ore == null) {
                        continue;
                    }
                    if (orePattern != null) {
                        if (orePattern.matcher(ore)
                            .matches()) {
                            return true;
                        }
                    } else if (ore.equalsIgnoreCase(value)) {
                        return true;
                    }
                }
                return false;
            case SEARCH:
                if (value == null || value.isEmpty()) {
                    return false;
                }
                String needle = value.toLowerCase(java.util.Locale.ROOT)
                    .trim();
                if (needle.isEmpty()) {
                    return false;
                }
                java.util.List<String> haystacks = new java.util.ArrayList<String>();
                String id = Item.itemRegistry.getNameForObject(stack.getItem());
                if (id != null) {
                    haystacks.add(id);
                }
                try {
                    String unloc = stack.getItem()
                        .getUnlocalizedName(stack);
                    if (unloc != null) {
                        haystacks.add(unloc);
                    }
                } catch (Throwable ignored) {}
                for (String h : haystacks) {
                    if (h != null && containsWordStart(h.toLowerCase(java.util.Locale.ROOT), needle)) {
                        return true;
                    }
                }
                return false;
            default:
                return false;
        }
    }

    private static boolean containsWordStart(String hay, String needle) {
        if (hay == null || needle == null || needle.isEmpty()) {
            return false;
        }
        int idx = 0;
        while (true) {
            int found = hay.indexOf(needle, idx);
            if (found < 0) {
                return false;
            }
            if (found == 0 || !Character.isLetterOrDigit(hay.charAt(found - 1))) {
                return true;
            }
            idx = found + 1;
        }
    }

    private boolean matchesItem(ItemStack stack) {
        if (item == null) {
            return false;
        }
        ItemStack normalized = normalizeForMatch(stack);
        if (normalized.getItem() != item.getItem()) {
            return false;
        }
        // Tool: ignore wear, keep material/name identity.
        if (ToolLogic.isToolStack(stack) || ToolLogic.isToolStack(item)) {
            ItemKey a = ToolLogic.normalizedToolKey(normalized, ToolLogic.describeKnown(normalized));
            ItemKey b = ToolLogic.normalizedToolKey(item, ToolLogic.describeKnown(item));
            if (a != null && b != null) {
                return a.equals(b);
            }
        }
        ItemKey a = ItemKey.of(normalized);
        ItemKey b = ItemKey.of(item);
        return a != null && a.equals(b);
    }

    /**
     * Normalizes a stack for tag matching/storage: copy count 1, and if it is a tool, strip wear but
     * keep material/name/type.
     */
    public static ItemStack normalizeForMatch(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return null;
        }
        ItemStack copy = copyOne(stack);
        if (ToolLogic.isToolStack(copy)) {
            io.github.miguelsilvaporto.sccport.craft.ToolKind kind = ToolLogic.describeKnown(copy);
            ItemKey normalized = ToolLogic.normalizedToolKey(copy, kind);
            if (normalized != null) {
                return normalized.toStack(1);
            }
        }
        // Plain damageable item (vanilla-style tool/armor): damage is wear, not identity.
        if (copy.getItem()
            .isDamageable() && copy.getMaxDamage() > 0) {
            copy.setItemDamage(0);
        }
        return copy;
    }

    private static ItemStack copyOne(ItemStack stack) {
        ItemStack copy = stack.copy();
        copy.stackSize = 1;
        return copy;
    }

    public NBTTagCompound write() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setBoolean("include", include);
        tag.setByte("type", (byte) type.ordinal());
        if (type == Type.ITEM && item != null) {
            NBTTagCompound itemTag = new NBTTagCompound();
            item.writeToNBT(itemTag);
            tag.setTag("item", itemTag);
        } else if (value != null && !value.isEmpty()) {
            tag.setString("value", value);
        }
        return tag;
    }

    public static TagEntry read(NBTTagCompound tag) {
        if (tag == null) {
            return null;
        }
        boolean include = !tag.hasKey("include") || tag.getBoolean("include");
        int ordinal = tag.getByte("type") & 0xFF;
        Type[] types = Type.values();
        Type type = ordinal >= 0 && ordinal < types.length ? types[ordinal] : Type.ITEM;
        if (type == Type.ITEM) {
            if (!tag.hasKey("item", 10)) {
                return null;
            }
            ItemStack stack = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("item"));
            if (stack == null || stack.getItem() == null) {
                return null;
            }
            return item(include, stack);
        }
        String value = tag.hasKey("value") ? tag.getString("value") : "";
        switch (type) {
            case MOD:
                return mod(include, value);
            case OREDICT:
                return oreDict(include, value);
            case SEARCH:
                return search(include, value);
            default:
                return null;
        }
    }

    public String toText() {
        String prefix = include ? "+" : "-";
        switch (type) {
            case ITEM:
                return prefix + "item:" + itemToText(item);
            case MOD:
                return prefix + "mod:" + value;
            case OREDICT:
                return prefix + "ore:" + value;
            case SEARCH:
                return prefix + "search:" + value;
            default:
                return prefix + "unknown";
        }
    }

    public static TagEntry fromText(String text) {
        if (text == null) {
            return null;
        }
        String t = text.trim();
        if (t.isEmpty()) {
            return null;
        }
        boolean include = true;
        if (t.startsWith("+")) {
            include = true;
            t = t.substring(1)
                .trim();
        } else if (t.startsWith("-")) {
            include = false;
            t = t.substring(1)
                .trim();
        }
        int colon = t.indexOf(':');
        if (colon < 0) {
            return search(include, t);
        }
        String kind = t.substring(0, colon)
            .trim()
            .toLowerCase(java.util.Locale.ROOT);
        String value = t.substring(colon + 1)
            .trim();
        if ("item".equals(kind)) {
            ItemStack stack = itemFromText(value);
            return stack == null ? null : item(include, stack);
        }
        if ("mod".equals(kind)) {
            return mod(include, value);
        }
        if ("ore".equals(kind) || "oredict".equals(kind)) {
            return oreDict(include, value);
        }
        if ("search".equals(kind)) {
            return search(include, value);
        }
        return search(include, t);
    }

    static String itemToText(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return "";
        }
        String name = Item.itemRegistry.getNameForObject(stack.getItem());
        if (name == null) {
            name = String.valueOf(Item.getIdFromItem(stack.getItem()));
        }
        StringBuilder sb = new StringBuilder();
        sb.append(name);
        sb.append('@')
            .append(stack.getItemDamage());
        if (stack.stackTagCompound != null && !stack.stackTagCompound.hasNoTags()) {
            sb.append('@')
                .append(stack.stackTagCompound.toString());
        }
        return sb.toString();
    }

    static ItemStack itemFromText(String text) {
        if (text == null || text.trim()
            .isEmpty()) {
            return null;
        }
        String t = text.trim();
        String name;
        int damage = 0;
        NBTTagCompound nbt = null;
        int firstAt = t.indexOf('@');
        if (firstAt < 0) {
            name = t;
        } else {
            name = t.substring(0, firstAt);
            String rest = t.substring(firstAt + 1);
            int secondAt = rest.indexOf('@');
            String damageText = secondAt < 0 ? rest : rest.substring(0, secondAt);
            try {
                damage = Integer.parseInt(damageText.trim());
            } catch (NumberFormatException e) {
                damage = 0;
            }
            if (secondAt >= 0) {
                String nbtText = rest.substring(secondAt + 1)
                    .trim();
                if (!nbtText.isEmpty()) {
                    try {
                        nbt = (NBTTagCompound) net.minecraft.nbt.JsonToNBT.func_150315_a(nbtText);
                    } catch (Throwable e) {
                        nbt = null;
                    }
                }
            }
        }
        Item item = (Item) Item.itemRegistry.getObject(name);
        if (item == null) {
            try {
                int id = Integer.parseInt(name.trim());
                item = Item.getItemById(id);
            } catch (NumberFormatException e) {
                item = null;
            }
        }
        if (item == null) {
            return null;
        }
        ItemStack stack = new ItemStack(item, 1, damage);
        stack.stackTagCompound = nbt;
        return stack;
    }

    @Override
    public String toString() {
        return toText();
    }
}
