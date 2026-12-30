package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.block.BlockChest;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.inventory.InventoryLargeChest;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.chunk.IChunkProvider;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.BlockCableCovered;
import io.github.miguelsilvaporto.sccport.block.BlockStorageConnector;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageConnector;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport;
import sun.misc.Unsafe;

/** The network hears of chest changes at once and reads just what changed. */
class NoticeNetworkTest {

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

    static final class AirBlock extends Block {

        AirBlock() {
            super(Material.air);
        }
    }

    static final class TestChestBlock extends BlockChest {

        TestChestBlock() {
            super(0);
        }
    }

    /** A chest that throws when its slots are read. */
    static final class ThrowingChest extends TileEntityChest {

        @Override
        public ItemStack getStackInSlot(int slot) {
            throw new IllegalStateException("broken chest");
        }
    }

    /** Ordinary chest that counts every slot read and write. */
    static final class CountingChest extends TileEntityChest {

        long reads;
        long writes;

        @Override
        public ItemStack getStackInSlot(int slot) {
            reads++;
            return super.getStackInSlot(slot);
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            writes++;
            super.setInventorySlotContents(slot, stack);
        }
    }

    /** Minimal World that runs Forge's real neighbour notification chain. */
    static final class NoticeWorld extends World {

        private Map<Long, Block> blocks;
        private Map<Long, Integer> metadata;
        private Map<Long, TileEntity> tiles;
        private Set<Long> loaded;
        private Block air;
        long time;

        private NoticeWorld() {
            super(null, "", (WorldSettings) null, (WorldProvider) null, null);
        }

        static NoticeWorld create() {
            try {
                NoticeWorld world = (NoticeWorld) UNSAFE.allocateInstance(NoticeWorld.class);
                world.blocks = new HashMap<Long, Block>();
                world.metadata = new HashMap<Long, Integer>();
                world.tiles = new HashMap<Long, TileEntity>();
                world.loaded = new HashSet<Long>();
                world.air = new AirBlock();
                world.isRemote = false;
                return world;
            } catch (InstantiationException e) {
                throw new IllegalStateException(e);
            }
        }

        private static long key(int x, int y, int z) {
            return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | ((long) y & 0xFFFL);
        }

        void put(int x, int y, int z, Block block, int meta, TileEntity tile) {
            long key = key(x, y, z);
            blocks.put(Long.valueOf(key), block);
            metadata.put(Long.valueOf(key), Integer.valueOf(meta));
            loaded.add(Long.valueOf(key));
            if (tile != null) {
                tile.xCoord = x;
                tile.yCoord = y;
                tile.zCoord = z;
                tile.blockType = block;
                tile.setWorldObj(this);
                tiles.put(Long.valueOf(key), tile);
            }
        }

        void unload(int x, int y, int z) {
            loaded.remove(Long.valueOf(key(x, y, z)));
        }

        void remove(int x, int y, int z) {
            long key = key(x, y, z);
            blocks.remove(Long.valueOf(key));
            metadata.remove(Long.valueOf(key));
            tiles.remove(Long.valueOf(key));
            loaded.remove(Long.valueOf(key));
        }

