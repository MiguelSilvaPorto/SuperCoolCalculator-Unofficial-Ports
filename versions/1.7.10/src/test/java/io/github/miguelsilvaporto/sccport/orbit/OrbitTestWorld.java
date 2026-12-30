package io.github.miguelsilvaporto.sccport.orbit;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.DataWatcher;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.IAttribute;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.ai.attributes.ModifiableAttributeInstance;
import net.minecraft.entity.ai.attributes.ServersideAttributeMap;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.entity.player.PlayerCapabilities;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.PotionEffect;
import net.minecraft.profiler.Profiler;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;
import net.minecraft.util.Vec3;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.chunk.IChunkProvider;

import cpw.mods.fml.common.registry.RegistryDelegate;
import io.github.miguelsilvaporto.sccport.gear.GearEffect;
import io.github.miguelsilvaporto.sccport.gear.StellarExoItem;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import sun.misc.Unsafe;

/** Small fake world with the real entity, tile and item code for the orbit rules. */
public final class OrbitTestWorld extends World {

    private static final Unsafe UNSAFE;
    private static final AtomicInteger IDS = new AtomicInteger(3800);

    static final Block AIR = new Block(Material.air) {

        @Override
        public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
            return null;
        }

        @Override
        public boolean isReplaceable(net.minecraft.world.IBlockAccess world, int x, int y, int z) {
            return true;
        }

        @Override
        public boolean isAir(net.minecraft.world.IBlockAccess world, int x, int y, int z) {
            return true;
        }

