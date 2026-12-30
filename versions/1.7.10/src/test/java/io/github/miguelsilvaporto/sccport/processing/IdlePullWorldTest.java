package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityFurnace;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import foreign.test.DistributorTestBlocks;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.BlockStorageConnector;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageConnector;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.distributor.DistributorTestWorld;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** An idle calculator in a world: what it may pull out of the block it faces, also after a restart. */
class IdlePullWorldTest {

    private static final int SOUTH = 3;
    private static final int WEST = 4;
    private static final int EAST = 5;

    static {
        try {
            TileEntity.addMapping(TileEntityProcessingCalculator.class, "scc_test_processing_calculator");
        } catch (IllegalArgumentException alreadyMapped) {
            // Another test class registered the first mapping.
        }
    }

    private DistributorTestWorld world;
    private SidedTestMachine storage;

    @BeforeEach
    void emptyWorld() {
        world = DistributorTestWorld.create();
        world.emptySavedData();
        world.loadChunk(-1, 0);
        world.loadChunk(0, -1);
        storage = new PlainInventory(27);
        world.putTile(0, 64, 2, DistributorTestBlocks.STONE, 0, storage);
        world.putTile(0, 64, 1, new BlockStorageConnector(), SOUTH, new TileEntityStorageConnector(SOUTH));
        world.putBlock(1, 64, 1, new BlockCable(), BlockCable.META_CABLE);
        world.putBlock(2, 64, 1, new BlockCable(), BlockCable.META_CABLE);
    }

    /** No sides: the class only looks like a chest of another mod. */
    private static final class PlainInventory extends SidedTestMachine {

        PlainInventory(int size) {
            super(new SidedTestMachine.Slot[size]);
            java.util.Arrays.fill(kinds, SidedTestMachine.Slot.INPUT);
        }

        @Override
        public boolean canInsertItem(int slot, ItemStack stack, int side) {
            return true;
        }
    }

    /** A chest or crate without any face rules. */
    static final class Crate extends TileEntity implements net.minecraft.inventory.IInventory {

        final net.minecraft.inventory.InventoryBasic inside = new net.minecraft.inventory.InventoryBasic("", false, 9);

        @Override
        public int getSizeInventory() {
            return inside.getSizeInventory();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return inside.getStackInSlot(slot);
        }

        @Override
        public ItemStack decrStackSize(int slot, int count) {
            return inside.decrStackSize(slot, count);
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            return null;
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            inside.setInventorySlotContents(slot, stack);
        }

        @Override
        public String getInventoryName() {
            return "crate";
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
        public boolean isUseableByPlayer(net.minecraft.entity.player.EntityPlayer player) {
            return true;
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            return true;
        }
    }

    private long stored(Item item) {
        long count = 0L;
        for (ItemStack stack : storage.slots) {
            if (stack != null && stack.getItem() == item) {
                count += stack.stackSize;
            }
        }
        return count;
    }

    private TileEntityProcessingCalculator calculator(int x, int z, int facing) {
        TileEntityProcessingCalculator tile = new TileEntityProcessingCalculator(SccTier.BASIC);
        world.putTile(
            x,
            64,
            z,
            new BlockProcessingCalculator(SccTier.BASIC),
            BlockProcessingCalculator.metadata(facing, false),
            tile);
        return tile;
    }

    private static void ticks(int count, TileEntityProcessingCalculator... tiles) {
        for (int i = 0; i < count; i++) {
            for (TileEntityProcessingCalculator tile : tiles) {
                tile.updateEntity();
            }
        }
    }

    /** What a calculator of the released version writes: Pull was on, and did nothing. */
    private static NBTTagCompound savedByTheOldVersion() {
        NBTTagCompound settings = new NBTTagCompound();
        settings.setBoolean("autoPull", true);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag("settings", settings);
        return tag;
    }

