package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.controller.ControllerJoin;
import io.github.miguelsilvaporto.sccport.controller.UpgradeGroup;
import io.github.miguelsilvaporto.sccport.tier.SccRecipes;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.Upgradable;

/** Block family, settings, actions, sync and recipe persistence of the Processing Calculator. */
class ProcessingCalculatorTileTest {

    static {
        try {
            net.minecraft.tileentity.TileEntity
                .addMapping(TileEntityProcessingCalculator.class, "scc_test_processing_calculator");
        } catch (IllegalArgumentException alreadyMapped) {
            // Another test class registered the first mapping.
        }
    }

    private static TaughtRecipe recipe(String id, Item out, int outCount, Item... inputs) {
        List<RecipeIngredient> list = new java.util.ArrayList<RecipeIngredient>();
        for (Item input : inputs) {
            list.add(new RecipeIngredient(key(input), 1, false));
        }
        return new TaughtRecipe(id, TaughtRecipe.ANY_MACHINE, key(out), outCount, list);
    }

    @Test
    void metadataCarriesFacingAndActiveForAllSixDirections() {
        for (int facing = 0; facing < 6; facing++) {
            int inactive = BlockProcessingCalculator.metadata(facing, false);
            int active = BlockProcessingCalculator.metadata(facing, true);
            assertEquals(facing, BlockProcessingCalculator.facingOf(inactive));
            assertEquals(facing, BlockProcessingCalculator.facingOf(active));
            assertFalse(BlockProcessingCalculator.isActive(inactive));
            assertTrue(BlockProcessingCalculator.isActive(active));
        }
        assertEquals(2, BlockProcessingCalculator.facingOf(10));
        assertEquals(
            net.minecraftforge.common.util.ForgeDirection.NORTH.ordinal(),
            BlockProcessingCalculator.facingOf(7));
        assertEquals(
            net.minecraftforge.common.util.ForgeDirection.NORTH.ordinal(),
            BlockProcessingCalculator.facingOf(15));
        assertEquals(
            net.minecraftforge.common.util.ForgeDirection.NORTH.ordinal(),
            BlockProcessingCalculator.metadata(-1, false));
        assertEquals(BlockProcessingCalculator.metadata(5, true), 5 | BlockProcessingCalculator.META_ACTIVE);
    }

