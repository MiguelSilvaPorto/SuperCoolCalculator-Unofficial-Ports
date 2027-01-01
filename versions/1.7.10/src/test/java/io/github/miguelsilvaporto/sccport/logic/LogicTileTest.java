package io.github.miguelsilvaporto.sccport.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.BlockStorageConnector;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageConnector;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.processing.BlockProcessingCalculator;
import io.github.miguelsilvaporto.sccport.processing.TileEntityProcessingCalculator;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import sun.misc.Unsafe;

class LogicTileTest {

    private static final UUID OWNER = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID OTHER = UUID.fromString("44444444-4444-4444-4444-444444444444");
    private static final ItemKey RUBY_KEY = ItemKey.of(LogicTestSupport.stack(LogicTestSupport.RUBY, 1));
    private static final ItemKey GEM_KEY = ItemKey.of(LogicTestSupport.stack(LogicTestSupport.EMERALD_TEST, 1));

    private LogicTestWorld world;
    private TileEntityLogicCalculator tile;
    private TileEntityChest chest;
    private EntityPlayer actor;

    @BeforeAll
    static void mapTileEntity() {
        try {
            net.minecraft.tileentity.TileEntity
                .addMapping(TileEntityLogicCalculator.class, "scc_logic:logic_calculator");
        } catch (IllegalArgumentException alreadyMapped) {
            // Another test or the mod registered it first.
        }
    }

    @BeforeEach
    void setUp() {
        NetworkCache.clear();
        LogicRadio.clear();
        LogicJobLog.clear();
        LogicOrders.shutdown();
        world = LogicTestWorld.create();
        tile = new TileEntityLogicCalculator();
        world.putTile(0, 64, 0, LogicBlocks.block(), ForgeDirection.NORTH.ordinal(), tile);
        world.putTile(1, 64, 0, new BlockCable(), BlockCable.META_CABLE, new TileEntityCable(true));
        int east = ForgeDirection.EAST.ordinal();
        world.putTile(2, 64, 0, new BlockStorageConnector(), east, new TileEntityStorageConnector(east));
        chest = new TileEntityChest();
        world.putTile(3, 64, 0, LogicTestSupport.CHEST_BLOCK, 0, chest);
        // a crafting step needs a Calculation Crafter in the network
        world.putTile(
            1,
            65,
            0,
            new io.github.miguelsilvaporto.sccport.crafter.BlockCalculationCrafter(
                io.github.miguelsilvaporto.sccport.tier.SccTier.BASIC),
            0,
            new io.github.miguelsilvaporto.sccport.crafter.TileEntityCalculationCrafter());
        NetworkCache.clear();
        actor = fakePlayer(null);
    }

    @AfterEach
    void tearDown() {
        NetworkCache.clear();
        LogicRadio.clear();
        LogicJobLog.clear();
        LogicOrders.shutdown();
    }

    private void apply(LogicPlan plan) {
        String error = tile.applyFromEditor(actor, plan.encode());
        assertNull(error, plan.encode());
    }

    private LogicPlan plan() {
        return new LogicPlan();
    }

    private static LogicPlan.Node add(LogicPlan plan, int id, String type) {
        LogicPlan.Node node = new LogicPlan.Node(id, type, 0, 0);
        plan.nodes.add(node);
        return node;
    }

    private static void link(LogicPlan plan, int from, int out, int to, int in) {
        plan.links.add(new LogicPlan.Link(from, out, to, in));
    }

    private void eval(long now) {
        tile.evaluateForTests(now, true);
    }

    private int count(TileEntityChest inventory, Item item) {
        int total = 0;
        for (int i = 0; i < inventory.getSizeInventory(); i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (stack != null && stack.getItem() == item) {
                total += stack.stackSize;
            }
        }
        return total;
    }

    private void setSlot(TileEntityChest inventory, int slot, Item item, int count) {
        inventory.setInventorySlotContents(slot, count <= 0 ? null : new ItemStack(item, count, 0));
    }

