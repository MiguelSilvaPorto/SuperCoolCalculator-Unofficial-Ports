package gregtech.test;

import net.minecraftforge.fluids.FluidStack;

import java.util.List;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.processing.GregTechMultiTarget;
import io.github.miguelsilvaporto.sccport.processing.TaughtRecipe;

/** Test adapter that builds FluidStacks without requiring a registered Fluid. */
public class TestMultiTarget extends GregTechMultiTarget {

    /** When non-null, stands in for the data stick or data access hatch recipe list. */
    public List<TaughtRecipe> heldRecipes;

    /** Optional fault-injection hook run after a plan succeeds and before placement starts. */
    public Runnable afterPlan;

    private TestMultiTarget(Object tile, Object meta, String id, String machineType, Object recipeMap) {
        super(tile, meta, id, machineType, recipeMap);
    }

    public static TestMultiTarget wrap(FakeMultiTile tile, String id) {
        return new TestMultiTarget(tile, tile.meta, id, "gregtech:gt.recipe.chemical_reactor", tile.map);
    }

    public static TestMultiTarget wrap(FakeMultiTile tile, String id, String machineType, Object recipeMap) {
        return new TestMultiTarget(tile, tile.meta, id, machineType, recipeMap);
    }

    public static TestMultiTarget wrapPart(FakeMultiTile.FakePartTile tile, String id, String machineType,
        Object recipeMap) {
        return new TestMultiTarget(tile, tile.meta, id, machineType, recipeMap);
    }

    @Override
    protected FluidStack fluidStack(FluidKey key, int amount) {
        return FakeMultiTile.testFluidStack(key.getFluid(), amount);
    }

    @Override
    protected List<TaughtRecipe> heldSequenceRecipes() {
        if (heldRecipes != null) {
            return heldRecipes;
        }
        return super.heldSequenceRecipes();
    }

    @Override
    public io.github.miguelsilvaporto.sccport.processing.StructuredTarget.RoundPlan planStructured(
        TaughtRecipe recipe, int requestedRuns, boolean ghostCircuit,
        java.util.Set<io.github.miguelsilvaporto.sccport.storage.ItemKey> requiredTools) {
        io.github.miguelsilvaporto.sccport.processing.StructuredTarget.RoundPlan plan = super.planStructured(
            recipe,
            requestedRuns,
            ghostCircuit,
            requiredTools);
        if (afterPlan != null) {
            afterPlan.run();
        }
        return plan;
    }
}
