/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Work handed to another crafting system, following Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/CraftJob.java (tickAe2). See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.processing;

import java.util.Collection;
import java.util.Map;

import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Another crafting system behind a Storage Connector (an ME network) that builds items by its own patterns. */
public interface OutsideCrafter {

    /** Machine type of the recipes that stand for "the ME network builds it". */
    String AE2 = CraftRecipe.AE2_TYPE;

    enum State {
        /** The other system still works out its plan. */
        PLANNING,
        RUNNING,
        DONE,
        /** Ingredients are missing over there. */
        MISSING,
        /** Every crafting processor is busy, or there is none. */
        NO_CPU,
        /** No crafting processor is big enough for this amount. */
        TOO_SMALL,
        FAILED
    }

    /** One order handed over. The finished items lie in the storage of the other system. */
    interface Order {

        State poll();

        /** Finished items so far. */
        long delivered();

        /** What is missing over there; empty unless the state is MISSING. */
        Map<ItemKey, Long> missing();

        void cancel();
    }

    /** Everything that can be built there now. */
    Collection<ItemKey> craftables();

    /** Hands an order over; null when it cannot be built there right now. */
    Order begin(ItemKey key, long amount);
}
