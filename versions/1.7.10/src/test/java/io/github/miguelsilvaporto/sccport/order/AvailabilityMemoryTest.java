package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Collections;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.craft.AvailabilityChecker;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** From play: each time the terminal opened, the recipes came back one after another. */
class AvailabilityMemoryTest {

    private static final long SECOND = 1_000_000_000L;

    @Test
    void theAnswersOutliveTheWindow() {
        AvailabilityMemory memory = new AvailabilityMemory();
        AvailabilityChecker.Cache answers = new AvailabilityChecker.Cache();
        Set<ItemKey> shown = Collections.emptySet();
        memory.keep("0:c1,2,3", answers, shown, 0L);
        AvailabilityMemory.Known soon = memory.recall("0:c1,2,3", 5L * SECOND);
        assertSame(answers, soon.answers);
        assertSame(shown, soon.shown);
        AvailabilityMemory.Known late = memory.recall("0:c1,2,3", 600L * SECOND);
        assertSame(answers, late.answers, "the answers are checked against the stock anyway");
        assertNull(late.shown, "an old list is not shown");
        assertNull(memory.recall("-1:c1,2,3", 0L), "the same place in another dimension");
    }

    @Test
    void onlyTheLastNetworksAreKept() {
        AvailabilityMemory memory = new AvailabilityMemory();
        for (int i = 0; i < 20; i++) {
            memory.keep("n" + i, new AvailabilityChecker.Cache(), null, 0L);
        }
        assertNull(memory.recall("n0", 0L));
        assertNotNull(memory.recall("n19", 0L));
    }
}
