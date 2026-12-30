package io.github.miguelsilvaporto.sccport.cradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.assembly.AssemblyMath;

/**
 * Pure numbers of the Stellar Cradle renderer and window against the formulas of Super Cool
 * Calculator 1.7.3 (client/star/{StellarCradleRenderer,CradleShow,StarFx}.java and
 * client/screen/{StellarCradleScreen,StarForgeScreen,StarFx}.java).
 */
class CradleFxTest {

    private static final double EPS = 1.0E-9D;

    private static void close(double expected, double actual, String what) {
        assertEquals(expected, actual, EPS, what);
    }

    private static void close(double expected, double actual, double eps) {
        assertEquals(expected, actual, eps);
    }

    private static void close(int expected, int actual) {
        assertEquals(expected, actual);
    }

    private static int refMix(int from, int to, float amount) {
        float a = Math.max(0.0F, Math.min(1.0F, amount));
        int result = 0;
        for (int shift = 0; shift < 24; shift += 8) {
            int left = from >> shift & 0xFF;
            int right = to >> shift & 0xFF;
            result |= (int) (left * (1.0F - a) + right * a) << shift;
        }
        return result;
    }

    private static double refEase(double t) {
        t = Math.max(0.0D, Math.min(1.0D, t));
        return 1.0D - Math.pow(1.0D - t, 3.0D);
    }

    private static double refClassRadius(Stage stage) {
        switch (stage) {
            case COLLAPSE:
            case BLACK_HOLE:
                return 0.7D;
            case PULSAR:
                return 0.22D;
            case RED_DWARF:
                return 0.36D;
            case YELLOW_STAR:
                return 0.55D;
            case BLUE_GIANT:
            case SUPERNOVA:
                return 0.85D;
            default:
                return 0.3D;
        }
    }

    @Test
    void focusScaleRadiusColourAndOpacityMatchTheOriginal() {
        assertEquals(2.55D, CradleFx.focusY(3), EPS);
        assertEquals(3.25D, CradleFx.focusY(5), EPS);
        assertEquals(3.95D, CradleFx.focusY(7), EPS);
        assertEquals(1.0D, CradleFx.scaleOf(3), EPS);
        assertEquals(1.7D, CradleFx.scaleOf(5), EPS);
        assertEquals(2.3D, CradleFx.scaleOf(7), EPS);
        for (Stage stage : Stage.values()) {
            assertEquals(refClassRadius(stage), CradleFx.classRadius(stage), EPS, stage.name());
        }

        // Ignition uses the target colour and grows with the finer of time and ignitePermille.
        assertEquals(Stage.YELLOW_STAR.colour(), CradleFx.colour(Stage.IGNITING, Stage.YELLOW_STAR, 0.0D));
        double r = 0.04D + 0.36D * 0.8D * refEase(0.5D);
        close(r, CradleFx.radius(Stage.IGNITING, Stage.RED_DWARF, 30.0D, 1000), "igniting red at 30 ticks");
        close(0.04D, CradleFx.radius(Stage.IGNITING, Stage.RED_DWARF, 0.0D, 500), "igniting starts small");
        close(
            0.04D + 0.55D * 0.8D * refEase(0.3D),
            CradleFx.radius(Stage.IGNITING, Stage.YELLOW_STAR, 30.0D, 250),
            "igniting limited by permille");

        // Supernova colour: blue giant mixed to white with (since / 200)^2.
        int blue = Stage.BLUE_GIANT.colour();
        assertEquals(blue, CradleFx.colour(Stage.SUPERNOVA, Stage.EMPTY, 0.0D));
        assertEquals(refMix(blue, 0xFFFFFF, 0.25F), CradleFx.colour(Stage.SUPERNOVA, Stage.EMPTY, 100.0D));
        assertEquals(0xFFFFFF, CradleFx.colour(Stage.SUPERNOVA, Stage.EMPTY, 200.0D));
        assertEquals(0xFFFFFF, CradleFx.colour(Stage.SUPERNOVA, Stage.EMPTY, 300.0D));
        // Radius: +35 % over 200 ticks, spikes x2.2 in the last 14 ticks.
        close(0.85D, CradleFx.radius(Stage.SUPERNOVA, Stage.EMPTY, 0.0D, 0), "supernova start");
        close((0.85D * 1.35D) * 2.2D, CradleFx.radius(Stage.SUPERNOVA, Stage.EMPTY, 200.0D, 0), "supernova end");
        close(
            0.85D * (1.0D + 0.35D * 0.95D) * (1.0D + 1.2D * (2.0D / 7.0D) * (2.0D / 7.0D)),
            CradleFx.radius(Stage.SUPERNOVA, Stage.EMPTY, 190.0D, 0),
            "supernova spike");
        close(Stage.RED_DWARF.colour(), CradleFx.colour(Stage.RED_DWARF, Stage.BLUE_GIANT, 50.0D));
        assertEquals(0.36D, CradleFx.radius(Stage.RED_DWARF, Stage.EMPTY, 50.0D, 0), EPS);
        assertEquals(1.0F, CradleFx.stageOpacity(true), 0.0F);
        assertEquals(0.45F, CradleFx.stageOpacity(false), 0.0F);
    }

