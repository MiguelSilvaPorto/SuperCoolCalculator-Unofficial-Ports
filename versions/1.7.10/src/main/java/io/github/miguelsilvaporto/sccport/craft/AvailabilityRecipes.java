package io.github.miguelsilvaporto.sccport.craft;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.item.ItemStack;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Recipe graph used by the availability pass: the base crafting index (built once per recipe
 * cache) plus the small per-network machine recipe index (taught, furnace, AE2, GregTech).
 * Indexes are consulted in the same order as {@link RecipeSource#recipesFor}:
 * {@code MachineRecipeSource} returns base recipes before machine recipes.
 */
public final class AvailabilityRecipes {

    private final List<AvailabilityIndex> parts;
    private final List<FluidKey> fluidKeys;
    private final RecipeSource source;
    private final AvailabilityChecker.Cache passCache = new AvailabilityChecker.Cache();

    private AvailabilityRecipes(List<AvailabilityIndex> parts, RecipeGraph graph) {
        this.parts = Collections.unmodifiableList(new ArrayList<AvailabilityIndex>(parts));
        LinkedHashSet<FluidKey> fluids = new LinkedHashSet<FluidKey>();
        for (AvailabilityIndex part : parts) {
            fluids.addAll(part.fluidKeys());
        }
        this.fluidKeys = Collections.unmodifiableList(new ArrayList<FluidKey>(fluids));
        this.source = graph == null ? new IndexRecipeSource(this) : new GraphRecipeSource(this, graph);
    }

    public static AvailabilityRecipes of(AvailabilityIndex base) {
        return new AvailabilityRecipes(
            Collections.singletonList(base == null ? AvailabilityIndex.empty() : base),
            null);
    }

    public static AvailabilityRecipes of(AvailabilityIndex base, AvailabilityIndex extra) {
        return of(base, extra, null);
    }

    /**
     * With the finished graph of exactly these recipes, as orders use it. Without one the planner has to collect the
     * recipes around every single item again, which takes seconds each in a large pack.
     */
    public static AvailabilityRecipes of(AvailabilityIndex base, AvailabilityIndex extra, RecipeGraph graph) {
        List<AvailabilityIndex> list = new ArrayList<AvailabilityIndex>(2);
        if (base != null && !base.isEmpty()) {
            list.add(base);
        }
        if (extra != null && !extra.isEmpty()) {
            list.add(extra);
        }
        if (list.isEmpty()) {
            list.add(AvailabilityIndex.empty());
        }
        return new AvailabilityRecipes(list, graph);
    }

    public static AvailabilityRecipes of(RecipeSource source) {
        return of(AvailabilityIndex.of(source));
    }

    List<AvailabilityIndex> parts() {
        return parts;
    }

    /** Recipe source view of the combined index, used by the shared planner search rules. */
    RecipeSource recipeSource() {
        return source;
    }

    /** All fluid keys referenced by this graph, used to validate a pass cache. */
    List<FluidKey> fluidKeys() {
        return fluidKeys;
    }

    /** Default snapshot-validated verdict cache for repeated passes over this graph. */
    AvailabilityChecker.Cache passCache() {
        return passCache;
    }

    public boolean isEmpty() {
        for (AvailabilityIndex part : parts) {
            if (!part.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    public int recipeCount() {
        int count = 0;
        for (AvailabilityIndex part : parts) {
            count += part.recipeCount();
        }
        return count;
    }

    public Set<ItemKey> outputKeys() {
        Set<ItemKey> keys = new LinkedHashSet<ItemKey>();
        for (AvailabilityIndex part : parts) {
            for (AvailabilityIndex.RecipeNode node : part.nodes()) {
                if (node.output != null) {
                    keys.add(node.output);
                }
            }
        }
        return Collections.unmodifiableSet(keys);
    }

    /**
     * Exposes the already built index through {@link RecipeSource} so the availability check
     * runs the planner's own search rules without rebuilding recipe data or touching the live
     * source during a pass. Part order is the same as {@link #recipesFor} used to be: base
     * crafting recipes first, then network machine recipes.
     */
    private static class IndexRecipeSource implements RecipeSource {

        private final AvailabilityRecipes graph;

        IndexRecipeSource(AvailabilityRecipes graph) {
            this.graph = graph;
        }

        @Override
        public List<CraftRecipe> recipesFor(ItemKey output) {
            List<CraftRecipe> result = new ArrayList<CraftRecipe>(2);
            for (int p = 0; p < graph.parts.size(); p++) {
                for (AvailabilityIndex.RecipeNode node : graph.parts.get(p)
                    .recipesFor(output)) {
                    result.add(node.recipe);
                }
            }
            return result.isEmpty() ? Collections.<CraftRecipe>emptyList() : result;
        }

        @Override
        public List<CraftRecipe> recipesMatchingOutput(ItemStack pattern) {
            List<CraftRecipe> result = new ArrayList<CraftRecipe>(2);
            for (int p = 0; p < graph.parts.size(); p++) {
                for (AvailabilityIndex.RecipeNode node : graph.parts.get(p)
                    .recipesMatchingOutput(pattern)) {
                    result.add(node.recipe);
                }
            }
            return result.isEmpty() ? Collections.<CraftRecipe>emptyList() : result;
        }

        @Override
        public boolean isReady() {
            return true;
        }
    }

    /** The same recipes with their graph at hand. */
    private static final class GraphRecipeSource extends IndexRecipeSource implements ReachabilitySource {

        private final RecipeGraph recipeGraph;

        GraphRecipeSource(AvailabilityRecipes recipes, RecipeGraph recipeGraph) {
            super(recipes);
            this.recipeGraph = recipeGraph;
        }

        @Override
        public RecipeGraph recipeGraph() {
            return recipeGraph;
        }
    }
}
