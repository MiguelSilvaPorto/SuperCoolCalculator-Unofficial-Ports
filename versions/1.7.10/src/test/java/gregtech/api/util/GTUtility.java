package gregtech.api.util;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

/** Test stand-in: the real class needs a started game. Reads the one icon a test shows. */
public final class GTUtility {

    public static FluidStack shown;

    private GTUtility() {}

    public static FluidStack getFluidFromDisplayStack(ItemStack stack) {
        return shown;
    }
}
