/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Reversible 9x/4x recipe pair table and atomic network operations adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), network/AutoCompress.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.craft;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Auto-compression: pack lower items into higher reversible crafting tiers and unpack back. */
public final class AutoCompress {

    public static final String NO_COMPRESS = "scc_no_compress";
    public static final int OFF = 0;
    public static final int MAX = 1;
    public static final int KEEP_64 = 2;
    public static final int KEEP_256 = 3;
    public static final int MODES = 4;
    private static final int[] KEEP = { 0, 0, 64, 256 };
    private static final int MAX_DEPTH = 8;
    public static final int OPS_PER_SECOND = 8;

    public interface HomelessSink {

        void drop(ItemKey item, long amount);
    }

    private AutoCompress() {}

    public static int keepOf(int mode) {
        return mode >= 0 && mode < KEEP.length ? KEEP[mode] : 0;
    }

    public static final class Pair {

        private final ItemKey lower;
        private final ItemKey upper;
        private final int count;

        public Pair(ItemKey lower, ItemKey upper, int count) {
            this.lower = lower;
            this.upper = upper;
            this.count = count;
        }

        public ItemKey lower() {
            return lower;
        }

        public ItemKey upper() {
            return upper;
        }

        public int count() {
            return count;
        }
    }

    public static final class Table {

        private final Map<ItemKey, Pair> byLower;
        private final List<Pair> pairs;

        public Table(Map<ItemKey, Pair> byLower, List<Pair> pairs) {
            this.byLower = Collections.unmodifiableMap(new LinkedHashMap<ItemKey, Pair>(byLower));
            this.pairs = Collections.unmodifiableList(new ArrayList<Pair>(pairs));
        }

        public List<Pair> pairs() {
            return pairs;
        }

        public Pair pairFor(ItemKey lower) {
            return lower == null ? null : byLower.get(lower);
        }

        public Pair pairProducing(ItemKey upper) {
            if (upper == null) {
                return null;
            }
            for (Pair pair : pairs) {
                if (upper.equals(pair.upper())) {
                    return pair;
                }
            }
            return null;
        }

        public boolean isEmpty() {
            return pairs.isEmpty();
        }
    }

    public static final Table EMPTY = new Table(Collections.<ItemKey, Pair>emptyMap(), Collections.<Pair>emptyList());
    private static final Map<RecipeSource, Table> CACHE = Collections
        .synchronizedMap(new WeakHashMap<RecipeSource, Table>());

    /** Cached table for a recipe source; empty when the source is not ready yet. */
    public static Table table(RecipeSource source) {
        if (source == null || !source.isReady()) {
            return EMPTY;
        }
        synchronized (CACHE) {
            Table cached = CACHE.get(source);
            if (cached != null) {
                return cached;
            }
        }
        Table built = build(source);
        synchronized (CACHE) {
            CACHE.put(source, built);
        }
        return built;
    }

    public static void clearCache() {
        CACHE.clear();
    }

    private static final class Rev {

        final ItemKey lower;
        final int count;

        Rev(ItemKey lower, int count) {
            this.lower = lower;
            this.count = count;
        }
    }