    @Test
    void starPulsarHoleAfterglowAndCollapseMatchTheOriginal() {
        assertEquals(0.0F, CradleFx.starRotation(500.0D, false), 0.0F);
        assertEquals((float) (AssemblyMath.wrap(500.0D) * 0.03D), CradleFx.starRotation(500.0D, true), 1.0E-6F);
        assertEquals(1.0F, CradleFx.starPulse(10.0D, false), 0.0F);
        assertEquals(1.0F + 0.04F * (float) Math.sin(10.0D * 0.07D), CradleFx.starPulse(10.0D, true), 1.0E-6F);
        assertEquals(1.0F, CradleFx.starAlpha(1.0F, Stage.RED_DWARF, true, 3.0D, false), 0.0F);
        float shaking = 0.75F + 0.25F * (float) Math.abs(Math.sin(3.0D * 0.9D) * Math.sin(3.0D * 0.37D));
        assertEquals(shaking, CradleFx.starAlpha(1.0F, Stage.RED_DWARF, true, 3.0D, true), 1.0E-6F);
        assertEquals(1.0F, CradleFx.starAlpha(1.0F, Stage.SUPERNOVA, true, 3.0D, true), 0.0F);
        assertEquals(refMix(0x123456, 0xFFFFFF, 0.4F), CradleFx.starMixColour(0x123456));

        // Supernova barrier ring: low while barrier < min(1, since/160).
        assertFalse(CradleFx.supernovaBarrierLow(0.0D, 0));
        assertTrue(CradleFx.supernovaBarrierLow(1.0D, 0));
        assertFalse(CradleFx.supernovaBarrierLow(160.0D, 1000));
        assertTrue(CradleFx.supernovaBarrierLow(159.0D, 900));
        assertFalse(CradleFx.supernovaBarrierLow(159.0D, 1000));
        assertEquals(16738906, CradleFx.supernovaRingColour(true));
        assertEquals(9429247, CradleFx.supernovaRingColour(false));
        float pulse = 0.8F + 0.2F * (float) Math.sin(2.0D * 1.3D);
        assertEquals(pulse, CradleFx.supernovaRingPulse(2.0D, true), 1.0E-6F);
        assertEquals(1.0F, CradleFx.supernovaRingPulse(2.0D, false), 0.0F);
        assertEquals((0.15F + 0.5F * 0.25F) * pulse, CradleFx.supernovaRingAlpha(250, pulse), 1.0E-6F);
        assertEquals(0.3F * 0.25F * pulse, CradleFx.supernovaFlatAlpha(250, pulse), 1.0E-6F);

        // Pulsar pulse and tilted jet axis.
        assertEquals(1.0F, CradleFx.pulsarWave(0.0D, true), 1.0E-6F);
        assertEquals((float) Math.pow(0.5D, 1.5D), CradleFx.pulsarWave(10.0D, true), 1.0E-6F);
        assertEquals(0.0F, CradleFx.pulsarWave(20.0D, true), 0.0F);
        assertEquals(0.5F, CradleFx.pulsarWave(10.0D, false), 0.0F);
        double[] axis = new double[3];
        CradleFx.pulsarAxis(0.0D, true, axis);
        double tilt = Math.toRadians(35.0D);
        double ax = Math.cos(0.0D) * Math.sin(tilt) + 0.15D;
        double ay = Math.cos(tilt);
        double az = Math.sin(0.0D) * Math.sin(tilt);
        double len = Math.sqrt(ax * ax + ay * ay + az * az);
        close(ax / len, axis[0], "axis x");
        close(ay / len, axis[1], "axis y");
        close(az / len, axis[2], "axis z");
        close(0.22D * 2.3D * 3.0D + 0.4D * 1.6D * 2.3D, CradleFx.pulsarGlowRadius(2.3D, 0.4D), "pulsar glow");
        assertEquals((0.3F + 0.5F * 0.4F) * 0.9F, CradleFx.pulsarGlowAlpha(0.4F, 0.9F), 1.0E-6F);
        close(0.22D * 2.3D * 1.3D, CradleFx.pulsarPlasmaRadius(2.3D), "pulsar plasma");
        close(0.22D * 2.3D, CradleFx.pulsarCoreRadius(2.3D), "pulsar core");

        // Black hole.
        close(2.0D, CradleFx.holeRadius(1000, false, 1.0D), "hole full life");
        close(
            (1.55D + 0.45D * 0.5D) * 1.2D * (1.0D + (2.3D - 1.0D) * 0.75D),
            CradleFx.holeRadius(500, true, 2.3D),
            "hole merged huge");
        close(3.5D, CradleFx.holeRotation(10.0D, true), "hole rotation");
        assertEquals(0.0D, CradleFx.holeRotation(10.0D, false), 0.0D);
        assertEquals(5, CradleFx.holeFrame(101.5D), "hole frame wraps at 32");
        assertEquals(14, CradleFx.holeFrame(14.25D));
        assertEquals(0.25F, CradleFx.holeFrameBlend(14.25D), 1.0E-6F);
        float holeAlpha = 0.45F * 1.0F;
        assertEquals(holeAlpha, CradleFx.holeAlpha(2, 1.0F, false, 0.0D, true), 1.0E-6F);
        assertEquals(0.2F, CradleFx.holeAlpha(0, 1.0F, false, 0.0D, true), 1.0E-6F);
        float dyingHole = 1.0F * (0.7F + 0.3F * (float) Math.abs(Math.sin(2.0D * 0.6D)));
        assertEquals(0.2F * dyingHole, CradleFx.holeAlpha(0, 1.0F, true, 2.0D, true), 1.0E-6F);

        close(1.0D, CradleFx.collapseRemaining(0.0D), "collapse start");
        close(0.5D, CradleFx.collapseRemaining(36.0D), "collapse half");
        close(0.0D, CradleFx.collapseRemaining(72.0D), "collapse end");
        close(0.0D, CradleFx.collapseRemaining(100.0D), "collapse after end");

        // Afterglow.
        assertTrue(CradleFx.afterglowActive(0.0D, true));
        assertTrue(CradleFx.afterglowActive(40.0D, true));
        assertFalse(CradleFx.afterglowActive(40.1D, true));
        assertFalse(CradleFx.afterglowActive(-0.1D, true));
        assertFalse(CradleFx.afterglowActive(10.0D, false));
        assertEquals(refMix(0x336699, 0xFFFFFF, 0.5F), CradleFx.afterglowColour(1, 0x336699));
        assertEquals(15135999, CradleFx.afterglowColour(3, 0x336699));
        assertEquals(16742986, CradleFx.afterglowColour(4, 0x336699));
        assertEquals(16756312, CradleFx.afterglowColour(5, 0x336699));
        assertEquals(16756312, CradleFx.afterglowColour(6, 0x336699));
        assertEquals(16756312, CradleFx.afterglowColour(7, 0x336699));
        assertTrue(CradleFx.afterglowBig(3));
        assertTrue(CradleFx.afterglowBig(4));
        assertFalse(CradleFx.afterglowBig(2));
        close(1.0D - 3.0D / 12.0D, CradleFx.afterglowFlashAlpha(3.0D), "flash alpha");
        close(5.0D * (0.6D + 0.4D * 0.75D), CradleFx.afterglowFlashRadius(3.0D, 4), "big flash radius");
        close(1.8D * (0.6D + 0.4D * 0.75D), CradleFx.afterglowFlashRadius(3.0D, 2), "small flash radius");
        close(0.5D + 9.0D * Math.sqrt(0.5D), CradleFx.afterglowShockRadius(20.0D, 3), "big shock radius");
        close(0.5D + 5.0D * Math.sqrt(0.5D), CradleFx.afterglowShockRadius(20.0D, 2), "small shock radius");
        close((float) Math.pow(0.5D, 1.5D), CradleFx.afterglowShockAlpha(20.0D), "shock alpha");
    }

