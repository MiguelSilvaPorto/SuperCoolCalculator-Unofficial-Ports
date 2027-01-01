package io.github.miguelsilvaporto.sccport.tier;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** What the tier tab says about the stones of one tier. */
class MachineTiersTest {

    private final ItemKey one = ItemKey.of(new ItemStack(new Item()));
    private final ItemKey two = ItemKey.of(new ItemStack(new Item()));

    private MachineTiers.State state(long haveOne, long haveTwo, boolean ordered, Boolean canOne,
        Boolean canTwo) {
        Map<ItemKey, Integer> needs = new LinkedHashMap<ItemKey, Integer>();
        needs.put(one, 2);
        needs.put(two, 1);
        Map<ItemKey, Long> have = new LinkedHashMap<ItemKey, Long>();
        have.put(one, haveOne);
        have.put(two, haveTwo);
        Map<ItemKey, Boolean> can = new LinkedHashMap<ItemKey, Boolean>();
        can.put(one, canOne);
        can.put(two, canTwo);
        return MachineTiers.state(needs, have, ordered, can);
    }

    @Test
    void readyOnlyWithEveryStone() {
        assertEquals(MachineTiers.State.READY, state(2, 1, false, null, null));
        assertEquals(MachineTiers.State.READY, state(2, 1, true, null, null));
        assertEquals(MachineTiers.State.MISSING, state(1, 1, false, false, null));
    }

    @Test
    void oneStoneThatCannotBeMadeStopsTheOrder() {
        assertEquals(MachineTiers.State.CRAFT, state(0, 0, false, true, true));
        assertEquals(MachineTiers.State.MISSING, state(0, 0, false, true, false));
        assertEquals(MachineTiers.State.UNKNOWN, state(0, 0, false, true, null));
    }

    @Test
    void orderedStonesAreShownAsOrdered() {
        assertEquals(MachineTiers.State.ORDERED, state(0, 1, true, false, null));
    }

    @Test
    void aTierWithoutStonesCannotBeReached() {
        assertEquals(
            MachineTiers.State.MISSING,
            MachineTiers.state(
                Collections.<ItemKey, Integer>emptyMap(),
                Collections.<ItemKey, Long>emptyMap(),
                false,
                Collections.<ItemKey, Boolean>emptyMap()));
    }
}
