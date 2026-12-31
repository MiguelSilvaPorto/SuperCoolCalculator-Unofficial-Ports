package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.fluidStack;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import crazypants.enderio.machine.TestEnderIoMachineTile;
import crazypants.enderio.machine.recipe.Recipe;
import crazypants.enderio.machine.recipe.RecipeBonusType;
import crazypants.enderio.machine.recipe.RecipeInput;
import crazypants.enderio.machine.recipe.RecipeOutput;
import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.forge.TileEntityStarForge;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import mods.railcraft.api.crafting.RailcraftCraftingManager;
import mods.railcraft.common.blocks.machine.alpha.TileBlastFurnace;
import mods.railcraft.common.blocks.machine.alpha.TileCokeOven;

/** EnderIO and Railcraft readers/targets, with real EnderIO recipe objects and Railcraft fixtures. */
class OtherModMachineRecipeTest {

    @AfterEach
    void clear() throws Exception {
        MachineRecipeCatalog.clear();
        FurnaceConfig.clear();
        RailcraftCraftingManager.cokeOven = null;
        RailcraftCraftingManager.blastFurnace = null;
    }

    @Test
    void sagMillRecipeReadsGuaranteedTargetsAndKeepsChanceOutputsAsByproducts() {
        Item input = item("eio_sag_in");
        Item outA = item("eio_sag_a");
        Item outB = item("eio_sag_b");
        Item chance = item("eio_sag_chance");
        Recipe recipe = new Recipe(
            new RecipeInput[] { new RecipeInput(stack(input, 1)) },
            new RecipeOutput[] { new RecipeOutput(stack(outA, 1), 1.0F, 0.0F),
                new RecipeOutput(stack(outB, 2), 1.0F, 0.0F), new RecipeOutput(stack(chance, 1), 0.5F, 0.0F) },
            1200,
            RecipeBonusType.NONE);
        MachineRecipeReadResult read = EnderIoRecipeReader
            .readRecipes(EnderIoRecipeReader.SAG_MILL, Collections.singletonList(recipe));
        MachineRecipeStats.ListStats stats = read.stats();
        assertEquals(1L, stats.raw());
        assertEquals(1L, stats.itemRecipes());
        assertEquals(2L, stats.itemTargets());
        assertEquals(1L, stats.multiOutput());
        assertEquals(1L, stats.chanceOutputRecipes());
        assertTrue(stats.balanced(), stats.summary());
        assertEquals(
            1,
            read.models()
                .size());
        MachineRecipeIndex index = MachineRecipeIndex.ofModels(read.models());
        assertEquals(
            1,
            index.recipesFor(key(outA))
                .size());
        assertEquals(
            2,
            index.recipesFor(key(outB))
                .get(0)
                .getOutputCount());
        assertTrue(
            index.recipesFor(key(chance))
                .isEmpty(),
            "50% output must not be promised");
        List<TaughtRecipe> views = MachineRecipeViews.taughtRecipes(
            read.models()
                .get(0));
        assertEquals(2, views.size());
        for (TaughtRecipe view : views) {
            assertEquals(
                2,
                view.byproducts()
                    .size());
            boolean foundChance = false;
            for (RecipeByproduct byproduct : view.byproducts()) {
                if (byproduct.item()
                    .equals(key(chance))) {
                    assertEquals(5000, byproduct.chance());
                    foundChance = true;
                }
            }
            assertTrue(foundChance);
        }
    }

