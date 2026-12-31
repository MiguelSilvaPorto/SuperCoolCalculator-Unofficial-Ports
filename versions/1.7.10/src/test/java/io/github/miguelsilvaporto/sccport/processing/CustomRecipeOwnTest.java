package io.github.miguelsilvaporto.sccport.processing;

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
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.FakeMachine;
import io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.TestStore;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/** Own recipes: editor draft, validation, persistence (also without a mod), upgrade and packet. */
class CustomRecipeOwnTest {

    static {
        try {
            net.minecraft.tileentity.TileEntity
                .addMapping(TileEntityProcessingCalculator.class, "scc_test_own_recipe_calculator");
        } catch (IllegalArgumentException alreadyMapped) {
            // Another test class registered the first mapping.
        }
    }

    private static Fluid testFluid() {
        Fluid fluid = new Fluid("scc_test_recipe_fluid");
        FluidNames.nameOf(fluid);
        return fluid;
    }

    private static TaughtRecipe fullRecipe(Item out, Item input, Item tool, Item byproduct, Fluid fluid) {
        List<RecipeIngredient> ingredients = new ArrayList<RecipeIngredient>();
        ingredients.add(new RecipeIngredient(key(input), 3, false));
        ingredients.add(new RecipeIngredient(key(tool), 1, true));
        List<RecipeFluid> fluids = new ArrayList<RecipeFluid>();
        fluids.add(new RecipeFluid(FluidKey.of(fluid, null), 500));
        List<RecipeByproduct> byproducts = new ArrayList<RecipeByproduct>();
        byproducts.add(new RecipeByproduct(key(byproduct), 2, 2500));
        return new TaughtRecipe("custom:0", "test:machine", key(out), 2, ingredients, fluids, byproducts, true);
    }

    @Test
    void draftEditsAmountsKeptFlagFluidsByproductsAndNeverTouchesCarriedGhosts() {
        Item input = item("draft_in");
        Item tool = item("draft_tool");
        Item out = item("draft_out");
        Item extra = item("draft_extra");
        Fluid fluid = testFluid();
        CustomRecipeDraft draft = new CustomRecipeDraft();
        assertTrue(draft.isEmpty());
        assertFalse(draft.usable());

        draft.putIngredient(0, key(input), 3, false);
        draft.putIngredient(1, key(tool), 1, false);
        draft.toggleKept(1);
        draft.setMain(key(out), 2);
        draft.setByproduct(0, key(extra), 4, 3300);
        assertTrue(draft.putFluid(0, fluid.getName(), 750));
        assertFalse(draft.putFluid(1, "scc_no_such_fluid", 100), "unknown fluid is refused");
        draft.setReversed(true);
        assertTrue(draft.usable());
        assertFalse(draft.isEmpty());

        draft.adjustIngredient(0, 10);
        assertEquals(13, draft.ingredientCount(0));
        draft.setIngredientCount(0, 999999);
        assertEquals(9999, draft.ingredientCount(0), "item count clamped");
        assertTrue(draft.ingredientKept(1));
        draft.adjustFluid(0, 9999999);
        assertEquals(RecipeFluid.MAX_AMOUNT, draft.fluidAmount(0), "fluid amount clamped");
        assertEquals(3300, draft.byproductChance(0));

        TaughtRecipe recipe = draft.toRecipe("custom:3", "test:machine");
        assertNotNull(recipe);
        assertEquals("custom:3", recipe.id());
        assertEquals("test:machine", recipe.machineType());
        assertEquals(key(out), recipe.output());
        assertEquals(2, recipe.outputCount());
        assertEquals(
            2,
            recipe.ingredients()
                .size());
        assertEquals(
            9999,
            recipe.ingredients()
                .get(0)
                .count());
        assertTrue(
            recipe.ingredients()
                .get(1)
                .isTool());
        assertEquals(
            1,
            recipe.fluidIngredients()
                .size());
        assertEquals(
            RecipeFluid.MAX_AMOUNT,
            recipe.fluidIngredients()
                .get(0)
                .amount());
        assertEquals(
            1,
            recipe.byproducts()
                .size());
        assertEquals(
            3300,
            recipe.byproducts()
                .get(0)
                .chance());
        assertTrue(recipe.reversed());

        // A draft loaded from the same recipe keeps every field.
        CustomRecipeDraft loaded = new CustomRecipeDraft();
        loaded.load(recipe);
        assertEquals(key(out), loaded.mainItem());
        assertEquals(2, loaded.mainCount());
        assertEquals(key(input), loaded.ingredient(0));
        assertTrue(loaded.ingredientKept(1));
        assertEquals(fluid.getName(), loaded.fluidName(0));
        assertEquals(RecipeFluid.MAX_AMOUNT, loaded.fluidAmount(0));
        assertEquals(3300, loaded.byproductChance(0));
        assertTrue(loaded.reversed());

        loaded.clearIngredient(0);
        loaded.clearIngredient(1);
        loaded.clearFluid(0);
        loaded.clearMain();
        loaded.clearByproduct(0);
        assertTrue(loaded.isEmpty());
    }

