package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.tool;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.processing.OneAtATimeTest.FaithfulMachine;
import io.github.miguelsilvaporto.sccport.processing.OrderSafetyWorld.FakeCalculator;
import io.github.miguelsilvaporto.sccport.processing.OrderSafetyWorld.FakeMachine;
import io.github.miguelsilvaporto.sccport.processing.OrderSafetyWorld.FakeNetwork;
import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.TestFluidStore;
import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.TestStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/**
 * Orders of one or two networks with few tools, while everything goes wrong that can go wrong in the game. In every
 * tick each tool, the sum of all other items and the sum of all fluids must be the same. After the world is in order
 * again, every order has to end in a bounded time and to leave nothing in the machines.
 */
class OrderSafetyRandomTest {

    private static final int SEEDS = Integer.getInteger("scc.orderSafetySeeds", 600);
    private static final int FIRST_SEED = Integer.getInteger("scc.orderSafetyFirstSeed", 0);
    private static final int TICKS_TO_END = 8000;

    private static final Item INGOT = item("safe_ingot");
    private static final Item SAND = item("safe_sand");
    private static final Item MID = item("safe_mid");
    private static final Item END = item("safe_end");
    private static final Item PLATE = item("safe_plate");
    private static final Item GLASS = item("safe_glass");
    private static final Item WET = item("safe_wet");
    private static final Item BOTH = item("safe_both");
    private static final Item DIRT = item("safe_dirt");
    private static final Item MOULD_ONE = tool("safe_mould_one");
    private static final Item MOULD_TWO = tool("safe_mould_two");
    private static final Item LENS = tool("safe_lens");
    private static final List<Item> TOOLS = Arrays.asList(MOULD_ONE, MOULD_TWO, LENS);
    private static final FluidKey WATER = fluid("safe_water");
    private static final FluidKey ACID = fluid("safe_acid");
    private static final FluidKey STEAM = fluid("safe_steam");
    private static final String A = "test:safe_a";
    private static final String B = "test:safe_b";
    private static final String C = "test:safe_c";

    private static final TaughtRecipe TO_MID = OrderSafetyTest.recipeWithTool("safe_mid", A, MID, INGOT, MOULD_ONE);
    private static final TaughtRecipe TO_END = OrderSafetyTest.recipeWithTool("safe_end", A, END, MID, MOULD_TWO);
    private static final TaughtRecipe TO_PLATE = OrderSafetyTest.recipe("safe_plate", C, PLATE, INGOT);
    private static final TaughtRecipe TO_GLASS = OrderSafetyTest.recipeWithSpecial("safe_glass", B, GLASS, INGOT, LENS);
    private static final TaughtRecipe TO_BOTH = OrderSafetyTest
        .recipeWithToolAndSpecial("safe_both", B, BOTH, MID, MOULD_ONE, LENS);
    private static final TaughtRecipe TO_WET = new TaughtRecipe(
        "safe_wet",
        C,
        key(WET),
        1,
        Collections.singletonList(RecipeIngredient.of(stack(SAND, 1), 1)),
        Arrays.asList(new RecipeFluid(WATER, 100), new RecipeFluid(ACID, 50)),
        null,
        Collections.singletonList(new RecipeFluid(STEAM, 150)),
        false);
    private static final TaughtRecipe[] ALL = { TO_MID, TO_END, TO_PLATE, TO_GLASS, TO_BOTH, TO_WET };

    private static FluidKey fluid(String name) {
        Fluid fluid = new Fluid(name);
        FluidNames.nameOf(fluid);
        return FluidKey.of(fluid, null);
    }

