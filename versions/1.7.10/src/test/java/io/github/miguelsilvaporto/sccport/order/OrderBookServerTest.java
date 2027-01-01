package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.BlockStorageConnector;
import io.github.miguelsilvaporto.sccport.block.BlockStorageTerminal;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageConnector;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageTerminal;
import io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.craft.RecipePreparer;
import io.github.miguelsilvaporto.sccport.processing.WorldOrderHost;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakePlayer;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakeWorld;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.ContainerTerminal;
import io.github.miguelsilvaporto.sccport.terminal.TerminalItemCodec;

class OrderBookServerTest {

    private static final UUID OWNER = UUID.fromString("a0000000-0000-0000-0000-000000000001");
    private static final UUID OTHER = UUID.fromString("a0000000-0000-0000-0000-000000000002");
    private static final UUID STRANGER = UUID.fromString("a0000000-0000-0000-0000-000000000003");
    private static final int TX = 2;
    private static final int TY = 64;
    private static final int TZ = 0;

    private static void ensureBootstrap() {
        BlueprintTestSupport.ensure();
    }

    private static final class Capture extends SimpleNetworkWrapper {

        Map<UUID, List<IMessage>> sent = new LinkedHashMap<UUID, List<IMessage>>();

        private Capture() {
            super("scc_orderbook_test");
        }

        @Override
        public void sendTo(IMessage message, EntityPlayerMP player) {
            UUID id = player.getUniqueID();
            List<IMessage> list = sent.get(id);
            if (list == null) {
                list = new ArrayList<IMessage>();
                sent.put(id, list);
            }
            list.add(message);
        }

        List<OrderBookSyncPayload> messages(EntityPlayerMP player) {
            List<OrderBookSyncPayload> result = new ArrayList<OrderBookSyncPayload>();
            List<IMessage> list = sent.get(player.getUniqueID());
            if (list != null) {
                for (IMessage message : list) {
                    if (message instanceof OrderBookSyncPayload && ((OrderBookSyncPayload) message).isValid()) {
                        result.add((OrderBookSyncPayload) message);
                    }
                }
            }
            return result;
        }

        void clear() {
            sent.clear();
        }
    }

    private ControllerConfig oldConfig;
    private SimpleNetworkWrapper oldChannel;
    private Capture capture;
    private FakeWorld world;
    private TileEntityCalculatorController controller;
    private FakePlayer owner;
    private FakePlayer other;
    private FakePlayer stranger;

    @BeforeEach
    void setUp() throws Exception {
        oldConfig = ControllerConfig.get();
        OrderBookServer.serverStarted();
        world = FakeWorld.create();
        controller = new TileEntityCalculatorController();
        controller.setOwner(OWNER, "Owner");
        world.put(0, TY, 0, new BlockCalculatorController(), 0, controller);
        world.put(1, TY, 0, new BlockCable(), BlockCable.META_CABLE, new TileEntityCable(true));
        world.put(TX, TY, TZ, new BlockStorageTerminal(), 0, new TileEntityStorageTerminal());
        owner = player("Owner", OWNER, 2.5D, 65.0D, 0.5D);
        other = player("Other", OTHER, 2.5D, 65.0D, 0.5D);
        stranger = player("Stranger", STRANGER, 2.5D, 65.0D, 0.5D);
        NetworkCache.clear();
        NetworkView view = NetworkCache.view(world, TX, TY, TZ);
        assertNotNull(view);
        view.keepFresh(owner);
        if (view.isDiscovering()) {
            assertTrue(view.readMissing(), "the test network did not finish discovery");
        }

        Field channelField = OrderBookNetwork.class.getDeclaredField("channel");
        channelField.setAccessible(true);
        oldChannel = (SimpleNetworkWrapper) channelField.get(null);
        capture = (Capture) SecurityTestSupport.UNSAFE.allocateInstance(Capture.class);
        capture.sent = new LinkedHashMap<UUID, List<IMessage>>();
        channelField.set(null, capture);
    }

    @AfterEach
    void tearDown() throws Exception {
        OrderBookServer.serverStopping();
        ControllerConfig.setGlobal(oldConfig);
        NetworkCache.clear();
        if (oldChannel != null) {
            Field channelField = OrderBookNetwork.class.getDeclaredField("channel");
            channelField.setAccessible(true);
            channelField.set(null, oldChannel);
        }
    }

