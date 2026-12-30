package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.accelerator.AcceleratorBlocks;
import io.github.miguelsilvaporto.sccport.accelerator.BlockJobAccelerator;
import io.github.miguelsilvaporto.sccport.accelerator.JobAccelerators;
import io.github.miguelsilvaporto.sccport.accelerator.TileEntityJobAccelerator;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.crafter.BlockCalculationCrafter;
import io.github.miguelsilvaporto.sccport.crafter.TileEntityCalculationCrafter;
import io.github.miguelsilvaporto.sccport.processing.BlockProcessingCalculator;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrderJob;
import io.github.miguelsilvaporto.sccport.processing.ProcessingOrders;
import io.github.miguelsilvaporto.sccport.processing.TileEntityProcessingCalculator;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakeWorld;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** Network counting, cap, offline/energy rule, active-job glow and network crafter speed. */
class AcceleratorNetworkTest {

    private ControllerConfig previousConfig;

    @BeforeEach
    void setUp() {
        previousConfig = ControllerConfig.get()
            .copy();
        NetworkCache.clear();
        JobAccelerators.clearCaches();
    }

    @AfterEach
    void tearDown() {
        ControllerConfig.setGlobal(previousConfig);
        NetworkCache.clear();
        JobAccelerators.clearCaches();
    }

    private static FakeStorageWorld network(int accelerators, boolean withController, boolean online) {
        FakeStorageWorld world = new FakeStorageWorld().cable(0, 0, 0);
        for (int i = 0; i < accelerators; i++) {
            world.putNode(1 + i, 0, 0, new TileEntityJobAccelerator());
        }
        if (withController) {
            TileEntityCalculatorController controller = new TileEntityCalculatorController();
            setOnline(controller, online);
            world.putNode(0, 1, 0, controller);
        }
        return world;
    }