    private static EntityPlayer fakePlayer(UUID id) {
        try {
            Field unsafeField = Unsafe.class.getDeclaredField("theUnsafe");
            unsafeField.setAccessible(true);
            Unsafe unsafe = (Unsafe) unsafeField.get(null);
            EntityPlayer player = (EntityPlayer) unsafe.allocateInstance(EntityPlayerMP.class);
            Field unique = net.minecraft.entity.Entity.class.getDeclaredField("entityUniqueID");
            unique.setAccessible(true);
            unique.set(player, id);
            return player;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void logicMathSourcesAndTimersEvaluateWithOriginalRules() {
        LogicPlan plan = plan();
        LogicPlan.Node compareLt = add(plan, 1, "compare");
        compareLt.params.put("op", "<");
        compareLt.params.put("a", "2");
        compareLt.params.put("b", "3");
        LogicPlan.Node compareGe = add(plan, 2, "compare");
        compareGe.params.put("op", ">=");
        compareGe.params.put("a", "3");
        compareGe.params.put("b", "3");
        LogicPlan.Node compareNe = add(plan, 3, "compare");
        compareNe.params.put("op", "!=");
        compareNe.params.put("a", "4");
        compareNe.params.put("b", "4");
        LogicPlan.Node and = add(plan, 4, "and");
        and.params.put("a", "1");
        and.params.put("b", "0");
        LogicPlan.Node or = add(plan, 5, "or");
        or.params.put("a", "0");
        or.params.put("b", "2");
        LogicPlan.Node xor = add(plan, 6, "xor");
        xor.params.put("a", "1");
        xor.params.put("b", "0");
        LogicPlan.Node not = add(plan, 7, "not");
        not.params.put("a", "1");
        LogicPlan.Node addSat = add(plan, 8, "math");
        addSat.params.put("op", "+");
        addSat.params.put("a", Long.toString(Long.MAX_VALUE));
        addSat.params.put("b", "10");
        LogicPlan.Node subSat = add(plan, 9, "math");
        subSat.params.put("op", "-");
        subSat.params.put("a", Long.toString(Long.MIN_VALUE));
        subSat.params.put("b", "1");
        LogicPlan.Node mulSat = add(plan, 10, "math");
        mulSat.params.put("op", "*");
        mulSat.params.put("a", "5");
        mulSat.params.put("b", "6");
        LogicPlan.Node divZero = add(plan, 11, "math");
        divZero.params.put("op", "/");
        divZero.params.put("a", "10");
        divZero.params.put("b", "0");
        LogicPlan.Node divMin = add(plan, 12, "math");
        divMin.params.put("op", "/");
        divMin.params.put("a", Long.toString(Long.MIN_VALUE));
        divMin.params.put("b", "-1");
        LogicPlan.Node min = add(plan, 13, "math");
        min.params.put("op", "min");
        min.params.put("a", "8");
        min.params.put("b", "-2");
        LogicPlan.Node max = add(plan, 14, "math");
        max.params.put("op", "max");
        max.params.put("a", "8");
        max.params.put("b", "-2");
        LogicPlan.Node clk = add(plan, 15, "clock");
        clk.params.put("secs", "1");
        LogicPlan.Node day = add(plan, 16, "daytime");
        day.params.put("night", "0");
        LogicPlan.Node night = add(plan, 17, "daytime");
        night.params.put("night", "1");
        LogicPlan.Node edge = add(plan, 18, "edge");
        edge.params.put("in", "1");
        LogicPlan.Node latch = add(plan, 19, "latch");
        latch.params.put("set", "1");
        latch.params.put("reset", "0");
        LogicPlan.Node counter = add(plan, 20, "counter");
        counter.params.put("in", "1");
        counter.params.put("reset", "0");
        LogicPlan.Node delay = add(plan, 21, "delay");
        delay.params.put("in", "1");
        delay.params.put("secs", "1");
        LogicPlan.Node blink = add(plan, 22, "blink");
        blink.params.put("on", "1");
        blink.params.put("high", "2");
        blink.params.put("low", "2");
        LogicPlan.Node display = add(plan, 23, "display");
        link(plan, 1, 0, 23, 0);
        apply(plan);
        assertTrue(tile.everyTick());

        world.time = 0;
        eval(0);
        assertEquals(1, tile.valueOf(1));
        assertEquals(1, tile.valueOf(2));
        assertEquals(0, tile.valueOf(3));
        assertEquals(0, tile.valueOf(4));
        assertEquals(1, tile.valueOf(5));
        assertEquals(1, tile.valueOf(6));
        assertEquals(0, tile.valueOf(7));
        assertEquals(Long.MAX_VALUE, tile.valueOf(8));
        assertEquals(Long.MIN_VALUE, tile.valueOf(9));
        assertEquals(30, tile.valueOf(10));
        assertEquals(0, tile.valueOf(11));
        assertEquals(Long.MAX_VALUE, tile.valueOf(12));
        assertEquals(-2, tile.valueOf(13));
        assertEquals(8, tile.valueOf(14));
        assertEquals(1, tile.valueOf(15));
        assertEquals(1, tile.valueOf(16));
        assertEquals(0, tile.valueOf(17));
        assertEquals(1, tile.valueOf(18));
        assertEquals(1, tile.valueOf(19));
        assertEquals(1, tile.valueOf(20));
        assertEquals(0, tile.valueOf(21));
        assertEquals(1, tile.valueOf(22));
        assertEquals(1, tile.valueOf(23));

        // edge is one tick, clock falls after 10 ticks, blink toggles every 2 ticks.
        eval(1);
        assertEquals(0, tile.valueOf(18));
        assertEquals(0, tile.valueOf(15));
        assertEquals(1, tile.valueOf(22));
        eval(2);
        assertEquals(0, tile.valueOf(22));
        eval(10);
        assertEquals(0, tile.valueOf(15));
        eval(19);
        assertEquals(0, tile.valueOf(15));
        eval(20);
        assertEquals(1, tile.valueOf(15));
        eval(20);
        assertEquals(1, tile.valueOf(21));
        // delay input goes 0 and remains 1 until the full second passes.
        tile.plan()
            .node(21).params.put("in", "0");
        tile.plan()
            .node(18).params.put("in", "0");
        eval(21);
        assertEquals(1, tile.valueOf(21));
        eval(41);
        assertEquals(0, tile.valueOf(21));
        // latch resets, counter counts rising edges only.
        tile.plan()
            .node(19).params.put("reset", "1");
        eval(42);
        assertEquals(0, tile.valueOf(19));
        tile.plan()
            .node(19).params.put("reset", "0");
        tile.plan()
            .node(20).params.put("in", "0");
        eval(43);
        assertEquals(1, tile.valueOf(20));
        tile.plan()
            .node(20).params.put("in", "1");
        eval(44);
        assertEquals(2, tile.valueOf(20));
        tile.plan()
            .node(20).params.put("reset", "1");
        eval(45);
        assertEquals(0, tile.valueOf(20));
        tile.plan()
            .node(22).params.put("on", "0");
        eval(46);
        assertEquals(0, tile.valueOf(22));
        // daytime source flips at 12000 ticks
        world.time = 12000;
        eval(12000);
        assertEquals(0, tile.valueOf(16));
        assertEquals(1, tile.valueOf(17));
    }

    @Test
    void sourceNodesReadStockAndReportMissingInputs() {
        setSlot(chest, 0, LogicTestSupport.RUBY, 17);
        setSlot(chest, 1, LogicTestSupport.EMERALD_TEST, 4);
        LogicPlan plan = plan();
        LogicPlan.Node stock = add(plan, 1, "stock");
        stock.params.put("item", "logic_test:ruby");
        LogicPlan.Node stockEm = add(plan, 2, "stock");
        stockEm.params.put("item", "logic_test:gem");
        LogicPlan.Node bad = add(plan, 3, "stock");
        bad.params.put("item", "missingmod:nothing");
        LogicPlan.Node blank = add(plan, 4, "stock");
        LogicPlan.Node onorder = add(plan, 5, "onorder");
        onorder.params.put("item", "logic_test:ruby");
        LogicPlan.Node power = add(plan, 6, "power");
        LogicPlan.Node jobs = add(plan, 7, "jobs");
        LogicPlan.Node player = add(plan, 8, "player");
        apply(plan);
        world.time = 100;
        eval(100);
        assertEquals(17, tile.valueOf(1));
        assertEquals(4, tile.valueOf(2));
        assertEquals(0, tile.valueOf(3));
        assertEquals("noitem", tile.errorOf(3));
        assertEquals(0, tile.valueOf(4));
        assertEquals("noitem", tile.errorOf(4));
        assertEquals(0, tile.valueOf(5));
        assertNull(tile.errorOf(5));
        assertEquals(0, tile.valueOf(6));
        assertEquals(0, tile.valueOf(7));
        assertEquals(0, tile.valueOf(8));
        // destructive read path is read-only: chest still has its items
        assertEquals(17, count(chest, LogicTestSupport.RUBY));

        // invalid item text is rejected as noitem, non-item fluid surplus is nofluid
        LogicPlan fluid = plan();
        LogicPlan.Node surplus = add(fluid, 1, "surplus");
        surplus.params.put("item", "missing:fluid");
        surplus.params.put("on", "1");
        surplus.params.put("side", "west");
        LogicPlan.Node order = add(fluid, 2, "order");
        order.params.put("item", "missing:nothing");
        order.params.put("on", "1");
        apply(fluid);
        eval(110);
        assertEquals("noitem", tile.errorOf(1));
        assertEquals("noitem", tile.errorOf(2));
    }

    @Test
    void redstoneInputOutputAndNeighboursUseDirectionOrdinals() {
        LogicPlan plan = plan();
        LogicPlan.Node input = add(plan, 1, "redstone");
        LogicPlan.Node out = add(plan, 2, "redstone_out");
        out.params.put("side", "north");
        out.params.put("mode", "switch");
        LogicPlan.Node level = add(plan, 3, "redstone_out");
        level.params.put("side", "east");
        level.params.put("mode", "level");
        level.params.put("in", "7");
        link(plan, 1, 0, 2, 0);
        apply(plan);
        // Redstone comes from the block north of the calculator (0,64,-1) queried with side
        // = direction from calculator to neighbour (north = 2).
        world.setIndirectPower(0, 64, -1, ForgeDirection.NORTH.ordinal(), 9);
        eval(10);
        assertEquals(9, tile.valueOf(1));
        assertEquals(15, tile.signal(ForgeDirection.NORTH.ordinal()));
        assertEquals(0, tile.signal(ForgeDirection.SOUTH.ordinal()));
        assertEquals(7, tile.signal(ForgeDirection.EAST.ordinal()));
        assertTrue(world.notifications > 0);

        // output disappears when input is removed
        world.setIndirectPower(0, 64, -1, ForgeDirection.NORTH.ordinal(), 0);
        eval(20);
        assertEquals(0, tile.signal(ForgeDirection.NORTH.ordinal()));
        assertEquals(7, tile.signal(ForgeDirection.EAST.ordinal()));
        // direct output does not read back into its own redstone source
        LogicPlan self = plan();
        LogicPlan.Node selfOut = add(self, 1, "redstone_out");
        selfOut.params.put("side", "north");
        LogicPlan.Node selfIn = add(self, 2, "redstone");
        selfOut.params.put("in", "1");
        apply(self);
        eval(30);
        eval(35);
        assertEquals(0, tile.valueOf(2));
    }

    @Test
    void radioSendAndReceiveUseOwnerScopeChannelsAndFreshness() {
        world.putTile(4, 64, 0, LogicBlocks.block(), 2, new TileEntityLogicCalculator());
        TileEntityLogicCalculator receiver = (TileEntityLogicCalculator) world.getTileEntity(4, 64, 0);
        LogicPlan sendPlan = plan();
        LogicPlan.Node value = add(sendPlan, 1, "const");
        value.params.put("value", "8");
        LogicPlan.Node tx = add(sendPlan, 2, "radio_tx");
        tx.params.put("channel", " Alarm ");
        link(sendPlan, 1, 0, 2, 0);
        tile.setOwner(OWNER);
        receiver.setOwner(OWNER);
        assertNull(tile.applyFromEditor(null, sendPlan.encode()));
        LogicPlan recvPlan = plan();
        LogicPlan.Node rx = add(recvPlan, 1, "radio_rx");
        rx.params.put("channel", "alarm");
        assertNull(receiver.applyFromEditor(null, recvPlan.encode()));
        world.time = 100;
        eval(100);
        receiver.evaluateForTests(100, true);
        assertEquals(8, receiver.valueOf(1));
        world.time = 125;
        receiver.evaluateForTests(125, true);
        assertEquals(8, receiver.valueOf(1));
        world.time = 126;
        receiver.evaluateForTests(126, true);
        assertEquals(0, receiver.valueOf(1));
        // different owner scope does not receive
        receiver.setOwner(OTHER);
        world.time = 200;
        eval(200);
        receiver.evaluateForTests(200, true);
        assertEquals(0, receiver.valueOf(1));
        // blank channel is an error and does not send
        LogicPlan blank = plan();
        LogicPlan.Node bad = add(blank, 1, "radio_tx");
        bad.params.put("channel", " ");
        bad.params.put("in", "5");
        tile.setOwner(OWNER);
        assertNull(tile.applyFromEditor(null, blank.encode()));
        receiver.setOwner(OWNER);
        eval(300);
        assertEquals("nochannel", tile.errorOf(1));
        LogicPlan blankRx = plan();
        LogicPlan.Node rxBad = add(blankRx, 1, "radio_rx");
        rxBad.params.put("channel", "");
        receiver.applyFromEditor(null, blankRx.encode());
        receiver.evaluateForTests(300, true);
        assertEquals("nochannel", receiver.errorOf(1));
    }

    @Test
    void processingCalculatorMachineAndCalcNodes() {
        BlockProcessingCalculator processorBlock = new BlockProcessingCalculator(SccTier.BASIC);
        int east = ForgeDirection.EAST.ordinal();
        TileEntityProcessingCalculator processor = new TileEntityProcessingCalculator();
        world.putTile(1, 64, 0, processorBlock, east, processor);
        TileEntityChest machine = new TileEntityChest();
        world.putTile(2, 64, 0, LogicTestSupport.CHEST_BLOCK, 0, machine);
        world.putTile(3, 64, 0, new BlockCable(), BlockCable.META_CABLE, new TileEntityCable(true));
        world.putTile(4, 64, 0, LogicTestSupport.CHEST_BLOCK, 0, chest);
        NetworkCache.clear();
        for (int slot = 0; slot < 5; slot++) {
            setSlot(machine, slot, LogicTestSupport.RUBY, 64);
        }
        LogicPlan plan = plan();
        LogicPlan.Node calc = add(plan, 1, "calc");
        calc.params.put("pos", "1,64,0");
        calc.params.put("on", "0");
        LogicPlan.Node idle = add(plan, 2, "machine");
        idle.params.put("pos", "1,64,0");
        idle.params.put("what", "idle");
        LogicPlan.Node fill = add(plan, 3, "machine");
        fill.params.put("pos", "1,64,0");
        fill.params.put("what", "fill");
        LogicPlan.Node full = add(plan, 4, "machine");
        full.params.put("pos", "1,64,0");
        full.params.put("what", "full");
        LogicPlan.Node gone = add(plan, 5, "machine");
        gone.params.put("pos", "9,64,0");
        apply(plan);
        world.time = 100;
        eval(100);
        assertEquals(0, tile.valueOf(1));
        assertTrue(processor.logicPaused());
        assertEquals(1, tile.valueOf(2));
        assertEquals(18, tile.valueOf(3));
        assertEquals(0, tile.valueOf(4));
        processor.setExternalTask(true, "working", "", 0, 0, 0, 0);
        world.time = 105;
        eval(105);
        assertEquals(0, tile.valueOf(2));
        assertNull(tile.errorOf(2));
        assertNull(tile.errorOf(3));
        assertEquals("calcgone", tile.errorOf(5));
        LogicPlan badPlan = plan();
        LogicPlan.Node badPos = add(badPlan, 1, "machine");
        badPos.params.put("pos", "bad");
        LogicPlan.Node badCalc = add(badPlan, 2, "calc");
        badCalc.params.put("pos", "bad");
        LogicPlan badResult = LogicPlan.decode(badPlan.encode());
        assertEquals("params", badResult.validate());
        // Switching calc on releases the hold and returns 1.
        tile.plan()
            .node(1).params.put("on", "1");
        world.time = 110;
        eval(110);
        assertEquals(1, tile.valueOf(1));
        assertFalse(processor.logicPaused());
        // full machine container yields 100%
        TileEntityChest fullChest = machine;
        for (int slot = 0; slot < fullChest.getSizeInventory(); slot++) {
            setSlot(fullChest, slot, LogicTestSupport.RUBY, 64);
        }
        world.time = 120;
        eval(120);
        assertEquals(100, tile.valueOf(3));
        assertEquals(1, tile.valueOf(4));
        // processor gone from the network: calcgone
        world.removeBlock(1, 64, 0);
        NetworkCache.clear();
        world.time = 130;
        eval(130);
        assertEquals("calcgone", tile.errorOf(1));
    }

    @Test
    void surplusMovesConservesAndDestroyRemovesItems() {
        setSlot(chest, 0, LogicTestSupport.RUBY, 20);
        setSlot(chest, 1, LogicTestSupport.EMERALD_TEST, 5);
        TileEntityChest target = new TileEntityChest();
        world.putTile(-1, 64, 0, LogicTestSupport.CHEST_BLOCK, 0, target);
        LogicPlan plan = plan();
        LogicPlan.Node surplus = add(plan, 1, "surplus");
        surplus.params.put("item", "logic_test:ruby");
        surplus.params.put("keep", "5");
        surplus.params.put("side", "west");
        surplus.params.put("rate", "64");
        surplus.params.put("destroy", "0");
        surplus.params.put("on", "1");
        apply(plan);
        world.time = 100;
        eval(100);
        assertEquals(15, tile.valueOf(1));
        assertNull(tile.errorOf(1));
        assertEquals(5, count(chest, LogicTestSupport.RUBY));
        assertEquals(15, count(target, LogicTestSupport.RUBY));
        assertEquals(5, count(chest, LogicTestSupport.EMERALD_TEST));
        assertEquals(20, count(chest, LogicTestSupport.RUBY) + count(target, LogicTestSupport.RUBY));
        // keep is already met
        eval(120);
        assertEquals(0, tile.valueOf(1));
        // destroy setting removes excess from the network and does not touch the target
        LogicPlan destroyPlan = plan();
        LogicPlan.Node destroy = add(destroyPlan, 1, "surplus");
        destroy.params.put("item", "logic_test:ruby");
        destroy.params.put("keep", "0");
        destroy.params.put("side", "west");
        destroy.params.put("rate", "64");
        destroy.params.put("destroy", "1");
        destroy.params.put("on", "1");
        apply(destroyPlan);
        world.time = 140;
        eval(140);
        assertEquals(5, tile.valueOf(1));
        assertEquals(0, count(chest, LogicTestSupport.RUBY));
        assertEquals(15, count(target, LogicTestSupport.RUBY));
    }

    @Test
    void halfDiscoveredStockDoesNotTriggerSurplusUntilTheReadingFinishes() {
        NetworkCache.clear();
        LogicTestWorld big = LogicTestWorld.create();
        TileEntityLogicCalculator calculator = new TileEntityLogicCalculator();
        big.putTile(0, 64, 0, LogicBlocks.block(), ForgeDirection.NORTH.ordinal(), calculator);
        int chests = 256;
        for (int i = 0; i < chests; i++) {
            int x = i + 1;
            big.putTile(x, 64, 0, new BlockCable(), BlockCable.META_CABLE, new TileEntityCable(true));
            int north = ForgeDirection.NORTH.ordinal();
            big.putTile(x, 64, -1, new BlockStorageConnector(), north, new TileEntityStorageConnector(north));
            TileEntityChest chest = new TileEntityChest();
            big.putTile(x, 64, -2, LogicTestSupport.CHEST_BLOCK, 0, chest);
            chest.setInventorySlotContents(0, new ItemStack(LogicTestSupport.RUBY, 10));
        }
        LogicPlan plan = plan();
        LogicPlan.Node surplus = add(plan, 1, "surplus");
        surplus.params.put("item", "logic_test:ruby");
        surplus.params.put("keep", "0");
        surplus.params.put("rate", "9999");
        surplus.params.put("destroy", "1");
        surplus.params.put("on", "1");
        assertNull(calculator.applyFromEditor(actor, plan.encode()));

        NetworkView view = NetworkCache.view(big, 0, 64, 0);
        view.advanceRefresh(0L);
        assertTrue(view.isDiscovering(), "the first turn only read a share of the chests");
        calculator.evaluateForTests(0L, true);
        int present = 0;
        for (int i = 1; i <= chests; i++) {
            present += count((TileEntityChest) big.getTileEntity(i, 64, -2), LogicTestSupport.RUBY);
        }
        assertEquals(chests * 10, present, "no surplus may be removed from a half-read network");

        for (int tick = 1; tick <= 40 && present > 0; tick++) {
            big.time = tick;
            view.advanceRefresh(tick);
            calculator.evaluateForTests(tick, true);
            present = 0;
            for (int i = 1; i <= chests; i++) {
                present += count((TileEntityChest) big.getTileEntity(i, 64, -2), LogicTestSupport.RUBY);
            }
        }
        assertEquals(0, present, "once the reading is done the whole surplus is removed");
        assertFalse(view.isDiscovering(), "the reading ended in bounded turns");
    }

    @Test
    void surplusRandomizedMovesNeverLoseOrDuplicateItems() {
        Random random = new Random(987654321L);
        for (int round = 0; round < 30; round++) {
            NetworkCache.clear();
            LogicTestWorld w = LogicTestWorld.create();
            TileEntityLogicCalculator t = new TileEntityLogicCalculator();
            w.putTile(0, 64, 0, LogicBlocks.block(), 2, t);
            w.putTile(1, 64, 0, new BlockCable(), BlockCable.META_CABLE, new TileEntityCable(true));
            int east = ForgeDirection.EAST.ordinal();
            w.putTile(2, 64, 0, new BlockStorageConnector(), east, new TileEntityStorageConnector(east));
            TileEntityChest source = new TileEntityChest();
            w.putTile(3, 64, 0, LogicTestSupport.CHEST_BLOCK, 0, source);
            TileEntityChest target = new TileEntityChest();
            w.putTile(-1, 64, 0, LogicTestSupport.CHEST_BLOCK, 0, target);
            int have = 1 + random.nextInt(120);
            source.setInventorySlotContents(0, new ItemStack(LogicTestSupport.RUBY, Math.min(64, have), 0));
            if (have > 64) {
                source.setInventorySlotContents(1, new ItemStack(LogicTestSupport.RUBY, have - 64, 0));
            }
            int existing = random.nextInt(30);
            if (existing > 0) {
                target.setInventorySlotContents(random.nextInt(27), new ItemStack(LogicTestSupport.RUBY, existing, 0));
            }
            for (int i = 0; i < 27; i++) {
                if (random.nextInt(5) == 0) {
                    target.setInventorySlotContents(i, new ItemStack(LogicTestSupport.PLANKS_TEST, 64, 0));
                }
            }
            int before = totalRuby(source, target);
            LogicPlan p = new LogicPlan();
            LogicPlan.Node s = new LogicPlan.Node(1, "surplus", 0, 0);
            s.params.put("item", "logic_test:ruby");
            s.params.put("keep", "0");
            s.params.put("side", "west");
            s.params.put("rate", "1024");
            s.params.put("destroy", "0");
            s.params.put("on", "1");
            p.nodes.add(s);
            assertNull(t.applyFromEditor(fakePlayer(null), p.encode()));
            NetworkCache.clear();
            w.time = 500L + round;
            t.evaluateForTests(w.time, true);
            int after = totalRuby(source, target);
            assertEquals(before, after, "round " + round);
            assertNull(t.errorOf(1));
        }
    }

    private static int totalRuby(TileEntityChest a, TileEntityChest b) {
        int total = 0;
        for (TileEntityChest chest : new TileEntityChest[] { a, b }) {
            for (int i = 0; i < chest.getSizeInventory(); i++) {
                ItemStack stack = chest.getStackInSlot(i);
                if (stack != null && stack.getItem() == LogicTestSupport.RUBY) {
                    total += stack.stackSize;
                }
            }
        }
        return total;
    }

    @Test
    void surplusLoopNotargetAndTargetFullErrors() {
        setSlot(chest, 0, LogicTestSupport.RUBY, 20);
        LogicPlan plan = plan();
        LogicPlan.Node loop = add(plan, 1, "surplus");
        loop.params.put("item", "logic_test:ruby");
        loop.params.put("keep", "0");
        loop.params.put("side", "east");
        loop.params.put("rate", "64");
        loop.params.put("on", "1");
        apply(plan);
        eval(100);
        assertEquals("loop", tile.errorOf(1));
        assertEquals(20, count(chest, LogicTestSupport.RUBY));

        LogicPlan missing = plan();
        LogicPlan.Node noTarget = add(missing, 1, "surplus");
        noTarget.params.put("item", "logic_test:ruby");
        noTarget.params.put("keep", "0");
        noTarget.params.put("side", "west");
        noTarget.params.put("rate", "64");
        noTarget.params.put("on", "1");
        apply(missing);
        eval(110);
        assertEquals("notarget", tile.errorOf(1));
        assertEquals(20, count(chest, LogicTestSupport.RUBY));

        TileEntityChest target = new TileEntityChest();
        world.putTile(-1, 64, 0, LogicTestSupport.CHEST_BLOCK, 0, target);
        for (int i = 0; i < target.getSizeInventory(); i++) {
            target.setInventorySlotContents(i, new ItemStack(LogicTestSupport.PLANKS_TEST, 64, 0));
        }
        LogicPlan full = plan();
        LogicPlan.Node targetFull = add(full, 1, "surplus");
        targetFull.params.put("item", "logic_test:ruby");
        targetFull.params.put("keep", "0");
        targetFull.params.put("side", "west");
        targetFull.params.put("rate", "64");
        targetFull.params.put("on", "1");
        apply(full);
        eval(120);
        assertEquals("targetfull", tile.errorOf(1));
        assertEquals(20, count(chest, LogicTestSupport.RUBY));
        assertEquals(0, count(target, LogicTestSupport.RUBY));
    }

    @Test
    void orderRequiresTerminalAndPlannerAndHonoursBackoff() {
        LogicPlan plan = plan();
        LogicPlan.Node order = add(plan, 1, "order");
        order.params.put("item", "logic_test:ruby");
        order.params.put("mode", "fill");
        order.params.put("on", "1");
        order.params.put("target", "10");
        order.params.put("batch", "0");
        order.params.put("cooldown", "10");
        apply(plan);
        world.time = 100;
        eval(100);
        assertEquals(0, tile.valueOf(1));
        assertEquals("noterminal", tile.errorOf(1));
        long firstWait = tile.memoryOf(1)[1];
        assertTrue(firstWait > 100);
        // While backing off no duplicate check occurs.
        eval(120);
        assertEquals("noterminal", tile.errorOf(1));
        assertEquals(0, tile.memoryOf(1)[3]);

        // Add a terminal to the network: now the missing planner is reported.
        world.putTile(
            1,
            64,
            1,
            new io.github.miguelsilvaporto.sccport.block.BlockStorageTerminal(),
            2,
            new io.github.miguelsilvaporto.sccport.block.TileEntityStorageTerminal());
        NetworkCache.clear();
        world.time = 500;
        eval(500);
        assertEquals("noplanner", tile.errorOf(1));
        assertNotNull(LogicOrders.terminalSite(world, NetworkCache.view(world, 0, 64, 0)));
        assertFalse(
            LogicOrders.submit(world, null, 0, 64, 0, 1, RUBY_KEY, 10, new ArrayList<LogicPlan.RouteEntry>(), OWNER));
    }

    @Test
    void jobEndLogTracksMatchingNetworkEnds() {
        LogicJobLog.clear();
        LogicPlan plan = plan();
        LogicPlan.Node end = add(plan, 1, "jobend");
        end.params.put("item", "logic_test:ruby");
        end.params.put("what", "done");
        apply(plan);
        eval(100);
        assertEquals(0, tile.valueOf(1));
        LogicJobLog.note(world, 0, 64, 0, RUBY_KEY, true, false);
        eval(120);
        assertEquals(1, tile.valueOf(1));
        eval(140);
        assertEquals(0, tile.valueOf(1));
        // a failed end does not satisfy "done", but does satisfy "failed"
        LogicJobLog.note(world, 0, 64, 0, RUBY_KEY, false, false);
        eval(160);
        assertEquals(0, tile.valueOf(1));
        tile.plan()
            .node(1).params.put("what", "failed");
        LogicJobLog.note(world, 0, 64, 0, RUBY_KEY, false, false);
        eval(180);
        assertEquals(1, tile.valueOf(1));
        // other network anchor is ignored
        LogicJobLog.note(world, 100, 64, 100, RUBY_KEY, true, false);
        tile.plan()
            .node(1).params.put("what", "done");
        eval(200);
        // an anchor not in the view does not count, so this stays zero
        assertEquals(0, tile.valueOf(1));
    }

    @Test
    void tablePlanOutcomeExecutesAndFailuresBackOff() throws Exception {
        setSlot(chest, 0, LogicTestSupport.EMERALD_TEST, 3);
        world.putTile(
            1,
            64,
            1,
            new io.github.miguelsilvaporto.sccport.block.BlockStorageTerminal(),
            2,
            new io.github.miguelsilvaporto.sccport.block.TileEntityStorageTerminal());
        NetworkCache.clear();
        LogicPlan plan = plan();
        LogicPlan.Node order = add(plan, 1, "order");
        order.params.put("item", "logic_test:ruby");
        order.params.put("target", "1");
        order.params.put("on", "1");
        apply(plan);
        // Put the order node into the active plan state as submit would.
        Field stateField = TileEntityLogicCalculator.class.getDeclaredField("state");
        stateField.setAccessible(true);
        @SuppressWarnings("unchecked")
        java.util.Map<Integer, long[]> state = (java.util.Map<Integer, long[]>) stateField.get(tile);
        long[] memory = new long[5];
        memory[2] = 1300L;
        state.put(Integer.valueOf(1), memory);

        RecipeSource source = new RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey output) {
                if (output != null && output.equals(RUBY_KEY)) {
                    CraftRecipe recipe = CraftRecipe.of(
                        LogicTestSupport.stack(LogicTestSupport.RUBY, 1),
                        java.util.Collections
                            .singletonList(Ingredient.of(LogicTestSupport.stack(LogicTestSupport.EMERALD_TEST, 1))),
                        "logic_test:ruby_recipe");
                    return java.util.Collections.singletonList(recipe);
                }
                return java.util.Collections.emptyList();
            }

            @Override
            public java.util.Set<ItemKey> outputKeys() {
                return java.util.Collections.singleton(RUBY_KEY);
            }
        };
        Map<ItemKey, Long> stock = new java.util.LinkedHashMap<ItemKey, Long>();
        stock.put(GEM_KEY, Long.valueOf(3L));
        CraftPlan craftPlan = CraftPlanner.plan(
            LogicTestSupport.stack(LogicTestSupport.RUBY, 1),
            1,
            stock,
            source,
            FluidStore.empty(),
            FluidOption.AUTO);
        assertTrue(craftPlan.isPossible(), craftPlan.getProblemMessage());
        world.time = 700;
        tile.applyPlanOutcome(1, LogicOrders.PlanOutcome.success(craftPlan), 700);
        assertNull(tile.errorOf(1));
        assertEquals(0, tile.memoryOf(1)[2]);
        // the crafter does the work in its own time
        assertEquals(
            3,
            count(chest, LogicTestSupport.EMERALD_TEST) + count(chest, LogicTestSupport.RUBY));

        // No active submit -> late outcome is ignored.
        long lateBefore = tile.valueOf(1);
        tile.applyPlanOutcome(1, LogicOrders.PlanOutcome.failed("norecipe"), 750);
        assertNull(tile.errorOf(1));
        assertEquals(0, tile.memoryOf(1)[2]);

        // Failed outcome with active state applies exponential backoff.
        memory[2] = 1000L;
        tile.applyPlanOutcome(1, LogicOrders.PlanOutcome.failed("norecipe"), 800);
        assertEquals("norecipe", tile.errorOf(1));
        assertEquals(1, tile.memoryOf(1)[3]);
        assertTrue(tile.memoryOf(1)[1] >= 800 + 30 * 20 - 1);
        memory[2] = 1200L;
        tile.applyPlanOutcome(1, LogicOrders.PlanOutcome.failed("route\u0001minecraft:furnace"), 850);
        assertEquals("route\u0001minecraft:furnace", tile.errorOf(1));
        assertEquals(2, tile.memoryOf(1)[3]);
        assertTrue(tile.memoryOf(1)[1] >= 850 + 60 * 20 - 1);
        // machine plan with no nodes? try routing failure before machine branch.
        memory[2] = 1500L;
        tile.applyPlanOutcome(1, null, 900);
        assertEquals("norecipe", tile.errorOf(1));
        assertEquals(3, tile.memoryOf(1)[3]);
        // foreign node id ignored
        memory[2] = 1300L;
        tile.applyPlanOutcome(99, LogicOrders.PlanOutcome.failed("x"), 950);
        assertEquals(3, tile.memoryOf(1)[3]);
    }