    @Test
    void validatorClampsForgedListsAmountsChanceAndRejectsUnusableRecipes() {
        Item in = item("val_in");
        Item out = item("val_out");
        Item bp = item("val_bp");
        Fluid fluid = testFluid();

        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("id", "forged");
        tag.setString("machine", "forged:machine");
        tag.setTag("output", RecipeNbt.writeKey(key(out)));
        tag.setInteger("outCount", 10000000);
        NBTTagList inputs = new NBTTagList();
        for (int i = 0; i < 25; i++) {
            NBTTagCompound one = new NBTTagCompound();
            one.setTag("item", RecipeNbt.writeKey(key(in)));
            one.setInteger("count", 100000);
            inputs.appendTag(one);
        }
        NBTTagCompound badInput = new NBTTagCompound();
        badInput.setTag("item", new NBTTagCompound());
        badInput.setInteger("count", 5);
        inputs.appendTag(badInput);
        tag.setTag("inputs", inputs);
        NBTTagList fluids = new NBTTagList();
        for (int i = 0; i < 5; i++) {
            NBTTagCompound one = new NBTTagCompound();
            one.setString("name", fluid.getName());
            one.setInteger("amount", Integer.MAX_VALUE);
            fluids.appendTag(one);
        }
        NBTTagCompound badFluid = new NBTTagCompound();
        badFluid.setString("name", "missingmod:nothing");
        badFluid.setInteger("amount", 10);
        fluids.appendTag(badFluid);
        tag.setTag("fluids", fluids);
        NBTTagList byproducts = new NBTTagList();
        for (int i = 0; i < 6; i++) {
            NBTTagCompound one = new NBTTagCompound();
            one.setTag("item", RecipeNbt.writeKey(key(bp)));
            one.setInteger("count", -5);
            one.setInteger("chance", 99999);
            byproducts.appendTag(one);
        }
        // One valid byproduct after the invalid ones.
        NBTTagCompound validBp = new NBTTagCompound();
        validBp.setTag("item", RecipeNbt.writeKey(key(bp)));
        validBp.setInteger("count", 4);
        validBp.setInteger("chance", -1);
        byproducts.appendTag(validBp);
        tag.setTag("byproducts", byproducts);
        tag.setBoolean("reversed", true);

        TaughtRecipe recipe = CustomRecipeValidator.sanitize(tag, SccTier.BASIC, 2, "calculator:machine");
        assertNotNull(recipe);
        assertEquals("calculator:machine", recipe.machineType(), "server overrides the machine type");
        assertEquals("custom:2", recipe.id());
        assertEquals(9999, recipe.outputCount());
        assertEquals(
            CustomRecipeValidator.MAX_INPUTS,
            recipe.ingredients()
                .size());
        assertEquals(
            9999,
            recipe.ingredients()
                .get(0)
                .count());
        assertEquals(
            CustomRecipeValidator.MAX_FLUIDS,
            recipe.fluidIngredients()
                .size());
        assertEquals(
            RecipeFluid.MAX_AMOUNT,
            recipe.fluidIngredients()
                .get(0)
                .amount());
        // Count <= 0 entries are skipped, and the last valid byproduct is the only one with a
        // clamped negative chance? All first six have count -5 and are skipped.
        assertEquals(
            1,
            recipe.byproducts()
                .size());
        assertEquals(
            0,
            recipe.byproducts()
                .get(0)
                .chance());
        assertTrue(recipe.reversed());

        // Invalid slot for the tier is rejected, as is a payload without output or ingredients.
        assertNull(CustomRecipeValidator.sanitize(tag, SccTier.BASIC, 3, "m"), "Basic has only slots 0..2");
        NBTTagCompound noOutput = (NBTTagCompound) tag.copy();
        noOutput.removeTag("output");
        assertNull(CustomRecipeValidator.sanitize(noOutput, SccTier.BASIC, 0, "m"));
        NBTTagCompound noIngredients = new NBTTagCompound();
        noIngredients.setTag("output", RecipeNbt.writeKey(key(out)));
        noIngredients.setInteger("outCount", 1);
        assertNull(CustomRecipeValidator.sanitize(noIngredients, SccTier.BASIC, 0, "m"));
        assertNull(CustomRecipeValidator.sanitize(new NBTTagCompound(), SccTier.BASIC, 0, "m"));
    }