    @Test
    void alloySmelterRecipeAlternativesPlanWithTheConcreteAlternative() {
        Item altA = item("eio_alloy_a");
        Item altB = item("eio_alloy_b");
        Item c = item("eio_alloy_c");
        Item out = item("eio_alloy_out");
        RecipeInput alternatives = new RecipeInput(stack(altA, 1)) {

            @Override
            public ItemStack[] getEquivelentInputs() {
                return new ItemStack[] { stack(altA, 1), stack(altB, 1) };
            }
        };
        Recipe recipe = new Recipe(
            new RecipeInput[] { alternatives, new RecipeInput(stack(c, 2)) },
            new RecipeOutput[] { new RecipeOutput(stack(out, 3), 1.0F, 0.0F) },
            2000,
            RecipeBonusType.NONE);
        MachineRecipeReadResult read = EnderIoRecipeReader
            .readRecipes(EnderIoRecipeReader.ALLOY_SMELTER, Collections.singletonList(recipe));
        assertEquals(
            1L,
            read.stats()
                .alternatives());
        assertEquals(
            1L,
            read.stats()
                .itemRecipes());
        assertTrue(
            read.stats()
                .balanced(),
            read.stats()
                .summary());
        MachineRecipeIndex index = MachineRecipeIndex.ofModels(read.models());
        List<CraftRecipe> variants = index.recipesFor(key(out));
        assertEquals(2, variants.size());
        ItemKey altBKey = key(altB);
        CraftRecipe chosen = null;
        for (CraftRecipe variant : variants) {
            for (Ingredient ingredient : variant.getIngredients()) {
                if (altBKey.equals(
                    ItemKey.of(
                        ingredient.getAccepted()
                            .get(0)))) {
                    chosen = variant;
                }
            }
        }
        assertNotNull(chosen);
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(key(altB), 1L);
        stock.put(key(c), 2L);
        CraftPlan plan = CraftPlanner.plan(stack(out, 3), 3L, stock, index, FluidStore.empty(), FluidOption.AUTO);
        assertTrue(plan.isPossible(), String.valueOf(plan.getMissingItems()));
        assertEquals(
            1L,
            plan.getItemsTaken()
                .get(altBKey)
                .longValue());
    }

    @Test
    void vatRecipeReadsMultipliedFluidAmountsIntoTheFluidModel() {
        Item slot0 = item("eio_vat_slot0");
        Item slot1 = item("eio_vat_slot1");
        Fluid water = new Fluid("scc_vat_water");
        FluidNames.nameOf(water);
        Fluid outFluid = new Fluid("scc_vat_out");
        FluidNames.nameOf(outFluid);
        FakeVatInput in0 = new FakeVatInput(0, 2.0F, stack(slot0, 1));
        FakeVatInput in1 = new FakeVatInput(1, 1.5F, stack(slot1, 1));
        FakeVatInput fluidIn = new FakeVatInput(-1, 0.25F, fluidStack(water, 1000));
        FakeVatOutput out = new FakeVatOutput(fluidStack(outFluid, 1000), 1.0F);
        FakeVatRecipe recipe = new FakeVatRecipe(Arrays.asList(in0, in1, fluidIn), Collections.singletonList(out));

        MachineRecipeReadResult read = EnderIoRecipeReader
            .readRecipes(EnderIoRecipeReader.VAT, Collections.singletonList(recipe));
        MachineRecipeStats.ListStats stats = read.stats();
        assertEquals(1L, stats.raw(), stats.summary());
        assertEquals(1L, stats.fluidOnly(), stats.summary());
        assertTrue(stats.balanced(), stats.summary());
        assertEquals(
            1,
            read.models()
                .size());
        MachineRecipe model = read.models()
            .get(0);
        assertEquals(2, model.itemInputCount());
        assertEquals(1, model.fluidInputCount());
        assertEquals(1, model.fluidOutputCount());
        assertEquals(
            3000,
            model.fluidInput(0)
                .amount(0));
        assertEquals(
            750,
            model.fluidOutput(0)
                .amount());
        assertEquals(
            FluidKey.of(outFluid, null),
            model.fluidOutput(0)
                .fluid());
        MachineRecipeIndex index = MachineRecipeIndex.ofModels(read.models());
        assertTrue(
            index.outputKeys()
                .isEmpty(),
            "fluid-only Vat is not an item planner target");
        assertEquals(
            1,
            index.modelsForFluid(FluidKey.of(outFluid, null))
                .size());
    }

