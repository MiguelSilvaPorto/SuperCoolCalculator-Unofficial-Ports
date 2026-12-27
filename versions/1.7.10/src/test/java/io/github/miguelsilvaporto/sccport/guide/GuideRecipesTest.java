package io.github.miguelsilvaporto.sccport.guide;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.item.crafting.ShapelessRecipes;
import net.minecraftforge.oredict.ShapelessOreRecipe;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.forge.ForgeMaterials;

class GuideRecipesTest {

    private final Item a = new Item();
    private final Item b = new Item();
    private final Item out = new Item();
    private final Item other = new Item();

    @BeforeEach
    void reset() {
        GuideRecipes.clearCache();
        GuideRecipes.setCraftingRecipesForTests(null);
        GuideRecipes.clearCache();
    }

    @AfterEach
    void cleanup() {
        GuideRecipes.setCraftingRecipesForTests(null);
        GuideRecipes.clearCache();
    }

    @Test
    void shapedRecipeGridShowsInputsResultAndOffset() {
        ItemStack[] grid = { stack(a), stack(b), null, stack(b) };
        IRecipe recipe = new ShapedRecipes(2, 2, grid, new ItemStack(out, 2));
        GuideRecipes.setCraftingRecipesForTests(Collections.singletonList(recipe));
        GuideRecipes.Shown shown = GuideRecipes.of(new ItemStack(out));
        assertNotNull(shown);
        assertFalse(shown.forge());
        assertEquals(0L, shown.energy());
        assertEquals(9, shown.slotCount());
        assertSameItem(a, shown.at(0, 0));
        assertSameItem(b, shown.at(1, 0));
        assertNull(shown.at(2, 0));
        assertNull(shown.at(3, 0));
        assertSameItem(b, shown.at(4, 0));
        assertEquals(2, shown.result().stackSize);
        assertSameItem(out, shown.result());

        // A 1x1 recipe is centered in the 3x3 grid (slot 4).
        GuideRecipes.setCraftingRecipesForTests(
            Collections
                .<IRecipe>singletonList(new ShapedRecipes(1, 1, new ItemStack[] { stack(a) }, new ItemStack(out))));
        GuideRecipes.Shown one = GuideRecipes.of(new ItemStack(out));
        assertNotNull(one);
        assertNull(one.at(0, 0));
        assertSameItem(a, one.at(4, 0));
    }

    @Test
    void shapelessRecipeFillsFromTheFirstSlotAndInvalidTargetsAreIgnored() {
        IRecipe recipe = new ShapelessRecipes(new ItemStack(out, 1), Arrays.asList(stack(a), stack(b), stack(a)));
        GuideRecipes.setCraftingRecipesForTests(Collections.singletonList(recipe));
        GuideRecipes.Shown shown = GuideRecipes.of(new ItemStack(out));
        assertNotNull(shown);
        assertSameItem(a, shown.at(0, 0));
        assertSameItem(b, shown.at(1, 0));
        assertSameItem(a, shown.at(2, 0));
        assertNull(shown.at(3, 0));
        assertNull(GuideRecipes.of(null));
        assertNull(GuideRecipes.of(new ItemStack(other)));
        assertNull(GuideRecipes.of(new ItemStack(a, 0)));
    }

    @Test
    void oreAndAlternativeOptionsAreCycledAndCacheIsInvalidated() {
        ItemStack[] alternatives = { stack(a), stack(b) };
        ShapelessOreRecipe oreRecipe = new ShapelessOreRecipe(new ItemStack(out, 1), stack(b));
        oreRecipe.getInput()
            .add(0, Arrays.asList(alternatives[0], alternatives[1]));
        IRecipe recipe = oreRecipe;
        GuideRecipes.setCraftingRecipesForTests(Collections.singletonList(recipe));
        GuideRecipes.Shown shown = GuideRecipes.of(new ItemStack(out));
        assertNotNull(shown);
        assertEquals(
            2,
            shown.options(0)
                .size());
        assertSameItem(a, shown.at(0, 0));
        assertSameItem(b, shown.at(0, 1000));
        assertSameItem(a, shown.at(0, 2000));
        assertNull(shown.at(99, 0));
        assertTrue(
            shown.options(-1)
                .isEmpty());

        // A copy returned by the viewer cannot mutate the cached picture.
        ItemStack result = shown.result();
        result.stackSize = 99;
        assertEquals(1, shown.result().stackSize);

        GuideRecipes.setCraftingRecipesForTests(
            Collections
                .<IRecipe>singletonList(new ShapedRecipes(1, 1, new ItemStack[] { stack(b) }, new ItemStack(out))));
        GuideRecipes.Shown replaced = GuideRecipes.of(new ItemStack(out));
        assertNotNull(replaced);
        assertSameItem(b, replaced.at(4, 0));
    }

    @Test
    void forgeRecipesFallBackWhenNoTableRecipeMatches() {
        GuideRecipes.setCraftingRecipesForTests(Collections.<IRecipe>emptyList());
        GuideRecipes.Shown steel = GuideRecipes.of(new ItemStack(ForgeMaterials.STELLAR_STEEL_INGOT));
        assertNotNull(steel);
        assertTrue(steel.forge());
        assertEquals(120000L, steel.energy());
        assertEquals(2, steel.slotCount());
        assertNotNull(steel.result());
        assertSameItem(ForgeMaterials.STELLAR_STEEL_INGOT, steel.result());

        GuideRecipes.Shown seeded = GuideRecipes.of(new ItemStack(ForgeMaterials.RED_DWARF_SEED));
        assertNotNull(seeded);
        assertTrue(seeded.forge());
        assertEquals(20000L, seeded.energy());
        assertEquals(2, seeded.slotCount());
        assertFalse(
            seeded.options(0)
                .isEmpty());
        assertFalse(
            seeded.options(1)
                .isEmpty());
        assertNotNull(seeded.at(0, 0));
        assertNotNull(seeded.at(1, 0));
    }

    @Test
    void cacheAndDamageRankingKeepDifferentMetadataApart() {
        IRecipe zero = new ShapedRecipes(1, 1, new ItemStack[] { stack(a) }, new ItemStack(out, 1, 0));
        IRecipe one = new ShapedRecipes(1, 1, new ItemStack[] { stack(b) }, new ItemStack(out, 1, 1));
        GuideRecipes.setCraftingRecipesForTests(Arrays.asList(zero, one));
        GuideRecipes.Shown first = GuideRecipes.of(new ItemStack(out, 1, 0));
        assertNotNull(first);
        assertSameItem(a, first.at(4, 0));
        GuideRecipes.Shown second = GuideRecipes.of(new ItemStack(out, 1, 1));
        assertNotNull(second);
        assertSameItem(b, second.at(4, 0));
        GuideRecipes.Shown secondAgain = GuideRecipes.of(new ItemStack(out, 1, 1));
        assertNotNull(secondAgain);
        assertSameItem(b, secondAgain.at(4, 0));
        GuideRecipes.clearCache();
        GuideRecipes.Shown again = GuideRecipes.of(new ItemStack(out, 1, 1));
        assertNotNull(again);
        assertSameItem(b, again.at(4, 0));
    }

    private static ItemStack stack(Item item) {
        return new ItemStack(item, 1);
    }

    private static void assertSameItem(Item expected, ItemStack actual) {
        assertNotNull(actual);
        assertEquals(expected, actual.getItem());
    }
}
