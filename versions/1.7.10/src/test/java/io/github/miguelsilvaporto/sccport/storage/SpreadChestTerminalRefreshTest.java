package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.chunk.IChunkProvider;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.order.AvailableServer;
import io.github.miguelsilvaporto.sccport.terminal.ContainerTerminal;
import io.github.miguelsilvaporto.sccport.terminal.StockLog;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalListMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.TerminalReadingMessage;
import sun.misc.Unsafe;

/** A change made outside reaches an open terminal inside a second with 128 spread chests. */
class SpreadChestTerminalRefreshTest {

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

    private static final class QuietNetwork extends SimpleNetworkWrapper {

        static final List<IMessage> SENT = new ArrayList<IMessage>();

        QuietNetwork() {
            super("scc_spread_terminal_refresh_test");
        }

        @Override
        public void sendTo(IMessage message, EntityPlayerMP player) {
            SENT.add(message);
        }

        @Override
        public void sendToAll(IMessage message) {}
    }

    private static final class FakeWorld extends World {

        private Map<Long, Block> blocks;
        private Map<Long, Integer> metadata;
        private Map<Long, TileEntity> tiles;
        long time;

        private FakeWorld() {
            super(null, "", (WorldSettings) null, (WorldProvider) null, null);
        }

        static FakeWorld create() {
            try {
                FakeWorld world = (FakeWorld) UNSAFE.allocateInstance(FakeWorld.class);
                world.blocks = new HashMap<Long, Block>();
                world.metadata = new HashMap<Long, Integer>();
                world.tiles = new HashMap<Long, TileEntity>();
                world.isRemote = false;
                return world;
            } catch (InstantiationException e) {
                throw new IllegalStateException(e);
            }
        }

        private static long key(int x, int y, int z) {
            return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | ((long) y & 0xFFFL);
        }

        @Override
        public boolean blockExists(int x, int y, int z) {
            return blocks.containsKey(Long.valueOf(key(x, y, z)));
        }

