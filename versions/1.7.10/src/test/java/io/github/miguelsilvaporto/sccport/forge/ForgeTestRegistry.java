package io.github.miguelsilvaporto.sccport.forge;

import java.lang.reflect.Field;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.item.Item;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;

import cpw.mods.fml.common.registry.RegistryDelegate;

/** Registers test items in the 1.7.10 registry so ItemStack NBT round-trips without Bootstrap. */
final class ForgeTestRegistry {

    private static final AtomicInteger NEXT_ID = new AtomicInteger(31000);
    private static final Map<Item, String> REGISTERED = new IdentityHashMap<Item, String>();

    private ForgeTestRegistry() {}

    static synchronized Item register(Item item, String name) {
        if (item == null) {
            throw new IllegalArgumentException("item");
        }
        String existing = REGISTERED.get(item);
        if (existing != null) {
            return item;
        }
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
            idMap.func_148746_a(item, NEXT_ID.getAndIncrement());

            Field delegateField = Item.class.getField("delegate");
            RegistryDelegate.Delegate<Item> delegate = (RegistryDelegate.Delegate<Item>) delegateField.get(item);
            Field nameField = delegate.getClass()
                .getDeclaredField("name");
            nameField.setAccessible(true);
            nameField.set(delegate, name);
            REGISTERED.put(item, name);
            return item;
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Could not register test item " + name, e);
        }
    }
}