    @Test
    void anOldCalculatorLeavesAPlainInventoryAloneUntilThePlayerSwitchesPullOn() {
        Item gold = item("idle_gold");
        Crate crate = new Crate();
        for (int slot = 0; slot < 9; slot++) {
            crate.setInventorySlotContents(slot, stack(gold, 10));
        }
        world.putTile(1, 64, 0, DistributorTestBlocks.STONE, 0, crate);
        TileEntityProcessingCalculator tile = calculator(0, 0, EAST);
        tile.readFromNBT(savedByTheOldVersion());
        tile.xCoord = 0;
        tile.yCoord = 64;
        tile.zCoord = 0;
        ticks(200, tile);
        assertEquals(0L, stored(gold), "an existing base must not change");

        TileEntityProcessingCalculator placed = calculator(0, 0, EAST);
        ticks(200, placed);
        assertEquals(0L, stored(gold), "neither does a new one empty a chest by itself");

        new ProcessingActionMessage(0, 64, 0, ProcessingActionMessage.TOGGLE_AUTO_PULL, 0, 0, 0).applyTo(placed);
        new ProcessingActionMessage(0, 64, 0, ProcessingActionMessage.TOGGLE_AUTO_PULL, 0, 0, 0).applyTo(placed);
        NBTTagCompound saved = new NBTTagCompound();
        placed.writeToNBT(saved);
        TileEntityProcessingCalculator again = calculator(0, 0, EAST);
        again.readFromNBT(saved);
        ticks(60, again);
        assertEquals(10L, stored(gold), "switched on by the player, and that survives a restart");
    }

    @Test
    void aFurnaceIsEmptiedWithoutAsking() {
        Item ore = item("idle_ore");
        Item ingot = item("idle_ingot");
        TileEntityFurnace furnace = new TileEntityFurnace();
        world.putTile(1, 64, 0, DistributorTestBlocks.STONE, 0, furnace);
        furnace.setInventorySlotContents(0, stack(ore, 3));
        furnace.setInventorySlotContents(2, stack(ingot, 5));
        ticks(60, calculator(0, 0, EAST));
        assertEquals(5L, stored(ingot));
        assertEquals(0L, stored(ore));
        assertEquals(3, furnace.getStackInSlot(0).stackSize);
    }

    @Test
    void afterARestartTheResultOfAWaitingOrderIsNotPulled() {
        Item ore = item("claim_ore");
        Item ingot = item("claim_ingot");
        TaughtRecipe smelt = new TaughtRecipe(
            "smelt",
            FurnaceMachineTarget.TYPE,
            key(ingot),
            1,
            Collections.singletonList(new RecipeIngredient(key(ore), 1, false)));
        storage.slots[0] = stack(ore, 1);
        TileEntityFurnace furnace = new TileEntityFurnace() {

            @Override
            public boolean isItemValidForSlot(int slot, ItemStack stack) {
                return slot != 2;
            }
        };
        world.putTile(1, 64, 0, DistributorTestBlocks.STONE, 0, furnace);
        calculator(0, 0, EAST);
        CraftPlan plan = CraftPlanner.plan(
            stack(ingot, 1),
            1,
            Collections.singletonMap(key(ore), 1L),
            new MachineRecipeSource(RecipeSource.empty(), Collections.singletonList(smelt)),
            FluidStore.empty(),
            FluidOption.AUTO);
        ProcessingOrderJob job = ProcessingOrders.start(world, 0, 64, 0, null, plan);
        assertTrue(job != null);
        ProcessingOrders.tickWorld(world);
        assertEquals(1, furnace.getStackInSlot(0).stackSize, job.message());
        furnace.setInventorySlotContents(0, null);
        furnace.setInventorySlotContents(2, stack(ingot, 1));

        // Restart: every object is new, the claims are gone, the order has not had its turn yet.
        NBTTagCompound orders = new NBTTagCompound();
        ProcessingOrders.SavedData saved = (ProcessingOrders.SavedData) world.perWorldStorage
            .loadData(ProcessingOrders.SavedData.class, "scc_processing_orders");
        saved.writeToNBT(orders);
        ProcessingOrders.SavedData loaded = new ProcessingOrders.SavedData("scc_processing_orders");
        loaded.readFromNBT(orders);
        world.emptySavedData();
        world.perWorldStorage.setData("scc_processing_orders", loaded);
        TileEntityFurnace same = new TileEntityFurnace();
        world.putTile(1, 64, 0, DistributorTestBlocks.STONE, 0, same);
        same.setInventorySlotContents(2, stack(ingot, 1));
        TileEntityProcessingCalculator first = calculator(0, 0, EAST);
        TileEntityProcessingCalculator second = calculator(2, 0, WEST);
        ticks(100, first, second);
        assertEquals(0L, stored(ingot), "the result belongs to the order");
        assertEquals(1, same.getStackInSlot(2).stackSize);

        for (int i = 0; i < 10 && ProcessingOrders.tickWorld(world) > 0; i++) {
            ticks(1, first, second);
        }
        assertEquals(
            0,
            ProcessingOrders.jobs(world)
                .size(),
            "the order is done, not waiting for ever");
        assertEquals(1L, stored(ingot));
        same.setInventorySlotContents(2, stack(ingot, 4));
        ticks(60, first, second);
        assertEquals(5L, stored(ingot), "and then the machine is free again");
    }

