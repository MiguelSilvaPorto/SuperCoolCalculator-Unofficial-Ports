package io.github.miguelsilvaporto.sccport.breaking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import cofh.api.energy.IEnergyContainerItem;
import ic2.api.item.IElectricItem;
import io.github.miguelsilvaporto.sccport.controller.BatteryPool;
import io.github.miguelsilvaporto.sccport.controller.ControllerHooks;
import io.github.miguelsilvaporto.sccport.controller.EnergyEndpoint;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.storage.NetworkScanner;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.storage.StorageWorld;
import io.github.miguelsilvaporto.sccport.tier.BreakingGrade;

class BreakingToolWearTest {

    @BeforeAll
    static void fixtures() {
        BreakingTestSupport.init();
    }

    private static final class FakeBattery implements EnergyEndpoint {

        long stored;
        final long capacity;

        FakeBattery(long stored, long capacity) {
            this.stored = stored;
            this.capacity = capacity;
        }

        @Override
        public String id() {
            return "breaking_test:battery";
        }

        @Override
        public Kind kind() {
            return Kind.BATTERY;
        }

        @Override
        public long stored() {
            return stored;
        }

        @Override
        public long capacity() {
            return capacity;
        }

        @Override
        public long insert(long amount, boolean simulate) {
            long accepted = Math.min(Math.max(0L, amount), Math.max(0L, capacity - stored));
            if (!simulate) {
                stored += accepted;
            }
            return accepted;
        }

        @Override
        public long extract(long amount, boolean simulate) {
            long taken = Math.min(Math.max(0L, amount), stored);
            if (!simulate) {
                stored -= taken;
            }
            return taken;
        }
    }

    private static NetworkView emptyNetwork() {
        return NetworkScanner.scan((StorageWorld) null, 0, 0, 0);
    }

    private static void withBattery(FakeBattery battery, Runnable action) {
        ControllerHooks.setBatteryProvider(
            (world, view) -> Arrays.asList(new BatteryPool.Entry(battery, "breaking_test:battery", "type:battery")));
        try {
            action.run();
        } finally {
            ControllerHooks.setBatteryProvider(null);
        }
    }

    @Test
    void standardDurabilityUnbreakingKeepToolAndSingularity() {
        BreakingTestWorld world = BreakingTestWorld.create();
        Block stone = BreakingTestSupport.STONE;
        ItemStack pick = BreakingTestSupport.pickaxe();
        int max = pick.getMaxDamage();
        int before = pick.getItemDamage();
        BreakingDropSimulator.Result sim = BreakingDropSimulator
            .simulate(world, stone, 0, BreakingTestSupport.pickaxe());
        assertTrue(BreakingToolWear.wear(pick, stone, 0, sim, new Random(1L), BreakingGrade.BASIC));
        assertEquals(before + 1, pick.getItemDamage(), "one durability point per block");

        ItemStack almost = BreakingTestSupport.pickaxe();
        almost.setItemDamage(max - 1);
        assertTrue(BreakingToolWear.spent(almost, true, BreakingGrade.BASIC));
        assertFalse(BreakingToolWear.spent(almost, false, BreakingGrade.BASIC));
        assertFalse(BreakingToolWear.spent(almost, true, BreakingGrade.SINGULARITY));

        ItemStack breaking = BreakingTestSupport.pickaxe();
        breaking.setItemDamage(max);
        assertTrue(BreakingToolWear.spent(breaking, true, BreakingGrade.BASIC));
        // Keep tool off: the next point breaks the stack and clears it.
        for (int i = 0; i < 4 && breaking.stackSize > 0; i++) {
            BreakingToolWear.wear(breaking, stone, 0, sim, new Random(1L), BreakingGrade.BASIC);
        }
        assertEquals(0, breaking.stackSize, "keepTool off lets the tool break");

        ItemStack singularity = BreakingTestSupport.pickaxe();
        int damage = singularity.getItemDamage();
        for (int i = 0; i < 10; i++) {
            BreakingToolWear.wear(singularity, stone, 0, sim, new Random(i), BreakingGrade.SINGULARITY);
        }
        assertEquals(damage, singularity.getItemDamage(), "Singularity never wears tools");
        assertEquals(1, singularity.stackSize);
    }