    private FakePlayer player(String name, UUID id, double x, double y, double z) throws Exception {
        FakePlayer player = FakePlayer.create(world, name, id.toString(), false)
            .at(x, y, z);
        player.playerNetServerHandler = (NetHandlerPlayServer) SecurityTestSupport.UNSAFE
            .allocateInstance(NetHandlerPlayServer.class);
        player.openContainer = new ContainerTerminal(player, world, TX, TY, TZ, true);
        return player;
    }

    private static OrderBook.OrderList list(String name, long amount, ItemKey key) {
        return new OrderBook.OrderList("", name, true, Collections.singletonList(new OrderBook.Line(key, amount)));
    }

    private ItemKey item() {
        return ItemKey.of(OrderTestSupport.stack(OrderTestSupport.registeredItem(), 1));
    }

    private NBTTagCompound latestState(EntityPlayerMP player) {
        List<OrderBookSyncPayload> messages = capture.messages(player);
        Map<Integer, List<OrderBookSyncPayload>> transfers = new LinkedHashMap<Integer, List<OrderBookSyncPayload>>();
        for (OrderBookSyncPayload message : messages) {
            if (message.getKind() != OrderBookSyncPayload.KIND_CHUNK) {
                continue;
            }
            List<OrderBookSyncPayload> list = transfers.get(message.getTransferId());
            if (list == null) {
                list = new ArrayList<OrderBookSyncPayload>();
                transfers.put(message.getTransferId(), list);
            }
            list.add(message);
        }
        List<OrderBookSyncPayload> best = null;
        for (List<OrderBookSyncPayload> list : transfers.values()) {
            OrderBookSyncPayload first = list.get(0);
            if (list.size() == first.getTotal()) {
                best = list;
            }
        }
        assertNotNull(best, "no complete state was sent to " + player.getCommandSenderName());
        best.sort((a, b) -> Integer.compare(a.getIndex(), b.getIndex()));
        int size = 0;
        for (OrderBookSyncPayload chunk : best) {
            size += chunk.getChunk().length;
        }
        byte[] encoded = new byte[size];
        int at = 0;
        for (OrderBookSyncPayload chunk : best) {
            System.arraycopy(chunk.getChunk(), 0, encoded, at, chunk.getChunk().length);
            at += chunk.getChunk().length;
        }
        return OrderBookCodec.decodeState(encoded);
    }

    private List<NBTTagCompound> events(EntityPlayerMP player) {
        List<NBTTagCompound> events = new ArrayList<NBTTagCompound>();
        for (OrderBookSyncPayload message : capture.messages(player)) {
            if (message.getKind() == OrderBookSyncPayload.KIND_EVENT) {
                events.add(message.getEvent());
            }
        }
        return events;
    }

    private String selectEvent(EntityPlayerMP player) {
        for (NBTTagCompound event : events(player)) {
            if (event.hasKey("select")) {
                return event.getString("select");
            }
        }
        return null;
    }

    @Test
    void openSaveUpdateDeleteAndBroadcastReachEveryViewer() {
        OrderBookServer.handle(owner, OrderBookPayload.open(TX, TY, TZ));
        NBTTagCompound opened = latestState(owner);
        assertFalse(opened.getBoolean("nocontroller"));
        assertEquals(
            0,
            opened.getTagList("lists", 10)
                .tagCount());
        assertEquals(StockWatch.TICKS_PER_MINUTE, opened.getInteger("tpm"));

        OrderBookServer.handle(other, OrderBookPayload.open(TX, TY, TZ));
        capture.clear();
        ItemKey key = item();
        OrderBookServer.handle(owner, OrderBookPayload.save(TX, TY, TZ, list("Kit", 32L, key)));

        assertEquals(
            1,
            controller.orderBook()
                .lists()
                .size());
        String id = controller.orderBook()
            .lists()
            .get(0)
            .id();
        assertEquals("L1", id);
        assertEquals(id, selectEvent(owner));
        assertEquals(
            1,
            latestState(owner).getTagList("lists", 10)
                .tagCount());
        assertEquals(
            1,
            latestState(other).getTagList("lists", 10)
                .tagCount(),
            "the other viewer got the saved list too");
        assertEquals(
            32L,
            OrderBook.OrderList.read(
                latestState(other).getTagList("lists", 10)
                    .getCompoundTagAt(0))
                .lines()
                .get(0)
                .amount());

        capture.clear();
        OrderBookServer.handle(
            owner,
            OrderBookPayload.save(
                TX,
                TY,
                TZ,
                new OrderBook.OrderList(id, "", false, Collections.singletonList(new OrderBook.Line(key, 64L)))));
        NBTTagCompound updated = latestState(owner);
        assertEquals(
            "Kit",
            OrderBook.OrderList.read(
                updated.getTagList("lists", 10)
                    .getCompoundTagAt(0))
                .name(),
            "empty name keeps the old one");
        assertFalse(
            updated.getTagList("lists", 10)
                .getCompoundTagAt(0)
                .getBoolean("topup"));
        assertEquals(id, selectEvent(owner));

        capture.clear();
        OrderBookServer.handle(owner, OrderBookPayload.delete(TX, TY, TZ, id));
        assertTrue(
            controller.orderBook()
                .isEmpty());
        assertEquals("", selectEvent(owner));
        assertEquals(
            0,
            latestState(other).getTagList("lists", 10)
                .tagCount());

        capture.clear();
        OrderBookServer.handle(owner, OrderBookPayload.delete(TX, TY, TZ, "missing"));
        assertTrue(
            capture.messages(owner)
                .isEmpty(),
            "deleting a missing list changes nothing");
    }

