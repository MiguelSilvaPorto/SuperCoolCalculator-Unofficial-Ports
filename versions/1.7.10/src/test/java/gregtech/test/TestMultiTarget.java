package gregtech.test;

import net.minecraftforge.fluids.FluidStack;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.processing.GregTechMultiTarget;

/** Test adapter that builds FluidStacks without requiring a registered Fluid. */
public final class TestMultiTarget extends GregTechMultiTarget {

    private TestMultiTarget(Object tile, Object meta, String id, String machineType, Object recipeMap) {
        super(tile, meta, id, machineType, recipeMap);
    }

    public static TestMultiTarget wrap(FakeMultiTile tile, String id) {
        return new TestMultiTarget(tile, tile.meta, id, "gregtech:gt.recipe.chemical_reactor", tile.map);
    }

    @Override
    protected FluidStack fluidStack(FluidKey key, int amount) {
        return FakeMultiTile.testFluidStack(key.getFluid(), amount);
    }
}
