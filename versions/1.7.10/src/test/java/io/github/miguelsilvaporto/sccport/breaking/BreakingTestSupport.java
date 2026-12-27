package io.github.miguelsilvaporto.sccport.breaking;

import java.lang.reflect.Field;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.block.Block;
import net.minecraft.block.BlockChest;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.BlockCrops;
import net.minecraft.block.BlockGlass;
import net.minecraft.block.BlockOre;
import net.minecraft.block.material.Material;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemPickaxe;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.RegistrySimple;
import net.minecraft.world.World;

import cpw.mods.fml.common.registry.RegistryDelegate;

/**
 * Self-contained blocks/items for Breaking Calculator tests without Minecraft Bootstrap.
 * Numeric ids stay below 4096 because vanilla Block.harvestBlock indexes StatList.mineBlockStatArray
 * by the block id even though our placeholder player ignores the stat.
 */
final class BreakingTestSupport {

    private static final AtomicInteger NEXT_ID = new AtomicInteger(3600);
    private static final Map<Item, String> REGISTERED_ITEMS = new IdentityHashMap<Item, String>();
    private static final Map<Block, String> REGISTERED_BLOCKS = new IdentityHashMap<Block, String>();

    static final TestBlock AIR = new TestBlock(Material.air, "air", 0.0F, null, 0, null);

    static final Item COBBLE = register(new Item().setMaxStackSize(64), "breaking_test:cobble");
    static final Item GEM = register(new Item().setMaxStackSize(64), "breaking_test:gem");
    static final Item SEED = register(new Item().setMaxStackSize(64), "breaking_test:seed");
    static final Item WHEAT = register(new Item().setMaxStackSize(64), "breaking_test:wheat");
    static final Item RANDOM_DROP = register(new Item().setMaxStackSize(64), "breaking_test:random_drop");
    static final Item PICKAXE = register(new TestPickaxe(Item.ToolMaterial.IRON), "breaking_test:pickaxe");
    static final Block TEST_CHEST = new TestChest();

    static final TestBlock STONE;
    static final ItemBlock STONE_ITEM;
    static final TestOre ORE;
    static final ItemBlock ORE_ITEM;
    static final TestGlass GLASS;
    static final ItemBlock GLASS_ITEM;
    static final TestCrop CROP;
    static final ItemBlock CROP_ITEM;
    static final TestBlock DIRT;
    static final ItemBlock DIRT_ITEM;
    static final TestRandomBlock RANDOM_BLOCK;
    static final ItemBlock RANDOM_BLOCK_ITEM;
    static final TestDoubleDropBlock DOUBLE_DROP_BLOCK;
    static final ItemBlock DOUBLE_DROP_BLOCK_ITEM;
    static final TestTileBlock TILE_BLOCK = new TestTileBlock();
    static final ItemBlock TILE_ITEM = new ItemBlock(TILE_BLOCK);
    static final TestNeighborBlock NEIGHBOR_BLOCK = new TestNeighborBlock();
    static final TestThrowingBlock THROWING_BLOCK = new TestThrowingBlock();
    static final TestBlock UNBREAKABLE = new TestBlock(Material.rock, "unbreakable", -1.0F, null, 0, null);

