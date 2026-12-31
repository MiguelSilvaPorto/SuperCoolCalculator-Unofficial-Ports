package io.github.miguelsilvaporto.sccport.order;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import net.minecraft.block.BlockChest;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.play.server.S2FPacketSetSlot;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;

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
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeCache;
import io.github.miguelsilvaporto.sccport.craft.RecipePreparer;
import io.github.miguelsilvaporto.sccport.crafter.BlockCalculationCrafter;
import io.github.miguelsilvaporto.sccport.crafter.TileEntityCalculationCrafter;
import io.github.miguelsilvaporto.sccport.jobs.JobActivity;
import io.github.miguelsilvaporto.sccport.jobs.JobEndLog;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakePlayer;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakeWorld;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.ContainerTerminal;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Headless real-class world for order queue tests: terminal, chest, network and a fake recipe cache. */
final class OrderQueueTestSupport {

    private static final UUID OWNER = UUID.fromString("80000000-0000-0000-0000-000000000042");

    static final class CaptureNetwork extends SimpleNetworkWrapper {

        List<IMessage> sent = new ArrayList<IMessage>();

        private CaptureNetwork() {
            super("scc_queue_test");
        }

        @Override
        public void sendTo(IMessage message, EntityPlayerMP player) {
            sent.add(message);
        }

        @Override
        public void sendToAll(IMessage message) {}
    }

    final FakeWorld world = FakeWorld.create();
    final TileEntityChest chest = new TileEntityChest();
    final TileEntityCalculatorController controller = new TileEntityCalculatorController();
    final Item log;
    final Item planks;
    final Item chestItem;
    final Item table;
    final Item stick;
    final Map<ItemKey, List<CraftRecipe>> recipes = new LinkedHashMap<ItemKey, List<CraftRecipe>>();
    FakePlayer player;
    ContainerTerminal container;
    CaptureNetwork capture;
    private RecipePreparer oldPreparer;
    private SimpleNetworkWrapper oldChannel;
    private ControllerConfig oldConfig;
    private Field currentField;
    private Field channelField;
    private Field workerField;

    OrderQueueTestSupport() throws Exception {
        log = OrderTestSupport.registeredItem();
        planks = OrderTestSupport.registeredItem();
        chestItem = OrderTestSupport.registeredItem();
        table = OrderTestSupport.registeredItem();
        stick = OrderTestSupport.registeredItem();
        CraftRecipe plankRecipe = CraftRecipe
            .of(OrderTestSupport.stack(planks, 4), Ingredient.of(OrderTestSupport.stack(log, 1)));
        List<Ingredient> chestInputs = new ArrayList<Ingredient>();
        for (int i = 0; i < 8; i++) {
            chestInputs.add(Ingredient.of(OrderTestSupport.stack(planks, 1)));
        }
        CraftRecipe chestRecipe = CraftRecipe.of(OrderTestSupport.stack(chestItem, 1), chestInputs);
        List<Ingredient> tableInputs = new ArrayList<Ingredient>();
        for (int i = 0; i < 4; i++) {
            tableInputs.add(Ingredient.of(OrderTestSupport.stack(planks, 1)));
        }
        CraftRecipe tableRecipe = CraftRecipe.of(OrderTestSupport.stack(table, 1), tableInputs);
        CraftRecipe stickRecipe = CraftRecipe.of(
            OrderTestSupport.stack(stick, 4),
            Ingredient.of(OrderTestSupport.stack(planks, 1)),
            Ingredient.of(OrderTestSupport.stack(planks, 1)));
        recipes.put(ItemKey.of(OrderTestSupport.stack(planks, 1)), Collections.singletonList(plankRecipe));
        recipes.put(ItemKey.of(OrderTestSupport.stack(chestItem, 1)), Collections.singletonList(chestRecipe));
        recipes.put(ItemKey.of(OrderTestSupport.stack(table, 1)), Collections.singletonList(tableRecipe));
        recipes.put(ItemKey.of(OrderTestSupport.stack(stick, 1)), Collections.singletonList(stickRecipe));
    }

