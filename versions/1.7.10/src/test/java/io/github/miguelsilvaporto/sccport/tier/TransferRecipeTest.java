package io.github.miguelsilvaporto.sccport.tier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import net.minecraft.item.Item;

import org.junit.jupiter.api.Test;

class TransferRecipeTest {

    @Test
    void transferCalculatorRecipeUsesTheOriginalPatternAndTerminal() {
        Item cable = new Item();
        Item connector = new Item();
        Item terminal = new Item();
        Item transfer = new Item();

        assertEquals(
            9,
            SccRecipes.definitions(cable, connector)
                .size());
        List<SccRecipes.Definition> definitions = SccRecipes.definitions(cable, connector, terminal, transfer);
        assertEquals(10, definitions.size());
        SccRecipes.Definition recipe = SccRecipes.byId(definitions, "transfer_calculator");
        assertNotNull(recipe);
        assertEquals(SccRecipes.Kind.SHAPED, recipe.kind());
        assertEquals(transfer, recipe.outputItem());
        assertEquals(1, recipe.outputCount());
        assertEquals(
            "IHI",
            recipe.pattern()
                .get(0));
        assertEquals(
            "RTR",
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
            SccRecipes.Vanilla.HOPPER,
            recipe.ingredientAt(0, 1)
                .vanilla());
        assertEquals(
            SccRecipes.Vanilla.IRON_INGOT,
            recipe.ingredientAt(0, 2)
                .vanilla());
        assertEquals(
            SccRecipes.Vanilla.REDSTONE,
            recipe.ingredientAt(1, 0)
                .vanilla());
        assertSame(
            terminal,
            recipe.ingredientAt(1, 1)
                .item());
        assertEquals(
            SccRecipes.Vanilla.REDSTONE,
            recipe.ingredientAt(1, 2)
                .vanilla());
        assertEquals(
            4,
            recipe.key()
                .size());
        assertTrue(
            recipe.ingredients()
                .isEmpty());
    }
}