    @Test
    void everyOrderEndsAndNothingIsLostWhateverHappens() {
        int done = 0;
        int cancelled = 0;
        int failed = 0;
        int deliveredWhileRunning = 0;
        int shared = 0;
        List<String> broken = new ArrayList<String>();
        for (int seed = FIRST_SEED; seed < FIRST_SEED + SEEDS; seed++) {
            Run run = new Run(seed);
            try {
                run.play();
            } catch (Throwable problem) {
                broken.add(
                    "seed " + seed
                        + ": "
                        + problem.getMessage()
                        + " after "
                        + run.lastEvents()
                        + " machines "
                        + run.contents());
                continue;
            } finally {
                OrderShare.clear();
            }
            shared += run.sharedTicks > 0 ? 1 : 0;
            for (Order order : run.orders) {
                done += order.job.state() == ProcessingOrderJob.State.DONE ? 1 : 0;
                cancelled += order.job.state() == ProcessingOrderJob.State.CANCELLED ? 1 : 0;
                failed += order.job.state() == ProcessingOrderJob.State.FAILED ? 1 : 0;
                deliveredWhileRunning += order.sawDeliveryWhileRunning ? 1 : 0;
            }
        }
        System.out.println(
            "[order safety] seeds=" + SEEDS
                + " broken="
                + broken.size()
                + " done="
                + done
                + " cancelled="
                + cancelled
                + " failed="
                + failed
                + " early="
                + deliveredWhileRunning
                + " shared="
                + shared);
        assertTrue(
            broken.isEmpty(),
            broken.size() + " of " + SEEDS + " seeds: " + broken.subList(0, Math.min(6, broken.size())));
        assertTrue(done > SEEDS / 2 && cancelled > SEEDS / 20, "the test must not be about nothing");
        assertTrue(shared > SEEDS / 20, "two orders met in one machine: " + shared);
        assertTrue(
            deliveredWhileRunning > SEEDS / 4,
            "finished pieces reached the storage while their order was still running: " + deliveredWhileRunning);
    }

    private static final class Order {

        final FakeNetwork network;
        final Item target;
        final int amount;
        ProcessingOrderJob job;
        boolean cancelled;
        long lastDelivered;
        boolean sawDeliveryWhileRunning;

        Order(FakeNetwork network, Item target, int amount) {
            this.network = network;
            this.target = target;
            this.amount = amount;
        }
    }

    /** Something the player holds for a while and puts back where he took it. */
    private static final class Hand {

        final FakeMachine machine;
        final ItemKey item;
        final int amount;
        final boolean output;

        Hand(FakeMachine machine, ItemKey item, int amount, boolean output) {
            this.machine = machine;
            this.item = item;
            this.amount = amount;
            this.output = output;
        }
    }

    private static final class Run {

        final Random random;
        final boolean crowd;
        int sharedTicks;
        final OrderSafetyWorld world = new OrderSafetyWorld();
        final List<Order> orders = new ArrayList<Order>();
        final List<FakeMachine> machines = new ArrayList<FakeMachine>();
        final List<FakeCalculator> calculators = new ArrayList<FakeCalculator>();
        final Map<FakeCalculator, FakeMachine> front = new LinkedHashMap<FakeCalculator, FakeMachine>();
        final List<Hand> hands = new ArrayList<Hand>();
        final Map<FakeNetwork, TestStore> carried = new LinkedHashMap<FakeNetwork, TestStore>();
        final Set<FakeMachine> touched = new LinkedHashSet<FakeMachine>();
        final Set<int[]> unloaded = new LinkedHashSet<int[]>();
        final TestFluidStore bucket = new TestFluidStore();
        final List<String> events = new ArrayList<String>();
        FakeNetwork bucketFrom;
        boolean machineBroken;
        long items;
        long fluids;
        final Map<Item, Long> tools = new LinkedHashMap<Item, Long>();

        Run(int seed) {
            random = new Random(seed * 7919L + 13L);
            crowd = seed % 3 == 0;
            int networks = 1 + random.nextInt(2);
            for (int n = 0; n < networks; n++) {
                build(n);
            }
        }

        private void build(int n) {
            int z = n * 1600;
            FakeNetwork network = world.network("safe_net" + n, 0, 64, z);
            for (Item each : TOOLS) {
                network.rawStorage.put(each, 1 + random.nextInt(2));
            }
            int x = 32;
            for (String type : new String[] { A, B, C }) {
                int count = 1 + random.nextInt(2);
                for (int i = 0; i < count; i++) {
                    // some machines stand behind a chunk border, some calculators share a machine
                    int machineX = x + (random.nextInt(3) == 0 ? -1 : 1);
                    FakeMachine machine = world.placeMachine(network, type, machineX, 64, z);
                    for (TaughtRecipe recipe : ALL) {
                        if (recipe.machineType()
                            .equals(type)) {
                            machine.tile.state.attach(recipe);
                        }
                    }
                    machine.tile.state.cookTicks = 1 + random.nextInt(8);
                    machine.tile.state.busyWhileRunning = random.nextBoolean();
                    machine.identityIsId = random.nextInt(3) == 0;
                    machines.add(machine);
                    calculator(network, x, 64, z, machine);
                    if (random.nextInt(4) == 0) {
                        calculator(network, machineX, 65, z, machine);
                    }
                    x += 16;
                }
            }
            int count = 1 + random.nextInt(4);
            for (int i = 0; i < count; i++) {
                order(network, i);
            }
        }

