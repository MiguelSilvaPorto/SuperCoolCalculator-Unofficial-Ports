package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.key;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.tool;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftPlan;
import io.github.miguelsilvaporto.sccport.craft.CraftPlanner;
import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Orders see AE2 Inscriber recipes and its presses as kept tools. */
class Ae2InscriberOrderTest {

    @Test
    void networkMachinesSourceAddsInscriberRecipesOnlyWhenInscriberIsPresent() {
        Item press = tool("inscriber_press");
        Item silicon = item("inscriber_silicon");
        Item printed = item("inscriber_printed");
        TaughtRecipe recipe = new TaughtRecipe(
            "ae2:0",
            Ae2InscriberTarget.MACHINE_TYPE,
            key(printed),
            1,
            Arrays.asList(
                new RecipeIngredient(key(silicon), 1, false),
                RecipeIngredient.tool(key(press))));

        NetworkMachines.Info info = new NetworkMachines.Info();
        info.addMachineType(Ae2InscriberTarget.MACHINE_TYPE);
        info.addMachineType("gregtech:gt.recipe.macerator");
        RecipeSource source = info.source(RecipeSource.empty(), Collections.singletonList(recipe));
        List<CraftRecipe> found = source.recipesFor(key(printed));
        assertEquals(1, found.size(), "the Inscriber recipe is visible to orders");
        CraftRecipe converted = found.get(0);
        assertTrue(converted.isMachineRecipe());
        assertEquals(Ae2InscriberTarget.MACHINE_TYPE, converted.getMachineType());
        assertEquals(
            1,
            converted.getTools()
                .size());
        assertTrue(
            converted.getTools()
                .get(0)
                .matches(stack(press, 1)));

        // Without an Inscriber in the network, its recipes stay out.
        NetworkMachines.Info furnaceOnly = new NetworkMachines.Info();
        furnaceOnly.addMachineType("minecraft:furnace");
        assertTrue(
            furnaceOnly.source(RecipeSource.empty(), Collections.singletonList(recipe))
                .recipesFor(key(printed))
                .isEmpty());
    }

    @Test
    void inscriberRecipePlansWithPressAndMachineHeldPressNeedsNoCopy() {
        Item press = tool("order_press");
        Item silicon = item("order_silicon");
        Item printed = item("order_printed");
        TaughtRecipe recipe = new TaughtRecipe(
            "ae2:press",
            Ae2InscriberTarget.MACHINE_TYPE,
            key(printed),
            1,
            Arrays.asList(
                new RecipeIngredient(key(silicon), 1, false),
                RecipeIngredient.tool(key(press))));
        NetworkMachines.Info info = new NetworkMachines.Info();
        info.addMachineType(Ae2InscriberTarget.MACHINE_TYPE);
        RecipeSource source = info.source(RecipeSource.empty(), Collections.singletonList(recipe));

        Map<ItemKey, Long> withPress = new LinkedHashMap<ItemKey, Long>();
        withPress.put(key(silicon), 1L);
        withPress.put(key(press), 1L);
        CraftPlan plan = CraftPlanner.plan(
            stack(printed, 1),
            1L,
            withPress,
            source,
            FluidStore.empty(),
            FluidOption.AUTO);
        assertTrue(plan.isPossible(), "missing=" + plan.getMissingItems());
        assertEquals(
            1L,
            plan.getItemsTaken()
                .get(key(silicon))
                .longValue());
        assertFalse(
            plan.getItemsTaken()
                .containsKey(key(press)),
            "the press is a kept tool");
        assertEquals(
            1,
            plan.getSteps()
                .size());

        Map<ItemKey, Long> noPress = new LinkedHashMap<ItemKey, Long>();
        noPress.put(key(silicon), 1L);
        CraftPlan missing = CraftPlanner.plan(
            stack(printed, 1),
            1L,
            noPress,
            source,
            FluidStore.empty(),
            FluidOption.AUTO);
        assertFalse(missing.isPossible());
        assertTrue(
            missing.getMissingItems()
                .containsKey(key(press)));
        CraftPlan held = CraftPlanner.plan(
            stack(printed, 1),
            1L,
            noPress,
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey>emptyList(),
            Collections.<ItemKey, Long>emptyMap(),
            Collections.singleton(key(press)));
        assertTrue(held.isPossible(), "a press already inside the Inscriber satisfies the recipe");
        assertTrue(
            held.getMissingItems()
                .isEmpty());
    }
}