    private static void setOnline(TileEntityCalculatorController controller, boolean online) {
        try {
            Field field = TileEntityCalculatorController.class.getDeclaredField("online");
            field.setAccessible(true);
            field.setBoolean(controller, online);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void countsAcrossJoinedNetworksAndCapsAtEight() {
        FakeStorageWorld a = new FakeStorageWorld().cable(0, 0, 0);
        for (int i = 0; i < 5; i++) {
            a.putNode(1 + i, 0, 0, new TileEntityJobAccelerator());
        }
        a.putNode(0, 1, 0, new TileEntityCalculatorController());
        FakeStorageWorld b = new FakeStorageWorld().cable(0, 0, 0);
        for (int i = 0; i < 5; i++) {
            b.putNode(1 + i, 0, 0, new TileEntityJobAccelerator());
        }
        NetworkView single = NetworkScanner.scan(a, 0, 0, 0);
        assertEquals(5, JobAccelerators.count(single));
        assertEquals(5, JobAccelerators.activeCount(single));
        assertEquals(2.25D, JobAccelerators.jobSpeed(single), 1.0E-9D);

        NetworkView joined = new NetworkView(a);
        joined.addSite(new NetworkView.Site(a, 0, 0, 0));
        joined.addSite(new NetworkView.Site(a, 0, 1, 0));
        for (int i = 0; i < 5; i++) {
            joined.addSite(new NetworkView.Site(a, 1 + i, 0, 0));
            joined.addSite(new NetworkView.Site(b, 1 + i, 0, 0));
        }
        assertEquals(
            12,
            joined.sites()
                .size());
        assertEquals(8, JobAccelerators.count(joined), "two joined networks share the 8 cap");
        assertEquals(8, JobAccelerators.activeCount(joined));
        assertEquals(3.0D, JobAccelerators.jobSpeed(joined), 1.0E-9D);

        // The same world scanned with more than 8 accelerators is capped too.
        NetworkView ten = NetworkScanner.scan(network(10, true, true), 0, 0, 0);
        assertEquals(8, JobAccelerators.count(ten));
        assertEquals(8, JobAccelerators.activeCount(ten));
    }

    @Test
    void unloadedSitesAreNeverReadAndAreNotCounted() {
        FakeStorageWorld world = network(8, true, true);
        NetworkView view = NetworkScanner.scan(world, 0, 0, 0);
        assertEquals(8, JobAccelerators.count(view));
        // Unloading one site after scanning must drop it without reading the unloaded tile.
        world.unload(8, 0, 0);
        JobAccelerators.clearCaches();
        assertEquals(7, JobAccelerators.count(view));
        assertEquals(7, JobAccelerators.activeCount(view));
        assertEquals(2.75D, JobAccelerators.jobSpeed(view), 1.0E-9D);
    }

    @Test
    void missingEnergyAndControllerRulesGiveNoEffectAndNoError() {
        NetworkView withController = NetworkScanner.scan(network(8, true, true), 0, 0, 0);
        assertEquals(8, JobAccelerators.activeCount(withController));
        assertEquals(3.0D, JobAccelerators.jobSpeed(withController), 1.0E-9D);

        NetworkView offline = NetworkScanner.scan(network(8, true, false), 0, 0, 0);
        assertEquals(0, JobAccelerators.activeCount(offline), "offline controller = missing energy");
        assertEquals(1.0D, JobAccelerators.jobSpeed(offline), 1.0E-9D);
        assertEquals(8, JobAccelerators.count(offline), "raw count stays 8, only the effect is 0");

        NetworkView noController = NetworkScanner.scan(network(8, false, true), 0, 0, 0);
        assertEquals(0, JobAccelerators.activeCount(noController), "default requireController=true");
        assertEquals(1.0D, JobAccelerators.jobSpeed(noController), 1.0E-9D);

        ControllerConfig config = ControllerConfig.get()
            .copy();
        config.setRequireController(false);
        ControllerConfig.setGlobal(config);
        assertEquals(8, JobAccelerators.activeCount(noController));
        assertEquals(3.0D, JobAccelerators.jobSpeed(noController), 1.0E-9D);

        // Power disabled means the network is online even with an offline controller.
        config = ControllerConfig.get()
            .copy();
        config.setPower(false);
        ControllerConfig.setGlobal(config);
        assertEquals(8, JobAccelerators.activeCount(offline));
        assertEquals(3.0D, JobAccelerators.jobSpeed(offline), 1.0E-9D);

        // An empty view, null view and null world never throw.
        NetworkView empty = new NetworkView(new FakeStorageWorld());
        assertEquals(0, JobAccelerators.count(empty));
        assertEquals(0, JobAccelerators.activeCount(empty));
        assertEquals(1.0D, JobAccelerators.jobSpeed(empty), 1.0E-9D);
        assertEquals(0, JobAccelerators.count(null));
        assertEquals(1.0D, JobAccelerators.jobSpeed((NetworkView) null), 1.0E-9D);
        assertFalse(JobAccelerators.anyJobRunning(null, null));
    }

    private static CraftPlan simplePlan(Item input, Item output, int count) {
        CraftRecipe recipe = CraftRecipe.of(new ItemStack(output, 1), Ingredient.of(new ItemStack(input, 1)));
        final io.github.miguelsilvaporto.sccport.storage.ItemKey outputKey = ItemKey.of(new ItemStack(output, 1));
        RecipeSource source = new RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey key) {
                return outputKey.equals(key) ? Collections.singletonList(recipe) : Collections.emptyList();
            }
        };
        Map<ItemKey, Long> stock = Collections.singletonMap(ItemKey.of(new ItemStack(input, 1)), Long.valueOf(count));
        CraftPlan plan = CraftPlanner.plan(new ItemStack(output, 1), count, stock, source);
        assertTrue(plan.isPossible(), "test plan: " + plan.getProblem());
        return plan;
    }