    static {
        STONE = new TestBlock(Material.rock, "stone", 1.5F, "pickaxe", 0, COBBLE);
        STONE_ITEM = new ItemBlock(STONE);
        registerBlockItem(STONE, STONE_ITEM, "breaking_test:stone");

        ORE = new TestOre();
        ORE_ITEM = new ItemBlock(ORE);
        registerBlockItem(ORE, ORE_ITEM, "breaking_test:ore");

        GLASS = new TestGlass();
        GLASS_ITEM = new ItemBlock(GLASS);
        registerBlockItem(GLASS, GLASS_ITEM, "breaking_test:glass");

        CROP = new TestCrop();
        CROP_ITEM = new ItemBlock(CROP);
        registerBlockItem(CROP, CROP_ITEM, "breaking_test:crop");

        DIRT = new TestBlock(Material.ground, "dirt", 0.5F, "shovel", 0, DIRT_ITEM0());
        DIRT_ITEM = new ItemBlock(DIRT);
        registerBlockItem(DIRT, DIRT_ITEM, "breaking_test:dirt");

        RANDOM_BLOCK = new TestRandomBlock();
        RANDOM_BLOCK_ITEM = new ItemBlock(RANDOM_BLOCK);
        registerBlockItem(RANDOM_BLOCK, RANDOM_BLOCK_ITEM, "breaking_test:random");
        DOUBLE_DROP_BLOCK = new TestDoubleDropBlock();
        DOUBLE_DROP_BLOCK_ITEM = new ItemBlock(DOUBLE_DROP_BLOCK);
        registerBlockItem(DOUBLE_DROP_BLOCK, DOUBLE_DROP_BLOCK_ITEM, "breaking_test:double");
        registerBlockItem(TILE_BLOCK, TILE_ITEM, "breaking_test:tile");
        registerBlock(TEST_CHEST, "breaking_test:chest", NEXT_ID.getAndIncrement());
        registerBlock(NEIGHBOR_BLOCK, "breaking_test:neighbor", NEXT_ID.getAndIncrement());
        registerBlock(THROWING_BLOCK, "breaking_test:throwing", NEXT_ID.getAndIncrement());
        registerBlock(UNBREAKABLE, "breaking_test:unbreakable", NEXT_ID.getAndIncrement());

        for (io.github.miguelsilvaporto.sccport.tier.SccTier tier : io.github.miguelsilvaporto.sccport.tier.SccTier
            .values()) {
            BlockBreakingCalculator calculator = BreakingBlocks.block(tier);
            Item calculatorItem = BreakingBlocks.item(tier);
            registerBlockItem(calculator, calculatorItem, "scc_breaking:" + BlockBreakingCalculator.blockName(tier));
        }
        try {
            TileEntity.addMapping(TileEntityBreakingCalculator.class, "scc_breaking:breaking_calculator");
        } catch (IllegalArgumentException alreadyMapped) {
            // Another fixture registered the production mapping first.
        }
    }

    private BreakingTestSupport() {}

    private static Item DIRT_ITEM0() {
        return COBBLE;
    }

    static void init() {
        // Loads all fixture fields.
    }

    static synchronized Item register(Item item, String name) {
        return register(item, name, NEXT_ID.getAndIncrement());
    }

    static synchronized Item register(Item item, String name, int id) {
        if (item == null) {
            throw new IllegalArgumentException("item");
        }
        if (REGISTERED_ITEMS.containsKey(item)) {
            return item;
        }
        try {
            putIntoRegistry(Item.itemRegistry, name, id, item);
            setDelegateName(Item.class.getField("delegate"), item, name);
            REGISTERED_ITEMS.put(item, name);
            return item;
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Could not register test item " + name, e);
        }
    }

    static synchronized Block registerBlock(Block block, String name, int id) {
        if (block == null) {
            throw new IllegalArgumentException("block");
        }
        if (REGISTERED_BLOCKS.containsKey(block)) {
            return block;
        }
        try {
            putIntoRegistry(Block.blockRegistry, name, id, block);
            setDelegateName(Block.class.getField("delegate"), block, name);
            REGISTERED_BLOCKS.put(block, name);
            return block;
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Could not register test block " + name, e);
        }
    }