    @Test
    void editorApplyValidatesLimitsAndSurplusPermission() throws Exception {
        assertEquals("format", tile.applyFromEditor(null, null));
        assertEquals("size", tile.applyFromEditor(null, new String(new char[LogicPlan.MAX_TEXT + 1])));
        assertEquals("format", tile.applyFromEditor(null, "not a plan"));
        assertEquals("type", tile.applyFromEditor(null, "SCCLOGIC1\nN 1 unknown 0 0\n"));
        LogicPlan valid = plan();
        add(valid, 1, "const").params.put("value", "1");
        assertNull(tile.applyFromEditor(null, valid.encode()));
        assertEquals(valid.encode(), tile.planText());
        assertEquals(1, tile.nodeCount());

        // Owner is claimed on first save when there is no owner.
        EntityPlayer owner = fakePlayer(OWNER);
        LogicPlan owned = plan();
        add(owned, 1, "const").params.put("value", "2");
        assertNull(tile.applyFromEditor(null, owned.encode()));
        tile.setOwner(null);
        assertNull(tile.applyFromEditor(owner, owned.encode()));
        assertEquals(OWNER, tile.owner());

        // Surplus needs take permission: a non-owner without op is refused with rightstake.
        LogicPlan surplusPlan = plan();
        LogicPlan.Node surplus = add(surplusPlan, 1, "surplus");
        surplus.params.put("item", "logic_test:ruby");
        surplus.params.put("on", "1");
        EntityPlayer other = fakePlayer(OTHER);
        assertEquals("rightstake", tile.applyFromEditor(other, surplusPlan.encode()));
        // non-surplus edits are allowed for another player (handler checks mayEdit, apply only guards surplus)
        assertNull(tile.applyFromEditor(other, owned.encode()));
        // null owner permits surplus edits
        tile.setOwner(null);
        assertNull(tile.applyFromEditor(other, surplusPlan.encode()));
    }