    @Test
    void enderIoAlloyAndSagTargetsUseOnlySafeSlotsAndLeaveCapacitorAndBallAlone() throws Exception {
        TargetInventory alloy = new TargetInventory(5, 0);
        MachineTarget alloyTarget = new EnderIoMachineTarget(
            alloy,
            "alloy-1",
            EnderIoRecipeReader.ALLOY_SMELTER,
            alloy,
            new int[] { 0, 1, 2 },
            new int[] { 3 },
            null,
            null,
            TargetInventory.class.getMethod("getMode"));
        assertEquals(EnderIoRecipeReader.ALLOY_SMELTER, alloyTarget.machineType());
        Item input = item("eio_target_in");
        Item output = item("eio_target_out");
        assertEquals(2, alloyTarget.insertIngredient(key(input), 2));
        assertEquals(2, alloyTarget.countIngredient(key(input)));
        assertNotNull(alloy.slots[0]);
        alloy.slots[3] = stack(output, 1);
        assertEquals(1, alloyTarget.takeOutput(key(output), 1));
        assertNull(alloy.slots[3]);
        alloy.mode = "FURNACE";
        assertEquals("scc_processing.refusal.enderio_mode", alloyTarget.refusal(null));

        TargetInventory sag = new TargetInventory(7, 0);
        Item ball = item("eio_target_ball");
        sag.slots[1] = stack(ball, 1);
        MachineTarget sagTarget = new EnderIoMachineTarget(
            sag,
            "sag-1",
            EnderIoRecipeReader.SAG_MILL,
            sag,
            new int[] { 0 },
            new int[] { 2, 3, 4, 5 },
            null,
            null,
            null);
        assertEquals(EnderIoRecipeReader.SAG_MILL, sagTarget.machineType());
        assertEquals(1, sagTarget.insertIngredient(key(input), 1));
        assertNotNull(sag.slots[0], "ingredient goes to slot 0");
        assertNotNull(sag.slots[1], "grinding ball stays untouched");
        assertEquals(0, sagTarget.countIngredient(key(ball)), "ball slot is not an ingredient slot");
        assertTrue(
            sagTarget.heldTools()
                .isEmpty());
        sag.slots[4] = stack(output, 2);
        assertEquals(2, sagTarget.takeOutput(key(output), 2));

        assertNull(
            MachineTargets.wrap(new TestEnderIoMachineTile(), "other-1", "EnderIO:other"),
            "unsupported EnderIO machine must not fall back to the generic inventory target");
    }

    @Test
    void starForgeUsesOnlyAutomationSlotsAndNeverItsUpgradeSlots() {
        Item work = item("forge_work");
        Item matter = item("forge_matter");
        Item output = item("forge_output");
        Item overclock = item("forge_overclock");
        TileEntityStarForge forge = new TileEntityStarForge();
        forge.setInventorySlotContents(0, stack(work, 2));
        forge.setInventorySlotContents(1, stack(matter, 3));
        forge.setInventorySlotContents(2, stack(output, 4));
        forge.setInventorySlotContents(3, stack(overclock, 1));
        forge.setInventorySlotContents(4, stack(overclock, 1));
        MachineTarget target = MachineTargets.wrap(forge, "forge-1", "scc:star_forge", ForgeDirection.NORTH);
        assertNotNull(target);
        assertEquals("scc_unofficial:star_forge", target.machineType());
        assertEquals(2, target.countIngredient(key(work)));
        assertEquals(3, target.countIngredient(key(matter)));
        assertEquals(0, target.countIngredient(key(overclock)), "installed upgrades are not ingredients");
        assertFalse(
            target.inputContents()
                .containsKey(key(overclock)));
        assertEquals(
            Integer.valueOf(4),
            target.outputContents()
                .get(key(output)));
        assertFalse(
            target.outputContents()
                .containsKey(key(overclock)));
        assertEquals(4, target.takeOutput(key(output), 4));
        assertNull(forge.getStackInSlot(2));
        assertNotNull(forge.getStackInSlot(3), "upgrade slot stays untouched");
        assertNotNull(forge.getStackInSlot(4), "upgrade slot stays untouched");
    }

