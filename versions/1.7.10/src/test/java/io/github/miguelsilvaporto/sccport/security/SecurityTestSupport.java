package io.github.miguelsilvaporto.sccport.security;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.entity.player.PlayerCapabilities;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraftforge.common.util.ForgeDirection;

import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.notice.ActionBarReceiver;
import sun.misc.Unsafe;

/** Headless world/player fixtures shared by the facade and security tests. */
public final class SecurityTestSupport {

    public static final Unsafe UNSAFE = unsafe();

    static {
        try {
            TileEntity.addMapping(
                io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController.class,
                "scc_security_test_controller");
        } catch (IllegalArgumentException alreadyMapped) {
            // Another test class registered the mapping first.
        }
    }

    private SecurityTestSupport() {}

    private static Unsafe unsafe() {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            return (Unsafe) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    public static long key(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | ((long) y & 0xFFFL);
    }

    /** Public bridge to Block's protected material constructor for headless test blocks. */
    public static class TestBlock extends Block {

        public TestBlock(Material material) {
            super(material);
        }

        public TestBlock withBounds(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
            setBlockBounds(minX, minY, minZ, maxX, maxY, maxZ);
            return this;
        }
    }

    public static final class FakeWorld extends World {

        public Map<Long, Block> blocks;
        public Map<Long, Integer> metadata;
        public Map<Long, TileEntity> tiles;
        public Set<Long> unloaded;
        public List<String> sounds;
        public List<Entity> spawned;
        public Block air;
        public long time;
        public boolean forceUnloaded;
        public Map<Long, Integer> light;
        public List<Long> lightChecks;
        public List<Long> blockUpdates;
        public List<int[]> renderUpdates;
        public Map<UUID, EntityPlayer> players;

        @SuppressWarnings("unused")
        private FakeWorld() {
            super(null, "", (WorldSettings) null, (WorldProvider) null, null);
        }

        public static FakeWorld create() {
            try {
                FakeWorld world = (FakeWorld) UNSAFE.allocateInstance(FakeWorld.class);
                world.blocks = new HashMap<Long, Block>();
                world.metadata = new HashMap<Long, Integer>();
                world.tiles = new HashMap<Long, TileEntity>();
                world.unloaded = new HashSet<Long>();
                world.sounds = new ArrayList<String>();
                world.spawned = new ArrayList<Entity>();
                world.air = new TestBlock(Material.air) {

                    @Override
                    public boolean isOpaqueCube() {
                        return false;
                    }
                };
                world.isRemote = false;
                world.rand = new Random(7L);
                world.light = new HashMap<Long, Integer>();
                world.lightChecks = new ArrayList<Long>();
                world.blockUpdates = new ArrayList<Long>();
                world.renderUpdates = new ArrayList<int[]>();
                world.players = new HashMap<UUID, EntityPlayer>();
                return world;
            } catch (InstantiationException e) {
                throw new IllegalStateException(e);
            }
        }

        public void put(int x, int y, int z, Block block, int meta, TileEntity tile) {
            long key = key(x, y, z);
            blocks.put(Long.valueOf(key), block);
            metadata.put(Long.valueOf(key), Integer.valueOf(meta));
            if (tile != null) {
                tile.setWorldObj(this);
                tile.xCoord = x;
                tile.yCoord = y;
                tile.zCoord = z;
                tiles.put(Long.valueOf(key), tile);
            } else {
                tiles.remove(Long.valueOf(key));
            }
        }

        public void put(int x, int y, int z, Block block, int meta) {
            put(x, y, z, block, meta, null);
        }

        public void remove(int x, int y, int z) {
            long key = key(x, y, z);
            blocks.remove(Long.valueOf(key));
            metadata.remove(Long.valueOf(key));
            tiles.remove(Long.valueOf(key));
        }

        @Override
        public void setTileEntity(int x, int y, int z, TileEntity tile) {
            long key = key(x, y, z);
            if (tile == null) {
                tiles.remove(Long.valueOf(key));
                return;
            }
            tile.setWorldObj(this);
            tile.xCoord = x;
            tile.yCoord = y;
            tile.zCoord = z;
            tiles.put(Long.valueOf(key), tile);
        }

        public void unload(int x, int y, int z) {
            unloaded.add(Long.valueOf(key(x, y, z)));
        }

        @Override
        public boolean blockExists(int x, int y, int z) {
            return !forceUnloaded && !unloaded.contains(Long.valueOf(key(x, y, z)));
        }

        @Override
        public Block getBlock(int x, int y, int z) {
            Block block = blocks.get(Long.valueOf(key(x, y, z)));
            return block == null ? air : block;
        }

        @Override
        public int getBlockMetadata(int x, int y, int z) {
            Integer meta = metadata.get(Long.valueOf(key(x, y, z)));
            return meta == null ? 0 : meta.intValue();
        }

        @Override
        public TileEntity getTileEntity(int x, int y, int z) {
            return tiles.get(Long.valueOf(key(x, y, z)));
        }

        @Override
        public boolean isAirBlock(int x, int y, int z) {
            return getBlock(x, y, z) == air;
        }

        @Override
        public boolean setBlock(int x, int y, int z, Block block, int meta, int flags) {
            long key = key(x, y, z);
            Block old = blocks.get(Long.valueOf(key));
            int oldMeta = getBlockMetadata(x, y, z);
            if (block == null || block == air || block.getMaterial() == Material.air) {
                blocks.remove(Long.valueOf(key));
                metadata.remove(Long.valueOf(key));
                tiles.remove(Long.valueOf(key));
                return true;
            }
            blocks.put(Long.valueOf(key), block);
            metadata.put(Long.valueOf(key), Integer.valueOf(meta));
            TileEntity tile = tiles.get(Long.valueOf(key));
            if (tile != null) {
                boolean keep = false;
                if (old != null) {
                    try {
                        keep = !tile.shouldRefresh(old, block, oldMeta, meta, this, x, y, z);
                    } catch (Throwable ignored) {
                        keep = false;
                    }
                }
                if (!keep || !block.hasTileEntity(meta)) {
                    tiles.remove(Long.valueOf(key));
                }
            }
            return true;
        }

        @Override
        public boolean setBlockMetadataWithNotify(int x, int y, int z, int meta, int flags) {
            metadata.put(Long.valueOf(key(x, y, z)), Integer.valueOf(meta));
            return true;
        }

        @Override
        public boolean setBlockToAir(int x, int y, int z) {
            return setBlock(x, y, z, air, 0, 3);
        }

        @Override
        public long getTotalWorldTime() {
            return time;
        }

        @Override
        public int getLightBrightnessForSkyBlocks(int x, int y, int z, int minBlockLight) {
            Integer stored = light.get(Long.valueOf(key(x, y, z)));
            int raw = stored == null ? 0xF000F0 : stored.intValue();
            int sky = (raw >> 20) & 0xF;
            int block = (raw >> 4) & 0xF;
            if (block < minBlockLight) {
                block = minBlockLight;
            }
            return sky << 20 | block << 4;
        }

        @Override
        public int getBlockLightOpacity(int x, int y, int z) {
            return getBlock(x, y, z).getLightOpacity(this, x, y, z);
        }

        @Override
        public BiomeGenBase getBiomeGenForCoords(int x, int z) {
            return BiomeGenBase.plains;
        }

        @Override
        public int getHeight() {
            return 256;
        }

        @Override
        public boolean extendedLevelsInChunkCache() {
            return false;
        }

        @Override
        public boolean isSideSolid(int x, int y, int z, ForgeDirection side, boolean defaultValue) {
            if (!blockExists(x, y, z)) {
                return defaultValue;
            }
            return getBlock(x, y, z).isSideSolid(this, x, y, z, side);
        }

        @Override
        public boolean func_147451_t(int x, int y, int z) {
            lightChecks.add(Long.valueOf(key(x, y, z)));
            return false;
        }

        @Override
        public boolean updateLightByType(EnumSkyBlock type, int x, int y, int z) {
            lightChecks.add(Long.valueOf(key(x, y, z)));
            return false;
        }

        @Override
        public void markBlockForUpdate(int x, int y, int z) {
            blockUpdates.add(Long.valueOf(key(x, y, z)));
        }

        @Override
        public void markTileEntityChunkModified(int x, int y, int z, TileEntity tile) {}

        @Override
        public void removeTileEntity(int x, int y, int z) {
            tiles.remove(Long.valueOf(key(x, y, z)));
        }

        @Override
        public void markBlockRangeForRenderUpdate(int x1, int y1, int z1, int x2, int y2, int z2) {
            renderUpdates.add(new int[] { x1, y1, z1, x2, y2, z2 });
        }

        @Override
        public void notifyBlocksOfNeighborChange(int x, int y, int z, Block block) {}

        @Override
        public void notifyBlocksOfNeighborChange(int x, int y, int z, Block block, int side) {}

        @Override
        public void playSoundEffect(double x, double y, double z, String sound, float volume, float pitch) {
            sounds.add(sound);
        }

        @Override
        public void playSoundAtEntity(Entity entity, String sound, float volume, float pitch) {
            sounds.add(sound);
        }

        @Override
        public boolean spawnEntityInWorld(Entity entity) {
            if (entity != null) {
                spawned.add(entity);
            }
            return true;
        }

        @Override
        public EntityPlayer func_152378_a(UUID id) {
            return id == null || players == null ? null : players.get(id);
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

    public static final class FakePlayer extends EntityPlayerMP implements ActionBarReceiver {

        public String name = "";
        public UUID id = new UUID(0L, 0L);
        public boolean operator;
        public boolean sneaking;
        public List<String> messages = new ArrayList<String>();
        public List<String> actionBars = new ArrayList<String>();
        public List<IChatComponent> sent = new ArrayList<IChatComponent>();
        public List<ItemStack> dropped = new ArrayList<ItemStack>();

        @SuppressWarnings("unused")
        private FakePlayer() {
            super(null, null, null, null);
        }

        public static FakePlayer create(World world, String name, String uuid, boolean operator) {
            try {
                FakePlayer player = (FakePlayer) UNSAFE.allocateInstance(FakePlayer.class);
                player.name = name;
                player.id = UUID.fromString(uuid);
                player.operator = operator;
                player.worldObj = world;
                player.posX = 0.5D;
                player.posY = 65.0D;
                player.posZ = 0.5D;
                player.entityUniqueID = player.id;
                player.inventory = new InventoryPlayer(player);
                player.capabilities = new PlayerCapabilities();
                player.messages = new ArrayList<String>();
                player.actionBars = new ArrayList<String>();
                player.sent = new ArrayList<IChatComponent>();
                player.dropped = new ArrayList<ItemStack>();
                Field profile = EntityPlayer.class.getDeclaredField("field_146106_i");
                profile.setAccessible(true);
                profile.set(player, new GameProfile(player.id, name));
                return player;
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        public FakePlayer at(double x, double y, double z) {
            posX = x;
            posY = y;
            posZ = z;
            return this;
        }

        public FakePlayer op(boolean value) {
            operator = value;
            return this;
        }

        @Override
        public String getCommandSenderName() {
            return name;
        }

        @Override
        public boolean canCommandSenderUseCommand(int permissionLevel, String command) {
            return operator && permissionLevel <= 2;
        }

        @Override
        public void addChatMessage(IChatComponent component) {
            if (component != null) {
                sent.add(component);
            }
            messages.add(messageKey(component));
        }

        @Override
        public void showActionBar(IChatComponent component) {
            actionBars.add(messageKey(component));
        }

        private static String messageKey(IChatComponent component) {
            if (component instanceof ChatComponentTranslation) {
                return ((ChatComponentTranslation) component).getKey();
            }
            return component == null ? "" : component.getUnformattedText();
        }

        @Override
        public boolean isSneaking() {
            return sneaking;
        }

        @Override
        public void setSneaking(boolean value) {
            sneaking = value;
        }

        @Override
        public boolean isEntityAlive() {
            return true;
        }

        @Override
        public EntityItem dropPlayerItemWithRandomChoice(ItemStack stack, boolean trace) {
            if (stack != null) {
                dropped.add(stack.copy());
            }
            return null;
        }

        @Override
        public void addStat(net.minecraft.stats.StatBase stat, int amount) {}

        @Override
        public void onItemPickup(net.minecraft.entity.Entity entity, int amount) {}

        @Override
        public void addExhaustion(float amount) {}

        @Override
        public net.minecraft.util.ChunkCoordinates getPlayerCoordinates() {
            return new net.minecraft.util.ChunkCoordinates(
                (int) Math.floor(posX),
                (int) Math.floor(posY),
                (int) Math.floor(posZ));
        }

    }

    public static MessageContext context(EntityPlayerMP player) {
        try {
            NetHandlerPlayServer net = (NetHandlerPlayServer) UNSAFE.allocateInstance(NetHandlerPlayServer.class);
            net.playerEntity = player;
            Constructor<MessageContext> ctor = MessageContext.class
                .getDeclaredConstructor(net.minecraft.network.INetHandler.class, Side.class);
            ctor.setAccessible(true);
            return ctor.newInstance(net, Side.SERVER);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Registers a test block under a namespaced name so facade NBT can resolve it. */
    public static Block registerBlock(Block block, String name, int id) {
        if (block == null) {
            throw new IllegalArgumentException("block");
        }
        try {
            @SuppressWarnings("unchecked")
            Map<String, Block> objects = (Map<String, Block>) registryMap(Block.blockRegistry);
            objects.put(name, block);
            Field idMapField = RegistryNamespaced.class.getDeclaredField("underlyingIntegerMap");
            idMapField.setAccessible(true);
            ObjectIntIdentityMap idMap = (ObjectIntIdentityMap) idMapField.get(Block.blockRegistry);
            idMap.func_148746_a(block, id);
            return block;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Registers a test item in the item registry, for item identity checks in fake storage. */
    public static Item registerItem(Item item, String name, int id) {
        if (item == null) {
            throw new IllegalArgumentException("item");
        }
        try {
            @SuppressWarnings("unchecked")
            Map<String, Item> objects = (Map<String, Item>) registryMap(Item.itemRegistry);
            objects.put(name, item);
            Field idMapField = RegistryNamespaced.class.getDeclaredField("underlyingIntegerMap");
            idMapField.setAccessible(true);
            ObjectIntIdentityMap idMap = (ObjectIntIdentityMap) idMapField.get(Item.itemRegistry);
            idMap.func_148746_a(item, id);
            return item;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Map<?, ?> registryMap(RegistrySimple registry) throws ReflectiveOperationException {
        Field field = RegistrySimple.class.getDeclaredField("registryObjects");
        field.setAccessible(true);
        return (Map<?, ?>) field.get(registry);
    }
}
