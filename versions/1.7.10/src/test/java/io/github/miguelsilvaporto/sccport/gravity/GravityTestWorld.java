package io.github.miguelsilvaporto.sccport.gravity;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.block.Block;
import net.minecraft.block.BlockFalling;
import net.minecraft.block.material.Material;
import net.minecraft.entity.DataWatcher;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.entity.player.PlayerCapabilities;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.profiler.Profiler;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.chunk.IChunkProvider;

import cpw.mods.fml.common.registry.RegistryDelegate;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import sun.misc.Unsafe;

/** A world of a few blocks and entities without the game around it; entities move and save with the real code. */
public final class GravityTestWorld extends World {

    private static final Unsafe UNSAFE;
    private static final AtomicInteger IDS = new AtomicInteger(3300);

    static {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            UNSAFE = (Unsafe) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    static final Block AIR = new Block(Material.air) {

        @Override
        public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
            return null;
        }

        @Override
        public boolean isReplaceable(net.minecraft.world.IBlockAccess world, int x, int y, int z) {
            return true;
        }
    };
    static final Item STONE_ITEM = item("gravity_test:stone_item");
    static final Item DIRT_ITEM = item("gravity_test:dirt_item");
    static final Item SAND_ITEM = item("gravity_test:sand_item");
    static final Item LOOT = item("gravity_test:loot");
    static final Block STONE = block(new Plain(Material.rock, 1.5F, STONE_ITEM), "gravity_test:stone");
    static final Block DIRT = block(new Plain(Material.ground, 0.5F, DIRT_ITEM), "gravity_test:dirt");
    static final Block NOTHING_LEFT = block(new Plain(Material.ground, 0.3F, null), "gravity_test:nothing");
    static final Block BEDROCK = block(new Plain(Material.rock, -1.0F, STONE_ITEM), "gravity_test:bedrock");
    static final Block SAND = block(new Sand(), "gravity_test:sand");
    static final Block CHEST = block(new Chest(), "gravity_test:chest");
    static final Block THREE = block(new Three(), "gravity_test:three");
    static final BlockGravityLift LIFT = new BlockGravityLift();
    static final GravityGauntletItem GAUNTLET = named(new GravityGauntletItem(), "gravity_test:gauntlet");
    static final StarLassoItem LASSO = named(new StarLassoItem(), "gravity_test:lasso");
    static final StarBubbleItem BUBBLE = named(new StarBubbleItem(), "gravity_test:bubble");
    static final LittleStarItem STAR = named(new LittleStarItem(), "gravity_test:star");
    static final GravityGrenadeItem GRENADE = named(new GravityGrenadeItem(), "gravity_test:grenade");

    static {
        GravityContent.BUBBLE = BUBBLE;
        GravityContent.LITTLE_STAR = STAR;
        EntityList.addMapping(Cow.class, "gravity_test_cow", 201);
        EntityList.addMapping(Zombie.class, "gravity_test_zombie", 202);
        EntityList.addMapping(Homeless.class, "gravity_test_homeless", 205);
        EntityList.addMapping(LiftedBlockEntity.class, "gravity_test_block", 203);
        EntityList.addMapping(LittleStarEntity.class, "gravity_test_star", 204);
        register(
            Item.itemRegistry,
            Item.class,
            new ItemBlock(THREE),
            "gravity_test:three",
            Block.getIdFromBlock(THREE));
    }

    static final class Plain extends Block {

        private final Item drop;

        Plain(Material material, float hardness, Item drop) {
            super(material);
            if (hardness < 0.0F) {
                setBlockUnbreakable();
            } else {
                setHardness(hardness);
            }
            this.drop = drop;
        }