    @Test
    void nbtRoundTripsPlanMemorySignalOwnerAndOrders() {
        setSlot(chest, 0, LogicTestSupport.RUBY, 5);
        LogicPlan plan = plan();
        LogicPlan.Node latch = add(plan, 1, "latch");
        latch.params.put("set", "1");
        LogicPlan.Node out = add(plan, 2, "redstone_out");
        out.params.put("side", "north");
        link(plan, 1, 0, 2, 0);
        tile.setOwner(OWNER);
        apply(plan);
        world.time = 100;
        eval(100);
        assertEquals(15, tile.signal(ForgeDirection.NORTH.ordinal()));
        assertTrue(tile.memoryOf(1).length > 0);
        NBTTagCompound tag = new NBTTagCompound();
        tile.writeToNBT(tag);
        assertEquals(plan.encode(), tag.getString("plan"));
        assertEquals(OWNER.toString(), tag.getString("owner"));
        TileEntityLogicCalculator loaded = new TileEntityLogicCalculator();
        loaded.setWorldObj(world);
        loaded.readFromNBT(tag);
        assertEquals(plan.encode(), loaded.planText());
        assertEquals(OWNER, loaded.owner());
        assertEquals(15, loaded.signal(ForgeDirection.NORTH.ordinal()));
        assertEquals(1, loaded.memoryOf(1)[0]);
        assertNull(loaded.errorOf(1));
        // invalid saved plans fall back to empty rather than crashing
        NBTTagCompound bad = new NBTTagCompound();
        bad.setString("plan", "garbage");
        bad.setIntArray("signal", new int[] { 4 });
        bad.setString("owner", "not-a-uuid");
        TileEntityLogicCalculator fallback = new TileEntityLogicCalculator();
        fallback.setWorldObj(world);
        fallback.readFromNBT(bad);
        assertEquals(0, fallback.nodeCount());
        assertEquals(0, fallback.owner() == null ? 0 : 1);
        assertEquals(4, fallback.signal(0));
        // applyFromEditor sets empty plan cleanly and clears stale values
        apply(plan());
        assertEquals(0, tile.nodeCount());
        assertEquals(0, tile.linkCount());
    }

