package io.github.miguelsilvaporto.sccport.wormhole;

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
import net.minecraft.entity.DataWatcher;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.entity.player.PlayerCapabilities;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.profiler.Profiler;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraft.world.storage.ISaveHandler;
import net.minecraft.world.storage.MapStorage;

import io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.terminal.BlockWirelessReceiver;
import io.github.miguelsilvaporto.sccport.terminal.BlockWirelessTransmitter;
import sun.misc.Unsafe;

/** Minimal in-memory World for wormhole rules, travel and conservation tests. */
final class WormholeTestWorld extends World {

    private static final Unsafe UNSAFE;

    static {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            UNSAFE = (Unsafe) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    static final class TestBlock extends Block {

        private final boolean passable;

        TestBlock(Material material, boolean passable, String name) {
            super(material);
            this.passable = passable;
            if (name != null) {
                setBlockName(name);
            }
        }

        @Override
        public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
            return passable ? null : super.getCollisionBoundingBoxFromPool(world, x, y, z);
        }

        @Override
        public boolean isReplaceable(net.minecraft.world.IBlockAccess world, int x, int y, int z) {
            return passable && getMaterial() == Material.air;
        }
    }

    static final Block AIR = new TestBlock(Material.air, true, null);
    static final Block STONE = new TestBlock(Material.rock, false, null);
    static final Block WATER = new TestBlock(Material.water, true, null);
    static final Block LAVA = new TestBlock(Material.lava, true, null);
    static final Block FIRE = new TestBlock(Material.fire, true, null);
    static final Item TEST_ITEM = new Item();
    static final BlockWormholeGate GATE = new BlockWormholeGate();
    static final BlockCalculatorController CONTROLLER = new BlockCalculatorController();
    static final BlockWirelessTransmitter TRANSMITTER = new BlockWirelessTransmitter();
    static final BlockWirelessReceiver RECEIVER = new BlockWirelessReceiver();

    private Map<Long, Block> blocks;
    private Map<Long, Integer> metas;
    private Map<Long, TileEntity> tiles;
    private Set<Long> loadedChunks;
    List<Entity> entities;
    List<Object> players;
    private List<Object> worldAccesses;
    private List<Object> collidingBoundingBoxes;
    private FakeChunkProvider fakeProvider;
    long time;
    int unloadCalls;

    private WormholeTestWorld() {
        super(null, "", (WorldSettings) null, (WorldProvider) null, null);
    }

    static WormholeTestWorld create(int dimension) {
        try {
            WormholeTestWorld world = (WormholeTestWorld) UNSAFE.allocateInstance(WormholeTestWorld.class);
            init(world, dimension);
            return world;
        } catch (InstantiationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void init(WormholeTestWorld world, int dimension) {
        world.blocks = new HashMap<Long, Block>();
        world.metas = new HashMap<Long, Integer>();
        world.tiles = new HashMap<Long, TileEntity>();
        world.loadedChunks = new HashSet<Long>();
        world.entities = new ArrayList<Entity>();
        world.players = new ArrayList<Object>();
        world.worldAccesses = new ArrayList<Object>();
        world.collidingBoundingBoxes = new ArrayList<Object>();
        world.isRemote = false;
        world.rand = new Random(1234L);
        world.time = 1000L;
        world.fakeProvider = new FakeChunkProvider(world);
        put(world, "theProfiler", new Profiler());
        put(world, "loadedEntityList", world.entities);
        put(world, "playerEntities", world.players);
        put(world, "worldAccesses", world.worldAccesses);
        put(world, "collidingBoundingBoxes", world.collidingBoundingBoxes);
        put(world, "perWorldStorage", new MapStorage((ISaveHandler) null));
        WorldProvider provider = new WorldProvider() {

            @Override
            public String getDimensionName() {
                return "WormholeTest" + dimension;
            }
        };
        provider.setDimension(dimension);
        put(world, "provider", provider);
    }

    private static void put(Object target, String field, Object value) {
        try {
            Field declared = World.class.getDeclaredField(field);
            UNSAFE.putObject(target, UNSAFE.objectFieldOffset(declared), value);
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException(e);
        }
    }

    private static long key(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) y & 0xFFFL) << 26 | ((long) z & 0x3FFFFFFL);
    }