        private void calculator(FakeNetwork network, int x, int y, int z, FakeMachine machine) {
            ProcessingSettings settings = new ProcessingSettings();
            settings.setBatchMultiplier(1 + random.nextInt(3));
            ProcessingSettings.LockMode[] modes = ProcessingSettings.LockMode.values();
            settings.setLockMode(modes[random.nextInt(modes.length)]);
            FakeCalculator calculator = world.placeCalculator(network, x, y, z, machine, settings, SccTier.BASIC);
            calculators.add(calculator);
            front.put(calculator, machine);
        }

        private void order(FakeNetwork network, int index) {
            Item[] targets = { END, PLATE, GLASS, WET, BOTH, MID };
            // In every third world all orders want the same, so that they meet in one machine.
            Item target = crowd ? PLATE : targets[random.nextInt(targets.length)];
            int amount = 1 + random.nextInt(40);
            Order order = new Order(network, target, amount);
            Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
            Item raw = target == WET ? SAND : INGOT;
            stock.put(key(raw), Long.valueOf(amount));
            for (Item each : TOOLS) {
                stock.put(key(each), 1L);
            }
            TestFluidStore planned = new TestFluidStore();
            planned.put(WATER, amount * 100L);
            planned.put(ACID, amount * 50L);
            CraftPlan plan = OrderSafetyTest.planWithFluids(stack(target, 1), amount, stock, planned, ALL);
            network.rawStorage.put(raw, amount);
            if (target == WET) {
                network.rawFluids.put(WATER, amount * 100L);
                network.rawFluids.put(ACID, amount * 50L);
            }
            order.job = ProcessingOrderJob
                .create(1000L + orders.size(), 0, 64, network.anchorZ, "player" + random.nextInt(3), plan);
            assertNotNull(order.job);
            // A tool may be in a machine when an order starts, then the plan does not take it.
            Map<ItemKey, Long> take = new LinkedHashMap<ItemKey, Long>(plan.getItemsTaken());
            for (Item each : TOOLS) {
                if (network.rawStorage.count(key(each)) == 0L || random.nextBoolean()) {
                    take.remove(key(each));
                }
            }
            assertTrue(order.job.begin(network.host(), take));
            orders.add(order);
        }

        String lastEvents() {
            return events.subList(Math.max(0, events.size() - 14), events.size())
                .toString();
        }

        String contents() {
            StringBuilder text = new StringBuilder();
            for (FakeMachine machine : machines) {
                FaithfulMachine state = machine.tile.state;
                text.append(machine.x)
                    .append(touched.contains(machine) ? " touched" : "")
                    .append(" owner ")
                    .append(state.owner())
                    .append(names(state.inputs))
                    .append(names(state.tools))
                    .append(names(state.outputs))
                    .append(state.special == null ? "" : name(state.special))
                    .append("; ");
            }
            return text.toString();
        }

        private static String names(Map<ItemKey, Integer> items) {
            StringBuilder text = new StringBuilder("[");
            for (Map.Entry<ItemKey, Integer> entry : items.entrySet()) {
                text.append(entry.getValue())
                    .append(name(entry.getKey()));
            }
            return text.append(']')
                .toString();
        }

        private static String name(ItemKey key) {
            return key.getItem()
                .getUnlocalizedName();
        }

        private void event(String text) {
            events.add(world.ticks + " " + text);
        }