    @Test
    void afterARestartTheResultOfAnotherCalculatorIsNotPulled() {
        Item ore = item("other_ore");
        Item ingot = item("other_ingot");
        TaughtRecipe smelt = new TaughtRecipe(
            "smelt",
            TaughtRecipe.ANY_MACHINE,
            key(ingot),
            1,
            Collections.singletonList(new RecipeIngredient(key(ore), 1, false)));
        storage.slots[0] = stack(ore, 1);
        TileEntityFurnace furnace = new TileEntityFurnace() {

            @Override
            public boolean isItemValidForSlot(int slot, ItemStack stack) {
                return slot != 2;
            }
        };
        world.putTile(1, 64, 0, DistributorTestBlocks.STONE, 0, furnace);
        TileEntityProcessingCalculator first = calculator(0, 0, EAST);
        first.recipeBook()
            .set(SccTier.BASIC, 0, smelt);
        assertTrue(first.startRecipe(0, 1L));
        ticks(3, first);
        assertTrue(
            furnace.getStackInSlot(0) != null,
            first.engine()
                .status() + " "
                + first.engine()
                    .message());
        NBTTagCompound saved = new NBTTagCompound();
        first.writeToNBT(saved);

        TileEntityFurnace same = new TileEntityFurnace();
        same.setInventorySlotContents(2, stack(ingot, 1));
        world.putTile(1, 64, 0, DistributorTestBlocks.STONE, 0, same);
        first = calculator(0, 0, EAST);
        first.readFromNBT(saved);
        TileEntityProcessingCalculator second = calculator(2, 0, WEST);
        ticks(60, second);
        assertEquals(1, same.getStackInSlot(2).stackSize, "it waits for the calculator that ordered it");
        ticks(60, first, second);
        assertEquals(
            ProcessingEngine.Status.DONE,
            first.engine()
                .status());
        assertEquals(1L, stored(ingot));
    }

    @Test
    void aMachineAtTheEdgeOfTheLoadedWorldMayBelongToACalculatorThatIsNotLoaded() {
        Item ingot = item("edge_ingot");
        TileEntityFurnace furnace = new TileEntityFurnace();
        furnace.setInventorySlotContents(2, stack(ingot, 5));
        world.putTile(15, 64, 5, DistributorTestBlocks.STONE, 0, furnace);
        TileEntityProcessingCalculator tile = calculator(14, 5, EAST);
        ticks(60, tile);
        assertEquals(5, furnace.getStackInSlot(2).stackSize);
    }