    @Test
    void twoHundredNodeEvaluationStaysUnderPointOneMillisecondAverage() {
        LogicPlan big = new LogicPlan();
        for (int i = 1; i <= 200; i++) {
            LogicPlan.Node node = new LogicPlan.Node(i, i % 3 == 0 ? "math" : "const", (i % 10) * 120, (i / 10) * 80);
            node.params.put("value", Integer.toString(i));
            node.params.put("a", Integer.toString(i));
            node.params.put("b", "1");
            node.params.put("op", "+");
            big.nodes.add(node);
        }
        tile.setPlanUncheckedForTests(big);
        // warm up
        for (int i = 0; i < 1000; i++) {
            tile.evaluateForTests(i, true);
        }
        int iterations = 5000;
        java.lang.management.ThreadMXBean threads = java.lang.management.ManagementFactory.getThreadMXBean();
        long start = threads.getCurrentThreadCpuTime();
        for (int i = 0; i < iterations; i++) {
            tile.evaluateForTests(1000L + i, true);
        }
        long elapsed = threads.getCurrentThreadCpuTime() - start;
        double msPerEval = elapsed / 1_000_000.0D / iterations;
        assertTrue(msPerEval < 0.1D, "average evaluation CPU took " + msPerEval + " ms");
        assertEquals(200, tile.nodeCount());
        assertEquals(200, tile.valueOf(200));
    }