    @Test
    void fullRecipeSurvivesNbtUpgradeDropAndPlacing() {
        Item in = item("persist_in");
        Item tool = item("persist_tool");
        Item out = item("persist_out");
        Item bp = item("persist_bp");
        Fluid fluid = testFluid();
        TaughtRecipe recipe = fullRecipe(out, in, tool, bp, fluid);

        TileEntityProcessingCalculator tile = new TileEntityProcessingCalculator(SccTier.BASIC);
        assertTrue(tile.installModule(ProcessingSettings.MODULE_PATTERN), "pattern module installs");
        assertTrue(tile.saveCustomRecipe(0, RecipeNbt.writeRecipe(recipe)));
        assertEquals(
            1,
            tile.recipeBook()
                .count(SccTier.BASIC));
        // Slot 5 is hidden on Basic but still accepted when saving through the validator on a
        // tier that has it.
        TileEntityProcessingCalculator upgraded = new TileEntityProcessingCalculator(SccTier.RED_DWARF);
        upgraded.readFromNBT(save(tile));
        assertEquals(SccTier.RED_DWARF, upgraded.tier());
        assertTrue(upgraded.patternModule());
        TaughtRecipe restored = upgraded.recipeBook()
            .get(0);
        assertNotNull(restored);
        assertEquals(
            2,
            restored.ingredients()
                .size());
        assertEquals(
            1,
            restored.fluidIngredients()
                .size());
        assertEquals(
            500,
            restored.fluidIngredients()
                .get(0)
                .amount());
        assertEquals(
            1,
            restored.byproducts()
                .size());
        assertEquals(
            2500,
            restored.byproducts()
                .get(0)
                .chance());
        assertTrue(restored.reversed());

        // Breaking the block keeps the state in the dropped item; placing it restores all fields.
        Item itemBlock = new ItemProcessingCalculator(new BlockProcessingCalculator(SccTier.BASIC));
        ItemStack dropped = ItemProcessingCalculator.stackFor(itemBlock, upgraded.settings(), upgraded.recipeBook());
        TileEntityProcessingCalculator placed = new TileEntityProcessingCalculator(SccTier.RED_DWARF);
        placed.readSettingsFromStack(dropped);
        assertTrue(placed.patternModule());
        TaughtRecipe placedRecipe = placed.recipeBook()
            .get(0);
        assertNotNull(placedRecipe);
        assertEquals(
            2500,
            placedRecipe.byproducts()
                .get(0)
                .chance());
        assertEquals(
            500,
            placedRecipe.fluidIngredients()
                .get(0)
                .amount());

        // Client snapshot carries the same fields.
        NBTTagCompound sync = placed.syncTag();
        ProcessingClientState.clear();
        ProcessingClientState.put(new ProcessingSyncMessage(0, 1, 2, 3, sync));
        ProcessingClientState.Snapshot snapshot = ProcessingClientState.get(0, 1, 2, 3);
        assertNotNull(snapshot);
        TaughtRecipe sent = snapshot.recipes()
            .get(0);
        assertNotNull(sent);
        assertEquals(
            1,
            sent.fluidIngredients()
                .size());
        assertEquals(
            2500,
            sent.byproducts()
                .get(0)
                .chance());
        ProcessingClientState.clear();
    }

    private static NBTTagCompound save(TileEntityProcessingCalculator tile) {
        NBTTagCompound tag = new NBTTagCompound();
        tile.writeToNBT(tag);
        return tag;
    }

