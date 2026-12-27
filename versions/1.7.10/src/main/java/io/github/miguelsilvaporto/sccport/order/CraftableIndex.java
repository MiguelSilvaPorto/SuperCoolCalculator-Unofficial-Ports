/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Craftable item set rules adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * craftable list handling in client/screen/NetworkTerminalScreen.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Set of craftable item keys sent from the server to the client for the craftable badge and the
 * craftable-only list entries.
 *
 * <p>
 * Plain outputs (no NBT) are stored compactly as {@code (itemId, damage)} pairs and ignore NBT on
 * lookup. Outputs whose recipe result carries NBT are stored as exact {@link ItemKey}s, so an
 * NBT-bearing stack is craftable only when a recipe produces exactly that NBT; it is never folded
 * into the plain item+damage entry. This keeps the set small and the NBT decision deterministic.
 */
public final class CraftableIndex {

    private final Set<Long> plain;
    private final List<Long> sortedPlain;
    private final Set<ItemKey> tagged;

    private CraftableIndex(Set<Long> plain, Set<ItemKey> tagged) {
        this.plain = Collections.unmodifiableSet(new LinkedHashSet<Long>(plain));
        List<Long> sorted = new ArrayList<Long>(plain);
        Collections.sort(sorted);
        this.sortedPlain = Collections.unmodifiableList(sorted);
        this.tagged = Collections.unmodifiableSet(new LinkedHashSet<ItemKey>(tagged));
    }

    static CraftableIndex fromDecoded(Set<Long> plain, Set<ItemKey> tagged) {
        return new CraftableIndex(
            plain == null ? Collections.<Long>emptySet() : plain,
            tagged == null ? Collections.<ItemKey>emptySet() : tagged);
    }

    public static CraftableIndex empty() {
        return new CraftableIndex(Collections.<Long>emptySet(), Collections.<ItemKey>emptySet());
    }

    public static CraftableIndex from(Set<ItemKey> outputs, OrderWire.Resolver resolver) {
        if (outputs == null || outputs.isEmpty() || resolver == null) {
            return empty();
        }
        Set<Long> plain = new TreeSet<Long>();
        Set<ItemKey> tagged = new LinkedHashSet<ItemKey>();
        for (ItemKey key : outputs) {
            if (key == null || key.getItem() == null) {
                continue;
            }
            int id = resolver.itemId(key.getItem());
            if (id < 0) {
                continue;
            }
            if (key.getTag() == null) {
                plain.add(Long.valueOf(OrderWire.packItemDamage(id, key.getDamage())));
            } else {
                tagged.add(key);
            }
        }
        return new CraftableIndex(plain, tagged);
    }

    /** Whether a stack with this identity can be crafted. */
    public boolean isCraftable(ItemKey key, OrderWire.Resolver resolver) {
        if (key == null || key.getItem() == null || resolver == null) {
            return false;
        }
        if (key.getTag() != null) {
            return tagged.contains(key);
        }
        int id = resolver.itemId(key.getItem());
        return id >= 0 && plain.contains(Long.valueOf(OrderWire.packItemDamage(id, key.getDamage())));
    }

    public boolean isCraftablePlain(int itemId, int damage) {
        return itemId >= 0 && plain.contains(Long.valueOf(OrderWire.packItemDamage(itemId, damage)));
    }

    public boolean isCraftableTagged(ItemKey key) {
        return key != null && key.getTag() != null && tagged.contains(key);
    }

    public int plainSize() {
        return plain.size();
    }

    public int taggedSize() {
        return tagged.size();
    }

    public int size() {
        return plain.size() + tagged.size();
    }

    public List<Long> getSortedPlain() {
        return sortedPlain;
    }

    public Set<ItemKey> getTagged() {
        return tagged;
    }

    /**
     * All craftable keys as item identities. Plain entries need the item registry; entries whose
     * item is missing on this side are skipped. Tagged keys are returned as they were sent.
     */
    public List<ItemKey> keys(OrderWire.Resolver resolver) {
        if (resolver == null) {
            return Collections.emptyList();
        }
        LinkedHashSet<ItemKey> result = new LinkedHashSet<ItemKey>();
        for (Long packed : sortedPlain) {
            long value = packed.longValue();
            Item item = resolver.item(OrderWire.packedItemId(value));
            if (item == null) {
                continue;
            }
            ItemStack stack = new ItemStack(item, 1, OrderWire.packedDamage(value));
            ItemKey key = ItemKey.of(stack);
            if (key != null) {
                result.add(key);
            }
        }
        result.addAll(tagged);
        return new ArrayList<ItemKey>(result);
    }
}
