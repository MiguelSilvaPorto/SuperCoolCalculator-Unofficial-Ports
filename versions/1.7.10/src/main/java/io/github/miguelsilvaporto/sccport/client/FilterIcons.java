package io.github.miguelsilvaporto.sccport.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import net.minecraft.client.resources.I18n;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.storage.ItemFilter;

/** What a filter slot shows: the item itself, or in turn every item that a typed pattern lets through. */
@SideOnly(Side.CLIENT)
public final class FilterIcons {

    private static final int MOST = 256;
    private static final long TURN_MILLIS = 900L;
    private static final int NAMES_SHOWN = 6;
    private static final Map<String, List<ItemStack>> KNOWN = new HashMap<String, List<ItemStack>>();

    private FilterIcons() {}

    /** The items a pattern of ore dictionary names stands for; empty when it means nothing. */
    public static List<ItemStack> matching(String pattern) {
        if (pattern == null || pattern.trim()
            .isEmpty()) {
            return Collections.emptyList();
        }
        List<ItemStack> known = KNOWN.get(pattern);
        if (known != null) {
            return known;
        }
        List<ItemStack> found = new ArrayList<ItemStack>();
        java.util.Set<String> seen = new java.util.HashSet<String>();
        Pattern names = ItemFilter.glob(pattern);
        for (String name : OreDictionary.getOreNames()) {
            if (name == null || !names.matcher(name)
                .matches()) {
                continue;
            }
            for (ItemStack ore : OreDictionary.getOres(name)) {
                if (found.size() < MOST) {
                    add(found, seen, ore);
                }
            }
        }
        if (KNOWN.size() >= 128) {
            KNOWN.clear();
        }
        KNOWN.put(pattern, found);
        return found;
    }

    private static void add(List<ItemStack> found, java.util.Set<String> seen, ItemStack ore) {
        if (ore == null || ore.getItem() == null) {
            return;
        }
        List<ItemStack> kinds = new ArrayList<ItemStack>();
        if (ore.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
            try {
                ore.getItem()
                    .getSubItems(ore.getItem(), null, kinds);
            } catch (Throwable ignored) {
                kinds.clear();
            }
            if (kinds.isEmpty()) {
                kinds.add(new ItemStack(ore.getItem(), 1, 0));
            }
        } else {
            kinds.add(new ItemStack(ore.getItem(), 1, ore.getItemDamage()));
        }
        for (ItemStack kind : kinds) {
            if (kind != null && kind.getItem() != null
                && found.size() < MOST
                && seen.add(Item.getIdFromItem(kind.getItem()) + ":" + kind.getItemDamage())) {
                found.add(kind);
            }
        }
    }

    /** The picture for this moment, or null when the entry stands for nothing. */
    public static ItemStack icon(String entry) {
        String tag = ItemFilter.tagOf(entry);
        if (tag == null || ItemFilter.iconOf(entry) != null) {
            Item item = ItemFilter.iconOf(entry);
            return item == null ? null : new ItemStack(item, 1, damageOf(entry));
        }
        List<ItemStack> all = matching(tag);
        return all.isEmpty() ? null : all.get((int) (System.currentTimeMillis() / TURN_MILLIS % all.size()));
    }

    static int damageOf(String entry) {
        String body = ItemFilter.body(entry);
        if (body == null || !body.startsWith("x:")) {
            return 0;
        }
        String[] parts = body.split("\\|", 3);
        try {
            return parts.length < 2 ? 0 : Integer.parseInt(parts[1]);
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    /** True for a typed pattern that no item has. */
    public static boolean meansNothing(String entry) {
        String tag = ItemFilter.tagOf(entry);
        return tag != null && matching(tag).isEmpty();
    }

    /** What was typed, or with stars around it when only that finds something: "*ingot" means every ingot. */
    public static String meant(String typed) {
        if (!matching(typed).isEmpty()) {
            return typed;
        }
        String core = typed.replaceAll("^\\*+|\\*+$", "");
        String wide = "*" + core + "*";
        return core.isEmpty() || matching(wide).isEmpty() ? typed : wide;
    }

    /** Lines for the description: how many items pass and the first of their names. */
    public static List<String> lines(String entry) {
        String tag = ItemFilter.tagOf(entry);
        List<String> lines = new ArrayList<String>();
        if (tag == null) {
            return lines;
        }
        List<ItemStack> all = matching(tag);
        if (all.isEmpty()) {
            lines.add("\u00a7c" + I18n.format("scc.gui.connector.filter.nothing"));
            return lines;
        }
        lines.add(
            "\u00a7a" + I18n.format(
                "scc.gui.connector.filter.passes",
                all.size() >= MOST ? MOST + "+" : String.valueOf(all.size())));
        java.util.Set<String> names = new java.util.LinkedHashSet<String>();
        for (ItemStack stack : all) {
            if (names.size() > NAMES_SHOWN) {
                break;
            }
            names.add(stack.getDisplayName());
        }
        int shown = 0;
        for (String name : names) {
            lines.add(shown++ < NAMES_SHOWN ? "\u00a77 " + name : "\u00a78 ...");
        }
        return lines;
    }
}
