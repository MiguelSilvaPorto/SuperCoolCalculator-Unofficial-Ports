/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Exact accounting of every recipe list that is read: each raw recipe ends up in exactly one
 * accepted or refused bucket, while hidden and multi-output details are counted on top.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Immutable per-list and aggregate counts for machine recipes. */
public final class MachineRecipeStats {

    /** Why a raw recipe could not become a planner target or a fluid/chance display model. */
    public enum Refusal {
        FAKE,
        DISABLED,
        NO_INPUT,
        NO_OUTPUT,
        INPUT_CHANCE,
        SPECIAL_REQUIREMENT,
        FLUID_AMOUNT,
        ALTERNATIVE_LIMIT,
        MALFORMED
    }

    /** Immutable counts of one recipe list. */
    public static final class ListStats {

        private final String list;
        private final long raw;
        private final long itemRecipes;
        private final long itemTargets;
        private final long fluidOnly;
        private final long fluidChanceOnly;
        private final long chanceOnly;
        private final long hidden;
        private final long multiOutput;
        private final long alternatives;
        private final long fluidOutputRecipes;
        private final long chanceOutputRecipes;
        private final long[] refused;
        private final long assemblyLineRecipes;
        private final long assemblyLineSupported;

        private ListStats(Builder builder) {
            this.list = builder.list;
            this.raw = builder.raw;
            this.itemRecipes = builder.itemRecipes;
            this.itemTargets = builder.itemTargets;
            this.fluidOnly = builder.fluidOnly;
            this.fluidChanceOnly = builder.fluidChanceOnly;
            this.chanceOnly = builder.chanceOnly;
            this.hidden = builder.hidden;
            this.multiOutput = builder.multiOutput;
            this.alternatives = builder.alternatives;
            this.fluidOutputRecipes = builder.fluidOutputRecipes;
            this.chanceOutputRecipes = builder.chanceOutputRecipes;
            this.refused = builder.refused.clone();
            this.assemblyLineRecipes = builder.assemblyLineRecipes;
            this.assemblyLineSupported = builder.assemblyLineSupported;
        }

        public String list() {
            return list;
        }

        public long raw() {
            return raw;
        }

        /** Recipes that produced at least one guaranteed item target (hidden real recipes included). */
        public long itemRecipes() {
            return itemRecipes;
        }

        /** Having several guaranteed outputs makes one item target per distinct output item. */
        public long itemTargets() {
            return itemTargets;
        }

        public long fluidOnly() {
            return fluidOnly;
        }

        public long fluidChanceOnly() {
            return fluidChanceOnly;
        }

        public long chanceOnly() {
            return chanceOnly;
        }

        public long hidden() {
            return hidden;
        }

        public long multiOutput() {
            return multiOutput;
        }

        public long alternatives() {
            return alternatives;
        }

        public long fluidOutputRecipes() {
            return fluidOutputRecipes;
        }

        public long chanceOutputRecipes() {
            return chanceOutputRecipes;
        }

        public long refused(Refusal reason) {
            return reason == null ? 0L : refused[reason.ordinal()];
        }

        public long refusedTotal() {
            long total = 0L;
            for (long value : refused) {
                total += value;
            }
            return total;
        }

        public long acceptedTotal() {
            return itemRecipes + fluidOnly + chanceOnly;
        }

        public long assemblyLineRecipes() {
            return assemblyLineRecipes;
        }

        public long assemblyLineSupported() {
            return assemblyLineSupported;
        }

        /** Health check used by tests and status: every raw recipe is in one bucket. */
        public boolean balanced() {
            return raw == acceptedTotal() + refusedTotal();
        }