    @Test
    void removedModRecipeStaysInRawFormAndOtherRecipesStillWork() {
        Item in = item("removed_in");
        Item out = item("removed_out");
        TileEntityProcessingCalculator tile = new TileEntityProcessingCalculator(SccTier.BASIC);
        tile.installModule(ProcessingSettings.MODULE_PATTERN);
        assertTrue(
            tile.saveCustomRecipe(
                0,
                RecipeNbt.writeRecipe(
                    new TaughtRecipe("ok", "m", key(out), 1, Arrays.asList(RecipeIngredient.of(key(in), 1))))));
        NBTTagCompound raw = RecipeNbt
            .writeRecipe(new TaughtRecipe("gone", "m", key(out), 1, Arrays.asList(RecipeIngredient.of(key(in), 1))));
        // Break the item reference like a removed mod would: unregistered id and unknown name.
        NBTTagCompound outputTag = raw.getCompoundTag("output");
        outputTag.setInteger("id", 32000);
        outputTag.setString("sccName", "removedmod:missing");
        raw.setTag("output", outputTag);
        // Storage with an unknown item cannot become a TaughtRecipe but stays as raw NBT.
        RecipeBook book = new RecipeBook();
        NBTTagCompound holder = new NBTTagCompound();
        NBTTagList list = new NBTTagList();
        NBTTagCompound entry = (NBTTagCompound) raw.copy();
        entry.setInteger("slot", 1);
        list.appendTag(entry);
        NBTTagCompound good = RecipeNbt
            .writeRecipe(new TaughtRecipe("good", "m", key(out), 1, Arrays.asList(RecipeIngredient.of(key(in), 1))));
        good.setInteger("slot", 0);
        list.appendTag(good);
        holder.setTag("recipes", list);
        book.readFromNBT(holder);
        assertNotNull(book.get(0), "the valid recipe is still here");
        assertNull(book.get(1), "unknown item recipe is not usable");
        assertTrue(book.isPending(1), "but it is kept as raw NBT");
        assertEquals(1, book.pendingCount());

        NBTTagCompound rewritten = new NBTTagCompound();
        book.writeToNBT(rewritten);
        RecipeBook reloaded = new RecipeBook();
        reloaded.readFromNBT(rewritten);
        assertNotNull(reloaded.get(0));
        assertTrue(reloaded.isPending(1), "the removed-mod entry survives a full save/load cycle");
        assertEquals(
            "removedmod:missing",
            reloaded.pendingTag(1)
                .getCompoundTag("output")
                .getString("sccName"));

        // The owner can replace or delete it; deleting clears the pending entry too.
        assertTrue(
            book.set(
                SccTier.BASIC,
                1,
                new TaughtRecipe("new", "m", key(out), 1, Arrays.asList(RecipeIngredient.of(key(in), 1)))));
        assertFalse(book.isPending(1));
    }

    @Test
    void ownRecipesAreOnlyUsedWithPatternModuleAndCustomOnlyStopsMachineRecipes() {
        Item in = item("mod_in");
        Item out = item("mod_out");
        TaughtRecipe recipe = new TaughtRecipe(
            "own",
            "test:press",
            key(out),
            1,
            Arrays.asList(RecipeIngredient.of(key(in), 1)));
        TileEntityProcessingCalculator tile = new TileEntityProcessingCalculator(SccTier.BASIC);
        assertFalse(tile.saveCustomRecipe(0, RecipeNbt.writeRecipe(recipe)), "no module, no recipe");
        assertTrue(tile.installModule(ProcessingSettings.MODULE_PATTERN));
        assertTrue(tile.saveCustomRecipe(0, RecipeNbt.writeRecipe(recipe)));
        assertTrue(tile.customOnly(), "own recipe and alsoJei off means only own recipes");
        tile.settings()
            .setAlsoJei(true);
        assertFalse(tile.customOnly());
        assertTrue(tile.removeModule(ProcessingSettings.MODULE_PATTERN));
        assertFalse(tile.patternModule());
        assertFalse(tile.saveCustomRecipe(1, RecipeNbt.writeRecipe(recipe)));
        assertNotNull(
            tile.recipeBook()
                .get(0),
            "stored recipes stay after removing the module");
        assertNotNull(ProcessingModules.item(ProcessingSettings.MODULE_PATTERN), "pattern module item exists");
    }