    @Test
    void unbreakingSavesSomeRandomPointsButNeverAddsDamage() {
        int saved = 0;
        int damaged = 0;
        for (int seed = 0; seed < 200; seed++) {
            ItemStack tool = BreakingTestSupport.unbreakingPickaxe(3);
            int before = tool.getItemDamage();
            // Spread the seeds: small Java Random seeds all share the same high bits for nextInt(4).
            tool.attemptDamageItem(1, new Random(seed * 104729L + 17L));
            int delta = tool.getItemDamage() - before;
            assertTrue(delta == 0 || delta == 1, "one attempted point is either saved or +1");
            if (delta == 0) {
                saved++;
            } else {
                damaged++;
            }
        }
        assertTrue(saved > 0, "Unbreaking must save some points");
        assertTrue(damaged > 0, "Unbreaking must not save every point");
    }

    @Test
    void stellarDrillChargesAndSpendsExactlyFromTheNetwork() {
        BreakingTestWorld world = BreakingTestWorld.create();
        ItemStack drill = new ItemStack(new io.github.miguelsilvaporto.sccport.gear.StellarDrillItem(), 1, 0);
        StellarGear.setTier(drill, 0);
        StellarGear.setEnergy(drill, 0);
        FakeBattery battery = new FakeBattery(1000L, 10000L);
        withBattery(battery, () -> {
            NetworkView view = emptyNetwork();
            assertTrue(BreakingToolWear.charge(drill, world, view, 1, BreakingGrade.BASIC));
            assertEquals(100, StellarGear.energy(drill));
            assertEquals(900L, battery.stored);
            assertEquals(1000L, battery.stored + StellarGear.energy(drill));
            BreakingDropSimulator.Result sim = BreakingDropSimulator
                .simulate(world, BreakingTestSupport.STONE, 0, BreakingTestSupport.pickaxe());
            assertTrue(
                BreakingToolWear.wear(drill, BreakingTestSupport.STONE, 0, sim, new Random(1L), BreakingGrade.BASIC));
            assertEquals(0, StellarGear.energy(drill), "the drill paid its 100 FE block cost");
            assertEquals(900L, battery.stored + StellarGear.energy(drill));
        });
    }

    @Test
    void stellarDrillEfficiencyUnbreakingAndEmptyNetwork() {
        BreakingTestWorld world = BreakingTestWorld.create();
        ItemStack drill = BreakingTestSupport
            .enchanted(new ItemStack(new io.github.miguelsilvaporto.sccport.gear.StellarDrillItem(), 1, 0), 34, 1);
        StellarGear.setTier(drill, 0);
        StellarGear.setEnergy(drill, 0);
        FakeBattery battery = new FakeBattery(50L, 100L);
        withBattery(battery, () -> {
            assertTrue(BreakingToolWear.charge(drill, world, emptyNetwork(), 1, BreakingGrade.BASIC));
            assertEquals(50, StellarGear.energy(drill));
            assertEquals(0L, battery.stored);
            BreakingDropSimulator.Result sim = BreakingDropSimulator
                .simulate(world, BreakingTestSupport.STONE, 0, BreakingTestSupport.pickaxe());
            assertTrue(
                BreakingToolWear.wear(drill, BreakingTestSupport.STONE, 0, sim, new Random(1L), BreakingGrade.BASIC));
            assertEquals(0, StellarGear.energy(drill));
        });
        FakeBattery empty = new FakeBattery(0L, 100L);
        withBattery(
            empty,
            () -> assertFalse(BreakingToolWear.charge(drill, world, emptyNetwork(), 1, BreakingGrade.BASIC)));
        assertEquals(0L, empty.stored);
        assertTrue(
            BreakingToolWear.wear(
                drill,
                BreakingTestSupport.STONE,
                0,
                BreakingDropSimulator.simulate(world, BreakingTestSupport.STONE, 0, BreakingTestSupport.pickaxe()),
                new Random(1L),
                BreakingGrade.BASIC));
        assertFalse(BreakingToolWear.toolHasPower(drill));
    }

