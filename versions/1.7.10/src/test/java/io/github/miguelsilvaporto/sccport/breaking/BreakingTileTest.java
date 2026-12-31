package io.github.miguelsilvaporto.sccport.breaking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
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
import io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.gear.StellarDrillItem;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.storage.BulkStorage;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.tier.BreakingGrade;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.TierUpgrades;

class BreakingTileTest {

    private ControllerConfig savedConfig;

    @BeforeAll
    static void fixtures() {
        BreakingTestSupport.init();
    }

    @BeforeEach
    void setUp() {
        savedConfig = ControllerConfig.get()
            .copy();
        ControllerConfig fresh = savedConfig.copy();
        fresh.setPower(true);
        fresh.setRequireController(false);
        fresh.setOverdrive(true);
        fresh.setOverdriveMax(128);
        fresh.setOverdriveRampSeconds(15);
        for (int step = 1; step <= 4; step++) {
            fresh.setOverdriveCost(step, new int[] { 1, 2, 4, 8 }[step - 1]);
        }
        fresh.setBreakBlocks(0, 1);
        fresh.setBreakTicks(0, 1);
        ControllerConfig.setGlobal(fresh);
        NetworkCache.clear();
        BreakingChronon.reset();
    }

    @AfterEach
    void tearDown() {
        ControllerConfig.setGlobal(savedConfig);
        NetworkCache.clear();
        BreakingChronon.reset();
    }

    private static final class Rig {

        final BreakingTestWorld world = BreakingTestWorld.create();
        final TileEntityBreakingCalculator tile;
        final TileEntityChest source = new TileEntityChest();
        final TileEntityChest output = new TileEntityChest();
        final BlockBreakingCalculator block;

        Rig(SccTier tier) {
            this.block = BreakingBlocks.block(tier);
            this.tile = new TileEntityBreakingCalculator(BreakingGrade.of(tier));
            world.putTile(0, 64, 0, block, 0, tile);
            world.putTile(1, 64, 0, new BlockCable(), BlockCable.META_CABLE, new TileEntityCable(true));
            int east = ForgeDirection.EAST.ordinal();
            world.putTile(2, 64, 0, new BlockStorageConnector(), east, new TileEntityStorageConnector(east));
            world.putTile(3, 64, 0, BreakingTestSupport.TEST_CHEST, 0, source);
            world.putTile(0, 65, 0, BreakingTestSupport.TEST_CHEST, 0, output);
            tile.validate();
            tile.invalidatePlan();
        }

        void source(ItemStack stack) {
            source.setInventorySlotContents(0, stack);
        }

        void filter(int slot, ItemStack blockStack) {
            String entry = BreakingFilters
                .entryForStack(new ItemStack(blockStack.getItem(), 1, blockStack.getItemDamage()));
            assertNotNull(entry);
            assertTrue(tile.setFilterEntry(slot, entry));
        }

        int count(TileEntityChest chest, Item item) {
            int total = 0;
            for (int i = 0; i < chest.getSizeInventory(); i++) {
                ItemStack stack = chest.getStackInSlot(i);
                if (stack != null && stack.getItem() == item) {
                    total += stack.stackSize;
                }
            }
            return total;
        }

        void tick() {
            world.time++;
            tile.updateEntity();
        }

        void connectOutput() {
            int west = ForgeDirection.WEST.ordinal();
            world.putTile(1, 65, 0, new BlockStorageConnector(), west, new TileEntityStorageConnector(west));
            NetworkCache.clear();
        }
    }

