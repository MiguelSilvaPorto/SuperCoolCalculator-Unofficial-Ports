package io.github.miguelsilvaporto.sccport.tier;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;

/**
 * Pure server-side helper for the per-machine upgrade tab. Given the current tier of a placed
 * block, the list of higher tiers it can reach and the stones the network (and the player's
 * held stock) can supply, it reports for each target tier whether the upgrade is ready, craftable
 * from network stock, missing materials, or already ordered. Mirrors the evaluation in SCC 1.7.3
 * {@code MachineTierClient.evaluate} without any client or world dependency.
 */
public final class MachineTierPlan {

    public enum State {
        READY,
        CRAFT,
        MISSING,
        ORDERED,
        UNKNOWN
    }

    public static final class Target {

        public final SccTier tier;
        public final State state;
        public final Map<Item, Integer> stones;

        public Target(SccTier tier, State state, Map<Item, Integer> stones) {
            this.tier = tier;
            this.state = state == null ? State.UNKNOWN : state;
            this.stones = stones == null ? Collections.<Item, Integer>emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<Item, Integer>(stones));
        }
    }

    private MachineTierPlan() {}

    /**
     * Evaluate every target tier. {@code haveStock} reports how many of a stone the network holds;
     * {@code ordered} is the tier currently on order for this block (or {@code null}).
     */
    public static List<Target> evaluate(SccTier now, List<SccTier> targets, int multiplier, Stock haveStock,
        SccTier ordered) {
        return evaluate(now, targets, multiplier, haveStock, ordered, null);
    }

    /**
     * Evaluate every target tier. {@code haveStock} reports how many of a stone the network holds;
     * {@code ordered} is the tier currently on order for this block (or {@code null}).
     * {@code canCraft} reports whether a missing stone can be crafted by the network.
     */
    public static List<Target> evaluate(SccTier now, List<SccTier> targets, int multiplier, Stock haveStock,
        SccTier ordered, Craftable canCraft) {
        List<Target> result = new ArrayList<Target>();
        if (now == null || targets == null) {
            return result;
        }
        if (ordered != null && ordered.ordinal() <= now.ordinal()) {
            ordered = null;
        }
        for (SccTier target : targets) {
            if (target == null || target.ordinal() <= now.ordinal()) {
                continue;
            }
            Map<Item, Integer> stones = TierUpgrades.stones(now, target, Math.max(1, multiplier));
            State state;
            if (stones.isEmpty()) {
                state = State.READY;
            } else {
                boolean ready = true;
                boolean craftable = !stones.isEmpty();
                for (Map.Entry<Item, Integer> entry : stones.entrySet()) {
                    int have = haveStock == null ? 0 : haveStock.count(entry.getKey());
                    int need = entry.getValue() == null ? 0
                        : entry.getValue()
                            .intValue();
                    if (have < need) {
                        ready = false;
                        int missing = need - have;
                        boolean can = canCraft != null && canCraft.canCraft(entry.getKey(), missing);
                        if (!can) {
                            craftable = false;
                        }
                    }
                }
                if (ready) {
                    state = State.READY;
                } else if (target == ordered) {
                    state = State.ORDERED;
                } else if (craftable) {
                    state = State.CRAFT;
                } else {
                    state = State.MISSING;
                }
            }
            result.add(new Target(target, state, stones));
        }
        return Collections.unmodifiableList(result);
    }

    /** Stock lookup abstraction so callers can back it with network storage or a test map. */
    public interface Stock {

        int count(Item item);
    }

    /** Simple map-backed stock. */
    public static Stock ofMap(final Map<Item, Integer> stock) {
        return new Stock() {

            @Override
            public int count(Item item) {
                if (stock == null || item == null) {
                    return 0;
                }
                Integer value = stock.get(item);
                return value == null ? 0 : value.intValue();
            }
        };
    }

    /** Craftability check for a missing stone amount. */
    public interface Craftable {

        boolean canCraft(Item item, int amount);
    }
}
