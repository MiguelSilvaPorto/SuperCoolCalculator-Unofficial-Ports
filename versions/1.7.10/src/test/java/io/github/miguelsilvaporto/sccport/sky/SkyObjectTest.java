package io.github.miguelsilvaporto.sccport.sky;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.Map;

import net.minecraft.util.Vec3;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.forge.ForgeMaterials;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

class SkyObjectTest {

    @Test
    void constantsMatchTheOriginalBalanceFiles() {
        assertEquals(5, SkyObject.values().length);
        assertObject(
            SkyObject.RED_DWARF,
            "red_dwarf",
            13.0D,
            0.0D,
            5.0F,
            0xFF6A4E,
            0.0D,
            SccTier.RED_DWARF,
            ForgeMaterials.RED_DWARF_EMBER,
            400,
            1.0D,
            1.0D,
            1.0D,
            false);
        assertObject(
            SkyObject.YELLOW_STAR,
            "yellow_star",
            24.0D,
            144.0D,
            6.5F,
            0xFFD24A,
            12.0D,
            SccTier.YELLOW_STAR,
            ForgeMaterials.SUN_CORE,
            600,
            1.5D,
            1.0D,
            1.0D,
            false);
        assertObject(
            SkyObject.BLUE_GIANT,
            "blue_giant",
            34.0D,
            288.0D,
            9.0F,
            0x6FA2FF,
            -9.0D,
            SccTier.BLUE_GIANT,
            ForgeMaterials.BLUE_PLASMA,
            900,
            1.0D,
            1.0D,
            1.0D,
            false);
        assertObject(
            SkyObject.NEUTRON_STAR,
            "neutron_star",
            27.0D,
            196.0D,
            3.5F,
            0xE6F4FF,
            30.0D,
            SccTier.NEUTRON_STAR,
            ForgeMaterials.NEUTRONIUM,
            1200,
            1.0D,
            2.0D,
            1.0D,
            true);
        assertObject(
            SkyObject.SINGULARITY,
            "singularity",
            43.0D,
            70.0D,
            11.0F,
            0xFFA850,
            3.0D,
            SccTier.SINGULARITY,
            ForgeMaterials.DARK_MATTER,
            1800,
            1.0D,
            1.0D,
            2.0D,
            false);
    }

    private static void assertObject(SkyObject object, String id, double polar, double phase, float size, int color,
        double drift, SccTier tier, net.minecraft.item.Item matter, int ticks, double day, double fullMoon,
        double newMoon, boolean pulsing) {
        assertEquals(id, object.id());
        assertEquals(polar, object.polarDistance, 0.000001D);
        assertEquals(phase, object.phase, 0.000001D);
        assertEquals(size, object.size, 0.000001F);
        assertEquals(color, object.color);
        assertEquals(drift, object.drift, 0.000001D);
        assertSame(tier, object.tier());
        assertSame(matter, object.matterItem());
        assertEquals(ticks, object.ticksPerItem());
        assertEquals(day, object.dayBonus(), 0.000001D);
        assertEquals(fullMoon, object.fullMoonBonus(), 0.000001D);
        assertEquals(newMoon, object.newMoonBonus(), 0.000001D);
        assertEquals(pulsing, object.pulsing());
    }

