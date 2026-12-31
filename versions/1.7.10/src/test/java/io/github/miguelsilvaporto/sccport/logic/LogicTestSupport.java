package io.github.miguelsilvaporto.sccport.logic;

import java.lang.reflect.Field;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.block.Block;
import net.minecraft.block.BlockChest;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;

import cpw.mods.fml.common.registry.RegistryDelegate;

/** Self-contained blocks and items for Logic Calculator tests without Minecraft Bootstrap. */
final class LogicTestSupport {

    private static final AtomicInteger NEXT_ID = new AtomicInteger(3300);
    private static final Map<Item, String> ITEMS = new IdentityHashMap<Item, String>();
    private static final Map<Block, String> BLOCKS = new IdentityHashMap<Block, String>();

    static final Item RUBY = registerItem(
        new Item().setMaxStackSize(64)
            .setUnlocalizedName("logic_test_ruby"),
        "logic_test:ruby");
    static final Item EMERALD_TEST = registerItem(
        new Item().setMaxStackSize(16)
            .setUnlocalizedName("logic_test_gem"),
        "logic_test:gem");
    static final Item PLANKS_TEST = registerItem(
        new Item().setMaxStackSize(64)
            .setUnlocalizedName("logic_test_planks"),
        "logic_test:planks");
    static final TestChest CHEST_BLOCK = new TestChest();

    static {
        registerBlock(CHEST_BLOCK, "logic_test:chest", NEXT_ID.getAndIncrement());
    }

    private LogicTestSupport() {}

    static final class TestChest extends BlockChest {

        TestChest() {
            super(0);
        }
    }

    static synchronized Item registerItem(Item item, String name) {
        if (item == null) {
            throw new IllegalArgumentException("item");
        }
        if (ITEMS.containsKey(item)) {
            return item;
        }
        return registerItem(item, name, NEXT_ID.getAndIncrement());
    }

    static synchronized Item registerItem(Item item, String name, int id) {
        if (ITEMS.containsKey(item)) {
            return item;
        }
        try {
            putIntoRegistry(Item.itemRegistry, name, id, item);
            setDelegateName(Item.class.getField("delegate"), item, name);
            ITEMS.put(item, name);
            return item;
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Could not register test item " + name, e);
        }
    }

    static synchronized Block registerBlock(Block block, String name, int id) {
        if (block == null) {
            throw new IllegalArgumentException("block");
        }
        if (BLOCKS.containsKey(block)) {
            return block;
        }
        try {
            putIntoRegistry(Block.blockRegistry, name, id, block);
            setDelegateName(Block.class.getField("delegate"), block, name);
            BLOCKS.put(block, name);
            return block;
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Could not register test block " + name, e);
        }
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
        try {
            Field inverseField = RegistryNamespaced.class.getDeclaredField("field_148758_b");
            inverseField.setAccessible(true);
            Map<Object, String> inverse = (Map<Object, String>) inverseField.get(registry);
            inverse.put(object, name);
        } catch (NoSuchFieldException ignored) {
            // older mappings only need the integer map for name lookup
        }
    }

    private static void setDelegateName(Field delegateField, Object object, String name)
        throws ReflectiveOperationException {
        RegistryDelegate.Delegate<?> delegate = (RegistryDelegate.Delegate<?>) delegateField.get(object);
        Field nameField = delegate.getClass()
            .getDeclaredField("name");
        nameField.setAccessible(true);
        nameField.set(delegate, name);
    }

    static String nameOf(Item item) {
        return ITEMS.get(item);
    }

    static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count, 0);
    }

    static ItemStack stack(Item item, int count, int damage) {
        return new ItemStack(item, count, damage);
    }
}