    private static long chunkKey(int cx, int cz) {
        return ((long) cx & 0xFFFFFFFFL) << 32 | ((long) cz & 0xFFFFFFFFL);
    }

    void loadChunk(int cx, int cz) {
        loadedChunks.add(Long.valueOf(chunkKey(cx, cz)));
    }

    void unloadChunk(int cx, int cz) {
        loadedChunks.remove(Long.valueOf(chunkKey(cx, cz)));
    }

    void unloadChunkAt(int x, int z) {
        unloadChunk(x >> 4, z >> 4);
    }

    boolean chunkLoaded(int cx, int cz) {
        return loadedChunks.contains(Long.valueOf(chunkKey(cx, cz)));
    }

    void putBlock(int x, int y, int z, Block block, int meta) {
        loadChunk(x >> 4, z >> 4);
        blocks.put(Long.valueOf(key(x, y, z)), block);
        metas.put(Long.valueOf(key(x, y, z)), Integer.valueOf(meta));
    }

    void putTile(int x, int y, int z, Block block, int meta, TileEntity tile) {
        putBlock(x, y, z, block, meta);
        if (tile != null) {
            tiles.put(Long.valueOf(key(x, y, z)), tile);
            tile.xCoord = x;
            tile.yCoord = y;
            tile.zCoord = z;
            tile.blockType = block;
            tile.setWorldObj(this);
        }
    }

    void removeTile(int x, int y, int z) {
        tiles.remove(Long.valueOf(key(x, y, z)));
    }

    TileEntity rawTile(int x, int y, int z) {
        return tiles.get(Long.valueOf(key(x, y, z)));
    }

    TileEntityWormholeGate gate(int x, int y, int z) {
        TileEntity tile = rawTile(x, y, z);
        return tile instanceof TileEntityWormholeGate ? (TileEntityWormholeGate) tile : null;
    }

    TileEntityWormholeGate putGate(int x, int y, int z, int meta) {
        TileEntityWormholeGate gate = new TileEntityWormholeGate();
        putTile(x, y, z, GATE, meta, gate);
        return gate;
    }

    TileEntityCalculatorController putController(int x, int y, int z, int energy) {
        TileEntityCalculatorController controller = new TileEntityCalculatorController();
        putTile(x, y, z, CONTROLLER, 0, controller);
        if (energy > 0) {
            controller.receiveEnergy(energy, false);
        }
        return controller;
    }

    long controllerStored(TileEntityCalculatorController controller) {
        return controller == null ? 0L
            : controller.energy()
                .stored();
    }

    void setControllerOnline(TileEntityCalculatorController controller, boolean value) {
        if (controller == null) {
            return;
        }
        try {
            Field field = TileEntityCalculatorController.class.getDeclaredField("online");
            UNSAFE.putBoolean(controller, UNSAFE.objectFieldOffset(field), value);
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException(e);
        }
    }

    void resetCache() {
        NetworkCache.clear();
    }

    void removeBlock(int x, int y, int z) {
        blocks.remove(Long.valueOf(key(x, y, z)));
        metas.remove(Long.valueOf(key(x, y, z)));
        removeTile(x, y, z);
    }

    void floor(int centerX, int y, int centerZ, int radius) {
        for (int x = centerX - radius; x <= centerX + radius; x++) {
            for (int z = centerZ - radius; z <= centerZ + radius; z++) {
                putBlock(x, y, z, STONE, 0);
            }
        }
    }

    int blockCount(Block block) {
        int count = 0;
        for (Block each : blocks.values()) {
            if (each == block) {
                count++;
            }
        }
        return count;
    }

    @Override
    public boolean blockExists(int x, int y, int z) {
        return y >= 0 && y < 256 && loadedChunks.contains(Long.valueOf(chunkKey(x >> 4, z >> 4)));
    }

