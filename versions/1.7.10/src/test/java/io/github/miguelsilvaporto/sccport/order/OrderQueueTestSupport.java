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

import net.minecraft.block.Block;
import net.minecraft.block.BlockChest;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.tileentity.TileEntity;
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
import io.github.miguelsilvaporto.sccport.processing.BlockProcessingCalculator;
import io.github.miguelsilvaporto.sccport.processing.InventoryMachineTarget;
import io.github.miguelsilvaporto.sccport.processing.MachineTarget;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrders;
import io.github.miguelsilvaporto.sccport.processing.TileEntityProcessingCalculator;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakePlayer;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakeWorld;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.ContainerTerminal;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Headless real-class world for order queue tests: terminal, chest, network and a fake recipe cache. */
public final class OrderQueueTestSupport {

    private static final UUID OWNER = UUID.fromString("80000000-0000-0000-0000-000000000042");
    static final String MACHINE_TYPE = "scc_queue_test:machine";

    static {
        try {
            TileEntity.addMapping(TileEntityCalculationCrafter.class, "scc_queue_test_crafter");
        } catch (IllegalArgumentException alreadyMapped) {
            // Another test registered the mapping first.
        }
    }

    public static final class CaptureNetwork extends SimpleNetworkWrapper {

        public List<IMessage> sent = new ArrayList<IMessage>();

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

    public final FakeWorld world = FakeWorld.create();
    public final TileEntityChest chest = new TileEntityChest();
    public final TileEntityCalculatorController controller = new TileEntityCalculatorController();
    public final Item log;
    public final Item planks;
    public final Item chestItem;
    public final Item table;
    public final Item stick;
    Item machineInput;
    Item machineOutput;
    int machineOutputCount;
    TestMachineTile machineTile;
    TestProcessingCalculator machineCalculator;
    final List<int[]> crafterSites = new ArrayList<int[]>();
    final Map<ItemKey, List<CraftRecipe>> recipes = new LinkedHashMap<ItemKey, List<CraftRecipe>>();
    public FakePlayer player;
    public ContainerTerminal container;
    public CaptureNetwork capture;
    private RecipePreparer oldPreparer;
    private SimpleNetworkWrapper oldChannel;
    private ControllerConfig oldConfig;
    private Field currentField;
    private Field channelField;
    private Field workerField;