    @Test
    void powerNodeReportsControllerStoragePercent() throws Exception {
        io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController controllerBlock = new io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController();
        io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController controller = new io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController();
        world.putTile(1, 64, 0, controllerBlock, 0, controller);
        LogicPlan plan = plan();
        LogicPlan.Node power = add(plan, 1, "power");
        apply(plan);
        eval(100);
        assertEquals(0, tile.valueOf(1));
        Field storedField = controller.getClass()
            .getDeclaredField("stored");
        storedField.setAccessible(true);
        storedField.setLong(controller, 500L);
        Field capacityField = controller.getClass()
            .getDeclaredField("capacity");
        capacityField.setAccessible(true);
        capacityField.setInt(controller, 1000);
        eval(120);
        assertEquals(50, tile.valueOf(1));
        storedField.setLong(controller, 2000L);
        eval(140);
        assertEquals(100, tile.valueOf(1));
        storedField.setLong(controller, 0L);
        eval(160);
        assertEquals(0, tile.valueOf(1));
    }

    @Test
    void messageNodeUsesRisingEdgeAndCooldownMemory() {
        LogicPlan plan = plan();
        LogicPlan.Node message = add(plan, 1, "message");
        message.params.put("on", "1");
        message.params.put("text", "hello");
        message.params.put("to", "owner");
        message.params.put("style", "chat");
        message.params.put("cooldown", "2");
        apply(plan);
        world.time = 100;
        eval(100);
        assertEquals(1, tile.valueOf(1));
        assertEquals(1, tile.activeActions());
        assertEquals(1, tile.memoryOf(1)[0]);
        assertEquals(140, tile.memoryOf(1)[1]);
        // Still on: no new rising edge, memory untouched.
        eval(120);
        assertEquals(140, tile.memoryOf(1)[1]);
        tile.plan()
            .node(1).params.put("on", "0");
        eval(130);
        assertEquals(0, tile.memoryOf(1)[0]);
        assertEquals(0, tile.activeActions());
        // Rising again before cooldown expires keeps the old cooldown.
        tile.plan()
            .node(1).params.put("on", "1");
        eval(135);
        assertEquals(140, tile.memoryOf(1)[1]);
        // At the cooldown boundary a new rising pulse schedules the next one.
        tile.plan()
            .node(1).params.put("on", "0");
        eval(139);
        tile.plan()
            .node(1).params.put("on", "1");
        eval(140);
        assertEquals(180, tile.memoryOf(1)[1]);
    }

