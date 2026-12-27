/*
 * Part of Super Cool Calculator (Unofficial Port).
 * 1.7.10 filter helpers of the Breaking Calculator: exact block entries keep metadata and tag
 * entries keep the icon stack's metadata so cycling ore dictionary names never loses the block
 * kind. Adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), Screens.SccGhostSlots.
 */
package io.github.miguelsilvaporto.sccport.breaking;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

import io.github.miguelsilvaporto.sccport.storage.ItemFilter;

/** Filter entry parsing, block/tag validation, icon resolution and ore-dictionary cycling. */
public final class BreakingFilters {

    public static final int SLOTS = 27;

    private BreakingFilters() {}

    public static boolean isBlockItem(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        Block block = Block.getBlockFromItem(stack.getItem());
        return block != null && block != Blocks.air;
    }

    public static boolean isBlockEntry(String entry) {
        return isBlockItem(iconStack(entry));
    }

    /** Exact metadata-preserving entry of a block stack: x:<id>|<damage>[|<base64 NBT>]. */
    public static String entryForStack(ItemStack stack) {
        if (!isBlockItem(stack)) {
            return null;
        }
        return ItemFilter.exactEntry(stack);
    }

    /** Icon stack of an entry; x: and t:@ entries keep their damage; null when unreadable. */
    public static ItemStack iconStack(String entry) {
        String body = ItemFilter.body(entry);
        if (body == null || body.length() < 3) {
            return null;
        }
        if (body.startsWith("x:")) {
            String rest = body.substring(2);
            int first = rest.indexOf('|');
            String id = first < 0 ? rest : rest.substring(0, first);
            int damage = 0;
            if (first >= 0) {
                int second = rest.indexOf('|', first + 1);
                String text = second < 0 ? rest.substring(first + 1) : rest.substring(first + 1, second);
                try {
                    damage = Integer.parseInt(text);
                } catch (NumberFormatException ignored) {
                    damage = 0;
                }
            }
            Item item = ItemFilter.itemOf(id);
            return item == null ? null : new ItemStack(item, 1, damage);
        }
        if (body.startsWith("i:")) {
            Item item = ItemFilter.itemOf(body.substring(2));
            return item == null ? null : new ItemStack(item, 1, 0);
        }
        if (body.startsWith("t:")) {
            String rest = body.substring(2);
            int at = rest.indexOf('@');
            if (at < 0) {
                return null;
            }
            String icon = rest.substring(at + 1);
            int bar = icon.indexOf('|');
            String id = bar < 0 ? icon : icon.substring(0, bar);
            int damage = 0;
            if (bar >= 0) {
                try {
                    damage = Integer.parseInt(icon.substring(bar + 1));
                } catch (NumberFormatException ignored) {
                    damage = 0;
                }
            }
            Item item = ItemFilter.itemOf(id);
            return item == null ? null : new ItemStack(item, 1, damage);
        }
        return null;
    }

    public static List<String> tagsOf(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return Collections.emptyList();
        }
        List<String> names = new ArrayList<String>();
        try {
            int[] ids = OreDictionary.getOreIDs(stack);
            if (ids != null) {
                for (int id : ids) {
                    String name = OreDictionary.getOreName(id);
                    if (name != null && !name.isEmpty() && !"Unknown".equals(name) && !names.contains(name)) {
                        names.add(name);
                    }
                }
            }
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
        Collections.sort(names);
        return names;
    }

    /** Builds t:<pattern>@<id>[|<damage>] so the icon keeps the stack's metadata. */
    public static String tagEntry(String pattern, ItemStack icon) {
        if (pattern == null || pattern.trim()
            .isEmpty()) {
            return null;
        }
        String clean = pattern.trim()
            .replace(' ', '_');
        if (icon == null || icon.getItem() == null) {
            return ItemFilter.tagEntry(clean);
        }
        String id = ItemFilter.itemId(icon.getItem());
        if (id == null) {
            return ItemFilter.tagEntry(clean);
        }
        int damage = icon.getItemDamage();
        return "t:" + clean + "@" + id + (damage == 0 ? "" : "|" + damage);
    }

    public static String tagPattern(String entry) {
        String body = ItemFilter.body(entry);
        return body == null ? null : ItemFilter.tagOf(body);
    }

    /** Duplicate key: tags ignore allow/deny and icon/damage; explicit entries stay raw. */
    public static String ruleOf(String entry) {
        if (entry == null) {
            return null;
        }
        String trimmed = entry.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        String tag = ItemFilter.tagOf(trimmed);
        return tag == null ? trimmed : "t:" + tag;
    }

    public static String normalize(String entry) {
        if (entry == null) {
            return null;
        }
        String trimmed = entry.trim();
        if (trimmed.isEmpty() || trimmed.length() > ItemFilter.maxLength(trimmed)) {
            return null;
        }
        return trimmed;
    }

    /**
     * Scrolls through [block, tag1, tag2...] for a filter icon. Forward is direction -1 (wheel
     * up), backward is +1. Returns the exact block entry after the last tag, and from the block
     * entry another wheel step wraps to the opposite end.
     */
    public static String cycleTag(ItemStack icon, String current, int direction) {
        if (icon == null || icon.getItem() == null) {
            return current;
        }
        List<String> tags = tagsOf(icon);
        if (tags.isEmpty()) {
            return current;
        }
        String exact = entryForStack(new ItemStack(icon.getItem(), 1, icon.getItemDamage()));
        List<String> ring = new ArrayList<String>(tags.size() + 1);
        if (exact != null) {
            ring.add(exact);
        }
        for (String tag : tags) {
            String entry = tagEntry(tag, icon);
            if (entry != null) {
                ring.add(entry);
            }
        }
        if (ring.size() <= 1) {
            return current;
        }
        int index = -1;
        String body = ItemFilter.body(current);
        String tag = body == null ? null : ItemFilter.tagOf(body);
        if (tag != null) {
            for (int i = 0; i < ring.size(); i++) {
                String candidate = tagPattern(ring.get(i));
                if (tag.equals(candidate)) {
                    index = i;
                    break;
                }
            }
        } else if (body != null) {
            for (int i = 0; i < ring.size(); i++) {
                String candidate = ItemFilter.body(ring.get(i));
                if (body.equals(candidate)) {
                    index = i;
                    break;
                }
            }
        }
        int step = direction < 0 ? 1 : -1;
        if (index < 0) {
            index = direction < 0 ? 0 : 1;
        } else {
            index = Math.floorMod(index + step, ring.size());
        }
        String next = ring.get(index);
        boolean deny = ItemFilter.denied(current);
        return deny ? ItemFilter.flip(next) : next;
    }

    /** True when any deny entry matches the stack using ItemFilter's own matching rules. */
    public static boolean vetoed(String[] entries, ItemStack stack) {
        if (entries == null || stack == null) {
            return false;
        }
        for (String entry : entries) {
            if (entry != null && ItemFilter.denied(entry)) {
                ItemFilter matcher = new ItemFilter(1);
                matcher.set(0, ItemFilter.body(entry));
                if (matcher.accepts(stack)) {
                    return true;
                }
            }
        }
        return false;
    }
}