    @Test
    void missingControllerAndWrongTerminalsAreHandledSafely() throws Exception {
        FakeWorld bare = FakeWorld.create();
        bare.put(1, TY, 0, new BlockCable(), BlockCable.META_CABLE, new TileEntityCable(true));
        bare.put(TX, TY, TZ, new BlockStorageTerminal(), 0, new TileEntityStorageTerminal());
        FakePlayer alone = FakePlayer.create(bare, "Alone", OWNER.toString(), false)
            .at(2.5D, 65.0D, 0.5D);
        alone.playerNetServerHandler = (NetHandlerPlayServer) SecurityTestSupport.UNSAFE
            .allocateInstance(NetHandlerPlayServer.class);
        alone.openContainer = new ContainerTerminal(alone, bare, TX, TY, TZ, true);
        OrderBookServer.handle(alone, OrderBookPayload.open(TX, TY, TZ));
        NBTTagCompound state = latestState(alone);
        assertTrue(state.getBoolean("nocontroller"));
        assertEquals(
            0,
            state.getTagList("lists", 10)
                .tagCount());

        capture.clear();
        OrderBookServer.handle(owner, OrderBookPayload.open(TX + 1, TY, TZ));
        assertTrue(
            capture.messages(owner)
                .isEmpty(),
            "wrong coordinates are ignored");

        OrderBookServer.handle(owner, new OrderBookPayload());
        assertTrue(
            capture.messages(owner)
                .isEmpty(),
            "invalid payloads are ignored");

        owner.openContainer = null;
        OrderBookServer.handle(owner, OrderBookPayload.open(TX, TY, TZ));
        assertTrue(
            capture.messages(owner)
                .isEmpty(),
            "a closed terminal cannot request lists");

        owner.openContainer = new ContainerTerminal(owner, world, TX, TY, TZ, true);
        owner.at(50.0D, 65.0D, 50.0D);
        OrderBookServer.handle(owner, OrderBookPayload.open(TX, TY, TZ));
        assertTrue(
            capture.messages(owner)
                .isEmpty(),
            "distance is checked on the server");
    }

    @Test
    void orderRightGatesEveryMutationButViewingStaysOpen() {
        ControllerConfig secured = oldConfig.copy();
        secured.setSecurity(true);
        ControllerConfig.setGlobal(secured);

        OrderBookServer.handle(stranger, OrderBookPayload.open(TX, TY, TZ));
        assertFalse(latestState(stranger).getBoolean("nocontroller"), "viewing needs no order right");
        capture.clear();
        stranger.messages.clear();
        stranger.actionBars.clear();

        ItemKey key = item();
        OrderBookServer.handle(stranger, OrderBookPayload.save(TX, TY, TZ, list("Nope", 10L, key)));
        assertTrue(
            controller.orderBook()
                .isEmpty());
        assertTrue(stranger.actionBars.contains("scc.msg.security.denied"));
        assertFalse(
            events(stranger).stream()
                .anyMatch(event -> event.hasKey("select")));
        capture.clear();

        OrderBookServer.handle(stranger, OrderBookPayload.blueprint(TX, TY, TZ));
        assertFalse(
            events(stranger).stream()
                .anyMatch(event -> event.hasKey("bp")));

        OrderBookServer.handle(stranger, OrderBookPayload.watch(TX, TY, TZ, TerminalItemCodec.encodeKey(key), true));
        assertTrue(
            controller.stockWatch()
                .isEmpty());

        controller.trust(STRANGER, "Stranger", SccSecurity.Right.ORDER.bit());
        OrderBookServer.handle(stranger, OrderBookPayload.save(TX, TY, TZ, list("Allowed", 10L, key)));
        assertEquals(
            1,
            controller.orderBook()
                .lists()
                .size());
        OrderBookServer.handle(stranger, OrderBookPayload.blueprint(TX, TY, TZ));
        assertTrue(
            events(stranger).stream()
                .anyMatch(event -> event.hasKey("bp")));
    }