    @Test
    void tickCadenceEveryTickBlinkerAndEmptyPlanCleanup() {
        LogicPlan constPlan = plan();
        LogicPlan.Node value = add(constPlan, 1, "const");
        value.params.put("value", "7");
        apply(constPlan);
        assertFalse(tile.everyTick());
        world.time = 50;
        for (int i = 0; i < 10; i++) {
            tile.updateEntity();
        }
        assertEquals(7, tile.valueOf(1));
        // Blinker switches the same tile to evaluation on every tick.
        LogicPlan blinkPlan = plan();
        LogicPlan.Node blink = add(blinkPlan, 1, "blink");
        blink.params.put("on", "1");
        blink.params.put("high", "5");
        blink.params.put("low", "5");
        apply(blinkPlan);
        assertTrue(tile.everyTick());
        world.time = 60;
        tile.updateEntity();
        assertEquals(1, tile.valueOf(1));
        LogicPlan empty = plan();
        apply(empty);
        eval(70);
        assertEquals(0, tile.valueOf(1));
        assertEquals(0, tile.activeActions());
        assertEquals(0, tile.signal(ForgeDirection.NORTH.ordinal()));
        // An empty plan loaded with a stale output signal clears it on the next tick.
        NBTTagCompound stale = new NBTTagCompound();
        stale.setString("plan", LogicPlan.HEADER + "\n");
        stale.setIntArray("signal", new int[] { 15, 0, 0, 0, 0, 0 });
        TileEntityLogicCalculator loaded = new TileEntityLogicCalculator();
        loaded.setWorldObj(world);
        loaded.readFromNBT(stale);
        assertEquals(15, loaded.signal(0));
        loaded.updateEntity();
        assertEquals(0, loaded.signal(0));
    }

