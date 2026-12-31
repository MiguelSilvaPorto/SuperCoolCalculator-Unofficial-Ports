package io.github.miguelsilvaporto.sccport.order;

import java.lang.reflect.Field;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.block.BlockPistonExtension;
import net.minecraft.block.BlockPistonMoving;
import net.minecraft.block.BlockStoneSlab;
import net.minecraft.block.BlockWoodSlab;
import net.minecraft.block.material.Material;
import net.minecraft.item.Item;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;

/**
 * Registers small synthetic vanilla-like blocks/items for the plain unit tests. Minecraft's
 * normal {@code Bootstrap} needs the FML LaunchClassLoader and cannot run in a plain JUnit JVM,
 * so the same registries are filled directly without touching any static {@code Blocks} or
 * {@code Items} field.
 */
final class BlueprintTestSupport {

    private static boolean installed;

    private BlueprintTestSupport() {}

    private static final class TestBlock extends Block {

        TestBlock() {
            super(Material.rock);
        }
    }

    static synchronized void ensure() {
        if (installed) {
            return;
        }
        installed = true;
        block("air", 0, new TestBlock());
        block("stone", 1, new TestBlock());
        block("planks", 5, new TestBlock());
        block("water", 9, new TestBlock());
        block("bed", 26, new TestBlock());
        block("piston_head", 34, new BlockPistonExtension());
        block("piston_extension", 36, new BlockPistonMoving());
        block("double_stone_slab", 43, new BlockStoneSlab(true));
        block("stone_slab", 44, new BlockStoneSlab(false));
        block("wooden_door", 64, new TestBlock());
        block("iron_door", 71, new TestBlock());
        block("snow_layer", 78, new TestBlock());
        block("double_wooden_slab", 125, new BlockWoodSlab(true));
        block("wooden_slab", 126, new BlockWoodSlab(false));
        item("stone", 1);
        item("planks", 5);
        item("stone_slab", 44);
        item("wooden_door", 64);
        item("snow_layer", 78);
        item("snowball", 1000);
        item("written_book", 1001);
    }

    private static void block(String name, int id, Block block) {
        try {
            RegistryNamespaced blocks = Block.blockRegistry;
            if (blocks.getObject("minecraft:" + name) != null) {
                return;
            }
            block.setBlockName(name);
            register(blocks, name, block, id);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not register test block " + name, e);
        }
    }

    private static void item(String name, int id) {
        try {
            RegistryNamespaced items = Item.itemRegistry;
            if (items.getObject("minecraft:" + name) != null) {
                return;
            }
            Item item = new Item();
            item.setUnlocalizedName(name);
            register(items, name, item, id);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not register test item " + name, e);
        }
    }

    private static void register(RegistryNamespaced registry, String name, Object value, int id)
        throws ReflectiveOperationException {
        Field objectsField = RegistrySimple.class.getDeclaredField("registryObjects");
        objectsField.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<String, Object> objects = (Map<String, Object>) objectsField.get(registry);
        objects.put("minecraft:" + name, value);
        Field idMapField = RegistryNamespaced.class.getDeclaredField("underlyingIntegerMap");
        idMapField.setAccessible(true);
        ObjectIntIdentityMap idMap = (ObjectIntIdentityMap) idMapField.get(registry);
        idMap.func_148746_a(value, id);
        if (value instanceof Item) {
            Field delegateField = Item.class.getField("delegate");
            Object delegate = delegateField.get(value);
            Field nameField = delegate.getClass()
                .getDeclaredField("name");
            nameField.setAccessible(true);
            nameField.set(delegate, "minecraft:" + name);
        }
    }
}