    @Test
    void customRecipeMessageRoundTripsAndRejectsOversizedOrTruncatedBuffers() {
        Item out = item("msg_out");
        Item in = item("msg_in");
        NBTTagCompound tag = RecipeNbt
            .writeRecipe(new TaughtRecipe("msg", "m", key(out), 1, Arrays.asList(RecipeIngredient.of(key(in), 1))));
        ByteBuf buf = Unpooled.buffer();
        new CustomRecipeMessage(1, 2, 3, 4, tag).toBytes(buf);
        CustomRecipeMessage read = new CustomRecipeMessage();
        read.fromBytes(buf);
        assertTrue(read.isValid());
        assertEquals(1, read.x());
        assertEquals(2, read.y());
        assertEquals(3, read.z());
        assertEquals(4, read.slot());
        assertNotNull(read.recipe());
        assertEquals(
            key(out),
            RecipeNbt.readKey(
                read.recipe()
                    .getCompoundTag("output")));

        // Delete payload (null recipe) round trips.
        ByteBuf deleteBuf = Unpooled.buffer();
        new CustomRecipeMessage(1, 2, 3, 0, null).toBytes(deleteBuf);
        CustomRecipeMessage deleted = new CustomRecipeMessage();
        deleted.fromBytes(deleteBuf);
        assertTrue(deleted.isValid());
        assertNull(deleted.recipe());

        // Oversized buffer is rejected before reading NBT.
        ByteBuf oversized = Unpooled.buffer();
        oversized.writeBytes(new byte[CustomRecipeMessage.MAX_BYTES + 1]);
        CustomRecipeMessage tooBig = new CustomRecipeMessage();
        tooBig.fromBytes(oversized);
        assertFalse(tooBig.isValid());

        // Truncated header and payload do not throw.
        ByteBuf truncated = Unpooled.buffer();
        truncated.writeInt(1);
        CustomRecipeMessage cut = new CustomRecipeMessage();
        cut.fromBytes(truncated);
        assertFalse(cut.isValid());
        ByteBuf badNbt = Unpooled.buffer();
        badNbt.writeInt(1);
        badNbt.writeInt(2);
        badNbt.writeInt(3);
        badNbt.writeInt(0);
        badNbt.writeByte(10);
        badNbt.writeByte(99);
        CustomRecipeMessage bad = new CustomRecipeMessage();
        bad.fromBytes(badNbt);
        assertFalse(bad.isValid());
    }

    @Test
    void viewerTransferKeepsEmptyPositionsMergesOverflowAndCapsOutputsAndFluids() {
        Item a = item("view_a");
        Item b = item("view_b");
        Item out = item("view_out");
        Item bp = item("view_bp");
        Fluid fluid = testFluid();
        CustomRecipeDraft draft = new CustomRecipeDraft();
        draft.setReversed(true);
        List<ItemStack> outputs = new ArrayList<ItemStack>();
        outputs.add(stack(out, 2));
        outputs.add(stack(bp, 3));
        outputs.add(stack(bp, 4));
        outputs.add(stack(bp, 5));
        outputs.add(stack(bp, 6));
        List<ItemStack> inputs = new ArrayList<ItemStack>();
        inputs.add(stack(a, 2));
        inputs.add(null);
        inputs.add(stack(b, 1));
        List<FluidStack> fluids = new ArrayList<FluidStack>();
        fluids.add(testFluidStack(fluid, 200));
        fluids.add(testFluidStack(fluid, 300));
        fluids.add(testFluidStack(fluid, 400));
        draft.applyViewer(outputs, inputs, fluids);
        assertEquals(key(out), draft.mainItem());
        assertEquals(2, draft.mainCount());
        assertEquals(key(bp), draft.byproductItem(0));
        assertEquals(3, draft.byproductCount(0));
        assertEquals(RecipeByproduct.FULL_CHANCE, draft.byproductChance(0));
        assertEquals(
            3,
            draft.toTag("x", "m")
                .getTagList("byproducts", 10)
                .tagCount(),
            "only three by-products");
        // Empty placeholder keeps the position of the following input.
        assertEquals(key(a), draft.ingredient(0));
        assertNull(draft.ingredient(1));
        assertEquals(key(b), draft.ingredient(2));
        assertEquals(fluid.getName(), draft.fluidName(0));
        assertNull(draft.fluidName(2), "only two fluid ingredients");
        assertTrue(draft.reversed(), "reversed flag is preserved");

        // More than 18 inputs: duplicates merge and overflow drops.
        List<ItemStack> many = new ArrayList<ItemStack>();
        for (int i = 0; i < 30; i++) {
            many.add(stack(i % 2 == 0 ? a : b, 1));
        }
        draft.applyViewer(null, many, null);
        assertNotNull(draft.ingredient(0));
        assertNotNull(draft.ingredient(1));
        assertEquals(15, draft.ingredientCount(0));
        assertEquals(15, draft.ingredientCount(1));
        assertEquals(2, countDraftIngredients(draft));

        List<ItemStack> distinct = new ArrayList<ItemStack>();
        for (int i = 0; i < 25; i++) {
            distinct.add(stack(item("view_many_" + i), 1));
        }
        draft.applyViewer(null, distinct, null);
        assertEquals(CustomRecipeDraft.MAX_INGREDIENTS, countDraftIngredients(draft));
    }

