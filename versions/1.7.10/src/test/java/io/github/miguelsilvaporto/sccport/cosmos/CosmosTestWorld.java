package io.github.miguelsilvaporto.sccport.cosmos;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.DataWatcher;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.IAttribute;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.ai.attributes.ModifiableAttributeInstance;
import net.minecraft.entity.ai.attributes.ServersideAttributeMap;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.entity.player.PlayerCapabilities;
import net.minecraft.inventory.Container;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.profiler.Profiler;
import net.minecraft.server.MinecraftServer;
import net.minecraft.stats.StatBase;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.ChunkPosition;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.GameRules;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraft.world.storage.ISaveHandler;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldInfo;

import com.mojang.authlib.GameProfile;

import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import sun.misc.Unsafe;

/** In-memory WorldServer for cosmos tile, meteor, sky and logbook tests. */
final class CosmosTestWorld extends WorldServer {

    private static final java.util.concurrent.atomic.AtomicInteger IDS = new java.util.concurrent.atomic.AtomicInteger(4000);

    private static final Unsafe UNSAFE;
    private static final long PROVIDER_OFFSET;
    private static final long STORAGE_OFFSET;
    private static final long WORLD_INFO_OFFSET;

    static {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            UNSAFE = (Unsafe) field.get(null);
            ensureVanillaBlocks();
            PROVIDER_OFFSET = UNSAFE.objectFieldOffset(net.minecraft.world.World.class.getDeclaredField("provider"));
            STORAGE_OFFSET = UNSAFE
                .objectFieldOffset(net.minecraft.world.World.class.getDeclaredField("perWorldStorage"));
            WORLD_INFO_OFFSET = UNSAFE
                .objectFieldOffset(net.minecraft.world.World.class.getDeclaredField("worldInfo"));
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
        try {
            net.minecraft.tileentity.TileEntity
                .addMapping(TileEntityChronoDial.class, CosmosMod.MODID + ":chrono_dial");
        } catch (IllegalArgumentException alreadyMapped) {
            // another test fixture mapped it first
        }
        try {
            net.minecraft.tileentity.TileEntity
                .addMapping(TileEntityObservatory.class, CosmosMod.MODID + ":stellar_observatory");
        } catch (IllegalArgumentException alreadyMapped) {
            // another test fixture mapped it first
        }
        try {
            net.minecraft.tileentity.TileEntity
                .addMapping(TileEntitySkySensor.class, CosmosMod.MODID + ":sky_sensor");
        } catch (IllegalArgumentException alreadyMapped) {
            // another test fixture mapped it first
        }
        try {
            net.minecraft.tileentity.TileEntity
                .addMapping(TileEntityPlanetarium.class, CosmosMod.MODID + ":planetarium");
        } catch (IllegalArgumentException alreadyMapped) {
            // another test fixture mapped it first
        }
    }

    static final class TestChest extends net.minecraft.block.BlockChest {

        TestChest() {
            super(0);
        }
    }

    public static final class EmptyContainer extends Container {

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return true;
        }