        @Override
        public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
            return new ArrayList<ItemStack>(
                drop == null ? new ArrayList<ItemStack>() : Arrays.asList(new ItemStack(drop, 1, meta)));
        }
    }

    static final class Sand extends BlockFalling {

        Sand() {
            setHardness(5.0F);
        }

        @Override
        public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
            return new ArrayList<ItemStack>(Arrays.asList(new ItemStack(SAND_ITEM, 1, meta)));
        }
    }

    static final class Chest extends Block {

        Chest() {
            super(Material.wood);
            setHardness(0.1F);
        }

        @Override
        public boolean hasTileEntity(int meta) {
            return true;
        }
    }

    static final class Three extends Block {

        Three() {
            super(Material.plants);
            setHardness(0.5F);
        }

        @Override
        public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
            return new ArrayList<ItemStack>(
                Arrays.asList(new ItemStack(LOOT), new ItemStack(LOOT), new ItemStack(LOOT)));
        }
    }

    public static class Cow extends EntityCreature {

        float most = 20.0F;
        String riches = "";

        public Cow(World world) {
            super(world);
            setSize(0.9F, 1.3F);
        }

        @Override
        public void writeEntityToNBT(NBTTagCompound tag) {
            super.writeEntityToNBT(tag);
            tag.setString("Riches", riches);
        }

        @Override
        public void readEntityFromNBT(NBTTagCompound tag) {
            super.readEntityFromNBT(tag);
            riches = tag.getString("Riches");
        }

        /** The mind of the creature needs the running game and is not what is tested here. */
        @Override
        public void onUpdate() {}

        Cow health(float max, float now) {
            getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(max);
            setHealth(now);
            return this;
        }
    }

    /** Can be saved, but the game cannot build it again: it lacks the usual constructor. */
    public static final class Homeless extends Cow {

        Homeless(World world, int ignored) {
            super(world);
        }
    }

    public static final class Zombie extends Cow implements IMob {

        public Zombie(World world) {
            super(world);
        }
    }

    static final class Player extends EntityPlayer {

        boolean sneaking;
        boolean alive;
        String name;
        UUID id;

        private Player() {
            super(null, null);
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
        public void addChatMessage(IChatComponent component) {}

        @Override
        public boolean canCommandSenderUseCommand(int level, String command) {
            return false;
        }

        @Override
        public ChunkCoordinates getPlayerCoordinates() {
            return new ChunkCoordinates();
        }

        /** Asks the event bus, which needs the running game. */
        @Override
        protected void fall(float distance) {}

        Player hold(ItemStack stack) {
            inventory.mainInventory[inventory.currentItem] = stack;
            return this;
        }
    }

    static final class PlayerMP extends EntityPlayerMP {

        boolean sneaking;
        boolean alive;
        boolean failAlive;
        String name;
        UUID id;

        private PlayerMP() {
            super(null, null, null, null);
        }

        @Override
        public boolean isEntityAlive() {
            if (failAlive) {
                throw new IllegalStateException("test failure");
            }
            return alive && !isDead;
        }

        @Override
        public boolean isSneaking() {
            return sneaking;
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
        public void addChatMessage(IChatComponent component) {}

        @Override
        public boolean canCommandSenderUseCommand(int level, String command) {
            return false;
        }

        @Override
        public ChunkCoordinates getPlayerCoordinates() {
            return new ChunkCoordinates();
        }

        @Override
        protected void fall(float distance) {}
    }

    private Map<String, Block> blocks;
    private Map<String, Integer> metas;
    private Map<String, TileEntity> tiles;
    Set<String> unloaded;
    List<Entity> entities;
    boolean refuseSpawn;
    /** Ground without an edge, so that nothing thrown far falls out of the world. */
    boolean endless;
    long time;

    private GravityTestWorld() {
        super(null, "", (WorldSettings) null, (WorldProvider) null, null);
    }

    public static GravityTestWorld create() {
        try {
            GravityTestWorld world = (GravityTestWorld) UNSAFE.allocateInstance(GravityTestWorld.class);
            world.blocks = new HashMap<String, Block>();
            world.metas = new HashMap<String, Integer>();
            world.tiles = new HashMap<String, TileEntity>();
            world.unloaded = new HashSet<String>();
            world.entities = new ArrayList<Entity>();
            world.rand = new Random(7L);
            world.time = 1000L;
            world.difficultySetting = EnumDifficulty.NORMAL;
            put(World.class, "provider", world, new WorldProvider() {

                @Override
                public String getDimensionName() {
                    return "test";
                }
            });
            put(World.class, "theProfiler", world, new Profiler());
            put(World.class, "loadedEntityList", world, world.entities);
            put(World.class, "playerEntities", world, new ArrayList<Object>());
            put(World.class, "collidingBoundingBoxes", world, new ArrayList<Object>());
            put(World.class, "worldAccesses", world, new ArrayList<Object>());
            return world;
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

    Player player(String name, double x, double y, double z) {
        try {
            Player player = (Player) UNSAFE.allocateInstance(Player.class);
            player.worldObj = this;
            put(Entity.class, "boundingBox", player, AxisAlignedBB.getBoundingBox(0, 0, 0, 0, 0, 0));
            player.width = 0.6F;
            player.height = 1.8F;
            player.name = name;
            player.id = UUID.nameUUIDFromBytes(name.getBytes());
            player.alive = true;
            player.capabilities = new PlayerCapabilities();
            player.inventory = new InventoryPlayer(player);
            player.setPosition(x, y, z);
            player.setEntityId(900000 + playerEntities.size());
            addPlayer(player);
            return player;
        } catch (InstantiationException e) {
            throw new IllegalStateException(e);
        }
    }

    @SuppressWarnings("unchecked")
    private void addPlayer(Player player) {
        playerEntities.add(player);
        entities.add(player);
    }

    PlayerMP playerMP(String name, double x, double y, double z) {
        try {
            PlayerMP player = (PlayerMP) UNSAFE.allocateInstance(PlayerMP.class);
            player.worldObj = this;
            put(Entity.class, "boundingBox", player, AxisAlignedBB.getBoundingBox(0, 0, 0, 0, 0, 0));
            DataWatcher dataWatcher = new DataWatcher(player);
            dataWatcher.addObject(0, Byte.valueOf((byte) 0));
            dataWatcher.addObject(1, Byte.valueOf((byte) 0));
            put(Entity.class, "dataWatcher", player, dataWatcher);
            player.width = 0.6F;
            player.height = 1.8F;
            player.name = name;
            player.id = UUID.nameUUIDFromBytes(("mp:" + name).getBytes());
            player.alive = true;
            player.capabilities = new PlayerCapabilities();
            player.inventory = new InventoryPlayer(player);
            player.setPosition(x, y, z);
            player.setEntityId(950000 + playerEntities.size());
            playerEntities.add(player);
            entities.add(player);
            return player;
        } catch (InstantiationException e) {
            throw new IllegalStateException(e);
        }
    }

    static ItemStack full(Item item) {
        ItemStack stack = new ItemStack(item);
        StellarGear.setEnergy(stack, 250000);
        return stack;
    }

    void floor(int y, int radius) {
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                set(x, y, z, STONE);
            }
        }
    }

    void set(int x, int y, int z, Block block) {
        setBlock(x, y, z, block, 0, 3);
    }

    void put(int x, int y, int z, Block block, TileEntity tile) {
        setBlock(x, y, z, block, 0, 3);
        if (tile != null) {
            tile.setWorldObj(this);
            tile.xCoord = x;
            tile.yCoord = y;
            tile.zCoord = z;
            tile.blockType = block;
            tiles.put(key(x, y, z), tile);
        }
    }

    TileEntityGravityLift lift(int x, int y, int z) {
        set(x, y, z, LIFT);
        TileEntityGravityLift tile = new TileEntityGravityLift();
        tile.setWorldObj(this);
        tile.xCoord = x;
        tile.yCoord = y;
        tile.zCoord = z;
        tiles.put(key(x, y, z), tile);
        return tile;
    }

    /** One tick of the world and then of the gauntlets, as on the server. */
    void step() {
        time++;
        for (Entity entity : new ArrayList<Entity>(entities)) {
            if (!entity.isDead && !(entity instanceof EntityPlayer)) {
                entity.onUpdate();
            }
        }
        for (Object each : new ArrayList<Object>(entities)) {
            if (((Entity) each).isDead) {
                entities.remove(each);
            }
        }
        Gauntlet.tick();
    }

    /** The chunk goes: everything in it is written, forgotten and read again as a new entity. */
    void reload() {
        List<NBTTagCompound> saved = new ArrayList<NBTTagCompound>();
        for (Entity entity : new ArrayList<Entity>(entities)) {
            if (!(entity instanceof EntityPlayer)) {
                NBTTagCompound tag = new NBTTagCompound();
                if (entity.writeToNBTOptional(tag)) {
                    saved.add((NBTTagCompound) tag.copy());
                }
                entities.remove(entity);
            }
        }
        for (NBTTagCompound tag : saved) {
            entities.add(EntityList.createEntityFromNBT(tag, this));
        }
    }

    <T extends Entity> List<T> all(Class<T> type) {
        List<T> found = new ArrayList<T>();
        for (Entity entity : entities) {
            if (type.isInstance(entity) && !entity.isDead) {
                found.add(type.cast(entity));
            }
        }
        return found;
    }

    int placed(Block block) {
        int count = 0;
        for (Block each : blocks.values()) {
            count += each == block ? 1 : 0;
        }
        return count;
    }

    int lying(Item item) {
        int count = 0;
        for (EntityItem each : all(EntityItem.class)) {
            count += each.getEntityItem()
                .getItem() == item ? each.getEntityItem().stackSize : 0;
        }
        return count;
    }

    private static String key(int x, int y, int z) {
        return x + "/" + y + "/" + z;
    }

    @Override
    public boolean blockExists(int x, int y, int z) {
        return y >= 0 && y < 256 && !unloaded.contains((x >> 4) + "/" + (z >> 4));
    }

    @Override
    public Block getBlock(int x, int y, int z) {
        Block block = blocks.get(key(x, y, z));
        return block != null ? block : endless && y <= 63 ? STONE : AIR;
    }

    @Override
    public int getBlockMetadata(int x, int y, int z) {
        Integer meta = metas.get(key(x, y, z));
        return meta == null ? 0 : meta.intValue();
    }

    @Override
    public TileEntity getTileEntity(int x, int y, int z) {
        return tiles.get(key(x, y, z));
    }

    @Override
    public boolean setBlock(int x, int y, int z, Block block, int meta, int flags) {
        if (y < 0 || y >= 256) {
            return false;
        }
        blocks.put(key(x, y, z), block);
        metas.put(key(x, y, z), Integer.valueOf(meta));
        tiles.remove(key(x, y, z));
        return true;
    }

    @Override
    public boolean setBlockToAir(int x, int y, int z) {
        return setBlock(x, y, z, AIR, 0, 3);
    }

    @Override
    public boolean spawnEntityInWorld(Entity entity) {
        return !refuseSpawn && entities.add(entity);
    }

    @Override
    public Entity getEntityByID(int id) {
        for (Entity entity : entities) {
            if (entity.getEntityId() == id) {
                return entity;
            }
        }
        return null;
    }

    @SuppressWarnings("rawtypes")
    @Override
    public List getEntitiesWithinAABBExcludingEntity(Entity except, AxisAlignedBB box) {
        List<Entity> found = new ArrayList<Entity>();
        for (Entity entity : entities) {
            if (entity != except && !entity.isDead && entity.boundingBox.intersectsWith(box)) {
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

    @SuppressWarnings("rawtypes")
    @Override
    public List getEntitiesWithinAABB(Class type, AxisAlignedBB box) {
        List<Entity> found = new ArrayList<Entity>();
        for (Entity entity : entities) {
            if (type.isInstance(entity) && entity.boundingBox.intersectsWith(box)) {
                found.add(entity);
            }
        }
        return found;
    }

    @Override
    public boolean canPlaceEntityOnSide(Block block, int x, int y, int z, boolean ignore, int side, Entity except,
        ItemStack stack) {
        return y >= 0 && y < 256 && getBlock(x, y, z) == AIR;
    }

    @Override
    public boolean isAnyLiquid(AxisAlignedBB box) {
        return false;
    }

    @Override
    public boolean isMaterialInBB(AxisAlignedBB box, Material material) {
        return false;
    }

    @Override
    public boolean handleMaterialAcceleration(AxisAlignedBB box, Material material, Entity entity) {
        return false;
    }

    @Override
    public boolean checkChunksExist(int x1, int y1, int z1, int x2, int y2, int z2) {
        return true;
    }

    @Override
    public boolean func_147470_e(AxisAlignedBB box) {
        return false;
    }

    @Override
    public void markBlockForUpdate(int x, int y, int z) {}

    @Override
    public void markTileEntityChunkModified(int x, int y, int z, TileEntity tile) {}

    @Override
    public void func_147453_f(int x, int y, int z, Block block) {}

    @Override
    public long getTotalWorldTime() {
        return time;
    }

    @Override
    public int getHeightValue(int x, int z) {
        return 70;
    }

    @Override
    protected IChunkProvider createChunkProvider() {
        return null;
    }

    @Override
    protected int func_152379_p() {
        return 0;
    }

    // ------------------------------------------------------------ registry without the game

    private static Item item(String name) {
        return named(new Item(), name);
    }

    private static <T extends Item> T named(T item, String name) {
        register(Item.itemRegistry, Item.class, item, name);
        return item;
    }

    private static Block block(Block block, String name) {
        register(Block.blockRegistry, Block.class, block, name);
        return block;
    }

    @SuppressWarnings("unchecked")
    private static synchronized void register(RegistryNamespaced registry, Class<?> type, Object object, String name) {
        register(registry, type, object, name, IDS.getAndIncrement());
    }

    private static synchronized void register(RegistryNamespaced registry, Class<?> type, Object object, String name,
        int id) {
        try {
            ((Map<String, Object>) field(RegistrySimple.class, "registryObjects").get(registry)).put(name, object);
            ((ObjectIntIdentityMap) field(RegistryNamespaced.class, "underlyingIntegerMap").get(registry))
                .func_148746_a(object, id);
            ((Map<Object, String>) field(RegistryNamespaced.class, "field_148758_b").get(registry)).put(object, name);
            Object delegate = type.getField("delegate")
                .get(object);
            field(RegistryDelegate.Delegate.class, "name").set(delegate, name);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Field field(Class<?> type, String name) throws NoSuchFieldException {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