    @Test
    void singularityNeverChargesOrDrainsAnEnergyTool() {
        BreakingTestWorld world = BreakingTestWorld.create();
        ItemStack drill = new ItemStack(new io.github.miguelsilvaporto.sccport.gear.StellarDrillItem(), 1, 0);
        StellarGear.setTier(drill, 0);
        StellarGear.setEnergy(drill, 37);
        FakeBattery battery = new FakeBattery(1000L, 10000L);
        withBattery(battery, () -> {
            assertTrue(BreakingToolWear.charge(drill, world, emptyNetwork(), 16, BreakingGrade.SINGULARITY));
            assertEquals(37, StellarGear.energy(drill));
            assertEquals(1000L, battery.stored);
            BreakingDropSimulator.Result sim = BreakingDropSimulator
                .simulate(world, BreakingTestSupport.STONE, 0, BreakingTestSupport.pickaxe());
            BreakingToolWear.wear(drill, BreakingTestSupport.STONE, 0, sim, new Random(1L), BreakingGrade.SINGULARITY);
            assertEquals(37, StellarGear.energy(drill));
        });
    }

    @Test
    void cofhContainerChargesSimulatesRefusalsAndReturnsUnusedEnergy() {
        BreakingTestWorld world = BreakingTestWorld.create();
        TestCoFhTool item = new TestCoFhTool(1000);
        item.simulateCap = 10;
        item.realCap = 4;
        ItemStack tool = new ItemStack(item, 1, 0);
        FakeBattery battery = new FakeBattery(100L, 1000L);
        withBattery(battery, () -> {
            assertTrue(BreakingToolWear.charge(tool, world, emptyNetwork(), 1, BreakingGrade.BASIC));
            assertEquals(4, item.getEnergyStored(tool));
            assertEquals(96L, battery.stored, "the 6 FE refused by the tool went back to the battery");
            assertEquals(100L, battery.stored + item.getEnergyStored(tool));
        });
        item.simulateCap = 1000;
        item.realCap = 1000;
        ItemStack emptyTool = new ItemStack(item, 1, 0);
        FakeBattery empty = new FakeBattery(0L, 1000L);
        withBattery(
            empty,
            () -> assertFalse(BreakingToolWear.charge(emptyTool, world, emptyNetwork(), 1, BreakingGrade.BASIC)));
        assertEquals(0L, empty.stored);
        // The container still wears as a durability tool when it has no energy.
        int before = emptyTool.getItemDamage();
        BreakingDropSimulator.Result sim = BreakingDropSimulator
            .simulate(world, BreakingTestSupport.STONE, 0, BreakingTestSupport.pickaxe());
        BreakingToolWear.wear(emptyTool, BreakingTestSupport.STONE, 0, sim, new Random(1L), BreakingGrade.BASIC);
        assertEquals(before + 1, emptyTool.getItemDamage());
    }

    @Test
    void ic2ToolsUseTheirOwnOnBlockDestroyedAndNbtFallback() {
        BreakingTestWorld world = BreakingTestWorld.create();
        BreakingDropSimulator.Result sim = BreakingDropSimulator
            .simulate(world, BreakingTestSupport.STONE, 0, BreakingTestSupport.pickaxe());
        TestIc2Tool active = new TestIc2Tool();
        active.operationEnergyCost = 75.0D;
        ItemStack activeStack = new ItemStack(active, 1, 0);
        setCharge(activeStack, 250.0D);
        assertTrue(BreakingToolWear.charge(activeStack, world, emptyNetwork(), 1, BreakingGrade.BASIC));
        assertTrue(
            BreakingToolWear.wear(activeStack, BreakingTestSupport.STONE, 0, sim, new Random(1L), BreakingGrade.BASIC));
        assertEquals(175.0D, getCharge(activeStack), 1.0E-9D);
        assertTrue(BreakingToolWear.toolHasPower(activeStack));

        TestIc2PassiveTool passive = new TestIc2PassiveTool();
        ItemStack passiveStack = new ItemStack(passive, 1, 0);
        setCharge(passiveStack, 250.0D);
        BreakingToolWear.wear(passiveStack, BreakingTestSupport.STONE, 0, sim, new Random(1L), BreakingGrade.BASIC);
        assertEquals(150.0D, getCharge(passiveStack), 1.0E-9D);
        setCharge(passiveStack, 0.0D);
        assertFalse(BreakingToolWear.charge(passiveStack, world, emptyNetwork(), 1, BreakingGrade.BASIC));
        assertFalse(BreakingToolWear.toolHasPower(passiveStack));
    }