        @Override
        public boolean isOpaqueCube() {
            return false;
        }
    };

    public static final class EmptyContainer extends net.minecraft.inventory.Container {

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return true;
        }

        @Override
        public ItemStack transferStackInSlot(EntityPlayer player, int index) {
            return null;
        }
    }

    static final class Plain extends Block {

        Plain(Material material) {
            super(material);
        }
    }

    static final Block STONE = block(new Plain(Material.rock), "orbit_test:stone");
    static final Item STONE_ITEM = named(new Item(), "orbit_test:stone_item");

    static final OrbitFormationItem FORMATION = named(new OrbitFormationItem(), "orbit_test:formation");
    static final OrbitSatelliteItem[] SATELLITES = new OrbitSatelliteItem[OrbitRole.values().length];
    static final ConstellationExpansionItem EXPANSION_I = named(
        new ConstellationExpansionItem(5, false),
        "orbit_test:expansion_i");
    static final ConstellationExpansionItem EXPANSION_II = named(
        new ConstellationExpansionItem(6, true),
        "orbit_test:expansion_ii");
    static final ConstellationPedestalBlock PEDESTAL = new ConstellationPedestalBlock();
    static final Item PEDESTAL_ITEM;
    static final OrbitLightBlock ORBIT_LIGHT = new OrbitLightBlock();
    static final Item TEST_SWORD = damageableItem("orbit_test:sword");
    static final StellarExoItem EXO_CHEST = named(
        new StellarExoItem(GearEffect.Kind.EXO_CHEST),
        "orbit_test:exo_chest");
    static final Item LOOT = named(new Item(), "orbit_test:loot");

    static {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            UNSAFE = (Unsafe) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
        register(Block.blockRegistry, Block.class, PEDESTAL, "orbit_test:pedestal_block");
        register(Block.blockRegistry, Block.class, ORBIT_LIGHT, "orbit_test:orbit_light_block");
        PEDESTAL_ITEM = new ItemConstellationPedestal(PEDESTAL);
        register(
            Item.itemRegistry,
            Item.class,
            PEDESTAL_ITEM,
            "orbit_test:pedestal_item",
            Block.getIdFromBlock(PEDESTAL));
        for (OrbitRole role : OrbitRole.values()) {
            OrbitSatelliteItem item = named(new OrbitSatelliteItem(role), "orbit_test:satellite_" + role.id);
            SATELLITES[role.ordinal()] = item;
            OrbitContent.SATELLITES.put(role, item);
        }
        OrbitContent.FORMATION = FORMATION;
        OrbitContent.EXPANSION_I = EXPANSION_I;
        OrbitContent.EXPANSION_II = EXPANSION_II;
        OrbitContent.PEDESTAL = PEDESTAL;
        OrbitContent.ORBIT_LIGHT = ORBIT_LIGHT;
        net.minecraft.tileentity.TileEntity
            .addMapping(TileEntityConstellationPedestal.class, "orbit_test:constellation_pedestal");
    }

    private static Item damageableItem(String name) {
        Item item = new Item();
        item.setMaxStackSize(1);
        item.setMaxDamage(100);
        return named(item, name);
    }

    public static final class TestZombie extends EntityCreature implements IMob {

        public float damageTaken;
        public int hits;
        public net.minecraft.util.DamageSource lastSource;

        public TestZombie(World world) {
            super(world);
            setSize(0.6F, 1.8F);
            setPosition(0.0D, 0.0D, 0.0D);
        }

        @Override
        public boolean isEntityAlive() {
            return !isDead;
        }

        @Override
        public boolean attackEntityFrom(net.minecraft.util.DamageSource source, float amount) {
            damageTaken += amount;
            hits++;
            lastSource = source;
            return true;
        }

        @Override
        public net.minecraft.entity.EnumCreatureAttribute getCreatureAttribute() {
            return net.minecraft.entity.EnumCreatureAttribute.UNDEAD;
        }

        @Override
        public void onUpdate() {}
    }

    public static final class TestPlayer extends EntityPlayer {

        public String name;
        public UUID id;
        public boolean sneaking;
        public boolean alive = true;
        public List<IChatComponent> messages;
        public List<PotionEffect> effects;
        public ServersideAttributeMap attributeMap;

        private TestPlayer() {
            super(null, null);
        }

        @Override
        public IAttributeInstance getEntityAttribute(IAttribute attribute) {
            return attributeMap == null ? null : attributeMap.getAttributeInstance(attribute);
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
        @SuppressWarnings("rawtypes")
        public Collection getActivePotionEffects() {
            return new ArrayList<PotionEffect>(effects);
        }

        @Override
        public void removePotionEffect(int id) {
            for (int i = effects.size() - 1; i >= 0; i--) {
                if (effects.get(i)
                    .getPotionID() == id) {
                    effects.remove(i);
                }
            }
        }

        @Override
        public ItemStack getEquipmentInSlot(int slot) {
            return null;
        }

        @Override
        public void addChatMessage(IChatComponent component) {
            messages.add(component);
        }

        @Override
        public boolean canCommandSenderUseCommand(int level, String command) {
            return false;
        }

        @Override
        public ChunkCoordinates getPlayerCoordinates() {
            return new ChunkCoordinates();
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
        protected void fall(float distance) {}

        public TestPlayer hold(ItemStack stack) {
            inventory.mainInventory[inventory.currentItem] = stack;
            return this;
        }
    }

    public static final class TestPlayerMP extends EntityPlayerMP {

        public String name;
        public UUID id;
        public boolean sneaking;
        public boolean alive = true;
        public int closeScreenCalls;
        public List<IChatComponent> messages;
        public List<PotionEffect> effects;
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
        @SuppressWarnings("rawtypes")
        public Collection getActivePotionEffects() {
            return new ArrayList<PotionEffect>(effects);
        }

        @Override
        public void removePotionEffect(int id) {
            for (int i = effects.size() - 1; i >= 0; i--) {
                if (effects.get(i)
                    .getPotionID() == id) {
                    effects.remove(i);
                }
            }
        }

        @Override
        public IAttributeInstance getEntityAttribute(IAttribute attribute) {
            if (attributeMap == null) {
                return null;
            }
            return attributeMap.getAttributeInstance(attribute);
        }

        @Override
        public ItemStack getEquipmentInSlot(int slot) {
            return null;
        }

        @Override
        public void addChatMessage(IChatComponent component) {
            messages.add(component);
        }

        @Override
        public boolean canCommandSenderUseCommand(int level, String command) {
            return false;
        }

        @Override
        public ChunkCoordinates getPlayerCoordinates() {
            return new ChunkCoordinates();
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
            if (openContainer instanceof ContainerConstellationPedestal) {
                ContainerConstellationPedestal container = (ContainerConstellationPedestal) openContainer;
                openContainer = inventoryContainer;
                container.onContainerClosed(this);
            }
        }

        @Override
        protected void fall(float distance) {}

        public TestPlayerMP hold(ItemStack stack) {
            inventory.mainInventory[inventory.currentItem] = stack;
            return this;
        }
    }

    private Map<String, Block> blocks;
    private Map<String, Integer> metas;
    private Map<String, TileEntity> tiles;
    public Set<String> unloaded;
    public List<Entity> entities;
    public boolean refuseSpawn;
    public int blockLight;
    public long time = 1000L;
    public net.minecraft.util.MovingObjectPosition forcedBlockHit;

    private OrbitTestWorld() {
        super(null, "", (WorldSettings) null, (WorldProvider) null, null);
    }

    public static OrbitTestWorld create() {
        try {
            OrbitTestWorld world = (OrbitTestWorld) UNSAFE.allocateInstance(OrbitTestWorld.class);
            world.blocks = new HashMap<String, Block>();
            world.metas = new HashMap<String, Integer>();
            world.tiles = new HashMap<String, TileEntity>();
            world.entities = new ArrayList<Entity>();
            world.unloaded = new HashSet<String>();
            world.rand = new Random(7L);
            world.time = 1000L;
            world.difficultySetting = EnumDifficulty.NORMAL;
            put(World.class, "provider", world, new WorldProvider() {

                @Override
                public String getDimensionName() {
                    return "orbit_test";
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

    public TestPlayer player(String name, double x, double y, double z) {
        try {
            TestPlayer player = (TestPlayer) UNSAFE.allocateInstance(TestPlayer.class);
            player.worldObj = this;
            put(Entity.class, "boundingBox", player, AxisAlignedBB.getBoundingBox(0, 0, 0, 0, 0, 0));
            DataWatcher dataWatcher = new DataWatcher(player);
            dataWatcher.addObject(6, Float.valueOf(20.0F));
            put(Entity.class, "dataWatcher", player, dataWatcher);
            player.width = 0.6F;
            player.height = 1.8F;
            player.name = name;
            player.id = UUID.nameUUIDFromBytes(("orbit:" + name).getBytes());
            player.alive = true;
            player.effects = new ArrayList<PotionEffect>();
            player.messages = new ArrayList<IChatComponent>();
            player.attributeMap = new ServersideAttributeMap();
            player.attributeMap.registerAttribute(SharedMonsterAttributes.maxHealth)
                .setBaseValue(20.0D);
            player.stepHeight = 0.5F;
            player.capabilities = new PlayerCapabilities();
            player.inventory = new InventoryPlayer(player);
            player.inventoryContainer = new EmptyContainer();
            player.openContainer = player.inventoryContainer;
            player.setPosition(x, y, z);
            player.setEntityId(910000 + playerEntities.size());
            addPlayer(player);
            return player;
        } catch (InstantiationException e) {
            throw new IllegalStateException(e);
        }
    }

    @SuppressWarnings("unchecked")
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
            player.id = UUID.nameUUIDFromBytes(("orbitmp:" + name).getBytes());
            player.alive = true;
            player.effects = new ArrayList<PotionEffect>();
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
            player.setEntityId(950000 + playerEntities.size());
            playerEntities.add(player);
            entities.add(player);
            return player;
        } catch (InstantiationException e) {
            throw new IllegalStateException(e);
        }
    }

    @SuppressWarnings("unchecked")
    private void addPlayer(TestPlayer player) {
        playerEntities.add(player);
        entities.add(player);
    }

    public static ItemStack full(ItemStack formation) {
        StellarGear.setEnergy(formation, StellarGear.capacity(formation));
        return formation;
    }

    public static ItemStack formation(Object... roles) {
        ItemStack stack = new ItemStack(FORMATION);
        List<Integer> ring = new ArrayList<Integer>();
        for (Object role : roles) {
            if (role instanceof OrbitRole) {
                ring.add(Integer.valueOf(((OrbitRole) role).ordinal()));
            } else if (role instanceof Integer) {
                ring.add((Integer) role);
            } else {
                ring.add(Integer.valueOf(-1));
            }
        }
        OrbitFormationItem.setRing(stack, ring);
        return stack;
    }

    public void set(int x, int y, int z, Block block) {
        setBlock(x, y, z, block, 0, 3);
    }

    public void putTile(int x, int y, int z, Block block, TileEntity tile) {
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

    public void addItem(double x, double y, double z, ItemStack stack) {
        EntityItem item = new EntityItem(this, x, y, z, stack);
        item.setPosition(x, y, z);
        entities.add(item);
    }

    public void addOrb(double x, double y, double z, int value) {
        EntityXPOrb orb = new EntityXPOrb(this, x, y, z, value);
        orb.setPosition(x, y, z);
        entities.add(orb);
    }

    public TestZombie zombie(double x, double y, double z) {
        TestZombie zombie = new TestZombie(this);
        zombie.setPosition(x, y, z);
        zombie.setEntityId(960000 + entities.size());
        entities.add(zombie);
        return zombie;
    }

    public void stepTime() {
        time++;
    }

    public TileEntity tile(int x, int y, int z) {
        return tiles.get(key(x, y, z));
    }

    public <T extends Entity> List<T> all(Class<T> type) {
        List<T> found = new ArrayList<T>();
        for (Entity entity : entities) {
            if (type.isInstance(entity) && !entity.isDead) {
                found.add(type.cast(entity));
            }
        }
        return found;
    }

    public void removeTile(int x, int y, int z) {
        tiles.remove(key(x, y, z));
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
        return block != null ? block : AIR;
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
    public boolean setBlockMetadataWithNotify(int x, int y, int z, int meta, int flags) {
        if (y < 0 || y >= 256) {
            return false;
        }
        metas.put(key(x, y, z), Integer.valueOf(meta));
        return true;
    }

    @Override
    public boolean setBlockToAir(int x, int y, int z) {
        return setBlock(x, y, z, AIR, 0, 3);
    }

    @Override
    public void removeTileEntity(int x, int y, int z) {
        tiles.remove(key(x, y, z));
    }

    @Override
    public void scheduleBlockUpdate(int x, int y, int z, Block block, int delay) {}

    @Override
    public int getSavedLightValue(net.minecraft.world.EnumSkyBlock type, int x, int y, int z) {
        return type == net.minecraft.world.EnumSkyBlock.Block ? getBlockLightValue(x, y, z) : 15;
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
    public boolean spawnEntityInWorld(Entity entity) {
        if (refuseSpawn) {
            return false;
        }
        if (entity.worldObj == this && !entities.contains(entity)) {
            entities.add(entity);
        }
        return true;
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
            if (!entity.isDead && type.isInstance(entity) && entity.boundingBox.intersectsWith(box)) {
                found.add(entity);
            }
        }
        return found;
    }

    @Override
    public net.minecraft.util.MovingObjectPosition rayTraceBlocks(Vec3 from, Vec3 to, boolean stopOnLiquid) {
        return forcedBlockHit;
    }

    @Override
    public net.minecraft.util.MovingObjectPosition rayTraceBlocks(Vec3 from, Vec3 to) {
        return forcedBlockHit;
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

    @SuppressWarnings("unchecked")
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
