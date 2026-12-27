package io.github.miguelsilvaporto.sccport.iface;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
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

final class IfaceTestSupport {

    private static final AtomicInteger NEXT_ID = new AtomicInteger(20000);

    private IfaceTestSupport() {}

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
        registerForTests(item, id, "scc_iface_test:" + id);
        return item;
    }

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

    static Map<ItemKey, Long> counts(IfaceTestInventory... inventories) {
        return counts(Arrays.asList(inventories));
    }

    static List<net.minecraft.inventory.IInventory> interfaces(IfaceTestInventory... inventories) {
        List<net.minecraft.inventory.IInventory> list = new java.util.ArrayList<net.minecraft.inventory.IInventory>();
        for (IfaceTestInventory inventory : inventories) {
            list.add(inventory);
        }
        return list;
    }

    static Map<ItemKey, Long> counts(List<IfaceTestInventory> inventories, InterfaceEngine... engines) {
        Map<ItemKey, Long> totals = new LinkedHashMap<ItemKey, Long>();
        for (IfaceTestInventory inventory : inventories) {
            for (ItemStack stack : inventory.snapshot()) {
                add(totals, stack);
            }
        }
        for (InterfaceEngine engine : engines) {
            for (int slot = 0; slot < InterfaceEngine.SLOTS; slot++) {
                add(totals, engine.heldStack(slot));
            }
        }
        return totals;
    }

    static void add(Map<ItemKey, Long> totals, ItemStack stack) {
        if (stack == null || stack.stackSize <= 0 || stack.getItem() == null) {
            return;
        }
        ItemKey key = ItemKey.of(stack);
        Long current = totals.get(key);
        totals.put(key, Long.valueOf((current == null ? 0L : current.longValue()) + stack.stackSize));
    }

    static long totalItems(Map<ItemKey, Long> counts) {
        long total = 0L;
        for (Long value : counts.values()) {
            total += value.longValue();
        }
        return total;
    }

    static long countOf(Map<ItemKey, Long> counts, ItemStack prototype) {
        if (prototype == null || prototype.stackSize <= 0 || prototype.getItem() == null) {
            return 0L;
        }
        Long value = counts.get(ItemKey.of(prototype));
        return value == null ? 0L : value.longValue();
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
}
