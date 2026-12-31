package io.github.miguelsilvaporto.sccport.orbit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Properties;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.ControllerCommandLogic;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;

class OrbitConfigTest {

    @AfterEach
    void restoreConfig() {
        ControllerConfig.setGlobal(new ControllerConfig());
    }

    @Test
    void defaultsMatchTheOriginalServerConfig() {
        ControllerConfig config = new ControllerConfig();
        assertEquals(15, config.orbitMagicResistPerStrength());
        assertEquals(60, config.orbitMagicResistCap());
        assertTrue(config.orbitVisualsEnabled());
        assertFalse(config.littleStarLightBlocks());
        assertEquals(ControllerConfig.DEFAULT_ORBIT_MAGIC_PER_STRENGTH, config.orbitMagicResistPerStrength());
        assertEquals(ControllerConfig.DEFAULT_ORBIT_MAGIC_CAP, config.orbitMagicResistCap());
        assertEquals(ControllerConfig.DEFAULT_ORBIT_VISUALS, config.orbitVisualsEnabled());
        assertEquals(ControllerConfig.DEFAULT_LITTLE_STAR_LIGHT_BLOCKS, config.littleStarLightBlocks());
    }

    @Test
    void settersClampAndCopyDoesNotShareMutations() {
        ControllerConfig config = new ControllerConfig();
        config.setOrbitMagicResistPerStrength(-10);
        config.setOrbitMagicResistCap(150);
        assertEquals(0, config.orbitMagicResistPerStrength());
        assertEquals(100, config.orbitMagicResistCap());

        config.setOrbitMagicResistPerStrength(25);
        config.setOrbitMagicResistCap(45);
        config.setOrbitVisualsEnabled(false);
        config.setLittleStarLightBlocks(true);
        ControllerConfig copy = config.copy();
        config.setOrbitMagicResistPerStrength(80);
        config.setOrbitVisualsEnabled(true);
        config.setLittleStarLightBlocks(false);
        assertEquals(25, copy.orbitMagicResistPerStrength());
        assertEquals(45, copy.orbitMagicResistCap());
        assertFalse(copy.orbitVisualsEnabled());
        assertTrue(copy.littleStarLightBlocks());
    }

    @Test
    void applyShowAndSaveLoadRoundTripTheFourSettings() {
        ControllerConfig config = new ControllerConfig();
        for (String name : new String[] { "orbitMagicResistPerStrength", "orbitMagicResistCap", "orbitVisualsEnabled",
            "littleStarLightBlocks" }) {
            assertTrue(ControllerCommandLogic.isSetting(name), name);
        }
        assertTrue(config.apply("orbitMagicResistPerStrength", "20"));
        assertEquals(20, config.orbitMagicResistPerStrength());
        assertEquals("orbitMagicResistPerStrength = 20", config.show("orbitMagicResistPerStrength"));
        assertFalse(config.apply("orbitMagicResistPerStrength", "101"));
        assertFalse(config.apply("orbitMagicResistPerStrength", "-1"));
        assertFalse(config.apply("orbitMagicResistCap", "nope"));
        assertEquals(60, config.orbitMagicResistCap());

        assertTrue(config.apply("orbitMagicResistCap", "75"));
        assertTrue(config.apply("orbitVisualsEnabled", "off"));
        assertFalse(config.orbitVisualsEnabled());
        assertEquals("orbitVisualsEnabled = off", config.show("orbitVisualsEnabled"));
        assertTrue(config.apply("littleStarLightBlocks", "on"));
        assertTrue(config.littleStarLightBlocks());
        assertFalse(config.apply("orbitVisualsEnabled", "maybe"));
        assertFalse(config.apply("orbitVisualsEnabled", "maybe"));

        Properties properties = new Properties();
        config.save(properties);
        ControllerConfig loaded = ControllerConfig.load(properties);
        assertEquals(20, loaded.orbitMagicResistPerStrength());
        assertEquals(75, loaded.orbitMagicResistCap());
        assertFalse(loaded.orbitVisualsEnabled());
        assertTrue(loaded.littleStarLightBlocks());

        assertTrue(config.apply("orbitVisualsEnabled", "on"));
        assertTrue(config.orbitVisualsEnabled());
        assertTrue(config.apply("littleStarLightBlocks", "off"));
        assertFalse(config.littleStarLightBlocks());
    }

    @Test
    void commandLogicAcceptsTheNewSettingNamesAndRanges() {
        ControllerConfig config = new ControllerConfig();
        for (String name : new String[] { "orbitMagicResistPerStrength", "orbitMagicResistCap", "orbitVisualsEnabled",
            "littleStarLightBlocks" }) {
            String range = ControllerCommandLogic.range(name);
            if (name.startsWith("orbitMagic")) {
                assertEquals("0-100", range);
            } else {
                assertEquals(null, range);
            }
            ControllerCommandLogic.Result result = ControllerCommandLogic
                .handle(config, new String[] { name, "status" }, true);
            assertTrue(result.handled());
            assertTrue(result.ok());
        }
        ControllerCommandLogic.Result changed = ControllerCommandLogic
            .handle(config, new String[] { "orbitVisualsEnabled", "off" }, true);
        assertTrue(changed.handled());
        assertTrue(changed.ok());
        assertFalse(config.orbitVisualsEnabled());
        ControllerCommandLogic.Result denied = ControllerCommandLogic
            .handle(config, new String[] { "orbitVisualsEnabled", "on" }, false);
        assertTrue(denied.handled());
        assertFalse(denied.ok());
        assertFalse(config.orbitVisualsEnabled());
        assertTrue(
            ControllerCommandLogic.suggestions(new String[] { "" }, true).length
                >= ControllerCommandLogic.names().length);
        String[] names = ControllerCommandLogic.names();
        boolean foundMagic = false;
        for (String name : names) {
            foundMagic |= "orbitMagicResistCap".equals(name);
        }
        assertTrue(foundMagic);
    }
}
