package io.github.miguelsilvaporto.sccport.orbit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;

class OrbitRoleTest {

    private ControllerConfig saved;

    @BeforeEach
    void saveConfig() {
        saved = ControllerConfig.get()
            .copy();
    }

    @AfterEach
    void restoreConfig() {
        ControllerConfig.setGlobal(saved);
    }

    private static List<Integer> ring(OrbitRole... roles) {
        Integer[] values = new Integer[roles.length];
        for (int i = 0; i < roles.length; i++) {
            values[i] = Integer.valueOf(roles[i].ordinal());
        }
        return Arrays.asList(values);
    }

    private static List<Integer> roles(int... roles) {
        Integer[] values = new Integer[roles.length];
        for (int i = 0; i < roles.length; i++) {
            values[i] = Integer.valueOf(roles[i]);
        }
        return Arrays.asList(values);
    }

    @Test
    void rolesKeepTheirIdsAndColors() {
        String[] ids = { "collect", "shoot", "heal", "light", "shield", "repair", "comet", "magic" };
        int[] colors = { 6019178, 15753290, 16095944, 16767334, 6200319, 16751164, 15266047, 12160255 };
        assertEquals(ids.length, OrbitRole.values().length);
        for (int i = 0; i < ids.length; i++) {
            OrbitRole role = OrbitRole.byId(i);
            assertEquals(ids[i], role.id);
            assertEquals(colors[i], role.color);
            assertEquals(role.ordinal(), i);
            assertEquals(role, OrbitRole.byId(i));
        }
        assertNull(OrbitRole.byId(-1));
        assertNull(OrbitRole.byId(8));
    }

    @Test
    void powerCountsSameNeighboursAndTwiceOnBothSides() {
        float[] power = OrbitRole.power(roles(0, 0, 0, -1));
        assertEquals(4.4F, power[0], 1.0E-5F);
        for (int i = 1; i < power.length; i++) {
            assertEquals(0.0F, power[i], 0.0F);
        }
        assertEquals(1, OrbitRole.sameNeighbours(roles(0, 0, 0, -1), 0));
        assertEquals(2, OrbitRole.sameNeighbours(roles(0, 0, 0, -1), 1));
        assertFalse(OrbitRole.fullFormation(roles(0, 0, 0, -1)));

        power = OrbitRole.power(ring(OrbitRole.SHOOT, OrbitRole.SHOOT));
        assertEquals(2.7F, power[OrbitRole.SHOOT.ordinal()], 1.0E-5F);

        power = OrbitRole.power(ring(OrbitRole.HEAL, OrbitRole.HEAL));
        assertEquals(2.7F, power[OrbitRole.HEAL.ordinal()], 1.0E-5F);

        power = OrbitRole.power(ring(OrbitRole.HEAL, OrbitRole.COLLECT, OrbitRole.HEAL));
        assertEquals(2 * 1.35F, power[OrbitRole.HEAL.ordinal()], 1.0E-5F);
    }

    @Test
    void fullFormationNeedsFourDifferentRolesAndAddsTwentyPercent() {
        assertFalse(OrbitRole.fullFormation(Collections.<Integer>emptyList()));
        assertFalse(OrbitRole.fullFormation(ring(OrbitRole.COLLECT, OrbitRole.SHOOT, OrbitRole.HEAL)));
        assertFalse(
            OrbitRole.fullFormation(ring(OrbitRole.COLLECT, OrbitRole.COLLECT, OrbitRole.SHOOT, OrbitRole.HEAL)));
        assertFalse(OrbitRole.fullFormation(roles(0, 1, 2, -1)));
        assertTrue(OrbitRole.fullFormation(ring(OrbitRole.COLLECT, OrbitRole.SHOOT, OrbitRole.HEAL, OrbitRole.LIGHT)));
        assertTrue(OrbitRole.fullFormation(roles(0, 1, 2, 3, -1, -1)));

        float[] power = OrbitRole.power(ring(OrbitRole.COLLECT, OrbitRole.SHOOT, OrbitRole.HEAL, OrbitRole.LIGHT));
        assertEquals(1.2F, power[OrbitRole.COLLECT.ordinal()], 1.0E-5F);
        assertEquals(1.2F, power[OrbitRole.SHOOT.ordinal()], 1.0E-5F);
        assertEquals(1.2F, power[OrbitRole.HEAL.ordinal()], 1.0E-5F);
        assertEquals(1.2F, power[OrbitRole.LIGHT.ordinal()], 1.0E-5F);
        assertEquals(0.0F, power[OrbitRole.MAGIC.ordinal()], 0.0F);
    }

    @Test
    void combosNeedDifferentRolesNextToEachOtherAroundTheRing() {
        assertEquals(OrbitRole.LIGHT, OrbitRole.partner(OrbitRole.SHOOT));
        assertEquals(OrbitRole.SHOOT, OrbitRole.partner(OrbitRole.LIGHT));
        assertEquals(OrbitRole.SHIELD, OrbitRole.partner(OrbitRole.HEAL));
        assertEquals(OrbitRole.HEAL, OrbitRole.partner(OrbitRole.SHIELD));
        assertNull(OrbitRole.partner(OrbitRole.COLLECT));
        assertNull(OrbitRole.partner(null));

        assertTrue(OrbitRole.combo(ring(OrbitRole.SHOOT, OrbitRole.LIGHT), OrbitRole.SHOOT, OrbitRole.LIGHT));
        assertTrue(OrbitRole.combo(ring(OrbitRole.LIGHT, OrbitRole.SHOOT), OrbitRole.SHOOT, OrbitRole.LIGHT));
        assertTrue(
            OrbitRole
                .combo(ring(OrbitRole.LIGHT, OrbitRole.COLLECT, OrbitRole.SHOOT), OrbitRole.SHOOT, OrbitRole.LIGHT));
        assertFalse(OrbitRole.combo(ring(OrbitRole.SHOOT), OrbitRole.SHOOT, OrbitRole.LIGHT));
        assertFalse(
            OrbitRole.combo(
                ring(OrbitRole.SHOOT, OrbitRole.COLLECT, OrbitRole.LIGHT, OrbitRole.HEAL),
                OrbitRole.SHOOT,
                OrbitRole.LIGHT));
        assertTrue(OrbitRole.inCombo(ring(OrbitRole.SHOOT, OrbitRole.LIGHT), 0));
        assertTrue(OrbitRole.inCombo(ring(OrbitRole.SHOOT, OrbitRole.LIGHT), 1));
        assertFalse(OrbitRole.inCombo(ring(OrbitRole.SHOOT, OrbitRole.COLLECT, OrbitRole.LIGHT, OrbitRole.HEAL), 0));
        assertFalse(OrbitRole.inCombo(Collections.<Integer>emptyList(), 0));
        assertFalse(OrbitRole.inCombo(ring(OrbitRole.COLLECT, OrbitRole.LIGHT), 0));
    }