    @Test
    void watchBlueprintAndMalformedDataFollowTheProtocol() {
        OrderBookServer.handle(owner, OrderBookPayload.open(TX, TY, TZ));
        capture.clear();
        ItemKey key = item();
        String encoded = TerminalItemCodec.encodeKey(key);
        OrderBookServer.handle(owner, OrderBookPayload.watch(TX, TY, TZ, encoded, true));
        NBTTagCompound watched = latestState(owner);
        NBTTagList watches = watched.getTagList("watch", 10);
        assertEquals(1, watches.tagCount());
        assertEquals(
            encoded,
            watches.getCompoundTagAt(0)
                .getString("k"));
        assertEquals(
            1,
            controller.stockWatch()
                .entries()
                .size());

        capture.clear();
        OrderBookServer.handle(owner, OrderBookPayload.watchConfig(TX, TY, TZ, encoded, false, 77L, 20));
        NBTTagCompound reconfigured = latestState(owner).getTagList("watch", 10)
            .getCompoundTagAt(0);
        assertFalse(reconfigured.getBoolean("alarm"));
        assertEquals(77L, reconfigured.getLong("min"));
        assertEquals(20, reconfigured.getInteger("stall"));

        capture.clear();
        OrderBookServer.handle(owner, OrderBookPayload.watch(TX, TY, TZ, "not-a-key", true));
        assertTrue(owner.messages.contains("scc.msg.watch.bad"));
        assertTrue(
            controller.stockWatch()
                .entries()
                .size() == 1);

        capture.clear();
        OrderBookServer.handle(owner, OrderBookPayload.blueprint(TX, TY, TZ));
        boolean found = false;
        for (NBTTagCompound event : events(owner)) {
            if (event.hasKey("bp")) {
                found = true;
                assertEquals(
                    "nomod",
                    event.getCompoundTag("bp")
                        .getString("r"));
            }
        }
        assertTrue(found, "blueprint request answers nomod without Building Gadgets 2");

        capture.clear();
        OrderBookServer.handle(owner, new OrderBookPayload(TX, TY, TZ, OrderBookPayload.OP_SAVE, new NBTTagCompound()));
        OrderBookServer
            .handle(owner, new OrderBookPayload(TX, TY, TZ, OrderBookPayload.OP_DELETE, new NBTTagCompound()));
        OrderBookServer
            .handle(owner, new OrderBookPayload(TX, TY, TZ, OrderBookPayload.OP_WATCH, new NBTTagCompound()));
        assertTrue(
            controller.orderBook()
                .isEmpty());
        assertTrue(
            capture.messages(owner)
                .isEmpty(),
            "malformed requests do not produce state packets");
    }

    @Test
    void queueRunsRequestsOnTheServerTickAndFullWatchBookIsRejectedWithTheOriginalText() {
        OrderBookServer.enqueue(owner, OrderBookPayload.open(TX, TY, TZ));
        assertEquals(1, OrderBookServer.pendingRequests());
        assertTrue(
            capture.messages(owner)
                .isEmpty());
        OrderBookServer.tickServer();
        assertEquals(0, OrderBookServer.pendingRequests());
        assertFalse(
            capture.messages(owner)
                .isEmpty());

        for (int i = 0; i < StockWatch.MAX; i++) {
            ItemKey key = item();
            OrderBookServer.handle(owner, OrderBookPayload.watch(TX, TY, TZ, TerminalItemCodec.encodeKey(key), true));
        }
        assertEquals(
            StockWatch.MAX,
            controller.stockWatch()
                .entries()
                .size());
        OrderBookServer.handle(owner, OrderBookPayload.watch(TX, TY, TZ, TerminalItemCodec.encodeKey(item()), true));
        assertTrue(owner.messages.contains("scc.msg.watch.full"));
    }