    @Test
    void smallFormedBeamsRingsAndCompanionsMatchTheOriginal() {
        close(42.0D, CradleFx.formationSince(1050.0D, 1008L), "formation since");
        close(0.0D, CradleFx.formationEase(-5.0D, true), "formation start");
        close(refEase(0.5D), CradleFx.formationEase(12.0D, true), "formation half");
        close(1.0D, CradleFx.formationEase(24.0D, true), "formation end");
        close(1.0D, CradleFx.formationEase(5.0D, false), "formation still");
        close(0.0D, CradleFx.coilEase(0.0D, true), "coil start");
        close(refEase(0.5D), CradleFx.coilEase(12.0D, true), "coil half");
        close(1.0D, CradleFx.coilEase(24.0D, true), "coil end");
        close(1.0D, CradleFx.coilEase(5.0D, false), "coil still");
        close(70.0D, CradleFx.coilSpinDegrees(100.0D, 2, true, true), "coil spin live");
        close(220.0D, CradleFx.coilSpinDegrees(100.0D, 2, false, true), "coil spin idle");
        close(0.0D, CradleFx.coilSpinDegrees(100.0D, 2, true, false), "coil spin still");

        assertEquals(-0.75D, CradleFx.coilFootX(0), 0.0D);
        assertEquals(1.75D, CradleFx.coilFootX(1), 0.0D);
        assertEquals(-0.75D, CradleFx.coilFootZ(0), 0.0D);
        assertEquals(-0.75D, CradleFx.coilFootZ(1), 0.0D);
        assertEquals(1.75D, CradleFx.coilFootZ(2), 0.0D);
        assertEquals(0.6875D, CradleFx.coilFootY(), 0.0D);
        assertEquals(0.6875D + 1.84375D, CradleFx.coilTipY(), 0.0D);
        assertEquals(1.75D, CradleFx.coilTipX(2), 0.0D);
        assertEquals(1.75D, CradleFx.coilTipZ(2), 0.0D);
        // Great tips: reach + 0.5, pillarHeight + 1.02.
        assertEquals(-1.5D, CradleFx.greatTipX(5, 0), 0.0D);
        assertEquals(-1.5D, CradleFx.greatTipZ(5, 0), 0.0D);
        assertEquals(3.02D, CradleFx.greatTipY(5, 0), 0.0D);
        assertEquals(3.5D, CradleFx.greatTipX(7, 2), 0.0D);
        assertEquals(3.5D, CradleFx.greatTipZ(7, 2), 0.0D);
        assertEquals(2.2D, CradleFx.crystalLift(5), 0.0D);
        assertEquals(3.2D, CradleFx.crystalLift(7), 0.0D);
        assertEquals(3.02D + 2.2D, CradleFx.crystalY(5, 0), 0.0D);

        int red = Stage.RED_DWARF.colour();
        assertEquals(
            AssemblyMath.scale(red, 0.85F),
            CradleFx.smallBaseTint(Stage.RED_DWARF, Stage.EMPTY, 0.0D, true, 0.0D, false));
        assertEquals(
            AssemblyMath.scale(6539504, 0.6F),
            CradleFx.smallBaseTint(Stage.EMPTY, Stage.EMPTY, 0.0D, false, 0.0D, false));
        int superMid = CradleFx.colour(Stage.SUPERNOVA, Stage.EMPTY, 100.0D);
        assertEquals(
            AssemblyMath.scale(superMid, 0.85F),
            CradleFx.smallBaseTint(Stage.SUPERNOVA, Stage.EMPTY, 100.0D, true, 0.0D, false));
        assertEquals(Stage.YELLOW_STAR.colour(), CradleFx.greatBaseTint(Stage.IGNITING, Stage.YELLOW_STAR, 0.0D, true));
        assertEquals(16756312, CradleFx.greatBaseTint(Stage.BLACK_HOLE, Stage.BLACK_HOLE, 0.0D, true));
        assertEquals(6539504, CradleFx.greatBaseTint(Stage.RED_DWARF, Stage.EMPTY, 0.0D, false));

        // Beams use colour(core, since) mixed 35 % toward white; black hole overrides blue.
        assertEquals(refMix(red, 0xFFFFFF, 0.35F), CradleFx.beamColour(Stage.RED_DWARF, Stage.EMPTY, 0.0D));
        assertEquals(
            refMix(refMix(4161010, 0xFFFFFF, 0.25F), 0xFFFFFF, 0.35F),
            CradleFx.beamColour(Stage.SUPERNOVA, Stage.EMPTY, 100.0D));
        assertEquals(11563263, CradleFx.beamColour(Stage.BLACK_HOLE, Stage.BLACK_HOLE, 100.0D));
        assertTrue(CradleFx.beamActive(Stage.IGNITING));
        assertTrue(CradleFx.beamActive(Stage.SUPERNOVA));
        assertTrue(CradleFx.beamActive(Stage.COLLAPSE));
        assertFalse(CradleFx.beamActive(Stage.RED_DWARF));
        close(
            (float) (-AssemblyMath.wrap(10.0D) * 0.3D),
            CradleFx.beamScroll(10.0D, true, Stage.SUPERNOVA),
            "beam scroll active");
        close(
            (float) (-AssemblyMath.wrap(10.0D) * 0.08D),
            CradleFx.beamScroll(10.0D, true, Stage.RED_DWARF),
            "beam scroll");
        close(0.0D, CradleFx.beamScroll(10.0D, false, Stage.RED_DWARF), "beam scroll still");
        close(0.8F + 0.2F * (float) Math.sin(10.0D * 1.7D + 2 * 2.1D), CradleFx.beamPulse(10.0D, 2, true), 1.0E-6F);
        close(1.0F, CradleFx.beamPulse(10.0D, 2, false), 0.0F);
        assertEquals(0.12F, CradleFx.beamWidth(Stage.IGNITING), 0.0F);
        assertEquals(0.05F, CradleFx.beamWidth(Stage.RED_DWARF), 0.0F);
        close(0.1D, CradleFx.beamStopDistance(0.5D, 2.0D), "beam stop minimum");
        close(4.4D, CradleFx.beamStopDistance(5.0D, 0.75D), "beam stop");

        // Rings.
        close(0.66D, CradleFx.ringRadius(Stage.RED_DWARF, 0.36D, 1.0D), "ring red");
        close(0.4D, CradleFx.ringRadius(Stage.EMPTY, 0.3D, 1.0D), "ring empty");
        close(0.7D * 1.7D, CradleFx.ringRadius(Stage.PULSAR, 0.22D * 1.7D, 1.7D), "ring pulsar");
        close(
            1.8D * (1.0D + (2.3D - 1.0D) * 0.3D),
            CradleFx.ringRadius(Stage.BLACK_HOLE, 0.7D * 2.3D, 2.3D),
            "ring hole");
        assertEquals(0.3D, CradleFx.ringSpeed(Stage.EMPTY), 0.0D);
        assertEquals(2.5D, CradleFx.ringSpeed(Stage.BLACK_HOLE), 0.0D);
        assertEquals(4.0D, CradleFx.ringSpeed(Stage.SUPERNOVA), 0.0D);
        assertEquals(1.2D, CradleFx.ringSpeed(Stage.RED_DWARF), 0.0D);
        close(10.0D * 1.2D % 360.0D, CradleFx.ringTurn(10.0D, Stage.RED_DWARF, true), "ring turn");
        close(20.0F, CradleFx.ringTurn(10.0D, Stage.RED_DWARF, false), 0.0D);
        close(1.0D, CradleFx.ringScaleFactor(0), 0.0D);
        close(0.92D, CradleFx.ringScaleFactor(1), 0.0D);
        close(0.84D, CradleFx.ringScaleFactor(2), 0.0D);
        close(18.0D, CradleFx.ringTiltDegrees(0, 5.0D, false), "ring tilt 0");
        close(72.0D + 5.0D * Math.sin(5.0D * 0.03D + 1.0D), CradleFx.ringTiltDegrees(1, 5.0D, true), "ring tilt 1");
        close(45.0D, CradleFx.ringTiltDegrees(2, 5.0D, false), "ring tilt 2");
        close(10.0D * 1.2D * -1.35D + 60.0D, CradleFx.ringYawDegrees(1, 10.0D, Stage.RED_DWARF, true), "ring yaw");
        close(20.0D, CradleFx.ringTurn(10.0D, Stage.RED_DWARF, false), "ring still turn");

        // Companions.
        assertEquals(0, CradleFx.companionCount(1));
        assertEquals(2, CradleFx.companionCount(3));
        assertEquals(5, CradleFx.companionCount(6));
        close(2.0D + 0.9D, CradleFx.companionOrbitRadius(2, Stage.RED_DWARF, 10.0D), "orbit");
        close(
            (3.0D + 0.9D) * (0.35D + 0.65D * 0.25D),
            CradleFx.companionOrbitRadius(3, Stage.COLLAPSE, 54.0D),
            "collapse orbit");
        int count = 2;
        double angle = 10.0D * 0.022D + 1 * (Math.PI * 2.0D / count);
        close(angle, CradleFx.companionAngle(10.0D, Stage.RED_DWARF, true, 1, count), "companion angle");
        close(
            0.5D + 1 * (Math.PI * 2.0D / count),
            CradleFx.companionAngle(10.0D, Stage.RED_DWARF, false, 1, count),
            "companion still angle");
        close(3.25D + Math.sin(angle + 1) * 0.35D, CradleFx.companionY(3.25D, angle, 1), "companion y");
        close(0.5D + Math.cos(angle) * 3.0D, CradleFx.companionX(0.5D, angle, 3.0D), "companion x");
        close(0.5D + Math.sin(angle) * 3.0D, CradleFx.companionZ(0.5D, angle, 3.0D), "companion z");
        close(0.32D, CradleFx.companionBaseRadius(Stage.BLACK_HOLE), "companion hole radius");
        close(Math.max(0.2D, 0.36D * 0.5D), CradleFx.companionBaseRadius(Stage.RED_DWARF), "companion red radius");
        assertEquals(12576511, CradleFx.companionColour(Stage.PULSAR, Stage.EMPTY, 0.0D, red));
        assertEquals(16756312, CradleFx.companionColour(Stage.COLLAPSE, Stage.EMPTY, 0.0D, red));
        assertEquals(red, CradleFx.companionColour(Stage.RED_DWARF, Stage.EMPTY, 0.0D, red));
        close((float) (10.0D * 0.04D + 2.0D), CradleFx.companionRotation(10.0D, 2, true), "companion rotation");
        close(0.0D, CradleFx.companionRotation(10.0D, 2, false), 0.0D);
    }