    @Override
    public Block getBlock(int x, int y, int z) {
        Block block = blocks.get(Long.valueOf(key(x, y, z)));
        return block == null ? AIR : block;
    }

    @Override
    public int getBlockMetadata(int x, int y, int z) {
        Integer meta = metas.get(Long.valueOf(key(x, y, z)));
        return meta == null ? 0 : meta.intValue();
    }

    @Override
    public TileEntity getTileEntity(int x, int y, int z) {
        if (!blockExists(x, y, z)) {
            return null;
        }
        return tiles.get(Long.valueOf(key(x, y, z)));
    }

    @Override
    public boolean setBlock(int x, int y, int z, Block block, int meta, int flags) {
        if (y < 0 || y >= 256) {
            return false;
        }
        loadChunk(x >> 4, z >> 4);
        blocks.put(Long.valueOf(key(x, y, z)), block == null ? AIR : block);
        metas.put(Long.valueOf(key(x, y, z)), Integer.valueOf(meta));
        tiles.remove(Long.valueOf(key(x, y, z)));
        return true;
    }

    @Override
    public boolean setBlockToAir(int x, int y, int z) {
        return setBlock(x, y, z, AIR, 0, 3);
    }

    @Override
    public boolean setBlockMetadataWithNotify(int x, int y, int z, int meta, int flags) {
        if (!blockExists(x, y, z)) {
            return false;
        }
        metas.put(Long.valueOf(key(x, y, z)), Integer.valueOf(meta));
        return true;
    }

    @Override
    public void notifyBlockChange(int x, int y, int z, Block block) {}

    @Override
    public void markBlockForUpdate(int x, int y, int z) {}

    @Override
    public void markTileEntityChunkModified(int x, int y, int z, TileEntity tile) {}

    @Override
    public void removeTileEntity(int x, int y, int z) {
        tiles.remove(Long.valueOf(key(x, y, z)));
    }

    @Override
    public Entity getEntityByID(int entityId) {
        for (Entity entity : entities) {
            if (entity != null && entity.getEntityId() == entityId) {
                return entity;
            }
        }
        return null;
    }

    @Override
    public boolean spawnEntityInWorld(Entity entity) {
        if (entity == null) {
            return false;
        }
        if (!entities.contains(entity)) {
            entities.add(entity);
        }
        if (entity instanceof EntityPlayer && !players.contains(entity)) {
            players.add(entity);
        }
        entity.worldObj = this;
        return true;
    }

    @Override
    public void removePlayerEntityDangerously(Entity entity) {
        entities.remove(entity);
        players.remove(entity);
        entity.setDead();
    }

    void removeEntityForTest(Entity entity) {
        entities.remove(entity);
        players.remove(entity);
        entity.isDead = true;
    }

    void detachForTest(Entity entity) {
        entities.remove(entity);
        players.remove(entity);
        entity.isDead = false;
    }

    boolean hasEntity(Entity entity) {
        return entities.contains(entity);
    }

    void addEntityForTest(Entity entity) {
        if (!entities.contains(entity)) {
            entities.add(entity);
        }
        if (entity instanceof EntityPlayer && !players.contains(entity)) {
            players.add(entity);
        }
        entity.worldObj = this;
        entity.isDead = false;
    }

    @Override
    @SuppressWarnings("rawtypes")
    public List getEntitiesWithinAABB(Class type, AxisAlignedBB box) {
        List<Entity> found = new ArrayList<Entity>();
        for (Entity entity : entities) {
            if (type.isInstance(entity) && !entity.isDead
                && entity.boundingBox != null
                && entity.boundingBox.intersectsWith(box)) {
                found.add(entity);
            }
        }
        return found;
    }

    @Override
    public long getTotalWorldTime() {
        return time;
    }

    @Override
    public IChunkProvider getChunkProvider() {
        return fakeProvider;
    }

    @Override
    public Chunk getChunkFromChunkCoords(int cx, int cz) {
        return fakeProvider.provideChunk(cx, cz);
    }