        void play() {
            for (Item each : TOOLS) {
                tools.put(each, count(each));
            }
            items = allItems();
            fluids = allFluids();
            int trouble = 40 + random.nextInt(260);
            int chance = 2 + random.nextInt(16);
            for (int i = 0; i < trouble; i++) {
                if (random.nextInt(chance) == 0) {
                    disturb();
                }
                tick();
            }
            calm();
            int left = TICKS_TO_END;
            while (!finished() && left-- > 0) {
                tick();
                if (left % 50 == 0) {
                    cleanUp();
                }
            }
            cleanUp();
            for (Order order : orders) {
                assertTrue(order.job.isFinished(), describe(order) + " did not end");
                ProcessingOrderJob.State state = order.job.state();
                assertTrue(
                    state == ProcessingOrderJob.State.DONE || order.cancelled || machineBroken || !touched.isEmpty(),
                    describe(order) + " ended without a reason");
            }
            for (FakeMachine machine : machines) {
                assertEquals(0, machine.tile.state.totalItems(), "items left in " + machine.x + " " + machine.type);
                assertEquals(0, machine.tile.state.totalFluids(), "fluid left in " + machine.x + " " + machine.type);
                assertEquals(null, machine.tile.state.owner(), "nobody holds " + machine.x);
            }
            for (FakeNetwork network : world.networks) {
                Map<Item, Integer> expected = new LinkedHashMap<Item, Integer>();
                for (Order order : orders) {
                    if (order.network == network && order.job.state() == ProcessingOrderJob.State.DONE) {
                        Integer before = expected.get(order.target);
                        expected.put(order.target, (before == null ? 0 : before) + order.amount);
                    }
                }
                for (Map.Entry<Item, Integer> entry : expected.entrySet()) {
                    assertTrue(
                        network.rawStorage.count(key(entry.getKey())) >= entry.getValue(),
                        "the result of finished orders is in the storage");
                }
            }
        }

        private String describe(Order order) {
            return "order " + order.job.id()
                + " "
                + order.job.state()
                + " "
                + order.job.message()
                + " step "
                + order.job.stepIndex()
                + " uses "
                + uses(order.job)
                + " stock "
                + order.job.stock()
                    .list();
        }

        private static String uses(ProcessingOrderJob job) {
            StringBuilder text = new StringBuilder();
            for (ProcessingOrderJob.MachineUseView use : job.machineUses()) {
                text.append(use.machineId)
                    .append(' ')
                    .append(use.status)
                    .append(' ')
                    .append(use.runsDone)
                    .append('/')
                    .append(use.runsPlanned)
                    .append(' ');
            }
            return text.toString();
        }

        private boolean finished() {
            for (Order order : orders) {
                if (!order.job.isFinished()) {
                    return false;
                }
            }
            return true;
        }

        private void tick() {
            world.ticks++;
            for (Order order : orders) {
                if (!order.job.isFinished()) {
                    order.job.tick(order.network.host());
                    assertTrue(
                        order.job.delivered() >= order.lastDelivered,
                        "delivered progress never goes back for " + describe(order));
                    assertTrue(
                        order.job.delivered() <= order.job.amount(),
                        "delivered progress never passes the amount for " + describe(order));
                    order.lastDelivered = order.job.delivered();
                    if (!order.job.isFinished() && order.job.state() == ProcessingOrderJob.State.RUNNING
                        && order.job.delivered() > 0L
                        && order.job.stock()
                            .count(order.job.target()) == 0L) {
                        order.sawDeliveryWhileRunning = true;
                    }
                    if (!order.cancelled && !machineBroken
                        && order.job.state() == ProcessingOrderJob.State.RUNNING
                        && order.job.target() != null
                        && world.chunkLoaded(order.network.anchorX, order.network.anchorZ)
                        && !order.network.storageFull) {
                        assertEquals(
                            0L,
                            order.job.stock()
                                .count(order.job.target()),
                            "finished pieces reach storage in the tick they are made for " + describe(order));
                    }
                }
            }
            for (FakeMachine machine : machines) {
                sharedTicks += MachineClaims.behind(machine.tile.state) == null ? 0 : 1;
            }
            world.tickMachines();
            conserved();
        }

        private void conserved() {
            assertEquals(items, allItems(), "items in tick " + world.ticks);
            assertEquals(fluids, allFluids(), "fluids in tick " + world.ticks);
            for (Map.Entry<Item, Long> entry : tools.entrySet()) {
                assertEquals(
                    entry.getValue()
                        .longValue(),
                    count(entry.getKey()),
                    entry.getKey()
                        .getUnlocalizedName() + " in tick "
                        + world.ticks);
            }
        }

        private List<ProcessingOrderJob> jobs() {
            List<ProcessingOrderJob> jobs = new ArrayList<ProcessingOrderJob>();
            for (Order order : orders) {
                jobs.add(order.job);
            }
            return jobs;
        }

