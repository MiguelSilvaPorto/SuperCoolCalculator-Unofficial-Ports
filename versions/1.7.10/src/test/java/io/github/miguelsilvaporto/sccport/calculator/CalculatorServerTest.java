package io.github.miguelsilvaporto.sccport.calculator;

import static io.github.miguelsilvaporto.sccport.calculator.CalculatorTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.network.NetHandlerPlayServer;

import org.apache.logging.log4j.LogManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.craft.RecipePreparer;
import io.github.miguelsilvaporto.sccport.order.OrderKeys;
import io.github.miguelsilvaporto.sccport.order.OrderWire;
import io.github.miguelsilvaporto.sccport.order.OrderWorker;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakePlayer;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakeWorld;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Server handling of calculator requests works offline, without any storage network or terminal. */
class CalculatorServerTest {

    private static final UUID PLAYER_ID = UUID.fromString("80000000-0000-0000-0000-000000000101");

    private static final class CaptureNetwork extends SimpleNetworkWrapper {

        List<IMessage> sent = new ArrayList<IMessage>();

        private CaptureNetwork() {
            super("scc_calculator_test");
        }

        @Override
        public void sendTo(IMessage message, EntityPlayerMP player) {
            sent.add(message);
        }

        @Override
        public void sendToAll(IMessage message) {}
    }

    @TempDir
    File tempDir;

    private RecipePreparer oldPreparer;
    private SimpleNetworkWrapper oldChannel;
    private SimpleNetworkWrapper oldProgressNetwork;
    private CaptureNetwork capture;
    private FakeWorld world;
    private FakePlayer player;
    private RecipePreparer prepared;

    @BeforeEach
    void setUp() throws Exception {
        CalculatorServer.serverStarted();
        oldPreparer = currentPreparer();
        setCurrentPreparer(null);
        Field channelField = CalculatorNetwork.class.getDeclaredField("channel");
        channelField.setAccessible(true);
        oldChannel = (SimpleNetworkWrapper) channelField.get(null);
        capture = (CaptureNetwork) SecurityTestSupport.UNSAFE.allocateInstance(CaptureNetwork.class);
        capture.sent = new ArrayList<IMessage>();
        channelField.set(null, capture);
        Field networkField = SccPort.class.getField("network");
        oldProgressNetwork = (SimpleNetworkWrapper) networkField.get(null);
        networkField.set(null, capture);
        world = FakeWorld.create();
        player = FakePlayer.create(world, "Calc", PLAYER_ID.toString(), false);
        player.playerNetServerHandler = (NetHandlerPlayServer) SecurityTestSupport.UNSAFE
            .allocateInstance(NetHandlerPlayServer.class);
    }

    @AfterEach
    void tearDown() throws Exception {
        CalculatorServer.serverStopping();
        if (prepared != null) {
            prepared.stop();
        }
        setCurrentPreparer(oldPreparer);
        Field channelField = CalculatorNetwork.class.getDeclaredField("channel");
        channelField.setAccessible(true);
        channelField.set(null, oldChannel);
        Field networkField = SccPort.class.getField("network");
        networkField.set(null, oldProgressNetwork);
    }

    private static AtomicReference<RecipePreparer> currentField() throws Exception {
        Field field = RecipePreparer.class.getDeclaredField("CURRENT");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        AtomicReference<RecipePreparer> current = (AtomicReference<RecipePreparer>) field.get(null);
        return current;
    }

    private static RecipePreparer currentPreparer() throws Exception {
        return currentField().get();
    }

    private static void setCurrentPreparer(RecipePreparer preparer) throws Exception {
        currentField().set(preparer);
    }

    private static RecipePreparer fakePreparer(RecipePreparer.State state) throws Exception {
        RecipePreparer fake = (RecipePreparer) SecurityTestSupport.UNSAFE.allocateInstance(RecipePreparer.class);
        Field field = RecipePreparer.class.getDeclaredField("state");
        field.setAccessible(true);
        field.set(fake, state);
        return fake;
    }