    @Test
    void sourceInsideOutputChestFreesSlotForDrops() {
        Rig rig = new Rig(SccTier.BASIC);
        rig.connectOutput();
        for (int i = 0; i < rig.output.getSizeInventory(); i++) {
            rig.output.setInventorySlotContents(i, BreakingTestSupport.stack(BreakingTestSupport.DIRT_ITEM, 64));
        }
        rig.output.setInventorySlotContents(11, BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 1));
        rig.filter(0, BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 1));
        ItemStack pick = BreakingTestSupport.pickaxe();
        rig.tile.setInventorySlotContents(0, pick);
        rig.tick();
        assertEquals("working", rig.tile.status());
        assertEquals(0, rig.count(rig.output, BreakingTestSupport.STONE_ITEM));
        assertEquals(1, rig.count(rig.output, BreakingTestSupport.COBBLE));
        assertEquals(26 * 64, rig.count(rig.output, BreakingTestSupport.DIRT_ITEM));
        assertEquals(
            1,
            rig.tile.getStackInSlot(0)
                .getItemDamage());
        assertEquals(1, rig.tile.brokenSinceLoad());
    }

    /** Seen in the real pack: the first ore in the output was broken again and again, the 199 others never. */
    @Test
    void silkTouchMovesEveryBlockOnceAndNeverGoesRound() {
        Rig rig = new Rig(SccTier.BASIC);
        ItemStack glass = BreakingTestSupport.stack(BreakingTestSupport.GLASS_ITEM, 5);
        rig.source(glass.copy());
        rig.filter(0, glass);
        rig.tile.setInventorySlotContents(0, BreakingTestSupport.silkPickaxe());
        for (int i = 0; i < 12; i++) {
            rig.tick();
        }
        assertEquals(0, rig.count(rig.source, glass.getItem()));
        assertEquals(5, rig.count(rig.output, glass.getItem()));
        assertEquals(
            5,
            rig.tile.getStackInSlot(0)
                .getItemDamage());

        Rig loop = new Rig(SccTier.BASIC);
        loop.connectOutput();
        loop.source(glass.copy());
        loop.filter(0, glass);
        loop.tile.setInventorySlotContents(0, BreakingTestSupport.silkPickaxe());
        for (int i = 0; i < 12; i++) {
            loop.tick();
        }
        assertEquals("nodrops", loop.tile.status());
        assertEquals(5, loop.count(loop.source, glass.getItem()) + loop.count(loop.output, glass.getItem()));
        assertEquals(
            0,
            loop.tile.getStackInSlot(0)
                .getItemDamage());
    }

    @Test
    void cumulativeMultiDropFitLeavesSourceAndToolUntouched() {
        Rig fortuneRig = new Rig(SccTier.RED_DWARF);
        CappedStorage capped = new CappedStorage(2);
        fortuneRig.world.putTile(0, 65, 0, BreakingTestSupport.STONE, 0, capped);
        fortuneRig.source(BreakingTestSupport.stack(BreakingTestSupport.ORE_ITEM, 1));
        fortuneRig.filter(0, BreakingTestSupport.stack(BreakingTestSupport.ORE_ITEM, 1));
        ItemStack fortune = BreakingTestSupport.fortunePickaxe(1);
        fortuneRig.tile.setInventorySlotContents(0, fortune);
        fortuneRig.tick();
        assertEquals("full", fortuneRig.tile.status());
        assertEquals(1, fortuneRig.count(fortuneRig.source, BreakingTestSupport.ORE_ITEM));
        assertEquals(0L, capped.getCount(0));
        assertEquals(
            0,
            fortuneRig.tile.getStackInSlot(0)
                .getItemDamage());

        Rig doubleRig = new Rig(SccTier.BASIC);
        CappedStorage one = new CappedStorage(1);
        doubleRig.world.putTile(0, 65, 0, BreakingTestSupport.STONE, 0, one);
        doubleRig.source(BreakingTestSupport.stack(BreakingTestSupport.DOUBLE_DROP_BLOCK_ITEM, 1));
        doubleRig.filter(0, BreakingTestSupport.stack(BreakingTestSupport.DOUBLE_DROP_BLOCK_ITEM, 1));
        doubleRig.tile.setInventorySlotContents(0, BreakingTestSupport.pickaxe());
        doubleRig.tick();
        assertEquals("full", doubleRig.tile.status());
        assertEquals(1, doubleRig.count(doubleRig.source, BreakingTestSupport.DOUBLE_DROP_BLOCK_ITEM));
        assertEquals(0L, one.getCount(0));
        assertEquals(
            0,
            doubleRig.tile.getStackInSlot(0)
                .getItemDamage());
    }

    @Test
    void twoCalculatorsShareStockWithoutLossOrDuplication() {
        Rig rig = new Rig(SccTier.BASIC);
        TileEntityBreakingCalculator second = new TileEntityBreakingCalculator(SccTier.BASIC);
        rig.world.putTile(
            1,
            65,
            0,
            BreakingBlocks.basic(),
            BlockBreakingCalculator.metadata(ForgeDirection.NORTH.ordinal(), false),
            second);
        TileEntityChest secondOutput = new TileEntityChest();
        rig.world.putTile(1, 66, 0, BreakingTestSupport.TEST_CHEST, 0, secondOutput);
        second.validate();
        second.invalidatePlan();
        rig.source(BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 2));
        String stoneFilter = BreakingFilters
            .entryForStack(BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 1));
        assertTrue(rig.tile.setFilterEntry(0, stoneFilter));
        assertTrue(second.setFilterEntry(0, stoneFilter));
        rig.tile.setInventorySlotContents(0, BreakingTestSupport.pickaxe());
        second.setInventorySlotContents(0, BreakingTestSupport.pickaxe());
        NetworkCache.clear();
        rig.tick();
        rig.world.time++;
        second.updateEntity();
        assertEquals(0, rig.count(rig.source, BreakingTestSupport.STONE_ITEM));
        assertEquals(1, rig.count(rig.output, BreakingTestSupport.COBBLE));
        assertEquals(1, rig.count(secondOutput, BreakingTestSupport.COBBLE));
        assertEquals(1, rig.tile.brokenSinceLoad());
        assertEquals(1, second.brokenSinceLoad());
    }

    @Test
    void controllerSettingsAndOnlineStateGateWorkAndShedStatus() {
        ControllerConfig config = ControllerConfig.get()
            .copy();
        config.setPower(true);
        config.setRequireController(true);
        ControllerConfig.setGlobal(config);
        NetworkCache.clear();
        Rig rig = new Rig(SccTier.BASIC);
        rig.source(BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 1));
        rig.filter(0, BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 1));
        rig.tile.setInventorySlotContents(0, BreakingTestSupport.pickaxe());
        rig.tick();
        assertEquals("shed", rig.tile.status());
        assertEquals(1, rig.count(rig.source, BreakingTestSupport.STONE_ITEM));

        ControllerConfig free = config.copy();
        free.setPower(false);
        ControllerConfig.setGlobal(free);
        NetworkCache.clear();
        rig.tick();
        assertEquals("working", rig.tile.status());
        assertEquals(0, rig.count(rig.source, BreakingTestSupport.STONE_ITEM));

        ControllerConfig onlineConfig = config.copy();
        onlineConfig.setPower(true);
        onlineConfig.setRequireController(true);
        onlineConfig.setControllerCapacity(1000);
        onlineConfig.setControllerTransfer(100000);
        ControllerConfig.setGlobal(onlineConfig);
        NetworkCache.clear();
        rig.source(BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 1));
        rig.tile.wake();
        rig.tick();
        assertEquals("shed", rig.tile.status());
        assertEquals(1, rig.count(rig.source, BreakingTestSupport.STONE_ITEM));

        TileEntityCalculatorController controller = new TileEntityCalculatorController();
        rig.world.putTile(1, 65, 0, new BlockCalculatorController(), 0, controller);
        NetworkCache.clear();
        rig.tick();
        assertEquals("working", rig.tile.status());
        assertEquals(0, rig.count(rig.source, BreakingTestSupport.STONE_ITEM));

        setControllerOnline(controller, false);
        rig.source(BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 1));
        rig.tile.wake();
        rig.tick();
        assertEquals("shed", rig.tile.status());
        assertEquals(1, rig.count(rig.source, BreakingTestSupport.STONE_ITEM));
    }

    @Test
    void stellarDrillDrawsFeFromControllerAndSpendsItPerBlock() {
        ControllerConfig config = ControllerConfig.get()
            .copy();
        config.setPower(true);
        config.setRequireController(false);
        config.setControllerCapacity(1000);
        config.setControllerTransfer(100000);
        ControllerConfig.setGlobal(config);
        NetworkCache.clear();
        Rig rig = new Rig(SccTier.BASIC);
        TileEntityCalculatorController controller = new TileEntityCalculatorController();
        rig.world.putTile(1, 65, 0, new BlockCalculatorController(), 0, controller);
        assertEquals(250, controller.receiveEnergy(250, false));
        assertEquals(250, controller.getEnergyStored());
        rig.source(BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 1));
        rig.filter(0, BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 1));
        ItemStack drill = new ItemStack(new StellarDrillItem(), 1, 0);
        StellarGear.setTier(drill, 0);
        StellarGear.setEnergy(drill, 0);
        rig.tile.setInventorySlotContents(0, drill);
        NetworkCache.clear();
        rig.tick();
        assertEquals("working", rig.tile.status(), "a fully paid block is not a charge failure");
        assertEquals(0, rig.count(rig.source, BreakingTestSupport.STONE_ITEM));
        assertEquals(1, rig.count(rig.output, BreakingTestSupport.COBBLE));
        assertEquals(150, controller.getEnergyStored(), "only the accepted 100 FE block cost left the controller");
        assertEquals(0, StellarGear.energy(rig.tile.getStackInSlot(0)));

        // Leave the controller at its reserve so the next pass cannot charge the drill.
        controller.energy()
            .consume(50);
        assertEquals(100, controller.getEnergyStored());
        rig.source(BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 1));
        rig.tile.wake();
        rig.tick();
        assertEquals("noenergy", rig.tile.status());
        assertEquals(0, rig.count(rig.source, BreakingTestSupport.STONE_ITEM));
        assertEquals(2, rig.count(rig.output, BreakingTestSupport.COBBLE));
        assertEquals(100, controller.getEnergyStored());
        assertEquals(0, StellarGear.energy(rig.tile.getStackInSlot(0)));
    }

    @Test
    void overdriveRampStarvesCreditsAndPersistsState() {
        ControllerConfig config = ControllerConfig.get()
            .copy();
        config.setOverdrive(true);
        config.setOverdriveMax(128);
        config.setOverdriveRampSeconds(1);
        config.setOverdriveCost(1, 1);
        config.setOverdriveCost(2, 2);
        config.setOverdriveCost(3, 4);
        config.setOverdriveCost(4, 8);
        config.setBreakBlocks(SccTier.SINGULARITY.ordinal(), 16);
        config.setBreakTicks(SccTier.SINGULARITY.ordinal(), 10);
        ControllerConfig.setGlobal(config);
        NetworkCache.clear();
        BreakingChronon.reset();
        Item chronon = BreakingChronon.item();
        assertNotNull(chronon);
        Rig rig = new Rig(SccTier.SINGULARITY);
        for (int slot = 0; slot < 4; slot++) {
            rig.source.setInventorySlotContents(slot, BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 64));
        }
        rig.source.setInventorySlotContents(8, new ItemStack(chronon, 1, 0));
        rig.filter(0, BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 1));
        rig.tile.setInventorySlotContents(0, BreakingTestSupport.pickaxe());
        rig.tile.setOverdriveOn(true);
        assertEquals(256, rig.count(rig.source, BreakingTestSupport.STONE_ITEM));

        for (int tick = 0; tick < 21; tick++) {
            rig.tick();
        }
        assertEquals(1, rig.tile.overdriveStep(), "one Chronon powers the ramp to step 1");
        assertTrue(rig.tile.currentRate() > BreakingGrade.SINGULARITY.blocksPerSecond());
        assertEquals(1, rig.tile.currentChrononCost());
        assertFalse(rig.tile.overdriveStarved());
        assertEquals(0, rig.count(rig.source, chronon));

        NBTTagCompound saved = new NBTTagCompound();
        rig.tile.writeToNBT(saved);
        TileEntityBreakingCalculator loaded = new TileEntityBreakingCalculator();
        loaded.readFromNBT((NBTTagCompound) saved.copy());
        assertTrue(loaded.overdriveOn());
        assertEquals(1, loaded.overdriveStep());
        assertEquals(1, loaded.currentChrononCost());

        for (int tick = 0; tick < 30; tick++) {
            rig.tick();
        }
        assertEquals(0, rig.tile.overdriveStep());
        assertTrue(rig.tile.overdriveStarved(), "empty Chronon credit drops the step and flags starvation");
        assertEquals(0, rig.tile.currentChrononCost());
        assertEquals(0, rig.count(rig.source, chronon));
        assertEquals(
            256,
            rig.count(rig.source, BreakingTestSupport.STONE_ITEM) + rig.count(rig.output, BreakingTestSupport.COBBLE),
            "every broken block produced exactly one cobblestone; no item was lost or duplicated");
        assertEquals(
            0,
            rig.tile.getStackInSlot(0)
                .getItemDamage(),
            "Singularity never wears the tool");
    }

    @Test
    void legacyNbtFiltersMigrateOnlyWithoutFilterEntries() {
        TileEntityBreakingCalculator tile = new TileEntityBreakingCalculator(SccTier.BASIC);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("tier", "basic");
        tag.setString("state", "working");
        tag.setInteger("redstone", 2);
        tag.setBoolean("keepTool", false);
        NBTTagList legacy = new NBTTagList();
        NBTTagCompound entry = new NBTTagCompound();
        entry.setInteger("slot", 4);
        entry.setString("id", "breaking_test:stone");
        legacy.appendTag(entry);
        tag.setTag("filters", legacy);
        tile.readFromNBT(tag);
        String migrated = tile.filterEntry(4);
        assertNotNull(migrated);
        assertEquals("working", tile.status());
        assertEquals(2, tile.redstone());
        assertFalse(tile.keepTool());
        assertEquals(27, tile.filtersCopy().length);

        NBTTagCompound cleared = new NBTTagCompound();
        cleared.setString("tier", "basic");
        cleared.setTag("filterEntries", new NBTTagList());
        tile.readFromNBT(cleared);
        assertEquals(null, tile.filterEntry(4), "filterEntries wins over the legacy filters list");
        assertTrue(tile.keepTool(), "missing keepTool defaults to on");
    }

    @Test
    void blockPlacementAppliesStoredItemState() {
        Rig rig = new Rig(SccTier.YELLOW_STAR);
        rig.tile.setRedstone(2);
        rig.tile.setKeepTool(false);
        rig.tile.setFilterEntry(
            0,
            BreakingFilters.entryForStack(BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 1)));
        ItemStack itemStack = ItemBreakingCalculator
            .stackFor(BreakingBlocks.item(SccTier.YELLOW_STAR), rig.tile.captureState());
        rig.block.onBlockPlacedBy(rig.world, 0, 64, 0, null, itemStack);
        assertEquals(2, rig.tile.redstone());
        assertFalse(rig.tile.keepTool());
        assertNotNull(rig.tile.filterEntry(0));
    }

    private static void setControllerOnline(TileEntityCalculatorController controller, boolean online) {
        try {
            java.lang.reflect.Field field = TileEntityCalculatorController.class.getDeclaredField("online");
            field.setAccessible(true);
            field.setBoolean(controller, online);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Bulk storage with one slot and a small fixed capacity for cumulative fit tests. */
    private static final class CappedStorage extends TileEntity implements BulkStorage {

        private final long capacity;
        private long count;
        private ItemStack prototype;

        CappedStorage(long capacity) {
            this.capacity = capacity;
        }

        @Override
        public int getSlotCount() {
            return 1;
        }

        @Override
        public ItemStack getPrototype(int slot) {
            return slot == 0 && prototype != null ? prototype.copy() : null;
        }

        @Override
        public long getCount(int slot) {
            return slot == 0 ? count : 0L;
        }

        @Override
        public boolean canInsert(int slot, ItemStack stack) {
            return slot == 0 && stack != null && stack.getItem() != null;
        }

        @Override
        public long getCapacity(int slot, ItemStack stack) {
            return slot == 0 ? capacity : 0L;
        }

        @Override
        public long insert(int slot, ItemStack stack, long amount, boolean simulate) {
            if (slot != 0 || stack == null || stack.getItem() == null || amount <= 0L) {
                return 0L;
            }
            if (prototype != null) {
                ItemKey existing = ItemKey.of(prototype);
                ItemKey incoming = ItemKey.of(stack);
                if (existing == null || !existing.equals(incoming)) {
                    return 0L;
                }
            }
            long accepted = Math.min(amount, Math.max(0L, capacity - count));
            if (!simulate && accepted > 0L) {
                if (prototype == null) {
                    prototype = stack.copy();
                    prototype.stackSize = 1;
                }
                count += accepted;
            }
            return accepted;
        }

        @Override
        public long extract(int slot, ItemStack stack, long amount, boolean simulate) {
            if (slot != 0 || prototype == null || stack == null || amount <= 0L) {
                return 0L;
            }
            ItemKey existing = ItemKey.of(prototype);
            if (existing == null || !existing.equals(ItemKey.of(stack))) {
                return 0L;
            }
            long taken = Math.min(amount, count);
            if (!simulate && taken > 0L) {
                count -= taken;
                if (count <= 0L) {
                    prototype = null;
                }
            }
            return taken;
        }

        @Override
        public boolean isVoid(int slot) {
            return false;
        }

        @Override
        public boolean isCreative(int slot) {
            return false;
        }

        @Override
        public void contentChanged() {}
    }

    @Test
    void breaksStoneIntoOutputAndWearsThePickaxe() {
        Rig rig = new Rig(SccTier.BASIC);
        rig.source(BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 3));
        rig.filter(0, BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 1));
        ItemStack pick = BreakingTestSupport.pickaxe();
        rig.tile.setInventorySlotContents(0, pick);
        int before = pick.getItemDamage();
        rig.tick();
        assertEquals(2, rig.source.getStackInSlot(0).stackSize);
        assertEquals(1, rig.count(rig.output, BreakingTestSupport.COBBLE));
        assertEquals("working", rig.tile.status());
        assertEquals(
            before + 1,
            rig.tile.getStackInSlot(0)
                .getItemDamage());
        assertEquals(1, rig.tile.brokenSinceLoad());
        // Cooldown/ticks=1 makes the next pass immediate and empties the source one at a time.
        rig.tick();
        rig.tick();
        assertEquals(0, rig.count(rig.source, BreakingTestSupport.STONE_ITEM));
        assertEquals(3, rig.count(rig.output, BreakingTestSupport.COBBLE));
    }

    @Test
    void blocksCarriedOverTheTimeLimitAreNotAWholeOperationMore() {
        ControllerConfig config = ControllerConfig.get();
        config.setBreakBlocks(0, 40);
        config.setBreakTicks(0, 10);
        Rig rig = new Rig(SccTier.BASIC);
        for (int slot = 0; slot < 27; slot++) {
            rig.source.setInventorySlotContents(slot, BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 64));
        }
        rig.filter(0, BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 1));
        rig.tile.setInventorySlotContents(0, BreakingTestSupport.pickaxe());
        rig.tile.workNanosBudget = 0L;
        for (int tick = 1; tick <= 10; tick++) {
            rig.tick();
            assertTrue(rig.tile.brokenSinceLoad() <= 40L, "tick " + tick + ": " + rig.tile.brokenSinceLoad());
        }
        assertEquals(40L, rig.tile.brokenSinceLoad());
        assertEquals(0, rig.tile.pendingBlocks());
        rig.tick();
        assertEquals(56L, rig.tile.brokenSinceLoad());
    }

    @Test
    void fullOutputLeavesSourceAndToolUntouched() {
        Rig rig = new Rig(SccTier.BASIC);
        rig.source(BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 2));
        rig.filter(0, BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 1));
        ItemStack pick = BreakingTestSupport.pickaxe();
        rig.tile.setInventorySlotContents(0, pick);
        for (int i = 0; i < rig.output.getSizeInventory(); i++) {
            rig.output.setInventorySlotContents(i, BreakingTestSupport.stack(BreakingTestSupport.DIRT_ITEM, 64));
        }
        int before = pick.getItemDamage();
        rig.tick();
        assertEquals("full", rig.tile.status());
        assertEquals(2, rig.source.getStackInSlot(0).stackSize);
        assertEquals(0, rig.count(rig.output, BreakingTestSupport.COBBLE));
        assertEquals(
            before,
            rig.tile.getStackInSlot(0)
                .getItemDamage());
    }

    @Test
    void misbehavingOutputRollsBackOrDeliversEveryDropWithoutLoss() {
        Rig rig = new Rig(SccTier.BASIC);
        MisbehavingStorage broken = new MisbehavingStorage();
        rig.world.putTile(0, 65, 0, BreakingTestSupport.STONE, 0, broken);
        rig.source(BreakingTestSupport.stack(BreakingTestSupport.DOUBLE_DROP_BLOCK_ITEM, 1));
        rig.filter(0, BreakingTestSupport.stack(BreakingTestSupport.DOUBLE_DROP_BLOCK_ITEM, 1));
        rig.tile.setInventorySlotContents(0, BreakingTestSupport.pickaxe());
        rig.tick();
        assertEquals("full", rig.tile.status());
        assertEquals(0, rig.count(rig.source, BreakingTestSupport.DOUBLE_DROP_BLOCK_ITEM));
        assertEquals(1, broken.getCount(0), "the output accepted one drop and refused rollback");
        // The other drop is delivered back into readable network storage (source chest), never lost.
        assertEquals(1, rig.count(rig.source, BreakingTestSupport.COBBLE));
        assertEquals(2, broken.getCount(0) + rig.count(rig.source, BreakingTestSupport.COBBLE));
    }

    private static final class MisbehavingStorage extends TileEntity implements BulkStorage {

        private int acceptedReal;
        private int count;

        @Override
        public int getSlotCount() {
            return 2;
        }

        @Override
        public ItemStack getPrototype(int slot) {
            return null;
        }

        @Override
        public long getCount(int slot) {
            return slot == 0 ? count : 0L;
        }

        @Override
        public boolean canInsert(int slot, ItemStack stack) {
            return stack != null;
        }

        @Override
        public long getCapacity(int slot, ItemStack stack) {
            return 64L;
        }

        @Override
        public long insert(int slot, ItemStack stack, long amount, boolean simulate) {
            if (stack == null || amount <= 0L) {
                return 0L;
            }
            if (simulate) {
                return amount;
            }
            if (acceptedReal == 0) {
                acceptedReal = 1;
                count = 1;
                return Math.min(1L, amount);
            }
            return 0L;
        }

        @Override
        public long extract(int slot, ItemStack prototype, long amount, boolean simulate) {
            return 0L;
        }

        @Override
        public boolean isVoid(int slot) {
            return false;
        }

        @Override
        public boolean isCreative(int slot) {
            return false;
        }

        @Override
        public void contentChanged() {}
    }

    @Test
    void redstoneModesPauseAndResumeAndWakeResetsCooldown() {
        Rig rig = new Rig(SccTier.BASIC);
        rig.source(BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 3));
        rig.filter(0, BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 1));
        rig.tile.setInventorySlotContents(0, BreakingTestSupport.pickaxe());
        rig.tile.setRedstone(1);
        rig.world.powered = false;
        rig.tick();
        assertEquals("redstone", rig.tile.status());
        assertEquals(3, rig.count(rig.source, BreakingTestSupport.STONE_ITEM));
        rig.world.powered = true;
        rig.tile.wake();
        rig.tick();
        assertEquals("working", rig.tile.status());
        assertEquals(2, rig.count(rig.source, BreakingTestSupport.STONE_ITEM));
        rig.tile.setRedstone(2);
        rig.world.powered = true;
        rig.tile.wake();
        rig.tick();
        assertEquals("redstone", rig.tile.status());
        assertEquals(2, rig.count(rig.source, BreakingTestSupport.STONE_ITEM));
        rig.world.powered = false;
        rig.tile.wake();
        rig.tick();
        assertEquals(1, rig.count(rig.source, BreakingTestSupport.STONE_ITEM));
    }

    @Test
    void filtersPlansTagsDenyAndCyclingStayMetadataAware() {
        BreakingTestSupport.init();
        String tag = "breakingTestStone";
        String entry = BreakingFilters.tagEntry(tag, BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 1));
        assertNotNull(entry);
        assertTrue(entry.startsWith("t:" + tag + "@"));
        String exactStone = BreakingFilters.entryForStack(BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 1));
        assertNotNull(exactStone);
        assertTrue(exactStone.startsWith("x:"));

        Rig rig = new Rig(SccTier.BASIC);
        rig.source(BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 1));
        assertTrue(tileSet(rig.tile, 0, exactStone));
        // A tag rule with the same pattern is rejected even if its icon metadata differs.
        assertTrue(tileSet(rig.tile, 1, entry));
        assertFalse(rig.tile.setFilterEntry(2, BreakingFilters.tagEntry(tag, null)));
        rig.tile.setInventorySlotContents(0, BreakingTestSupport.pickaxe());
        rig.tick();
        assertEquals("working", rig.tile.status());
        assertEquals(1, rig.count(rig.output, BreakingTestSupport.COBBLE));

        // Deny slot vetoes the same stock even when an allow slot exists.
        Rig denied = new Rig(SccTier.BASIC);
        denied.source(BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 1));
        tileSet(denied.tile, 0, exactStone);
        tileSet(denied.tile, 1, "!" + exactStone);
        denied.tile.setInventorySlotContents(0, BreakingTestSupport.pickaxe());
        denied.tick();
        assertEquals("empty", denied.tile.status());
        assertEquals(1, denied.count(denied.source, BreakingTestSupport.STONE_ITEM));

        String exact = BreakingFilters
            .entryForStack(BreakingTestSupport.stack(BreakingTestSupport.DOUBLE_DROP_BLOCK_ITEM, 1));
        assertTrue(exact.startsWith("x:"));
        assertTrue(exact.contains("|"));
        assertTrue(BreakingFilters.isBlockEntry(exact));
        assertEquals("t:" + tag, BreakingFilters.ruleOf("!" + entry));
        ItemStack icon = BreakingFilters.iconStack(entry);
        assertEquals(BreakingTestSupport.STONE_ITEM, icon.getItem());
    }

    private static boolean tileSet(TileEntityBreakingCalculator tile, int slot, String entry) {
        return tile.setFilterEntry(slot, entry);
    }

    @Test
    void nbtReloadAndTierUpgradeKeepSettingsFiltersAndTool() {
        Rig rig = new Rig(SccTier.BASIC);
        rig.tile.setFilterEntry(
            0,
            BreakingFilters.entryForStack(BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 1)));
        rig.tile.setRedstone(2);
        rig.tile.setKeepTool(false);
        rig.tile.setOverdriveOn(true);
        rig.tile.setInventorySlotContents(0, BreakingTestSupport.fortunePickaxe(1));
        NBTTagCompound saved = new NBTTagCompound();
        rig.tile.writeToNBT(saved);

        TileEntityBreakingCalculator loaded = new TileEntityBreakingCalculator();
        loaded.readFromNBT((NBTTagCompound) saved.copy());
        assertEquals(SccTier.BASIC, loaded.tier());
        assertEquals(2, loaded.redstone());
        assertFalse(loaded.keepTool());
        assertTrue(loaded.overdriveOn());
        assertEquals(rig.tile.filterEntry(0), loaded.filterEntry(0));
        assertNotNull(loaded.tool());
        assertEquals(
            0,
            loaded.tool()
                .getItemDamage());

        // Upgrade swap: target block/tile gets the next tier while all settings move over.
        BlockBreakingCalculator target = BreakingBlocks.block(SccTier.RED_DWARF);
        assertTrue(TierUpgrades.swap(rig.world, 0, 64, 0, target));
        assertSame(target, rig.world.getBlock(0, 64, 0));
        TileEntity after = rig.world.getTileEntity(0, 64, 0);
        assertTrue(after instanceof TileEntityBreakingCalculator);
        TileEntityBreakingCalculator upgraded = (TileEntityBreakingCalculator) after;
        assertEquals(SccTier.RED_DWARF, upgraded.tier());
        assertEquals(2, upgraded.redstone());
        assertFalse(upgraded.keepTool());
        assertEquals(rig.tile.filterEntry(0), upgraded.filterEntry(0));
        assertNotNull(upgraded.tool());
        assertEquals(SccTier.BASIC, loaded.tier());
    }

    @Test
    void blockBreakDropsToolAndCarriesBlockStateInItemNbt() {
        Rig rig = new Rig(SccTier.YELLOW_STAR);
        rig.tile.setFilterEntry(
            0,
            BreakingFilters.entryForStack(BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 1)));
        rig.tile.setRedstone(1);
        rig.tile.setKeepTool(false);
        rig.tile.setInventorySlotContents(0, BreakingTestSupport.pickaxe());
        BlockBreakingCalculator block = BreakingBlocks.block(SccTier.YELLOW_STAR);
        block.breakBlock(rig.world, 0, 64, 0, block, 0);
        assertTrue(rig.world.spawned.size() >= 1, "breaking the block drops the held tool");
        boolean toolDropped = false;
        for (Object entity : rig.world.spawned) {
            if (entity instanceof net.minecraft.entity.item.EntityItem) {
                ItemStack stack = ((net.minecraft.entity.item.EntityItem) entity).getEntityItem();
                if (stack != null && stack.getItem() == BreakingTestSupport.PICKAXE) {
                    toolDropped = true;
                }
            }
        }
        assertTrue(toolDropped);
        java.util.ArrayList<ItemStack> drops = block.getDrops(rig.world, 0, 64, 0, 0, 0);
        assertEquals(1, drops.size());
        ItemStack droppedBlock = drops.get(0);
        assertNotNull(droppedBlock.getTagCompound());
        NBTTagCompound state = droppedBlock.getTagCompound();
        assertEquals("yellow_star", state.getString("tier"));
        assertEquals(1, state.getInteger("redstone"));
        assertFalse(state.getBoolean("keepTool"));
        assertFalse(state.hasKey("tool"), "the block item must not duplicate the dropped tool");
        NBTTagList entries = state.getTagList("filterEntries", 8);
        assertEquals(27, entries.tagCount());
        assertEquals(rig.tile.filterEntry(0), entries.getStringTagAt(0));
        TileEntityBreakingCalculator placed = new TileEntityBreakingCalculator(BreakingGrade.of(SccTier.YELLOW_STAR));
        placed.applyState(state);
        assertEquals(1, placed.redstone());
        assertFalse(placed.keepTool());
        assertNotNull(placed.filterEntry(0));
        assertTrue(placed.tool() == null);
    }

    @Test
    void overdriveMathAndHiddenChrononSwitch() {
        BreakingGrade singular = BreakingGrade.SINGULARITY;
        assertTrue(BreakingOverdrive.available(singular));
        assertEquals(singular.blocksPerSecond(), BreakingOverdrive.rate(singular, 0), 1.0E-9D);
        assertEquals(128.0D, BreakingOverdrive.rate(singular, 4), 1.0E-9D);
        assertEquals(8, BreakingOverdrive.cost(4));
        assertEquals(300, BreakingOverdrive.rampTicks());
        assertFalse(BreakingOverdrive.available(BreakingGrade.NEUTRON_STAR));

        BreakingChronon.reset();
        assertFalse(BreakingChronon.obtainable());
        assertNotNull(BreakingChronon.item());
        TileEntityBreakingCalculator tile = new TileEntityBreakingCalculator(singular);
        assertFalse(tile.overdriveVisible());
        assertFalse(tile.toggleOverdrive());
        assertFalse(tile.overdriveOn());
        tile.setOverdriveOn(true);
        assertTrue(tile.overdriveOn());
        assertEquals(0, tile.overdriveStep(), "step stays zero until the ramp runs");
        tile.setOverdriveOn(false);
        assertFalse(tile.overdriveOn());
    }

    @Test
    void seededRandomTransactionsConserveEveryItemAcrossSeeds() {
        for (int seed = 0; seed < 12; seed++) {
            ControllerConfig config = ControllerConfig.get()
                .copy();
            config.setBreakBlocks(SccTier.RED_DWARF.ordinal(), 32);
            config.setBreakTicks(SccTier.RED_DWARF.ordinal(), 1);
            ControllerConfig.setGlobal(config);
            NetworkCache.clear();
            Rig rig = new Rig(SccTier.RED_DWARF);
            rig.world.rand = new Random(9000L + seed);
            rig.source.setInventorySlotContents(0, BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 8));
            rig.source.setInventorySlotContents(1, BreakingTestSupport.stack(BreakingTestSupport.ORE_ITEM, 8));
            rig.filter(0, BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 1));
            rig.filter(1, BreakingTestSupport.stack(BreakingTestSupport.ORE_ITEM, 1));
            rig.tile.setInventorySlotContents(0, BreakingTestSupport.fortunePickaxe(1));
            rig.tick();
            assertEquals(0, rig.count(rig.source, BreakingTestSupport.STONE_ITEM), "seed " + seed);
            assertEquals(0, rig.count(rig.source, BreakingTestSupport.ORE_ITEM), "seed " + seed);
            assertEquals(8, rig.count(rig.output, BreakingTestSupport.COBBLE), "seed " + seed);
            assertEquals(24, rig.count(rig.output, BreakingTestSupport.GEM), "seed " + seed);
            int before = 8 + 8;
            int after = rig.count(rig.output, BreakingTestSupport.COBBLE)
                + rig.count(rig.output, BreakingTestSupport.GEM) / 3;
            assertEquals(before, after, "each block yielded its exact drops, nothing lost or duplicated");
        }
    }

    @Test
    void noOutputAndNoToolAndSpentStatuses() {
        Rig rig = new Rig(SccTier.BASIC);
        rig.source(BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 1));
        rig.filter(0, BreakingTestSupport.stack(BreakingTestSupport.STONE_ITEM, 1));
        rig.tick();
        assertEquals("notool", rig.tile.status());

        rig.tile.setInventorySlotContents(0, BreakingTestSupport.pickaxe());
        rig.tile.getStackInSlot(0)
            .setItemDamage(
                rig.tile.getStackInSlot(0)
                    .getMaxDamage() - 1);
        rig.tick();
        assertEquals("spent", rig.tile.status());

        rig.tile.setKeepTool(false);
        rig.tile.setInventorySlotContents(0, BreakingTestSupport.pickaxe());
        rig.world.removeBlock(0, 65, 0);
        rig.tick();
        assertEquals("nooutput", rig.tile.status());
    }

    @Test
    void unsafeTileEntityAndNodropsStatusesRefuseWithoutConsuming() {
        Rig tileRig = new Rig(SccTier.BASIC);
        tileRig.source(BreakingTestSupport.stack(BreakingTestSupport.TILE_ITEM, 1));
        String tileEntry = BreakingFilters.entryForStack(BreakingTestSupport.stack(BreakingTestSupport.TILE_ITEM, 1));
        assertNotNull(tileEntry);
        assertTrue(tileRig.tile.setFilterEntry(0, tileEntry));
        tileRig.tile.setInventorySlotContents(0, BreakingTestSupport.pickaxe());
        tileRig.tick();
        assertEquals("unsafe", tileRig.tile.status());
        assertEquals("tile_entity", tileRig.tile.refusal());
        assertEquals(1, tileRig.count(tileRig.source, BreakingTestSupport.TILE_ITEM));
        assertEquals(
            0,
            tileRig.tile.getStackInSlot(0)
                .getItemDamage());

        Rig glassRig = new Rig(SccTier.BASIC);
        glassRig.source(BreakingTestSupport.stack(BreakingTestSupport.GLASS_ITEM, 1));
        glassRig.filter(0, BreakingTestSupport.stack(BreakingTestSupport.GLASS_ITEM, 1));
        glassRig.tile.setInventorySlotContents(0, BreakingTestSupport.pickaxe());
        glassRig.tick();
        assertEquals("nodrops", glassRig.tile.status());
        assertEquals(1, glassRig.count(glassRig.source, BreakingTestSupport.GLASS_ITEM));
        assertEquals(
            0,
            glassRig.tile.getStackInSlot(0)
                .getItemDamage());
    }
}