    @Test
    void gtToolStatsNbtFallbackDamagesBreaksAndReadsElectricFlags() {
        ItemStack stack = BreakingTestSupport.stack(new Item(), 1);
        NBTTagCompound root = new NBTTagCompound();
        NBTTagCompound stats = new NBTTagCompound();
        stats.setLong("MaxDamage", 100L);
        stats.setLong("Damage", 0L);
        stats.setLong("ToolDamagePerBlockBreak", 25L);
        root.setTag("GT.ToolStats", stats);
        stack.setTagCompound(root);
        BreakingGtTools.wearFromNbtFallback(stack);
        assertEquals(25L, stats.getLong("Damage"));
        BreakingGtTools.wearFromNbtFallback(stack);
        BreakingGtTools.wearFromNbtFallback(stack);
        assertEquals(75L, stats.getLong("Damage"));
        BreakingGtTools.wearFromNbtFallback(stack);
        assertEquals(0, stack.stackSize, "crossing MaxDamage breaks a normal GT stack");

        ItemStack electric = BreakingTestSupport.stack(new Item(), 1);
        NBTTagCompound eRoot = new NBTTagCompound();
        NBTTagCompound eStats = new NBTTagCompound();
        eStats.setLong("MaxDamage", 100000L);
        eStats.setLong("Damage", 0L);
        eStats.setBoolean("Electric", true);
        eRoot.setTag("GT.ToolStats", eStats);
        electric.setTagCompound(eRoot);
        for (int i = 0; i < 400; i++) {
            BreakingGtTools.wearFromNbtFallback(electric);
        }
        assertTrue(eStats.getLong("Damage") <= 400L * 100L);
        assertTrue(eStats.getLong("Damage") >= 0L);
    }

    /** Every tool of Tinkers' Construct has the energy interface, wears by its own data and never vanishes. */
    @Test
    void aTinkersToolNeedsNoPowerAndIsNeverTakenAway() {
        ItemStack tool = new ItemStack(new TestCoFhTool(1000), 1, 0);
        NBTTagCompound data = new NBTTagCompound();
        data.setInteger("TotalDurability", 5);
        tool.setTagCompound(new NBTTagCompound());
        tool.getTagCompound()
            .setTag("InfiTool", data);
        BreakingTestWorld world = BreakingTestWorld.create();
        assertTrue(BreakingToolWear.charge(tool, world, emptyNetwork(), 1, BreakingGrade.BASIC));
        assertFalse(BreakingToolWear.isEnergyTool(tool));
        assertEquals(5L, BreakingToolWear.remainingDurability(tool));
        data.setInteger("Damage", 4);
        assertTrue(BreakingToolWear.spent(tool, true, BreakingGrade.BASIC), "the last use is kept when asked");
        assertFalse(BreakingToolWear.spent(tool, false, BreakingGrade.BASIC));
        for (int i = 0; i < 20; i++) {
            BreakingTinkersTools.wear(tool, null, null, null);
        }
        assertTrue(data.getBoolean("Broken"));
        assertEquals(1, tool.stackSize);
        assertTrue(BreakingToolWear.spent(tool, false, BreakingGrade.BASIC), "a broken tool stops the work");
        assertTrue(BreakingToolWear.wear(tool, null, 0, null, new Random(1L), BreakingGrade.BASIC));

        data.setBoolean("Broken", false);
        tool.getTagCompound()
            .setInteger("Energy", 50);
        assertTrue(BreakingToolWear.isEnergyTool(tool));
        assertEquals(-1L, BreakingToolWear.remainingDurability(tool));
    }