        public String summary() {
            StringBuilder builder = new StringBuilder();
            builder.append("list=")
                .append(list)
                .append(" raw=")
                .append(raw)
                .append(" item=")
                .append(itemRecipes)
                .append(" targets=")
                .append(itemTargets)
                .append(" hidden=")
                .append(hidden)
                .append(" fluid=")
                .append(fluidOnly)
                .append(" fluid_chance=")
                .append(fluidChanceOnly)
                .append(" chance_only=")
                .append(chanceOnly)
                .append(" multi=")
                .append(multiOutput)
                .append(" alternatives=")
                .append(alternatives)
                .append(" fluid_out=")
                .append(fluidOutputRecipes)
                .append(" chance_out=")
                .append(chanceOutputRecipes)
                .append(" left_out=")
                .append(refusedTotal())
                .append(" [");
            boolean first = true;
            for (Refusal reason : Refusal.values()) {
                if (!first) {
                    builder.append(", ");
                }
                first = false;
                builder.append(
                    reason.name()
                        .toLowerCase())
                    .append('=')
                    .append(refused[reason.ordinal()]);
            }
            builder.append("]");
            if (assemblyLineRecipes > 0L || assemblyLineSupported > 0L) {
                builder.append(" assembly_line=")
                    .append(assemblyLineRecipes)
                    .append(" assembly_supported=")
                    .append(assemblyLineSupported);
            }
            return builder.toString();
        }
    }

    /** Mutable list accumulator used by readers on a worker thread. */
    public static final class Builder {

        private final String list;
        private long raw;
        private long itemRecipes;
        private long itemTargets;
        private long fluidOnly;
        private long fluidChanceOnly;
        private long chanceOnly;
        private long hidden;
        private long multiOutput;
        private long alternatives;
        private long fluidOutputRecipes;
        private long chanceOutputRecipes;
        private final long[] refused = new long[Refusal.values().length];
        private long assemblyLineRecipes;
        private long assemblyLineSupported;

        public Builder(String list) {
            this.list = list == null || list.isEmpty() ? "unknown" : list;
        }

        public void addHidden() {
            hidden++;
        }

        public void refused(Refusal reason) {
            raw++;
            if (reason == null) {
                reason = Refusal.MALFORMED;
            }
            refused[reason.ordinal()]++;
        }

        public void acceptedItem(int targets, boolean multi, boolean alternativesUsed, boolean hasFluidOutputs,
            boolean hasChanceOutputs, boolean hiddenRecipe) {
            raw++;
            itemRecipes++;
            itemTargets += Math.max(1, targets);
            if (multi) {
                multiOutput++;
            }
            if (alternativesUsed) {
                alternatives++;
            }
            if (hasFluidOutputs) {
                fluidOutputRecipes++;
            }
            if (hasChanceOutputs) {
                chanceOutputRecipes++;
            }
            if (hiddenRecipe) {
                hidden++;
            }
        }

        public void acceptedFluidOnly(boolean chanceOnlyFluid, boolean alternativesUsed, boolean hasChanceOutputs,
            boolean hiddenRecipe) {
            raw++;
            fluidOnly++;
            if (chanceOnlyFluid) {
                fluidChanceOnly++;
            }
            if (alternativesUsed) {
                alternatives++;
            }
            if (hasChanceOutputs) {
                chanceOutputRecipes++;
            }
            if (hiddenRecipe) {
                hidden++;
            }
        }

        public void acceptedChanceOnly(boolean alternativesUsed, boolean hiddenRecipe) {
            raw++;
            chanceOnly++;
            chanceOutputRecipes++;
            if (alternativesUsed) {
                alternatives++;
            }
            if (hiddenRecipe) {
                hidden++;
            }
        }

        public void assemblyLine(int total, int supported) {
            assemblyLineRecipes += Math.max(0, total);
            assemblyLineSupported += Math.max(0, supported);
        }

        public ListStats build() {
            return new ListStats(this);
        }
    }

    /** Aggregate of every list read since the last catalog clear. */
    public static final class Summary {

        private final int knownLists;
        private final int readLists;
        private final ListStats totals;
        private final Map<String, ListStats> lists;

