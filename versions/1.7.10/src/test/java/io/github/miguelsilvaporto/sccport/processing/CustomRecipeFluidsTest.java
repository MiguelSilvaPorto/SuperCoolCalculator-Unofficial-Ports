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

        List<ItemStack> mixed = Arrays.asList(stack(plain, 1), stack, stack(plain, 2));
        CustomRecipeFluids.Split split = CustomRecipeFluids.split(mixed);
        assertEquals(2, split.items.size());
        assertEquals(1, split.fluids.size());
        assertEquals(750, split.fluids.get(0).amount);
        assertEquals(
            fluid,
            split.fluids.get(0)
                .getFluid());
        assertTrue(
            split.items.get(0)
                .getItem() == plain);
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
