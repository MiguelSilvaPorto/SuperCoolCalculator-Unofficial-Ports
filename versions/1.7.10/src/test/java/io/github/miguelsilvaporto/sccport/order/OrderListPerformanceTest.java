package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.BlockStorageTerminal;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageTerminal;
import io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrderJob;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrders;
import io.github.miguelsilvaporto.sccport.processing.WorldOrderHost;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakePlayer;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakeWorld;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.ContainerTerminal;

/**
 * One terminal, 256 list lines, 200 running processing orders and 8 players looking at the
 * terminal. Performs slightly more work than the real game (state goes to every viewer on each
 * save and every viewer asks for a preview) and checks the synchronous server-thread paths stay
 * in the millisecond range. Run alone when the machine is busy.
 */
class OrderListPerformanceTest {

    private static final UUID OWNER = UUID.fromString("c0000000-0000-0000-0000-000000000001");
    private static final int TX = 2;
    private static final int TY = 64;
    private static final int TZ = 0;

    private static final class Capture extends SimpleNetworkWrapper {

        int sent;
        NBTTagCompound lastStatus;

        private Capture() {
            super("scc_orderlist_perf");
        }

        @Override
        public void sendTo(IMessage message, EntityPlayerMP player) {
            sent++;
            if (message instanceof OrderBookSyncPayload) {
                OrderBookSyncPayload payload = (OrderBookSyncPayload) message;
                if (payload.isValid() && payload.getKind() == OrderBookSyncPayload.KIND_EVENT
                    && payload.getEvent()
                        .hasKey("status", 10)) {
                    lastStatus = (NBTTagCompound) payload.getEvent()
                        .getCompoundTag("status")
                        .copy();
                }
            }
        }

        @Override
        public void sendToAll(IMessage message) {}
    }

    private ControllerConfig oldConfig;
    private SimpleNetworkWrapper oldChannel;
    private Capture capture;
    private FakeWorld world;
    private TileEntityCalculatorController controller;
    private FakePlayer owner;
    private List<FakePlayer> viewers;
    private String networkKey;
    private String listId;
    private final Map<ItemKey, Long> keys = new LinkedHashMap<ItemKey, Long>();

    @BeforeEach
    void setUp() throws Exception {
        oldConfig = ControllerConfig.get();
        ControllerConfig config = oldConfig.copy();
        config.setSecurity(false);
        ControllerConfig.setGlobal(config);
        OrderBookServer.serverStarted();
        OrderInFlight.clear();
        NetworkCache.clear();
        world = FakeWorld.create();
        Field storageField = World.class.getDeclaredField("perWorldStorage");
        storageField.setAccessible(true);
        SecurityTestSupport.UNSAFE
            .putObject(world, SecurityTestSupport.UNSAFE.objectFieldOffset(storageField), new MapStorage(null));
        controller = new TileEntityCalculatorController();
        controller.setOwner(OWNER, "Owner");
        world.put(0, TY, 0, new BlockCalculatorController(), 0, controller);
        world.put(1, TY, 0, new BlockCable(), BlockCable.META_CABLE, new TileEntityCable(true));
        world.put(TX, TY, TZ, new BlockStorageTerminal(), 0, new TileEntityStorageTerminal());
        owner = player("Owner", OWNER);
        viewers = new ArrayList<FakePlayer>();
        viewers.add(owner);
        for (int i = 1; i < 8; i++) {
            viewers.add(player("Viewer" + i, new UUID(0xc0000000L, i)));
        }
        NetworkView view = NetworkCache.view(world, TX, TY, TZ);
        assertNotNull(view);
        view.keepFresh(owner);
        if (view.isDiscovering()) {
            assertTrue(view.readMissing());
        }
        networkKey = WorldOrderHost.networkKeyOf(view);
        assertTrue(!networkKey.isEmpty());

        List<OrderBook.Line> lines = new ArrayList<OrderBook.Line>();
        ProcessingOrders.SavedData data = new ProcessingOrders.SavedData("scc_processing_orders");
        for (int i = 0; i < 256; i++) {
            ItemKey key = ItemKey.of(OrderTestSupport.stack(OrderTestSupport.registeredItem(), 1));
            keys.put(key, Long.valueOf(1L));
            lines.add(new OrderBook.Line(key, 32L));
        }
        listId = controller.orderBook()
            .put(new OrderBook.OrderList("", "Performance", true, lines));
        assertNotNull(listId);
        int job = 0;
        for (ItemKey key : keys.keySet()) {
            if (job >= 200) {
                break;
            }
            data.store.add(fakeJob(job + 1L, key, 32L, networkKey));
            job++;
        }
        world.perWorldStorage.setData("scc_processing_orders", data);

        Field channelField = OrderBookNetwork.class.getDeclaredField("channel");
        channelField.setAccessible(true);
        oldChannel = (SimpleNetworkWrapper) channelField.get(null);
        capture = (Capture) SecurityTestSupport.UNSAFE.allocateInstance(Capture.class);
        capture.sent = 0;
        capture.lastStatus = null;
        channelField.set(null, capture);
        for (FakePlayer viewer : viewers) {
            OrderBookServer.handle(viewer, OrderBookPayload.open(TX, TY, TZ));
        }
        capture.sent = 0;
    }