    private RecipePreparer readyPreparer(Item base, Item out) throws Exception {
        Class<?> inputType = Class.forName("io.github.miguelsilvaporto.sccport.craft.RecipePreparer$RecipeInput");
        Class<?> oreEntriesType = Class.forName("io.github.miguelsilvaporto.sccport.craft.OreEntries");
        Method none = oreEntriesType.getDeclaredMethod("none");
        none.setAccessible(true);
        final Object noOres = none.invoke(null);
        final List<IRecipe> recipes = new ArrayList<IRecipe>();
        recipes.add(new ShapedRecipes(1, 1, new ItemStack[] { stack(base, 1) }, stack(out, 1)));
        Object input = Proxy.newProxyInstance(
            CalculatorServerTest.class.getClassLoader(),
            new Class<?>[] { inputType },
            (proxy, method, args) -> {
                if ("recipes".equals(method.getName())) {
                    return recipes;
                }
                if ("ores".equals(method.getName())) {
                    return noOres;
                }
                if ("toString".equals(method.getName())) {
                    return "CalculatorServerTestInput";
                }
                if ("hashCode".equals(method.getName())) {
                    return Integer.valueOf(System.identityHashCode(proxy));
                }
                if ("equals".equals(method.getName())) {
                    return Boolean.valueOf(proxy == args[0]);
                }
                return null;
            });
        Class<?> namesType = Class.forName("io.github.miguelsilvaporto.sccport.craft.ItemNames");
        Method registry = namesType.getDeclaredMethod("registry");
        registry.setAccessible(true);
        Object names = registry.invoke(null);
        Constructor<RecipePreparer> constructor = RecipePreparer.class.getDeclaredConstructor(
            inputType,
            File.class,
            namesType,
            org.apache.logging.log4j.Logger.class,
            int.class,
            int.class);
        constructor.setAccessible(true);
        RecipePreparer preparer = constructor.newInstance(
            input,
            new File(tempDir, "calculator-server.cache"),
            names,
            LogManager.getLogger("scc_calculator_test"),
            0,
            20);
        preparer.start();
        long deadline = System.nanoTime() + 5000000000L;
        while (preparer.getState() == RecipePreparer.State.PREPARING && System.nanoTime() < deadline) {
            preparer.tick(RecipePreparer.DEFAULT_BUDGET_NANOS);
            Thread.sleep(1L);
        }
        assertTrue(preparer.isReady(), "test preparer did not become ready: " + preparer.getNotReadyReason());
        prepared = preparer;
        return preparer;
    }

    private static OrderWorker waitForWorker() throws Exception {
        Field field = CalculatorServer.class.getDeclaredField("worker");
        field.setAccessible(true);
        OrderWorker worker = (OrderWorker) field.get(null);
        assertNotNull(worker, "request did not reach the worker");
        long deadline = System.nanoTime() + 5000000000L;
        while (worker.pendingCompletions() == 0 && System.nanoTime() < deadline) {
            Thread.sleep(2L);
        }
        assertTrue(worker.pendingCompletions() > 0, "planning did not finish in time");
        return worker;
    }

    private static List<CalculatorAnswerMessage> answers(CaptureNetwork capture) {
        List<CalculatorAnswerMessage> answers = new ArrayList<CalculatorAnswerMessage>();
        for (IMessage message : capture.sent) {
            if (message instanceof CalculatorAnswerMessage) {
                answers.add((CalculatorAnswerMessage) message);
            }
        }
        return answers;
    }

    private static CalculatorAnswerData decode(CalculatorAnswerMessage message) {
        return CalculatorCodec.decode(message.getData(), OrderWire.REGISTRY);
    }

    @Test
    void offlineAndInvalidRequestsAreIgnoredWithoutAnswering() throws Exception {
        Item out = CalculatorTestSupport.registeredItem();
        CalculatorRequestMessage valid = CalculatorRequestMessage.forItem(1, stack(out, 1), 3);
        assertTrue(valid.isValid());

        CalculatorServer.handleRequest(null, valid);
        CalculatorServer.handleRequest(player, new CalculatorRequestMessage());
        player.playerNetServerHandler = null;
        CalculatorServer.handleRequest(player, valid);
        CalculatorServer.enqueueRequest(player, valid);
        CalculatorServer.tickServer();
        assertTrue(capture.sent.isEmpty(), "offline or invalid requests must not answer");
    }

    @Test
    void notReadyRequestAnswersWithThePreparationStateAndDoesNotStartPlanning() throws Exception {
        setCurrentPreparer(fakePreparer(RecipePreparer.State.PREPARING));
        Item out = CalculatorTestSupport.registeredItem();
        CalculatorServer.enqueueRequest(player, CalculatorRequestMessage.forItem(11, stack(out, 1), 7));
        CalculatorServer.tickServer();

        List<CalculatorAnswerMessage> sent = answers(capture);
        assertEquals(1, sent.size());
        CalculatorAnswerData data = decode(sent.get(0));
        assertEquals(CalculatorAnswerData.Kind.NOT_READY, data.getKind());
        assertEquals(11, data.getNonce());
        assertEquals(7L, data.getAmount());
        assertEquals(ItemKey.of(stack(out, 1)), data.getTarget());
        assertEquals(OrderKeys.STATE_PREPARING, data.getReasonKey());
        Field worker = CalculatorServer.class.getDeclaredField("worker");
        worker.setAccessible(true);
        assertNull(worker.get(null), "a not ready request must not start the planner worker");
    }

