package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Collections;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.FluidOption;
import io.github.miguelsilvaporto.sccport.craft.FluidStore;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.craft.MissingReason;
import io.github.miguelsilvaporto.sccport.craft.PlanEnvironment;
import io.github.miguelsilvaporto.sccport.craft.RecipeChoices;
import io.github.miguelsilvaporto.sccport.craft.RecipeSource;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class MissingReasonTest {

    @Test
    void everyMissingThingSaysWhy() {
        final Item plate = new Item();
        final Item ingot = new Item();
        final CraftRecipe recipe = CraftRecipe
            .of(new ItemStack(plate, 1), Ingredient.of(new ItemStack[] { new ItemStack(ingot, 1) }));
        RecipeSource source = new RecipeSource() {

            @Override
            public List<CraftRecipe> recipesFor(ItemKey output) {
                return output.getItem() == plate ? Collections.singletonList(recipe)
                    : Collections.<CraftRecipe>emptyList();
            }

            @Override
            public String whyMissing(ItemKey key) {
                return key.getItem() == ingot ? MissingReason.MACHINE + "minecraft:furnace"
                    : RecipeSource.super.whyMissing(key);
            }
        };
        OrderPlanData answer = OrderPlanning.planAnswer(
            1,
            new ItemStack(plate, 1),
            1,
            Collections.<ItemKey, Long>emptyMap(),
            source,
            FluidStore.empty(),
            FluidOption.AUTO,
            Collections.<ItemKey, Long>emptyMap(),
            Collections.<ItemKey>emptySet(),
            Collections.<String>emptySet(),
            RecipeChoices.NONE,
            PlanEnvironment.DEFAULT,
            null,
            null,
            null);
        assertEquals(
            1,
            answer.getMissingItems()
                .size());
        String why = answer.getMissingItems()
            .get(0)
            .getWhy();
        assertEquals("minecraft:furnace", MissingReason.machineOf(why));
        assertEquals(MissingReason.RAW, source.whyMissing(ItemKey.of(new ItemStack(new Item(), 1))));
        assertEquals(MissingReason.NO_SOURCE, source.whyMissing(ItemKey.of(new ItemStack(plate, 1))));
        assertNull(MissingReason.machineOf(MissingReason.RAW));
    }
}
