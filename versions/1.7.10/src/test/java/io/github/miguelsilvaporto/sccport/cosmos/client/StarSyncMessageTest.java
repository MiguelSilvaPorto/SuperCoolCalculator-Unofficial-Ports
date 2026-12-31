package io.github.miguelsilvaporto.sccport.cosmos.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.cosmos.CosmosNetwork;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/** A statistics packet must not look like an empty Star Logbook log, and the other way round. */
class StarSyncMessageTest {

    @AfterEach
    void clearClientCache() {
        StarLogClient.receive("", "", "");
    }

    private static CosmosNetwork.StarSyncMessage throughBytes(CosmosNetwork.StarSyncMessage message) {
        ByteBuf buffer = Unpooled.buffer();
        try {
            message.toBytes(buffer);
            CosmosNetwork.StarSyncMessage read = new CosmosNetwork.StarSyncMessage();
            read.fromBytes(buffer);
            return read;
        } finally {
            buffer.release();
        }
    }

    @Test
    void presenceOfEachPartTravelsThroughThePacketBytes() {
        CosmosNetwork.StarSyncMessage statsOnly = throughBytes(
            new CosmosNetwork.StarSyncMessage(null, "meteors:3", ""));
        assertNull(statsOnly.log, "an absent log must not arrive as empty text");
        assertEquals("meteors:3", statsOnly.stats);
        assertEquals("", statsOnly.fresh);

        CosmosNetwork.StarSyncMessage logOnly = throughBytes(
            new CosmosNetwork.StarSyncMessage("network:5,meteor:7", null, "meteor"));
        assertEquals("network:5,meteor:7", logOnly.log);
        assertNull(logOnly.stats, "absent statistics must not arrive as empty text");
        assertEquals("meteor", logOnly.fresh);

        CosmosNetwork.StarSyncMessage emptyButPresent = throughBytes(
            new CosmosNetwork.StarSyncMessage("", "stored:0", ""));
        assertEquals("", emptyButPresent.log, "a present empty log is not the same as an absent one");
        assertEquals("stored:0", emptyButPresent.stats);
    }

    @Test
    void aStatisticsSyncKeepsTheMilestonesAndAMilestoneSyncKeepsTheStatistics() {
        StarLogClient.receive("network:2,meteor:7", "stored:4", "");
        CosmosNetwork.StarSyncMessage statsOnly = throughBytes(new CosmosNetwork.StarSyncMessage(null, "stored:9", ""));
        StarLogClient.receive(statsOnly.log, statsOnly.stats, statsOnly.fresh);
        Map<String, Integer> log = StarLogClient.log();
        assertEquals(Integer.valueOf(2), log.get("network"));
        assertEquals(Integer.valueOf(7), log.get("meteor"));
        assertEquals(2, log.size());
        assertEquals(
            Long.valueOf(9L),
            StarLogClient.stats()
                .get("stored"));

        CosmosNetwork.StarSyncMessage logOnly = throughBytes(new CosmosNetwork.StarSyncMessage("network:2", null, ""));
        StarLogClient.receive(logOnly.log, logOnly.stats, logOnly.fresh);
        assertEquals(
            Integer.valueOf(2),
            StarLogClient.log()
                .get("network"));
        assertEquals(
            1,
            StarLogClient.log()
                .size());
        assertEquals(
            Long.valueOf(9L),
            StarLogClient.stats()
                .get("stored"));

        CosmosNetwork.StarSyncMessage emptyLog = throughBytes(new CosmosNetwork.StarSyncMessage("", null, ""));
        StarLogClient.receive(emptyLog.log, emptyLog.stats, emptyLog.fresh);
        assertTrue(
            StarLogClient.log()
                .isEmpty(),
            "an empty log that was really sent clears the milestones");
        assertEquals(
            Long.valueOf(9L),
            StarLogClient.stats()
                .get("stored"));
    }
}
