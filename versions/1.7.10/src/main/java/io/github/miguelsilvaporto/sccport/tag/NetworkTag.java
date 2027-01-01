package io.github.miguelsilvaporto.sccport.tag;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

/** One player-defined network tag: name, icon, color, contents and optional auto-use rule. */
public final class NetworkTag {

    private String name;
    private ItemStack icon;
    private int color;
    private final List<TagEntry> entries = new ArrayList<TagEntry>();
    private TagRule rule;

    public NetworkTag(String name, ItemStack icon, int color, TagRule rule) {
        this.name = name == null ? "" : name;
        this.icon = icon == null ? null : copyOne(icon);
        this.color = color & 0xFFFFFF;
        this.rule = rule == null ? TagRule.NONE : rule;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name == null ? "" : name;
    }

    public ItemStack getIcon() {
        return icon == null ? null : copyOne(icon);
    }

    public void setIcon(ItemStack icon) {
        this.icon = icon == null ? null : copyOne(icon);
    }

    public int getColor() {
        return color;
    }

    public void setColor(int color) {
        this.color = color & 0xFFFFFF;
    }

    public List<TagEntry> getEntries() {
        return Collections.unmodifiableList(entries);
    }

    public void setEntries(List<TagEntry> newEntries) {
        entries.clear();
        if (newEntries != null) {
            for (TagEntry entry : newEntries) {
                if (entry != null) {
                    entries.add(entry);
                }
            }
        }
    }

    public void addEntry(TagEntry entry) {
        if (entry != null) {
            entries.add(entry);
        }
    }

    public TagRule getRule() {
        return rule == null ? TagRule.NONE : rule;
    }

    public void setRule(TagRule rule) {
        this.rule = rule == null ? TagRule.NONE : rule;
    }

    /**
     * True when this tag's contents match the given stack. No entries means "matches nothing" (an
     * order-only/label tag with no content rule).
     */
    public boolean matches(ItemStack stack, String modId, List<String> oreNames, String displayName) {
        if (entries.isEmpty() || stack == null || stack.getItem() == null) {
            return false;
        }
        boolean hasInclude = false;
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i)
                .isInclude()) {
                hasInclude = true;
                break;
            }
        }
        boolean matched = !hasInclude; // blacklist-only: start matched
        for (int i = 0; i < entries.size(); i++) {
            TagEntry entry = entries.get(i);
            if (entry.matches(stack, modId, oreNames, displayName)) {
                matched = entry.isInclude();
            }
        }
        return matched;
    }

    public NBTTagCompound write() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("name", name == null ? "" : name);
        tag.setInteger("color", color);
        if (icon != null) {
            NBTTagCompound iconTag = new NBTTagCompound();
            icon.writeToNBT(iconTag);
            tag.setTag("icon", iconTag);
        }
        tag.setTag("rule", getRule().write());
        NBTTagList list = new NBTTagList();
        for (int i = 0; i < entries.size(); i++) {
            list.appendTag(
                entries.get(i)
                    .write());
        }
        tag.setTag("entries", list);
        return tag;
    }

    public static NetworkTag read(NBTTagCompound tag) {
        if (tag == null) {
            return null;
        }
        String name = tag.hasKey("name") ? tag.getString("name") : "";
        int color = tag.hasKey("color") ? tag.getInteger("color") : 0xFFFFFF;
        ItemStack icon = null;
        if (tag.hasKey("icon", 10)) {
            icon = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("icon"));
            if (icon != null && icon.getItem() == null) {
                icon = null;
            }
        }
        TagRule rule = TagRule.read(tag.getCompoundTag("rule"));
        NetworkTag out = new NetworkTag(name, icon, color, rule);
        NBTTagList list = tag.getTagList("entries", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            TagEntry entry = TagEntry.read(list.getCompoundTagAt(i));
            if (entry != null) {
                out.entries.add(entry);
            }
        }
        return out;
    }

    /** A copy with short enough texts and not too many entries. */
    NetworkTag withinLimits() {
        NetworkTag out = new NetworkTag(shorten(name.trim(), NetworkTags.MAX_NAME), icon, color, rule);
        for (TagEntry entry : entries) {
            if (out.entries.size() < NetworkTags.MAX_ENTRIES_PER_TAG) {
                String value = entry.getValue();
                if (entry.getType() == TagEntry.Type.ITEM ? entry.getItem() != null
                    : !value.isEmpty() && value.length() <= NetworkTags.MAX_VALUE) {
                    out.entries.add(entry);
                }
            }
        }
        return out;
    }

    private static String shorten(String text, int length) {
        return text.length() > length ? text.substring(0, length) : text;
    }

    public NetworkTag copy() {
        NetworkTag out = new NetworkTag(name, icon, color, rule);
        for (int i = 0; i < entries.size(); i++) {
            out.entries.add(entries.get(i));
        }
        return out;
    }

    private static ItemStack copyOne(ItemStack stack) {
        ItemStack copy = stack.copy();
        copy.stackSize = 1;
        return copy;
    }
}