    static synchronized void registerBlockItem(Block block, Item item, String name) {
        int id = NEXT_ID.getAndIncrement();
        registerBlock(block, name, id);
        register(item, name, id);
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
            // Older mappings only need the integer map for name lookup.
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

    static ItemStack pickaxe() {
        return new ItemStack(PICKAXE, 1, 0);
    }

    static final class TestPickaxe extends ItemPickaxe {

        TestPickaxe(Item.ToolMaterial material) {
            super(material);
        }
    }

    static final class TestChest extends BlockChest {

        TestChest() {
            super(0);
        }
    }

    static ItemStack tool(Item item) {
        return new ItemStack(item, 1, 0);
    }

    static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count, 0);
    }

    static ItemStack stack(Item item, int count, int damage) {
        return new ItemStack(item, count, damage);
    }

    static ItemStack enchanted(ItemStack stack, int enchantId, int level) {
        NBTTagCompound root = stack.getTagCompound();
        if (root == null) {
            root = new NBTTagCompound();
            stack.stackTagCompound = root;
        }
        NBTTagList ench = root.getTagList("ench", 10);
        for (int i = 0; i < ench.tagCount(); i++) {
            NBTTagCompound entry = ench.getCompoundTagAt(i);
            if ((entry.getShort("id") & 0xFFFF) == enchantId) {
                entry.setShort("lvl", (short) level);
                return stack;
            }
        }
        NBTTagCompound entry = new NBTTagCompound();
        entry.setShort("id", (short) enchantId);
        entry.setShort("lvl", (short) level);
        ench.appendTag(entry);
        root.setTag("ench", ench);
        return stack;
    }

    static ItemStack fortunePickaxe(int level) {
        return enchanted(pickaxe(), 35, level);
    }

    static ItemStack silkPickaxe() {
        return enchanted(pickaxe(), 33, 1);
    }

    static ItemStack unbreakingPickaxe(int level) {
        return enchanted(pickaxe(), 34, level);
    }

    static final class TestBlock extends Block {

        private final String harvestTool;
        private final int harvestLevel;
        private final Item drop;

        TestBlock(Material material, String name, float hardness, String harvestTool, int harvestLevel, Item drop) {
            super(material);
            setBlockName(name);
            if (hardness < 0.0F) {
                setBlockUnbreakable();
            } else {
                setHardness(hardness);
            }
            this.harvestTool = harvestTool;
            this.harvestLevel = harvestLevel;
            this.drop = drop;
        }

        @Override
        public Item getItemDropped(int meta, Random random, int fortune) {
            return drop;
        }

        @Override
        public int quantityDropped(Random random) {
            return drop == null ? 0 : 1;
        }

        @Override
        public int quantityDroppedWithBonus(int fortune, Random random) {
            return drop == null ? 0 : 1;
        }

        @Override
        public int damageDropped(int meta) {
            return 0;
        }

        @Override
        public String getHarvestTool(int meta) {
            return harvestTool;
        }

        @Override
        public int getHarvestLevel(int meta) {
            return harvestLevel;
        }
    }

    static final class TestOre extends BlockOre {

        TestOre() {
            setBlockName("breaking_test_ore");
            setHardness(3.0F);
            setHarvestLevel("pickaxe", 1);
        }

        @Override
        public Item getItemDropped(int meta, Random random, int fortune) {
            return GEM;
        }

        @Override
        public int quantityDropped(Random random) {
            return 1;
        }

        @Override
        public int quantityDroppedWithBonus(int maxBonus, Random random) {
            return 1 + Math.max(0, maxBonus);
        }

        @Override
        public int damageDropped(int meta) {
            return 0;
        }
    }

    static final class TestGlass extends BlockGlass {

        TestGlass() {
            super(Material.glass, true);
            setBlockName("breaking_test_glass");
            setHardness(0.3F);
        }
    }

    static final class TestCrop extends BlockCrops {

        TestCrop() {
            setBlockName("breaking_test_crop");
        }

        @Override
        protected Item func_149866_i() {
            return SEED;
        }

        @Override
        protected Item func_149865_P() {
            return WHEAT;
        }
    }

    static final class TestRandomBlock extends Block {

        TestRandomBlock() {
            super(Material.rock);
            setBlockName("breaking_test_random");
            setHardness(2.0F);
            setHarvestLevel("pickaxe", 0);
        }

        @Override
        public int quantityDropped(Random random) {
            return 1 + random.nextInt(3);
        }

        @Override
        public Item getItemDropped(int meta, Random random, int fortune) {
            return RANDOM_DROP;
        }
    }

    static final class TestDoubleDropBlock extends Block {

        TestDoubleDropBlock() {
            super(Material.rock);
            setBlockName("breaking_test_double");
            setHardness(2.0F);
            setHarvestLevel("pickaxe", 0);
        }

        @Override
        public java.util.ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
            java.util.ArrayList<ItemStack> drops = new java.util.ArrayList<ItemStack>();
            drops.add(stack(COBBLE, 1));
            drops.add(stack(COBBLE, 1));
            return drops;
        }
    }

    static final class TestTileBlock extends BlockContainer {

        TestTileBlock() {
            super(Material.iron);
            setBlockName("breaking_test_tile");
        }

        @Override
        public TileEntity createNewTileEntity(World world, int metadata) {
            return null;
        }
    }

    static final class TestNeighborBlock extends Block {

        TestNeighborBlock() {
            super(Material.rock);
            setBlockName("breaking_test_neighbor");
            setHardness(1.0F);
        }

        @Override
        public java.util.ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
            world.getBlock(x + 1, y, z);
            java.util.ArrayList<ItemStack> drops = new java.util.ArrayList<ItemStack>();
            drops.add(stack(COBBLE, 1));
            return drops;
        }
    }

    static final class TestThrowingBlock extends Block {

        TestThrowingBlock() {
            super(Material.rock);
            setBlockName("breaking_test_throwing");
            setHardness(1.0F);
        }

        @Override
        public java.util.ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
            throw new IllegalStateException("broken drop code");
        }
    }
}