    @Test
    void cradleShowNumbersMatchTheOriginal() {
        assertEquals(3, CradleFx.showShockCount(5));
        assertEquals(5, CradleFx.showShockCount(7));
        close(2.0D + 1.1D, CradleFx.showShockBaseRadius(2, 5), "show base radius");
        close(3.0D + 1.3D, CradleFx.showShockBaseRadius(3, 7), "show base radius huge");
        double base = 3.0D + 1.3D;
        close(base * (1.0D - 1 * 0.12D) + 0.3D, CradleFx.showShockRadius(base, 1), "shock radius 1");
        close(base * (1.0D - 2 * 0.12D), CradleFx.showShockRadius(base, 2), "shock radius 2");
        close(0.045D * (1.0D + 1 * 0.25D), CradleFx.showShockSpeed(Stage.SUPERNOVA, true, 1), "shock speed supernova");
        close(0.014D * (1.0D + 2 * 0.25D), CradleFx.showShockSpeed(Stage.RED_DWARF, true, 2), "shock speed live");
        close(0.004D * (1.0D + 3 * 0.25D), CradleFx.showShockSpeed(Stage.EMPTY, false, 3), "shock speed empty");
        assertEquals(1.0D, CradleFx.showShockDirection(0), 0.0D);
        assertEquals(-1.4D, CradleFx.showShockDirection(1), 0.0D);
        close(360.0D * 2 / 5.0D, CradleFx.showShockYawDegrees(2, 5), "shock yaw");
        close(10.0D * 0.1D * -1.4D, CradleFx.showShockSpinDegrees(10.0D, true, 1), "shock spin");
        close(
            24.0D + (26.0D * 3) % 70.0D + 4.0D * Math.sin(10.0D * 0.02D + 3),
            CradleFx.showShockTiltDegrees(3, 10.0D, true, true),
            "shock tilt");
        close(24.0D + (26.0D * 3) % 70.0D, CradleFx.showShockTiltDegrees(3, 10.0D, false, true), "shock tilt still");
        close(
            AssemblyMath.wrap(10.0D) * 0.014D * (1.0D + 2 * 0.25D) + 2.0D,
            CradleFx.showShockYawRadians(10.0D, true, Stage.RED_DWARF, true, 2),
            "shock yaw rad");
        close(2.0D, CradleFx.showShockYawRadians(10.0D, false, Stage.RED_DWARF, true, 2), "shock yaw rad still");

        assertEquals(12576511, CradleFx.showColour(Stage.PULSAR, 0x123456, true));
        assertEquals(16756312, CradleFx.showColour(Stage.COLLAPSE, 0x123456, true));
        assertEquals(0x123456, CradleFx.showColour(Stage.RED_DWARF, 0x123456, true));
        assertEquals(6539504, CradleFx.showColour(Stage.RED_DWARF, 0x123456, false));
        assertEquals(refMix(0x123456, 0xFFFFFF, 0.2F), CradleFx.showGlowColour(Stage.RED_DWARF, 0x123456));
        assertEquals(11563263, CradleFx.showGlowColour(Stage.BLACK_HOLE, 16756312));
        assertEquals(1.0F, CradleFx.showOpacity(true), 0.0F);
        assertEquals(0.35F, CradleFx.showOpacity(false), 0.0F);

        close(5.2D, CradleFx.showPlasmaRadius(true, true), "plasma huge hole");
        close(4.4D, CradleFx.showPlasmaRadius(true, false), "plasma huge");
        close(3.3D, CradleFx.showPlasmaRadius(false, true), "plasma small");
        assertEquals(16751164, CradleFx.showPlasmaColour(true, 0x123456));
        assertEquals(0x123456, CradleFx.showPlasmaColour(false, 0x123456));
        assertEquals(0.75F, CradleFx.showPlasmaAlpha(true), 0.0F);
        assertEquals(0.4F, CradleFx.showPlasmaAlpha(false), 0.0F);
        close(12.0D, CradleFx.showPlasmaTiltXDegrees(true, 0), 0.0D);
        close(6.0D, CradleFx.showPlasmaTiltXDegrees(false, 0), 0.0D);
        close(9.0D, CradleFx.showPlasmaTiltXDegrees(false, 1), 0.0D);
        close(8.0D, CradleFx.showPlasmaTiltZDegrees(true), 0.0D);
        close(0.0D, CradleFx.showPlasmaTiltZDegrees(false), 0.0D);
        close(10.0D * 0.08D, CradleFx.showPlasmaYawRadians(10.0D, true, 0), "plasma yaw");
        close(-10.0D * 0.13D, CradleFx.showPlasmaYawRadians(10.0D, true, 1), "plasma yaw 1");
        close(0.0D, CradleFx.showPlasmaYawRadians(10.0D, false, 1), "plasma yaw still");

        close(0.75D, CradleFx.showCrystalRadius(true, 0), 0.0D);
        close(0.65D, CradleFx.showCrystalRadius(true, 1), 0.0D);
        close(0.55D, CradleFx.showCrystalRadius(false, 0), 0.0D);
        close(10.0D * 0.04D, CradleFx.showCrystalYawRadians(10.0D, true, 0, 0), "crystal yaw 0");
        close(-10.0D * 0.04D * -1.5D, CradleFx.showCrystalYawRadians(10.0D, true, 1, 1), "crystal yaw 1");
        close(0.0D, CradleFx.showCrystalYawRadians(10.0D, false, 1, 1), "crystal yaw still");
        close(70.0D, CradleFx.showCrystalTiltDegrees(1), 0.0D);
        close(0.0D, CradleFx.showCrystalTiltDegrees(0), 0.0D);
        close(
            1.0D + 0.07D * Math.sin(10.0D * 0.11D) + 0.04D * Math.sin(10.0D * 0.37D),
            CradleFx.showCrystalPulse(10.0D, true),
            "crystal pulse");
        close(1.0D, CradleFx.showCrystalPulse(10.0D, false), 0.0D);
        close(1.0D, CradleFx.showCrystalGlowRadius(true), 0.0D);
        close(0.75D, CradleFx.showCrystalGlowRadius(false), 0.0D);
        close(0.34D, CradleFx.showOctaSize(true), 0.0D);
        close(0.26D, CradleFx.showOctaSize(false), 0.0D);
        close(10.0D * 0.07D + 2.0D, CradleFx.showOctaRotation(10.0D, true, 2), "octa rot");
        close(2.0D, CradleFx.showOctaRotation(10.0D, false, 2), "octa rot still");
        close(Math.sin(10.0D * 0.06D + 2 * 1.6D) * 0.12D, CradleFx.showCrystalBob(10.0D, true, 2), "crystal bob");
        close(0.0D, CradleFx.showCrystalBob(10.0D, false, 2), 0.0D);

        assertEquals(44, CradleFx.showDustCount(true, false));
        assertEquals(90, CradleFx.showDustCount(true, true));
        assertEquals(18, CradleFx.showDustCount(false, false));
        assertEquals(36, CradleFx.showDustCount(false, true));
        close(0.0022D, CradleFx.showDustSpeed(Stage.RED_DWARF), 0.0D);
        close(0.0045D, CradleFx.showDustSpeed(Stage.PULSAR), 0.0D);
        close(
            (10.0D * 0.0022D + 4.0D / 44.0D) % 1.0D,
            CradleFx.showDustFrac(10.0D, true, 4, 44, Stage.RED_DWARF),
            "dust frac");
        close(
            (0.3D + 4.0D / 44.0D) % 1.0D,
            CradleFx.showDustFrac(10.0D, false, 4, 44, Stage.RED_DWARF),
            "dust frac still");
        double frac = 0.4D;
        double sq = frac * frac;
        double orbit = (2.0D + 1.2D + 0.6D * (4 % 3)) * (1.0D - sq) + 0.6D * 0.9D * sq;
        close(orbit, CradleFx.showDustOrbitRadius(2, 0.9D, 4, frac), "dust orbit");
        close(4 * 2.399963D + frac * 7.5D + 0.0D, CradleFx.showDustAngle(4, frac), "dust angle");
        close(
            0.7D + (3.25D - 0.7D) * Math.pow(frac, 0.65D) + Math.sin(4 * 3.7D) * 0.35D * (1.0D - frac),
            CradleFx.showDustY(3.25D, frac, 4),
            "dust y");
        close(
            (float) Math.sin(Math.PI * Math.min(1.0D, frac * 1.05D)) * 0.9F,
            CradleFx.showDustAlpha(frac, Stage.RED_DWARF),
            1.0E-6F);
        close(
            (float) Math.sin(Math.PI * Math.min(1.0D, frac * 1.05D)) * 0.9F * 0.7F,
            CradleFx.showDustAlpha(frac, Stage.BLACK_HOLE),
            1.0E-6F);
        close(0.07D + 0.05D * (4 % 3), CradleFx.showDustHalf(4), 0.0F);
        assertEquals(0xFFFFFF, CradleFx.showDustColour(4, 0x123456));
        assertEquals(0x123456, CradleFx.showDustColour(3, 0x123456));

        assertEquals(12, CradleFx.showConstellationCount(false));
        assertEquals(22, CradleFx.showConstellationCount(true));
        double[][] small = CradleFx.showConstellationNodes(5);
        double[][] big = CradleFx.showConstellationNodes(7);
        assertEquals(12, small.length);
        assertEquals(22, big.length);
        close(1.624890915237374D, small[0][0], "constellation node 0 x");
        close(-2.0954254955101463D, small[0][1], "constellation node 0 z");
        close(-1.2021469455370908D, small[11][0], "constellation node 11 x");
        close(-2.419828283549026D, big[0][0], "constellation huge node 0 x");
        close(0.7301056744021525D, big[21][1], "constellation huge last z");
        close(0.5D, CradleFx.showConstellationPulse(10.0D, false, 2), 0.0D);
        close(
            Math.sin(10.0D * 0.06D - 2 * 0.7D) * 0.5D + 0.5D,
            CradleFx.showConstellationPulse(10.0D, true, 2),
            "constellation pulse");
        close((0.28F + 0.45F * 0.5F) * 0.9F, CradleFx.showConstellationLineAlpha(10.0D, false, 2, 0.9F), 1.0E-6F);
        close((0.1F + 0.08F * (2 % 3) + 0.05F * 0.5F), CradleFx.showConstellationStarHalf(2, 0.5F), 1.0E-6F);
        close(0.6F + 0.4F * 0.5F, CradleFx.showConstellationStarAlpha(0.5F), 1.0E-6F);
        assertEquals(0xFFFFFF, CradleFx.showConstellationStarColour(4, 0x123456));
        assertEquals(0x123456, CradleFx.showConstellationStarColour(3, 0x123456));

        assertEquals(16, CradleFx.showRayCount(false));
        assertEquals(26, CradleFx.showRayCount(true));
        close(1.4D, CradleFx.showRayFactor(Stage.RED_DWARF), 0.0D);
        close(2.0D, CradleFx.showRayFactor(Stage.YELLOW_STAR), 0.0D);
        close(3.6D, CradleFx.showRayFactor(Stage.SUPERNOVA), 0.0D);
        close(1.2D, CradleFx.showRayFactor(Stage.PULSAR), 0.0D);
        close(2.8D, CradleFx.showRayFactor(Stage.BLUE_GIANT), 0.0D);
        close(1.0D - 2.0D * (3 + 0.5D) / 16.0D, CradleFx.showRayTilt(3, 16), "ray tilt");
        double rayTilt = CradleFx.showRayTilt(3, 16);
        close(Math.sqrt(1.0D - rayTilt * rayTilt), CradleFx.showRayRing(3, 16), "ray ring");
        close(3 * 2.399963D + 10.0D * 0.012D, CradleFx.showRayAngle(10.0D, true, 3), "ray angle");
        close(
            0.55D + 0.45D * Math.sin(10.0D * 0.15D + 3 * 1.9D),
            CradleFx.showRayFlicker(10.0D, true, 3),
            "ray flicker");
        close(0.8D, CradleFx.showRayFlicker(10.0D, false, 3), 0.0D);
        close(
            0.9D * (1.0D + 1.4D * (0.5D + 0.5D * 0.8D) * 1.0D),
            CradleFx.showRayLength(0.9D, 1.4D, 0.8D, 3),
            "ray length");
        close(
            0.9D * (1.0D + 1.4D * (0.5D + 0.5D * 0.8D) * 0.6D),
            CradleFx.showRayLength(0.9D, 1.4D, 0.8D, 4),
            "ray length short");
        close(0.9D * 0.9D, CradleFx.showRayStartRadius(0.9D), "ray start");
        close(0.3D * 0.9D + 0.15D, CradleFx.showRayWidthStart(0.9D), "ray width");

        close(3.95D + 120.0D, CradleFx.showSkyBeamGlowEndY(3.95D), "sky glow end");
        close(3.95D + 220.0D, CradleFx.showSkyBeamTop(3.95D), 0.0D);
        close(3.95D + 0.6D * 0.9D, CradleFx.showSkyBeamStartY(3.95D, 0.9D), 0.0D);
        close(2.4D, CradleFx.showSkyBeamWidth(7, Stage.RED_DWARF), 1.0E-6D);
        close(1.5D * 1.6D, CradleFx.showSkyBeamWidth(5, Stage.SUPERNOVA), 1.0E-6D);
        close((float) (-AssemblyMath.wrap(10.0D) * 0.04D), CradleFx.showSkyBeamScroll(10.0D, true), "sky scroll");
        close(0.0D, CradleFx.showSkyBeamScroll(10.0D, false), "sky scroll still");

        // Fixed bolt seed when animation is off gives a still picture.
        assertEquals(0L, CradleFx.showBoltSeedBase(10.0D, false));
        assertEquals(5L, CradleFx.showBoltSeedBase(10.0D, true));
        assertEquals(5L + 2 * 7L + 1 * 13L, CradleFx.showBoltSeed(5L, 2, 1));
        assertTrue(CradleFx.showBoltVisible(0.0D, 3L, Stage.RED_DWARF));
        assertFalse(CradleFx.showBoltVisible(10.0D, 1L, Stage.RED_DWARF));
        assertTrue(CradleFx.showBoltVisible(10.0D, 1L, Stage.SUPERNOVA));
        close(0.9D * 0.8D, CradleFx.showBoltEndDistance(0.9D), "bolt end");
        assertEquals(12, CradleFx.showPulsarJetLength(7));
        assertEquals(8, CradleFx.showPulsarJetLength(5));
        double[] jet = new double[3];
        CradleFx.showPulsarJetAxis(10.0D, jet);
        double jx = Math.cos(10.0D * 0.25D) * 0.55D + 0.15D;
        double jy = 0.83D;
        double jz = Math.sin(10.0D * 0.25D) * 0.55D;
        double jl = Math.sqrt(jx * jx + jy * jy + jz * jz);
        close(jx / jl, jet[0], "jet x");
        close(jy / jl, jet[1], "jet y");
        close(jz / jl, jet[2], "jet z");
        close(-AssemblyMath.wrap(10.0D) * 0.1D, CradleFx.showPulsarJetScroll(10.0D), "jet scroll");

        assertTrue(CradleFx.showLodNear(39.9D));
        assertFalse(CradleFx.showLodNear(40.0D));
        assertTrue(CradleFx.showLodDust(39.9D));
        assertTrue(CradleFx.showLodDust(69.9D));
        assertFalse(CradleFx.showLodDust(70.0D));
        assertTrue(CradleFx.showLodConstellation(59.9D));
        assertFalse(CradleFx.showLodConstellation(60.0D));
        close(Math.sqrt(1.0D + 4.0D + 9.0D), CradleFx.cameraDistanceToCenter(1.5D, 2.5D, 3.5D), "camera distance");
    }

