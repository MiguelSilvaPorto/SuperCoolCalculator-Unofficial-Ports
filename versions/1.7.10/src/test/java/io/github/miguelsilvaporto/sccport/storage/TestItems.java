package io.github.miguelsilvaporto.sccport.storage;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/**
 * Synthetic test items with names resolved through an {@link ItemFilter.ItemLookup}; tests do not
 * touch the Forge registry, which needs the game launcher.
 */
final class TestItems {

    private static final AtomicInteger NEXT = new AtomicInteger();
    private static final Map<Item, String> NAMES = new IdentityHashMap<Item, String>();
    private static final Map<String, Item> BY_NAME = new java.util.HashMap<String, Item>();

    private TestItems() {}

    static Item item(int maxStackSize) {
        Item item = new Item().setMaxStackSize(maxStackSize);
        String id = "test:item" + NEXT.incrementAndGet();
        NAMES.put(item, id);
        BY_NAME.put(id, item);
        return item;
    }

    static String id(Item item) {
        return NAMES.get(item);
    }

    static String itemEntry(Item item) {
        String id = id(item);
        return id == null ? null : "i:" + id;
    }

    static ItemFilter.ItemLookup lookup() {
        return new ItemFilter.ItemLookup() {

            @Override
            public Item byId(String id) {
                return BY_NAME.get(id);
            }
        };
    }

    static ItemFilter.OreLookup oreLookup() {
        return new ItemFilter.OreLookup() {

            @Override
            public List<String> namesOf(ItemStack stack) {
                return java.util.Collections.emptyList();
            }
        };
    }

    static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count, 0);
    }

    static ItemStack stack(Item item, int count, int damage) {
        return new ItemStack(item, count, damage);
    }

    static ItemStack tagged(Item item, int count, int damage, String key, String value) {
        ItemStack stack = new ItemStack(item, count, damage);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString(key, value);
        stack.stackTagCompound = tag;
        return stack;
    }
}
