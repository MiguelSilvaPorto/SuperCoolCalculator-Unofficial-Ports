package io.github.miguelsilvaporto.sccport.sky;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.miguelsilvaporto.sccport.tier.SccTier;

/**
 * Pure server-side helper for the Sky Harvester lens tab. Given the installed lens tier and the
 * list of higher lens tiers the harvester can receive, it reports for each target whether the
 * replacement lens is ready in the network, craftable, missing or already on order.
 */
public final class LensUpgradePlan {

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

        public Target(SccTier tier, State state) {
            this.tier = tier;
            this.state = state == null ? State.UNKNOWN : state;
        }
    }

    private LensUpgradePlan() {
    }

    public static List<Target> evaluate(SccTier now, List<SccTier> targets, Stock haveStock, SccTier ordered) {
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
            State state;
            int have = haveStock == null ? 0 : haveStock.count(target);
            if (have > 0) {
                state = State.READY;
            } else if (target == ordered) {
                state = State.ORDERED;
            } else {
                state = State.MISSING;
            }
            result.add(new Target(target, state));
        }
        return Collections.unmodifiableList(result);
    }

    public interface Stock {
        int count(SccTier tier);
    }

    public static Stock ofMap(final java.util.Map<SccTier, Integer> stock) {
        return new Stock() {
            @Override
            public int count(SccTier tier) {
                if (stock == null || tier == null) {
                    return 0;
                }
                Integer value = stock.get(tier);
                return value == null ? 0 : value.intValue();
            }
        };
    }
}
