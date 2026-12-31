package io.github.miguelsilvaporto.sccport.jobs;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;

import cpw.mods.fml.common.registry.RegistryDelegate;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Registered synthetic items for the job packet and view tests. */
final class JobTestSupport {

    private static final AtomicInteger NEXT_ID = new AtomicInteger(31000);
    private static final AtomicInteger NEXT_NAME = new AtomicInteger();

    private JobTestSupport() {}

    @SuppressWarnings("unchecked")
    static Item item() {
        Item item = new Item();
        String name = "scc_job_test:item_" + NEXT_NAME.incrementAndGet();
        try {
            RegistryNamespaced registry = Item.itemRegistry;
            Field objectsField = RegistrySimple.class.getDeclaredField("registryObjects");
            objectsField.setAccessible(true);
            ((Map<String, Item>) objectsField.get(registry)).put(name, item);
            Field idMapField = RegistryNamespaced.class.getDeclaredField("underlyingIntegerMap");
            idMapField.setAccessible(true);
            ((ObjectIntIdentityMap) idMapField.get(registry)).func_148746_a(item, NEXT_ID.getAndIncrement());
            Field delegateField = Item.class.getField("delegate");
            RegistryDelegate.Delegate<Item> delegate = (RegistryDelegate.Delegate<Item>) delegateField.get(item);
            Field nameField = delegate.getClass()
                .getDeclaredField("name");
            nameField.setAccessible(true);
            nameField.set(delegate, name);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("could not register a job test item", e);
        }
        return item;
    }

    static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count, 0);
    }

    static ItemKey key(Item item) {
        return ItemKey.of(stack(item, 1));
    }
}
