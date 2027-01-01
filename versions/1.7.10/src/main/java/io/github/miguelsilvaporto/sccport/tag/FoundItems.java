package io.github.miguelsilvaporto.sccport.tag;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

/**
 * The items that a searched word meant to the player who typed it. Item names exist in the player's language only on
 * the player's side, so the word is looked up there once and the server gets the items themselves. Unchangeable.
 */
public final class FoundItems {

    /** In place of a damage value: every damage value of the item. */
    public static final int ANY_DAMAGE = -1;
    public static final int MAX = 4096;
    public static final FoundItems NONE = new FoundItems(Collections.<String, TreeSet<Integer>>emptyMap());

    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern FORMATTING = Pattern.compile("\u00a7.");

    private final Map<String, TreeSet<Integer>> byName;
    private final int size;
    private volatile Map<Item, TreeSet<Integer>> byItem;

    private FoundItems(Map<String, TreeSet<Integer>> byName) {
        this.byName = byName;
        int count = 0;
        for (TreeSet<Integer> damages : byName.values()) {
            count += damages.size();
        }
        this.size = count;
    }

    public int size() {
        return size;
    }

    public boolean contains(ItemStack stack) {
        if (size == 0 || stack == null || stack.getItem() == null) {
            return false;
        }
        Map<Item, TreeSet<Integer>> items = byItem;
        if (items == null) {
            items = new IdentityHashMap<Item, TreeSet<Integer>>();
            for (Map.Entry<String, TreeSet<Integer>> entry : byName.entrySet()) {
                Object item = Item.itemRegistry.getObject(entry.getKey());
                if (item instanceof Item) {
                    items.put((Item) item, entry.getValue());
                }
            }
            byItem = items;
        }
        TreeSet<Integer> damages = items.get(stack.getItem());
        return damages != null && (damages.contains(ANY_DAMAGE) || damages.contains(stack.getItemDamage()));
    }

    NBTTagList write() {
        NBTTagList list = new NBTTagList();
        for (Map.Entry<String, TreeSet<Integer>> entry : byName.entrySet()) {
            int[] damages = new int[entry.getValue()
                .size()];
            int i = 0;
            for (Integer damage : entry.getValue()) {
                damages[i++] = damage;
            }
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("id", entry.getKey());
            tag.setIntArray("damage", damages);
            list.appendTag(tag);
        }
        return list;
    }

    static FoundItems read(NBTTagList list) {
        if (list == null || list.tagCount() == 0) {
            return NONE;
        }
        Builder builder = new Builder();
        for (int i = 0; i < list.tagCount() && !builder.full(); i++) {
            NBTTagCompound tag = list.getCompoundTagAt(i);
            for (int damage : tag.getIntArray("damage")) {
                builder.add(tag.getString("id"), damage);
            }
        }
        return builder.build();
    }

    /** Lower case, without accents and colour codes, so that "minerio" finds "Minério". */
    public static String fold(String text) {
        if (text == null) {
            return "";
        }
        String plain = FORMATTING.matcher(text)
            .replaceAll("");
        return MARKS.matcher(Normalizer.normalize(plain, Normalizer.Form.NFD))
            .replaceAll("")
            .toLowerCase(Locale.ROOT)
            .trim();
    }

    /** True when a word of {@code text} starts with {@code word}; "ore" is not in "store". Both folded. */
    public static boolean hasWord(String text, String word) {
        if (text == null || word == null || word.isEmpty()) {
            return false;
        }
        for (int at = text.indexOf(word); at >= 0; at = text.indexOf(word, at + 1)) {
            if (at == 0 || !Character.isLetterOrDigit(text.charAt(at - 1))) {
                return true;
            }
        }
        return false;
    }

    public static final class Builder {

        private final Map<String, TreeSet<Integer>> byName = new TreeMap<String, TreeSet<Integer>>();
        private int count;

        public boolean full() {
            return count >= MAX;
        }

        public void add(String id, int damage) {
            if (id == null || id.isEmpty() || id.length() > 256 || full()) {
                return;
            }
            TreeSet<Integer> damages = byName.get(id);
            if (damages == null) {
                damages = new TreeSet<Integer>();
                byName.put(id, damages);
            }
            if (damages.add(damage)) {
                count++;
            }
        }

        public FoundItems build() {
            return count == 0 ? NONE : new FoundItems(byName);
        }
    }

    /** All items with their names as this player reads them; filled in small steps because packs have very many. */
    public static final class Names {

        private final List<Item> waiting = new ArrayList<Item>();
        private final List<String> names = new ArrayList<String>();
        private final List<String> ids = new ArrayList<String>();
        private final List<Integer> damages = new ArrayList<Integer>();
        private int next;

        public Names(Iterable<?> items) {
            for (Object item : items) {
                if (item instanceof Item) {
                    waiting.add((Item) item);
                }
            }
        }

        public boolean ready() {
            return next >= waiting.size();
        }

        /** Reads names for about this long. */
        public void step(long nanos) {
            long end = System.nanoTime() + nanos;
            while (!ready() && System.nanoTime() - end < 0L) {
                read(waiting.get(next++));
            }
        }

        private void read(Item item) {
            String id = Item.itemRegistry.getNameForObject(item);
            if (id == null) {
                return;
            }
            if (!item.getHasSubtypes()) {
                name(id, ANY_DAMAGE, new ItemStack(item));
                return;
            }
            List<ItemStack> all = new ArrayList<ItemStack>();
            try {
                item.getSubItems(item, item.getCreativeTab(), all);
            } catch (Throwable broken) {
                all.clear();
            }
            if (all.isEmpty()) {
                all.add(new ItemStack(item));
            }
            for (ItemStack stack : all) {
                if (stack != null && stack.getItem() == item) {
                    name(id, stack.getItemDamage(), stack);
                }
            }
        }

        private void name(String id, int damage, ItemStack stack) {
            String name;
            try {
                name = fold(stack.getDisplayName());
            } catch (Throwable broken) {
                return;
            }
            if (!name.isEmpty()) {
                names.add(name);
                ids.add(id);
                damages.add(damage);
            }
        }

        /** What the word means; call it when {@link #ready()}. */
        public FoundItems find(String word) {
            String wanted = fold(word);
            Builder builder = new Builder();
            for (int i = 0; i < names.size() && !builder.full(); i++) {
                if (hasWord(names.get(i), wanted)) {
                    builder.add(ids.get(i), damages.get(i));
                }
            }
            return builder.build();
        }
    }
}