    @Override
    public int getHeightValue(int x, int z) {
        return 70;
    }

    @Override
    public boolean func_147451_t(int x, int y, int z) {
        return false;
    }

    @Override
    public boolean handleMaterialAcceleration(AxisAlignedBB box, Material material, Entity entity) {
        return false;
    }

    @Override
    public boolean isMaterialInBB(AxisAlignedBB box, Material material) {
        return false;
    }

    @Override
    public boolean isAnyLiquid(AxisAlignedBB box) {
        return false;
    }

    @Override
    protected IChunkProvider createChunkProvider() {
        return null;
    }

    @Override
    protected int func_152379_p() {
        return 0;
    }

    static final class FakeChunkProvider extends ChunkProviderServer {

        private final WormholeTestWorld world;
        private int queuedX = Integer.MIN_VALUE;
        private int queuedZ = Integer.MIN_VALUE;

        FakeChunkProvider(WormholeTestWorld world) {
            super(null, null, null);
            this.world = world;
        }

        @Override
        public boolean chunkExists(int cx, int cz) {
            return world.chunkLoaded(cx, cz);
        }

        @Override
        public Chunk provideChunk(int cx, int cz) {
            world.loadChunk(cx, cz);
            return null;
        }

        @Override
        public void unloadChunksIfNotNearSpawn(int cx, int cz) {
            queuedX = cx;
            queuedZ = cz;
        }

        @Override
        public boolean unloadQueuedChunks() {
            if (queuedX != Integer.MIN_VALUE) {
                world.unloadCalls++;
                world.unloadChunk(queuedX, queuedZ);
                queuedX = Integer.MIN_VALUE;
                queuedZ = Integer.MIN_VALUE;
            }
            return false;
        }
    }

    /** A creature for leash tests. */
    static final class TestCreature extends EntityCreature {

        TestCreature(World world) {
            super(world);
            setSize(0.8F, 1.2F);
        }

        @Override
        public void onUpdate() {}
    }

    /** A simple riding entity for passenger tree tests. */
    static final class TestCarrier extends Entity {

        TestCarrier(World world) {
            super(world);
            setSize(0.8F, 0.8F);
        }

        @Override
        public void onUpdate() {}

        @Override
        protected void entityInit() {}

        @Override
        public void writeEntityToNBT(NBTTagCompound tag) {}

        @Override
        public void readEntityFromNBT(NBTTagCompound tag) {}
    }

