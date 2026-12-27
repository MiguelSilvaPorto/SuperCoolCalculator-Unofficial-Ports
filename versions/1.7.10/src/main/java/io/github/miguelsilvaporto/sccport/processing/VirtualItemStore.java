/*
 * Part of Super Cool Calculator (Unofficial Port).
 * In-memory ItemStore used while an order works through table and machine steps; persisted
 * inside the order job so a reload never loses items.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;

/** Small mutable item pool with ItemStore semantics and NBT persistence. */
public final class VirtualItemStore implements ItemStore {

    private final Map<ItemKey, Long> items = new LinkedHashMap<ItemKey, Long>();

    public VirtualItemStore() {}

    public VirtualItemStore(Map<ItemKey, Long> source) {
        if (source != null) {
            for (Map.Entry<ItemKey, Long> entry : source.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null
                    && entry.getValue()
                        .longValue() > 0L) {
                    add(
                        entry.getKey(),
                        entry.getValue()
                            .longValue());
                }
            }
        }
    }

    public void add(ItemKey key, long amount) {
        if (key == null || amount <= 0L) {
            return;
        }
        Long current = items.get(key);
        addRaw(key, (current == null ? 0L : current.longValue()) + amount);
    }

    private void addRaw(ItemKey key, long amount) {
        if (amount <= 0L) {
            items.remove(key);
        } else {
            items.put(key, Long.valueOf(Math.min(Long.MAX_VALUE, amount)));
        }
    }

    public boolean take(ItemKey key, long amount) {
        if (key == null || amount <= 0L) {
            return true;
        }
        long have = count(key);
        if (have < amount) {
            return false;
        }
        addRaw(key, have - amount);
        return true;
    }

    public boolean hasAll(Map<ItemKey, Long> need) {
        if (need == null) {
            return true;
        }
        for (Map.Entry<ItemKey, Long> entry : need.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null
                && entry.getValue()
                    .longValue() > 0L
                && count(entry.getKey()) < entry.getValue()
                    .longValue()) {
                return false;
            }
        }
        return true;
    }

    public void removeAll(Map<ItemKey, Long> need) {
        if (need == null) {
            return;
        }
        for (Map.Entry<ItemKey, Long> entry : need.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                take(
                    entry.getKey(),
                    entry.getValue()
                        .longValue());
            }
        }
    }

    public boolean isEmpty() {
        return items.isEmpty();
    }

    public void clear() {
        items.clear();
    }

    @Override
    public Map<ItemKey, Long> list() {
        return new LinkedHashMap<ItemKey, Long>(items);
    }

    @Override
    public long count(ItemKey key) {
        Long value = key == null ? null : items.get(key);
        return value == null ? 0L : Math.max(0L, value.longValue());
    }

    @Override
    public ItemStack insert(ItemStack input, boolean simulate) {
        if (input == null || input.getItem() == null || input.stackSize <= 0) {
            return input;
        }
        ItemKey key = ItemKey.of(input);
        if (key == null) {
            return input;
        }
        if (!simulate) {
            add(key, input.stackSize);
        }
        return null;
    }

    @Override
    public ItemStack extract(ItemKey key, int amount, boolean simulate) {
        if (key == null || amount <= 0) {
            return null;
        }
        long have = count(key);
        int took = (int) Math.min(have, (long) amount);
        if (took <= 0) {
            return null;
        }
        if (!simulate) {
            addRaw(key, have - took);
        }
        return key.toStack(took);
    }

    public NBTTagCompound writeToNBT() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag("items", RecipeNbt.writeMap(items));
        return tag;
    }

    public void readFromNBT(NBTTagCompound tag) {
        items.clear();
        Map<ItemKey, Long> loaded = RecipeNbt.readMap(tag == null ? null : tag.getCompoundTag("items"));
        for (Map.Entry<ItemKey, Long> entry : loaded.entrySet()) {
            add(
                entry.getKey(),
                entry.getValue()
                    .longValue());
        }
    }

    public Map<ItemKey, Long> unmodifiableView() {
        return Collections.unmodifiableMap(items);
    }
}
