package io.github.miguelsilvaporto.sccport.transfer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;

import cpw.mods.fml.common.registry.RegistryDelegate;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

final class TransferTestSupport {

    private static final AtomicInteger NEXT_ID = new AtomicInteger(10000);

    private TransferTestSupport() {}

    static Item stackable() {
        return registeredItem(64);
    }

    static Item smallStackable() {
        return registeredItem(16);
    }

    static Item single() {
        return registeredItem(1);
    }

    private static Item registeredItem(int maxStackSize) {
        Item item = new Item().setMaxStackSize(maxStackSize);
        int id = NEXT_ID.getAndIncrement();
        registerForTests(item, id, "scc_transfer_test:" + id);
        return item;
    }

    /**
     * Unit tests run without Forge's loader; fill the two maps the item registry reads (name map and
     * id map) directly and give the item delegate its name, exactly what a normal registration does.
     */
    private static void registerForTests(Item item, int id, String name) {
        try {
            RegistryNamespaced registry = Item.itemRegistry;
            Field objectsField = RegistrySimple.class.getDeclaredField("registryObjects");
            objectsField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<String, Item> objects = (Map<String, Item>) objectsField.get(registry);
            objects.put(name, item);

            Field idMapField = RegistryNamespaced.class.getDeclaredField("underlyingIntegerMap");
            idMapField.setAccessible(true);
            ObjectIntIdentityMap idMap = (ObjectIntIdentityMap) idMapField.get(registry);
            idMap.func_148746_a(item, id);

            Field delegateField = Item.class.getField("delegate");
            RegistryDelegate.Delegate<Item> delegate = (RegistryDelegate.Delegate<Item>) delegateField.get(item);
            Field nameField = delegate.getClass()
                .getDeclaredField("name");
            nameField.setAccessible(true);
            nameField.set(delegate, name);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Could not register test item", e);
        }
    }

    static ItemStack stack(Item item, int count) {
        return stack(item, count, 0);
    }

    static ItemStack stack(Item item, int count, int damage) {
        return new ItemStack(item, count, damage);
    }

    static ItemStack tagged(ItemStack stack, String key, String value) {
        if (stack.stackTagCompound == null) {
            stack.stackTagCompound = new NBTTagCompound();
        }
        stack.stackTagCompound.setString(key, value);
        return stack;
    }

    static Map<ItemKey, Long> counts(TransferTestInventory... inventories) {
        Map<ItemKey, Long> totals = new LinkedHashMap<ItemKey, Long>();
        for (TransferTestInventory inventory : inventories) {
            ItemStack[] snapshot = inventory.snapshot();
            for (ItemStack stack : snapshot) {
                if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
                    continue;
                }
                ItemKey key = ItemKey.of(stack);
                Long current = totals.get(key);
                long updated = (current == null ? 0L : current.longValue()) + stack.stackSize;
                totals.put(key, Long.valueOf(updated));
            }
        }
        return totals;
    }

    static void assertStackEquals(ItemStack expected, ItemStack actual) {
        if (expected == null) {
            assertNull(actual);
            return;
        }
        assertNotNull(actual);
        assertEquals(ItemKey.of(expected), ItemKey.of(actual));
        assertEquals(expected.stackSize, actual.stackSize);
    }

    static void assertSameItem(ItemStack expected, ItemStack actual) {
        assertNotNull(actual);
        assertEquals(ItemKey.of(expected), ItemKey.of(actual));
        assertSame(expected.getItem(), actual.getItem());
    }
}