        Summary(int knownLists, Map<String, ListStats> lists) {
            this.knownLists = Math.max(0, knownLists);
            Map<String, ListStats> copy = new LinkedHashMap<String, ListStats>(lists);
            this.lists = Collections.unmodifiableMap(copy);
            this.readLists = copy.size();
            long raw = 0L;
            long itemRecipes = 0L;
            long itemTargets = 0L;
            long fluidOnly = 0L;
            long fluidChanceOnly = 0L;
            long chanceOnly = 0L;
            long hidden = 0L;
            long multiOutput = 0L;
            long alternatives = 0L;
            long fluidOutputRecipes = 0L;
            long chanceOutputRecipes = 0L;
            long[] refused = new long[Refusal.values().length];
            long assemblyLineRecipes = 0L;
            long assemblyLineSupported = 0L;
            for (ListStats stats : copy.values()) {
                raw += stats.raw();
                itemRecipes += stats.itemRecipes();
                itemTargets += stats.itemTargets();
                fluidOnly += stats.fluidOnly();
                fluidChanceOnly += stats.fluidChanceOnly();
                chanceOnly += stats.chanceOnly();
                hidden += stats.hidden();
                multiOutput += stats.multiOutput();
                alternatives += stats.alternatives();
                fluidOutputRecipes += stats.fluidOutputRecipes();
                chanceOutputRecipes += stats.chanceOutputRecipes();
                assemblyLineRecipes += stats.assemblyLineRecipes();
                assemblyLineSupported += stats.assemblyLineSupported();
                for (Refusal reason : Refusal.values()) {
                    refused[reason.ordinal()] += stats.refused(reason);
                }
            }
            // Repopulate the builder through its public accounting methods would change raw totals
            // for item recipes (one item recipe can have many targets); totals are copied directly
            // into a dedicated ListStats through a small private bridge below.
            this.totals = aggregate(
                raw,
                itemRecipes,
                itemTargets,
                fluidOnly,
                fluidChanceOnly,
                chanceOnly,
                hidden,
                multiOutput,
                alternatives,
                fluidOutputRecipes,
                chanceOutputRecipes,
                refused,
                assemblyLineRecipes,
                assemblyLineSupported);
        }

        private static ListStats aggregate(long raw, long itemRecipes, long itemTargets, long fluidOnly,
            long fluidChanceOnly, long chanceOnly, long hidden, long multiOutput, long alternatives,
            long fluidOutputRecipes, long chanceOutputRecipes, long[] refused, long assemblyLineRecipes,
            long assemblyLineSupported) {
            Builder builder = new Builder("all");
            builder.raw = raw;
            builder.itemRecipes = itemRecipes;
            builder.itemTargets = itemTargets;
            builder.fluidOnly = fluidOnly;
            builder.fluidChanceOnly = fluidChanceOnly;
            builder.chanceOnly = chanceOnly;
            builder.hidden = hidden;
            builder.multiOutput = multiOutput;
            builder.alternatives = alternatives;
            builder.fluidOutputRecipes = fluidOutputRecipes;
            builder.chanceOutputRecipes = chanceOutputRecipes;
            System.arraycopy(refused, 0, builder.refused, 0, refused.length);
            builder.assemblyLineRecipes = assemblyLineRecipes;
            builder.assemblyLineSupported = assemblyLineSupported;
            return builder.build();
        }

        public int knownLists() {
            return knownLists;
        }

        public int readLists() {
            return readLists;
        }

        public ListStats totals() {
            return totals;
        }

        public Map<String, ListStats> lists() {
            return lists;
        }

        public boolean balanced() {
            return totals.balanced();
        }
    }

    private MachineRecipeStats() {}

    public static Summary summary(int knownLists, Collection<ListStats> lists) {
        Map<String, ListStats> map = new LinkedHashMap<String, ListStats>();
        if (lists != null) {
            for (ListStats stats : new ArrayList<ListStats>(lists)) {
                if (stats != null) {
                    map.put(stats.list(), stats);
                }
            }
        }
        return new Summary(knownLists, map);
    }
}
