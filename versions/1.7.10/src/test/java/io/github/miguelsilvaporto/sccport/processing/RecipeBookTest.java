package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.tagged;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

class RecipeBookTest {

    private static TaughtRecipe recipe(Item out, Item in) {
        return new TaughtRecipe("r", "test:machine", key(out), 1, Arrays.asList(RecipeIngredient.of(stack(in, 1), 1)));
    }

    @Test
    void slotCountsFollowTheOriginalFormulaForAllSixTiers() {
        int[] expected = { 3, 6, 9, 12, 15, 30 };
        SccTier[] tiers = SccTier.values();
        assertEquals(expected.length, tiers.length);
        for (int i = 0; i < tiers.length; i++) {
            assertEquals(expected[i], RecipeBook.slotsFor(tiers[i]));
            RecipeBook book = new RecipeBook();
            Item out = item("out_" + i);
            Item in = item("in_" + i);
            TaughtRecipe recipe = recipe(out, in);
            assertTrue(book.set(tiers[i], expected[i] - 1, recipe));
            assertFalse(book.set(tiers[i], expected[i], recipe), "slot above the tier limit is refused");
            assertEquals(1, book.count(tiers[i]));
        }
        assertEquals(3, RecipeBook.slotsFor(null));
    }

    @Test
    void recipesAboveALowerTierStaySavedForAnUpgrade() {
        Item out = item("out");
        Item in = item("in");
        TaughtRecipe recipe = recipe(out, in);
        RecipeBook book = new RecipeBook();
        assertFalse(book.set(SccTier.BASIC, 5, recipe));
        assertTrue(book.set(SccTier.SINGULARITY, 5, recipe));
        assertEquals(0, book.count(SccTier.BASIC), "invisible and unusable at Basic");
        assertEquals(1, book.count(SccTier.SINGULARITY));
        assertFalse(book.remove(SccTier.BASIC, 5));
        assertTrue(book.remove(SccTier.RED_DWARF, 5));
        assertTrue(book.set(SccTier.SINGULARITY, 4, recipe));

        NBTTagCompound tag = new NBTTagCompound();
        book.writeToNBT(tag);
        RecipeBook loaded = new RecipeBook();
        loaded.readFromNBT(tag);
        assertNotNull(loaded.get(4));
        assertNull(loaded.get(5));
        assertEquals(1, loaded.count(SccTier.SINGULARITY));
        assertEquals(0, loaded.count(SccTier.BASIC));
    }

    @Test
    void nbtRoundTripKeepsToolsCountsMachineTypeAndNbtItems() {
        Item out = item("out");
        Item in = item("in");
        Item press = item("press", 1);
        ItemStack taggedIn = tagged(stack(in, 1, 2), "kind", "x");
        TaughtRecipe recipe = new TaughtRecipe(
            "my recipe",
            "minecraft:furnace",
            key(out),
            2,
            Arrays.asList(new RecipeIngredient(ItemKey.of(taggedIn), 3, false), RecipeIngredient.tool(key(press))));
        RecipeBook book = new RecipeBook();
        assertTrue(book.set(SccTier.BASIC, 2, recipe));
        NBTTagCompound tag = new NBTTagCompound();
        book.writeToNBT(tag);

        RecipeBook loaded = new RecipeBook();
        loaded.readFromNBT(tag);
        TaughtRecipe got = loaded.get(2);
        assertNotNull(got);
        assertEquals("my recipe", got.id());
        assertEquals("minecraft:furnace", got.machineType());
        assertEquals(key(out), got.output());
        assertEquals(2, got.outputCount());
        assertEquals(
            2,
            got.ingredients()
                .size());
        assertEquals(
            ItemKey.of(taggedIn),
            got.ingredients()
                .get(0)
                .item());
        assertEquals(
            3,
            got.ingredients()
                .get(0)
                .count());
        assertFalse(
            got.ingredients()
                .get(0)
                .isTool());
        assertEquals(
            key(press),
            got.ingredients()
                .get(1)
                .item());
        assertTrue(
            got.ingredients()
                .get(1)
                .isTool());
        assertEquals(
            1,
            got.ingredients()
                .get(1)
                .count());

        // Damaged input slots are skipped without losing valid recipes.
        NBTTagCompound broken = new NBTTagCompound();
        NBTTagCompound badEntry = new NBTTagCompound();
        badEntry.setInteger("slot", 1);
        badEntry.setString("id", "broken");
        badEntry.setString("machine", "test");
        broken.setTag("recipes", tag.getTagList("recipes", 10));
        broken.getTagList("recipes", 10)
            .appendTag(badEntry);
        RecipeBook second = new RecipeBook();
        second.readFromNBT(broken);
        assertNotNull(second.get(2));
        assertNull(second.get(1));
    }

    @Test
    void recipesForMatchesMachineTypeOutputAndTier() {
        Item out = item("out");
        Item in = item("in");
        Item other = item("other");
        TaughtRecipe specific = new TaughtRecipe(
            "specific",
            "minecraft:furnace",
            key(out),
            1,
            Arrays.asList(RecipeIngredient.of(stack(in, 1), 1)));
        TaughtRecipe any = new TaughtRecipe(
            "any",
            TaughtRecipe.ANY_MACHINE,
            key(out),
            1,
            Arrays.asList(RecipeIngredient.of(stack(in, 1), 1)));
        TaughtRecipe otherOut = new TaughtRecipe(
            "other",
            "minecraft:furnace",
            key(other),
            1,
            Arrays.asList(RecipeIngredient.of(stack(in, 1), 1)));
        RecipeBook book = new RecipeBook();
        assertTrue(book.set(SccTier.BASIC, 0, specific));
        assertTrue(book.set(SccTier.BASIC, 1, any));
        assertTrue(book.set(SccTier.BASIC, 2, otherOut));

        assertEquals(
            2,
            book.recipesFor(SccTier.BASIC, "minecraft:furnace", key(out))
                .size());
        assertEquals(
            1,
            book.recipesFor(SccTier.BASIC, "gregtech:extruder", key(out))
                .size());
        assertEquals(
            1,
            book.recipesFor(SccTier.BASIC, "minecraft:furnace", key(other))
                .size());
        assertEquals(
            0,
            book.recipesFor(SccTier.BASIC, "gregtech:extruder", key(other))
                .size());
        assertTrue(
            book.recipesFor(SccTier.RED_DWARF, "minecraft:furnace", key(out))
                .contains(specific));
        assertEquals(
            3,
            book.recipesFor(SccTier.RED_DWARF, null, null)
                .size());
    }
}