    @Test
    void configuredModdedFurnacesUseTheirConfiguredSlotLayout() {
        FurnaceConfig.setEntries(new String[] { "ironfurnaces:*|0|1|2", "example:smelter|2|0|1" });
        Item input = item("furnace_input");
        Item fuel = item("furnace_fuel");
        Item output = item("furnace_output");
        TargetInventory iron = new TargetInventory(3, 0);
        MachineTarget ironTarget = MachineTargets
            .wrap(iron, "iron-furnace", "ironfurnaces:allthemodium_furnace", ForgeDirection.NORTH);
        assertNotNull(ironTarget);
        assertEquals(FurnaceMachineTarget.TYPE, ironTarget.machineType());
        assertTrue(ironTarget.hasFuelSlot());
        assertEquals(1, ironTarget.insertIngredient(key(input), 1));
        assertEquals(1, ironTarget.insertFuelItem(key(fuel), 1));
        assertNotNull(iron.slots[0]);
        assertNotNull(iron.slots[1]);
        iron.slots[2] = stack(output, 1);
        assertEquals(1, ironTarget.takeOutput(key(output), 1));
        assertNull(iron.slots[2]);

        TargetInventory smelter = new TargetInventory(3, 0);
        MachineTarget smelterTarget = MachineTargets.wrap(smelter, "smelter", "example:smelter", ForgeDirection.NORTH);
        assertNotNull(smelterTarget);
        assertEquals(FurnaceMachineTarget.TYPE, smelterTarget.machineType());
        assertEquals(1, smelterTarget.insertIngredient(key(input), 1));
        assertEquals(1, smelterTarget.insertFuelItem(key(fuel), 1));
        assertNotNull(smelter.slots[2], "configured input slot");
        assertNotNull(smelter.slots[0], "configured fuel slot");
        smelter.slots[1] = stack(output, 1);
        assertEquals(1, smelterTarget.takeOutput(key(output), 1));
        assertNull(smelter.slots[1]);

        MachineTarget other = MachineTargets
            .wrap(new TargetInventory(3, 0), "other", "other:box", ForgeDirection.NORTH);
        assertNotNull(other);
        assertEquals("other:box@0", other.machineType());
    }

    @Test
    void fluidOnlyMachineIsRecognizedThroughItsTanks() {
        Fluid fluid = new Fluid("scc_distillery_water");
        FluidNames.nameOf(fluid);
        FluidOnlyTile tile = new FluidOnlyTile();
        MachineTarget target = MachineTargets
            .wrap(tile, "distillery-1", "modernindustrialization:distillery", ForgeDirection.UP);
        assertNotNull(target);
        assertEquals("modernindustrialization:distillery@0", target.machineType());
        assertTrue(target.acceptsFluids());
        FluidKey key = FluidKey.of(fluid, null);
        assertEquals(1000, target.insertFluid(key, 1000));
        assertEquals(1000, target.countFluid(key));
        assertEquals(
            Integer.valueOf(1000),
            target.inputFluids()
                .get(key));
        assertEquals(400, target.takeFluid(key, 400));
        assertEquals(600, target.countFluid(key));
        assertTrue(
            target.outputContents()
                .isEmpty());
        assertTrue(
            target.inputContents()
                .isEmpty());
    }

