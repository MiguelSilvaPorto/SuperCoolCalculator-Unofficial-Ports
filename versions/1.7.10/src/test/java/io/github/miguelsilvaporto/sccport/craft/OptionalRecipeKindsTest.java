package io.github.miguelsilvaporto.sccport.craft;

import static io.github.miguelsilvaporto.sccport.craft.RecipeCacheTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import com.dreammaster.recipes.CustomItem;
import com.dreammaster.recipes.ShapedUniversalRecipe;
import com.dreammaster.recipes.ShapelessUniversalRecipe;
import com.dreammaster.scripts.ScriptEFR;

import appeng.recipes.game.ShapedRecipe;
import appeng.recipes.game.ShapelessRecipe;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class OptionalRecipeKindsTest {

    public static final class AeIngredient {

        private final ItemStack[] stacks;

        AeIngredient(ItemStack... stacks) {
            this.stacks = stacks;
        }

        public ItemStack[] getItemStackSet() {
            return stacks;
        }
    }

    private static final class BrokenAeIngredient {

        public ItemStack[] getItemStackSet() {
            throw new IllegalStateException("ingredient not baked");
        }
    }

    /** 4,509 recipes of GTNH 2.9.3 are of this kind; a version that left them all out passed every other test. */
    @Test
    void readsTheShapedUniversalRecipesOfGtnhWithTheirRealInputs() {
        RecipeCacheTestSupport.Names names = new RecipeCacheTestSupport.Names();
        Item plate = names.item("test:plate");
        Item wire = names.item("test:wire");
        Item placeholder = names.item("test:placeholder");
        Item machine = names.item("test:machine");
        List<IRecipe> recipes = new ArrayList<IRecipe>();
        recipes.add(
            new ShapedUniversalRecipe(
                stack(machine, 1),
                placeholder,
                stack(plate, 1),
                stack(wire, 1),
                stack(plate, 1)));
        RecipeCache cache = RecipeCache
            .prepareInMemory(RecipeSnapshot.read(recipes, names, new RecipeCacheTestSupport.FakeOres()), names);
        assertEquals(1, cache.getUsableRecipeCount());
        List<CraftRecipe> found = cache.recipesFor(ItemKey.of(stack(machine, 1)));
        assertEquals(1, found.size());
        List<Item> used = new ArrayList<Item>();
        for (Ingredient ingredient : found.get(0)
            .getIngredients()) {
            used.add(
                ingredient.getAccepted()
                    .get(0)
                    .getItem());
        }
        assertEquals(java.util.Arrays.asList(plate, wire, plate), used);
    }

    @Test
    void readsOptionalRecipeKindsWithoutCompileTimeDependencyAndConfirmsEach() {
        RecipeCacheTestSupport.Names names = new RecipeCacheTestSupport.Names();
        Item base = names.item("test:base");
        Item dye = names.item("test:dye");
        Item outShaped = names.item("test:ae_shaped");
        Item outShapeless = names.item("test:ae_shapeless");
        Item outUniversal = names.item("test:universal");
        Item outShulker = names.item("test:shulker");
        Item outShulkerDye = names.item("test:shulker_dye");
        Item outBroken = names.item("test:broken_ae");
        RecipeCacheTestSupport.FakeOres ores = new RecipeCacheTestSupport.FakeOres();
        ores.register("testDye", stack(dye, 1));

        ShapedRecipe aeShaped = new ShapedRecipe(
            stack(outShaped, 2),
            1,
            1,
            new Object[] { new AeIngredient(stack(base, 1)) });
        ShapelessRecipe aeShapeless = new ShapelessRecipe(
            stack(outShapeless, 1),
            new AeIngredient(stack(base, 1)),
            new AeIngredient(stack(dye, 1)));

        CustomItem custom = new CustomItem() {

            @Override
            public ItemStack getStack() {
                return stack(dye, 1);
            }

            @Override
            public boolean matches(ItemStack candidate) {
                return candidate != null && candidate.getItem() == dye;
            }
        };
        ShapelessUniversalRecipe universal = new ShapelessUniversalRecipe(
            stack(outUniversal, 1),
            stack(base, 1),
            custom,
            Collections.singletonList(stack(dye, 1)));

        ItemStack requiredUndye = stack(names.item("test:shulker_item"), 1);
        NBTTagCompound undyeTag = new NBTTagCompound();
        undyeTag.setByte("Type", (byte) 3);
        undyeTag.setByte("Color", (byte) 5);
        requiredUndye.stackTagCompound = undyeTag;
        ScriptEFR.ShulkerNBTRecipe shulkerUndye = new ScriptEFR.ShulkerNBTRecipe(
            stack(outShulker, 1),
            requiredUndye,
            null);

        ItemStack requiredDye = stack(names.item("test:shulker_item"), 1);
        NBTTagCompound dyeTag = new NBTTagCompound();
        dyeTag.setByte("Type", (byte) 0);
        dyeTag.setByte("Color", (byte) 2);
        requiredDye.stackTagCompound = dyeTag;
        ScriptEFR.ShulkerNBTRecipe shulkerDye = new ScriptEFR.ShulkerNBTRecipe(
            stack(outShulkerDye, 1),
            requiredDye,
            "testDye");

        ShapedRecipe brokenAe = new ShapedRecipe(stack(outBroken, 1), 1, 1, new Object[] { new BrokenAeIngredient() });

        List<IRecipe> recipes = new ArrayList<IRecipe>();
        recipes.add(aeShaped);
        recipes.add(aeShapeless);
        recipes.add(universal);
        recipes.add(shulkerUndye);
        recipes.add(shulkerDye);
        recipes.add(brokenAe);

        RecipeSnapshot snapshot = RecipeSnapshot.read(recipes, names, ores);
        RecipeCache cache = RecipeCache.prepareInMemory(snapshot, names);
        assertEquals(6, cache.getRecipeCount());
        assertEquals(5, cache.getUsableRecipeCount());
        assertEquals(1, cache.getUnknownCount());
        assertTrue(
            cache.getUnknownKinds()
                .containsKey(ShapedRecipe.class.getName()),
            String.valueOf(cache.getUnknownKinds()));
        assertTrue(
            cache.getReport()
                .contains("unknown 1"),
            cache.getReport());

        List<CraftRecipe> shapedList = cache.recipesFor(ItemKey.of(stack(outShaped, 1)));
        assertEquals(1, shapedList.size());
        assertEquals(
            2,
            shapedList.get(0)
                .getOutputCount());
        assertEquals(
            1,
            shapedList.get(0)
                .getIngredients()
                .size());
        assertEquals(1, aeShaped.matchCalls);
        assertEquals(1, aeShaped.resultCalls);

        List<CraftRecipe> shapelessList = cache.recipesFor(ItemKey.of(stack(outShapeless, 1)));
        assertEquals(1, shapelessList.size());
        assertEquals(
            2,
            shapelessList.get(0)
                .getIngredients()
                .size());
        assertEquals(
            1,
            shapelessList.get(0)
                .getIngredients()
                .get(0)
                .getAccepted()
                .size());
        assertEquals(
            1,
            shapelessList.get(0)
                .getIngredients()
                .get(1)
                .getAccepted()
                .size());
        assertEquals(1, aeShapeless.matchCalls);
        assertEquals(1, aeShapeless.resultCalls);

        List<CraftRecipe> universalList = cache.recipesFor(ItemKey.of(stack(outUniversal, 1)));
        assertEquals(1, universalList.size());
        assertEquals(
            3,
            universalList.get(0)
                .getIngredients()
                .size());
        assertEquals(
            ItemKey.of(stack(dye, 1)),
            ItemKey.of(
                universalList.get(0)
                    .getIngredients()
                    .get(1)
                    .getAccepted()
                    .get(0)));
        assertEquals(1, universal.matchCalls);
        assertEquals(1, universal.resultCalls);

        List<CraftRecipe> undyeList = cache.recipesFor(ItemKey.of(stack(outShulker, 1)));
        assertEquals(1, undyeList.size());
        assertEquals(
            1,
            undyeList.get(0)
                .getIngredients()
                .size());
        ItemStack undyeIngredient = undyeList.get(0)
            .getIngredients()
            .get(0)
            .getAccepted()
            .get(0);
        assertEquals(requiredUndye.getItem(), undyeIngredient.getItem());
        assertEquals(3, undyeIngredient.stackTagCompound.getByte("Type"));
        assertEquals(5, undyeIngredient.stackTagCompound.getByte("Color"));
        assertEquals(1, shulkerUndye.matchCalls);
        assertEquals(1, shulkerUndye.resultCalls);

        List<CraftRecipe> dyeList = cache.recipesFor(ItemKey.of(stack(outShulkerDye, 1)));
        assertEquals(1, dyeList.size());
        assertEquals(
            2,
            dyeList.get(0)
                .getIngredients()
                .size());
        assertEquals(
            ItemKey.of(stack(dye, 1)),
            ItemKey.of(
                dyeList.get(0)
                    .getIngredients()
                    .get(1)
                    .getAccepted()
                    .get(0)));
        assertEquals(1, shulkerDye.matchCalls);
        assertEquals(1, shulkerDye.resultCalls);

        assertTrue(
            cache.recipesFor(ItemKey.of(stack(outBroken, 1)))
                .isEmpty());
        assertEquals(0, brokenAe.matchCalls);
        assertEquals(0, brokenAe.resultCalls);
    }

    @Test
    void optionalRecipeWithUnreadableIngredientStaysOut() {
        RecipeCacheTestSupport.Names names = new RecipeCacheTestSupport.Names();
        Item base = names.item("test:base");
        Item out = names.item("test:out");
        ShapedRecipe broken = new ShapedRecipe(stack(out, 1), 1, 1, new Object[] { new BrokenAeIngredient() });
        RecipeSnapshot snapshot = RecipeSnapshot
            .read(Collections.<IRecipe>singletonList(broken), names, OreEntries.none());
        RecipeCache cache = RecipeCache.prepareInMemory(snapshot, names);
        assertEquals(1, cache.getRecipeCount());
        assertEquals(0, cache.getUsableRecipeCount());
        assertEquals(1, cache.getUnknownCount());
        assertFalse(
            cache.getAnalysis()
                .getDepths()
                .containsKey(ItemKey.of(stack(out, 1))));
        assertEquals(0, broken.matchCalls);
        assertEquals(0, broken.resultCalls);
        assertTrue(
            cache.recipesFor(ItemKey.of(stack(out, 1)))
                .isEmpty());
    }
}
