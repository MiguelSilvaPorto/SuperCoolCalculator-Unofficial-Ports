package io.github.miguelsilvaporto.sccport.processing;

import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.fluidStack;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.item;
import static io.github.miguelsilvaporto.sccport.processing.ProcessingTestSupport.stack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidContainerItem;

import org.junit.jupiter.api.Test;

class CustomRecipeFluidsTest {

    @Test
    void fluidTankItemsAndFluidDisplaysResolveToFluidStacks() {
        Fluid fluid = new Fluid("scc_custom_tank_fluid");
        FluidNames.nameOf(fluid);
        TankItem tank = new TankItem(fluid);
        ItemStack stack = new ItemStack(tank, 1, 0);
        FluidStack resolved = CustomRecipeFluids.resolve(stack);
        assertNotNull(resolved);
        assertEquals(fluid, resolved.getFluid());
        assertEquals(750, resolved.amount);

        Item plain = item("custom_plain");
        assertNull(CustomRecipeFluids.resolve(stack(plain, 1)));

        // A recipe that asks for the filled tank or bucket needs that item, not its fluid.
        Item display = new gregtech.common.items.ItemFluidDisplay();
        Fluid shown = new Fluid("scc_custom_display_" + System.nanoTime());
        gregtech.api.util.GTUtility.shown = fluidStack(shown, 144);
        ItemStack icon = new ItemStack(display, 1, 0);
        List<ItemStack> mixed = Arrays.asList(stack(plain, 1), stack, icon, stack(plain, 2));
        CustomRecipeFluids.Split split = CustomRecipeFluids.split(mixed);
        assertEquals(3, split.items.size());
        assertTrue(
            split.items.get(1)
                .getItem() == tank);
        assertEquals(1, split.fluids.size());
        assertEquals(144, split.fluids.get(0).amount);
        assertEquals(
            shown,
            split.fluids.get(0)
                .getFluid());
        assertTrue(
            split.items.get(0)
                .getItem() == plain);
    }

    /** What the window sends has to come back the same on the server. */
    @Test
    void fluidsThatARecipeGivesAreSentAndSaved() {
        Fluid fluid = new Fluid("scc_custom_given_fluid");
        FluidNames.nameOf(fluid);
        gregtech.api.util.GTUtility.shown = fluidStack(fluid, 144);
        ItemStack icon = new ItemStack(new gregtech.common.items.ItemFluidDisplay(), 1, 0);
        Item in = item("custom_given_in");
        Item out = item("custom_given_out");
        CustomRecipeDraft draft = new CustomRecipeDraft();
        draft.applyViewer(Arrays.asList(icon, stack(out, 2)), Arrays.asList(stack(in, 1)));
        TaughtRecipe saved = CustomRecipeValidator
            .sanitize(draft.toTag("x", "m"), io.github.miguelsilvaporto.sccport.tier.SccTier.BASIC, 0, "m");
        assertNotNull(saved);
        assertEquals(ProcessingTestSupport.key(out), saved.output(), "an icon is no result");
        assertEquals(
            1,
            saved.fluidOutputs()
                .size());
        assertEquals(
            144,
            saved.fluidOutputs()
                .get(0)
                .amount());
        TaughtRecipe loaded = RecipeNbt.readRecipe(RecipeNbt.writeRecipe(saved));
        assertEquals(
            144,
            loaded.fluidOutputs()
                .get(0)
                .amount());
        CustomRecipeDraft again = new CustomRecipeDraft();
        again.load(loaded);
        assertEquals(
            1,
            again.fluidOutputs()
                .size(),
            "opening and saving it again keeps them");
    }

    private static final class TankItem extends Item implements IFluidContainerItem {

        private final Fluid fluid;

        TankItem(Fluid fluid) {
            this.fluid = fluid;
            setMaxStackSize(1);
        }

        @Override
        public FluidStack getFluid(ItemStack container) {
            return fluidStack(fluid, 750);
        }

        @Override
        public int getCapacity(ItemStack container) {
            return 750;
        }

        @Override
        public int fill(ItemStack container, FluidStack resource, boolean doFill) {
            return 0;
        }

        @Override
        public FluidStack drain(ItemStack container, int maxDrain, boolean doDrain) {
            return maxDrain <= 0 ? null : fluidStack(fluid, Math.min(maxDrain, 750));
        }
    }
}