    @Test
    void clipboardImportsTextAndWrittenBookIntoTopUpLists() {
        ensureBootstrap();
        ItemKey key = item();
        String id = String.valueOf(Item.getIdFromItem(key.getItem()));
        NBTTagCompound data = new NBTTagCompound();
        data.setString("name", "Checklist");
        data.setString("text", "5 x " + id + "\n2 x unknown_thing\n");
        capture.clear();
        OrderBookServer.handle(owner, new OrderBookPayload(TX, TY, TZ, OrderBookPayload.OP_CLIPBOARD, data));
        assertEquals(
            1,
            controller.orderBook()
                .lists()
                .size());
        OrderBook.OrderList imported = controller.orderBook()
            .lists()
            .get(0);
        assertEquals("Checklist", imported.name());
        assertTrue(imported.topUp());
        assertEquals(
            1,
            imported.lines()
                .size());
        assertEquals(
            key,
            imported.lines()
                .get(0)
                .key());
        assertEquals(
            5L,
            imported.lines()
                .get(0)
                .amount());
        NBTTagCompound clip = clipEvent(owner);
        assertEquals("done", clip.getString("r"));
        assertEquals(1, clip.getInteger("n"));
        assertEquals(1, clip.getInteger("unknown"));
        assertEquals(imported.id(), selectEvent(owner));

        NBTTagList pages = new NBTTagList();
        pages.appendTag(new NBTTagString("4 x " + id));
        NBTTagCompound bookTag = new NBTTagCompound();
        bookTag.setString("title", "Book List");
        bookTag.setTag("pages", pages);
        Item writtenBook = (Item) Item.itemRegistry.getObject("minecraft:written_book");
        assertNotNull(writtenBook, "written book must be registered by Minecraft");
        ItemStack book = new ItemStack(writtenBook, 1);
        book.setTagCompound(bookTag);
        owner.inventory.mainInventory[0] = book;
        capture.clear();
        OrderBookServer.handle(owner, OrderBookPayload.clipboard(TX, TY, TZ, "", ""));
        assertEquals(
            2,
            controller.orderBook()
                .lists()
                .size());
        String bookId = selectEvent(owner);
        assertNotNull(bookId);
        OrderBook.OrderList fromBook = controller.orderBook()
            .byId(bookId);
        assertNotNull(fromBook);
        assertEquals("Book List", fromBook.name());
        assertEquals(
            4L,
            fromBook.lines()
                .get(0)
                .amount());
        assertEquals("done", clipEvent(owner).getString("r"));
        owner.inventory.mainInventory[0] = null;
    }

    @Test
    void clipboardCutsAt256LinesAndRejectsAFullBook() {
        ensureBootstrap();
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < OrderBook.MAX_LINES + 4; i++) {
            String id = String.valueOf(Item.getIdFromItem(OrderTestSupport.registeredItem()));
            text.append("1 x ")
                .append(id)
                .append('\n');
        }
        NBTTagCompound data = new NBTTagCompound();
        data.setString("text", text.toString());
        capture.clear();
        OrderBookServer.handle(owner, new OrderBookPayload(TX, TY, TZ, OrderBookPayload.OP_CLIPBOARD, data));
        assertEquals(
            1,
            controller.orderBook()
                .lists()
                .size());
        assertEquals(
            OrderBook.MAX_LINES,
            controller.orderBook()
                .lists()
                .get(0)
                .lines()
                .size());
        NBTTagCompound clip = clipEvent(owner);
        assertEquals("cut", clip.getString("r"));
        assertEquals(OrderBook.MAX_LINES, clip.getInteger("n"));
        assertEquals(4, clip.getInteger("dropped"));

