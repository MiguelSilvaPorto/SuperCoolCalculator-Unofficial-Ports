/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Result of reading one recipe list: accepted compact models plus exact list statistics.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Models accepted from one list and the exact counts of every raw recipe in it. */
public final class MachineRecipeReadResult {

    private final List<MachineRecipe> models;
    private final MachineRecipeStats.ListStats stats;

    public MachineRecipeReadResult(List<MachineRecipe> models, MachineRecipeStats.ListStats stats) {
        this.models = models == null ? Collections.<MachineRecipe>emptyList()
            : Collections.unmodifiableList(new ArrayList<MachineRecipe>(models));
        this.stats = stats;
    }

    public List<MachineRecipe> models() {
        return models;
    }

    public MachineRecipeStats.ListStats stats() {
        return stats;
    }
}
