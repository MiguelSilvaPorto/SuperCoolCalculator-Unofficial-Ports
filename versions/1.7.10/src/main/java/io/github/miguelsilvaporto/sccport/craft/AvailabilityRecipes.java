package io.github.miguelsilvaporto.sccport.craft;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Recipe graph used by the availability pass: the base crafting index (built once per recipe
 * cache) plus the small per-network machine recipe index (taught, furnace, AE2, GregTech).
 * Indexes are consulted in the same order as {@link RecipeSource#recipesFor}:
 * {@code MachineRecipeSource} returns base recipes before machine recipes.
 */
public final class AvailabilityRecipes {

    private final List<AvailabilityIndex> parts;

    private AvailabilityRecipes(List<AvailabilityIndex> parts) {
        this.parts = Collections.unmodifiableList(new ArrayList<AvailabilityIndex>(parts));
    }

    public static AvailabilityRecipes of(AvailabilityIndex base) {
        return new AvailabilityRecipes(Collections.singletonList(base == null ? AvailabilityIndex.empty() : base));
    }

    public static AvailabilityRecipes of(AvailabilityIndex base, AvailabilityIndex extra) {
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
        return new AvailabilityRecipes(list);
    }

    public static AvailabilityRecipes of(RecipeSource source) {
        return of(AvailabilityIndex.of(source));
    }

    List<AvailabilityIndex> parts() {
        return parts;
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
}