    /** Seen in the real pack: a plain steel tool of GregTech waited for power for ever. */
    @Test
    void aPlainGregTechToolNeedsNoPower() {
        ItemStack steel = new ItemStack(new TestIc2Tool(), 1, 0);
        steel.setTagCompound(new NBTTagCompound());
        NBTTagCompound stats = new NBTTagCompound();
        stats.setLong("MaxDamage", 51200L);
        steel.getTagCompound()
            .setTag("GT.ToolStats", stats);
        BreakingTestWorld world = BreakingTestWorld.create();
        assertTrue(BreakingToolWear.charge(steel, world, emptyNetwork(), 1, BreakingGrade.BASIC));
        assertFalse(BreakingToolWear.isEnergyTool(steel));
        stats.setBoolean("Electric", true);
        setCharge(steel, 0.0D);
        assertTrue(BreakingToolWear.isEnergyTool(steel));
        assertFalse(BreakingToolWear.charge(steel, world, emptyNetwork(), 1, BreakingGrade.BASIC));
    }

    private static void setCharge(ItemStack stack, double value) {
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null) {
            tag = new NBTTagCompound();
            stack.setTagCompound(tag);
        }
        tag.setDouble("charge", value);
    }

    private static double getCharge(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag == null ? 0.0D : tag.getDouble("charge");
    }

    private static final class TestCoFhTool extends Item implements IEnergyContainerItem {

        private final int capacity;
        int simulateCap = Integer.MAX_VALUE;
        int realCap = Integer.MAX_VALUE;

        TestCoFhTool(int capacity) {
            this.capacity = capacity;
            setMaxDamage(100);
            setMaxStackSize(1);
        }

        @Override
        public int receiveEnergy(ItemStack container, int maxReceive, boolean simulate) {
            int stored = StellarEnergy.get(container);
            int room = capacity - stored;
            int accepted = Math.min(Math.max(0, maxReceive), room);
            accepted = Math.min(accepted, simulate ? simulateCap : realCap);
            if (!simulate && accepted > 0) {
                StellarEnergy.set(container, stored + accepted);
            }
            return Math.max(0, accepted);
        }

        @Override
        public int extractEnergy(ItemStack container, int maxExtract, boolean simulate) {
            return 0;
        }

        @Override
        public int getEnergyStored(ItemStack container) {
            return StellarEnergy.get(container);
        }

        @Override
        public int getMaxEnergyStored(ItemStack container) {
            return capacity;
        }
    }

    private static final class StellarEnergy {

        static NBTTagCompound tag(ItemStack stack) {
            if (stack.getTagCompound() == null) {
                stack.setTagCompound(new NBTTagCompound());
            }
            return stack.getTagCompound();
        }

        static int get(ItemStack stack) {
            return stack.getTagCompound() == null ? 0
                : stack.getTagCompound()
                    .getInteger("Energy");
        }

        static void set(ItemStack stack, int value) {
            tag(stack).setInteger("Energy", value);
        }
    }

    private static final class TestIc2Tool extends Item implements IElectricItem {

        public double operationEnergyCost = 100.0D;

        TestIc2Tool() {
            setMaxStackSize(1);
        }

        @Override
        public boolean onBlockDestroyed(ItemStack stack, World world, Block block, int x, int y, int z,
            net.minecraft.entity.EntityLivingBase player) {
            double charge = getCharge(stack);
            setCharge(stack, Math.max(0.0D, charge - operationEnergyCost));
            return true;
        }
    }

    private static final class TestIc2PassiveTool extends Item implements IElectricItem {

        public double operationEnergyCost = 100.0D;

        TestIc2PassiveTool() {
            setMaxStackSize(1);
        }
    }
}