        private long allItems() {
            return world.totalItemsWithJobs(jobs());
        }

        private long allFluids() {
            return world.totalFluidsWithJobs(jobs()) + bucket.total();
        }

        private long count(Item item) {
            ItemKey key = key(item);
            long total = world.player.count(key);
            for (FakeNetwork network : world.networks) {
                total += network.rawStorage.count(key);
            }
            for (FakeMachine machine : machines) {
                FaithfulMachine state = machine.tile.state;
                total += state.countTool(key) + state.countIngredient(key) + (key.equals(state.special) ? 1 : 0);
            }
            for (ProcessingOrderJob job : jobs()) {
                total += job.stock()
                    .count(key);
                Long pending = job.pendingItems()
                    .get(key);
                total += pending == null ? 0L : pending.longValue();
            }
            return total;
        }

        private <T> T any(List<T> list) {
            return list.get(random.nextInt(list.size()));
        }

        private void disturb() {
            FakeMachine machine = any(machines);
            FakeCalculator calculator = any(calculators);
            boolean reachable = world.chunkLoaded(machine.x, machine.z) && !machine.tile.broken;
            switch (random.nextInt(17)) {
                case 0:
                    Order order = any(orders);
                    if (!order.job.isFinished()) {
                        event("cancel " + order.job.id());
                        order.cancelled |= order.job.cancel(order.network.host());
                    }
                    break;
                case 1:
                case 2:
                    if (world.chunkLoaded(calculator.x, calculator.z)) {
                        if (calculator.broken) {
                            event("put back " + calculator.x);
                            world.putCalculatorBack(calculator);
                        } else {
                            event("break calculator " + calculator.x);
                            world.breakCalculator(calculator);
                        }
                    }
                    break;
                case 3:
                    FakeMachine other = any(machines);
                    if (world.chunkLoaded(calculator.x, calculator.z) && other.network == calculator.network) {
                        event("turn " + calculator.x + " to " + other.x);
                        world.turnCalculator(calculator, other);
                    }
                    break;
                case 4:
                    if (random.nextInt(4) == 0 && reachable) {
                        event("break machine " + machine.x);
                        machineBroken = true;
                        world.breakMachine(machine, true);
                    }
                    break;
                case 5:
                case 6:
                case 7:
                    event("unload " + (calculator.x >> 4));
                    world.unloadChunkAt(calculator.x, calculator.z);
                    unloaded.add(new int[] { calculator.x, calculator.z });
                    break;
                case 8:
                case 9:
                    load();
                    break;
                case 10:
                    FakeNetwork asleep = any(world.networks);
                    event("unload anchor " + asleep.key);
                    world.unloadChunkAt(asleep.anchorX, asleep.anchorZ);
                    unloaded.add(new int[] { asleep.anchorX, asleep.anchorZ });
                    break;
                case 11:
                    restart();
                    break;
                case 12:
                    FakeNetwork full = any(world.networks);
                    full.storageFull = !full.storageFull;
                    event("storage full " + full.storageFull);
                    break;
                case 13:
                    world.setPower(!world.powered);
                    event("power " + world.powered);
                    break;
                case 14:
                    if (reachable) {
                        takeByHand(machine);
                    }
                    break;
                case 15:
                    giveBack();
                    break;
                default:
                    if (bucketFrom == null) {
                        bucketFrom = any(world.networks);
                        event("bucket");
                        bucket.put(ACID, bucketFrom.rawFluids.drain(ACID, 100, false));
                    } else {
                        emptyBucket();
                    }
                    break;
            }
        }

        private void load() {
            event("load all");
            for (int[] place : unloaded) {
                world.loadChunkAt(place[0], place[1]);
            }
            unloaded.clear();
        }

        private void restart() {
            event("restart");
            List<NBTTagCompound> saved = new ArrayList<NBTTagCompound>();
            for (Order order : orders) {
                saved.add(order.job.isFinished() ? null : order.job.writeToNBT());
            }
            world.restart();
            OrderShare.clear();
            for (int i = 0; i < saved.size(); i++) {
                if (saved.get(i) != null) {
                    orders.get(i).job = ProcessingOrderJob.readFromNBT(saved.get(i));
                }
            }
            conserved();
        }

        private void emptyBucket() {
            if (bucketFrom != null) {
                event("bucket back");
                bucketFrom.rawFluids.put(ACID, bucket.drain(ACID, 100, false));
                bucketFrom = null;
            }
        }

