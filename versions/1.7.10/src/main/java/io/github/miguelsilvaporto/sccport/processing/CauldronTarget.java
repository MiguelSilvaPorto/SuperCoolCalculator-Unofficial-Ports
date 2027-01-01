package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** A cauldron as a machine: it washes crushed ores and impure dusts of GregTech. */
final class CauldronTarget extends InventoryMachineTarget {

    static final String TYPE = "minecraft:cauldron";
    /** GregTech's own list for it, which is shown in the recipe viewer. */
    private static final String GREGTECH_LIST = "gregtech:gt.recipe.cauldron";

    private final CauldronWash wash;

    CauldronTarget(final CauldronWash wash, String id) {
        super(wash, id, TYPE, wash, new int[] { CauldronWash.INPUT }, new int[0], new int[] { CauldronWash.OUTPUT });
        this.wash = wash;
        running(wash::isWashing);
    }

    @Override
    protected boolean acceptsInput(int slot, ItemKey key, int count) {
        return CauldronWash.washed(key.toStack(1), MachineRecipeCatalog.taughtRecipesFor(TYPE)) != null;
    }

    @Override
    public int estimatedTicks(TaughtRecipe recipe) {
        return 20;
    }

    @Override
    public String stallReason(TaughtRecipe recipe) {
        return wash.isDry() ? "scc_processing.state.cauldron_dry" : null;
    }

    static List<TaughtRecipe> recipes() {
        Object map = MachineRecipeCatalog.gregTechMaps()
            .get(GREGTECH_LIST);
        return map == null ? Collections.<TaughtRecipe>emptyList() : perPiece(GregTechRecipes.recipes(map, true));
    }

    /**
     * GregTech lists a whole stack for one level of water, but any smaller amount is washed as well. So the planner
     * gets the recipe for one piece; the water belongs to the filling and is not part of it.
     */
    static List<TaughtRecipe> perPiece(List<TaughtRecipe> listed) {
        List<TaughtRecipe> result = new ArrayList<TaughtRecipe>();
        for (TaughtRecipe recipe : listed) {
            if (recipe == null || recipe.output() == null
                || recipe.ingredients()
                    .size() != 1) {
                continue;
            }
            RecipeIngredient dirty = recipe.ingredients()
                .get(0);
            if (dirty.isTool() || dirty.count() != recipe.outputCount()) {
                continue;
            }
            result.add(
                new TaughtRecipe(
                    "cauldron:" + recipe.id(),
                    TYPE,
                    recipe.output(),
                    1,
                    Collections.singletonList(RecipeIngredient.of(dirty.item(), 1))));
        }
        return result;
    }
}