    static void set(Object target, String name, Object value) throws Exception {
        Field field = target.getClass()
            .getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static RecipePreparer fakePreparer(Map<ItemKey, List<CraftRecipe>> index) throws Exception {
        Constructor<RecipeCache> ctor = RecipeCache.class.getDeclaredConstructor(
            Map.class,
            Class.forName("io.github.miguelsilvaporto.sccport.craft.RecipeAnalysis"),
            byte[].class,
            int.class,
            int.class,
            int.class,
            int.class,
            int.class,
            Map.class,
            Throwable.class,
            String.class);
        ctor.setAccessible(true);
        RecipeCache cache = ctor.newInstance(
            index,
            null,
            null,
            Integer.valueOf(index.size()),
            Integer.valueOf(index.size()),
            Integer.valueOf(0),
            Integer.valueOf(0),
            Integer.valueOf(0),
            new HashMap<String, Integer>(),
            null,
            "");
        RecipePreparer preparer = (RecipePreparer) SecurityTestSupport.UNSAFE.allocateInstance(RecipePreparer.class);
        set(preparer, "state", RecipePreparer.State.READY);
        set(preparer, "cache", cache);
        return preparer;
    }

    OrderQueueTestSupport start() throws Exception {
        oldConfig = ControllerConfig.get();
        oldConfig = oldConfig.copy();
        currentField = RecipePreparer.class.getDeclaredField("CURRENT");
        currentField.setAccessible(true);
        @SuppressWarnings("unchecked")
        AtomicReference<RecipePreparer> current = (AtomicReference<RecipePreparer>) currentField.get(null);
        oldPreparer = current.get();
        current.set(fakePreparer(recipes));
        channelField = OrderNetwork.class.getDeclaredField("channel");
        channelField.setAccessible(true);
        oldChannel = (SimpleNetworkWrapper) channelField.get(null);
        capture = (CaptureNetwork) SecurityTestSupport.UNSAFE.allocateInstance(CaptureNetwork.class);
        capture.sent = new ArrayList<IMessage>();
        channelField.set(null, capture);
        workerField = OrderServer.class.getDeclaredField("worker");
        workerField.setAccessible(true);
        OrderServer.serverStopping();
        NetworkCache.clear();
        JobEndLog.clear();
        JobActivity.clear();

        Field storageField = World.class.getDeclaredField("perWorldStorage");
        storageField.setAccessible(true);
        SecurityTestSupport.UNSAFE.putObject(
            world,
            SecurityTestSupport.UNSAFE.objectFieldOffset(storageField),
            new MapStorage(null));
        world.put(2, 64, 0, new BlockStorageTerminal(), 0, new TileEntityStorageTerminal());
        world.put(1, 64, 0, new BlockCable(), BlockCable.META_CABLE, new TileEntityCable(true));
        world.put(0, 64, 0, new BlockStorageConnector(), 4, new TileEntityStorageConnector(4));
        world.put(1, 64, 1, new BlockCalculationCrafter(SccTier.BASIC), 0, new TileEntityCalculationCrafter(SccTier.BASIC));
        set(controller, "online", Boolean.TRUE);
        world.put(1, 64, -1, new BlockCalculatorController(), 0, controller);
        world.put(-1, 64, 0, new BlockChest(0) {}, 0, chest);
        setSlots(log, 256);
        player = FakePlayer.create(world, "Robot", OWNER.toString(), false)
            .at(2.5D, 65.0D, 0.5D);
        player.playerNetServerHandler = (NetHandlerPlayServer) SecurityTestSupport.UNSAFE
            .allocateInstance(NetHandlerPlayServer.class);
        container = new ContainerTerminal(player, world, 2, 64, 0, true);
        player.openContainer = container;
        NetworkCache.clear();
        NetworkView view = NetworkCache.view(world, 2, 64, 0);
        view.keepFresh(player);
        if (view.isDiscovering()) {
            if (!view.readMissing()) {
                throw new IllegalStateException("network did not finish discovery");
            }
        }
        return this;
    }

    void close() throws Exception {
        OrderServer.serverStopping();
        if (currentField != null) {
            @SuppressWarnings("unchecked")
            AtomicReference<RecipePreparer> current = (AtomicReference<RecipePreparer>) currentField.get(null);
            current.set(oldPreparer);
        }
        if (channelField != null) {
            channelField.set(null, oldChannel);
        }
        if (oldConfig != null) {
            ControllerConfig.setGlobal(oldConfig);
        }
        NetworkCache.clear();
        JobEndLog.clear();
        JobActivity.clear();
    }

    void setSlots(Item item, int count) {
        for (int i = 0; i < 27; i++) {
            chest.setInventorySlotContents(i, null);
        }
        int left = count;
        int slot = 0;
        while (left > 0 && slot < 27) {
            int size = Math.min(64, left);
            chest.setInventorySlotContents(slot, new ItemStack(item, size));
            left -= size;
            slot++;
        }
    }

    NetworkView view() {
        NetworkView view = NetworkCache.view(world, 2, 64, 0);
        if (view != null) {
            view.keepFresh(player);
        }
        return view;
    }

    ItemKey key(Item item) {
        return ItemKey.of(new ItemStack(item, 1));
    }

    io.github.miguelsilvaporto.sccport.craft.RecipeSource source() {
        final Map<ItemKey, List<CraftRecipe>> index = recipes;
        return new io.github.miguelsilvaporto.sccport.craft.RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey key) {
                List<CraftRecipe> found = index.get(key);
                return found == null ? Collections.<CraftRecipe>emptyList() : found;
            }
        };
    }

    long count(Item item) {
        return view().count(key(item));
    }

    TileEntityCalculationCrafter crafter() {
        TileEntity tile = world.getTileEntity(1, 64, 1);
        return tile instanceof TileEntityCalculationCrafter ? (TileEntityCalculationCrafter) tile : null;
    }

    void placeCrafter(SccTier tier) {
        world.put(
            1,
            64,
            1,
            new BlockCalculationCrafter(tier),
            0,
            new TileEntityCalculationCrafter(tier));
    }

    void breakCrafter() {
        net.minecraft.block.Block block = world.getBlock(1, 64, 1);
        if (block instanceof BlockCalculationCrafter) {
            block.breakBlock(world, 1, 64, 1, block, world.getBlockMetadata(1, 64, 1));
        }
        world.remove(1, 64, 1);
    }

    void setOnline(boolean value) throws Exception {
        set(controller, "online", Boolean.valueOf(value));
    }

    void invalidate() {
        NetworkCache.invalidate(world);
    }

    void requestOrder(Item item, int amount) throws Exception {
        OrderRequestMessage message = new OrderRequestMessage(2, 64, 0, new ItemStack(item, 1), amount);
        OrderServer.handleOrderRequest(player, message);
        OrderWorker worker = (OrderWorker) workerField.get(null);
        long deadline = System.nanoTime() + 5_000_000_000L;
        while (worker != null && worker.pendingCompletions() == 0 && System.nanoTime() < deadline) {
            Thread.sleep(2L);
        }
        OrderServer.tickServer();
    }

    OrderResultData lastResult() {
        for (int i = capture.sent.size() - 1; i >= 0; i--) {
            IMessage message = capture.sent.get(i);
            if (message instanceof OrderResultMessage) {
                return OrderResultCodec.decode(((OrderResultMessage) message).getData(), OrderWire.REGISTRY);
            }
        }
        return null;
    }

    void tickCrafter(int ticks) {
        TileEntityCalculationCrafter tile = crafter();
        if (tile == null) {
            return;
        }
        for (int i = 0; i < ticks && tile.isBusy(); i++) {
            world.time++;
            tile.updateEntity();
        }
    }

    void tickWorld(int ticks) {
        for (int i = 0; i < ticks; i++) {
            world.time++;
            OrderQueue.tickWorld(world);
            tickCrafter(1);
            OrderServer.tickServer();
        }
    }
}