    @Test
    void sixTiersFormOneUpgradableFamilyWithScaledPowerCostsAndNetworkMembership() {
        BlockProcessingCalculator[] blocks = new BlockProcessingCalculator[SccTier.values().length];
        int[] expectedCost = { 100, 150, 200, 300, 400, 600 };
        for (SccTier tier : SccTier.values()) {
            BlockProcessingCalculator block = new BlockProcessingCalculator(tier);
            blocks[tier.ordinal()] = block;
            assertEquals(tier, block.tier());
            assertEquals(expectedCost[tier.ordinal()], block.rawPowerCostHundredths());
            assertTrue(NetworkBlocks.isNetworkBlock(block));
            assertTrue(block instanceof Upgradable);
            try {
                java.lang.reflect.Method group = ControllerJoin.class.getDeclaredMethod("groupFor", Block.class);
                group.setAccessible(true);
                assertEquals(UpgradeGroup.PROCESSING, group.invoke(null, block));
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
        Block basic = blocks[SccTier.BASIC.ordinal()];
        for (SccTier tier : SccTier.values()) {
            assertSame(blocks[tier.ordinal()], ((BlockProcessingCalculator) basic).upgradedBlock(tier));
            assertSame(blocks[tier.ordinal()], BlockProcessingCalculator.forTier(tier));
        }
        assertNull(((BlockProcessingCalculator) basic).upgradedBlock(null));
        assertEquals("processing_calculator", BlockProcessingCalculator.blockName(SccTier.BASIC));
        assertEquals("processing_calculator_red_dwarf", BlockProcessingCalculator.blockName(SccTier.RED_DWARF));
        assertEquals("processing_calculator_singularity", BlockProcessingCalculator.blockName(SccTier.SINGULARITY));
    }

    @Test
    void settingsClampAndRoundTripInNbt() {
        ProcessingSettings settings = ProcessingSettings.ofNewCalculator();
        assertTrue(settings.isDefault());
        assertEquals(1, settings.batchMultiplier());
        assertTrue(settings.autoPull());
        assertFalse(settings.autoDrain());
        assertEquals(ProcessingSettings.LockMode.OFF, settings.lockMode());
        assertEquals(8, settings.fuelKeep());
        assertEquals(1000, settings.fuelFluidKeep());

        settings.setBatchMultiplier(0);
        assertEquals(1, settings.batchMultiplier());
        settings.setBatchMultiplier(999999);
        assertEquals(ProcessingSettings.BATCH_MAX, settings.batchMultiplier());
        settings.setPriority(-500);
        assertEquals(ProcessingSettings.PRIORITY_MIN, settings.priority());
        settings.setPriority(500);
        assertEquals(ProcessingSettings.PRIORITY_MAX, settings.priority());
        settings.setFuelKeep(0);
        assertEquals(1, settings.fuelKeep());
        settings.setFuelKeep(100);
        assertEquals(64, settings.fuelKeep());
        settings.setFuelFluidKeep(0);
        assertEquals(250, settings.fuelFluidKeep());
        settings.setFuelFluidKeep(999999);
        assertEquals(64000, settings.fuelFluidKeep());

        settings.setAutoPull(false);
        settings.setAutoDrain(true);
        settings.setBatchMultiplier(12);
        settings.setPriority(7);
        settings.setLockMode(ProcessingSettings.LockMode.REDSTONE);
        settings.setReverseInsert(true);
        settings.setFuelKeep(16);
        settings.setFuelFluidKeep(4321);
        NBTTagCompound tag = settings.writeToNBT();
        ProcessingSettings loaded = new ProcessingSettings();
        loaded.readFromNBT(tag);
        assertEquals(settings, loaded);
        assertFalse(loaded.autoPull());
        assertTrue(loaded.autoDrain());
        assertEquals(12, loaded.batchMultiplier());
        assertEquals(7, loaded.priority());
        assertEquals(ProcessingSettings.LockMode.REDSTONE, loaded.lockMode());
        assertTrue(loaded.reverseInsert());
        assertEquals(16, loaded.fuelKeep());
        assertEquals(4321, loaded.fuelFluidKeep());
    }

    @Test
    void everyRecipeSlotAndSettingSurviveUpgradeSaveAndItemRoundTrip() {
        Item a = item("a");
        Item b = item("b");
        Item c = item("c");
        TileEntityProcessingCalculator basic = new TileEntityProcessingCalculator(SccTier.BASIC);
        basic.settings()
            .setAutoPull(false);
        basic.settings()
            .setAutoDrain(true);
        basic.settings()
            .setBatchMultiplier(9);
        basic.settings()
            .setPriority(-5);
        basic.settings()
            .setLockMode(ProcessingSettings.LockMode.EMPTY);
        basic.settings()
            .setReverseInsert(true);
        basic.settings()
            .setFuelKeep(21);
        basic.settings()
            .setFuelFluidKeep(2750);
        for (int slot = 0; slot < RecipeBook.MAX_SLOTS; slot++) {
            assertTrue(
                basic.recipeBook()
                    .set(SccTier.SINGULARITY, slot, recipe("r" + slot, slot % 2 == 0 ? a : b, 1, c)));
        }
        // A lower tier hides slots above its 3/6/9/12/15/30 limit without deleting them.
        assertEquals(
            3,
            basic.recipeBook()
                .count(SccTier.BASIC));
        assertEquals(
            30,
            basic.recipeBook()
                .count(SccTier.SINGULARITY));
        assertEquals(
            30,
            basic.recipeBook()
                .allStored()
                .size());

        NBTTagCompound saved = new NBTTagCompound();
        basic.writeToNBT(saved);

        // Upgrade keeps every setting and all 30 recipes; the new tier reveals the rest.
        TileEntityProcessingCalculator upgraded = new TileEntityProcessingCalculator(SccTier.SINGULARITY);
        upgraded.readFromNBT(saved);
        assertEquals(SccTier.SINGULARITY, upgraded.tier());
        assertEquals(basic.settings(), upgraded.settings());
        assertEquals(
            30,
            upgraded.recipeBook()
                .count(SccTier.SINGULARITY));
        for (int slot = 0; slot < RecipeBook.MAX_SLOTS; slot++) {
            assertNotNull(
                upgraded.recipeBook()
                    .get(slot));
            assertEquals(
                "r" + slot,
                upgraded.recipeBook()
                    .get(slot)
                    .id());
            assertTrue(
                upgraded.recipeBook()
                    .get(slot)
                    .machineType()
                    .equals(TaughtRecipe.ANY_MACHINE));
        }
        // Lower tier loaded from the same NBT still keeps all 30 stored.
        TileEntityProcessingCalculator lower = new TileEntityProcessingCalculator(SccTier.BASIC);
        lower.readFromNBT(saved);
        assertEquals(
            3,
            lower.recipeBook()
                .count(SccTier.BASIC));
        assertEquals(
            30,
            lower.recipeBook()
                .allStored()
                .size());

        // Item form carries settings and all recipes back into a placed calculator.
        Item itemBlock = new ItemProcessingCalculator(new BlockProcessingCalculator(SccTier.BASIC));
        ItemStack dropped = ItemProcessingCalculator.stackFor(itemBlock, upgraded.settings(), upgraded.recipeBook());
        assertTrue(dropped.hasTagCompound());
        TileEntityProcessingCalculator placed = new TileEntityProcessingCalculator(SccTier.SINGULARITY);
        placed.readSettingsFromStack(dropped);
        assertEquals(upgraded.settings(), placed.settings());
        assertEquals(
            30,
            placed.recipeBook()
                .count(SccTier.SINGULARITY));
        assertEquals(
            "r29",
            placed.recipeBook()
                .get(29)
                .id());

        // A fresh item resets settings and recipes instead of reusing stale values.
        TileEntityProcessingCalculator fresh = new TileEntityProcessingCalculator(SccTier.BASIC);
        fresh.readSettingsFromStack(new ItemStack(itemBlock));
        assertTrue(
            fresh.settings()
                .isDefault());
        assertEquals(
            0,
            fresh.recipeBook()
                .allStored()
                .size());
    }

    @Test
    void manualTaskStateSurvivesTileSaveAndLoadForChunkReloads() {
        Item in = item("in");
        Item out = item("out");
        TileEntityProcessingCalculator tile = new TileEntityProcessingCalculator(SccTier.BASIC);
        assertTrue(
            tile.recipeBook()
                .set(SccTier.BASIC, 0, recipe("task", out, 1, in)));
        assertTrue(tile.startRecipe(0, 2));
        assertTrue(
            tile.engine()
                .isActive());
        NBTTagCompound saved = new NBTTagCompound();
        tile.writeToNBT(saved);
        assertTrue(saved.hasKey("engine", 10));

        TileEntityProcessingCalculator loaded = new TileEntityProcessingCalculator(SccTier.BASIC);
        loaded.readFromNBT(saved);
        assertTrue(
            loaded.engine()
                .isActive(),
            "active task is restored for chunk unloads");
        assertEquals(
            "task",
            loaded.engine()
                .recipe()
                .id());
        assertEquals(
            2L,
            loaded.engine()
                .targetAmount());
        assertEquals(0, loaded.activeSlot());
        assertTrue(loaded.isWorking());
    }

    @Test
    void theDropOfAStandingCalculatorNeverCarriesItsRunningTask() {
        TileEntityProcessingCalculator tile = new TileEntityProcessingCalculator(SccTier.BASIC);
        assertTrue(
            tile.recipeBook()
                .set(SccTier.BASIC, 0, recipe("task", item("out"), 1, item("in"))));
        assertTrue(tile.startRecipe(0, 2));
        // The items of a running task go back or fall to the ground; a copy in the dropped block would double them.
        assertFalse(
            tile.captureState()
                .hasKey("engine"));
        assertFalse(
            tile.captureDropState()
                .hasKey("engine"));
        assertFalse(
            tile.captureDropState()
                .hasKey("keptFluids"));
    }

    @Test
    void fluidThatFoundNoTankTravelsInTheDroppedCalculatorOnce() {
        net.minecraftforge.fluids.Fluid steam = new net.minecraftforge.fluids.Fluid("scc_kept_steam");
        FluidNames.nameOf(steam);
        io.github.miguelsilvaporto.sccport.craft.FluidKey key = io.github.miguelsilvaporto.sccport.craft.FluidKey
            .of(steam, null);
        TileEntityProcessingCalculator broken = new TileEntityProcessingCalculator(SccTier.BASIC);
        broken.engine()
            .setPendingFluidReturn(key, 600L);
        NBTTagCompound state = broken.captureDropState();
        assertTrue(state.hasKey("keptFluids"));
        TileEntityProcessingCalculator placed = new TileEntityProcessingCalculator(SccTier.BASIC);
        placed.applyState(state);
        assertEquals(
            Long.valueOf(600L),
            placed.engine()
                .pendingFluidItems()
                .get(key));
        assertFalse(
            placed.captureSettings() != null && placed.captureSettings()
                .hasKey("keptFluids"),
            "copied settings never copy fluid");
    }

    @Test
    void windowActionsValidateBoundsAndChangeSettingsRecipesAndTask() {
        Item in = item("in");
        Item out = item("out");
        TileEntityProcessingCalculator tile = new TileEntityProcessingCalculator(SccTier.BASIC);
        assertEquals(
            ProcessingEngine.Status.IDLE,
            tile.engine()
                .status());
        assertTrue(
            tile.recipeBook()
                .set(SccTier.BASIC, 0, recipe("test", out, 1, in)));

        ProcessingActionMessage pull = new ProcessingActionMessage(
            0,
            0,
            0,
            ProcessingActionMessage.TOGGLE_AUTO_PULL,
            0,
            0,
            0);
        assertTrue(pull.applyTo(tile));
        assertFalse(
            tile.settings()
                .autoPull(),
            "auto pull toggles off");
        assertTrue(pull.applyTo(tile));
        assertTrue(
            tile.settings()
                .autoPull(),
            "auto pull toggles back on");

        assertTrue(new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.CYCLE_LOCK, 0, 0, 0).applyTo(tile));
        assertEquals(
            ProcessingSettings.LockMode.RESULT,
            tile.settings()
                .lockMode());
        assertTrue(new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.CYCLE_LOCK, 0, 0, 0).applyTo(tile));
        assertEquals(
            ProcessingSettings.LockMode.EMPTY,
            tile.settings()
                .lockMode());
        assertTrue(new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.CYCLE_LOCK, 0, 0, 0).applyTo(tile));
        assertEquals(
            ProcessingSettings.LockMode.REDSTONE,
            tile.settings()
                .lockMode());
        assertTrue(new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.CYCLE_LOCK, 0, 0, 0).applyTo(tile));
        assertEquals(
            ProcessingSettings.LockMode.OFF,
            tile.settings()
                .lockMode());
        assertTrue(new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.CYCLE_LOCK, 0, 0, 0).applyTo(tile));
        assertEquals(
            ProcessingSettings.LockMode.RESULT,
            tile.settings()
                .lockMode());
        assertTrue(
            new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.TOGGLE_AUTO_DRAIN, 0, 0, 0).applyTo(tile));
        assertTrue(
            tile.settings()
                .autoDrain());
        assertTrue(new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.TOGGLE_REVERSE, 0, 0, 0).applyTo(tile));
        assertTrue(
            tile.settings()
                .reverseInsert());

        assertTrue(
            new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.ADJUST_BATCH, 0, 0, 1000).applyTo(tile));
        assertEquals(
            1001,
            tile.settings()
                .batchMultiplier(),
            "a typed number arrives as one step");
        for (int step : new int[] { Integer.MAX_VALUE, Integer.MIN_VALUE }) {
            assertTrue(
                new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.ADJUST_BATCH, 0, 0, step).applyTo(tile));
            assertEquals(
                step > 0 ? ProcessingSettings.BATCH_MAX : ProcessingSettings.BATCH_MIN,
                tile.settings()
                    .batchMultiplier(),
                "a forged packet cannot leave the limits");
        }
        assertTrue(
            new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.ADJUST_PRIORITY, 0, 0, -1).applyTo(tile));
        assertEquals(
            -1,
            tile.settings()
                .priority());
        assertTrue(
            new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.ADJUST_FUEL_KEEP, 0, 0, 1).applyTo(tile));
        assertEquals(
            9,
            tile.settings()
                .fuelKeep());
        assertTrue(
            new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.ADJUST_FUEL_FLUID, 0, 0, 4).applyTo(tile));
        assertEquals(
            2000,
            tile.settings()
                .fuelFluidKeep());

        // Invalid actions and out-of-range slots are refused.
        assertFalse(new ProcessingActionMessage(0, 0, 0, 999, 0, 0, 0).applyTo(tile));
        assertFalse(new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.REMOVE_RECIPE, 1, 0, 0).applyTo(tile));
        assertFalse(
            new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.REMOVE_RECIPE, -1, 0, 0).applyTo(tile));
        assertFalse(new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.START_RECIPE, 2, 1, 0).applyTo(tile));
        assertFalse(new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.START_RECIPE, 0, 0, 0).applyTo(tile));
        assertFalse(new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.CANCEL_TASK, 0, 0, 0).applyTo(tile));

        assertTrue(new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.START_RECIPE, 0, 4, 0).applyTo(tile));
        assertTrue(
            tile.engine()
                .isActive());
        assertFalse(
            new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.START_RECIPE, 0, 4, 0).applyTo(tile),
            "second task refused while active");
        assertTrue(new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.CANCEL_TASK, 0, 0, 0).applyTo(tile));
        assertEquals(
            ProcessingEngine.Status.CANCELLED,
            tile.engine()
                .status());

        // Forget removes only a visible recipe of this tier.
        assertTrue(new ProcessingActionMessage(0, 0, 0, ProcessingActionMessage.REMOVE_RECIPE, 0, 0, 0).applyTo(tile));
        assertNull(
            tile.recipeBook()
                .get(0));
    }

    @Test
    void syncTagCarriesVisibleRecipesSettingsAndProgressIntoClientSnapshot() {
        Item in = item("in");
        Item out = item("out");
        TileEntityProcessingCalculator tile = new TileEntityProcessingCalculator(SccTier.RED_DWARF);
        tile.settings()
            .setAutoPull(false);
        tile.settings()
            .setBatchMultiplier(5);
        tile.recipeBook()
            .set(SccTier.RED_DWARF, 0, recipe("r0", out, 2, in));
        tile.recipeBook()
            .set(SccTier.SINGULARITY, 20, recipe("hidden", out, 1, in));
        assertTrue(tile.startRecipe(0, 6));

        NBTTagCompound sync = tile.syncTag();
        assertEquals("red_dwarf", sync.getString("tier"));
        assertEquals(0, sync.getInteger("activeSlot"));
        assertTrue(sync.getBoolean("working"));
        assertEquals("PREPARING", sync.getString("status"));
        assertEquals(6L, sync.getLong("target"));
        assertEquals(
            1,
            sync.getTagList("recipes", 10)
                .tagCount(),
            "higher tier recipes are not sent");

        ProcessingClientState.clear();
        ProcessingClientState.put(new ProcessingSyncMessage(0, 10, 20, 30, sync));
        ProcessingClientState.Snapshot snapshot = ProcessingClientState.get(0, 10, 20, 30);
        assertNotNull(snapshot);
        assertEquals(SccTier.RED_DWARF, snapshot.tier());
        assertEquals(
            5,
            snapshot.settings()
                .batchMultiplier());
        assertFalse(
            snapshot.settings()
                .autoPull());
        assertTrue(snapshot.working());
        assertEquals("PREPARING", snapshot.status());
        assertEquals(6L, snapshot.target());
        assertEquals(
            "r0",
            snapshot.recipes()
                .get(0)
                .id());
        assertEquals(
            2,
            snapshot.recipes()
                .get(0)
                .outputCount());
        assertEquals(
            key(out),
            snapshot.recipes()
                .get(0)
                .output());
        assertNull(
            snapshot.recipes()
                .get(20));

        ProcessingClientState.remove(null, 10, 20, 30);
        ProcessingClientState.clear();

        TileEntityProcessingCalculator externalTile = new TileEntityProcessingCalculator(SccTier.BASIC);
        externalTile.setExternalTask(false, "WAITING_MACHINE", "Waiting for a machine", 1L, 4L, 0L, 2L);
        assertTrue(externalTile.hasExternalTask());
        assertTrue(externalTile.isWorking(), "a waiting job owns the calculator and keeps Cancel usable");
        NBTTagCompound external = externalTile.syncTag();
        assertTrue(external.getBoolean("working"));
        assertEquals("WAITING_MACHINE", external.getString("status"));
        assertEquals(1L, external.getLong("delivered"));
        assertEquals(4L, external.getLong("target"));
        assertFalse(externalTile.startRecipe(0, 1), "a job owns the calculator, a manual task cannot start");
        externalTile.clearExternalTask();
        assertFalse(externalTile.hasExternalTask());
        assertFalse(externalTile.isWorking());
        assertEquals(
            ProcessingEngine.Status.IDLE.name(),
            externalTile.syncTag()
                .getString("status"));
    }

    @Test
    void processingRecipeMatchesTheOriginalPatternAndOldDefinitionsAreUnchanged() {
        Item cable = new Item();
        Item connector = new Item();
        Item terminal = new Item();
        Item transfer = new Item();
        Item processing = new Item();
        assertEquals(
            9,
            SccRecipes.definitions(cable, connector)
                .size());
        assertEquals(
            10,
            SccRecipes.definitions(cable, connector, terminal, transfer)
                .size());
        List<SccRecipes.Definition> definitions = SccRecipes
            .definitions(cable, connector, terminal, transfer, null, null, null, processing);
        assertEquals(11, definitions.size());
        SccRecipes.Definition recipe = SccRecipes.byId(definitions, "processing_calculator");
        assertNotNull(recipe);
        assertEquals(SccRecipes.Kind.SHAPED, recipe.kind());
        assertEquals(processing, recipe.outputItem());
        assertEquals(1, recipe.outputCount());
        assertEquals(
            "IRI",
            recipe.pattern()
                .get(0));
        assertEquals(
            "RCR",
            recipe.pattern()
                .get(1));
        assertEquals(
            "III",
            recipe.pattern()
                .get(2));
        assertEquals(
            SccRecipes.Vanilla.IRON_INGOT,
            recipe.ingredientAt(0, 0)
                .vanilla());
        assertEquals(
            SccRecipes.Vanilla.REDSTONE,
            recipe.ingredientAt(0, 1)
                .vanilla());
        assertEquals(
            SccRecipes.Vanilla.COMPARATOR,
            recipe.ingredientAt(1, 1)
                .vanilla());
        assertEquals(
            3,
            recipe.key()
                .size());
        assertTrue(
            recipe.ingredients()
                .isEmpty());
    }
}
