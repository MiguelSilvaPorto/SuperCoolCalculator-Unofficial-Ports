package io.github.miguelsilvaporto.sccport.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Properties;

import org.junit.jupiter.api.Test;

/** Stellar Cradle server settings: names, defaults, bounds, persistence and /scc command wiring. */
class ControllerConfigCradleTest {

    @Test
    void defaultsMatchTheOriginalSccServerConfig() {
        ControllerConfig config = new ControllerConfig();
        assertEquals(100, config.cradleSpeed());
        assertEquals(64, config.cradleRange());
        assertEquals(1, config.cradleHoleMerges());
        assertEquals(10000, config.cradleHoleMergeBonus());
        assertEquals(40, config.cradleFoodPerChronon());
        assertFalse(config.cradleBlast());
        assertEquals("cradleSpeed = 100", config.show("cradleSpeed"));
        assertEquals("cradleBlast = off", config.show("cradleBlast"));
        assertEquals("1-100000000", ControllerCommandLogic.range("cradleSpeed"));
        assertEquals("0-1024", ControllerCommandLogic.range("cradleRange"));
        assertEquals("0-1000", ControllerCommandLogic.range("cradleHoleMerges"));
        assertEquals("0-100000000", ControllerCommandLogic.range("cradleHoleMergeBonus"));
        assertEquals("0-1000000", ControllerCommandLogic.range("cradleFoodPerChronon"));
        assertEquals(null, ControllerCommandLogic.range("cradleBlast"));
    }

    @Test
    void applyAcceptsValidValuesAndRejectsOutOfRangeOnes() {
        ControllerConfig config = new ControllerConfig();
        assertTrue(config.apply("cradleSpeed", "250"));
        assertEquals(250, config.cradleSpeed());
        assertTrue(config.apply("cradleRange", "0"));
        assertEquals(0, config.cradleRange());
        assertTrue(config.apply("cradleHoleMerges", "5"));
        assertEquals(5, config.cradleHoleMerges());
        assertTrue(config.apply("cradleHoleMergeBonus", "25000"));
        assertEquals(25000, config.cradleHoleMergeBonus());
        assertTrue(config.apply("cradleFoodPerChronon", "0"));
        assertEquals(0, config.cradleFoodPerChronon());
        assertTrue(config.apply("cradleBlast", "on"));
        assertTrue(config.cradleBlast());
        assertTrue(config.apply("cradleBlast", "off"));
        assertFalse(config.cradleBlast());

        assertFalse(config.apply("cradleSpeed", "0"));
        assertFalse(config.apply("cradleSpeed", "100000001"));
        assertFalse(config.apply("cradleSpeed", "fast"));
        assertEquals(250, config.cradleSpeed());
        assertFalse(config.apply("cradleRange", "-1"));
        assertFalse(config.apply("cradleRange", "1025"));
        assertEquals(0, config.cradleRange());
        assertFalse(config.apply("cradleHoleMerges", "-1"));
        assertFalse(config.apply("cradleHoleMerges", "1001"));
        assertEquals(5, config.cradleHoleMerges());
        assertFalse(config.apply("cradleHoleMergeBonus", "-1"));
        assertFalse(config.apply("cradleFoodPerChronon", "-1"));
        assertFalse(config.apply("cradleBlast", "maybe"));
        assertFalse(config.apply("cradleNothing", "1"));
    }

    @Test
    void saveLoadCopyAndCommandRoundTripEveryCradleSetting() {
        ControllerConfig config = new ControllerConfig();
        config.setCradleSpeed(200);
        config.setCradleRange(12);
        config.setCradleHoleMerges(0);
        config.setCradleHoleMergeBonus(5000);
        config.setCradleFoodPerChronon(10);
        config.setCradleBlast(true);
        Properties properties = new Properties();
        config.save(properties);
        ControllerConfig loaded = ControllerConfig.load(properties);
        assertEquals(200, loaded.cradleSpeed());
        assertEquals(12, loaded.cradleRange());
        assertEquals(0, loaded.cradleHoleMerges());
        assertEquals(5000, loaded.cradleHoleMergeBonus());
        assertEquals(10, loaded.cradleFoodPerChronon());
        assertTrue(loaded.cradleBlast());
        assertEquals(
            200,
            loaded.copy()
                .cradleSpeed());
        assertTrue(
            loaded.copy()
                .cradleBlast());

        ControllerCommandLogic.Result set = ControllerCommandLogic
            .handle(loaded, new String[] { "cradleSpeed", "50" }, true);
        assertTrue(set.handled() && set.ok());
        assertEquals("cradleSpeed = 50", set.message());
        assertTrue(ControllerCommandLogic.isSetting("cradleBlast"));
        assertTrue(ControllerCommandLogic.isSetting("cradleFoodPerChronon"));
        boolean suggested = false;
        for (String word : ControllerCommandLogic.suggestions(new String[] { "cradleB" }, true)) {
            if ("cradleBlast".equals(word)) {
                suggested = true;
            }
        }
        assertTrue(suggested);
        assertFalse(
            ControllerCommandLogic.handle(loaded, new String[] { "cradleSpeed", "0" }, true)
                .ok());
    }
}
