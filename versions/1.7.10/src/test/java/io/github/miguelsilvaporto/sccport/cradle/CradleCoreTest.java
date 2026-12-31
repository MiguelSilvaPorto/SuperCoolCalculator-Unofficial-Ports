package io.github.miguelsilvaporto.sccport.cradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.forge.ForgeMaterials;

/**
 * Rules of the Stellar Cradle black box: ignition, star life, supernova, pulsar, black hole, Chronon, keep and order.
 */
class CradleCoreTest {

    private ControllerConfig savedConfig;
    private static Item testItem;
    private static Item filterItem;

    @BeforeAll
    static void registerItems() {
        testItem = CradleTestItems.create("cradle_test:item");
        filterItem = CradleTestItems.create("cradle_test:filter");
    }

    @BeforeEach
    void saveConfig() {
        savedConfig = ControllerConfig.get()
            .copy();
        ControllerConfig.setGlobal(new ControllerConfig());
    }

    @AfterEach
    void restoreConfig() {
        ControllerConfig.setGlobal(savedConfig);
    }

    private static void setSpeed(int speed) {
        ControllerConfig config = ControllerConfig.get()
            .copy();
        config.setCradleSpeed(speed);
        ControllerConfig.setGlobal(config);
    }

    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count, 0);
    }

    private static void tick(FakeWorld world, CradleCore core, int ticks) {
        for (int i = 0; i < ticks; i++) {
            world.gameTime++;
            core.tick(world);
        }
    }

    private static CradleCore ignited(FakeWorld world, int size, Item seed) {
        CradleCore core = new CradleCore(size, 0, 64, 0);
        core.setStack(CradleCore.SLOT_SEED, stack(seed, core.mult()));
        tick(world, core, 1 + CradleCore.IGNITE_TICKS + 1);
        return core;
    }

    private static CradleCore live(FakeWorld world, int size, Stage target) {
        if (target == Stage.RED_DWARF) {
            return ignited(world, size, ForgeMaterials.RED_DWARF_SEED);
        }
        if (target == Stage.YELLOW_STAR) {
            return ignited(world, size, ForgeMaterials.YELLOW_STAR_SEED);
        }
        if (target == Stage.BLUE_GIANT) {
            return ignited(world, size, ForgeMaterials.BLUE_GIANT_SEED);
        }
        // Blue Giant, held supernova, Pulsar, Collapse and Black Hole.
        world.powerEnabled = false;
        CradleCore core = ignited(world, size, ForgeMaterials.BLUE_GIANT_SEED);
        setSpeed(1000000);
        tick(world, core, 30);
        setSpeed(100);
        tick(world, core, CradleCore.SUPERNOVA_TICKS + 2);
        assertEquals(Stage.PULSAR, core.stage());
        if (target == Stage.PULSAR) {
            return core;
        }
        core.setStack(
            CradleCore.SLOT_MATTER,
            stack(ForgeMaterials.DARK_MATTER, CradleBalance.PULSAR_COLLAPSE_COUNT * core.mult()));
        tick(world, core, 1);
        assertEquals(Stage.COLLAPSE, core.stage());
        if (target == Stage.COLLAPSE) {
            return core;
        }
        tick(world, core, CradleCore.COLLAPSE_TICKS);
        assertEquals(Stage.BLACK_HOLE, core.stage());
        return core;
    }

    @Test
    void balanceStagesSizesAndSeedRulesMatchOriginal() {
        assertEquals(6539504, Stage.EMPTY.colour());
        assertEquals(16777215, Stage.IGNITING.colour());
        assertEquals(13781050, Stage.RED_DWARF.colour());
        assertEquals(15777324, Stage.YELLOW_STAR.colour());
        assertEquals(4161010, Stage.BLUE_GIANT.colour());
        assertEquals(15135999, Stage.SUPERNOVA.colour());
        assertEquals(14215926, Stage.PULSAR.colour());
        assertEquals(16756312, Stage.COLLAPSE.colour());
        assertEquals(16756312, Stage.BLACK_HOLE.colour());
        assertEquals(1, new CradleCore(3).mult());
        assertEquals(3, new CradleCore(5).mult());
        assertEquals(6, new CradleCore(7).mult());
        assertEquals(2, new CradleCore(3).clearHeight());
        assertEquals(3, new CradleCore(5).clearHeight());
        assertEquals(4, new CradleCore(7).clearHeight());
        assertEquals(Stage.RED_DWARF, CradleBalance.seedStage(stack(ForgeMaterials.RED_DWARF_SEED, 1)));
        assertEquals(Stage.YELLOW_STAR, CradleBalance.seedStage(stack(ForgeMaterials.YELLOW_STAR_SEED, 1)));
        assertEquals(Stage.BLUE_GIANT, CradleBalance.seedStage(stack(ForgeMaterials.BLUE_GIANT_SEED, 1)));
        assertNull(CradleBalance.seedStage(stack(ForgeMaterials.SUN_CORE, 1)));
        assertTrue(CradleBalance.wanted(Stage.YELLOW_STAR, stack(ForgeMaterials.SUN_CORE, 1)));
        assertFalse(CradleBalance.wanted(Stage.BLUE_GIANT, stack(ForgeMaterials.SUN_CORE, 1)));
        assertTrue(CradleBalance.wanted(Stage.PULSAR, stack(ForgeMaterials.DARK_MATTER, 1)));
        assertTrue(CradleBalance.wanted(Stage.BLUE_GIANT, stack(ForgeMaterials.NEUTRONIUM, 1)));
    }

    @Test
    void ignitionNeedsStructureClearSpaceSeedAndPaysTheNetwork() {
        FakeWorld world = new FakeWorld();
        world.surveyFormed = false;
        CradleCore core = new CradleCore(5, 0, 64, 0);
        tick(world, core, 2);
        assertEquals("incomplete", core.status());
        world.surveyFormed = true;
        world.surveyClear = false;
        core.nudgeSurvey();
        tick(world, core, 1);
        assertEquals("blocked", core.status());
        world.surveyClear = true;
        core.nudgeSurvey();
        tick(world, core, 1);
        assertEquals("noseed", core.status());
        core.setStack(CradleCore.SLOT_SEED, stack(ForgeMaterials.YELLOW_STAR_SEED, 1));
        tick(world, core, 2);
        assertEquals("noseed", core.status(), "a great cradle needs 3 seeds");
        core.setStack(CradleCore.SLOT_SEED, stack(ForgeMaterials.YELLOW_STAR_SEED, 3));
        tick(world, core, 1);
        assertEquals(Stage.IGNITING, core.stage());
        assertEquals(Stage.YELLOW_STAR, core.igniteTarget());
        assertNull(core.getStack(CradleCore.SLOT_SEED));
        assertEquals(3, core.ignitingSeed().stackSize);
        world.power = 1000;
        tick(world, core, 10);
        assertEquals("nopower", core.status());
        assertEquals(1000, world.drawn);
        world.power = 1_000_000;
        tick(world, core, 60);
        assertEquals(Stage.YELLOW_STAR, core.stage());
        assertEquals(200000L * 3, world.drawn);
        assertEquals(1, core.eventKind());
        assertTrue(world.sounds.contains("forge_complete"));
        // Free ignition when the server turns power off.
        ControllerConfig config = ControllerConfig.get()
            .copy();
        config.setPower(false);
        ControllerConfig.setGlobal(config);
        FakeWorld free = new FakeWorld();
        free.powerEnabled = false;
        CradleCore core2 = new CradleCore(3, 0, 64, 0);
        core2.setStack(CradleCore.SLOT_SEED, stack(ForgeMaterials.RED_DWARF_SEED, 1));
        tick(free, core2, 1 + CradleCore.IGNITE_TICKS);
        assertEquals(Stage.RED_DWARF, core2.stage());
        assertEquals(0, free.drawn);
    }

    @Test
    void redYellowAndBlueRatesLifetimesDayBonusAndFuel() {
        setSpeed(100);
        FakeWorld world = new FakeWorld();
        world.dayTime = 1000;
        CradleCore red = live(world, 3, Stage.RED_DWARF);
        world.given = 0;
        tick(world, red, 40);
        assertEquals(40 * 80, world.given);
        assertEquals(80L, red.rate());

        world.dayTime = 6000;
        CradleCore yellow = live(world, 3, Stage.YELLOW_STAR);
        world.given = 0;
        tick(world, yellow, 20);
        assertEquals(20 * 625, world.given, "yellow star gets the daylight bonus");
        world.dayTime = 18000;
        world.given = 0;
        tick(world, yellow, 20);
        assertEquals(20 * 500, world.given, "yellow star at night");
        yellow.setStack(CradleCore.SLOT_MATTER, stack(ForgeMaterials.SUN_CORE, 1));
        tick(world, yellow, 1);
        assertNotNull(yellow.getStack(CradleCore.SLOT_MATTER), "fuel cannot extend a full base lifetime");
        NBTTagCompound shortTag = new NBTTagCompound();
        yellow.writeNBT(shortTag);
        long cutLife = 40000L;
        shortTag.setLong("Life", cutLife);
        yellow.readNBT(shortTag);
        yellow.setStack(CradleCore.SLOT_MATTER, stack(ForgeMaterials.SUN_CORE, 1));
        tick(world, yellow, 1);
        assertNull(yellow.getStack(CradleCore.SLOT_MATTER), "a Sun Core adds 30 minutes when below base life");
        NBTTagCompound afterFuel = new NBTTagCompound();
        yellow.writeNBT(afterFuel);
        assertEquals(cutLife + CradleBalance.YELLOW_FUEL_MINUTES * 1200L, afterFuel.getLong("Life"));

        CradleCore blue = live(world, 3, Stage.BLUE_GIANT);
        world.given = 0;
        tick(world, blue, 20);
        assertEquals(20 * 2500, world.given);
        long blueBefore = blue.remaining();
        blue.setStack(CradleCore.SLOT_MATTER, stack(ForgeMaterials.NEUTRONIUM, 1));
        tick(world, blue, 1);
        assertNull(blue.getStack(CradleCore.SLOT_MATTER));
        tick(world, blue, 19);
        assertTrue(blue.remaining() < blueBefore, "Neutronium ages a Blue Giant 30 minutes earlier");
    }

    @Test
    void dyingFlagRedstoneAppearsInTheLastTenthOfLife() {
        setSpeed(100);
        FakeWorld world = new FakeWorld();
        world.powerEnabled = false;
        CradleCore core = ignited(world, 3, ForgeMaterials.RED_DWARF_SEED);
        setSpeed(1000000);
        // Red dwarf life is 1440 min = 86,400 s; at 10,000 clock ticks per tick it takes ~9 ticks.
        int guard = 0;
        while (!core.dying() && guard++ < 200) {
            tick(world, core, 1);
        }
        assertTrue(core.dying(), "dying flag turns on near the end");
        assertTrue(world.lastDying);
        assertEquals(1, world.redstoneUpdates);
        int before = world.redstoneUpdates;
        tick(world, core, 30);
        assertFalse(world.lastDying);
        assertTrue(world.redstoneUpdates > before);
    }

    @Test
    void supernovaHoldsWithBarrierAndFailsWithoutPower() {
        setSpeed(100);
        // Held supernova: power off makes the barrier free and yields 2 Neutronium per unit.
        for (int size : new int[] { 3, 5, 7 }) {
            FakeWorld world = new FakeWorld();
            world.powerEnabled = false;
            CradleCore core = ignited(world, size, ForgeMaterials.BLUE_GIANT_SEED);
            setSpeed(1000000);
            tick(world, core, 40);
            assertEquals(Stage.SUPERNOVA, core.stage());
            setSpeed(100);
            tick(world, core, CradleCore.SUPERNOVA_TICKS + 1);
            assertEquals(Stage.PULSAR, core.stage());
            // What was made waits in the cradle or has gone on to the network: together it is the whole yield.
            ItemStack waiting = core.getStack(CradleCore.SLOT_OUTPUT);
            Integer sent = world.items.get(ForgeMaterials.NEUTRONIUM);
            assertEquals(
                CradleBalance.SUPERNOVA_YIELD * core.mult(),
                (waiting == null ? 0 : waiting.stackSize) + (sent == null ? 0 : sent.intValue()));
            assertEquals(CradleCore.EVENT_NOVA_HELD, core.eventKind());
            assertTrue(world.bursts.contains(3));
        }

        FakeWorld failed = new FakeWorld();
        CradleCore core = ignited(failed, 3, ForgeMaterials.BLUE_GIANT_SEED);
        setSpeed(1000000);
        tick(failed, core, 40);
        assertEquals(Stage.SUPERNOVA, core.stage());
        setSpeed(100);
        failed.power = 0;
        tick(failed, core, CradleCore.SUPERNOVA_TICKS + 2);
        assertEquals(Stage.EMPTY, core.stage());
        assertEquals(CradleCore.EVENT_NOVA_LOST, core.eventKind());
        assertEquals(4, failed.destroyed.size(), "the four coils break");
        assertFalse(failed.exploded, "cradleBlast is off by default");
        assertTrue(failed.sounds.contains("forge_supernova"));

        ControllerConfig blast = ControllerConfig.get()
            .copy();
        blast.setPower(false);
        blast.setCradleBlast(true);
        ControllerConfig.setGlobal(blast);
        FakeWorld boom = new FakeWorld();
        CradleCore boomCore = ignited(boom, 5, ForgeMaterials.BLUE_GIANT_SEED);
        setSpeed(1000000);
        tick(boom, boomCore, 40);
        setSpeed(100);
        boom.surveyFormed = false;
        tick(boom, boomCore, 12);
        assertTrue(boom.exploded);
        assertEquals(8, boom.destroyed.size(), "the 4 obelisks of both blocks (2 high) break");
    }

    @Test
    void pulsarSpinDownFuelFullMoonCollapseAndBlackHoleBirth() {
        setSpeed(100);
        FakeWorld world = new FakeWorld();
        CradleCore core = live(world, 3, Stage.PULSAR);
        world.moonPhase = 0;
        world.given = 0;
        world.gameTime = 0;
        tick(world, core, 20);
        // Spin factor starts at 1.5, full moon x1.25, pulse-only half of the 40 tick cycle.
        assertTrue(world.given > 0);
        assertTrue(core.spinPercent() >= 0);
        core.setStack(CradleCore.SLOT_MATTER, stack(ForgeMaterials.NEUTRONIUM, 1));
        setSpeed(40000);
        tick(world, core, 60);
        assertNull(core.getStack(CradleCore.SLOT_MATTER), "Neutronium feed spins the pulsar up");
        setSpeed(100);
        core.setStack(CradleCore.SLOT_MATTER, stack(ForgeMaterials.DARK_MATTER, 4));
        tick(world, core, 1);
        assertEquals(Stage.COLLAPSE, core.stage());
        tick(world, core, CradleCore.COLLAPSE_TICKS);
        assertEquals(Stage.BLACK_HOLE, core.stage());
        assertEquals(CradleCore.EVENT_COLLAPSE, core.eventKind());
    }

    @Test
    void blackHoleEatsFilteredItemsAndFluidsMakesChrononAndEvaporates() {
        setSpeed(100);
        FakeWorld world = new FakeWorld();
        world.insertCapacity = 0; // force Chronon into the output slot
        ControllerConfig config = ControllerConfig.get()
            .copy();
        config.setPower(false);
        config.setCradleFoodPerChronon(40);
        ControllerConfig.setGlobal(config);
        CradleCore core = live(world, 3, Stage.BLACK_HOLE);
        core.setStack(CradleCore.SLOT_OUTPUT, null);
        world.given = 0;
        world.moonPhase = 4;
        world.items.put(ForgeMaterials.SUN_CORE, 400);
        core.setFilter(0, ForgeMaterials.SUN_CORE);
        world.gameTime = 9;
        tick(world, core, 40);
        assertEquals(
            300,
            world.items.get(ForgeMaterials.SUN_CORE)
                .intValue(),
            "100 items eaten in four feeds");
        ItemStack out = core.getStack(CradleCore.SLOT_OUTPUT);
        assertNotNull(out);
        assertEquals(ForgeMaterials.CHRONON, out.getItem());
        assertEquals(2, out.stackSize, "40 food items make one Chronon; 100 food units make two");
        assertEquals(2, core.chrononPerMinute());
        assertTrue(core.feedRate() > 0);
        assertEquals(2_000_000L, world.given, "40 ticks drain 1.6M pool FE with the new-moon 1.25x bonus");

        // No filter and no food: hunger grows with the star clock and the hole evaporates after 30 min.
        FakeWorld starving = new FakeWorld();
        CradleCore empty = live(starving, 3, Stage.BLACK_HOLE);
        setSpeed(1000000);
        tick(starving, empty, 5);
        assertEquals(Stage.EMPTY, empty.stage());
        assertEquals(CradleCore.EVENT_EVAPORATE, empty.eventKind());

        // devour is the terminal dump equivalent.
        FakeWorld devourWorld = new FakeWorld();
        CradleCore devour = live(devourWorld, 3, Stage.BLACK_HOLE);
        assertEquals(60000L, devour.devour(ForgeMaterials.DARK_MATTER, 3, devourWorld));
    }

    @Test
    void fluidCoreSetupUsesTheRightWorld() {
        // Separate case: a fluid filter only drains when the world knows the item as a fluid.
        setSpeed(100);
        ControllerConfig config = ControllerConfig.get()
            .copy();
        config.setPower(false);
        ControllerConfig.setGlobal(config);
        FakeWorld world = new FakeWorld();
        CradleCore core = live(world, 3, Stage.BLACK_HOLE);
        world.fluidItems.add(ForgeMaterials.SUN_CORE);
        world.fluidMb.put(ForgeMaterials.SUN_CORE, 1000L);
        core.setFilter(0, ForgeMaterials.SUN_CORE);
        world.gameTime = 9;
        tick(world, core, 1);
        assertEquals(0L, world.fluidMb.get(ForgeMaterials.SUN_CORE));
        assertEquals(1000L, world.drainedFluid);
    }

    @Test
    void interferenceRankingAndBlackHoleMerging() {
        setSpeed(100);
        FakeWorld world = new FakeWorld();
        CradleCore red = live(world, 3, Stage.RED_DWARF);
        CradleCore yellow = live(world, 3, Stage.YELLOW_STAR);
        red.setPosition(0, 64, 0);
        yellow.setPosition(2, 64, 0);
        world.loaded.add(red);
        world.loaded.add(yellow);
        tick(world, red, 20);
        tick(world, yellow, 20);
        assertEquals(500, red.interference(), "the weaker star gets half output near a stronger one");
        assertEquals(1000, yellow.interference());

        // Two black holes: the older one absorbs the younger up to cradleHoleMerges.
        ControllerConfig config = ControllerConfig.get()
            .copy();
        config.setPower(false);
        config.setCradleHoleMerges(1);
        config.setCradleRange(64);
        ControllerConfig.setGlobal(config);
        FakeWorld mergeWorld = new FakeWorld();
        CradleCore older = live(mergeWorld, 3, Stage.BLACK_HOLE);
        CradleCore younger = live(mergeWorld, 3, Stage.BLACK_HOLE);
        older.setPosition(0, 64, 0);
        younger.setPosition(3, 64, 0);
        // holeBorn is gameTime at collapse; make it deterministic and different.
        older = forceHoleBorn(mergeWorld, older, 100L);
        younger = forceHoleBorn(mergeWorld, younger, 200L);
        mergeWorld.loaded.add(older);
        mergeWorld.loaded.add(younger);
        tick(mergeWorld, older, 20);
        tick(mergeWorld, younger, 20);
        assertEquals(Stage.BLACK_HOLE, older.stage());
        assertEquals(Stage.EMPTY, younger.stage());
        assertEquals(1, older.merges());
        assertTrue(older.merged());
        assertTrue(older.holeCap() > CradleBalance.HOLE_MAX_FE_PER_TICK);
    }

    private static CradleCore forceHoleBorn(FakeWorld world, CradleCore core, long born) {
        NBTTagCompound tag = new NBTTagCompound();
        core.writeNBT(tag);
        tag.setLong("HoleBorn", born);
        core.readNBT(tag);
        return core;
    }

    @Test
    void keepBurningPullsOrOrdersSeedsAndFuel() {
        setSpeed(100);
        FakeWorld world = new FakeWorld();
        CradleCore core = new CradleCore(3, 0, 64, 0);
        core.cycleKeep(); // RED_DWARF
        assertEquals(Stage.RED_DWARF, core.keepSeed());
        world.items.put(ForgeMaterials.RED_DWARF_SEED, 1);
        tick(world, core, 20);
        assertEquals(1, core.getStack(CradleCore.SLOT_SEED).stackSize);
        assertEquals("pulled|" + CradleItems.id(ForgeMaterials.RED_DWARF_SEED), core.keepNote());
        assertTrue(world.items.isEmpty());

        FakeWorld orderWorld = new FakeWorld();
        CradleCore orderCore = new CradleCore(3, 0, 64, 0);
        orderCore.cycleKeep();
        orderWorld.orderResult = true;
        tick(orderWorld, orderCore, 20);
        assertTrue(
            orderCore.keepNote()
                .startsWith("ordered|"));
        assertEquals(
            1,
            orderWorld.orderCalls.get(ForgeMaterials.RED_DWARF_SEED)
                .intValue());

        FakeWorld missing = new FakeWorld();
        CradleCore missingCore = new CradleCore(3, 0, 64, 0);
        missingCore.cycleKeep();
        missing.orderResult = false;
        missing.networkOnline = false;
        tick(missing, missingCore, 20);
        assertEquals("offline", missingCore.keepNote());
    }

    @Test
    void whatStayedInTheOutputGoesOutWhenThereIsRoomAgain() {
        FakeWorld world = new FakeWorld();
        world.insertCapacity = 0;
        CradleCore core = live(world, 3, Stage.EMPTY);
        core.setStack(CradleCore.SLOT_OUTPUT, new ItemStack(ForgeMaterials.NEUTRONIUM, 30));
        tick(world, core, 40);
        assertEquals(30, core.getStack(CradleCore.SLOT_OUTPUT).stackSize);
        world.insertCapacity = 12;
        tick(world, core, 20);
        assertEquals(18, core.getStack(CradleCore.SLOT_OUTPUT).stackSize);
        assertEquals(Integer.valueOf(12), world.items.get(ForgeMaterials.NEUTRONIUM));
        world.insertCapacity = 1000;
        tick(world, core, 20);
        assertEquals(Integer.valueOf(30), world.items.get(ForgeMaterials.NEUTRONIUM));
    }

    @Test
    void orderFoodRequestsOnlyAFilteredHoleThatIsHungry() {
        setSpeed(100);
        ControllerConfig config = ControllerConfig.get()
            .copy();
        config.setPower(false);
        ControllerConfig.setGlobal(config);
        FakeWorld world = new FakeWorld();
        world.insertCapacity = 0;
        CradleCore core = live(world, 3, Stage.BLACK_HOLE);
        core.setFilter(0, ForgeMaterials.DARK_MATTER);
        core.toggleOrderFood();
        assertTrue(core.orderFood());
        world.items.clear();
        world.orderResult = true;
        world.gameTime = 9;
        tick(world, core, 20);
        assertEquals("ordered|" + CradleItems.id(ForgeMaterials.DARK_MATTER), core.foodNote());
        assertEquals(
            1,
            world.orderCalls.get(ForgeMaterials.DARK_MATTER)
                .intValue());
        // An item already in the network needs no order.
        FakeWorld stocked = new FakeWorld();
        CradleCore stockedCore = live(stocked, 3, Stage.BLACK_HOLE);
        stockedCore.setFilter(0, ForgeMaterials.DARK_MATTER);
        stockedCore.toggleOrderFood();
        stocked.items.put(ForgeMaterials.DARK_MATTER, 100);
        tick(stocked, stockedCore, 20);
        assertEquals("stocked", stockedCore.foodNote());
        assertTrue(stocked.orderCalls.isEmpty());
    }

    @Test
    void inventoryRulesAutomationDrainAndNbtRoundTrip() {
        CradleCore core = new CradleCore(5, 4, 65, -3);
        assertTrue(core.isItemValidForSlot(CradleCore.SLOT_SEED, stack(ForgeMaterials.RED_DWARF_SEED, 1)));
        assertFalse(core.isItemValidForSlot(CradleCore.SLOT_SEED, stack(ForgeMaterials.SUN_CORE, 1)));
        assertTrue(core.isItemValidForSlot(CradleCore.SLOT_MATTER, stack(ForgeMaterials.SUN_CORE, 1)));
        assertFalse(core.isItemValidForSlot(CradleCore.SLOT_OUTPUT, stack(ForgeMaterials.CHRONON, 1)));
        assertTrue(core.canInsertAutomation(CradleCore.SLOT_MATTER, stack(ForgeMaterials.SUN_CORE, 1)));
        assertFalse(core.canInsertAutomation(CradleCore.SLOT_MATTER, stack(ForgeMaterials.DARK_MATTER, 1)));
        assertTrue(core.canExtractAutomation(CradleCore.SLOT_OUTPUT));
        assertFalse(core.canExtractAutomation(CradleCore.SLOT_SEED));

        core.setStack(0, new ItemStack(testItem, 3, 0));
        core.setStack(1, new ItemStack(testItem, 5, 0));
        core.setStack(2, new ItemStack(testItem, 2, 0));
        core.setFilter(0, filterItem);
        core.setFilter(3, testItem);
        core.toggleFeeding();
        core.cycleKeep();
        core.cycleKeep(); // YELLOW_STAR
        core.toggleOrderFood();
        core.setFilter(4, filterItem);

        NBTTagCompound tag = new NBTTagCompound();
        core.writeNBT(tag);
        CradleCore copy = new CradleCore(3, 0, 0, 0);
        copy.readNBT(tag);
        assertEquals(5, copy.buildSize());
        assertEquals(3, copy.getStack(0).stackSize);
        assertEquals(5, copy.getStack(1).stackSize);
        assertEquals(2, copy.getStack(2).stackSize);
        assertEquals(
            testItem,
            copy.getStack(0)
                .getItem());
        assertEquals(filterItem, copy.filter(0));
        assertNull(copy.filter(1));
        assertEquals(testItem, copy.filter(3));
        assertEquals(filterItem, copy.filter(4));
        assertFalse(copy.feeding());
        assertEquals(Stage.YELLOW_STAR, copy.keepSeed());
        assertTrue(copy.orderFood());

        List<ItemStack> drops = core.drainAll();
        assertEquals(3, drops.size());
        assertTrue(
            core.drainAll()
                .isEmpty(),
            "draining twice never duplicates the items");
        assertNull(core.getStack(0));
        core.setStack(2, new ItemStack(testItem, 5, 0));
        originals(core);
    }

    private static void originals(CradleCore core) {
        CradleCore clone = new CradleCore(3, 0, 0, 0);
        NBTTagCompound tag = new NBTTagCompound();
        core.writeNBT(tag);
        clone.readNBT(tag);
        assertEquals(core.getStack(2).stackSize, clone.getStack(2).stackSize);
    }

    @Test
    void powerBufferWaitsAndPushesOutWithoutLoss() {
        setSpeed(100);
        FakeWorld world = new FakeWorld();
        CradleCore core = live(world, 3, Stage.RED_DWARF);
        world.giveCapacity = 0;
        world.pushCapacity = 0;
        tick(world, core, 30);
        assertTrue(core.buffer() > 0L);
        long buffered = core.buffer();
        world.pushCapacity = 1000;
        tick(world, core, 1);
        assertTrue(world.pushed > 0L, "surplus goes to adjacent machines first");
        assertTrue(core.buffer() < buffered + 80L);
        world.pushCapacity = 0;
        world.giveCapacity = 1_000_000;
        tick(world, core, 1);
        assertTrue(world.given > 0L, "otherwise the network takes it");
    }

    // ------------------------------------------------------------------ fake world

    private static final class FakeWorld implements CradleWorld {

        boolean surveyFormed = true;
        boolean surveyClear = true;
        boolean blocked;
        int missingDecks;
        int missingPillars;
        boolean formedApplied;
        boolean invalidated;
        int syncs;
        boolean redstoneChanged;
        boolean lastDying;
        int redstoneUpdates;
        boolean exploded;
        List<ItemStack> drops = new ArrayList<ItemStack>();
        List<int[]> destroyed = new ArrayList<int[]>();
        List<String> sounds = new ArrayList<String>();
        List<Integer> bursts = new ArrayList<Integer>();
        List<String> logs = new ArrayList<String>();
        Map<Item, Integer> items = new LinkedHashMap<Item, Integer>();
        Map<Item, Long> fluidMb = new LinkedHashMap<Item, Long>();
        Set<Item> fluidItems = new HashSet<Item>();
        Map<Item, Integer> orderCalls = new LinkedHashMap<Item, Integer>();
        Map<Item, Boolean> orderBusy = new LinkedHashMap<Item, Boolean>();
        List<CradleCore> loaded = new ArrayList<CradleCore>();
        boolean orderResult = true;
        boolean powerEnabled = true;
        long power = 1_000_000_000L;
        long drawn;
        long giveCapacity = 1_000_000_000L;
        long given;
        long pushCapacity;
        long pushed;
        long stored;
        long netKey = 77L;
        boolean network = true;
        boolean networkOnline = true;
        long insertCapacity = 1_000_000_000L;
        long drainedFluid;
        long gameTime;
        long dayTime = 6000L;
        int moonPhase;
        boolean loadedFlag = true;

        @Override
        public boolean blockLoaded(int x, int y, int z) {
            return loadedFlag;
        }

        @Override
        public long gameTime() {
            return gameTime;
        }

        @Override
        public long dayTime() {
            return dayTime;
        }

        @Override
        public int moonPhase() {
            return moonPhase;
        }

        @Override
        public boolean powerEnabled() {
            return powerEnabled;
        }

        @Override
        public Formation survey() {
            return Formation.of(surveyFormed, surveyClear, missingDecks, missingPillars, blocked);
        }

        @Override
        public void applyFormed(boolean formed) {
            formedApplied = formed;
        }

        @Override
        public void invalidateNetwork() {
            invalidated = true;
        }

        @Override
        public void sync() {
            syncs++;
        }

        @Override
        public void updateRedstone(boolean dying) {
            redstoneChanged = true;
            lastDying = dying;
            redstoneUpdates++;
        }

        @Override
        public void playSound(String key, double x, double y, double z, float volume, float pitch) {
            sounds.add(key);
        }

        @Override
        public void burstAt(double x, double y, double z, int kind) {
            bursts.add(Integer.valueOf(kind));
        }

        @Override
        public void dropItem(double x, double y, double z, ItemStack stack) {
            drops.add(stack.copy());
        }

        @Override
        public void destroyPart(int dx, int dy, int dz) {
            destroyed.add(new int[] { dx, dy, dz });
        }

        @Override
        public void explode() {
            exploded = true;
        }

        @Override
        public void log(String area, String message) {
            logs.add(area + ":" + message);
        }

        @Override
        public boolean hasNetwork() {
            return network;
        }

        @Override
        public boolean networkOnline() {
            return networkOnline;
        }

        @Override
        public boolean hasPowerSource() {
            return power > 0L;
        }

        @Override
        public long drawPower(long wanted, boolean simulate) {
            long got = Math.min(Math.max(0L, wanted), Math.max(0L, power));
            if (!simulate && got > 0L) {
                power -= got;
                drawn += got;
            }
            return got;
        }

        @Override
        public long givePower(long amount) {
            long got = Math.min(Math.max(0L, amount), Math.max(0L, giveCapacity));
            if (got > 0L) {
                giveCapacity -= got;
                given += got;
            }
            return got;
        }

        @Override
        public long pushOut(long amount) {
            long got = Math.min(Math.max(0L, amount), Math.max(0L, pushCapacity));
            if (got > 0L) {
                pushCapacity -= got;
                pushed += got;
            }
            return got;
        }

        @Override
        public long powerStored() {
            return stored;
        }

        @Override
        public long networkKey() {
            return netKey;
        }

        @Override
        public List<CradleCore> loadedCradles() {
            return loaded;
        }

        @Override
        public boolean isFluidItem(Item item) {
            return fluidItems.contains(item);
        }

        @Override
        public long drainFluid(Item containerItem, long amountMb, boolean simulate) {
            Long have = fluidMb.get(containerItem);
            if (have == null || have.longValue() <= 0L) {
                return 0L;
            }
            long got = Math.min(amountMb, have.longValue());
            if (!simulate && got > 0L) {
                fluidMb.put(containerItem, Long.valueOf(have.longValue() - got));
                drainedFluid += got;
            }
            return got;
        }

        @Override
        public ItemStack extractNetwork(Item item, int max) {
            Integer have = items.get(item);
            if (have == null || have.intValue() <= 0 || max <= 0) {
                return null;
            }
            int take = Math.min(max, have.intValue());
            if (take <= 0) {
                return null;
            }
            int left = have.intValue() - take;
            if (left <= 0) {
                items.remove(item);
            } else {
                items.put(item, Integer.valueOf(left));
            }
            return new ItemStack(item, take, 0);
        }

        @Override
        public long countNetworkItem(Item item) {
            Integer have = items.get(item);
            return have == null ? 0L : have.longValue();
        }

        @Override
        public ItemStack insertNetwork(ItemStack stack) {
            if (stack == null || stack.stackSize <= 0) {
                return null;
            }
            int accepted = (int) Math.min(stack.stackSize, Math.min(Integer.MAX_VALUE, insertCapacity));
            if (accepted > 0) {
                Integer have = items.get(stack.getItem());
                items.put(stack.getItem(), Integer.valueOf((have == null ? 0 : have.intValue()) + accepted));
                insertCapacity -= accepted;
            }
            if (accepted >= stack.stackSize) {
                return null;
            }
            ItemStack remainder = stack.copy();
            remainder.stackSize = stack.stackSize - accepted;
            return remainder;
        }

        @Override
        public boolean orderBusy(Item item) {
            Boolean value = orderBusy.get(item);
            return value != null && value.booleanValue();
        }

        @Override
        public boolean orderItem(Item item, int amount) {
            Integer have = orderCalls.get(item);
            orderCalls.put(item, Integer.valueOf((have == null ? 0 : have.intValue()) + 1));
            return orderResult;
        }
    }
}
