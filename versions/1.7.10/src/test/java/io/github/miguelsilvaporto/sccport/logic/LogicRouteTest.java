package io.github.miguelsilvaporto.sccport.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.CraftStep;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class LogicRouteTest {

    private static final ItemKey RUBY = ItemKey.of(LogicTestSupport.stack(LogicTestSupport.RUBY, 1));
    private static final ItemKey GEM = ItemKey.of(LogicTestSupport.stack(LogicTestSupport.EMERALD_TEST, 1));
    private static final ItemKey PLANKS = ItemKey.of(LogicTestSupport.stack(LogicTestSupport.PLANKS_TEST, 1));

    private static final class TestSource implements RecipeSource {

        final Map<ItemKey, List<CraftRecipe>> recipes = new LinkedHashMap<ItemKey, List<CraftRecipe>>();

        void add(CraftRecipe recipe) {
            recipes.computeIfAbsent(recipe.getOutputKey(), k -> new ArrayList<CraftRecipe>())
                .add(recipe);
        }

        @Override
        public List<CraftRecipe> recipesFor(ItemKey output) {
            return recipes.getOrDefault(output, Collections.<CraftRecipe>emptyList());
        }

        @Override
        public java.util.Set<ItemKey> outputKeys() {
            return recipes.keySet();
        }
    }

    private static LogicItemKey key(ItemKey item) {
        return LogicItemKey.ofItem(item);
    }

    private static ItemKey item(LogicItemKey key) {
        return key.item();
    }

    @Test
    void emptyRouteReturnsTheBaseSourceUnchanged() {
        TestSource base = new TestSource();
        assertSame(
            base,
            LogicRoute.source(
                base,
                Collections.singleton("minecraft:furnace"),
                Collections.<LogicPlan.RouteEntry>emptyList()));
        assertSame(base, LogicRoute.source(base, null, Collections.<LogicPlan.RouteEntry>emptyList()));
        assertNull(LogicRoute.firstUnrunnable(base, null, Collections.<LogicPlan.RouteEntry>emptyList()));
    }

    @Test
    void knownRouteForcesOnlyTheChosenRecipeAndNeverFallsBack() {
        CraftRecipe chosen = CraftRecipe.of(
            LogicTestSupport.stack(LogicTestSupport.RUBY, 1),
            Collections.singletonList(Ingredient.of(LogicTestSupport.stack(LogicTestSupport.EMERALD_TEST, 1))),
            "test:chosen");
        CraftRecipe other = CraftRecipe.of(
            LogicTestSupport.stack(LogicTestSupport.RUBY, 1),
            Collections.singletonList(Ingredient.of(LogicTestSupport.stack(LogicTestSupport.PLANKS_TEST, 1))),
            "test:other");
        TestSource base = new TestSource();
        base.add(chosen);
        base.add(other);
        LogicPlan.RouteEntry entry = new LogicPlan.RouteEntry(key(RUBY), "test:chosen", null, 0, null, null);
        RecipeSource route = LogicRoute
            .source(base, Collections.singleton("minecraft:crafting"), Collections.singletonList(entry));
        List<CraftRecipe> forced = route.recipesFor(RUBY);
        assertEquals(1, forced.size());
        assertSame(chosen, forced.get(0));
        assertEquals(
            2,
            base.recipesFor(RUBY)
                .size());
        assertTrue(
            route.recipesFor(PLANKS)
                .isEmpty());
        assertNull(
            LogicRoute
                .firstUnrunnable(base, Collections.singleton("minecraft:crafting"), Collections.singletonList(entry)));
        LogicPlan.RouteEntry missing = new LogicPlan.RouteEntry(key(RUBY), "test:missing", null, 0, null, null);
        assertEquals(
            "test:missing",
            LogicRoute.firstUnrunnable(
                base,
                Collections.singleton("minecraft:crafting"),
                Collections.singletonList(missing)));
        RecipeSource broken = LogicRoute
            .source(base, Collections.singleton("minecraft:crafting"), Collections.singletonList(missing));
        assertTrue(
            broken.recipesFor(RUBY)
                .isEmpty());
    }

    @Test
    void ownRouteBuildsARepeatedIngredientMachineRecipe() {
        LogicPlan.RouteEntry own = new LogicPlan.RouteEntry(
            key(RUBY),
            null,
            "minecraft:furnace",
            4,
            Arrays.asList(key(GEM), key(PLANKS)),
            Arrays.asList(Integer.valueOf(3), Integer.valueOf(2)));
        CraftRecipe recipe = LogicRoute.ownRecipe(own, Collections.singleton("minecraft:furnace"));
        assertNotNull(recipe);
        assertTrue(recipe.isMachineRecipe());
        assertEquals("minecraft:furnace", recipe.getMachineType());
        assertEquals(RUBY, recipe.getOutputKey());
        assertEquals(4, recipe.getOutputCount());
        assertEquals(
            5,
            recipe.getIngredients()
                .size());
        assertEquals(
            1,
            recipe.getIngredients()
                .get(0)
                .getAccepted()
                .size());
        assertTrue(
            recipe.getIngredients()
                .get(4)
                .matches(LogicTestSupport.stack(LogicTestSupport.PLANKS_TEST, 1, 0)));
        assertTrue(
            recipe.getTools()
                .isEmpty());
        // category missing from the network
        assertNull(LogicRoute.ownRecipe(own, Collections.emptySet()));
        assertEquals(
            "minecraft:furnace",
            LogicRoute.firstUnrunnable(new TestSource(), Collections.emptySet(), Collections.singletonList(own)));
        // forbidden categories and invalid counts
        LogicPlan.RouteEntry forbidden = new LogicPlan.RouteEntry(
            key(RUBY),
            null,
            "minecraft:crafting",
            1,
            Collections.singletonList(key(GEM)),
            Collections.singletonList(Integer.valueOf(1)));
        assertNull(LogicRoute.ownRecipe(forbidden, Collections.singleton("minecraft:crafting")));
        LogicPlan.RouteEntry noInputs = new LogicPlan.RouteEntry(
            key(RUBY),
            null,
            "minecraft:furnace",
            1,
            Collections.<LogicItemKey>emptyList(),
            Collections.<Integer>emptyList());
        assertNull(LogicRoute.ownRecipe(noInputs, Collections.singleton("minecraft:furnace")));
        assertNotNull(
            LogicRoute.ownRecipe(
                new LogicPlan.RouteEntry(
                    key(RUBY),
                    null,
                    "minecraft:furnace",
                    1,
                    Collections.singletonList(key(GEM)),
                    Collections.singletonList(Integer.valueOf(1))),
                Collections.singleton("minecraft:furnace")));
    }

    @Test
    void routeSourcePlansWithForcedRecipeAndBlocksAlternative() {
        CraftRecipe chosen = CraftRecipe.of(
            LogicTestSupport.stack(LogicTestSupport.RUBY, 1),
            Collections.singletonList(Ingredient.of(LogicTestSupport.stack(LogicTestSupport.EMERALD_TEST, 1))),
            "test:chosen");
        CraftRecipe other = CraftRecipe.of(
            LogicTestSupport.stack(LogicTestSupport.RUBY, 1),
            Collections.singletonList(Ingredient.of(LogicTestSupport.stack(LogicTestSupport.PLANKS_TEST, 1))),
            "test:other");
        TestSource base = new TestSource();
        base.add(chosen);
        base.add(other);
        LogicPlan.RouteEntry entry = new LogicPlan.RouteEntry(key(RUBY), "test:chosen", null, 0, null, null);
        RecipeSource route = LogicRoute
            .source(base, Collections.singleton("minecraft:crafting"), Collections.singletonList(entry));
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(GEM, Long.valueOf(5L));
        stock.put(PLANKS, Long.valueOf(5L));
        CraftPlan plan = CraftPlanner.plan(
            LogicTestSupport.stack(LogicTestSupport.RUBY, 1),
            1,
            stock,
            route,
            FluidStore.empty(),
            io.github.miguelsilvaporto.sccport.craft.FluidOption.AUTO);
        assertTrue(plan.isPossible(), plan.getProblemMessage());
        assertEquals(
            1,
            plan.getSteps()
                .size());
        CraftStep step = plan.getSteps()
            .get(0);
        assertSame(chosen, step.getRecipe());
        assertEquals(
            Long.valueOf(1L),
            plan.getItemsTaken()
                .get(GEM));
        assertFalse(
            plan.getItemsTaken()
                .containsKey(PLANKS));
        // without the chosen ingredient the route cannot use the other recipe
        Map<ItemKey, Long> noGem = new LinkedHashMap<ItemKey, Long>();
        noGem.put(PLANKS, Long.valueOf(5L));
        CraftPlan blocked = CraftPlanner.plan(
            LogicTestSupport.stack(LogicTestSupport.RUBY, 1),
            1,
            noGem,
            route,
            FluidStore.empty(),
            io.github.miguelsilvaporto.sccport.craft.FluidOption.AUTO);
        assertFalse(blocked.isPossible());
        assertEquals(
            Long.valueOf(1L),
            blocked.getMissingItems()
                .get(GEM));
        // the base source can still use the other recipe
        CraftPlan free = CraftPlanner.plan(
            LogicTestSupport.stack(LogicTestSupport.RUBY, 1),
            1,
            noGem,
            base,
            FluidStore.empty(),
            io.github.miguelsilvaporto.sccport.craft.FluidOption.AUTO);
        assertTrue(free.isPossible());
        assertSame(
            other,
            free.getSteps()
                .get(0)
                .getRecipe());
    }

    @Test
    void ownRouteIsPlannableAsMachineStep() {
        LogicPlan.RouteEntry own = new LogicPlan.RouteEntry(
            key(RUBY),
            null,
            "minecraft:furnace",
            2,
            Collections.singletonList(key(GEM)),
            Collections.singletonList(Integer.valueOf(3)));
        RecipeSource route = LogicRoute
            .source(new TestSource(), Collections.singleton("minecraft:furnace"), Collections.singletonList(own));
        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        stock.put(GEM, Long.valueOf(3L));
        CraftPlan plan = CraftPlanner.plan(
            LogicTestSupport.stack(LogicTestSupport.RUBY, 2),
            1,
            stock,
            route,
            FluidStore.empty(),
            io.github.miguelsilvaporto.sccport.craft.FluidOption.AUTO);
        assertTrue(plan.isPossible(), plan.getProblemMessage());
        assertEquals(
            1,
            plan.getSteps()
                .size());
        CraftRecipe recipe = plan.getSteps()
            .get(0)
            .getRecipe();
        assertTrue(recipe.isMachineRecipe());
        assertEquals("minecraft:furnace", recipe.getMachineType());
        assertEquals(2, recipe.getOutputCount());
        assertEquals(
            3,
            recipe.getIngredients()
                .size());
    }
}