    /** A fake server player that records chat/action-bar messages and open GUI requests. */
    static final class PlayerMP extends EntityPlayerMP
        implements io.github.miguelsilvaporto.sccport.notice.ActionBarReceiver {

        String name;
        UUID id;
        boolean sneaking;
        boolean alive = true;
        int openedGui = -1;
        int openedX;
        int openedY;
        int openedZ;
        List<IChatComponent> messages;
        List<IChatComponent> actionBars;

        private PlayerMP() {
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
        public void mountEntity(Entity entity) {
            if (ridingEntity != null) {
                ridingEntity.riddenByEntity = null;
            }
            if (entity != null) {
                if (entity.riddenByEntity != null) {
                    entity.riddenByEntity.ridingEntity = null;
                }
                entity.riddenByEntity = this;
            }
            ridingEntity = entity;
        }

        @Override
        public UUID getUniqueID() {
            return id;
        }

        @Override
        public String getCommandSenderName() {
            return name;
        }

        @Override
        public float getEyeHeight() {
            return 1.62F;
        }

        @Override
        public ItemStack getEquipmentInSlot(int slot) {
            return null;
        }

        @Override
        public void addChatMessage(IChatComponent component) {
            if (component != null) {
                messages.add(component);
            }
        }

        @Override
        public void showActionBar(IChatComponent component) {
            if (component != null) {
                actionBars.add(component);
            }
        }

        @Override
        public boolean canCommandSenderUseCommand(int level, String command) {
            return false;
        }

        @Override
        public ChunkCoordinates getPlayerCoordinates() {
            return new ChunkCoordinates(0, 0, 0);
        }

        @Override
        protected void fall(float distance) {}

        @Override
        public void closeContainer() {}

        @Override
        public void closeScreen() {
            closedScreens++;
        }

        public int closedScreens;

        @Override
        public void openGui(Object mod, int modGuiId, net.minecraft.world.World world, int x, int y, int z) {
            openedGui = modGuiId;
            openedX = x;
            openedY = y;
            openedZ = z;
        }

        void hold(ItemStack stack) {
            inventory.mainInventory[inventory.currentItem] = stack;
        }

        String lastMessageKey() {
            for (int i = messages.size() - 1; i >= 0; i--) {
                String key = firstTranslationKey(messages.get(i));
                if (key != null) {
                    return key;
                }
            }
            return null;
        }

        String lastActionBarKey() {
            for (int i = actionBars.size() - 1; i >= 0; i--) {
                String key = firstTranslationKey(actionBars.get(i));
                if (key != null) {
                    return key;
                }
            }
            return null;
        }

        private static String firstTranslationKey(IChatComponent component) {
            if (component instanceof net.minecraft.util.ChatComponentTranslation) {
                return ((net.minecraft.util.ChatComponentTranslation) component).getKey();
            }
            for (Object sibling : component.getSiblings()) {
                if (sibling instanceof IChatComponent) {
                    String key = firstTranslationKey((IChatComponent) sibling);
                    if (key != null) {
                        return key;
                    }
                }
            }
            return null;
        }
    }

    PlayerMP playerMP(String name, double x, double y, double z) {
        try {
            PlayerMP player = (PlayerMP) UNSAFE.allocateInstance(PlayerMP.class);
            player.worldObj = this;
            UNSAFE.putObject(
                player,
                UNSAFE.objectFieldOffset(Entity.class.getDeclaredField("boundingBox")),
                AxisAlignedBB.getBoundingBox(x, y, z, x, y, z));
            DataWatcher watcher = new DataWatcher(player);
            watcher.addObject(0, Byte.valueOf((byte) 0));
            watcher.addObject(1, Byte.valueOf((byte) 0));
            UNSAFE.putObject(player, UNSAFE.objectFieldOffset(Entity.class.getDeclaredField("dataWatcher")), watcher);
            player.width = 0.6F;
            player.height = 1.8F;
            player.name = name;
            player.id = UUID.nameUUIDFromBytes(("mp:" + name).getBytes());
            player.alive = true;
            player.openedGui = -1;
            player.messages = new ArrayList<IChatComponent>();
            player.actionBars = new ArrayList<IChatComponent>();
            player.capabilities = new PlayerCapabilities();
            player.inventory = new InventoryPlayer(player);
            player.setPosition(x, y, z);
            player.setEntityId(950000 + entities.size());
            players.add(player);
            entities.add(player);
            return player;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    EntityCreature creature(double x, double y, double z) {
        TestCreature creature = new TestCreature(this);
        creature.setPosition(x, y, z);
        creature.setEntityId(960000 + entities.size());
        addEntityForTest(creature);
        return creature;
    }

    Entity carrier(double x, double y, double z) {
        TestCarrier carrier = new TestCarrier(this);
        carrier.setPosition(x, y, z);
        carrier.setEntityId(970000 + entities.size());
        addEntityForTest(carrier);
        return carrier;
    }

    Entity item(double x, double y, double z, Item item, int count) {
        net.minecraft.entity.item.EntityItem entity = new net.minecraft.entity.item.EntityItem(
            this,
            x,
            y,
            z,
            new ItemStack(item, count));
        entity.setEntityId(980000 + entities.size());
        addEntityForTest(entity);
        return entity;
    }

    static void cleanup() {
        WormholeTravel.resetMoverForTest();
        WormholeNetworks.worldLookup = WormholeNetworks.DIMMANAGER;
        WormholeProtection.guard = WormholeProtection.FORGE;
        WormholeMod.proxy = new WormholeCommonProxy();
        WormholeMod.instance = null;
    }
}
