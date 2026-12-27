package io.github.miguelsilvaporto.sccport.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.block.Block;
import net.minecraft.block.BlockOre;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.entity.player.PlayerCapabilities;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraftforge.event.world.BlockEvent;

import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.registry.RegistryDelegate;
import sun.misc.Unsafe;

/** Ember autosmelt must only run when its 25 FE can be paid and must never cut a large output. */
class GearHarvestDropsTest {

    private static final Unsafe UNSAFE;
    private static final long PROVIDER_OFFSET;
    private static final AtomicInteger NEXT_ID = new AtomicInteger(4000);
    private static final BlockOre ORE = registerOre();
    private static final Item ORE_ITEM = registerItem(NEXT_ID.get() - 1, "scc_gear_test:ore");
    private static final Item INGOT = new Item().setMaxStackSize(64);

    static {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            UNSAFE = (Unsafe) field.get(null);
            Field provider = World.class.getDeclaredField("provider");
            PROVIDER_OFFSET = UNSAFE.objectFieldOffset(provider);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static BlockOre registerOre() {
        BlockOre block = new BlockOre();
        int id = NEXT_ID.getAndIncrement();
        String name = "scc_gear_test:ore_block_" + id;
        try {
            RegistryNamespaced registry = Block.blockRegistry;
            Field objectsField = RegistrySimple.class.getDeclaredField("registryObjects");
            objectsField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<String, Block> objects = (Map<String, Block>) objectsField.get(registry);
            objects.put(name, block);
            Field idMapField = RegistryNamespaced.class.getDeclaredField("underlyingIntegerMap");
            idMapField.setAccessible(true);
            ObjectIntIdentityMap idMap = (ObjectIntIdentityMap) idMapField.get(registry);
            idMap.func_148746_a(block, id);
            Field inverseField = RegistryNamespaced.class.getDeclaredField("field_148758_b");
            inverseField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<Block, String> inverse = (Map<Block, String>) inverseField.get(registry);
            inverse.put(block, name);
            Field delegateField = Block.class.getField("delegate");
            @SuppressWarnings("unchecked")
            RegistryDelegate.Delegate<Block> delegate = (RegistryDelegate.Delegate<Block>) delegateField.get(block);
            Field nameField = delegate.getClass()
                .getDeclaredField("name");
            nameField.setAccessible(true);
            nameField.set(delegate, name);
            return block;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Item registerItem(int id, String name) {
        Item item = new Item().setMaxStackSize(64);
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
            Field inverseField = RegistryNamespaced.class.getDeclaredField("field_148758_b");
            inverseField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<Item, String> inverse = (Map<Item, String>) inverseField.get(registry);
            inverse.put(item, name);
            Field delegateField = Item.class.getField("delegate");
            @SuppressWarnings("unchecked")
            RegistryDelegate.Delegate<Item> delegate = (RegistryDelegate.Delegate<Item>) delegateField.get(item);
            Field nameField = delegate.getClass()
                .getDeclaredField("name");
            nameField.setAccessible(true);
            nameField.set(delegate, name);
            return item;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static final class HarvestWorld extends World {

        private HarvestWorld() {
            super(null, "", (WorldSettings) null, (WorldProvider) null, null);
        }

        static HarvestWorld create() {
            try {
                HarvestWorld world = (HarvestWorld) UNSAFE.allocateInstance(HarvestWorld.class);
                world.isRemote = false;
                world.rand = new Random(1L);
                UNSAFE.putObject(world, PROVIDER_OFFSET, new WorldProviderSurface());
                return world;
            } catch (InstantiationException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public boolean spawnEntityInWorld(Entity entity) {
            return true;
        }

        @Override
        protected IChunkProvider createChunkProvider() {
            return null;
        }

        @Override
        protected int func_152379_p() {
            return 0;
        }

        @Override
        public Entity getEntityByID(int id) {
            return null;
        }
    }

    private static EntityPlayerMP player(World world, ItemStack held) {
        try {
            EntityPlayerMP player = (EntityPlayerMP) UNSAFE.allocateInstance(EntityPlayerMP.class);
            player.worldObj = world;
            player.inventory = new InventoryPlayer(player);
            player.inventory.currentItem = 0;
            player.inventory.mainInventory[0] = held;
            player.capabilities = new PlayerCapabilities();
            return player;
        } catch (InstantiationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ItemStack drill(int energy) {
        ItemStack stack = new ItemStack(new StellarDrillItem(), 1, 1);
        StellarGear.setTier(stack, 1);
        StellarGear.setEnergy(stack, energy);
        return stack;
    }

    private static BlockEvent.HarvestDropsEvent event(World world, EntityPlayerMP player, ItemStack drop) {
        ArrayList<ItemStack> drops = new ArrayList<ItemStack>();
        drops.add(drop);
        return new BlockEvent.HarvestDropsEvent(0, 64, 0, world, ORE, 0, 0, 1.0F, drops, player, false);
    }

    @Test
    void autosmeltDoesNothingWithoutEnoughEnergy() {
        Map<ItemStack, ItemStack> smelting = FurnaceRecipes.smelting()
            .getSmeltingList();
        ItemStack key = new ItemStack(ORE_ITEM, 1, 0);
        smelting.put(key, new ItemStack(INGOT, 1));
        try {
            HarvestWorld world = HarvestWorld.create();
            ItemStack drill = drill(StellarGear.FE_SMELT - 1);
            EntityPlayerMP player = player(world, drill);
            BlockEvent.HarvestDropsEvent event = event(world, player, new ItemStack(ORE_ITEM, 8));

            new GearEvents().onHarvestDrops(event);

            assertEquals(1, event.drops.size());
            assertEquals(
                ORE_ITEM,
                event.drops.get(0)
                    .getItem());
            assertEquals(8, event.drops.get(0).stackSize);
            assertEquals(StellarGear.FE_SMELT - 1, StellarGear.energy(drill), "a failed smelt must not cost energy");
        } finally {
            smelting.remove(key);
        }
    }

    @Test
    void autosmeltSplitsLargeOutputsInsteadOfCuttingThem() {
        Map<ItemStack, ItemStack> smelting = FurnaceRecipes.smelting()
            .getSmeltingList();
        ItemStack key = new ItemStack(ORE_ITEM, 1, 0);
        smelting.put(key, new ItemStack(INGOT, 2));
        try {
            HarvestWorld world = HarvestWorld.create();
            ItemStack drill = drill(1000);
            EntityPlayerMP player = player(world, drill);
            BlockEvent.HarvestDropsEvent event = event(world, player, new ItemStack(ORE_ITEM, 64));

            new GearEvents().onHarvestDrops(event);

            int total = 0;
            for (ItemStack stack : event.drops) {
                assertNotNull(stack);
                assertEquals(INGOT, stack.getItem());
                assertTrue(stack.stackSize > 0 && stack.stackSize <= stack.getMaxStackSize());
                total += stack.stackSize;
            }
            assertEquals(128, total, "2 ingots per ore times 64 ores must all survive");
            assertEquals(1000 - StellarGear.FE_SMELT, StellarGear.energy(drill));
        } finally {
            smelting.remove(key);
        }
    }
}
