package io.github.miguelsilvaporto.sccport.cosmos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

/** Once-per-player and guard rules for Star Log awards. */
class StarLogAwardRulesTest {

    @Test
    void recordIsOncePerPlayerAndPerMilestone() {
        StarLogStore store = new StarLogStore("test");
        UUID player = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID other = UUID.fromString("00000000-0000-0000-0000-000000000002");

        assertTrue(store.record(player, "network", 7));
        assertFalse(store.record(player, "network", 8), "same player same milestone must not award twice");
        assertTrue(store.record(player, "wireless", 8), "different milestone is a new award");
        assertTrue(store.record(other, "network", 9), "same milestone is independent per player");

        Map<String, Integer> log = store.log(player);
        assertEquals(2, log.size());
        assertEquals(Integer.valueOf(7), log.get("network"), "first award day must be kept");
        assertEquals(Integer.valueOf(8), log.get("wireless"));
    }

    @Test
    void unknownMilestoneIsRejected() {
        StarLogStore store = new StarLogStore("test");
        UUID player = UUID.fromString("00000000-0000-0000-0000-000000000001");
        assertFalse(store.record(player, "not_a_real_milestone", 1));
        assertTrue(
            store.log(player)
                .isEmpty());
    }

    @Test
    void nullGuardsDoNotThrow() {
        StarLog.award(null, "network");
        StarLog.award(null, null);
        StarLog.awardNear(null, 0, 0, 0, 16.0D, "network");
        StarLog.awardNear(null, 0, 0, 0, -1.0D, "network");
    }
}