    @Test
    void excessiveRequestsAreAnswerBusyAndTheLimitResetsOnServerStart() throws Exception {
        setCurrentPreparer(fakePreparer(RecipePreparer.State.NOT_STARTED));
        Item out = CalculatorTestSupport.registeredItem();
        for (int i = 0; i < CalculatorLimits.REQUESTS_PER_WINDOW; i++) {
            CalculatorServer.handleRequest(player, CalculatorRequestMessage.forItem(100 + i, stack(out, 1), 1));
        }
        assertEquals(CalculatorLimits.REQUESTS_PER_WINDOW, answers(capture).size());
        CalculatorServer.handleRequest(player, CalculatorRequestMessage.forItem(999, stack(out, 1), 1));
        List<CalculatorAnswerMessage> sent = answers(capture);
        assertEquals(CalculatorLimits.REQUESTS_PER_WINDOW + 1, sent.size());
        CalculatorAnswerData busy = decode(sent.get(sent.size() - 1));
        assertEquals(CalculatorAnswerData.Kind.BUSY, busy.getKind());
        assertEquals(999, busy.getNonce());

        CalculatorServer.serverStarted();
        capture.sent.clear();
        CalculatorServer.handleRequest(player, CalculatorRequestMessage.forItem(1000, stack(out, 1), 1));
        assertEquals(1, answers(capture).size(), "server start clears the request window");
    }

    @Test
    void readyRequestPlansOnAWorkerAndAnswersOnTheServerTick() throws Exception {
        Item base = CalculatorTestSupport.registeredItem();
        Item out = CalculatorTestSupport.registeredItem();
        setCurrentPreparer(readyPreparer(base, out));
        CalculatorServer.handleRequest(player, CalculatorRequestMessage.forItem(21, stack(out, 1), 3));
        waitForWorker();
        assertTrue(capture.sent.isEmpty(), "the answer must wait until the server tick drains completions");
        CalculatorServer.tickServer();

        List<CalculatorAnswerMessage> sent = answers(capture);
        assertEquals(1, sent.size());
        CalculatorAnswerData data = decode(sent.get(0));
        assertEquals(CalculatorAnswerData.Kind.RESULT, data.getKind());
        assertEquals(21, data.getNonce());
        assertEquals(ItemKey.of(stack(out, 1)), data.getTarget());
        assertEquals(3L, data.getAmount());
        assertEquals(
            1,
            data.getSteps()
                .size());
        assertEquals(
            3L,
            data.getSteps()
                .get(0)
                .getCrafts());
        assertEquals(
            1,
            data.getBaseResources()
                .size());
        assertEquals(
            ItemKey.of(stack(base, 1)),
            data.getBaseResources()
                .get(0)
                .getItem());
        assertEquals(
            3L,
            data.getBaseResources()
                .get(0)
                .getAmount());
        assertNotNull(data.getRoot());
        assertNotNull(
            data.getRoot()
                .getChildren());
    }

    @Test
    void analysisRefreshAnswersWithRecipeProgressWithoutAStorageNetwork() throws Exception {
        Item base = CalculatorTestSupport.registeredItem();
        Item out = CalculatorTestSupport.registeredItem();
        setCurrentPreparer(readyPreparer(base, out));
        CalculatorServer.enqueueAction(player, CalculatorActionMessage.of(CalculatorActionMessage.OP_ANALYSIS_REFRESH));
        CalculatorServer.tickServer();
        assertEquals(1, capture.sent.size());
        assertTrue(capture.sent.get(0) instanceof io.github.miguelsilvaporto.sccport.craft.RecipeProgressMessage);
        io.github.miguelsilvaporto.sccport.craft.RecipeProgress progress = ((io.github.miguelsilvaporto.sccport.craft.RecipeProgressMessage) capture.sent
            .get(0)).progress();
        assertEquals(io.github.miguelsilvaporto.sccport.craft.RecipeProgress.DONE, progress.state);
        assertTrue(answers(capture).isEmpty());
    }
}