        @Override
        public boolean blockExists(int x, int y, int z) {
            return loaded.contains(Long.valueOf(key(x, y, z)));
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
        public long getTotalWorldTime() {
            return time;
        }

        @Override
        public void markTileEntityChunkModified(int x, int y, int z, TileEntity tile) {}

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

    private final Item item = new Item().setMaxStackSize(64);

    @BeforeEach
    void setUp() {
        NetworkCache.clear();
    }

    @AfterEach
    void tearDown() {
        NetworkCache.clear();
    }

    private NoticeWorld worldWithTwoChests(CountingChest first, CountingChest second) {
        NoticeWorld world = NoticeWorld.create();
        TileEntityCable cable = new TileEntityCable(true);
        cable.addPart(5, new ConnectorState()); // east, targets (2, 0, 0)
        cable.addPart(3, new ConnectorState()); // south, targets (1, 0, 1)
        world.put(1, 0, 0, new BlockCable(), BlockCable.META_CABLE, cable);
        world.put(2, 0, 0, new TestChestBlock(), 0, first);
        world.put(1, 0, 1, new TestChestBlock(), 0, second);
        return world;
    }

    @Test
    void noticeReadsOnlyTheChangedChestOnTheNextTick() {
        CountingChest first = new CountingChest();
        first.setInventorySlotContents(0, new ItemStack(item, 5));
        CountingChest other = new CountingChest();
        other.setInventorySlotContents(0, new ItemStack(item, 7));
        NoticeWorld world = worldWithTwoChests(first, other);
        NetworkView view = NetworkCache.view(world, 1, 0, 0);
        assertNotNull(view);
        assertEquals(
            2,
            view.storages()
                .size());
        ItemKey key = ItemKey.of(new ItemStack(item, 1));
        assertEquals(
            Long.valueOf(12L),
            view.list()
                .get(key));
        first.reads = 0L;
        other.reads = 0L;

        first.setInventorySlotContents(0, new ItemStack(item, 4));
        assertEquals(0L, first.reads, "the notice itself reads no slot");

        view.advanceRefresh(1L);

        long totalReads = first.reads + other.reads;
        assertEquals(0L, other.reads, "an unrelated chest was read");
        assertTrue(first.reads > 0L, "the changed chest was read");
        assertTrue(totalReads <= 2L * 27L, "only the changed chest: " + totalReads);
        assertEquals(
            Long.valueOf(11L),
            view.list()
                .get(key));
    }

    @Test
    void aChestThroughAFacadeCoveredCableStillNotifiesTheNetwork() {
        CountingChest chest = new CountingChest();
        chest.setInventorySlotContents(0, new ItemStack(item, 5));
        NoticeWorld world = NoticeWorld.create();
        TileEntityCable cable = new TileEntityCable(true);
        cable.addPart(5, new ConnectorState()); // east, targets (2, 0, 0)
        Block facade = new Block(Material.rock) {};
        SecurityTestSupport.registerBlock(facade, "scc_notice_test:facade_block", 39471);
        assertTrue(cable.setFacade(facade, 2));
        world.put(1, 0, 0, new BlockCableCovered(), BlockCable.META_CABLE, cable);
        world.put(2, 0, 0, new TestChestBlock(), 0, chest);
        NetworkView view = NetworkCache.view(world, 1, 0, 0);
        assertNotNull(view);
        ItemKey key = ItemKey.of(new ItemStack(item, 1));
        assertEquals(
            Long.valueOf(5L),
            view.list()
                .get(key));
        chest.reads = 0L;
        chest.setInventorySlotContents(0, new ItemStack(item, 2));
        view.advanceRefresh(1L);
        assertTrue(chest.reads > 0L, "the covered cable did not pass the chest notice");
        assertEquals(
            Long.valueOf(2L),
            view.list()
                .get(key));
    }

    @Test
    void standaloneConnectorHearsNoticeToo() {
        CountingChest chest = new CountingChest();
        chest.setInventorySlotContents(0, new ItemStack(item, 5));
        NoticeWorld world = NoticeWorld.create();
        world.put(1, 0, 0, new BlockStorageConnector(), 5, new TileEntityStorageConnector(5));
        world.put(2, 0, 0, new TestChestBlock(), 0, chest);
        NetworkView view = NetworkCache.view(world, 1, 0, 0);
        assertNotNull(view);
        ItemKey key = ItemKey.of(new ItemStack(item, 1));
        assertEquals(
            Long.valueOf(5L),
            view.list()
                .get(key));
        chest.reads = 0L;
        chest.setInventorySlotContents(0, new ItemStack(item, 3));
        view.advanceRefresh(1L);
        assertTrue(chest.reads > 0L);
        assertEquals(
            Long.valueOf(3L),
            view.list()
                .get(key));
    }

    @Test
    void doubleChestNoticesBothHalves() {
        CountingChest first = new CountingChest();
        first.setInventorySlotContents(0, new ItemStack(item, 5));
        CountingChest second = new CountingChest();
        second.setInventorySlotContents(0, new ItemStack(item, 7));
        NoticeWorld world = NoticeWorld.create();
        TileEntityCable cable = new TileEntityCable(true);
        cable.addPart(5, new ConnectorState()); // east, targets (2, 0, 0)
        world.put(1, 0, 0, new BlockCable(), BlockCable.META_CABLE, cable);
        world.put(2, 0, 0, new TestChestBlock(), 0, first);
        world.put(3, 0, 0, new TestChestBlock(), 0, second);
        NetworkView view = NetworkCache.view(world, 1, 0, 0);
        ItemKey key = ItemKey.of(new ItemStack(item, 1));
        assertEquals(
            Long.valueOf(12L),
            view.list()
                .get(key));
        InventoryLargeChest large = new InventoryLargeChest("container.chestDouble", first, second);
        first.reads = 0L;
        second.reads = 0L;

        large.setInventorySlotContents(27, new ItemStack(item, 4)); // a slot in the second half
        large.markDirty(); // what a player's slot change does in Slot.onSlotChanged

        view.advanceRefresh(1L);
        assertEquals(
            Long.valueOf(9L),
            view.list()
                .get(key));
        assertTrue(first.reads > 0L || second.reads > 0L, "the double chest was read");

        // A connector beside the other half hears that half directly too.
        NoticeWorld secondWorld = NoticeWorld.create();
        TileEntityCable otherCable = new TileEntityCable(true);
        otherCable.addPart(4, new ConnectorState()); // west, targets (3, 0, 0)
        secondWorld.put(4, 0, 0, new BlockCable(), BlockCable.META_CABLE, otherCable);
        CountingChest left = new CountingChest();
        CountingChest right = new CountingChest();
        left.setInventorySlotContents(0, new ItemStack(item, 2));
        right.setInventorySlotContents(0, new ItemStack(item, 3));
        secondWorld.put(2, 0, 0, new TestChestBlock(), 0, left);
        secondWorld.put(3, 0, 0, new TestChestBlock(), 0, right);
        NetworkView otherView = NetworkCache.view(secondWorld, 4, 0, 0);
        assertEquals(
            Long.valueOf(5L),
            otherView.list()
                .get(key));
        right.setInventorySlotContents(0, new ItemStack(item, 1));
        otherView.advanceRefresh(1L);
        assertEquals(
            Long.valueOf(3L),
            otherView.list()
                .get(key));
    }

    @Test
    void noticeForUnloadedOrRemovedChestDoesNotReadItAndClearsTheStock() {
        CountingChest chest = new CountingChest();
        chest.setInventorySlotContents(0, new ItemStack(item, 5));
        NoticeWorld single = NoticeWorld.create();
        TileEntityCable cable = new TileEntityCable(true);
        cable.addPart(5, new ConnectorState());
        single.put(1, 0, 0, new BlockCable(), BlockCable.META_CABLE, cable);
        CountingChest target = new CountingChest();
        target.setInventorySlotContents(0, new ItemStack(item, 5));
        single.put(2, 0, 0, new TestChestBlock(), 0, target);
        NetworkView view = NetworkCache.view(single, 1, 0, 0);
        ItemKey key = ItemKey.of(new ItemStack(item, 1));
        assertEquals(
            Long.valueOf(5L),
            view.list()
                .get(key));
        target.reads = 0L;

        single.unload(2, 0, 0);
        single.func_147453_f(2, 0, 0, new TestChestBlock());
        view.advanceRefresh(1L);
        assertEquals(0L, target.reads, "an unloaded chest is not read");
        assertTrue(
            view.list()
                .isEmpty(),
            "an unloaded chest leaves the stock");

        single.put(2, 0, 0, new TestChestBlock(), 0, target);
        target.setInventorySlotContents(0, new ItemStack(item, 6));
        single.remove(2, 0, 0);
        single.func_147453_f(2, 0, 0, new TestChestBlock());
        view.advanceRefresh(2L);
        assertTrue(
            view.list()
                .isEmpty(),
            "a removed chest leaves the stock");
        assertEquals(0L, target.reads, "a removed chest is not read");
    }

    @Test
    void aChestReplacedByAnotherInventoryIsReadAgain() {
        NoticeWorld single = NoticeWorld.create();
        TileEntityCable cable = new TileEntityCable(true);
        cable.addPart(5, new ConnectorState());
        single.put(1, 0, 0, new BlockCable(), BlockCable.META_CABLE, cable);
        CountingChest old = new CountingChest();
        old.setInventorySlotContents(0, new ItemStack(item, 5));
        single.put(2, 0, 0, new TestChestBlock(), 0, old);
        NetworkView view = NetworkCache.view(single, 1, 0, 0);
        ItemKey key = ItemKey.of(new ItemStack(item, 1));
        assertEquals(
            Long.valueOf(5L),
            view.list()
                .get(key));
        old.reads = 0L;

        CountingChest replacement = new CountingChest();
        replacement.setInventorySlotContents(0, new ItemStack(item, 9));
        single.put(2, 0, 0, new TestChestBlock(), 0, replacement);
        single.func_147453_f(2, 0, 0, new TestChestBlock());
        view.advanceRefresh(1L);
        assertEquals(
            Long.valueOf(9L),
            view.list()
                .get(key));
        assertEquals(0L, old.reads, "the replaced old chest is not read");
    }

    @Test
    void twoConnectorsOnOneChestChangeOnce() {
        CountingChest chest = new CountingChest();
        chest.setInventorySlotContents(0, new ItemStack(item, 5));
        NoticeWorld world = NoticeWorld.create();
        TileEntityCable first = new TileEntityCable(true);
        first.addPart(5, new ConnectorState()); // east from (1, 0, 0), targets (2, 0, 0)
        TileEntityCable middle = new TileEntityCable(true);
        TileEntityCable second = new TileEntityCable(true);
        second.addPart(2, new ConnectorState()); // north from (2, 0, 1), targets (2, 0, 0)
        world.put(1, 0, 0, new BlockCable(), BlockCable.META_CABLE, first);
        world.put(1, 0, 1, new BlockCable(), BlockCable.META_CABLE, middle);
        world.put(2, 0, 1, new BlockCable(), BlockCable.META_CABLE, second);
        world.put(2, 0, 0, new TestChestBlock(), 0, chest);
        NetworkView view = NetworkCache.view(world, 1, 0, 0);
        assertEquals(
            2,
            view.storages()
                .size());
        ItemKey key = ItemKey.of(new ItemStack(item, 1));
        assertEquals(
            Long.valueOf(5L),
            view.list()
                .get(key));

        chest.setInventorySlotContents(0, new ItemStack(item, 4));
        view.advanceRefresh(1L);
        assertEquals(
            Long.valueOf(4L),
            view.list()
                .get(key),
            "the chest is counted once");
    }

    @Test
    void aNoticeDuringOurOwnMutationIsHandledOnceAndStops() {
        CountingChest chest = new CountingChest();
        chest.setInventorySlotContents(0, new ItemStack(item, 5));
        NoticeWorld world = NoticeWorld.create();
        TileEntityCable cable = new TileEntityCable(true);
        cable.addPart(5, new ConnectorState());
        world.put(1, 0, 0, new BlockCable(), BlockCable.META_CABLE, cable);
        world.put(2, 0, 0, new TestChestBlock(), 0, chest);
        NetworkView view = NetworkCache.view(world, 1, 0, 0);
        ItemKey key = ItemKey.of(new ItemStack(item, 1));
        assertEquals(
            Long.valueOf(5L),
            view.list()
                .get(key));

        ItemStack remainder = view.insert(new ItemStack(item, 3), false);
        assertEquals(null, remainder);
        assertTrue(view.isRefreshing(), "our own mutation raised a notice");
        assertEquals(Long.valueOf(8L), view.count(key));
        assertTrue(!view.isRefreshing(), "the own notice is handled once");
        chest.reads = 0L;
        view.advanceRefresh(1L);
        long oneRound = chest.reads;
        assertTrue(oneRound > 0L && oneRound <= 27L, "the idle round reads the chest once: " + oneRound);
        chest.reads = 0L;
        view.advanceRefresh(2L);
        assertEquals(0L, chest.reads, "the idle round does not read every tick");
        assertEquals(
            Long.valueOf(8L),
            view.list()
                .get(key));
    }

    @Test
    void aThrowingForeignChestDoesNotBreakTheNoticeOrTheTick() {
        ThrowingChest chest = new ThrowingChest();
        NoticeWorld world = NoticeWorld.create();
        TileEntityCable cable = new TileEntityCable(true);
        cable.addPart(5, new ConnectorState());
        world.put(1, 0, 0, new BlockCable(), BlockCable.META_CABLE, cable);
        world.put(2, 0, 0, new TestChestBlock(), 0, chest);
        NetworkView view = NetworkCache.view(world, 1, 0, 0);
        assertTrue(
            view.list()
                .isEmpty());
        chest.setInventorySlotContents(0, new ItemStack(item, 5));
        view.advanceRefresh(1L);
        assertTrue(
            view.list()
                .isEmpty());
        view.advanceRefresh(2L);
        assertTrue(
            view.list()
                .isEmpty());
    }

    @Test
    void oneNetworkSeenByTwoPositionsSharesTheSameReading() {
        CountingChest chest = new CountingChest();
        chest.setInventorySlotContents(0, new ItemStack(item, 5));
        NoticeWorld world = NoticeWorld.create();
        TileEntityCable cable = new TileEntityCable(true);
        cable.addPart(5, new ConnectorState());
        world.put(1, 0, 0, new BlockCable(), BlockCable.META_CABLE, cable);
        world.put(1, 0, 1, new BlockCable(), BlockCable.META_CABLE, new TileEntityCable(true));
        world.put(2, 0, 0, new TestChestBlock(), 0, chest);
        NetworkView first = NetworkCache.view(world, 1, 0, 0);
        NetworkView second = NetworkCache.view(world, 1, 0, 1);
        assertTrue(first == second, "one network has one view for both positions");
        ItemKey key = ItemKey.of(new ItemStack(item, 1));
        assertEquals(
            Long.valueOf(5L),
            first.list()
                .get(key));
        chest.setInventorySlotContents(0, new ItemStack(item, 8));
        first.advanceRefresh(1L);
        assertEquals(
            Long.valueOf(8L),
            second.list()
                .get(key));
    }
}
