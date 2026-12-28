package io.github.miguelsilvaporto.sccport.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.Test;

import gregtech.api.util.GTUtility;
import gregtech.common.items.ItemFluidDisplay;
import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.processing.CustomRecipeDraft;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** What the "+" button of NEI writes into an own recipe. */
class NeiCustomRecipeAdapterTest {

    /** Like GTNEIDefaultHandler: no result, everything the machine gives is among the other stacks. */
    public static final class GregTechPage {

        final List<Object> in;
        final List<Object> out;

        GregTechPage(List<Object> in, List<Object> out) {
            this.in = in;
            this.out = out;
        }

        public List<Object> getIngredientStacks(int index) {
            return in;
        }

        public Object getResultStack(int index) {
            return null;
        }

        public List<Object> getOtherStacks(int index) {
            return out;
        }
    }

    @Test
    void fluidIconsOfAGregTechPageBecomeFluidsOnBothSides() {
        Item cell = new Item();
        Item dust = new Item();
        Item ash = new Item();
        ItemStack icon = new ItemStack(new ItemFluidDisplay(), 1, 0);
        Fluid fluid = new Fluid("scc_nei_page_fluid");
        GTUtility.shown = FluidKey.of(fluid, null) == null ? null
            : io.github.miguelsilvaporto.sccport.processing.TestFluidStacks.of(fluid, 250);
        CustomRecipeDraft draft = new CustomRecipeDraft();
        assertTrue(
            NeiCustomRecipeAdapter.fill(
                draft,
                new GregTechPage(
                    Arrays.<Object>asList(new ItemStack(cell, 2), icon),
                    Arrays.<Object>asList(new ItemStack(dust, 3), icon, new ItemStack(ash, 1))),
                0));
        assertEquals(ItemKey.of(new ItemStack(cell, 1)), draft.ingredient(0));
        assertNull(draft.ingredient(1), "neither the icon nor a second output is an ingredient");
        assertEquals(250, draft.fluidAmount(0));
        assertEquals(ItemKey.of(new ItemStack(dust, 1)), draft.mainItem());
        assertEquals(3, draft.mainCount());
        assertEquals(ItemKey.of(new ItemStack(ash, 1)), draft.byproductItem(0));
        assertEquals(
            1,
            draft.fluidOutputs()
                .size());
        assertEquals(
            250,
            draft.toRecipe("r", "m")
                .fluidOutputs()
                .get(0)
                .amount(),
            "the machine's tank is emptied, or it would block the next run");
    }
}