    @Test
    void windowStarAndBlockSeedMatchTheOriginal() {
        assertEquals(2753141145595L, CradleFx.blockSeed(10, 64, -5));
        assertEquals(-274743689213L, CradleFx.blockSeed(-1, 2, 3));
        assertEquals(-7347969, CradleFx.windowCornerColour(true));
        assertEquals(-14012096, CradleFx.windowCornerColour(false));
        close(1.5D + Math.sin(2.0D) * 0.3D, CradleFx.windowEmptyRadius(Math.sin(2.0D)), "empty radius");
        close(1.5D, CradleFx.windowEmptyRadius(0.0D), "empty radius zero");
        assertEquals(1620041983, CradleFx.windowEmptyColour());
        assertEquals(1090498136, CradleFx.windowHoleOuterColour());
        assertEquals(-1056985512, CradleFx.windowHoleMidColour());
        assertEquals(-16448758, CradleFx.windowHoleInnerColour());
        assertEquals(-520108416, CradleFx.windowHoleBandColour());
        assertEquals(-1058605825, CradleFx.windowSpiralColour());
        assertEquals(1356393206, CradleFx.windowPulsarColour());

        assertTrue(CradleFx.windowPulsarBurst(0L));
        assertTrue(CradleFx.windowPulsarBurst(19L));
        assertFalse(CradleFx.windowPulsarBurst(20L));
        assertTrue(CradleFx.windowPulsarBurst(40L));
        assertEquals(7.0D, CradleFx.windowPulsarDiscRadius(true), 0.0D);
        assertEquals(4.5D, CradleFx.windowPulsarDiscRadius(false), 0.0D);

        assertEquals(Stage.RED_DWARF.colour(), CradleFx.windowStarColour(Stage.RED_DWARF, Stage.BLUE_GIANT));
        assertEquals(Stage.YELLOW_STAR.colour(), CradleFx.windowStarColour(Stage.IGNITING, Stage.YELLOW_STAR));
        assertEquals(15135999, CradleFx.windowStarColour(Stage.SUPERNOVA, Stage.EMPTY));
        assertEquals(4161010, CradleFx.windowStarColour(Stage.BLUE_GIANT, Stage.EMPTY));
        close(6.0D, CradleFx.windowStarRadius(Stage.RED_DWARF, Stage.EMPTY, 0, 0.0D), "window red");
        close(9.0D, CradleFx.windowStarRadius(Stage.YELLOW_STAR, Stage.EMPTY, 0, 0.0D), "window yellow");
        close(13.0D, CradleFx.windowStarRadius(Stage.BLUE_GIANT, Stage.EMPTY, 0, 0.0D), "window blue");
        close(
            1.5D + 9.0D * 250.0D / 1000.0D,
            CradleFx.windowStarRadius(Stage.IGNITING, Stage.YELLOW_STAR, 250, 0.0D),
            "window igniting");
        close(
            15.0D + Math.sin(7.0D) * 1.5D,
            CradleFx.windowStarRadius(Stage.SUPERNOVA, Stage.EMPTY, 0, Math.sin(7.0D)),
            "window supernova");
        assertEquals((int) (32.0D + 96.0D * 500.0D / 1000.0D) << 24 | 9429247, CradleFx.windowBarrierColour(500));
        assertEquals(0x208FE0FF, CradleFx.windowBarrierColour(0));
        assertEquals(0x808FE0FF, CradleFx.windowBarrierColour(1000));
        assertEquals(14, CradleFx.windowGlowRadius(6.0D));
        assertEquals(9, CradleFx.windowRingRadius(6.0D));
        assertEquals(
            0x30000000 | (Stage.RED_DWARF.colour() & 0xFFFFFF),
            CradleFx.windowOuterDiscColour(Stage.RED_DWARF.colour()));
        assertEquals(
            0x70000000 | (Stage.RED_DWARF.colour() & 0xFFFFFF),
            CradleFx.windowMidDiscColour(Stage.RED_DWARF.colour()));
        assertEquals(
            0xFF000000 | (Stage.RED_DWARF.colour() & 0xFFFFFF),
            CradleFx.windowCoreDiscColour(Stage.RED_DWARF.colour()));
    }
}
