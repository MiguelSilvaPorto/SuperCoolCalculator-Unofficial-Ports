/*
 * Part of Super Cool Calculator (Unofficial Port).
 */
package io.github.miguelsilvaporto.sccport.tools;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.entity.player.PlayerCapabilities;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.chunk.IChunkProvider;

import cpw.mods.fml.common.registry.RegistryDelegate;
import io.github.miguelsilvaporto.sccport.notice.ActionBarReceiver;
import sun.misc.Unsafe;

/** Player, world and items for the tests of this package, without starting Minecraft. */
final class ToolsTestSupport {

    private static final Unsafe UNSAFE;
    private static final AtomicInteger NEXT_ID = new AtomicInteger(26500);
    private static final Map<Item, String> REGISTERED = new IdentityHashMap<Item, String>();

    static {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            UNSAFE = (Unsafe) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    static final Item POCKET = register(new ItemStellarPocket(), "scc_tools_test:stellar_pocket");
    static final Item BRUSH = register(new DesignBrushItem(), "scc_tools_test:design_brush");
    static final Item PICK = register(tool(), "scc_tools_test:pick");
    static final Item SWORD = register(tool(), "scc_tools_test:sword");
    static final Item DIRT = register(new Item().setUnlocalizedName("dirt"), "scc_tools_test:dirt");
    static final Item SNOWBALL = register(
        new Item().setUnlocalizedName("snowball")
            .setMaxStackSize(16),
        "scc_tools_test:snowball");

    private ToolsTestSupport() {}

    private static Item tool() {
        return new Item().setMaxStackSize(1)
            .setUnlocalizedName("tool");
    }

    @SuppressWarnings("unchecked")
    static synchronized <T extends Item> T register(T item, String name) {
        if (REGISTERED.containsKey(item)) {
            return item;
        }
        try {
            RegistryNamespaced registry = Item.itemRegistry;
            Field objects = RegistrySimple.class.getDeclaredField("registryObjects");
            objects.setAccessible(true);
            ((Map<String, Item>) objects.get(registry)).put(name, item);
            Field ids = RegistryNamespaced.class.getDeclaredField("underlyingIntegerMap");
            ids.setAccessible(true);
            ((ObjectIntIdentityMap) ids.get(registry)).func_148746_a(item, NEXT_ID.getAndIncrement());
            Object delegate = Item.class.getField("delegate")
                .get(item);
            Field nameField = RegistryDelegate.Delegate.class.getDeclaredField("name");
            nameField.setAccessible(true);
            nameField.set(delegate, name);
            REGISTERED.put(item, name);
            return item;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(name, e);
        }
    }

    static ItemStack pocket(int slots) {
        ItemStack pocket = new ItemStack(POCKET);
        StellarPocket.setSlots(pocket, slots);
        return pocket;
    }

    static TestPlayer player(World world) {
        try {
            TestPlayer player = (TestPlayer) UNSAFE.allocateInstance(TestPlayer.class);
            player.worldObj = world;
            player.inventory = new InventoryPlayer(player);
            player.capabilities = new PlayerCapabilities();
            player.messages = new ArrayList<String>();
            player.actionBars = new ArrayList<String>();
            player.dropped = new ArrayList<ItemStack>();
            player.alive = true;
            return player;
        } catch (InstantiationException e) {
            throw new IllegalStateException(e);
        }
    }

    static TestWorld world() {
        try {
            TestWorld world = (TestWorld) UNSAFE.allocateInstance(TestWorld.class);
            world.blocks = new HashMap<String, Block>();
            world.tiles = new HashMap<String, TileEntity>();
            world.spawned = new ArrayList<Entity>();
            world.rand = new Random(7L);
            world.air = new Block(Material.air) {

                @Override
                public boolean isAir(net.minecraft.world.IBlockAccess access, int x, int y, int z) {
                    return true;
                }
            };
            WorldProvider provider = new WorldProvider() {

                @Override
                public String getDimensionName() {
                    return "ToolsTest";
                }
            };
            UNSAFE.putObject(world, UNSAFE.objectFieldOffset(World.class.getDeclaredField("provider")), provider);
            return world;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    static final class TestPlayer extends EntityPlayer implements ActionBarReceiver {

        List<String> messages;
        List<String> actionBars;
        List<ItemStack> dropped;
        boolean alive;

        private TestPlayer() {
            super(null, null);
        }

        @Override
        public boolean isEntityAlive() {
            return alive;
        }

        @Override
        public void addChatMessage(IChatComponent component) {
            messages.add(((ChatComponentTranslation) component).getKey());
        }

        @Override
        public void showActionBar(IChatComponent component) {
            actionBars.add(
                component instanceof ChatComponentTranslation ? ((ChatComponentTranslation) component).getKey()
                    : component == null ? "" : component.getUnformattedText());
        }

        @Override
        public net.minecraft.entity.item.EntityItem dropPlayerItemWithRandomChoice(ItemStack stack, boolean trace) {
            if (stack != null) {
                dropped.add(stack);
            }
            return null;
        }

        @Override
        public ChunkCoordinates getPlayerCoordinates() {
            return new ChunkCoordinates(0, 64, 0);
        }

        @Override
        public boolean canCommandSenderUseCommand(int permissionLevel, String command) {
            return false;
        }
    }

    static final class TestWorld extends World {

        Map<String, Block> blocks;
        Map<String, TileEntity> tiles;
        List<Entity> spawned;
        Block air;
        int updates;
        boolean unloaded;
        boolean forbidden;

        private TestWorld() {
            super(null, "", (WorldSettings) null, (WorldProvider) null, null);
        }

        void put(int x, int y, int z, Block block, TileEntity tile) {
            blocks.put(x + "," + y + "," + z, block);
            if (tile != null) {
                tiles.put(x + "," + y + "," + z, tile);
                tile.xCoord = x;
                tile.yCoord = y;
                tile.zCoord = z;
                tile.blockType = block;
                tile.setWorldObj(this);
            }
        }

        @Override
        public boolean blockExists(int x, int y, int z) {
            return !unloaded;
        }

        @Override
        public Block getBlock(int x, int y, int z) {
            if (unloaded) {
                throw new AssertionError("asked for a block that is not loaded");
            }
            Block block = blocks.get(x + "," + y + "," + z);
            return block == null ? air : block;
        }

        @Override
        public int getBlockMetadata(int x, int y, int z) {
            return 0;
        }

        @Override
        public TileEntity getTileEntity(int x, int y, int z) {
            return tiles.get(x + "," + y + "," + z);
        }

        @Override
        public void removeTileEntity(int x, int y, int z) {
            tiles.remove(x + "," + y + "," + z);
        }

        @Override
        public boolean canMineBlock(EntityPlayer player, int x, int y, int z) {
            return !forbidden;
        }

        @Override
        public boolean spawnEntityInWorld(Entity entity) {
            spawned.add(entity);
            return true;
        }

        @Override
        public void playSoundEffect(double x, double y, double z, String name, float volume, float pitch) {}

        @Override
        public void markBlockForUpdate(int x, int y, int z) {
            updates++;
        }

        @Override
        public void markTileEntityChunkModified(int x, int y, int z, TileEntity tile) {}

        @Override
        public void func_147453_f(int x, int y, int z, Block block) {}

        @Override
        public long getTotalWorldTime() {
            return 0L;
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
}