    @Test
    void directionAltitudeAndHeightFactorFollowTheOriginalFormula() {
        assertEquals(0.0D, SkyObject.turn(0L, 0.0F), 0.0D);
        assertEquals(1.0D, SkyObject.turn(24000L, 0.0F), 0.0D);
        assertEquals(1.0D / 24000.0D, SkyObject.turn(0L, 1.0F), 1.0E-12D);

        Vec3 red = SkyObject.RED_DWARF.direction(0.0D);
        assertEquals(0.224951D, red.xCoord, 0.00001D);
        assertEquals(0.688984D, red.yCoord, 0.00001D);
        assertEquals(-0.688984D, red.zCoord, 0.00001D);
        assertEquals(1.0D, red.lengthVector(), 0.000001D);
        assertEquals(43.5497D, SkyObject.RED_DWARF.altitude(0.0D), 0.001D);
        assertEquals(1.1890D, SkyObject.RED_DWARF.heightFactor(0.0D), 0.001D);

        Vec3 yellow = SkyObject.YELLOW_STAR.direction(0.0D);
        assertEquals(-0.329057D, yellow.xCoord, 0.00001D);
        assertEquals(0.815025D, yellow.yCoord, 0.00001D);
        assertEquals(-0.476923D, yellow.zCoord, 0.00001D);
        assertEquals(54.5898D, SkyObject.YELLOW_STAR.altitude(0.0D), 0.001D);

        Vec3 blue = SkyObject.BLUE_GIANT.direction(0.5D);
        assertEquals(-0.130541D, blue.xCoord, 0.00001D);
        assertEquals(0.970702D, blue.yCoord, 0.00001D);
        assertEquals(-0.201734D, blue.zCoord, 0.00001D);
        assertEquals(76.0965D, SkyObject.BLUE_GIANT.altitude(0.5D), 0.001D);
        assertEquals(1.4707D, SkyObject.BLUE_GIANT.heightFactor(0.5D), 0.001D);

        // Every circle stays above the horizon: altitude range 45 +/- polarDegrees.
        Map<SkyObject, double[]> ranges = new EnumMap<SkyObject, double[]>(SkyObject.class);
        for (SkyObject object : SkyObject.values()) {
            ranges
                .put(object, new double[] { Double.MAX_VALUE, -Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE });
        }
        for (int step = 0; step < 400; step++) {
            double turn = step / 400.0D * 8.0D;
            for (SkyObject object : SkyObject.values()) {
                Vec3 dir = object.direction(turn);
                assertEquals(1.0D, dir.lengthVector(), 0.000001D);
                double altitude = object.altitude(turn);
                double height = object.heightFactor(turn);
                double[] range = ranges.get(object);
                range[0] = Math.min(range[0], altitude);
                range[1] = Math.max(range[1], altitude);
                range[2] = Math.min(range[2], height);
                range[3] = Math.max(range[3], height);
                assertEquals(0.5D + Math.sin(Math.toRadians(Math.max(0.0D, altitude))), height, 0.000001D);
            }
        }
        for (SkyObject object : SkyObject.values()) {
            double[] range = ranges.get(object);
            assertEquals(45.0D - object.polarDistance, range[0], 0.2D, object.id());
            assertEquals(45.0D + object.polarDistance, range[1], 0.2D, object.id());
            assertEquals(0.5D + Math.sin(Math.toRadians(45.0D - object.polarDistance)), range[2], 0.003D, object.id());
            assertEquals(0.5D + Math.sin(Math.toRadians(45.0D + object.polarDistance)), range[3], 0.003D, object.id());
        }
    }

    @Test
    void dayMoonAndConjunctionBonusesMatchTheBalance() {
        // Yellow Star daytime window: < 12300 or > 23850.
        assertEquals(1.5D, SkyObject.YELLOW_STAR.bonus(0L), 0.0D);
        assertEquals(1.5D, SkyObject.YELLOW_STAR.bonus(12299L), 0.0D);
        assertEquals(1.0D, SkyObject.YELLOW_STAR.bonus(12300L), 0.0D);
        assertEquals(1.0D, SkyObject.YELLOW_STAR.bonus(23850L), 0.0D);
        assertEquals(1.5D, SkyObject.YELLOW_STAR.bonus(23851L), 0.0D);
        assertEquals(1.5D, SkyObject.YELLOW_STAR.bonus(-24000L + 100L), 0.0D);

        // Full moon (phase 0) doubles the Neutron Star, new moon (phase 4) the Singularity.
        assertEquals(0, SkyObject.moonPhase(0L));
        assertEquals(1, SkyObject.moonPhase(24000L));
        assertEquals(4, SkyObject.moonPhase(4L * 24000L));
        assertEquals(0, SkyObject.moonPhase(8L * 24000L));
        assertEquals(7, SkyObject.moonPhase(-24000L));
        assertEquals(2.0D, SkyObject.NEUTRON_STAR.bonus(0L), 0.0D);
        assertEquals(2.0D, SkyObject.NEUTRON_STAR.bonus(8L * 24000L), 0.0D);
        assertEquals(1.0D, SkyObject.NEUTRON_STAR.bonus(24000L), 0.0D);
        assertEquals(2.0D, SkyObject.SINGULARITY.bonus(4L * 24000L), 0.0D);
        assertEquals(1.0D, SkyObject.SINGULARITY.bonus(0L), 0.0D);
        // Daytime and new moon do not stack on the Singularity (day bonus is 1.0).
        assertEquals(2.0D, SkyObject.SINGULARITY.bonus(96000L + 6000L), 0.0D);

        // Pure moonPhase overload agrees.
        assertEquals(2.0D, SkyObject.NEUTRON_STAR.bonus(24000L, 0), 0.0D);
    }