        @Override
        public Block getBlock(int x, int y, int z) {
            return blocks.get(Long.valueOf(key(x, y, z)));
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

    private SimpleNetworkWrapper previousNetwork;
    private Object previousTerminals;

    /** The terminals speak over a channel of their own, which a test cannot open for real. */
    private static java.lang.reflect.Field terminals() throws Exception {
        java.lang.reflect.Field channel = io.github.miguelsilvaporto.sccport.terminal.network.CraftingTerminalNetwork.class
            .getDeclaredField("channel");
        channel.setAccessible(true);
        return channel;
    }

    @BeforeEach
    void setUp() throws Exception {
        QuietNetwork.SENT.clear();
        NetworkCache.clear();
        StockLog.clear();
        AvailableServer.reset();
        previousNetwork = SccPort.network;
        SccPort.network = (SimpleNetworkWrapper) UNSAFE.allocateInstance(QuietNetwork.class);
        previousTerminals = terminals().get(null);
        terminals().set(null, SccPort.network);
    }

    @AfterEach
    void tearDown() throws Exception {
        SccPort.network = previousNetwork;
        terminals().set(null, previousTerminals);
        AvailableServer.reset();
        NetworkCache.clear();
        StockLog.clear();
    }

    @Test
    @SuppressWarnings("unchecked")
    void outsideChangeReachesTheOpenTerminalWithinTwentyTicks() throws Exception {
        SpreadChestFixture fixture = SpreadChestFixture.logsToPlanks(128);
        ItemKey logKey = ItemKey.of(new ItemStack(fixture.log, 1));
        FakeWorld world = FakeWorld.create();
        EntityPlayerMP player = (EntityPlayerMP) UNSAFE.allocateInstance(EntityPlayerMP.class);
        player.worldObj = world;
        player.inventory = new InventoryPlayer(null);
        ContainerTerminal container = new ContainerTerminal(player, world, 0, 64, 0, false);
        Field serverSide = ContainerTerminal.class.getDeclaredField("serverSide");
        serverSide.setAccessible(true);
        UNSAFE.putBoolean(container, UNSAFE.objectFieldOffset(serverSide), true);
        Field views = NetworkCache.class.getDeclaredField("VIEWS");
        views.setAccessible(true);
        ((Map<Object, Object>) views.get(null)).put(new NetworkView.Site(world, 0, 64, 0), fixture.view);
        Method of = StockLog.class.getDeclaredMethod("of", NetworkView.class);
        of.setAccessible(true);
        StockLog log = (StockLog) of.invoke(null, fixture.view);
        Method logVersion = StockLog.class.getDeclaredMethod("version");
        logVersion.setAccessible(true);

        world.time = 0L;
        container.detectAndSendChanges();
        world.time = 1L;
        container.detectAndSendChanges();
        long before = fixture.view.version();
        SpreadChestFixture.ExternalChest last = fixture.spots.get(fixture.spots.size() - 1);
        last.chest.setInventorySlotContents(20, new ItemStack(fixture.log, 5));
        fixture.view.noticeAt(last.x, 0, last.z);
        int ticks = 0;
        boolean seen = false;
        while (ticks < 20) {
            ticks++;
            world.time++;
            container.detectAndSendChanges();
            long seenVersion = ((Long) logVersion.invoke(log)).longValue();
            if (fixture.view.version() != before && seenVersion == fixture.view.version()) {
                seen = true;
                break;
            }
        }
        Method stock = StockLog.class.getDeclaredMethod("stock");
        stock.setAccessible(true);
        Map<ItemKey, Long> known = (Map<ItemKey, Long>) stock.invoke(log);
        Long count = known.get(logKey);
        System.out.println("TERMINAL REFRESH 128 chests: ticks=" + ticks + " seen=" + seen + " count=" + count);
        assertTrue(seen, "the open terminal did not notice within a second: " + ticks + " ticks");
        assertTrue(ticks <= 2, "the announced change reaches the open terminal in at most two ticks: " + ticks);
        assertEquals(Long.valueOf(1275L), count, "the terminal knows the changed count");
    }

    @Test
    @SuppressWarnings("unchecked")
    void firstDiscoverySendsReadingProgressInsteadOfAWrongList() throws Exception {
        SpreadChestFixture fixture = SpreadChestFixture.closedLogsToPlanks(128);
        FakeWorld world = FakeWorld.create();
        EntityPlayerMP player = (EntityPlayerMP) UNSAFE.allocateInstance(EntityPlayerMP.class);
        player.worldObj = world;
        player.inventory = new InventoryPlayer(null);
        ContainerTerminal container = new ContainerTerminal(player, world, 0, 64, 0, false);
        Field serverSide = ContainerTerminal.class.getDeclaredField("serverSide");
        serverSide.setAccessible(true);
        UNSAFE.putBoolean(container, UNSAFE.objectFieldOffset(serverSide), true);
        Field views = NetworkCache.class.getDeclaredField("VIEWS");
        views.setAccessible(true);
        ((Map<Object, Object>) views.get(null)).put(new NetworkView.Site(world, 0, 64, 0), fixture.view);
        QuietNetwork.SENT.clear();
        world.time = 0L;
        container.detectAndSendChanges();
        assertTrue(fixture.view.isDiscovering(), "the first tick only reads a share");
        int readingMessages = 0;
        for (IMessage message : QuietNetwork.SENT) {
            assertTrue(!(message instanceof TerminalListMessage), "no list while the stock is still partial");
            if (message instanceof TerminalReadingMessage) {
                readingMessages++;
                TerminalReadingMessage reading = (TerminalReadingMessage) message;
                assertTrue(reading.isReading());
                assertTrue(reading.getPercent() >= 0 && reading.getPercent() < 100);
            }
        }
        assertTrue(readingMessages > 0, "the terminal was told that it is still reading");
        int ticks = 0;
        while (fixture.view.isDiscovering() && ticks < 100) {
            ticks++;
            world.time++;
            container.detectAndSendChanges();
        }
        assertTrue(!fixture.view.isDiscovering(), "the reading finished");
        world.time++;
        container.detectAndSendChanges();
        boolean sentList = false;
        boolean sentDone = false;
        int lastReading = -1;
        for (IMessage message : QuietNetwork.SENT) {
            if (message instanceof TerminalReadingMessage) {
                lastReading = ((TerminalReadingMessage) message).getPercent();
                if (!((TerminalReadingMessage) message).isReading()) {
                    sentDone = true;
                }
            }
            if (message instanceof TerminalListMessage) {
                sentList = true;
            }
        }
        assertTrue(sentList, "the final list was sent after the reading finished");
        assertTrue(sentDone, "the reading state was explicitly ended");
        assertTrue(lastReading >= 0, "progress was shown");
    }

    @Test
    @SuppressWarnings("unchecked")
    void closingWhileReadingEndsTheReadingState() throws Exception {
        SpreadChestFixture fixture = SpreadChestFixture.closedLogsToPlanks(128);
        FakeWorld world = FakeWorld.create();
        EntityPlayerMP player = (EntityPlayerMP) UNSAFE.allocateInstance(EntityPlayerMP.class);
        player.worldObj = world;
        player.inventory = new InventoryPlayer(null);
        ContainerTerminal container = new ContainerTerminal(player, world, 0, 64, 0, false);
        Field serverSide = ContainerTerminal.class.getDeclaredField("serverSide");
        serverSide.setAccessible(true);
        UNSAFE.putBoolean(container, UNSAFE.objectFieldOffset(serverSide), true);
        Field views = NetworkCache.class.getDeclaredField("VIEWS");
        views.setAccessible(true);
        ((Map<Object, Object>) views.get(null)).put(new NetworkView.Site(world, 0, 64, 0), fixture.view);
        world.time = 0L;
        container.detectAndSendChanges();
        assertTrue(fixture.view.isDiscovering());
        QuietNetwork.SENT.clear();
        container.onContainerClosed(player);
        boolean sentDone = false;
        for (IMessage message : QuietNetwork.SENT) {
            if (message instanceof TerminalReadingMessage && !((TerminalReadingMessage) message).isReading()) {
                sentDone = true;
            }
        }
        assertTrue(sentDone, "closing the terminal ends the reading state");
    }

    @Test
    @SuppressWarnings("unchecked")
    void aTerminalWithoutStoragesShowsNoReadingLine() throws Exception {
        FakeWorld world = FakeWorld.create();
        EntityPlayerMP player = (EntityPlayerMP) UNSAFE.allocateInstance(EntityPlayerMP.class);
        player.worldObj = world;
        player.inventory = new InventoryPlayer(null);
        ContainerTerminal container = new ContainerTerminal(player, world, 0, 64, 0, false);
        Field serverSide = ContainerTerminal.class.getDeclaredField("serverSide");
        serverSide.setAccessible(true);
        UNSAFE.putBoolean(container, UNSAFE.objectFieldOffset(serverSide), true);
        world.time = 0L;
        container.detectAndSendChanges();
        boolean sentList = false;
        for (IMessage message : QuietNetwork.SENT) {
            if (message instanceof TerminalReadingMessage) {
                assertTrue(!((TerminalReadingMessage) message).isReading(), "an empty world never starts reading");
            }
            if (message instanceof TerminalListMessage) {
                sentList = true;
                assertTrue(!((TerminalListMessage) message).hasNetwork(), "there is no network to show");
            }
        }
        assertTrue(sentList, "the terminal still receives an empty list");
    }

    @Test
    @SuppressWarnings("unchecked")
    void anEmptyNetworkFinishesReadingAndShowsAnEmptyList() throws Exception {
        FakeStorageWorld storage = emptyStorage(40);
        NetworkView view = storage.connected();
        FakeWorld world = FakeWorld.create();
        EntityPlayerMP player = (EntityPlayerMP) UNSAFE.allocateInstance(EntityPlayerMP.class);
        player.worldObj = world;
        player.inventory = new InventoryPlayer(null);
        ContainerTerminal container = new ContainerTerminal(player, world, 0, 64, 0, false);
        Field serverSide = ContainerTerminal.class.getDeclaredField("serverSide");
        serverSide.setAccessible(true);
        UNSAFE.putBoolean(container, UNSAFE.objectFieldOffset(serverSide), true);
        putView(world, view);
        QuietNetwork.SENT.clear();
        world.time = 0L;
        container.detectAndSendChanges();
        assertTrue(view.isDiscovering(), "the empty network is still being read");
        int ticks = 0;
        while (view.isDiscovering() && ticks < 20) {
            ticks++;
            world.time++;
            container.detectAndSendChanges();
        }
        int doneAt = -1;
        boolean sentList = false;
        for (int i = 0; i < QuietNetwork.SENT.size(); i++) {
            IMessage message = QuietNetwork.SENT.get(i);
            if (message instanceof TerminalReadingMessage && !((TerminalReadingMessage) message).isReading()) {
                doneAt = i;
            }
            if (message instanceof TerminalListMessage) {
                sentList = true;
                assertEquals(doneAt >= 0 && doneAt < i, true, "the reading ends before the empty list");
                assertTrue(((TerminalListMessage) message).hasNetwork(), "the network exists, its stock is empty");
            }
        }
        assertTrue(sentList, "the empty network's list was sent");
        assertTrue(doneAt >= 0, "the reading state ended");
    }

    @Test
    @SuppressWarnings("unchecked")
    void networkBrokenWhileReadingEndsTheReadingLine() throws Exception {
        SpreadChestFixture fixture = SpreadChestFixture.closedLogsToPlanks(128);
        FakeWorld world = FakeWorld.create();
        EntityPlayerMP player = (EntityPlayerMP) UNSAFE.allocateInstance(EntityPlayerMP.class);
        player.worldObj = world;
        player.inventory = new InventoryPlayer(null);
        ContainerTerminal container = new ContainerTerminal(player, world, 0, 64, 0, false);
        Field serverSide = ContainerTerminal.class.getDeclaredField("serverSide");
        serverSide.setAccessible(true);
        UNSAFE.putBoolean(container, UNSAFE.objectFieldOffset(serverSide), true);
        putView(world, fixture.view);
        world.time = 0L;
        container.detectAndSendChanges();
        assertTrue(fixture.view.isDiscovering());
        NetworkCache.clear();
        QuietNetwork.SENT.clear();
        world.time = 1L;
        container.detectAndSendChanges();
        boolean sentDone = false;
        boolean sentList = false;
        for (IMessage message : QuietNetwork.SENT) {
            if (message instanceof TerminalReadingMessage && !((TerminalReadingMessage) message).isReading()) {
                sentDone = true;
            }
            if (message instanceof TerminalListMessage) {
                sentList = true;
                assertTrue(!((TerminalListMessage) message).hasNetwork(), "the broken network has no stock");
            }
        }
        assertTrue(sentDone, "the reading line ends when the network disappears");
        assertTrue(sentList, "the terminal reports the now empty network");
    }

    @Test
    @SuppressWarnings("unchecked")
    void readingLineEndsWhenTheNetworkKeepsChangingBeforeDiscoveryFinishes() throws Exception {
        FakeWorld world = FakeWorld.create();
        EntityPlayerMP player = (EntityPlayerMP) UNSAFE.allocateInstance(EntityPlayerMP.class);
        player.worldObj = world;
        player.inventory = new InventoryPlayer(null);
        ContainerTerminal container = new ContainerTerminal(player, world, 0, 64, 0, false);
        Field serverSide = ContainerTerminal.class.getDeclaredField("serverSide");
        serverSide.setAccessible(true);
        UNSAFE.putBoolean(container, UNSAFE.objectFieldOffset(serverSide), true);
        putView(world, emptyStorage(40).connected());
        QuietNetwork.SENT.clear();
        world.time = 0L;
        container.detectAndSendChanges();
        for (int tick = 1; tick < 30; tick++) {
            NetworkView replacement = emptyStorage(40).connected();
            putView(world, replacement);
            world.time++;
            container.detectAndSendChanges();
        }
        int firstDone = -1;
        boolean readingAfterDone = false;
        for (int i = 0; i < QuietNetwork.SENT.size(); i++) {
            IMessage message = QuietNetwork.SENT.get(i);
            if (!(message instanceof TerminalReadingMessage)) {
                continue;
            }
            TerminalReadingMessage reading = (TerminalReadingMessage) message;
            if (!reading.isReading()) {
                if (firstDone < 0) {
                    firstDone = i;
                }
            } else if (firstDone >= 0) {
                readingAfterDone = true;
            }
        }
        assertTrue(firstDone >= 0, "the terminal gives up the reading line when the view keeps changing");
        assertTrue(!readingAfterDone, "it does not start the reading line again while the view keeps changing");
    }

    @Test
    @SuppressWarnings("unchecked")
    void anAnnouncedChangeReachesTheOpenTerminalInTwoTicksAtAllSizes() throws Exception {
        int[] counts = { 128, 512, 2000 };
        for (int chestCount : counts) {
            NetworkCache.clear();
            StockLog.clear();
            SpreadChestFixture fixture = SpreadChestFixture.logsAndKindsToPlanks(chestCount, chestCount);
            ItemKey logKey = ItemKey.of(new ItemStack(fixture.log, 1));
            FakeWorld world = FakeWorld.create();
            EntityPlayerMP player = (EntityPlayerMP) UNSAFE.allocateInstance(EntityPlayerMP.class);
            player.worldObj = world;
            player.inventory = new InventoryPlayer(null);
            ContainerTerminal container = new ContainerTerminal(player, world, 0, 64, 0, false);
            Field serverSide = ContainerTerminal.class.getDeclaredField("serverSide");
            serverSide.setAccessible(true);
            UNSAFE.putBoolean(container, UNSAFE.objectFieldOffset(serverSide), true);
            Field views = NetworkCache.class.getDeclaredField("VIEWS");
            views.setAccessible(true);
            ((Map<Object, Object>) views.get(null)).put(new NetworkView.Site(world, 0, 64, 0), fixture.view);
            Method of = StockLog.class.getDeclaredMethod("of", NetworkView.class);
            of.setAccessible(true);
            StockLog log = (StockLog) of.invoke(null, fixture.view);
            Method logVersion = StockLog.class.getDeclaredMethod("version");
            logVersion.setAccessible(true);
            Method stock = StockLog.class.getDeclaredMethod("stock");
            stock.setAccessible(true);
            world.time = 0L;
            container.detectAndSendChanges();
            world.time = 1L;
            container.detectAndSendChanges();
            SpreadChestFixture.ExternalChest last = fixture.spots.get(fixture.spots.size() - 1);
            last.chest.setInventorySlotContents(20, new ItemStack(fixture.log, 5));
            fixture.view.noticeAt(last.x, 0, last.z);
            long before = fixture.view.version();
            int ticks = 0;
            boolean seen = false;
            while (ticks < 20) {
                ticks++;
                world.time++;
                container.detectAndSendChanges();
                long seenVersion = ((Long) logVersion.invoke(log)).longValue();
                Map<ItemKey, Long> known = (Map<ItemKey, Long>) stock.invoke(log);
                Long count = known == null ? null : known.get(logKey);
                if (fixture.view.version() != before && seenVersion == fixture.view.version()
                    && count != null
                    && count.longValue() == 10L * chestCount - 5L) {
                    seen = true;
                    break;
                }
            }
            System.out.println("TERMINAL ALL SIZES chests=" + chestCount + " ticks=" + ticks + " seen=" + seen);
            assertTrue(seen, "the open terminal showed the change at " + chestCount + " chests");
            assertTrue(ticks <= 2, "the terminal showed it in at most two ticks: " + ticks);
        }
    }

    @SuppressWarnings("unchecked")
    private static void putView(FakeWorld world, NetworkView view) throws Exception {
        Field views = NetworkCache.class.getDeclaredField("VIEWS");
        views.setAccessible(true);
        ((Map<Object, Object>) views.get(null)).put(new NetworkView.Site(world, 0, 64, 0), view);
    }

    private static FakeStorageWorld emptyStorage(int connectors) {
        FakeStorageWorld storage = new FakeStorageWorld();
        storage.cable(0, 0, 0);
        for (int i = 0; i < connectors; i++) {
            if (i > 0) {
                storage.cable(i, 0, 0);
            }
            storage.putConnector(i, 0, 1, 3);
            SilentStorageScheduleTest.SilentTile tile = new SilentStorageScheduleTest.SilentTile(27);
            storage.tile(i, 0, 2, tile);
        }
        return storage;
    }
}