    @Test
    void taughtMachineTypesIncludeMetadataButOldNamesKeepMatching() {
        Item input = item("type_in");
        Item output = item("type_out");
        TaughtRecipe oldRecipe = new TaughtRecipe(
            "old",
            "forestry:bee_machine",
            key(output),
            1,
            Collections.singletonList(new RecipeIngredient(key(input), 1, false)));
        assertTrue(oldRecipe.matchesMachine("forestry:bee_machine@1"));
        assertTrue(oldRecipe.matchesMachine("forestry:bee_machine"));
        assertTrue(oldRecipe.matchesMachine("forestry:bee_machine@7"));
        TaughtRecipe newRecipe = new TaughtRecipe(
            "new",
            "forestry:bee_machine@1",
            key(output),
            1,
            Collections.singletonList(new RecipeIngredient(key(input), 1, false)));
        assertTrue(newRecipe.matchesMachine("forestry:bee_machine@1"));
        assertFalse(newRecipe.matchesMachine("forestry:bee_machine@2"));
        assertFalse(newRecipe.matchesMachine("forestry:bee_machine"));
        assertEquals("forestry:bee_machine@3", MachineTargets.typeFor("forestry:bee_machine", 3));
        assertEquals(TaughtRecipe.ANY_MACHINE, MachineTargets.typeFor("", 3));
    }

    private static final class FluidOnlyTile extends TileEntity implements IFluidHandler {

        private FluidStack stored;

        @Override
        public int fill(ForgeDirection from, FluidStack resource, boolean doFill) {
            if (resource == null || resource.getFluid() == null) {
                return 0;
            }
            if (stored != null && stored.getFluid() != resource.getFluid()) {
                return 0;
            }
            int space = 16000 - (stored == null ? 0 : stored.amount);
            int add = Math.min(space, resource.amount);
            if (add > 0 && doFill) {
                if (stored == null) {
                    stored = fluidStack(resource.getFluid(), add);
                } else {
                    stored.amount += add;
                }
            }
            return add;
        }

        @Override
        public FluidStack drain(ForgeDirection from, FluidStack resource, boolean doDrain) {
            if (resource == null || stored == null || resource.getFluid() != stored.getFluid()) {
                return null;
            }
            return drain(from, Math.min(resource.amount, stored.amount), doDrain);
        }

        @Override
        public FluidStack drain(ForgeDirection from, int maxDrain, boolean doDrain) {
            if (stored == null || maxDrain <= 0) {
                return null;
            }
            int take = Math.min(maxDrain, stored.amount);
            if (take <= 0) {
                return null;
            }
            FluidStack out = fluidStack(stored.getFluid(), take);
            if (doDrain) {
                stored.amount -= take;
                if (stored.amount <= 0) {
                    stored = null;
                }
            }
            return out;
        }

        @Override
        public boolean canFill(ForgeDirection from, Fluid fluid) {
            return stored == null || stored.getFluid() == fluid;
        }

        @Override
        public boolean canDrain(ForgeDirection from, Fluid fluid) {
            return stored == null || stored.getFluid() == fluid;
        }

        @Override
        public FluidTankInfo[] getTankInfo(ForgeDirection from) {
            return new FluidTankInfo[] {
                new FluidTankInfo(stored == null ? null : fluidStack(stored.getFluid(), stored.amount), 16000) };
        }
    }

    /** Minimal inventory host for target tests; mode can be switched to test refusal. */
    private static final class TargetInventory extends TileEntity implements IInventory {

        final ItemStack[] slots;
        String mode = "ALL";

        TargetInventory(int size, int ignored) {
            this.slots = new ItemStack[size];
        }

        public String getMode() {
            return mode;
        }

        @Override
        public int getSizeInventory() {
            return slots.length;
        }

        @Override
        public ItemStack getStackInSlot(int index) {
            return index < 0 || index >= slots.length ? null : slots[index];
        }

        @Override
        public ItemStack decrStackSize(int index, int count) {
            ItemStack current = getStackInSlot(index);
            if (current == null || count <= 0) {
                return null;
            }
            if (current.stackSize <= count) {
                slots[index] = null;
                return current;
            }
            ItemStack taken = current.splitStack(count);
            if (current.stackSize <= 0) {
                slots[index] = null;
            }
            return taken;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int index) {
            return null;
        }

        @Override
        public void setInventorySlotContents(int index, ItemStack stack) {
            if (index >= 0 && index < slots.length) {
                slots[index] = stack;
            }
        }

        @Override
        public String getInventoryName() {
            return "test_enderio_inventory";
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
        public boolean isItemValidForSlot(int index, ItemStack stack) {
            return true;
        }
    }

