package io.github.miguelsilvaporto.sccport.sky;

import java.lang.reflect.Field;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;

import cpw.mods.fml.common.registry.RegistryDelegate;

/**
 * Unit tests run without Forge's loader, so vanilla registries start empty. Register the Sky
 * items and the small block/item fixtures of the Sky tests directly in the two registries, with
 * matching numeric ids so Item.getItemFromBlock and Block.getBlockFromItem work as in game.
 */
final class SkyTestSupport {

    private static final AtomicInteger NEXT_ID = new AtomicInteger(24400);
    private static final Map<Item, String> REGISTERED_ITEMS = new IdentityHashMap<Item, String>();

    private SkyTestSupport() {}

    static void init() {
        SkyTestBlocks.init();
    }

    static int nextId() {
        return NEXT_ID.getAndIncrement();
    }

    static synchronized Item register(Item item, String name) {
        return register(item, name, nextId());
    }

    static synchronized Item register(Item item, String name, int id) {
        if (item == null) {
            throw new IllegalArgumentException("item");
        }
        if (REGISTERED_ITEMS.containsKey(item)) {
            return item;
        }
        try {
            RegistryNamespaced registry = Item.itemRegistry;
            putIntoRegistry(registry, name, id, item);
            setDelegateName(Item.class.getField("delegate"), item, name);
            REGISTERED_ITEMS.put(item, name);
            return item;
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Could not register test item " + name, e);
        }
    }

    static synchronized Block registerBlock(Block block, String name, int id) {
        if (block == null) {
            throw new IllegalArgumentException("block");
        }
        try {
            RegistryNamespaced registry = Block.blockRegistry;
            putIntoRegistry(registry, name, id, block);
            setDelegateName(Block.class.getField("delegate"), block, name);
            return block;
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Could not register test block " + name, e);
        }
    }

    static synchronized void registerBlockItem(Block block, Item item, String name, int id) {
        registerBlock(block, name, id);
        register(item, name, id);
    }

    @SuppressWarnings("unchecked")
    private static void putIntoRegistry(RegistryNamespaced registry, String name, int id, Object object)
        throws ReflectiveOperationException {
        Field objectsField = RegistrySimple.class.getDeclaredField("registryObjects");
        objectsField.setAccessible(true);
        Map<String, Object> objects = (Map<String, Object>) objectsField.get(registry);
        objects.put(name, object);
        Field idMapField = RegistryNamespaced.class.getDeclaredField("underlyingIntegerMap");
        idMapField.setAccessible(true);
        ObjectIntIdentityMap idMap = (ObjectIntIdentityMap) idMapField.get(registry);
        idMap.func_148746_a(object, id);
    }

    @SuppressWarnings("unchecked")
    private static void setDelegateName(Field delegateField, Object object, String name)
        throws ReflectiveOperationException {
        RegistryDelegate.Delegate<?> delegate = (RegistryDelegate.Delegate<?>) delegateField.get(object);
        Field nameField = delegate.getClass()
            .getDeclaredField("name");
        nameField.setAccessible(true);
        nameField.set(delegate, name);
    }
}