    /** What a player smelted himself blocks the furnace for an order, so it has to be cleared for it. */
    @Test
    void pullMakesRoomForAnOrderThatWaitsForTheMachine() {
        Item ore = item("room_ore");
        Item ingot = item("room_ingot");
        Item glass = item("room_glass");
        TaughtRecipe smelt = new TaughtRecipe(
            "smelt",
            FurnaceMachineTarget.TYPE,
            key(ingot),
            1,
            Collections.singletonList(new RecipeIngredient(key(ore), 1, false)));
        storage.slots[0] = stack(ore, 1);
        TileEntityFurnace furnace = new TileEntityFurnace() {

            @Override
            public boolean isItemValidForSlot(int slot, ItemStack stack) {
                return slot != 2;
            }
        };
        furnace.setInventorySlotContents(2, stack(glass, 64));
        world.putTile(1, 64, 0, DistributorTestBlocks.STONE, 0, furnace);
        TileEntityProcessingCalculator tile = calculator(0, 0, EAST);
        CraftPlan plan = CraftPlanner.plan(
            stack(ingot, 1),
            1,
            Collections.singletonMap(key(ore), 1L),
            new MachineRecipeSource(RecipeSource.empty(), Collections.singletonList(smelt)),
            FluidStore.empty(),
            FluidOption.AUTO);
        assertTrue(ProcessingOrders.start(world, 0, 64, 0, null, plan) != null);
        for (int i = 0; i < 100; i++) {
            ProcessingOrders.tickWorld(world);
            tile.updateEntity();
        }
        assertEquals(64L, stored(glass));
        assertTrue(furnace.getStackInSlot(0) != null, "the order has begun");
    }

    /** A block whose damage is its kind and whose other metadata bits are facing and state. */
    private static final class KindBlock extends net.minecraft.block.Block {

        KindBlock() {
            super(net.minecraft.block.material.Material.iron);
            setBlockName("scc_test_kind");
        }

        @Override
        public int damageDropped(int meta) {
            return meta & 1;
        }
    }

    @Test
    void aMachineKeepsItsTypeWhenItTurnsOrRuns() {
        net.minecraft.block.Block block = new KindBlock();
        ProcessingTestSupport.registerBlock(block, "scc_processing_test:kind_block");
        TileEntityProcessingCalculator tile = calculator(0, 0, EAST);
        world.putTile(1, 64, 0, block, 1, new Crate());
        String first = tile.targetMachineType();
        assertEquals("scc_processing_test:kind_block@1", first);
        for (int meta = 3; meta < 16; meta += 2) {
            world.putTile(1, 64, 0, block, meta, new Crate());
            assertEquals(first, tile.targetMachineType(), "metadata " + meta);
        }
        world.putTile(1, 64, 0, block, 2, new Crate());
        assertEquals("scc_processing_test:kind_block@0", tile.targetMachineType(), "another kind");

        gregtech.test.FakeMetaTile gregTech = new gregtech.test.FakeMetaTile(1234);
        world.putTile(1, 64, 0, block, 2, gregTech);
        String machine = tile.targetMachineType();
        assertEquals("scc_processing_test:kind_block@1234", machine);
        assertTrue(
            new TaughtRecipe(
                "old",
                "scc_processing_test:kind_block",
                key(item("kind_out")),
                1,
                Collections.singletonList(new RecipeIngredient(key(item("kind_in")), 1, false)))
                    .matchesMachine(machine),
            "recipes of the released version have no kind");
    }

    @Test
    void aConstructorPlacesNoOtherKindThanTheOneNamed() {
        Item kinds = item("constructor_kinds");
        kinds.setHasSubtypes(true);
        storage.slots[0] = stack(kinds, 4, 3);
        io.github.miguelsilvaporto.sccport.parts.TileEntityConstructor tile = new io.github.miguelsilvaporto.sccport.parts.TileEntityConstructor();
        world.putTile(0, 65, 1, new io.github.miguelsilvaporto.sccport.parts.BlockConstructor(), 1, tile);
        world.putBlock(1, 65, 1, new BlockCable(), BlockCable.META_CABLE);
        tile.cycleMode();
        tile.setEvery(1);
        String id = "i:" + Item.itemRegistry.getNameForObject(kinds);
        tile.setFilterEntry(0, id + "|5");
        tile.updateEntity();
        assertEquals(4L, stored(kinds), "damage 3 is something else");
        assertEquals(0L, tile.placed());

        // An entry of the released version names no damage and means every kind.
        tile.setFilterEntry(0, id);
        tile.setEvery(1);
        tile.updateEntity();
        assertEquals(1L, tile.placed());
        assertEquals(3L, stored(kinds));
        tile.setFilterEntry(0, id + "|3");
        tile.setEvery(1);
        tile.updateEntity();
        assertEquals(2L, stored(kinds));
    }
}
