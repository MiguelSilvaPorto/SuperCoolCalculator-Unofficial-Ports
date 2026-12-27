/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Nine-slot item filter adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/ItemFilter.java. 1.7.10 has no item tags, so entries name items by registry id;
 * a leading '!' excludes that item from the list.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

public final class ItemFilter {

    public static final int SLOTS = 9;
    public static final int MAX_LENGTH = 200;

    private final String[] entries = new String[SLOTS];
    private boolean blacklist;

    public int size() {
        return SLOTS;
    }

    public String entry(int slot) {
        return slot >= 0 && slot < SLOTS ? entries[slot] : null;
    }

    public void set(int slot, String value) {
        if (slot < 0 || slot >= SLOTS) {
            return;
        }
        if (value != null) {
            String trimmed = value.trim();
            if (trimmed.isEmpty() || trimmed.length() > MAX_LENGTH) {
                trimmed = null;
            }
            value = trimmed;
        }
        entries[slot] = value;
    }

    public boolean blacklist() {
        return blacklist;
    }

    public void setBlacklist(boolean value) {
        blacklist = value;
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
        for (int i = 0; i < SLOTS; i++) {
            if (entries[i] == null) {
                return i;
            }
        }
        return -1;
    }

    public List<String> positiveEntries() {
        List<String> result = new ArrayList<String>(SLOTS);
        for (String entry : entries) {
            if (entry == null || entry.startsWith("!")) {
                continue;
            }
            if (itemOfEntry(entry) != null) {
                result.add(entry);
            }
        }
        return result;
    }

    public boolean accepts(ItemStack stack) {
        return stack != null && stack.getItem() != null && stack.stackSize > 0 && acceptsItem(stack.getItem());
    }

    public boolean acceptsItem(Item item) {
        if (item == null) {
            return false;
        }
        if (isEmpty()) {
            return true;
        }
        boolean anyAllow = false;
        boolean allowHit = false;
        boolean denyHit = false;
        for (String entry : entries) {
            if (entry == null) {
                continue;
            }
            boolean deny = entry.startsWith("!");
            String body = deny ? entry.substring(1) : entry;
            Item rule = itemOfEntry(body);
            if (rule == null) {
                continue;
            }
            if (deny) {
                if (rule == item) {
                    denyHit = true;
                }
            } else {
                anyAllow = true;
                if (rule == item) {
                    allowHit = true;
                }
            }
        }
        if (denyHit) {
            return blacklist;
        }
        boolean accepted = allowHit || !anyAllow;
        return blacklist != accepted;
    }

    public static String entryFor(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return null;
        }
        String name = Item.itemRegistry.getNameForObject(stack.getItem());
        return name == null ? null : "i:" + name;
    }

    public static Item itemOfEntry(String entry) {
        if (entry == null) {
            return null;
        }
        String body = entry.trim();
        if (body.startsWith("!")) {
            body = body.substring(1);
        }
        if (body.startsWith("i:")) {
            body = body.substring(2);
        }
        if (body.isEmpty() || body.indexOf(':') < 0) {
            return null;
        }
        try {
            Object object = Item.itemRegistry.getObject(body);
            return object instanceof Item ? (Item) object : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static ItemStack stackOfEntry(String entry) {
        Item item = itemOfEntry(entry);
        return item == null ? null : new ItemStack(item, 1, 0);
    }

    public static ItemKey keyOfEntry(String entry) {
        ItemStack stack = stackOfEntry(entry);
        return stack == null ? null : ItemKey.of(stack);
    }

    public void save(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        int last = -1;
        for (int i = 0; i < SLOTS; i++) {
            if (entries[i] != null) {
                last = i;
            }
        }
        if (last >= 0) {
            NBTTagList list = new NBTTagList();
            for (int i = 0; i <= last; i++) {
                list.appendTag(new NBTTagString(entries[i] == null ? "" : entries[i]));
            }
            tag.setTag("filter", list);
        }
        if (blacklist) {
            tag.setBoolean("filterBlacklist", true);
        }
    }

    public void load(NBTTagCompound tag) {
        for (int i = 0; i < SLOTS; i++) {
            entries[i] = null;
        }
        blacklist = false;
        if (tag == null) {
            return;
        }
        if (tag.hasKey("filter", 9)) {
            NBTTagList list = tag.getTagList("filter", 8);
            int count = Math.min(SLOTS, list.tagCount());
            for (int i = 0; i < count; i++) {
                try {
                    String value = list.getStringTagAt(i);
                    entries[i] = value == null || value.isEmpty() ? null : value;
                } catch (Throwable ignored) {
                    entries[i] = null;
                }
            }
        }
        blacklist = tag.getBoolean("filterBlacklist");
    }

    public ItemFilter copy() {
        ItemFilter copy = new ItemFilter();
        System.arraycopy(entries, 0, copy.entries, 0, SLOTS);
        copy.blacklist = blacklist;
        return copy;
    }
}