    @Test
    void railcraftCokeOvenAndBlastFurnaceReadersAndTargets() {
        Item coal = item("rc_coal");
        Item coke = item("rc_coke");
        Item log = item("rc_log");
        Item charcoal = item("rc_charcoal");
        Item iron = item("rc_iron");
        Item steel = item("rc_steel");
        Fluid creosote = new Fluid("scc_rc_creosote");
        FluidNames.nameOf(creosote);
        FakeCokeRecipe cokeRecipe = new FakeCokeRecipe(stack(coal, 1), stack(coke, 1), fluidStack(creosote, 500), 1800);
        FakeCokeRecipe logRecipe = new FakeCokeRecipe(
            stack(log, 1),
            stack(charcoal, 1),
            fluidStack(creosote, 250),
            1800);
        RailcraftCraftingManager.cokeOven = new RailcraftCraftingManager.Manager(Arrays.asList(cokeRecipe, logRecipe));
        MachineRecipeReadResult cokeRead = RailcraftRecipeReader.read(RailcraftRecipeReader.COKE_OVEN);
        assertEquals(
            2L,
            cokeRead.stats()
                .raw());
        assertEquals(
            2L,
            cokeRead.stats()
                .itemRecipes());
        assertEquals(
            2L,
            cokeRead.stats()
                .fluidOutputRecipes());
        assertTrue(
            cokeRead.stats()
                .balanced(),
            cokeRead.stats()
                .summary());
        MachineRecipeIndex cokeIndex = MachineRecipeIndex.ofModels(cokeRead.models());
        CraftRecipe cokeCraft = cokeIndex.recipesFor(key(coke))
            .get(0);
        assertEquals(
            500L,
            cokeCraft.getFluidOutputs()
                .get(FluidKey.of(creosote, null))
                .longValue());
        assertEquals(
            2,
            cokeIndex.modelsForFluid(FluidKey.of(creosote, null))
                .size());

        FakeBlastRecipe blastRecipe = new FakeBlastRecipe(stack(iron, 1), stack(steel, 1), 1, 20);
        RailcraftCraftingManager.blastFurnace = new RailcraftCraftingManager.Manager(
            Collections.singletonList(blastRecipe));
        MachineRecipeReadResult blastRead = RailcraftRecipeReader.read(RailcraftRecipeReader.BLAST_FURNACE);
        assertEquals(
            1L,
            blastRead.stats()
                .raw());
        assertEquals(
            1L,
            blastRead.stats()
                .itemRecipes());
        assertTrue(
            blastRead.stats()
                .balanced(),
            blastRead.stats()
                .summary());
        assertEquals(
            1,
            MachineRecipeIndex.ofModels(blastRead.models())
                .recipesFor(key(steel))
                .size());

        TileCokeOven cokeTile = new TileCokeOven();
        MachineTarget cokeTarget = MachineTargets.wrap(cokeTile, "coke-1", "Railcraft:alpha");
        assertNotNull(cokeTarget);
        assertEquals(RailcraftRecipeReader.COKE_OVEN, cokeTarget.machineType());
        assertTrue(cokeTarget.available());
        assertEquals(1, cokeTarget.insertIngredient(key(coal), 1));
        assertNotNull(cokeTile.slots[0]);
        cokeTile.slots[1] = stack(coke, 1);
        assertEquals(1, cokeTarget.takeOutput(key(coke), 1));
        cokeTile.structureValid = false;
        assertFalse(cokeTarget.available());
        assertTrue(
            cokeTarget.refusal(
                MachineRecipeViews.taughtRecipes(
                    cokeRead.models()
                        .get(0))
                    .get(0))
                .contains("railcraft_not_formed"));
        cokeTile.structureValid = true;
        cokeTile.master = false;
        assertFalse(cokeTarget.available(), "a non-master block is not a target");
        cokeTile.master = true;
        assertTrue(cokeTarget.available());

        TileBlastFurnace blastTile = new TileBlastFurnace();
        MachineTarget blastTarget = MachineTargets.wrap(blastTile, "blast-1", "Railcraft:alpha");
        assertNotNull(blastTarget);
        assertEquals(RailcraftRecipeReader.BLAST_FURNACE, blastTarget.machineType());
        assertTrue(blastTarget.available());
        assertTrue(blastTarget.hasFuelSlot());
        Item fuel = item("rc_fuel");
        assertTrue(blastTarget.acceptsFuelItem(key(fuel)));
        assertEquals(2, blastTarget.insertFuelItem(key(fuel), 2));
        assertEquals(2, blastTarget.countFuelItems());
        assertEquals(1, blastTarget.insertIngredient(key(iron), 1));
        assertNotNull(blastTile.slots[0]);
        blastTile.slots[2] = stack(steel, 1);
        assertEquals(1, blastTarget.takeOutput(key(steel), 1));
        assertEquals(2, blastTile.slots[1].stackSize);
    }

