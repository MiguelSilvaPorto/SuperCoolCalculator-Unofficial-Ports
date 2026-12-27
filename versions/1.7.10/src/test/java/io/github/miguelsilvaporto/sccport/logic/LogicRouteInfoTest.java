package io.github.miguelsilvaporto.sccport.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;

class LogicRouteInfoTest {

    @Test
    void routeRecipesEncodeDecodeAndGroupRepeatedInputs() {
        LogicItemKey ruby = LogicItemKey.ofStack(LogicTestSupport.stack(LogicTestSupport.RUBY, 1));
        LogicItemKey gem = LogicItemKey.ofStack(LogicTestSupport.stack(LogicTestSupport.EMERALD_TEST, 1));
        assertNotNull(ruby);
        LogicRouteInfo.Recipe recipe = new LogicRouteInfo.Recipe(
            "ns:path/recipe",
            ruby,
            4,
            "minecraft:furnace",
            Arrays.asList(gem, gem),
            Arrays.asList(Integer.valueOf(2), Integer.valueOf(1)));
        String encoded = recipe.encode();
        LogicRouteInfo.Recipe back = LogicRouteInfo.Recipe.decode(encoded);
        assertNotNull(back);
        assertEquals("ns:path/recipe", back.id());
        assertEquals(ruby, back.output());
        assertEquals(4, back.outputCount());
        assertEquals("minecraft:furnace", back.category());
        assertEquals(
            1,
            back.inputs()
                .size());
        assertEquals(
            gem,
            back.inputs()
                .get(0));
        assertEquals(
            Integer.valueOf(3),
            back.counts()
                .get(0));
        assertTrue(back.uses(ruby));
        assertTrue(back.uses(gem));
        LogicItemKey planks = LogicItemKey.ofStack(LogicTestSupport.stack(LogicTestSupport.PLANKS_TEST, 1));
        assertFalse(back.uses(planks));
        assertTrue(back.uses(null));
        String list = LogicRouteInfo.encodeList(Arrays.asList(recipe, recipe));
        List<LogicRouteInfo.Recipe> decoded = LogicRouteInfo.decodeList(list);
        assertEquals(2, decoded.size());
        assertTrue(
            LogicRouteInfo.decodeList(null)
                .isEmpty());
        assertTrue(
            LogicRouteInfo.decodeList("junk\n\n")
                .isEmpty());
        assertNull(LogicRouteInfo.Recipe.decode(null));
        assertNull(LogicRouteInfo.Recipe.decode("x"));
        assertNull(LogicRouteInfo.Recipe.decode("a\tb\tc\td"));
    }

    @Test
    void craftRecipeConvertsToRouteRow() {
        CraftRecipe recipe = CraftRecipe.of(
            LogicTestSupport.stack(LogicTestSupport.RUBY, 2),
            Collections.singletonList(Ingredient.of(LogicTestSupport.stack(LogicTestSupport.EMERALD_TEST, 1))),
            "test:row");
        LogicRouteInfo.Recipe row = LogicRouteInfo.of(recipe);
        assertNotNull(row);
        assertEquals("test:row", row.id());
        assertEquals(2, row.outputCount());
        assertEquals("", row.category());
        assertEquals(
            1,
            row.inputs()
                .size());
        assertEquals(
            Integer.valueOf(1),
            row.counts()
                .get(0));
        assertNotNull(
            LogicRouteInfo.decodeList(LogicRouteInfo.encodeList(Collections.singletonList(row)))
                .get(0));
        assertNull(LogicRouteInfo.of(null));
    }
}
