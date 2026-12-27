package io.github.miguelsilvaporto.sccport.controller;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/**
 * Narrow autocrafting seam: planning (can this be crafted and what does it consume), ordering
 * and order state. The live adapter will use the craft package; tests use an invented one.
 */
public interface Autocrafting {

    enum OrderState {
        NONE,
        QUEUED,
        RUNNING,
        DONE,
        FAILED
    }

    /** Result of a read-only crafting plan for one item amount. */
    final class CraftProbe {

        private final boolean plannable;
        private final long craftable;
        private final Map<ItemKey, Long> consumed;
        private final Map<ItemKey, Long> missing;
        private final String reason;

        private CraftProbe(boolean plannable, long craftable, Map<ItemKey, Long> consumed, Map<ItemKey, Long> missing,
            String reason) {
            this.plannable = plannable;
            this.craftable = Math.max(0L, craftable);
            Map<ItemKey, Long> consumedCopy = new LinkedHashMap<ItemKey, Long>();
            if (consumed != null) {
                for (Map.Entry<ItemKey, Long> entry : consumed.entrySet()) {
                    if (entry.getKey() != null && entry.getValue() != null
                        && entry.getValue()
                            .longValue() > 0L) {
                        consumedCopy.put(entry.getKey(), entry.getValue());
                    }
                }
            }
            this.consumed = Collections.unmodifiableMap(consumedCopy);
            Map<ItemKey, Long> missingCopy = new LinkedHashMap<ItemKey, Long>();
            if (missing != null) {
                for (Map.Entry<ItemKey, Long> entry : missing.entrySet()) {
                    if (entry.getKey() != null && entry.getValue() != null
                        && entry.getValue()
                            .longValue() > 0L) {
                        missingCopy.put(entry.getKey(), entry.getValue());
                    }
                }
            }
            this.missing = Collections.unmodifiableMap(missingCopy);
            this.reason = reason == null ? "" : reason;
        }

        public static CraftProbe cannot(String reason) {
            return new CraftProbe(false, 0L, null, null, reason);
        }

        public static CraftProbe unable(String reason, Map<ItemKey, Long> missing) {
            return new CraftProbe(false, 0L, null, missing, reason);
        }

        public static CraftProbe of(long craftable, Map<ItemKey, Long> consumed, Map<ItemKey, Long> missing) {
            return new CraftProbe(craftable > 0L, craftable, consumed, missing, "");
        }

        public static CraftProbe partial(long craftable, Map<ItemKey, Long> consumed, Map<ItemKey, Long> missing,
            String reason) {
            return new CraftProbe(craftable > 0L, craftable, consumed, missing, reason);
        }

        public boolean plannable() {
            return plannable;
        }

        public long craftable() {
            return craftable;
        }

        /** Materials that the craftable part would consume from the stock it was given. */
        public Map<ItemKey, Long> consumed() {
            return consumed;
        }

        /** Base materials still missing for the part that cannot be crafted. */
        public Map<ItemKey, Long> missing() {
            return missing;
        }

        public String reason() {
            return reason;
        }
    }

    /** True when a terminal and an online planner can take an order right now. */
    boolean hasPlanner();

    /**
     * Read-only planning for up to {@code amount} of {@code item} with the given free stock.
     * Never orders, takes or changes anything.
     */
    CraftProbe plan(ItemKey item, long amount, Map<ItemKey, Long> stock);

    /**
     * Requests the missing amount from autocrafting. Returns false when no order could be
     * started (no terminal/planner, or no recipe).
     */
    boolean order(ItemKey item, long amount);

    /** Current state of the latest order for the item; NONE when there is none. */
    OrderState state(ItemKey item);
}
