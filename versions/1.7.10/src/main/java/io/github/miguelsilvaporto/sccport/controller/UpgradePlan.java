package io.github.miguelsilvaporto.sccport.controller;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Immutable upgrade preview and precomputed choice: for a target tier and a selection it says
 * which groups and single blocks are chosen, how many steps every block needs, how many stones
 * are needed, stored, craftable and missing, and which blocks the available stones cover.
 *
 * <p>
 * Building a plan only reads storage/crafting state: it never extracts an item, never orders a
 * craft and never changes a block. Starting an upgrade requires an explicit
 * {@link UpgradeRun#start(UpgradePlan, UpgradeWorld, ControllerStorage, Autocrafting, TierStones)}.
 *
 * <p>
 * Stick to the original rules (SCC 1.7.3, MIT, XxRonaldxX, NetworkUpgrade/MachineTier):
 * <ul>
 * <li>every block walks one tier per stone; a block from tier f to target t needs one stone of
 * every step f, f+1, ..., t-1;</li>
 * <li>allocation goes group by group in the selected priority order, from the step closest to
 * the target downwards, and only takes a block when every step it needs has a stone;</li>
 * <li>inside a group the fewer-step blocks get stones first, then the nearest ones.</li>
 * </ul>
 */
public final class UpgradePlan {

    /** One stone step: how many are needed, stored, craftable and missing. */
    public static final class StepRow {

        private final ControllerTier step;
        private final ItemKey stone;
        private final long needed;
        private final long stored;
        private final long craftable;
        private final long missing;
        private final Map<ItemKey, Long> missingItems;
        private final String reason;

        StepRow(ControllerTier step, ItemKey stone, long needed, long stored, long craftable, long missing,
            Map<ItemKey, Long> missingItems, String reason) {
            this.step = step;
            this.stone = stone;
            this.needed = needed;
            this.stored = stored;
            this.craftable = craftable;
            this.missing = missing;
            this.missingItems = Collections.unmodifiableMap(new LinkedHashMap<ItemKey, Long>(missingItems));
            this.reason = reason == null ? "" : reason;
        }

        public ControllerTier step() {
            return step;
        }

        public ItemKey stone() {
            return stone;
        }

        public long needed() {
            return needed;
        }

        public long stored() {
            return stored;
        }

        public long craftable() {
            return craftable;
        }

        public long missing() {
            return missing;
        }

        public long available() {
            return stored + craftable;
        }

        public Map<ItemKey, Long> missingItems() {
            return missingItems;
        }

        public String reason() {
            return reason;
        }
    }

    private final ControllerTier target;
    private final UpgradeSelection selection;
    private final List<StepRow> rows;
    private final List<UpgradeSite> chosenSites;
    private final Set<String> chosenKeys;
    private final int totalBlocks;
    private final int selectedBlocks;
    private final long[] budget;
    private final Map<ItemKey, Long> missingItems;
    private final Map<UpgradeGroup, int[]> counts;
    private final boolean everything;
    private final boolean fullSelection;

    private UpgradePlan(ControllerTier target, UpgradeSelection selection, List<StepRow> rows,
        List<UpgradeSite> chosenSites, int totalBlocks, int selectedBlocks, long[] budget,
        Map<ItemKey, Long> missingItems, Map<UpgradeGroup, int[]> counts) {
        this.target = target;
        this.selection = selection;
        this.rows = Collections.unmodifiableList(new ArrayList<StepRow>(rows));
        this.chosenSites = Collections.unmodifiableList(new ArrayList<UpgradeSite>(chosenSites));
        Set<String> keys = new LinkedHashSet<String>();
        for (UpgradeSite site : chosenSites) {
            keys.add(site.key());
        }
        this.chosenKeys = Collections.unmodifiableSet(keys);
        this.totalBlocks = totalBlocks;
        this.selectedBlocks = selectedBlocks;
        this.budget = budget.clone();
        this.missingItems = Collections.unmodifiableMap(new LinkedHashMap<ItemKey, Long>(missingItems));
        this.counts = counts;
        this.fullSelection = selection.isEverything();
        this.everything = fullSelection && totalBlocks > 0 && chosenSites.size() == totalBlocks;
    }

    public static UpgradePlan plan(List<UpgradeSite> sites, ControllerTier target, UpgradeSelection selection,
        ControllerStorage storage, Autocrafting crafting, TierStones stones) {
        if (target == null) {
            throw new IllegalArgumentException("target tier must not be null");
        }
        if (stones == null) {
            throw new IllegalArgumentException("stones must not be null");
        }
        if (storage == null) {
            throw new IllegalArgumentException("storage must not be null");
        }
        UpgradeSelection chosen = selection == null ? UpgradeSelection.defaults() : selection.copy();
        List<UpgradeSite> all = sites == null ? Collections.<UpgradeSite>emptyList() : sites;

        List<UpgradeSite> candidates = new ArrayList<UpgradeSite>();
        List<UpgradeSite> selected = new ArrayList<UpgradeSite>();
        for (UpgradeSite site : all) {
            if (site == null || site.from()
                .ordinal() >= target.ordinal()) {
                continue;
            }
            candidates.add(site);
            if (chosen.includes(site)) {
                selected.add(site);
            }
        }

        EnumMap<UpgradeGroup, int[]> counts = new EnumMap<UpgradeGroup, int[]>(UpgradeGroup.class);
        for (UpgradeSite site : selected) {
            int[] byTier = counts.get(site.group());
            if (byTier == null) {
                byTier = new int[ControllerTier.values().length];
                counts.put(site.group(), byTier);
            }
            byTier[site.from()
                .ordinal()]++;
        }

        long[] neededByStep = new long[ControllerTier.values().length];
        for (UpgradeSite site : selected) {
            for (int step = site.from()
                .ordinal(); step < target.ordinal(); step++) {
                neededByStep[step]++;
            }
        }

        Map<ItemKey, Long> stock = new LinkedHashMap<ItemKey, Long>();
        Map<ItemKey, Long> snapshot = storage.snapshot();
        if (snapshot != null) {
            for (Map.Entry<ItemKey, Long> entry : snapshot.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null
                    && entry.getValue()
                        .longValue() > 0L) {
                    stock.put(entry.getKey(), entry.getValue());
                }
            }
        }

        List<StepRow> rows = new ArrayList<StepRow>();
        long[] budget = new long[ControllerTier.values().length];
        Map<ItemKey, Long> allMissingItems = new LinkedHashMap<ItemKey, Long>();
        for (ControllerTier step : ControllerTier.values()) {
            long needed = neededByStep[step.ordinal()];
            if (needed <= 0L) {
                continue;
            }
            ItemKey stone = stones.stoneFor(step);
            if (stone == null) {
                rows.add(
                    new StepRow(
                        step,
                        null,
                        needed,
                        0L,
                        0L,
                        needed,
                        Collections.<ItemKey, Long>emptyMap(),
                        "no stone item for " + step.id()));
                continue;
            }
            long have = Math.max(
                0L,
                stock.getOrDefault(stone, Long.valueOf(0L))
                    .longValue());
            long stored = Math.min(needed, have);
            if (stored > 0L) {
                stock.put(stone, Long.valueOf(have - stored));
            }
            long remaining = needed - stored;
            long craftable = 0L;
            Map<ItemKey, Long> missingItems = new LinkedHashMap<ItemKey, Long>();
            String reason = "";
            if (remaining > 0L) {
                if (crafting != null && crafting.hasPlanner()) {
                    Autocrafting.CraftProbe probe = crafting
                        .plan(stone, remaining, Collections.unmodifiableMap(new LinkedHashMap<ItemKey, Long>(stock)));
                    if (probe != null) {
                        craftable = Math.max(0L, Math.min(remaining, probe.craftable()));
                        reason = probe.reason();
                        for (Map.Entry<ItemKey, Long> entry : probe.consumed()
                            .entrySet()) {
                            long left = Math.max(
                                0L,
                                stock.getOrDefault(entry.getKey(), Long.valueOf(0L))
                                    .longValue()
                                    - entry.getValue()
                                        .longValue());
                            if (left > 0L) {
                                stock.put(entry.getKey(), Long.valueOf(left));
                            } else {
                                stock.remove(entry.getKey());
                            }
                        }
                        for (Map.Entry<ItemKey, Long> entry : probe.missing()
                            .entrySet()) {
                            if (entry.getValue() != null && entry.getValue()
                                .longValue() > 0L) {
                                missingItems.put(entry.getKey(), entry.getValue());
                                allMissingItems.merge(entry.getKey(), entry.getValue(), Long::sum);
                            }
                        }
                    }
                }
            }
            long missing = Math.max(0L, remaining - craftable);
            budget[step.ordinal()] = stored + craftable;
            rows.add(new StepRow(step, stone, needed, stored, craftable, missing, missingItems, reason));
        }

        Map<UpgradeGroup, int[]> allotted = allot(counts, chosen, target, budget.clone());
        int covered = total(allotted);

        List<UpgradeSite> byDistance = new ArrayList<UpgradeSite>(selected);
        byDistance.sort(new Comparator<UpgradeSite>() {

            @Override
            public int compare(UpgradeSite left, UpgradeSite right) {
                return Double.compare(left.distance(), right.distance());
            }
        });
        List<UpgradeSite> chosenSites = new ArrayList<UpgradeSite>(covered);
        for (UpgradeSite site : byDistance) {
            int[] quota = allotted.get(site.group());
            if (quota == null) {
                continue;
            }
            int index = site.from()
                .ordinal();
            if (quota[index] > 0) {
                quota[index]--;
                chosenSites.add(site);
            }
        }

        return new UpgradePlan(
            target,
            chosen,
            rows,
            chosenSites,
            candidates.size(),
            selected.size(),
            budget,
            allMissingItems,
            allotted);
    }

    /**
     * Allocates the stones in {@code budget} (one number per step tier) to the selected groups
     * in priority order. Every returned count is the number of blocks of that group and from
     * tier that can be upgraded completely.
     */
    static Map<UpgradeGroup, int[]> allot(Map<UpgradeGroup, int[]> counts, UpgradeSelection selection,
        ControllerTier target, long[] budget) {
        EnumMap<UpgradeGroup, int[]> allotted = new EnumMap<UpgradeGroup, int[]>(UpgradeGroup.class);
        List<UpgradeGroup> order = selection == null ? UpgradeGroup.defaults() : selection.order();
        Set<UpgradeGroup> off = selection == null ? Collections.<UpgradeGroup>emptySet() : selection.off();
        for (UpgradeGroup group : order) {
            if (off.contains(group)) {
                continue;
            }
            int[] source = counts.get(group);
            if (source == null) {
                continue;
            }
            int[] takeByTier = new int[ControllerTier.values().length];
            for (int from = target.ordinal() - 1; from >= 0; from--) {
                if (source[from] <= 0) {
                    continue;
                }
                long take = source[from];
                for (int step = from; step < target.ordinal(); step++) {
                    take = Math.min(take, Math.max(0L, budget[step]));
                }
                if (take > 0L) {
                    for (int step = from; step < target.ordinal(); step++) {
                        budget[step] -= take;
                    }
                    takeByTier[from] = (int) take;
                }
            }
            allotted.put(group, takeByTier);
        }
        return allotted;
    }

    private static int total(Map<UpgradeGroup, int[]> allotted) {
        int result = 0;
        for (int[] counts : allotted.values()) {
            for (int value : counts) {
                result += value;
            }
        }
        return result;
    }

    /** How many of the selected blocks could at most be upgraded with the current stones. */
    public int maxUpgradable() {
        return chosenSites.size();
    }

    public ControllerTier target() {
        return target;
    }

    public UpgradeSelection selection() {
        return selection;
    }

    public List<StepRow> rows() {
        return rows;
    }

    public StepRow row(ControllerTier step) {
        if (step == null) {
            return null;
        }
        for (StepRow row : rows) {
            if (row.step() == step) {
                return row;
            }
        }
        return null;
    }

    public long needed(ControllerTier step) {
        StepRow row = row(step);
        return row == null ? 0L : row.needed();
    }

    public long stored(ControllerTier step) {
        StepRow row = row(step);
        return row == null ? 0L : row.stored();
    }

    public long craftable(ControllerTier step) {
        StepRow row = row(step);
        return row == null ? 0L : row.craftable();
    }

    public long missing(ControllerTier step) {
        StepRow row = row(step);
        return row == null ? 0L : row.missing();
    }

    /** Stones available per step tier (stored + craftable), the budget of the preview. */
    public long budget(ControllerTier step) {
        return step == null ? 0L : budget[step.ordinal()];
    }

    public List<UpgradeSite> chosenSites() {
        return chosenSites;
    }

    public Set<String> chosenKeys() {
        return chosenKeys;
    }

    /** All blocks in the network below the target, whether selected or not. */
    public int totalBlocks() {
        return totalBlocks;
    }

    public int selectedBlocks() {
        return selectedBlocks;
    }

    /** Same as {@link #maxUpgradable()}; the "N" of "can upgrade N of M". */
    public int chosenBlocks() {
        return chosenSites.size();
    }

    /**
     * True only when the selection is "everything" (all groups, no single block left out) and
     * every upgradeable block in the network is actually covered by the available stones.
     */
    public boolean isEverything() {
        return everything;
    }

    /** True when the selection itself asks for all groups without single-block choices. */
    public boolean isFullSelection() {
        return fullSelection;
    }

    public boolean isEmpty() {
        return rows.isEmpty() && chosenSites.isEmpty();
    }

    public Map<UpgradeGroup, int[]> counts() {
        EnumMap<UpgradeGroup, int[]> copy = new EnumMap<UpgradeGroup, int[]>(UpgradeGroup.class);
        for (Map.Entry<UpgradeGroup, int[]> entry : counts.entrySet()) {
            copy.put(
                entry.getKey(),
                entry.getValue()
                    .clone());
        }
        return Collections.unmodifiableMap(copy);
    }

    public Map<ItemKey, Long> missingItems() {
        return missingItems;
    }

    /** Sum of every step row's needed stones for all selected blocks. */
    public long totalStones() {
        long total = 0L;
        for (StepRow row : rows) {
            total += row.needed();
        }
        return total;
    }

    /** Sum of stones needed by exactly the chosen blocks (what the run will consume). */
    public long chosenStones() {
        long total = 0L;
        for (Long value : chosenNeeds().values()) {
            if (value != null) {
                total += value;
            }
        }
        return total;
    }

    /** Stones needed for exactly the chosen blocks (what the run will consume). */
    public Map<ItemKey, Long> chosenNeeds() {
        Map<ItemKey, Long> needs = new LinkedHashMap<ItemKey, Long>();
        for (UpgradeSite site : chosenSites) {
            for (int step = site.from()
                .ordinal(); step < target.ordinal(); step++) {
                ItemKey stone = stoneOfStep(step);
                if (stone != null) {
                    needs.merge(stone, Long.valueOf(1L), Long::sum);
                }
            }
        }
        return needs;
    }

    private ItemKey stoneOfStep(int stepIndex) {
        for (StepRow row : rows) {
            if (row.step()
                .ordinal() == stepIndex) {
                return row.stone();
            }
        }
        return null;
    }
}