        for (int i = 1; i < OrderBook.MAX_LISTS; i++) {
            controller.orderBook()
                .put(new OrderBook.OrderList("", "Filler " + i, true, Collections.<OrderBook.Line>emptyList()));
        }
        capture.clear();
        NBTTagCompound one = new NBTTagCompound();
        one.setString("text", "1 x " + String.valueOf(Item.getIdFromItem(OrderTestSupport.registeredItem())) + "\n");
        OrderBookServer.handle(owner, new OrderBookPayload(TX, TY, TZ, OrderBookPayload.OP_CLIPBOARD, one));
        assertEquals(
            OrderBook.MAX_LISTS,
            controller.orderBook()
                .lists()
                .size());
        assertEquals("full", clipEvent(owner).getString("r"));
    }

    @Test
    void previewUsesTheServerListAndRejectsMalformedRequests() throws Exception {
        OrderBookServer.handle(owner, OrderBookPayload.open(TX, TY, TZ));
        ItemKey key = item();
        String id = controller.orderBook()
            .put(list("Preview", 3L, key));
        assertNotNull(id);
        capture.clear();
        OrderBookServer.handle(owner, OrderBookPayload.preview(TX, TY, TZ, id, 0, 1, 77));
        long deadline = System.nanoTime() + 5000000000L;
        NBTTagCompound preview = null;
        while (System.nanoTime() < deadline && preview == null) {
            OrderBookServer.tickServer();
            for (NBTTagCompound event : events(owner)) {
                if (event.hasKey("preview", 10)) {
                    preview = event.getCompoundTag("preview");
                }
            }
            if (preview == null) {
                Thread.sleep(2L);
            }
        }
        assertNotNull(preview, "preview answer did not arrive");
        assertEquals(77, preview.getInteger("nonce"));
        assertEquals(0, preview.getInteger("from"));
        NBTTagList rows = preview.getTagList("rows", 10);
        assertEquals(1, rows.tagCount());
        assertEquals(
            3L,
            rows.getCompoundTagAt(0)
                .getLong("toOrder"));
        assertEquals(
            "norecipe",
            rows.getCompoundTagAt(0)
                .getString("state"));

        capture.clear();
        OrderBookServer.handle(owner, OrderBookPayload.preview(TX, TY, TZ, id, -1, 1, 1));
        OrderBookServer.handle(owner, OrderBookPayload.preview(TX, TY, TZ, id, 0, 9, 2));
        OrderBookServer.handle(owner, OrderBookPayload.preview(TX, TY, TZ, "L99", 0, 1, 3));
        OrderBookServer.handle(owner, OrderBookPayload.preview(TX, TY, TZ, "", 0, 1, 4));
        OrderBookServer.tickServer();
        for (NBTTagCompound event : events(owner)) {
            assertFalse(event.hasKey("preview", 10), "an invalid preview request answered");
        }
    }

    @Test
    void stockRequestReportsTheLiveNetworkStockAndRejectsHostileKeys() {
        ensureBootstrap();
        ItemKey key = item();
        TileEntityChest chest = new TileEntityChest();
        chest.setInventorySlotContents(0, OrderTestSupport.stack(key.getItem(), 6));
        world.put(
            1,
            TY + 1,
            0,
            new BlockStorageConnector(),
            ForgeDirection.UP.ordinal(),
            new TileEntityStorageConnector(ForgeDirection.UP.ordinal()));
        world.put(1, TY + 2, 0, new SecurityTestSupport.TestBlock(net.minecraft.block.material.Material.air), 0, chest);
        NetworkCache.clear();
        NetworkView view = NetworkCache.view(world, TX, TY, TZ);
        assertNotNull(view);
        view.keepFresh(owner);
        if (view.isDiscovering()) {
            assertTrue(view.readMissing(), "the stock network did not finish discovery");
        }
        assertEquals(6L, view.count(key));

        NBTTagCompound request = new NBTTagCompound();
        request.setInteger("nonce", 9);
        NBTTagList keys = new NBTTagList();
        keys.appendTag(new NBTTagString(TerminalItemCodec.encodeKey(key)));
        keys.appendTag(new NBTTagString("missing_item"));
        keys.appendTag(new NBTTagString(""));
        request.setTag("keys", keys);
        capture.clear();
        OrderBookServer.handle(owner, new OrderBookPayload(TX, TY, TZ, OrderBookPayload.OP_STOCK, request));
        NBTTagCompound answer = stockEvent(owner);
        assertNotNull(answer);
        assertEquals(9, answer.getInteger("nonce"));
        NBTTagList items = answer.getTagList("items", 10);
        assertEquals(1, items.tagCount());
        assertEquals(
            TerminalItemCodec.encodeKey(key),
            items.getCompoundTagAt(0)
                .getString("k"));
        assertEquals(
            6L,
            items.getCompoundTagAt(0)
                .getLong("n"));

        chest.setInventorySlotContents(0, OrderTestSupport.stack(key.getItem(), 9));
        NetworkCache.clear();
        NetworkView changed = NetworkCache.view(world, TX, TY, TZ);
        assertNotNull(changed);
        changed.keepFresh(owner);
        if (changed.isDiscovering()) {
            assertTrue(changed.readMissing(), "the changed stock network did not finish discovery");
        }
        request.setInteger("nonce", 10);
        capture.clear();
        OrderBookServer.handle(owner, new OrderBookPayload(TX, TY, TZ, OrderBookPayload.OP_STOCK, request));
        NBTTagCompound renewed = stockEvent(owner);
        assertNotNull(renewed);
        assertEquals(10, renewed.getInteger("nonce"));
        assertEquals(
            9L,
            renewed.getTagList("items", 10)
                .getCompoundTagAt(0)
                .getLong("n"));

        capture.clear();
        NBTTagList tooMany = new NBTTagList();
        for (int i = 0; i < OrderBookPayload.MAX_STOCK_KEYS + 1; i++) {
            tooMany.appendTag(new NBTTagString(TerminalItemCodec.encodeKey(key)));
        }
        NBTTagCompound hostile = new NBTTagCompound();
        hostile.setTag("keys", tooMany);
        OrderBookServer.handle(owner, new OrderBookPayload(TX, TY, TZ, OrderBookPayload.OP_STOCK, hostile));
        absenceOfStockEvent(owner);
    }

    private NBTTagCompound stockEvent(EntityPlayerMP player) {
        for (NBTTagCompound event : events(player)) {
            if (event.hasKey("stock", 10)) {
                return event.getCompoundTag("stock");
            }
        }
        return null;
    }

    private void absenceOfStockEvent(EntityPlayerMP player) {
        for (NBTTagCompound event : events(player)) {
            assertFalse(event.hasKey("stock", 10), "an invalid stock request answered");
        }
    }

    @Test
    void orderAllSkipsStockedLinesAndReportsPartialFailureWithoutFloodingChat() throws Exception {
        ItemKey key = item();
        String id = controller.orderBook()
            .put(list("Kit", 10L, key));
        assertNotNull(id);
        NetworkView view = NetworkCache.view(world, TX, TY, TZ);
        assertNotNull(view);
        String networkKey = WorldOrderHost.networkKeyOf(view);
        OrderInFlight.clear();
        OrderInFlight.reserve(networkKey, key, 10L);
        capture.clear();
        OrderBookServer.handle(owner, OrderBookPayload.order(TX, TY, TZ, id));
        OrderBookServer.tickServer();
        OrderBookServer.tickServer();
        assertEquals(0, OrderListOrders.activeJobs());
        assertFalse(owner.messages.contains("scc.msg.orderlist.ordered"));
        assertFalse(owner.messages.contains("scc.msg.orderlist.partial"));
        NBTTagCompound done = statusEvent(owner);
        assertNotNull(done);
        assertEquals("done", done.getString("kind"));
        assertEquals(0, done.getInteger("sent"));
        assertEquals(0, done.getInteger("failure"));
        assertEquals(1, done.getInteger("stocked"));

        // Extra mode ignores the reserved stock and reaches the order pipeline.
        controller.orderBook()
            .put(new OrderBook.OrderList(id, "Kit", false, Collections.singletonList(new OrderBook.Line(key, 10L))));
        OrderInFlight.reserve(networkKey, key, 10L);
        capture.clear();
        owner.messages.clear();
        OrderBookServer.handle(owner, OrderBookPayload.order(TX, TY, TZ, id));
        long deadline = System.nanoTime() + 3000000000L;
        while (OrderListOrders.activeJobs() > 0 && System.nanoTime() < deadline) {
            OrderServer.tickServer();
            OrderBookServer.tickServer();
            Thread.sleep(2L);
        }
        OrderServer.tickServer();
        OrderBookServer.tickServer();
        assertEquals(0, OrderListOrders.activeJobs());
        assertTrue(owner.messages.contains("scc.msg.orderlist.partial"));
        NBTTagCompound failed = statusEvent(owner);
        assertNotNull(failed);
        assertEquals(1, failed.getInteger("failure"));
        OrderInFlight.clear();
    }

    @Test
    void deletedListAndRevokedOrderRightNeverStartQueuedOrders() {
        ItemKey key = item();
        String id = controller.orderBook()
            .put(new OrderBook.OrderList("", "Two", true, Collections.singletonList(new OrderBook.Line(key, 1L))));
        assertNotNull(id);
        capture.clear();
        OrderBookServer.handle(owner, OrderBookPayload.order(TX, TY, TZ, id));
        OrderBookServer.handle(owner, OrderBookPayload.delete(TX, TY, TZ, id));
        OrderBookServer.tickServer();
        OrderBookServer.tickServer();
        assertEquals(0, OrderListOrders.activeJobs());
        assertFalse(owner.messages.contains("scc.msg.orderlist.ordered"));
        assertFalse(owner.messages.contains("scc.msg.orderlist.partial"));

        ControllerConfig secured = oldConfig.copy();
        secured.setSecurity(true);
        ControllerConfig.setGlobal(secured);
        String allowed = controller.orderBook()
            .put(new OrderBook.OrderList("", "Allowed", true, Collections.singletonList(new OrderBook.Line(key, 1L))));
        assertNotNull(allowed);
        capture.clear();
        stranger.messages.clear();
        stranger.actionBars.clear();
        OrderBookServer.handle(stranger, OrderBookPayload.order(TX, TY, TZ, allowed));
        OrderBookServer.handle(stranger, OrderBookPayload.preview(TX, TY, TZ, allowed, 0, 1, 5));
        OrderBookServer.handle(
            stranger,
            OrderBookPayload.clipboard(TX, TY, TZ, "Nope", "1 x " + String.valueOf(Item.getIdFromItem(key.getItem()))));
        OrderBookServer.tickServer();
        assertEquals(0, OrderListOrders.activeJobs());
        assertTrue(
            capture.messages(stranger)
                .isEmpty());
        assertTrue(stranger.actionBars.contains("scc.msg.security.denied"));
        assertEquals(
            1,
            controller.orderBook()
                .lists()
                .size());
    }

    private NBTTagCompound clipEvent(EntityPlayerMP player) {
        for (NBTTagCompound event : events(player)) {
            if (event.hasKey("clip", 10)) {
                return event.getCompoundTag("clip");
            }
        }
        return null;
    }

    private NBTTagCompound statusEvent(EntityPlayerMP player) {
        NBTTagCompound last = null;
        for (NBTTagCompound event : events(player)) {
            if (event.hasKey("status", 10)) {
                last = event.getCompoundTag("status");
            }
        }
        return last;
    }

    @Test
    void orderListRunsAtMost44PlansAtOnceAndContinuesInLaterTurns() throws Exception {
        Field currentField = RecipePreparer.class.getDeclaredField("CURRENT");
        currentField.setAccessible(true);
        @SuppressWarnings("unchecked")
        AtomicReference<RecipePreparer> current = (AtomicReference<RecipePreparer>) currentField.get(null);
        RecipePreparer old = current.get();
        RecipePreparer ready = (RecipePreparer) SecurityTestSupport.UNSAFE.allocateInstance(RecipePreparer.class);
        Field stateField = RecipePreparer.class.getDeclaredField("state");
        stateField.setAccessible(true);
        stateField.set(ready, RecipePreparer.State.READY);
        current.set(ready);
        try {
            List<OrderBook.Line> lines = new ArrayList<OrderBook.Line>();
            for (int i = 0; i < 50; i++) {
                ItemKey key = item();
                lines.add(new OrderBook.Line(key, 1L));
            }
            String id = controller.orderBook()
                .put(new OrderBook.OrderList("", "Many", false, lines));
            assertNotNull(id);
            OrderBookServer.handle(owner, OrderBookPayload.order(TX, TY, TZ, id));
            int tick = 0;
            while (OrderListOrders.inFlight() < OrderListOrders.MAX_IN_FLIGHT_PER_LIST && tick < 30) {
                OrderBookServer.tickServer();
                tick++;
                assertTrue(
                    OrderListOrders.inFlight() <= OrderListOrders.MAX_IN_FLIGHT_PER_LIST,
                    "more than 44 plans in flight on tick " + tick);
            }
            assertEquals(
                OrderListOrders.MAX_IN_FLIGHT_PER_LIST,
                OrderListOrders.inFlight(),
                "44 plans should fill the terminal before the 50 lines are done");
            assertTrue(OrderListOrders.activeJobs() > 0, "the waiting lines must still have a job");

            long deadline = System.nanoTime() + 5000000000L;
            while (OrderListOrders.activeJobs() > 0 && System.nanoTime() < deadline) {
                OrderServer.tickServer();
                OrderBookServer.tickServer();
                Thread.sleep(1L);
            }
            OrderServer.tickServer();
            OrderBookServer.tickServer();
            assertEquals(0, OrderListOrders.activeJobs());
            NBTTagCompound status = statusEvent(owner);
            assertNotNull(status);
            assertEquals("done", status.getString("kind"));
            assertEquals(0, status.getInteger("sent"), "the fake recipe source cannot build the lines");
            assertEquals(50, status.getInteger("failure"));
            assertTrue(owner.messages.contains("scc.msg.orderlist.partial"));
        } finally {
            current.set(old);
            OrderServer.serverStopping();
            OrderBookServer.serverStarted();
        }
    }

    @Test
    void fullListBookRejectsNewListsWithTheOriginalText() {
        ItemKey key = item();
        for (int i = 0; i < OrderBook.MAX_LISTS; i++) {
            OrderBookServer.handle(owner, OrderBookPayload.save(TX, TY, TZ, list("L" + i, 1L, key)));
        }
        assertEquals(
            OrderBook.MAX_LISTS,
            controller.orderBook()
                .lists()
                .size());
        OrderBookServer.handle(owner, OrderBookPayload.save(TX, TY, TZ, list("Too many", 1L, key)));
        assertEquals(
            OrderBook.MAX_LISTS,
            controller.orderBook()
                .lists()
                .size());
        assertTrue(owner.messages.contains("scc.msg.orderlist.full"));
    }
}