    private static FluidStack testFluidStack(Fluid fluid, int amount) {
        try {
            java.lang.reflect.Field unsafeField = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            unsafeField.setAccessible(true);
            sun.misc.Unsafe unsafe = (sun.misc.Unsafe) unsafeField.get(null);
            FluidStack stack = (FluidStack) unsafe.allocateInstance(FluidStack.class);
            java.lang.reflect.Field fluidField = FluidStack.class.getDeclaredField("fluid");
            fluidField.setAccessible(true);
            unsafe.putObject(stack, unsafe.objectFieldOffset(fluidField), fluid);
            java.lang.reflect.Field amountField = FluidStack.class.getDeclaredField("amount");
            amountField.setAccessible(true);
            unsafe.putInt(stack, unsafe.objectFieldOffset(amountField), amount);
            java.lang.reflect.Field delegateField = FluidStack.class.getDeclaredField("fluidDelegate");
            delegateField.setAccessible(true);
            unsafe.putObject(
                stack,
                unsafe.objectFieldOffset(delegateField),
                new cpw.mods.fml.common.registry.RegistryDelegate<Fluid>() {

                    @Override
                    public Fluid get() {
                        return fluid;
                    }

                    @Override
                    public String name() {
                        return fluid.getName();
                    }

                    @Override
                    public Class<Fluid> type() {
                        return Fluid.class;
                    }
                });
            return stack;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static int countDraftIngredients(CustomRecipeDraft draft) {
        int count = 0;
        for (int i = 0; i < CustomRecipeDraft.MAX_INGREDIENTS; i++) {
            if (draft.ingredient(i) != null) {
                count++;
            }
        }
        return count;
    }

    private static final class MapFluid implements io.github.miguelsilvaporto.sccport.craft.FluidStore {

        final java.util.Map<FluidKey, Long> amounts = new java.util.LinkedHashMap<FluidKey, Long>();

        @Override
        public long getAmount(FluidKey fluid) {
            Long amount = amounts.get(fluid);
            return amount == null ? 0L : amount.longValue();
        }

        @Override
        public long drain(FluidKey fluid, long amount, boolean simulate) {
            long have = getAmount(fluid);
            long moved = Math.max(0L, Math.min(have, amount));
            if (!simulate && moved > 0L) {
                long left = have - moved;
                if (left > 0L) {
                    amounts.put(fluid, Long.valueOf(left));
                } else {
                    amounts.remove(fluid);
                }
            }
            return moved;
        }

        @Override
        public long fill(FluidKey fluid, long amount, boolean simulate) {
            if (amount <= 0L) {
                return 0L;
            }
            if (!simulate) {
                amounts.put(fluid, Long.valueOf(getAmount(fluid) + amount));
            }
            return amount;
        }
    }

    @Test
    void fluidOwnRecipeIsPlannedAndDrivenThroughEngineWithoutLoss() {
        Item in = item("fluid_in");
        Item out = item("fluid_out");
        Fluid fluid = testFluid();
        FluidKey fluidKey = FluidKey.of(fluid, null);
        TaughtRecipe recipe = new TaughtRecipe(
            "fluid_recipe",
            "test:press",
            key(out),
            1,
            Arrays.asList(RecipeIngredient.of(key(in), 1)),
            Arrays.asList(new RecipeFluid(fluidKey, 500)),
            null,
            false);

        // Planner needs both the item and the fluid.
        MachineRecipeSource source = new MachineRecipeSource(RecipeSource.empty(), Arrays.asList(recipe));
        java.util.Map<ItemKey, Long> stock = new java.util.LinkedHashMap<ItemKey, Long>();
        stock.put(key(in), 1L);
        MapFluid fluids = new MapFluid();
        io.github.miguelsilvaporto.sccport.craft.CraftPlan missing = io.github.miguelsilvaporto.sccport.craft.CraftPlanner
            .plan(stack(out, 1), 1L, stock, source, fluids, io.github.miguelsilvaporto.sccport.craft.FluidOption.AUTO);
        assertFalse(missing.isPossible());
        assertTrue(
            missing.getMissingFluids()
                .containsKey(fluidKey));
        fluids.amounts.put(fluidKey, 600L);
        io.github.miguelsilvaporto.sccport.craft.CraftPlan plan = io.github.miguelsilvaporto.sccport.craft.CraftPlanner
            .plan(stack(out, 1), 1L, stock, source, fluids, io.github.miguelsilvaporto.sccport.craft.FluidOption.AUTO);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems() + " " + plan.getMissingFluids());
        assertEquals(
            500L,
            plan.getFluidUsed()
                .get(fluidKey)
                .longValue());

        TestStore store = new TestStore().put(in, 1);
        MapFluid live = new MapFluid();
        live.amounts.put(fluidKey, 500L);
        FakeMachine machine = new FakeMachine("m", "test:press").attach(recipe, 1);
        ProcessingEngine engine = new ProcessingEngine(store);
        engine.setFluidStore(live);
        assertTrue(engine.start(recipe, 1));
        engine.tick(Arrays.<MachineTarget>asList(machine));
        assertEquals(500, machine.countFluid(fluidKey), "fluid is placed in the machine");
        assertEquals(0L, live.getAmount(fluidKey), "fluid was taken from storage once");
        machine.tick();
        engine.tick(Arrays.<MachineTarget>asList(machine));
        assertEquals(ProcessingEngine.Status.DONE, engine.status());
        assertEquals(1L, store.count(key(out)));
        assertEquals(0, machine.countFluid(fluidKey), "machine consumed the fluid");
        assertEquals(0L, live.getAmount(fluidKey), "nothing returned twice");

        // Missing fluid fails clearly, moving nothing.
        TestStore missingStore = new TestStore().put(in, 1);
        MapFluid empty = new MapFluid();
        FakeMachine machine2 = new FakeMachine("m2", "test:press").attach(recipe, 1);
        ProcessingEngine engine2 = new ProcessingEngine(missingStore);
        engine2.setFluidStore(empty);
        assertTrue(engine2.start(recipe, 1));
        engine2.tick(Arrays.<MachineTarget>asList(machine2));
        assertEquals(ProcessingEngine.Status.FAILED_MISSING_FLUID, engine2.status());
        assertTrue(
            engine2.message()
                .toLowerCase()
                .contains("fluid"));
        assertEquals(1L, missingStore.count(key(in)), "no item is consumed when fluid is missing");
        assertTrue(machine2.inputs.isEmpty());
        assertEquals(0L, store.count(key(in)));
    }

    @Test
    void settingsModulesAndFlagsRoundTripThroughNbt() {
        ProcessingSettings settings = new ProcessingSettings();
        assertFalse(settings.hasModule(ProcessingSettings.MODULE_PATTERN));
        assertTrue(settings.installModule(ProcessingSettings.MODULE_PATTERN));
        assertFalse(settings.installModule(ProcessingSettings.MODULE_PATTERN));
        assertTrue(settings.installModule(ProcessingSettings.MODULE_ROUTING));
        assertTrue(settings.installModule(ProcessingSettings.MODULE_SUPPLY));
        settings.setAlsoJei(true);
        settings.setFuelItem(ProcessingTestSupport.key(ProcessingTestSupport.item("own_fuel")));
        settings.setFuelEnergy(true);
        assertTrue(settings.isDefault() == false);
        NBTTagCompound tag = settings.writeToNBT();
        ProcessingSettings loaded = new ProcessingSettings();
        loaded.readFromNBT(tag);
        assertEquals(settings, loaded);
        assertTrue(loaded.patternModule());
        assertTrue(loaded.routingModule());
        assertTrue(loaded.supplyModule());
        assertTrue(loaded.alsoJei());
        assertEquals(settings.fuelItem(), loaded.fuelItem());
        assertTrue(loaded.fuelEnergy());
        assertTrue(loaded.removeModule(ProcessingSettings.MODULE_PATTERN));
        assertFalse(loaded.patternModule());
    }
}