    @Test
    void networkViewJobSpeedReachesTheThreeArgumentCrafterTick() {
        Item input = new Item();
        Item output = new Item();
        CraftPlan plan = simplePlan(input, output, 60);

        NetworkView slowView = NetworkScanner.scan(network(0, true, true), 0, 0, 0);
        NetworkView fastView = NetworkScanner.scan(network(8, true, true), 0, 0, 0);
        TileEntityCalculationCrafter slow = new TileEntityCalculationCrafter(SccTier.BASIC);
        TileEntityCalculationCrafter fast = new TileEntityCalculationCrafter(SccTier.BASIC);
        assertTrue(slow.startPlanJob(plan, "slow"));
        assertTrue(fast.startPlanJob(plan, "fast"));
        for (int tick = 0; tick < 120; tick++) {
            slow.tickJobs(slowView, FluidStore.empty(), true);
            fast.tickJobs(fastView, FluidStore.empty(), true);
        }
        assertTrue(fast.remaining() < slow.remaining(), "fast=" + fast.remaining() + " slow=" + slow.remaining());
        assertTrue(slow.remaining() > 0L, "test stays before job completion");
        assertTrue(fast.remaining() > 0L, "test stays before job completion");
    }

    private static FakeWorld glowWorld(TileEntityCalculationCrafter crafter) {
        FakeWorld world = networkWorld();
        world.put(2, 0, 0, new BlockCalculationCrafter(SccTier.BASIC), 0, crafter);
        return world;
    }

    private static FakeWorld networkWorld() {
        return networkWorld(1);
    }

    private static FakeWorld networkWorld(int accelerators) {
        FakeWorld world = FakeWorld.create();
        world.put(0, 0, 0, new BlockCable(), BlockCable.META_CABLE, new TileEntityCable(true));
        for (int i = 0; i < accelerators; i++) {
            world.put(1 + i, 0, 0, AcceleratorBlocks.block(), 0, new TileEntityJobAccelerator());
        }
        world.put(-1, 0, 0, new BlockCalculatorController(), 0, new TileEntityCalculatorController());
        return world;
    }

    private static int processingCooldownOn(FakeWorld world, SccTier tier) throws Exception {
        TileEntityProcessingCalculator calculator = new TileEntityProcessingCalculator(tier);
        world.put(0, 0, 1, new BlockProcessingCalculator(tier), 0, calculator);
        NetworkCache.clear();
        JobAccelerators.clearCaches();
        Method method = TileEntityProcessingCalculator.class.getDeclaredMethod("cooldownTicks");
        method.setAccessible(true);
        return ((Integer) method.invoke(calculator)).intValue();
    }

    @Test
    void processingCalculatorCooldownUsesNetworkJobSpeedNotTheMachineSpeed() throws Exception {
        SccTier tier = SccTier.BASIC;
        int base = tier.ticksPerOperation();
        int normal = processingCooldownOn(networkWorld(0), tier);
        int one = processingCooldownOn(networkWorld(1), tier);
        int eight = processingCooldownOn(networkWorld(8), tier);
        assertEquals(JobAccelerators.processingCooldown(base, 1.0D), normal);
        assertEquals(JobAccelerators.processingCooldown(base, 1.25D), one);
        assertEquals(JobAccelerators.processingCooldown(base, 3.0D), eight);
        assertTrue(eight <= one && one <= normal);

        FakeWorld offline = networkWorld(8);
        setOnline((TileEntityCalculatorController) offline.getTileEntity(-1, 0, 0), false);
        assertEquals(normal, processingCooldownOn(offline, tier), "offline network keeps normal cooldown");
    }

