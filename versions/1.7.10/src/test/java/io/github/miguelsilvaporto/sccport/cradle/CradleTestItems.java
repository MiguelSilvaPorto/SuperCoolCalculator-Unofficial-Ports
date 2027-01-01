package io.github.miguelsilvaporto.sccport.cradle;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.item.Item;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;

import cpw.mods.fml.common.registry.RegistryDelegate;

/**
 * Dedicated headless test items registered in the 1.7.10 registry so ItemStack NBT and cradle
 * filter ids round-trip without touching the shared ForgeMaterials items.
 */
public final class CradleTestItems {

    private static final AtomicInteger NEXT_ID = new AtomicInteger(32000);

    private CradleTestItems() {}

    public static synchronized Item create(String name) {
        Item item = new Item().setUnlocalizedName(name.replace(':', '_'))
            .setMaxStackSize(64);
        registerItem(item, name);
        return item;
    }

    /** Registers an item made elsewhere so ItemStack NBT keeps its id and name. */
    public static synchronized void register(Item item, String name) {
        if (item != null && name != null && !name.isEmpty()) {
            registerItem(item, name);
        }
    }

    @SuppressWarnings("unchecked")
    private static void registerItem(Item item, String name) {
        try {
            RegistryNamespaced registry = Item.itemRegistry;
            Field objectsField = RegistrySimple.class.getDeclaredField("registryObjects");
            objectsField.setAccessible(true);
            Map<String, Item> objects = (Map<String, Item>) objectsField.get(registry);
            objects.put(name, item);

            Field idMapField = RegistryNamespaced.class.getDeclaredField("underlyingIntegerMap");
            idMapField.setAccessible(true);
            ObjectIntIdentityMap idMap = (ObjectIntIdentityMap) idMapField.get(registry);
            idMap.func_148746_a(item, NEXT_ID.getAndIncrement());

            Field delegateField = Item.class.getField("delegate");
            RegistryDelegate.Delegate<Item> delegate = (RegistryDelegate.Delegate<Item>) delegateField.get(item);
            Field nameField = delegate.getClass()
                .getDeclaredField("name");
            nameField.setAccessible(true);
            nameField.set(delegate, name);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Could not register cradle test item " + name, e);
        }
    }
}