    @Test
    void everyThresholdMatchesTheOriginalNumbers() {
        assertEquals(6.0D, OrbitRole.collectRadius(1.0F), 1.0E-9);
        assertEquals(16.0D, OrbitRole.collectRadius(6.0F), 1.0E-9);
        assertEquals(16.0D, OrbitRole.collectRadius(7.0F), 1.0E-9);

        assertEquals(30, OrbitRole.shootInterval(1.0F));
        assertEquals(15, OrbitRole.shootInterval(2.0F));
        assertEquals(8, OrbitRole.shootInterval(4.0F));
        assertEquals(8, OrbitRole.shootInterval(8.0F));
        assertEquals(9.0D, OrbitRole.shootRange(1.0F), 1.0E-9);
        assertEquals(16.0D, OrbitRole.shootRange(8.0F), 1.0E-9);
        assertEquals(1, OrbitRole.shootTargets(1.99F));
        assertEquals(2, OrbitRole.shootTargets(2.0F));
        assertEquals(2, OrbitRole.shootTargets(5.0F));

        assertEquals(60, OrbitRole.healInterval(1.0F));
        assertEquals(30, OrbitRole.healInterval(2.0F));
        assertEquals(20, OrbitRole.healInterval(4.0F));
        assertEquals(20, OrbitRole.healInterval(8.0F));
        assertFalse(OrbitRole.healCleanses(1.99F));
        assertTrue(OrbitRole.healCleanses(2.0F));
        assertFalse(OrbitRole.healAbsorbs(2.99F));
        assertTrue(OrbitRole.healAbsorbs(3.0F));

        assertEquals(11, OrbitRole.lightLevel(1.0F));
        assertEquals(14, OrbitRole.lightLevel(4.0F));
        assertEquals(15, OrbitRole.lightLevel(5.0F));
        assertEquals(15, OrbitRole.lightLevel(8.0F));
        assertEquals(12.0D, OrbitRole.glowRadius(1.0F), 1.0E-9);
        assertEquals(24.0D, OrbitRole.glowRadius(5.0F), 1.0E-9);
        assertEquals(27.0D, OrbitRole.glowRadius(8.0F), 1.0E-9);
        assertEquals(24.0D, OrbitRole.spawnRadius(1.0F), 1.0E-9);
        assertEquals(32.0D, OrbitRole.spawnRadius(8.0F), 1.0E-9);

        assertEquals(160, OrbitRole.shieldCooldown(1.0F, false));
        assertEquals(96, OrbitRole.shieldCooldown(1.0F, true));
        assertEquals(48, OrbitRole.shieldCooldown(2.0F, true));
        assertEquals(20, OrbitRole.shieldCooldown(8.0F, true));
        assertFalse(OrbitRole.shieldAbsorbs(1.99F));
        assertTrue(OrbitRole.shieldAbsorbs(2.0F));

        assertEquals(40, OrbitRole.repairInterval(1.0F));
        assertEquals(20, OrbitRole.repairInterval(2.0F));
        assertEquals(5, OrbitRole.repairInterval(8.0F));
        assertEquals(5, OrbitRole.repairInterval(20.0F));

        assertEquals(0.08D, OrbitRole.cometSpeed(1.0F), 1.0E-9);
        assertEquals(0.4D, OrbitRole.cometSpeed(5.0F), 1.0E-9);
        assertEquals(0.4D, OrbitRole.cometSpeed(8.0F), 1.0E-9);
        assertEquals(0.0D, OrbitRole.cometStep(0.0F), 0.0D);
        assertEquals(0.5D, OrbitRole.cometStep(0.01F), 0.0D);
    }

    @Test
    void magicResistReadsTheServerConfigAndHonoursTheCap() {
        ControllerConfig config = new ControllerConfig();
        config.setOrbitMagicResistPerStrength(10);
        config.setOrbitMagicResistCap(25);
        ControllerConfig.setGlobal(config);
        assertEquals(10.0F, OrbitRole.magicResist(1.0F), 1.0E-5F);
        assertEquals(20.0F, OrbitRole.magicResist(2.0F), 1.0E-5F);
        assertEquals(25.0F, OrbitRole.magicResist(3.0F), 1.0E-5F);

        config.setOrbitMagicResistPerStrength(80);
        config.setOrbitMagicResistCap(60);
        assertEquals(60.0F, OrbitRole.magicResist(1.0F), 1.0E-5F);

        config.setOrbitMagicResistPerStrength(0);
        config.setOrbitMagicResistCap(60);
        assertEquals(0.0F, OrbitRole.magicResist(5.0F), 1.0E-5F);
    }
}