    @Test
    void persistentProcessingOrderAnchoredOnTheNetworkCountsAsARunningJob() throws Exception {
        Item input = new Item();
        Item output = new Item();
        ProcessingOrderJob job = ProcessingOrderJob.create(1234L, 0, 0, 0, "player", simplePlan(input, output, 1));
        assertNotNull(job);
        assertFalse(job.isFinished());

        FakeWorld world = networkWorld();
        setPerWorldStorage(world);
        ProcessingOrders.SavedData saved = new ProcessingOrders.SavedData();
        saved.store.add(job);
        world.perWorldStorage.setData("scc_processing_orders", saved);
        NetworkView view = NetworkCache.view(world, 1, 0, 0);
        JobAccelerators.clearCaches();
        assertTrue(JobAccelerators.activeCount(view) > 0);
        assertTrue(
            JobAccelerators.anyJobRunning(world, view),
            "an open processing order anchored on the network is a job");

        FakeWorld empty = networkWorld();
        setPerWorldStorage(empty);
        NetworkView emptyView = NetworkCache.view(empty, 1, 0, 0);
        JobAccelerators.clearCaches();
        assertFalse(JobAccelerators.anyJobRunning(empty, emptyView), "no order and no crafter job");
    }

    private static void setPerWorldStorage(FakeWorld world) throws Exception {
        Field field = World.class.getDeclaredField("perWorldStorage");
        field.setAccessible(true);
        SecurityTestSupport.UNSAFE
            .putObject(world, SecurityTestSupport.UNSAFE.objectFieldOffset(field), new MapStorage(null));
    }

    @Test
    void tileGlowsWhileAJobRunsThenDecaysAndStaysDarkWithoutEnergy() throws Exception {
        Item input = new Item();
        Item output = new Item();
        TileEntityCalculationCrafter crafter = new TileEntityCalculationCrafter(SccTier.BASIC);
        assertTrue(crafter.startPlanJob(simplePlan(input, output, 4), "alice"));
        FakeWorld world = glowWorld(crafter);
        TileEntityJobAccelerator tile = (TileEntityJobAccelerator) world.getTileEntity(1, 0, 0);
        assertNotNull(tile);
        assertFalse(tile.isGlowing());

        for (int time = 0; time <= 80 && !tile.isGlowing(); time++) {
            world.time = time;
            tile.updateEntity();
        }
        assertTrue(tile.isGlowing(), "a running crafter job makes the accelerator glow");
        assertTrue(BlockJobAccelerator.isActive(world.getBlockMetadata(1, 0, 0)));
        assertEquals(
            7,
            AcceleratorBlocks.block()
                .getLightValue(world, 1, 0, 0));

        // No redstone behaviour and no error when a neighbour changes.
        int activeMeta = world.getBlockMetadata(1, 0, 0);
        AcceleratorBlocks.block()
            .onNeighborBlockChange(world, 1, 0, 0, null);
        assertEquals(activeMeta, world.getBlockMetadata(1, 0, 0));

        // Cancelling the job stops the glow: 25 ticks decayed by 20-tick checks.
        crafter.cancelJobs();
        JobAccelerators.clearCaches();
        for (int time = 81; time <= 200 && tile.isGlowing(); time++) {
            world.time = time;
            tile.updateEntity();
        }
        assertFalse(tile.isGlowing(), "glow stops after the job is gone");
        assertFalse(BlockJobAccelerator.isActive(world.getBlockMetadata(1, 0, 0)));
        assertEquals(
            0,
            AcceleratorBlocks.block()
                .getLightValue(world, 1, 0, 0));

        // Missing energy: a new running job does not glow and does not error.
        TileEntityCalculatorController controller = (TileEntityCalculatorController) world.getTileEntity(-1, 0, 0);
        setOnline(controller, false);
        assertTrue(crafter.startPlanJob(simplePlan(input, output, 4), "bob"));
        JobAccelerators.clearCaches();
        world.time = 220;
        for (int time = 220; time <= 400; time++) {
            world.time = time;
            tile.updateEntity();
        }
        assertFalse(tile.isGlowing(), "offline network gives no glow");
        assertFalse(BlockJobAccelerator.isActive(world.getBlockMetadata(1, 0, 0)));
        assertEquals(
            0,
            AcceleratorBlocks.block()
                .getLightValue(world, 1, 0, 0));
    }
}