    /** Builds the unique reversible 9/4 tables from table crafting recipes. */
    public static Table build(RecipeSource source) {
        if (source == null || !source.isReady()) {
            return EMPTY;
        }
        Map<ItemKey, List<Rev>> uncraft = new LinkedHashMap<ItemKey, List<Rev>>();
        List<CraftRecipe> compress = new ArrayList<CraftRecipe>();
        Set<ItemKey> keys = new LinkedHashSet<ItemKey>();
        Set<ItemKey> outputs = source.outputKeys();
        if (outputs != null) {
            keys.addAll(outputs);
        }
        for (ItemKey output : keys) {
            if (output == null) {
                continue;
            }
            List<CraftRecipe> recipes = source.recipesFor(output);
            if (recipes == null) {
                continue;
            }
            for (CraftRecipe recipe : recipes) {
                if (recipe == null || recipe.getMachineType() != null) {
                    continue;
                }
                List<Ingredient> ingredients = new ArrayList<Ingredient>(recipe.getIngredients());
                // Drop empty slots if a converter kept invalid entries.
                for (int i = ingredients.size() - 1; i >= 0; i--) {
                    Ingredient ingredient = ingredients.get(i);
                    if (ingredient == null || ingredient.getAccepted()
                        .isEmpty()) {
                        ingredients.remove(i);
                    }
                }
                int resultCount = recipe.getOutputCount();
                ItemKey result = recipe.getOutputKey();
                if (result == null || result.getTag() != null) {
                    continue;
                }
                if (ingredients.size() == 1 && (resultCount == 9 || resultCount == 4)) {
                    for (ItemStack accepted : ingredients.get(0)
                        .getAccepted()) {
                        if (accepted == null || accepted.getItem() == null
                            || accepted.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
                            continue;
                        }
                        ItemKey upper = ItemKey.of(accepted);
                        if (upper == null || upper.getTag() != null || upper.equals(result) || isNoCompress(upper)) {
                            continue;
                        }
                        List<Rev> list = uncraft.get(upper);
                        if (list == null) {
                            list = new ArrayList<Rev>(2);
                            uncraft.put(upper, list);
                        }
                        list.add(new Rev(result, resultCount));
                    }
                } else if ((ingredients.size() == 9 || ingredients.size() == 4) && resultCount == 1) {
                    compress.add(recipe);
                }
            }
        }
        // Group candidate pairs by upper, then by lower, choosing one deterministic pair each time.
        Map<ItemKey, Set<Pair>> byUpper = new LinkedHashMap<ItemKey, Set<Pair>>();
        for (CraftRecipe recipe : compress) {
            ItemKey upper = recipe.getOutputKey();
            List<Rev> revs = uncraft.get(upper);
            if (upper == null || upper.getTag() != null || revs == null || isNoCompress(upper)) {
                continue;
            }
            for (Rev rev : revs) {
                if (rev.lower.equals(upper) || rev.count != recipe.getIngredients()
                    .size()) {
                    continue;
                }
                boolean valid = true;
                for (Ingredient ingredient : recipe.getIngredients()) {
                    if (ingredient == null || !ingredient.matches(rev.lower.toStack(1))) {
                        valid = false;
                        break;
                    }
                }
                if (valid) {
                    Pair pair = new Pair(rev.lower, upper, rev.count);
                    Set<Pair> set = byUpper.get(upper);
                    if (set == null) {
                        set = new LinkedHashSet<Pair>();
                        byUpper.put(upper, set);
                    }
                    set.add(pair);
                }
            }
        }
        List<Pair> uniqueUpper = new ArrayList<Pair>();
        for (Set<Pair> set : byUpper.values()) {
            Pair chosen = unique(set, true);
            if (chosen != null) {
                uniqueUpper.add(chosen);
            }
        }
        Map<ItemKey, Set<Pair>> byLower = new LinkedHashMap<ItemKey, Set<Pair>>();
        Set<Pair> allowed = new LinkedHashSet<Pair>(uniqueUpper);
        for (Pair pair : uniqueUpper) {
            Set<Pair> set = byLower.get(pair.lower());
            if (set == null) {
                set = new LinkedHashSet<Pair>();
                byLower.put(pair.lower(), set);
            }
            set.add(pair);
        }
        List<Pair> chosen = new ArrayList<Pair>();
        for (Set<Pair> set : byLower.values()) {
            Set<Pair> keep = new LinkedHashSet<Pair>();
            for (Pair pair : set) {
                if (allowed.contains(pair) && !isNoCompress(pair.lower())) {
                    keep.add(pair);
                }
            }
            Pair chosenPair = unique(keep, false);
            if (chosenPair != null) {
                chosen.add(chosenPair);
            }
        }
        // Reject cycles and chains deeper than 8, like the original.
        Map<ItemKey, Pair> map = new LinkedHashMap<ItemKey, Pair>();
        for (Pair pair : chosen) {
            map.put(pair.lower(), pair);
        }
        for (Pair pair : new ArrayList<Pair>(map.values())) {
            ItemKey cursor = pair.upper();
            int steps = 0;
            boolean loop = false;
            while (cursor != null && steps < MAX_DEPTH) {
                if (cursor.equals(pair.lower())) {
                    loop = true;
                    break;
                }
                Pair next = map.get(cursor);
                cursor = next == null ? null : next.upper();
                steps++;
            }
            if (loop || steps >= MAX_DEPTH) {
                map.remove(pair.lower());
            }
        }
        List<Pair> ordered = new ArrayList<Pair>(map.values());
        final Map<ItemKey, Pair> pairs = map;
        final Map<ItemKey, Integer> depth = new LinkedHashMap<ItemKey, Integer>();
        for (Pair pair : ordered) {
            depth.put(pair.lower(), Integer.valueOf(belowOf(pair.lower(), pairs, 0)));
        }
        ordered.sort(new Comparator<Pair>() {

            @Override
            public int compare(Pair first, Pair second) {
                int byDepth = Integer.compare(
                    depth.get(first.lower())
                        .intValue(),
                    depth.get(second.lower())
                        .intValue());
                return byDepth != 0 ? byDepth
                    : keyName(first.lower()).compareTo(keyName(second.lower()));
            }
        });
        return new Table(map, ordered);
    }