        private void takeByHand(FakeMachine machine) {
            FaithfulMachine state = machine.tile.state;
            touched.add(machine);
            switch (random.nextInt(4)) {
                case 0:
                    for (ItemKey each : new ArrayList<ItemKey>(state.tools.keySet())) {
                        event("take tool of " + machine.x);
                        carry(machine, each, world.takeToolByPlayer(machine, each));
                    }
                    break;
                case 1:
                    event("take special of " + machine.x);
                    ItemKey special = state.special;
                    carry(machine, special, world.takeSpecialByPlayer(machine));
                    break;
                case 2:
                    boolean output = !state.outputs.isEmpty();
                    for (ItemKey each : new ArrayList<ItemKey>((output ? state.outputs : state.inputs).keySet())) {
                        event("take " + (output ? "output" : "input") + " of " + machine.x);
                        int amount = output ? world.takeOutputByPlayer(machine, each, 64)
                            : world.takeInputByPlayer(machine, each, 64);
                        hands.add(new Hand(machine, each, amount, output));
                    }
                    break;
                default:
                    event("dirt into " + machine.x);
                    items++;
                    state.putInput(stack(DIRT, 1));
                    break;
            }
        }

        /** The player puts ingredients and results back where they were, and tools into the storage. */
        private void giveBack() {
            for (Hand hand : new ArrayList<Hand>(hands)) {
                if (!world.chunkLoaded(hand.machine.x, hand.machine.z)) {
                    continue;
                }
                event("give back to " + hand.machine.x);
                hands.remove(hand);
                world.player.extract(hand.item, hand.amount, false);
                if (hand.machine.tile.broken) {
                    hand.machine.network.rawStorage.put(hand.item.toStack(hand.amount));
                } else if (hand.output) {
                    hand.machine.tile.state.putOutput(hand.item.toStack(hand.amount));
                } else {
                    hand.machine.tile.state.putInput(hand.item.toStack(hand.amount));
                }
            }
            for (Map.Entry<FakeNetwork, TestStore> entry : carried.entrySet()) {
                for (Map.Entry<ItemKey, Long> each : entry.getValue()
                    .list()
                    .entrySet()) {
                    int amount = each.getValue()
                        .intValue();
                    world.player.extract(each.getKey(), amount, false);
                    entry.getKey().rawStorage.put(
                        each.getKey()
                            .toStack(amount));
                }
            }
            carried.clear();
        }

        /** The player remembers from which network a tool is. */
        private void carry(FakeMachine machine, ItemKey tool, int amount) {
            if (amount > 0) {
                TestStore store = carried.get(machine.network);
                if (store == null) {
                    store = new TestStore();
                    carried.put(machine.network, store);
                }
                store.put(tool.toStack(amount));
            }
        }

        /** Everything is loaded, built up, powered and has room again. */
        private void calm() {
            event("calm");
            load();
            for (FakeMachine machine : machines) {
                world.putMachineBack(machine);
            }
            for (FakeCalculator calculator : calculators) {
                if (calculator.broken) {
                    world.putCalculatorBack(calculator);
                }
                world.turnCalculator(calculator, front.get(calculator));
            }
            for (FakeNetwork network : world.networks) {
                network.storageFull = false;
            }
            world.setPower(true);
            emptyBucket();
            giveBack();
            conserved();
        }

        /**
         * The player clears machines he had his hands in, as soon as nobody works there: what he put back too late
         * belongs to no order. Machines he never touched have to be left clean by the orders.
         */
        private void cleanUp() {
            for (FakeMachine machine : touched) {
                FaithfulMachine state = machine.tile.state;
                if (state.owner() == null && !state.running()) {
                    empty(machine, state.inputs);
                    empty(machine, state.outputs);
                } else {
                    int dirt = state.takeIngredient(key(DIRT), 64);
                    if (dirt > 0) {
                        machine.network.rawStorage.put(DIRT, dirt);
                    }
                }
            }
        }

        private static void empty(FakeMachine machine, Map<ItemKey, Integer> slots) {
            for (Map.Entry<ItemKey, Integer> entry : slots.entrySet()) {
                machine.network.rawStorage.put(
                    entry.getKey()
                        .toStack(entry.getValue()));
            }
            slots.clear();
        }
    }
}