    public OrderQueueTestSupport() throws Exception {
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

    void addMachineRecipe(Item input, Item output, int outputCount) {
        this.machineInput = input;
        this.machineOutput = output;
        this.machineOutputCount = outputCount;
        CraftRecipe recipe = CraftRecipe.machine(
            OrderTestSupport.stack(output, outputCount),
            MACHINE_TYPE,
            Collections.<Ingredient>emptyList(),
            Collections.singletonList(Ingredient.of(OrderTestSupport.stack(input, 1))));
        recipes.put(ItemKey.of(OrderTestSupport.stack(output, 1)), Collections.singletonList(recipe));
    }

    void installMachine() {
        if (machineInput == null || machineOutput == null) {
            throw new IllegalStateException("addMachineRecipe first");
        }
        machineTile = new TestMachineTile(machineInput, machineOutput, machineOutputCount);
        MachineTarget target = new InventoryMachineTarget(
            machineTile,
            "scc_queue_test:machine:1",
            MACHINE_TYPE,
            machineTile,
            new int[] { 0 },
            new int[0],
            new int[] { 1 });
        world.put(1, 64, 3, new Block(Material.iron) {}, 0, machineTile);
        machineCalculator = new TestProcessingCalculator(target);
        world.put(1, 64, 2, new BlockProcessingCalculator(SccTier.BASIC), 0, machineCalculator);
        invalidate();
    }

    public OrderQueueTestSupport start() throws Exception {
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
        SecurityTestSupport.UNSAFE
            .putObject(world, SecurityTestSupport.UNSAFE.objectFieldOffset(storageField), new MapStorage(null));
        world.put(2, 64, 0, new BlockStorageTerminal(), 0, new TileEntityStorageTerminal());
        world.put(1, 64, 0, new BlockCable(), BlockCable.META_CABLE, new TileEntityCable(true));
        world.put(0, 64, 0, new BlockStorageConnector(), 4, new TileEntityStorageConnector(4));
        world.put(
            1,
            64,
            1,
            new BlockCalculationCrafter(SccTier.BASIC),
            0,
            new TileEntityCalculationCrafter(SccTier.BASIC));
        crafterSites.clear();
        crafterSites.add(new int[] { 1, 1 });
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

    public void close() throws Exception {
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

    public void setSlots(Item item, int count) {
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

    public NetworkView view() {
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

    public long count(Item item) {
        return view().count(key(item));
    }

    TileEntityCalculationCrafter crafter() {
        TileEntity tile = world.getTileEntity(1, 64, 1);
        return tile instanceof TileEntityCalculationCrafter ? (TileEntityCalculationCrafter) tile : null;
    }

    void placeCrafter(SccTier tier) {
        placeCrafterAt(1, 1, tier);
    }

    void placeCrafterAt(int x, int z, SccTier tier) {
        world.put(x, 64, z, new BlockCalculationCrafter(tier), 0, new TileEntityCalculationCrafter(tier));
        for (int[] site : crafterSites) {
            if (site[0] == x && site[1] == z) {
                return;
            }
        }
        crafterSites.add(new int[] { x, z });
    }

    void breakCrafter() {
        breakCrafterAt(1, 1);
    }

    void breakCrafterAt(int x, int z) {
        Block block = world.getBlock(x, 64, z);
        if (block instanceof BlockCalculationCrafter) {
            block.breakBlock(world, x, 64, z, block, world.getBlockMetadata(x, 64, z));
        }
        world.remove(x, 64, z);
    }

    List<TileEntityCalculationCrafter> crafters() {
        List<TileEntityCalculationCrafter> result = new ArrayList<TileEntityCalculationCrafter>();
        for (int[] site : crafterSites) {
            TileEntity tile = world.getTileEntity(site[0], 64, site[1]);
            if (tile instanceof TileEntityCalculationCrafter) {
                result.add((TileEntityCalculationCrafter) tile);
            }
        }
        return result;
    }

    void setOnline(boolean value) throws Exception {
        set(controller, "online", Boolean.valueOf(value));
    }

    public void invalidate() {
        NetworkCache.invalidate(world);
    }

    public void requestOrder(Item item, int amount) throws Exception {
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

    /** Lets one asynchronous standing-order plan finish and drains its completion on the server thread. */
    void drainStanding() throws Exception {
        OrderWorker worker = (OrderWorker) workerField.get(null);
        long deadline = System.nanoTime() + 5_000_000_000L;
        while (worker != null && worker.pendingCompletions() == 0 && System.nanoTime() < deadline) {
            Thread.sleep(2L);
        }
        OrderServer.tickServer();
    }

    void tickCrafter(int ticks) {
        TileEntityCalculationCrafter tile = crafter();
        if (tile == null || !world.blockExists(1, 64, 1)) {
            return;
        }
        for (int i = 0; i < ticks && tile.isBusy(); i++) {
            world.time++;
            tile.updateEntity();
        }
    }

    public void tickWorld(int ticks) {
        for (int i = 0; i < ticks; i++) {
            world.time++;
            OrderQueue.tickWorld(world);
            for (int[] site : crafterSites) {
                TileEntity tile = world.getTileEntity(site[0], 64, site[1]);
                if (tile instanceof TileEntityCalculationCrafter && world.blockExists(site[0], 64, site[1])) {
                    TileEntityCalculationCrafter crafter = (TileEntityCalculationCrafter) tile;
                    if (crafter.isBusy()) {
                        crafter.updateEntity();
                    }
                }
            }
            if (machineTile != null) {
                ProcessingOrders.tickWorld(world);
                machineTile.work();
            }
            OrderServer.tickServer();
        }
    }

    static final class TestProcessingCalculator extends TileEntityProcessingCalculator {

        private final MachineTarget target;

        TestProcessingCalculator(MachineTarget target) {
            super(SccTier.BASIC);
            this.target = target;
        }

        @Override
        public MachineTarget machineInFront() {
            return target;
        }
    }

    static final class TestMachineTile extends TileEntity implements IInventory {

        final ItemStack[] slots = new ItemStack[2];
        final Item input;
        final Item output;
        final int outputCount;

        TestMachineTile(Item input, Item output, int outputCount) {
            this.input = input;
            this.output = output;
            this.outputCount = outputCount;
        }

        void work() {
            ItemStack in = slots[0];
            if (in == null || in.getItem() != input) {
                return;
            }
            ItemStack out = slots[1];
            if (out != null && out.getItem() != output) {
                return;
            }
            int total = (out == null ? 0 : out.stackSize) + outputCount;
            if (total > 64) {
                return;
            }
            if (out == null) {
                slots[1] = new ItemStack(output, outputCount);
            } else {
                out.stackSize = total;
            }
            if (--in.stackSize <= 0) {
                slots[0] = null;
            }
        }

        @Override
        public int getSizeInventory() {
            return slots.length;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return slot >= 0 && slot < slots.length ? slots[slot] : null;
        }

        @Override
        public ItemStack decrStackSize(int slot, int count) {
            ItemStack current = getStackInSlot(slot);
            if (current == null) {
                return null;
            }
            if (current.stackSize <= count) {
                slots[slot] = null;
                return current;
            }
            return current.splitStack(count);
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            ItemStack stack = getStackInSlot(slot);
            slots[slot] = null;
            return stack;
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            if (slot >= 0 && slot < slots.length) {
                slots[slot] = stack;
            }
        }

        @Override
        public String getInventoryName() {
            return "scc_queue_test_machine";
        }

        @Override
        public boolean hasCustomInventoryName() {
            return false;
        }

        @Override
        public int getInventoryStackLimit() {
            return 64;
        }

        @Override
        public void markDirty() {}

        @Override
        public boolean isUseableByPlayer(EntityPlayer player) {
            return true;
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            return slot == 0 && stack != null && stack.getItem() == input;
        }
    }
}
