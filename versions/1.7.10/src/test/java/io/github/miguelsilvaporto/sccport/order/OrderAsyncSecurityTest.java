package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.network.NetHandlerPlayServer;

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
import io.github.miguelsilvaporto.sccport.craft.RecipePreparer;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakePlayer;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakeWorld;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.ContainerTerminal;

/** An order whose planning finishes on a worker thread rechecks Order before delivering. */
class OrderAsyncSecurityTest {

    private static final UUID OWNER = UUID.fromString("80000000-0000-0000-0000-000000000001");
    private static final UUID STRANGER = UUID.fromString("80000000-0000-0000-0000-000000000002");

    private static final class CaptureNetwork extends SimpleNetworkWrapper {

        List<IMessage> sent = new ArrayList<IMessage>();

        private CaptureNetwork() {
            super("scc_order_rights_test");
        }

        @Override
        public void sendTo(IMessage message, EntityPlayerMP player) {
            sent.add(message);
        }

        @Override
        public void sendToAll(IMessage message) {}
    }

    private ControllerConfig oldConfig;
    private RecipePreparer oldPreparer;
    private SimpleNetworkWrapper oldChannel;
    private CaptureNetwork capture;
    private FakeWorld world;
    private FakePlayer stranger;
    private TileEntityCalculatorController controller;
    private OrderRequestMessage message;

    @BeforeEach
    void setUp() throws Exception {
        oldConfig = ControllerConfig.get();
        ControllerConfig config = oldConfig.copy();
        config.setSecurity(true);
        ControllerConfig.setGlobal(config);
        NetworkCache.clear();
        OrderServer.serverStopping();
        Field currentField = RecipePreparer.class.getDeclaredField("CURRENT");
        currentField.setAccessible(true);
        @SuppressWarnings("unchecked")
        AtomicReference<RecipePreparer> current = (AtomicReference<RecipePreparer>) currentField.get(null);
        oldPreparer = current.get();
        RecipePreparer fake = (RecipePreparer) SecurityTestSupport.UNSAFE.allocateInstance(RecipePreparer.class);
        Field state = RecipePreparer.class.getDeclaredField("state");
        state.setAccessible(true);
        state.set(fake, RecipePreparer.State.READY);
        current.set(fake);

        Field channelField = OrderNetwork.class.getDeclaredField("channel");
        channelField.setAccessible(true);
        oldChannel = (SimpleNetworkWrapper) channelField.get(null);
        capture = (CaptureNetwork) SecurityTestSupport.UNSAFE.allocateInstance(CaptureNetwork.class);
        capture.sent = new ArrayList<IMessage>();
        channelField.set(null, capture);

        world = FakeWorld.create();
        controller = new TileEntityCalculatorController();
        controller.setOwner(OWNER, "Owner");
        world.put(0, 64, 0, new BlockCalculatorController(), 0, controller);
        world.put(1, 64, 0, new BlockCable(), BlockCable.META_CABLE, new TileEntityCable(true));
        world.put(2, 64, 0, new BlockStorageTerminal(), 0, new TileEntityStorageTerminal());
        controller.trust(STRANGER, "Stranger", SccSecurity.Right.ORDER.bit());
        stranger = FakePlayer.create(world, "Stranger", STRANGER.toString(), false)
            .at(2.5D, 65.0D, 0.5D);
        stranger.playerNetServerHandler = (NetHandlerPlayServer) SecurityTestSupport.UNSAFE
            .allocateInstance(NetHandlerPlayServer.class);
        ContainerTerminal container = new ContainerTerminal(stranger, world, 2, 64, 0, true);
        stranger.openContainer = container;
        NetworkCache.clear();
        NetworkView view = NetworkCache.view(world, 2, 64, 0);
        assertNotNull(view);
        view.keepFresh(stranger);
        if (view.isDiscovering()) {
            assertTrue(view.readMissing(), "the test network did not finish discovery");
        }
        Item item = OrderTestSupport.registeredItem();
        message = new OrderRequestMessage(2, 64, 0, OrderTestSupport.stack(item, 1), 1);
    }

    @AfterEach
    void tearDown() throws Exception {
        OrderServer.serverStopping();
        ControllerConfig.setGlobal(oldConfig);
        NetworkCache.clear();
        Field channelField = OrderNetwork.class.getDeclaredField("channel");
        channelField.setAccessible(true);
        channelField.set(null, oldChannel);
        Field currentField = RecipePreparer.class.getDeclaredField("CURRENT");
        currentField.setAccessible(true);
        @SuppressWarnings("unchecked")
        AtomicReference<RecipePreparer> current = (AtomicReference<RecipePreparer>) currentField.get(null);
        current.set(oldPreparer);
    }

    private OrderWorker waitForOrderCompletion() throws Exception {
        Field workerField = OrderServer.class.getDeclaredField("worker");
        workerField.setAccessible(true);
        OrderWorker worker = (OrderWorker) workerField.get(null);
        assertNotNull(worker, "order request did not reach the worker");
        long deadline = System.nanoTime() + 5000000000L;
        while (worker.pendingCompletions() == 0 && System.nanoTime() < deadline) {
            Thread.sleep(2L);
        }
        assertTrue(worker.pendingCompletions() > 0, "order planning did not finish in time");
        return worker;
    }

    @Test
    void revokingOrderWhilePlanningStopsTheDelayedResult() throws Exception {
        OrderServer.handleOrderRequest(stranger, message);
        waitForOrderCompletion();
        controller.untrust(STRANGER);
        OrderServer.tickServer();
        assertTrue(capture.sent.isEmpty(), "a revoked order still sent its delayed result");

        controller.trust(STRANGER, "Stranger", SccSecurity.Right.ORDER.bit());
        OrderServer.handleOrderRequest(stranger, message);
        waitForOrderCompletion();
        OrderServer.tickServer();
        assertFalse(capture.sent.isEmpty(), "a trusted order did not send its result");
    }
}