    @Test
    void visibilityAndDaysUntilPeakMatchTheOriginal() {
        assertEquals(0.25D, SkyObject.RED_DWARF.daysUntilPeak(0.0D), 0.000001D);
        assertEquals(0.75D, SkyObject.RED_DWARF.daysUntilPeak(0.5D), 0.000001D);
        assertEquals(0.822581D, SkyObject.YELLOW_STAR.daysUntilPeak(0.0D), 0.00001D);
        assertEquals(0.461538D, SkyObject.BLUE_GIANT.daysUntilPeak(0.0D), 0.00001D);

        assertEquals(0.74625F, SkyObject.visibility(0.25F, 0.0F), 0.00001F);
        assertEquals(0.2985F, SkyObject.visibility(0.25F, 1.0F), 0.00001F);
        assertEquals(1.0F, SkyObject.visibility(0.5F, 0.0F), 0.00001F);
        assertEquals(0.4F, SkyObject.visibility(0.5F, 1.0F), 0.00001F);
        assertEquals(0.42F, SkyObject.visibility(0.0F, 0.0F), 0.00001F);
        assertEquals(0.4F, SkyObject.visibility(0.5F, 2.0F), 0.00001F);
    }

    @Test
    void targetUsesTheSpyglassToleranceAndChoosesTheClosestObject() {
        double turn = 0.0D;
        Vec3 red = SkyObject.RED_DWARF.direction(turn);
        assertSame(SkyObject.RED_DWARF, SkyObject.target(red, turn));

        // The cone is max(1.5 degrees, atan(size * 1.2 / 100)): 3.43 degrees for the Red Dwarf.
        Vec3 axis = perpendicular(red);
        double redTolerance = Math.toDegrees(Math.max(Math.toRadians(1.5D), Math.atan(5.0D * 1.2D / 100.0D)));
        assertTrue(redTolerance > 3.4D && redTolerance < 3.5D, "red tolerance " + redTolerance);
        assertSame(SkyObject.RED_DWARF, SkyObject.target(rotate(red, axis, Math.toRadians(redTolerance - 0.2D)), turn));
        assertNull(SkyObject.target(rotate(red, axis, Math.toRadians(redTolerance + 0.2D)), turn));

        Vec3 singularity = SkyObject.SINGULARITY.direction(turn);
        Vec3 singAxis = perpendicular(singularity);
        double tolerance = Math.toDegrees(Math.atan(11.0D * 1.2D / 100.0D));
        assertTrue(tolerance > 7.0D && tolerance < 8.0D, "tolerance " + tolerance);
        assertSame(
            SkyObject.SINGULARITY,
            SkyObject.target(rotate(singularity, singAxis, Math.toRadians(tolerance - 0.3D)), turn));
        assertNull(SkyObject.target(rotate(singularity, singAxis, Math.toRadians(tolerance + 0.3D)), turn));
        assertNull(SkyObject.target(null, turn));
        assertNull(SkyObject.target(Vec3.createVectorHelper(0.0D, -1.0D, 0.0D), turn));
        // Minimum tolerance of 1.5 degrees applies to the smallest object (Neutron Star: 2.4 degrees).
        Vec3 neutron = SkyObject.NEUTRON_STAR.direction(turn);
        double neutronTolerance = Math.toDegrees(Math.max(Math.toRadians(1.5D), Math.atan(3.5D * 1.2D / 100.0D)));
        assertSame(
            SkyObject.NEUTRON_STAR,
            SkyObject.target(rotate(neutron, perpendicular(neutron), Math.toRadians(neutronTolerance - 0.2D)), turn));
        assertNull(
            SkyObject.target(rotate(neutron, perpendicular(neutron), Math.toRadians(neutronTolerance + 0.2D)), turn));
    }

    private static Vec3 perpendicular(Vec3 direction) {
        Vec3 up = Math.abs(direction.yCoord) > 0.98D ? Vec3.createVectorHelper(1.0D, 0.0D, 0.0D)
            : Vec3.createVectorHelper(0.0D, 1.0D, 0.0D);
        return up.crossProduct(direction)
            .normalize();
    }

    private static Vec3 rotate(Vec3 vector, Vec3 axis, double angle) {
        // Rodrigues rotation formula.
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        double dot = axis.dotProduct(vector);
        Vec3 cross = axis.crossProduct(vector);
        return Vec3.createVectorHelper(
            vector.xCoord * cos + cross.xCoord * sin + axis.xCoord * dot * (1.0D - cos),
            vector.yCoord * cos + cross.yCoord * sin + axis.yCoord * dot * (1.0D - cos),
            vector.zCoord * cos + cross.zCoord * sin + axis.zCoord * dot * (1.0D - cos));
    }

    @Test
    void nameKeyAndIdAreStable() {
        for (SkyObject object : SkyObject.values()) {
            assertEquals("scc.sky." + object.id(), object.nameKey());
            assertEquals(object.id(), object.toString());
            assertNotNull(object.tier());
        }
    }
}