    @Test
    void liveTextAndOpenExtraDescribeValuesErrorsAndProcessors() {
        setSlot(chest, 0, LogicTestSupport.RUBY, 3);
        LogicPlan plan = plan();
        LogicPlan.Node stock = add(plan, 1, "stock");
        stock.params.put("item", "logic_test:ruby");
        LogicPlan.Node bad = add(plan, 2, "stock");
        bad.params.put("item", "missing:item");
        LogicPlan.Node blink = add(plan, 3, "blink");
        blink.params.put("on", "1");
        blink.params.put("high", "2");
        blink.params.put("low", "2");
        apply(plan);
        eval(100);
        String live = tile.liveText();
        assertTrue(live.startsWith("S\t0\t1\n"), live);
        assertTrue(live.contains("V\t1\t3\n"), live);
        assertTrue(live.contains("E\t2\tnoitem\n"), live);
        assertTrue(live.contains("B\t3\t1\n"), live);
        String extra = tile.openExtra();
        assertNotNull(extra);
        assertTrue(extra.endsWith("\n"));
        assertTrue(extra.contains("V\t1\t3"));
        // updateEntity advances only when the block exists
        LogicTestWorld unloaded = LogicTestWorld.create();
        TileEntityLogicCalculator orphan = new TileEntityLogicCalculator();
        orphan.xCoord = 0;
        orphan.yCoord = 64;
        orphan.zCoord = 0;
        unloaded.putBlock(0, 64, 0, LogicBlocks.block(), 2);
        // remove chunk by creating a fresh world and never loading it
        LogicTestWorld empty = LogicTestWorld.create();
        orphan.setWorldObj(empty);
        orphan.updateEntity();
        assertEquals(0, orphan.nodeCount());
    }
}
