package io.github.miguelsilvaporto.sccport.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LogicRadioTest {

    @BeforeEach
    @AfterEach
    void clear() {
        LogicRadio.clear();
    }

    @Test
    void scopeIsOwnerBasedAndChannelsAreNormalized() {
        UUID owner = UUID.fromString("00000000-0000-0000-0000-000000000001");
        String scope = LogicRadio.scope(owner);
        assertEquals("p" + owner, scope);
        assertNull(LogicRadio.scope(null));
        LogicRadio.send(null, scope, "  Alarm  ", "a", 5L, 100L);
        assertEquals(5L, LogicRadio.read(null, scope, "ALARM", 100L));
        LogicRadio.send(null, scope, "alarm", "b", 9L, 100L);
        assertEquals(9L, LogicRadio.read(null, scope, "alarm", 100L));
        assertEquals(2, LogicRadio.senders(null, scope, "alarm", 100L));
        assertEquals(9L, LogicRadio.read(null, scope, "alarm", 125L));
        assertEquals(0L, LogicRadio.read(null, scope, "alarm", 126L));
        assertEquals(0, LogicRadio.senders(null, scope, "alarm", 126L));
        assertEquals(0L, LogicRadio.read(null, "pother", "alarm", 100L));
    }

    @Test
    void futureValuesAreIgnoredAndClearedOnServerStop() {
        LogicRadio.send(null, "p1", "c", "s", 7L, 200L);
        assertEquals(0L, LogicRadio.read(null, "p1", "c", 100L));
        assertEquals(7L, LogicRadio.read(null, "p1", "c", 200L));
        LogicRadio.send(null, "p1", "c", "s", 0L, 201L);
        assertEquals(0L, LogicRadio.read(null, "p1", "c", 201L));
        LogicRadio.clear();
        assertEquals(0L, LogicRadio.read(null, "p1", "c", 201L));
        // blank channels are ignored
        LogicRadio.send(null, "p1", "   ", "s", 12L, 100L);
        assertEquals(0L, LogicRadio.read(null, "p1", "   ", 100L));
        LogicRadio.send(null, null, "c", "s", 12L, 100L);
        assertEquals(0L, LogicRadio.read(null, null, "c", 100L));
    }
}