    private static final class FakeVatInput {

        private final int slot;
        private final float multiplier;
        private final ItemStack item;
        private final FluidStack fluid;

        FakeVatInput(int slot, float multiplier, ItemStack item) {
            this.slot = slot;
            this.multiplier = multiplier;
            this.item = item;
            this.fluid = null;
        }

        FakeVatInput(int slot, float multiplier, FluidStack fluid) {
            this.slot = slot;
            this.multiplier = multiplier;
            this.item = null;
            this.fluid = fluid;
        }

        public boolean isFluid() {
            return fluid != null;
        }

        public ItemStack getInput() {
            return item;
        }

        public FluidStack getFluidInput() {
            return fluid;
        }

        public int getSlotNumber() {
            return slot;
        }

        public float getMulitplier() {
            return multiplier;
        }

        public ItemStack[] getEquivelentInputs() {
            return null;
        }
    }

    private static final class FakeVatOutput {

        private final FluidStack fluid;
        private final float chance;

        FakeVatOutput(FluidStack fluid, float chance) {
            this.fluid = fluid;
            this.chance = chance;
        }

        public boolean isFluid() {
            return true;
        }

        public FluidStack getFluidOutput() {
            return fluid;
        }

        public ItemStack getOutput() {
            return null;
        }

        public float getChance() {
            return chance;
        }
    }

    private static final class FakeVatRecipe {

        private final List<Object> inputs;
        private final List<Object> outputs;

        FakeVatRecipe(List<?> inputs, List<?> outputs) {
            this.inputs = new ArrayList<Object>(inputs);
            this.outputs = new ArrayList<Object>(outputs);
        }

        public boolean isValid() {
            return true;
        }

        public Object[] getInputs() {
            return inputs.toArray();
        }

        public Object[] getOutputs() {
            return outputs.toArray();
        }
    }

    private static final class FakeCokeRecipe {

        private final ItemStack input;
        private final ItemStack output;
        private final FluidStack fluid;
        private final int cookTime;

        FakeCokeRecipe(ItemStack input, ItemStack output, FluidStack fluid, int cookTime) {
            this.input = input;
            this.output = output;
            this.fluid = fluid;
            this.cookTime = cookTime;
        }

        public ItemStack getInput() {
            return input;
        }

        public ItemStack getOutput() {
            return output;
        }

        public FluidStack getFluidOutput() {
            return fluid;
        }

        public int getCookTime() {
            return cookTime;
        }
    }

    private static final class FakeBlastRecipe {

        private final ItemStack input;
        private final ItemStack output;
        private final int outputSize;
        private final int cookTime;

        FakeBlastRecipe(ItemStack input, ItemStack output, int outputSize, int cookTime) {
            this.input = input;
            this.output = output;
            this.outputSize = outputSize;
            this.cookTime = cookTime;
        }

        public ItemStack getInput() {
            return input;
        }

        public ItemStack getOutput() {
            return output;
        }

        public int getOutputStackSize() {
            return outputSize;
        }

        public int getCookTime() {
            return cookTime;
        }
    }
}