        @Override
        public ItemStack transferStackInSlot(EntityPlayer player, int index) {
            return null;
        }
    }

    public static final class TestPlayerMP extends EntityPlayerMP {

        public String name;
        public UUID id;
        public boolean sneaking;
        public boolean alive = true;
        public boolean sleeping;
        public boolean operator;
        public float damageTaken;
        public int damageHits;
        public DamageSource lastDamage;
        public int closeScreenCalls;
        public List<IChatComponent> messages;
        public List<net.minecraft.potion.PotionEffect> effects;
        public ServersideAttributeMap attributeMap;
        public ModifiableAttributeInstance speed;

        private TestPlayerMP() {
            super(null, null, null, null);
        }

        @Override
        public boolean isEntityAlive() {
            return alive && !isDead;
        }

        @Override
        public boolean isSneaking() {
            return sneaking;
        }

        @Override
        public boolean isPlayerSleeping() {
            return sleeping;
        }

        @Override
        public void wakeUpPlayer(boolean immediately, boolean updateWorldFlag, boolean setSpawn) {
            sleeping = false;
        }

        @Override
        public UUID getUniqueID() {
            return id;
        }

        @Override
        public String getCommandSenderName() {
            return name == null ? "" : name;
        }

        @Override
        public GameProfile getGameProfile() {
            return new GameProfile(id == null ? new UUID(0L, 0L) : id, getCommandSenderName());
        }

        @Override
        public float getEyeHeight() {
            return 1.62F;
        }

        @Override
        @SuppressWarnings("rawtypes")
        public Collection getActivePotionEffects() {
            return new ArrayList<net.minecraft.potion.PotionEffect>(
                effects == null ? new ArrayList<net.minecraft.potion.PotionEffect>() : effects);
        }

        @Override
        public void removePotionEffect(int id) {}

        @Override
        public IAttributeInstance getEntityAttribute(IAttribute attribute) {
            return attributeMap == null ? null : attributeMap.getAttributeInstance(attribute);
        }

        @Override
        public ItemStack getEquipmentInSlot(int slot) {
            return null;
        }

        @Override
        public void addChatMessage(IChatComponent component) {
            if (messages == null) {
                messages = new ArrayList<IChatComponent>();
            }
            messages.add(component);
        }

        @Override
        public void addStat(StatBase stat, int amount) {}

        @Override
        public void addExhaustion(float amount) {}

        @Override
        public boolean attackEntityFrom(DamageSource source, float amount) {
            damageTaken += amount;
            damageHits++;
            lastDamage = source;
            return true;
        }

        @Override
        public boolean canCommandSenderUseCommand(int level, String command) {
            return operator;
        }

        @Override
        public ChunkCoordinates getPlayerCoordinates() {
            return new ChunkCoordinates((int) posX, (int) posY, (int) posZ);
        }

        @Override
        public boolean isOnSameTeam(EntityLivingBase entity) {
            return false;
        }

        @Override
        public boolean canEntityBeSeen(Entity entity) {
            return true;
        }

        @Override
        public void closeScreen() {
            closeScreenCalls++;
            if (openContainer != null && openContainer != inventoryContainer) {
                openContainer.onContainerClosed(this);
            }
            openContainer = inventoryContainer;
        }

        @Override
        protected void fall(float distance) {}

        public TestPlayerMP hold(ItemStack stack) {
            inventory.mainInventory[inventory.currentItem] = stack;
            return this;
        }
    }

    private Map<Long, Block> blocks;
    private Map<Long, Integer> metadata;
    private Map<Long, TileEntity> tiles;
    private Map<Long, Chunk> chunks;
    private Map<Long, Boolean> poweredAt;
    private ChunkProviderServer chunkProvider;
    private WorldInfo info;
    private Block air;
    private long totalTime;
    public boolean powered;
    public int blockLight;
    public boolean seeSky = true;
    public int notifications;
    public List<Entity> spawned;
    public List<int[]> updates;
    public List<int[]> scheduled;
    public List<String> sounds;
    public List<String> particles;

    private CosmosTestWorld() {
        super(null, null, "", 0, null, null);
    }

    static CosmosTestWorld create() {
        try {
            CosmosTestWorld world = (CosmosTestWorld) UNSAFE.allocateInstance(CosmosTestWorld.class);
            init(world);
            return world;
        } catch (InstantiationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void init(CosmosTestWorld world) {
        world.blocks = new HashMap<Long, Block>();
        world.metadata = new HashMap<Long, Integer>();
        world.tiles = new HashMap<Long, TileEntity>();
        world.chunks = new HashMap<Long, Chunk>();
        world.poweredAt = new HashMap<Long, Boolean>();
        world.spawned = new ArrayList<Entity>();
        world.updates = new ArrayList<int[]>();
        world.scheduled = new ArrayList<int[]>();
        world.sounds = new ArrayList<String>();
        world.particles = new ArrayList<String>();
        world.isRemote = false;
        world.rand = new Random(0x5CC0BEA7L);
        world.air = net.minecraft.init.Blocks.air;
        world.totalTime = 0L;
        world.powered = false;
        world.blockLight = 15;
        world.seeSky = true;
        world.difficultySetting = EnumDifficulty.NORMAL;
        world.playerEntities = new ArrayList<net.minecraft.entity.player.EntityPlayer>();
        world.loadedEntityList = new ArrayList<Entity>();
        try {
            WorldProvider provider = new WorldProvider() {

                @Override
                public String getDimensionName() {
                    return "cosmos_test";
                }
            };
            provider.setDimension(0);
            UNSAFE.putObject(world, PROVIDER_OFFSET, provider);
        } catch (Throwable ignored) {
            // dimension stays 0
        }
        try {
            ChunkProviderServer provider = (ChunkProviderServer) UNSAFE.allocateInstance(ChunkProviderServer.class);
            provider.worldObj = world;
            provider.loadedChunks = new ArrayList<Chunk>();
            provider.loadedChunkHashMap = new net.minecraft.util.LongHashMap();
            provider.loadChunkOnProvideRequest = false;
            world.chunkProvider = provider;
        } catch (Throwable error) {
            throw new IllegalStateException(error);
        }
        try {
            world.info = new WorldInfo(
                new WorldSettings(12345L, WorldSettings.GameType.SURVIVAL, true, false, WorldType.DEFAULT),
                "cosmos_test");
            world.info.setServerInitialized(true);
            world.info.setSpawnPosition(0, 64, 0);
            world.info.getGameRulesInstance()
                .setOrCreateGameRule("doTileDrops", "true");
            world.info.getGameRulesInstance()
                .setOrCreateGameRule("doMobSpawning", "false");
            world.info.getGameRulesInstance()
                .setOrCreateGameRule("doDaylightCycle", "true");
            UNSAFE.putObject(world, WORLD_INFO_OFFSET, world.info);
        } catch (Throwable error) {
            throw new IllegalStateException(error);
        }
        try {
            ISaveHandler handler = (ISaveHandler) Proxy.newProxyInstance(
                CosmosTestWorld.class.getClassLoader(),
                new Class<?>[] { ISaveHandler.class },
                new InvocationHandler() {

                    @Override
                    public Object invoke(Object proxy, Method method, Object[] args) {
                        Class<?> type = method.getReturnType();
                        if (type == boolean.class) {
                            return Boolean.FALSE;
                        }
                        if (type == int.class) {
                            return Integer.valueOf(0);
                        }
                        if (type == long.class) {
                            return Long.valueOf(0L);
                        }
                        return null;
                    }
                });
            UNSAFE.putObject(world, STORAGE_OFFSET, new MapStorage(handler));
        } catch (Throwable ignored) {
            // logbook tests need storage; leave null if unavailable
        }
        try {
            Field profiler = net.minecraft.world.World.class.getDeclaredField("theProfiler");
            profiler.setAccessible(true);
            profiler.set(world, new Profiler());
        } catch (Throwable ignored) {
            // not used by tests
        }
        try {
            Field boxes = net.minecraft.world.World.class.getDeclaredField("collidingBoundingBoxes");
            boxes.setAccessible(true);
            boxes.set(world, new ArrayList<Object>());
            Field accesses = net.minecraft.world.World.class.getDeclaredField("worldAccesses");
            accesses.setAccessible(true);
            accesses.set(world, new ArrayList<Object>());
        } catch (Throwable ignored) {
            // not used by tests
        }
    }

    private static long key(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) y & 0xFFFL) << 26 | (z & 0x3FFFFFFL);
    }

    private static long chunkKey(int cx, int cz) {
        return ((long) cx & 0xFFFFFFFFL) << 32 | (cz & 0xFFFFFFFFL);
    }

    void loadChunk(int cx, int cz) {
        long k = chunkKey(cx, cz);
        if (chunks.containsKey(Long.valueOf(k))) {
            return;
        }
        Chunk chunk = new Chunk(this, cx, cz);
        chunks.put(Long.valueOf(k), chunk);
        if (chunkProvider != null) {
            chunkProvider.loadedChunks.add(chunk);
            chunkProvider.loadedChunkHashMap.add(ChunkCoordIntPair.chunkXZ2Int(cx, cz), chunk);
        }
    }

    void unloadChunk(int cx, int cz) {
        long k = chunkKey(cx, cz);
        Chunk chunk = chunks.remove(Long.valueOf(k));
        if (chunk != null && chunkProvider != null) {
            chunkProvider.loadedChunks.remove(chunk);
            chunkProvider.loadedChunkHashMap.remove(ChunkCoordIntPair.chunkXZ2Int(cx, cz));
        }
    }

    void putBlock(int x, int y, int z, Block block, int meta) {
        loadChunk(x >> 4, z >> 4);
        blocks.put(Long.valueOf(key(x, y, z)), block == null ? air : block);
        metadata.put(Long.valueOf(key(x, y, z)), Integer.valueOf(meta));
    }

    void putTile(int x, int y, int z, Block block, int meta, TileEntity tile) {
        putBlock(x, y, z, block, meta);
        if (tile == null) {
            return;
        }
        tiles.put(Long.valueOf(key(x, y, z)), tile);
        Chunk chunk = chunks.get(Long.valueOf(chunkKey(x >> 4, z >> 4)));
        if (chunk != null) {
            chunk.chunkTileEntityMap.put(new ChunkPosition(x, y, z), tile);
        }
        tile.xCoord = x;
        tile.yCoord = y;
        tile.zCoord = z;
        tile.blockType = block;
        tile.setWorldObj(this);
    }

    void removeBlock(int x, int y, int z) {
        blocks.put(Long.valueOf(key(x, y, z)), air);
        metadata.put(Long.valueOf(key(x, y, z)), Integer.valueOf(0));
        removeTileEntity(x, y, z);
    }

    void setPoweredAt(int x, int y, int z, boolean value) {
        loadChunk(x >> 4, z >> 4);
        poweredAt.put(Long.valueOf(key(x, y, z)), Boolean.valueOf(value));
    }

    void setTotalWorldTime(long time) {
        totalTime = time;
    }

    TileEntityChronoDial placeChronoDial(int x, int y, int z) {
        TileEntityChronoDial dial = new TileEntityChronoDial();
        putTile(x, y, z, CosmosContent.CHRONO_DIAL, 0, dial);
        return dial;
    }

    TileEntitySkySensor placeSkySensor(int x, int y, int z, int meta) {
        TileEntitySkySensor sensor = new TileEntitySkySensor();
        putTile(x, y, z, CosmosContent.SKY_SENSOR, meta, sensor);
        return sensor;
    }

    TileEntityPlanetarium placePlanetarium(int x, int y, int z) {
        TileEntityPlanetarium tile = new TileEntityPlanetarium();
        putTile(x, y, z, CosmosContent.PLANETARIUM, 0, tile);
        return tile;
    }

    TileEntityChest placeChest(int x, int y, int z, ItemStack stack) {
        TileEntityChest chest = new TileEntityChest();
        putTile(x, y, z, new TestChest(), 0, chest);
        if (stack != null) {
            chest.setInventorySlotContents(0, stack);
        }
        return chest;
    }

    TileEntityCable placeCable(int x, int y, int z, int partSide) {
        TileEntityCable cable = new TileEntityCable(true);
        putTile(x, y, z, new io.github.miguelsilvaporto.sccport.block.BlockCable(), 1, cable);
        if (partSide >= 0) {
            cable.addPart(partSide, new io.github.miguelsilvaporto.sccport.storage.ConnectorState());
        }
        return cable;
    }

    /** Connects a dial at (x,y,z) to a chest below a cable at (x+1,y,z). */
    TileEntityChest connectDialToChest(int x, int y, int z, ItemStack stack) {
        placeCable(x + 1, y, z, 0);
        TileEntityChest chest = placeChest(x + 1, y - 1, z, stack);
        io.github.miguelsilvaporto.sccport.storage.NetworkCache.invalidate(this);
        return chest;
    }

    public TestPlayerMP playerMP(String name, double x, double y, double z) {
        try {
            TestPlayerMP player = (TestPlayerMP) UNSAFE.allocateInstance(TestPlayerMP.class);
            player.worldObj = this;
            put(Entity.class, "boundingBox", player, AxisAlignedBB.getBoundingBox(0, 0, 0, 0, 0, 0));
            DataWatcher dataWatcher = new DataWatcher(player);
            dataWatcher.addObject(6, Float.valueOf(20.0F));
            put(Entity.class, "dataWatcher", player, dataWatcher);
            player.width = 0.6F;
            player.height = 1.8F;
            player.name = name;
            player.id = UUID.nameUUIDFromBytes(("cosmos:" + name).getBytes());
            player.alive = true;
            player.effects = new ArrayList<net.minecraft.potion.PotionEffect>();
            player.messages = new ArrayList<IChatComponent>();
            player.attributeMap = new ServersideAttributeMap();
            player.attributeMap.registerAttribute(SharedMonsterAttributes.maxHealth)
                .setBaseValue(20.0D);
            player.speed = (ModifiableAttributeInstance) player.attributeMap
                .registerAttribute(SharedMonsterAttributes.movementSpeed);
            player.speed.setBaseValue(0.1D);
            player.stepHeight = 0.5F;
            player.capabilities = new PlayerCapabilities();
            player.inventory = new InventoryPlayer(player);
            player.inventoryContainer = new EmptyContainer();
            player.openContainer = player.inventoryContainer;
            player.setPosition(x, y, z);
            player.setEntityId(970000 + playerEntities.size());
            playerEntities.add(player);
            loadedEntityList.add(player);
            return player;
        } catch (InstantiationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void put(Class<?> type, String field, Object target, Object value) {
        try {
            UNSAFE.putObject(target, UNSAFE.objectFieldOffset(type.getDeclaredField(field)), value);
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * The plain JUnit JVM has no Minecraft Bootstrap/FML Loader, so vanilla Blocks fields are
     * null. Install the handful of real block types the cosmos rules compare by identity
     * (stone, water, tallgrass, planks, dirt, netherrack, obsidian, chest) without touching the
     * FML-controlled block registry. Other suites keep using a null air sentinel.
     */
    private static final class TestVanillaBlock extends Block {

        TestVanillaBlock(net.minecraft.block.material.Material material, String name) {
            super(material);
            setBlockName(name);
            if (material == net.minecraft.block.material.Material.air) {
                setLightOpacity(0);
            }
        }
    }

    private static void ensureVanillaBlocks() {
        try {
            installBlock("air", new TestVanillaBlock(net.minecraft.block.material.Material.air, "air"));
            installBlock("stone", new TestVanillaBlock(net.minecraft.block.material.Material.rock, "stone"));
            installBlock("planks", new TestVanillaBlock(net.minecraft.block.material.Material.wood, "planks"));
            installBlock("water", new TestVanillaBlock(net.minecraft.block.material.Material.water, "water"));
            installBlock("tallgrass", new TestVanillaBlock(net.minecraft.block.material.Material.plants, "tallgrass"));
            installBlock("dirt", new TestVanillaBlock(net.minecraft.block.material.Material.ground, "dirt"));
            installBlock("netherrack", new TestVanillaBlock(net.minecraft.block.material.Material.rock, "netherrack"));
            installBlock("obsidian", new TestVanillaBlock(net.minecraft.block.material.Material.rock, "obsidian"));
            installBlock("chest", new TestVanillaBlock(net.minecraft.block.material.Material.rock, "chest"));
        } catch (Throwable error) {
            throw new ExceptionInInitializerError(error);
        }
    }

    private static void installBlock(String name, Block block) throws ReflectiveOperationException {
        Field field = net.minecraft.init.Blocks.class.getDeclaredField(name);
        if (field.get(null) != null) {
            return;
        }
        UNSAFE.putObject(UNSAFE.staticFieldBase(field), UNSAFE.staticFieldOffset(field), block);
    }

    static <T extends Item> T item(T item, String name) {
        register(Item.itemRegistry, Item.class, item, name, IDS.getAndIncrement());
        return item;
    }

    static <T extends Block> T block(T block, String name) {
        register(Block.blockRegistry, Block.class, block, name, IDS.getAndIncrement());
        return block;
    }

    static <T extends Block> T blockWithItem(T block, net.minecraft.item.ItemBlock item, String name) {
        int id = IDS.getAndIncrement();
        register(Block.blockRegistry, Block.class, block, name, id);
        register(Item.itemRegistry, Item.class, item, name, id);
        return block;
    }

    @SuppressWarnings("unchecked")
    private static synchronized void register(net.minecraft.util.RegistryNamespaced registry, Class<?> type, Object object,
        String name, int id) {
        try {
            java.lang.reflect.Field objects = net.minecraft.util.RegistrySimple.class.getDeclaredField("registryObjects");
            objects.setAccessible(true);
            ((Map<String, Object>) objects.get(registry)).put(name, object);
            java.lang.reflect.Field underlying = net.minecraft.util.RegistryNamespaced.class
                .getDeclaredField("underlyingIntegerMap");
            underlying.setAccessible(true);
            ((net.minecraft.util.ObjectIntIdentityMap) underlying.get(registry)).func_148746_a(object, id);
            java.lang.reflect.Field names = net.minecraft.util.RegistryNamespaced.class.getDeclaredField("field_148758_b");
            names.setAccessible(true);
            ((Map<Object, String>) names.get(registry)).put(object, name);
            Object delegate = type.getField("delegate")
                .get(object);
            java.lang.reflect.Field delegateName = cpw.mods.fml.common.registry.RegistryDelegate.Delegate.class
                .getDeclaredField("name");
            delegateName.setAccessible(true);
            delegateName.set(delegate, name);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public boolean blockExists(int x, int y, int z) {
        if (y < 0 || y >= 256) {
            return false;
        }
        return chunks.containsKey(Long.valueOf(chunkKey(x >> 4, z >> 4)));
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
    public boolean setBlock(int x, int y, int z, Block block, int meta, int flags) {
        removeTileEntity(x, y, z);
        putBlock(x, y, z, block, meta);
        return true;
    }

    @Override
    public boolean setBlockMetadataWithNotify(int x, int y, int z, int meta, int flags) {
        metadata.put(Long.valueOf(key(x, y, z)), Integer.valueOf(meta));
        return true;
    }

    @Override
    public void removeTileEntity(int x, int y, int z) {
        long k = key(x, y, z);
        tiles.remove(Long.valueOf(k));
        Chunk chunk = chunks.get(Long.valueOf(chunkKey(x >> 4, z >> 4)));
        if (chunk != null) {
            chunk.chunkTileEntityMap.remove(new ChunkPosition(x, y, z));
        }
    }

    @Override
    public void setTileEntity(int x, int y, int z, TileEntity tile) {
        if (tile == null) {
            removeTileEntity(x, y, z);
            return;
        }
        tiles.put(Long.valueOf(key(x, y, z)), tile);
        Chunk chunk = chunks.get(Long.valueOf(chunkKey(x >> 4, z >> 4)));
        if (chunk != null) {
            chunk.chunkTileEntityMap.put(new ChunkPosition(x, y, z), tile);
        }
    }

    @Override
    public void markBlockForUpdate(int x, int y, int z) {
        updates.add(new int[] { x, y, z });
    }

    @Override
    public void markBlockRangeForRenderUpdate(int x1, int y1, int z1, int x2, int y2, int z2) {}

    @Override
    public void markTileEntityChunkModified(int x, int y, int z, TileEntity tile) {}

    @Override
    public void func_147453_f(int x, int y, int z, Block block) {}

    @Override
    public void func_147487_a(String name, double x, double y, double z, int count, double dx, double dy, double dz,
        double speed) {
        particles.add(name);
    }

    @Override
    public void notifyBlocksOfNeighborChange(int x, int y, int z, Block block) {
        notifications++;
    }

    @Override
    public void notifyBlocksOfNeighborChange(int x, int y, int z, Block block, int side) {
        notifications++;
    }

    @Override
    public void notifyBlockChange(int x, int y, int z, Block block) {
        notifications++;
    }

    @Override
    public boolean spawnEntityInWorld(Entity entity) {
        if (entity != null && !spawned.contains(entity)) {
            spawned.add(entity);
            if (entity.worldObj == this && !loadedEntityList.contains(entity)) {
                loadedEntityList.add(entity);
            }
        }
        return true;
    }

    @Override
    public boolean isBlockIndirectlyGettingPowered(int x, int y, int z) {
        Boolean value = poweredAt.get(Long.valueOf(key(x, y, z)));
        return value == null ? powered : value.booleanValue();
    }

    @Override
    public WorldInfo getWorldInfo() {
        return info;
    }

    @Override
    public ChunkCoordinates getSpawnPoint() {
        return new ChunkCoordinates(0, 64, 0);
    }

    @Override
    public GameRules getGameRules() {
        return info.getGameRulesInstance();
    }

    @Override
    public long getTotalWorldTime() {
        return totalTime;
    }

    @Override
    public long getWorldTime() {
        return info.getWorldTime();
    }

    @Override
    public void setWorldTime(long time) {
        info.setWorldTime(time);
    }

    @Override
    public IChunkProvider createChunkProvider() {
        return chunkProvider;
    }

    @Override
    public IChunkProvider getChunkProvider() {
        return chunkProvider;
    }

    @Override
    public Chunk getChunkFromChunkCoords(int cx, int cz) {
        return chunks.get(Long.valueOf(chunkKey(cx, cz)));
    }

    @Override
    public boolean canBlockSeeTheSky(int x, int y, int z) {
        if (!seeSky || !blockExists(x, y, z)) {
            return false;
        }
        for (int yy = y + 1; yy < 256; yy++) {
            Block block = getBlock(x, yy, z);
            if (block != null && block != air && block.getLightOpacity() > 0) {
                return false;
            }
        }
        return true;
    }

    @Override
    public int getHeightValue(int x, int z) {
        if (!blockExists(x, 0, z)) {
            return 0;
        }
        for (int y = 255; y >= 0; y--) {
            Block block = getBlock(x, y, z);
            if (block != null && block != air) {
                return y + 1;
            }
        }
        return 0;
    }

    @Override
    public int getBlockLightValue(int x, int y, int z) {
        return blockLight;
    }

    @Override
    public int getBlockLightValue_do(int x, int y, int z, boolean combined) {
        return blockLight;
    }

    @Override
    public int getSavedLightValue(EnumSkyBlock type, int x, int y, int z) {
        return type == EnumSkyBlock.Block ? blockLight : 15;
    }

    @Override
    public void scheduleBlockUpdate(int x, int y, int z, Block block, int delay) {
        scheduled.add(new int[] { x, y, z, delay });
    }

    @Override
    public void playSoundEffect(double x, double y, double z, String soundName, float volume, float pitch) {
        sounds.add(soundName);
    }

    @Override
    public void spawnParticle(String particleName, double x, double y, double z, double velocityX, double velocityY,
        double velocityZ) {
        particles.add(particleName);
    }

    @Override
    public <T> List<T> getEntitiesWithinAABB(Class<T> type, AxisAlignedBB box) {
        List<T> found = new ArrayList<T>();
        for (Entity entity : loadedEntityList) {
            if (entity != null && !entity.isDead && type.isInstance(entity)
                && entity.boundingBox != null
                && entity.boundingBox.intersectsWith(box)) {
                found.add(type.cast(entity));
            }
        }
        return found;
    }

    @SuppressWarnings("rawtypes")
    @Override
    public List getEntitiesWithinAABBExcludingEntity(Entity except, AxisAlignedBB box) {
        List<Entity> found = new ArrayList<Entity>();
        for (Entity entity : loadedEntityList) {
            if (entity != null && entity != except && !entity.isDead
                && entity.boundingBox != null
                && entity.boundingBox.intersectsWith(box)) {
                found.add(entity);
            }
        }
        return found;
    }

    @SuppressWarnings("rawtypes")
    @Override
    public List getEntitiesWithinAABBExcludingEntity(Entity except, AxisAlignedBB box,
        net.minecraft.command.IEntitySelector selector) {
        return getEntitiesWithinAABBExcludingEntity(except, box);
    }

    void addEntity(Entity entity) {
        if (entity != null && !loadedEntityList.contains(entity)) {
            loadedEntityList.add(entity);
        }
    }

    @Override
    public Entity getEntityByID(int id) {
        for (Entity entity : loadedEntityList) {
            if (entity != null && entity.getEntityId() == id) {
                return entity;
            }
        }
        return null;
    }

    @Override
    protected int func_152379_p() {
        return 0;
    }
}