    private static Pair unique(Set<Pair> set, boolean preferLower) {
        if (set == null || set.isEmpty()) {
            return null;
        }
        if (set.size() == 1) {
            return set.iterator()
                .next();
        }
        Pair best = null;
        String bestName = null;
        for (Pair pair : set) {
            String name = (preferLower ? keyName(pair.lower()) : keyName(pair.upper())) + "|"
                + keyName(pair.lower())
                + "|"
                + keyName(pair.upper());
            if (best == null || name.compareTo(bestName) < 0) {
                best = pair;
                bestName = name;
            }
        }
        return best;
    }

    private static int belowOf(ItemKey item, Map<ItemKey, Pair> pairs, int depth) {
        if (depth > MAX_DEPTH) {
            return 0;
        }
        for (Pair pair : pairs.values()) {
            if (pair.upper()
                .equals(item)) {
                return 1 + belowOf(pair.lower(), pairs, depth + 1);
            }
        }
        return 0;
    }

    private static String keyName(ItemKey key) {
        if (key == null || key.getItem() == null) {
            return "";
        }
        String name;
        try {
            name = key.getItem()
                .getUnlocalizedName();
        } catch (RuntimeException e) {
            name = "";
        }
        return name + "|" + key.getDamage();
    }

    /** True when the item has the Ore Dictionary name scc_no_compress. */
    public static boolean isNoCompress(ItemKey key) {
        if (key == null || key.getItem() == null) {
            return true;
        }
        try {
            ItemStack stack = key.toStack(1);
            int[] ids = OreDictionary.getOreIDs(stack);
            for (int id : ids) {
                if (NO_COMPRESS.equals(OreDictionary.getOreName(id))) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
            // outside the game there is no ore dictionary
        }
        return false;
    }

    /** Packs at most {@code maxOps} times; returns the number of successful pack operations. */
    public static int pack(NetworkView view, Table table, int mode, int maxOps, HomelessSink sink) {
        if (view == null || table == null || mode <= OFF || maxOps <= 0) {
            return 0;
        }
        int keep = keepOf(mode);
        int done = 0;
        Map<ItemKey, Long> stock = view.list();
        boolean progress = true;
        while (done < maxOps && progress) {
            progress = false;
            for (Pair pair : table.pairs()) {
                if (done >= maxOps) {
                    break;
                }
                long lowerHave = count(stock, pair.lower());
                if (lowerHave < pair.count() || lowerHave - pair.count() < keep) {
                    continue;
                }
                if (packOnce(view, pair, sink)) {
                    done++;
                    stock = view.list();
                    progress = true;
                }
            }
        }
        return done;
    }

    public static int pack(NetworkView view, Table table, int mode, int maxOps) {
        return pack(view, table, mode, maxOps, null);
    }

    /** Unpacks at most {@code maxOps} upper items into their lower tier. */
    public static int unpack(NetworkView view, Table table, ItemKey lower, int maxOps, HomelessSink sink) {
        if (view == null || table == null || lower == null || maxOps <= 0) {
            return 0;
        }
        Pair pair = table.pairFor(lower);
        if (pair == null) {
            return 0;
        }
        int done = 0;
        while (done < maxOps) {
            long upperHave = count(view.list(), pair.upper());
            if (upperHave <= 0L) {
                break;
            }
            if (unpackOnce(view, pair, sink)) {
                done++;
            } else {
                break;
            }
        }
        return done;
    }

    public static int unpack(NetworkView view, Table table, ItemKey lower, int maxOps) {
        return unpack(view, table, lower, maxOps, null);
    }

    /** Extracts one upper item and inserts the lower items atomically; restores on failure. */
    public static boolean unpackOnce(NetworkView view, Pair pair, HomelessSink sink) {
        if (view == null || pair == null) {
            return false;
        }
        // Check that the lower output fits before taking the upper item.
        ItemStack lowerStack = pair.lower()
            .toStack(pair.count());
        if (!canInsert(view, lowerStack.copy())) {
            return false;
        }
        ItemStack taken = view.extract(pair.upper(), 1, false);
        if (taken == null || taken.stackSize != 1) {
            if (taken != null && taken.stackSize > 0) {
                restore(view, taken, sink);
            }
            return false;
        }
        ItemStack remaining = view.insert(lowerStack, false);
        if (remaining != null && remaining.stackSize > 0) {
            // Roll back as much as possible; never lose the upper item.
            int inserted = pair.count() - remaining.stackSize;
            if (inserted > 0) {
                ItemStack back = view.extract(pair.lower(), inserted, false);
                if (back != null && back.stackSize > 0) {
                    restore(view, back, sink);
                }
            }
            restore(view, taken, sink);
            return false;
        }
        return true;
    }

    /** Extracts count lower items and inserts one upper item atomically; restores on failure. */
    public static boolean packOnce(NetworkView view, Pair pair, HomelessSink sink) {
        if (view == null || pair == null) {
            return false;
        }
        ItemStack upperStack = pair.upper()
            .toStack(1);
        if (!canInsert(view, upperStack.copy())) {
            return false;
        }
        ItemStack lowerStack = pair.lower()
            .toStack(pair.count());
        if (view.count(pair.lower()) < pair.count()) {
            return false;
        }
        ItemStack taken = view.extract(pair.lower(), pair.count(), false);
        if (taken == null || taken.stackSize != pair.count()) {
            if (taken != null && taken.stackSize > 0) {
                restore(view, taken, sink);
            }
            return false;
        }
        ItemStack remaining = view.insert(upperStack, false);
        if (remaining != null && remaining.stackSize > 0) {
            // The upper item could not be fully inserted after all: put the lower items back.
            restore(view, taken, sink);
            restore(view, remaining, sink);
            return false;
        }
        return true;
    }

    private static boolean canInsert(NetworkView view, ItemStack stack) {
        ItemStack left = view.insert(stack, true);
        return left == null || left.stackSize <= 0;
    }

    private static void restore(NetworkView view, ItemStack stack, HomelessSink sink) {
        if (stack == null || stack.stackSize <= 0) {
            return;
        }
        ItemStack copy = stack.copy();
        ItemStack left = view.insertReadable(copy, false);
        if (left != null && left.stackSize > 0) {
            if (sink != null) {
                ItemKey key = ItemKey.of(left);
                if (key != null) {
                    sink.drop(key, left.stackSize);
                }
            }
        }
    }

    private static long count(Map<ItemKey, Long> stock, ItemKey key) {
        Long value = key == null ? null : stock.get(key);
        return value == null ? 0L : value.longValue();
    }
}