    @AfterEach
    void tearDown() throws Exception {
        OrderBookServer.serverStopping();
        OrderInFlight.clear();
        ControllerConfig.setGlobal(oldConfig);
        NetworkCache.clear();
        Field channelField = OrderBookNetwork.class.getDeclaredField("channel");
        channelField.setAccessible(true);
        channelField.set(null, oldChannel);
    }

    private FakePlayer player(String name, UUID id) throws Exception {
        FakePlayer player = FakePlayer.create(world, name, id.toString(), false)
            .at(2.5D, 65.0D, 0.5D);
        player.playerNetServerHandler = (NetHandlerPlayServer) SecurityTestSupport.UNSAFE
            .allocateInstance(NetHandlerPlayServer.class);
        player.openContainer = new ContainerTerminal(player, world, TX, TY, TZ, true);
        return player;
    }

    private static ProcessingOrderJob fakeJob(long id, ItemKey target, long amount, String key) throws Exception {
        ProcessingOrderJob job = (ProcessingOrderJob) SecurityTestSupport.UNSAFE
            .allocateInstance(ProcessingOrderJob.class);
        set(job, "id", long.class, id);
        set(job, "target", ItemKey.class, target);
        set(job, "amount", long.class, amount);
        set(job, "lastDelivered", long.class, 0L);
        set(job, "networkKey", String.class, key);
        return job;
    }

    private static void set(Object target, String name, Class<?> type, Object value) throws Exception {
        Field field = target.getClass()
            .getDeclaredField(name);
        field.setAccessible(true);
        long offset = SecurityTestSupport.UNSAFE.objectFieldOffset(field);
        if (type == long.class) {
            SecurityTestSupport.UNSAFE.putLong(target, offset, ((Long) value).longValue());
        } else {
            SecurityTestSupport.UNSAFE.putObject(target, offset, value);
        }
    }

    @Test
    void eightViewersPreviewAndSyncAndTwoHundredRunningOrdersStayFast() throws Exception {
        // 8 viewers ask for their first preview batch while 200 running orders are on the network.
        long previewStart = System.nanoTime();
        int nonce = 1;
        for (FakePlayer viewer : viewers) {
            OrderBookServer.handle(viewer, OrderBookPayload.preview(TX, TY, TZ, listId, 0, 8, nonce++));
        }
        long previewSubmitNanos = System.nanoTime() - previewStart;
        long deadline = System.nanoTime() + 5000000000L;
        while (OrderBookPreview.pendingCompletions() < 8 && System.nanoTime() < deadline) {
            Thread.sleep(1L);
        }
        long previewDrainStart = System.nanoTime();
        OrderBookServer.tickServer();
        long previewDrainNanos = System.nanoTime() - previewDrainStart;
        assertEquals(8, capture.sent, "all eight viewers receive their preview event");

        // Broadcast of the 256 line state after one save, to all eight viewers.
        capture.sent = 0;
        long saveStart = System.nanoTime();
        OrderBookServer.handle(
            owner,
            OrderBookPayload.save(
                TX,
                TY,
                TZ,
                new OrderBook.OrderList(
                    listId,
                    "Performance",
                    true,
                    new ArrayList<OrderBook.Line>(
                        controller.orderBook()
                            .byId(listId)
                            .lines()))));
        long saveNanos = System.nanoTime() - saveStart;
        assertTrue(capture.sent >= 8, "every viewer must get the saved state");

        // Every line is covered by running jobs or reservations: top-up skips all 256 lines.
        for (ItemKey key : keys.keySet()) {
            OrderInFlight.reserve(networkKey, key, 32L);
        }
        capture.sent = 0;
        owner.messages.clear();
        long orderStart = System.nanoTime();
        OrderBookServer.handle(owner, OrderBookPayload.order(TX, TY, TZ, listId));
        OrderBookServer.tickServer();
        long orderNanos = System.nanoTime() - orderStart;
        assertEquals(0, OrderListOrders.activeJobs());
        assertTrue(OrderListOrders.inFlight() == 0);
        assertTrue(owner.messages.isEmpty(), "top-up must not submit any order job");
        assertNotNull(capture.lastStatus, "top-up skip sent no done status");
        assertEquals("done", capture.lastStatus.getString("kind"));
        assertEquals(256, capture.lastStatus.getInteger("stocked"));
        assertEquals(0, capture.lastStatus.getInteger("sent"));

        System.out.println(
            "[orderlist-perf] 256 lines, 200 jobs, 8 viewers: preview submit 8=" + (previewSubmitNanos / 1000000L)
                + " ms, preview drain="
                + (previewDrainNanos / 1000000L)
                + " ms, state save+broadcast="
                + (saveNanos / 1000000L)
                + " ms, top-up skip 256="
                + (orderNanos / 1000000L)
                + " ms");
        assertTrue(previewSubmitNanos < 2000000000L, "preview submission blocked the server thread");
        assertTrue(previewDrainNanos < 500000000L, "preview drain blocked the server thread");
        assertTrue(saveNanos < 2000000000L, "state broadcast blocked the server thread");
        assertTrue(orderNanos < 2000000000L, "top-up order tick blocked the server thread");
    }
}
