package io.github.miguelsilvaporto.sccport.assembly;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Checks the pure assembly timelines against the formulas of Super Cool Calculator 1.7.3. */
class AssemblyAnimationTest {

    private static final double EPS = 1.0E-9D;

    private static void close(double expected, double actual, String what) {
        assertEquals(expected, actual, EPS, what);
    }

    private static void close(double expected, double actual, double eps, String what) {
        assertEquals(expected, actual, eps, what);
    }

    private static double refEaseBack(double t) {
        double over = 1.4D;
        double s = t - 1.0D;
        return 1.0D + (over + 1.0D) * s * s * s + over * s * s;
    }

    private static double refEase(double t) {
        if (t < 0.0D) {
            t = 0.0D;
        }
        if (t > 1.0D) {
            t = 1.0D;
        }
        return 1.0D - Math.pow(1.0D - t, 3.0D);
    }

    private static double refClamp01(double v) {
        return v < 0.0D ? 0.0D : (v > 1.0D ? 1.0D : v);
    }

    private static final double[] MOMENTS = { 0.0D, 0.25D, 1.0D, 2.5D, 5.0D, 7.3D, 10.0D, 11.9D, 15.0D, 17.5D, 20.0D,
        22.7D, 25.0D, 28.4D, 30.0D, 33.6D, 40.5D, 55.25D, 70.75D, 99.5D };

    @Test
    void mathCurvesMixAndScaleMatchTheOriginal() {
        close(0.0D, AssemblyMath.easeBack(0.0D), "easeBack 0");
        close(1.0D, AssemblyMath.easeBack(1.0D), "easeBack 1");
        close(refEaseBack(0.5D), AssemblyMath.easeBack(0.5D), "easeBack half");
        for (double t : MOMENTS) {
            double u = t / 100.0D;
            close(refEaseBack(u), AssemblyMath.easeBack(u), "easeBack " + u);
            close(refEase(u), AssemblyMath.ease(u), "ease " + u);
            close(refEase(u - 1.0D), AssemblyMath.ease(u - 1.0D), "ease clamp " + u);
            close(refEase(u + 1.0D), AssemblyMath.ease(u + 1.0D), "ease clamp hi " + u);
        }
        // StarFx.mix truncates channels and clamps the amount.
        assertEquals(0x7F7F7F, AssemblyMath.mix(0x000000, 0xFFFFFF, 0.5F));
        assertEquals(0x808080, AssemblyMath.mix(0x000000, 0xFFFFFF, 0.502F) & 0xFFFFFF);
        assertEquals(0x000000, AssemblyMath.mix(0x000000, 0xFFFFFF, -0.5F));
        // Different channels.
        assertEquals(0x123456, AssemblyMath.mix(0x000000, 0x123456, 1.0F));
        // scale rounds and caps at 255.
        assertEquals(0x80FF00, AssemblyMath.scale(0x40C000, 2.0F));
        // wrap is modulo 720000.
        close(5.25D, AssemblyMath.wrap(720005.25D), "wrap");
    }

    @Test
    void smallHarvesterFoldShockwaveSparklesAndGimbalMatchTheOriginal() {
        for (double since : MOMENTS) {
            double t = refClamp01(since / 30.0D);
            double base = -85.0D + 61.0D * refEaseBack(t);
            close(base, HarvesterAssembly.smallArmBasePitchDegrees(since, true), "small arm base " + since);
            for (int arm = 0; arm < 4; arm++) {
                double time = 123.4D + since;
                double working = base + 4.0D * Math.sin(time * 0.2D + arm * 1.6D);
                close(
                    working,
                    HarvesterAssembly.smallArmPitchDegrees(since, time, arm, true, true),
                    "small arm working " + since + "/" + arm);
                close(
                    base,
                    HarvesterAssembly.smallArmPitchDegrees(since, time, arm, false, true),
                    "small arm idle " + since + "/" + arm);
                close(
                    -24.0D,
                    HarvesterAssembly.smallArmPitchDegrees(since, time, arm, true, false),
                    "small arm anim off " + since + "/" + arm);
                double angle = Math.toRadians(time * 0.35D % 360.0D + 45.0D + 90.0D * arm);
                double x = 0.5D + 0.4D * Math.sin(angle);
                double z = 0.5D + 0.4D * Math.cos(angle);
                close(x, HarvesterAssembly.smallArmX(time * 0.35D % 360.0D, arm), "arm x " + since);
                close(z, HarvesterAssembly.smallArmZ(time * 0.35D % 360.0D, arm), "arm z " + since);
                close(Math.atan2(-(0.5D - x), -(0.5D - z)), HarvesterAssembly.smallArmYaw(x, z), "arm yaw");
            }
            for (int disc = 0; disc < 2; disc++) {
                double st = (since - disc * 5.0D) / 13.0D;
                boolean active = since >= 0.0D && since < 18.0D && st >= 0.0D && st <= 1.0D;
                double got = HarvesterAssembly.smallShockwaveT(since, disc);
                if (!active) {
                    assertTrue(Double.isNaN(got), "inactive shockwave " + since + "/" + disc);
                } else {
                    close(st, got, "shock t " + since);
                    close(
                        0.3D + 1.6D * (1.0D - Math.pow(1.0D - st, 3.0D)),
                        HarvesterAssembly.smallShockwaveRadius(st),
                        "shock radius");
                    close(0.9D * (1.0D - st), HarvesterAssembly.smallShockwaveAlpha(st), "shock alpha");
                }
            }
        }
        for (double time : new double[] { 0.0D, 0.6D, 1.0D, 7.25D, 13.9D, 30.0D, 60.5D, 120.0D }) {
            close(3.15D + Math.sin(time * 0.06D) * 0.03D, HarvesterAssembly.smallLensY(time), "lens bob " + time);
            close(time * 1.5D, HarvesterAssembly.smallLensRotationY(time, true), "lens yaw " + time);
            close(30.0D, HarvesterAssembly.smallLensRotationY(time, false), "lens yaw off");
            close(time * 0.7D, HarvesterAssembly.smallLensRotationX(time, true), "lens pitch " + time);
            close(time * 0.35D % 360.0D, HarvesterAssembly.smallTowerSpin(time, true), "tower spin");
            for (int i = 0; i < 3; i++) {
                double speed = (i == 0 ? 3.2D : 0.6D);
                double spin = i == 0 ? 1.0D : (i == 1 ? -1.35D : 1.8D);
                close(
                    time * 3.2D * spin + i * 40.0D,
                    HarvesterAssembly.smallGimbalAngle(time, i, true, true),
                    "gimbal on");
                close(
                    time * 0.6D * spin + i * 40.0D,
                    HarvesterAssembly.smallGimbalAngle(time, i, false, true),
                    "gimbal idle");
                close(i * 40.0D, HarvesterAssembly.smallGimbalAngle(time, i, true, false), "gimbal anim off");
            }
            for (int k = 0; k < 3; k++) {
                double frac = time * 0.025D + k / 3.0D;
                frac -= Math.floor(frac);
                close(frac, HarvesterAssembly.smallSparkleFrac(time, k), "sparkle frac");
                close(0.95D + frac * 2.15D, HarvesterAssembly.smallSparkleY(frac), "sparkle y");
                close(Math.sin(frac * Math.PI) * 0.85D, HarvesterAssembly.smallSparkleAlpha(frac), "sparkle alpha");
            }
        }
        // Tower colour.
        assertEquals(0x2A3A48, HarvesterAssembly.towerColour(null, true, 0.0D));
        assertEquals(AssemblyMath.mix(0xFF6A4E, 0x202830, 0.45F), HarvesterAssembly.towerColour(0xFF6A4E, false, 0.0D));
        assertEquals(
            AssemblyMath.mix(0xFF6A4E, 0x202830, 0.45F),
            HarvesterAssembly.greatColour(0xFF6A4E, false, false, 0.0D));
        assertEquals(
            AssemblyMath.mix(0xFFC94A, 0x202830, 0.45F),
            HarvesterAssembly.greatColour(0xFF6A4E, false, true, 0.0D));
    }

    @Test
    void greatHarvesterSizesBuildCurvesPetalsAndLightMatchTheOriginal() {
        close(3.15D, HarvesterAssembly.lensHeight(1), "small lens");
        close(6.1D, HarvesterAssembly.lensHeight(3), "big lens");
        close(10.2D, HarvesterAssembly.lensHeight(5), "huge lens");
        for (int size : new int[] { 3, 5 }) {
            int masts = size == 3 ? 3 : 5;
            int reach = size / 2;
            assertEquals(reach, HarvesterAssembly.reach(size));
            assertEquals(masts, HarvesterAssembly.masts(size));
            double dishBase = masts + 1 + (size == 5 ? 0.75D : 0.45D);
            close(dishBase, HarvesterAssembly.dishBase(size), "dish base " + size);
            double start = 8 + (masts + 1) * 5;
            close(start, HarvesterAssembly.dishStart(size), "dish start " + size);
            assertEquals(size == 3 ? 4.0D : 12.0D, HarvesterAssembly.matterFactor(size), 0.0D);
            assertEquals(size == 3 ? 8.0D : 25.0D, HarvesterAssembly.photonFactor(size), 0.0D);
            assertEquals(size == 3 ? 3.0D : 9.0D, HarvesterAssembly.energyFactor(size), 0.0D);
            double drop = size == 5 ? 0.75D : 0.3D;
            int rings = size == 5 ? 2 : 1;
            for (double since : MOMENTS) {
                for (int i = 1; i <= masts; i++) {
                    double expected = refEase((since - 4.0D - i * 5.0D) / 8.0D);
                    close(
                        expected,
                        HarvesterAssembly.mastProgress(size, since, i),
                        "mast " + size + "/" + i + "/" + since);
                    close(i - (1.0D - expected), HarvesterAssembly.mastY(i, expected), "mast y");
                    double spin = 47.0D;
                    double rot = (i % 2 == 0 ? -spin : spin) + (1.0D - expected) * 90.0D;
                    close(rot, HarvesterAssembly.mastRotationY(i, expected, spin), "mast rot");
                    close(Math.max(0.05D, expected), HarvesterAssembly.mastScaleY(expected), 1.0E-5D, "mast scale");
                }
                double crown = refEase((since - 4.0D - (masts + 1) * 5.0D) / 8.0D);
                close(crown, HarvesterAssembly.crownProgress(size, since), "crown " + size + "/" + since);
                close(masts + 1 - (1.0D - crown) * 0.8D, HarvesterAssembly.crownY(size, crown), "crown y");
                close(
                    (size >= 5 ? 2.1D : 1.35D) * (0.4D + 0.6D * crown),
                    HarvesterAssembly.crownScale(size, crown),
                    1.0E-5D,
                    "crown scale");
                close(refEase((since - 12.0D) / 22.0D), HarvesterAssembly.strutsProgress(since), "struts");
                close(refEase((since - 2.0D) / 20.0D), HarvesterAssembly.spiresProgress(since), "spires");
                close(refEase((since - start - 22.0D) / 10.0D), HarvesterAssembly.lensProgress(size, since), "lens p");
                assertEquals(since > 70.0D, HarvesterAssembly.done(since), "done");
                for (int ring = 0; ring < rings; ring++) {
                    int count = size == 5 && ring == 1 ? 12 : 8;
                    double inner = size == 5 && ring == 1 ? 2.3D : (size == 5 ? 0.62D : 0.36D);
                    double len = size == 5 && ring == 1 ? 1.7D : (size == 5 ? 1.95D : 1.5D);
                    double tilt = size == 5 && ring == 1 ? 50.0D : (size == 5 ? 26.0D : 34.0D);
                    double rise = size == 5 && ring == 1 ? 1.6D : (size == 5 ? 0.75D : 0.3D);
                    double spin = size == 5 && ring == 1 ? -0.7D : 1.0D;
                    assertEquals(count, HarvesterAssembly.ringPetals(size, ring));
                    close(inner, HarvesterAssembly.ringInner(size, ring), "ring inner");
                    close(len, HarvesterAssembly.ringLength(size, ring), "ring len");
                    close(tilt, HarvesterAssembly.ringTilt(size, ring), "ring tilt");
                    close(rise, HarvesterAssembly.ringRise(size, ring), "ring rise");
                    close(spin, HarvesterAssembly.ringSpin(size, ring), "ring spin");
                    for (int petal = 0; petal < 3; petal++) {
                        double p = refClamp01((since - start - petal * 1.6D - ring * 8.0D) / 22.0D);
                        double expectedTilt = -78.0D + (tilt + 78.0D) * refEaseBack(p);
                        double time = 15.75D;
                        double workingTilt = expectedTilt + 2.5D * Math.sin(time * 0.08D + petal * 0.9D + ring);
                        close(
                            workingTilt,
                            HarvesterAssembly.petalTiltDegrees(size, since, ring, petal, time, true, true),
                            "petal tilt " + size + "/" + ring + "/" + since);
                        close(
                            expectedTilt,
                            HarvesterAssembly.petalTiltDegrees(size, since, ring, petal, time, false, true),
                            "petal idle tilt");
                        assertEquals(
                            p > 0.0D || since >= start,
                            HarvesterAssembly.petalVisible(size, since, ring, petal),
                            "petal visible");
                        double spinAngle = time * 0.6D % 360.0D;
                        double yaw = spinAngle * spin + 360.0D / count * (petal + ring * 0.5D);
                        close(yaw, HarvesterAssembly.petalYawDegrees(size, ring, petal, time, true, true), "petal yaw");
                        double[] tip = new double[3];
                        HarvesterAssembly.petalTip(size, ring, petal, time, true, tip);
                        double rad = Math.toRadians(yaw);
                        double tr = Math.toRadians(tilt);
                        double radial = inner + len * Math.cos(tr);
                        close(0.5D - radial * Math.sin(rad), tip[0], "tip x");
                        close(dishBase + rise - drop + len * Math.sin(tr), tip[1], "tip y");
                        close(0.5D - radial * Math.cos(rad), tip[2], "tip z");
                        double cos = Math.cos(Math.toRadians(yaw) - time * 0.09D * (ring == 0 ? 1.0D : -1.0D));
                        double mix = Math.max(0.0D, cos) * 0.55D;
                        close(
                            mix * mix,
                            HarvesterAssembly.petalColourMix(size, ring, petal, time, true, true),
                            1.0E-6D,
                            "petal mix");
                    }
                }
                if (HarvesterAssembly.buildLightActive(since)) {
                    for (int k = 0; k < 2; k++) {
                        double bt = (since - k * 6.0D) / 18.0D;
                        if (bt >= 0.0D && bt <= 1.0D) {
                            close(
                                0.5D + (reach + 2.5D) * (1.0D - Math.pow(1.0D - bt, 3.0D)),
                                HarvesterAssembly.buildShockRadius(size, bt),
                                "build shock radius");
                            close(0.9D * (1.0D - bt), HarvesterAssembly.buildShockAlpha(bt), "build shock alpha");
                        }
                    }
                    double dt = (since - 4.0D) / (start + 22.0D - 4.0D);
                    if (dt >= 0.0D && dt <= 1.0D) {
                        close(
                            0.6D + dt * (HarvesterAssembly.lensHeight(size) - 0.6D),
                            HarvesterAssembly.buildLightDropY(size, dt),
                            "drop y");
                    }
                    double lt = (since - start - 22.0D) / 18.0D;
                    if (lt >= 0.0D && lt <= 1.0D) {
                        close(
                            0.5D + (reach + 2.5D) * 1.4D * lt,
                            HarvesterAssembly.buildLensShockRadius(size, lt),
                            "lens shock radius");
                        close(0.85D * (1.0D - lt), HarvesterAssembly.buildLensShockAlpha(lt), "lens shock alpha");
                    }
                }
                for (int gi = 0; gi < HarvesterAssembly.gimbalRingCount(size); gi++) {
                    double gs = HarvesterAssembly.gimbalScale(size, gi);
                    double gt = HarvesterAssembly.gimbalTilt(size, gi);
                    double gspin = HarvesterAssembly.gimbalSpin(size, gi);
                    double t = 42.25D;
                    close(
                        t * 2.6D * gspin + gi * 40.0D,
                        HarvesterAssembly.gimbalAngle(size, t, gi, true, true),
                        "gimbal work");
                    close(
                        t * 0.5D * gspin + gi * 40.0D,
                        HarvesterAssembly.gimbalAngle(size, t, gi, false, true),
                        "gimbal idle");
                    assertTrue(gs > 0.8D && gt >= 0.0D);
                }
            }
            for (int ring = 0; ring < rings; ring++) {
                double lensP = 0.7D;
                double time = 31.5D;
                double radius = (ring == 0 ? 4.2D : 3.8D) * lensP;
                double tilt = Math.toRadians(ring == 0 ? 14.0D : -11.0D);
                double rotation = Math.toRadians(time * 0.5D * (ring == 0 ? 1.0D : -1.4D) + ring * 40.0D);
                double theta = 1.3D;
                double h = HarvesterAssembly.dishBase(5) + 1.5D + ring * 0.4D;
                double[] got = new double[3];
                HarvesterAssembly.orbitRingPoint(5, ring, lensP, time, true, true, theta, got);
                double x0 = radius * Math.cos(theta);
                double z0 = radius * Math.sin(theta);
                double y1 = -z0 * Math.sin(tilt);
                double z1 = z0 * Math.cos(tilt);
                close(0.5D + x0 * Math.cos(rotation) - z1 * Math.sin(rotation), got[0], "orbit x");
                close(h + y1, got[1], "orbit y");
                close(0.5D + x0 * Math.sin(rotation) + z1 * Math.cos(rotation), got[2], "orbit z");
            }
        }
        // Sparkle interpolation and orbit / satellite positions.
        double[] spark = new double[3];
        HarvesterAssembly.sparklePoint(5, 0, 2, 33.3D, 10.2D, spark);
        double frac = 33.3D * 0.03D + 2 * 0.37D;
        frac -= Math.floor(frac);
        double[] tip = new double[3];
        HarvesterAssembly.petalTip(5, 0, 2, 33.3D, true, tip);
        close(tip[0] + (0.5D - tip[0]) * frac * frac, spark[0], "spark x");
        close(tip[1] + (10.2D - tip[1]) * frac * frac, spark[1], "spark y");
        close(tip[2] + (0.5D - tip[2]) * frac * frac, spark[2], "spark z");
        double[] sat = new double[3];
        HarvesterAssembly.satellitePosition(5, 10.2D, 77.7D, 1, true, sat);
        double spin = 77.7D * 0.9D % 360.0D;
        double ang = Math.toRadians(spin + 120.0D);
        double x = -2.75D * Math.sin(ang);
        double z = -2.75D * Math.cos(ang);
        close(0.5D + x * Math.cos(Math.toRadians(18.0D)), sat[0], "sat x");
        close(10.2D + x * Math.sin(Math.toRadians(18.0D)), sat[1], "sat y");
        close(0.5D + z, sat[2], "sat z");
    }

    @Test
    void greatHarvesterAimLensAndFanPointMatchTheOriginalRotation() {
        double[] state = new double[] { 0.0D, 0.0D, 0.0D, (double) Long.MIN_VALUE };
        double[] aim = new double[3];
        HarvesterAssembly.updateAim(state, 0.0D, 1.0D, 0.0D, 0L, aim);
        close(0.0D, aim[0], "aim x");
        close(1.0D, aim[1], "aim y");
        close(0.0D, aim[2], "aim z");
        double[] target = new double[] { 0.6D, 0.8D, 0.0D };
        // Same game tick: no update.
        HarvesterAssembly.updateAim(state, target[0], target[1], target[2], 0L, aim);
        close(0.0D, aim[0], "same tick x");
        // Next tick: 5% toward target.
        HarvesterAssembly.updateAim(state, target[0], target[1], target[2], 1L, aim);
        double sx = 0.0D + (0.6D - 0.0D) * 0.05D;
        double sy = 1.0D + (0.8D - 1.0D) * 0.05D;
        double len = Math.sqrt(sx * sx + sy * sy);
        close(sx / len, aim[0], "smooth x");
        close(sy / len, aim[1], "smooth y");
        // The saved state stays unnormalised like the original.
        close(sx, state[0], "state x");
        close(sy, state[1], "state y");
        for (double[] a : new double[][] { { 0.0D, 1.0D, 0.0D }, { 0.6D, 0.8D, 0.0D }, { 0.3D, 0.4D, -0.866025403784D },
            { 0.0D, 0.2D, 0.979795897113D }, { -0.6D, 0.5D, 0.62449979984D } }) {
            for (int size : new int[] { 3, 5 }) {
                double lensY = HarvesterAssembly.lensHeight(size);
                double pivotY = HarvesterAssembly.masts(size) + 1.4D;
                double dy = lensY - pivotY;
                double angle = Math
                    .min(Math.toRadians(30.0D), Math.acos(Math.max(-1.0D, Math.min(1.0D, a[1]))) * 0.55D);
                double ax = a[2];
                double az = -a[0];
                double axisLen = Math.sqrt(ax * ax + az * az);
                double vx = 0.0D;
                double vy = dy;
                double vz = 0.0D;
                if (axisLen > 1.0E-3D && angle > 1.0E-4D) {
                    ax /= axisLen;
                    az /= axisLen;
                    vx = -az * dy * Math.sin(angle);
                    vy = dy * Math.cos(angle);
                    vz = ax * dy * Math.sin(angle);
                }
                double[] lens = new double[3];
                HarvesterAssembly.lensPosition(size, lensY, a[0], a[1], a[2], lens);
                close(0.5D + vx, lens[0], "lens x " + size);
                close(pivotY + vy, lens[1], "lens y " + size);
                close(0.5D + vz, lens[2], "lens z " + size);
                double[] fan = new double[3];
                HarvesterAssembly.fanPoint(size, lensY, a[0], a[1], a[2], fan);
                double dist = size >= 5 ? 24.0D : 14.0D;
                close(lens[0] + a[0] * dist, fan[0], "fan x " + size);
                close(lens[1] + a[1] * dist, fan[1], "fan y " + size);
                close(lens[2] + a[2] * dist, fan[2], "fan z " + size);
            }
        }
    }

    @Test
    void forgeArmTransformTipAndUnfoldMatchTheOriginal() {
        double[] out = new double[3];
        for (double since : MOMENTS) {
            double t = refClamp01(since / 30.0D);
            double base = -75.0D + 99.0D * refEaseBack(t);
            for (int corner = 0; corner < 4; corner++) {
                double time = 71.25D;
                double charging = base + 5.0D * 0.4D + 1.5D * Math.sin(time * 0.9D + corner * 1.3D);
                close(
                    charging,
                    ForgeAssembly.armPitchDegrees(since, true, 400, time, corner, true),
                    "forge arm charge " + since + "/" + corner);
                double idle = base + 1.2D * Math.sin(time * 0.04D + corner * 1.7D);
                close(
                    idle,
                    ForgeAssembly.armPitchDegrees(since, false, 0, time, corner, true),
                    "forge arm idle " + since + "/" + corner);
                close(24.0D, ForgeAssembly.armPitchDegrees(since, true, 900, time, corner, false), "forge arm off");
                // Independent copy of the original JOML matrix order T1*Ry*Rx*T2.
                int[] c = ForgeAssembly.CORNERS[corner];
                double tx = c[0] < 0 ? -0.75D : 1.75D;
                double tz = c[1] < 0 ? -0.75D : 1.75D;
                double yaw = Math.atan2(-(0.5D - tx), -(0.5D - tz));
                double vx = 0.3D - 0.5D;
                double vy = 0.7D;
                double vz = -0.2D - 0.5D;
                double rx = Math.toRadians(-charging);
                double y1 = Math.cos(rx) * vy - Math.sin(rx) * vz;
                double z1 = Math.sin(rx) * vy + Math.cos(rx) * vz;
                double x2 = Math.cos(yaw) * vx + Math.sin(yaw) * z1;
                double z2 = -Math.sin(yaw) * vx + Math.cos(yaw) * z1;
                ForgeAssembly.armTransformPoint(corner, charging, 0.3D, 0.7D, -0.2D, out);
                close(x2 + tx, out[0], "arm point x");
                close(y1 + 0.6875D, out[1], "arm point y");
                close(z2 + tz, out[2], "arm point z");
                {
                    double[] tip = new double[3];
                    ForgeAssembly.tip(true, corner, since, false, 0, time, true, tip);
                    // Directly compute the pre-rotated pylon point and full matrix.
                    double localY = 0.125D;
                    double localZ = 0.01875D - 0.5D;
                    double a = Math.toRadians(-22.5D);
                    double py = Math.cos(a) * localY - Math.sin(a) * localZ + 1.3125D;
                    double pz = Math.sin(a) * localY + Math.cos(a) * localZ + 0.5D;
                    double pitch = base + 1.2D * Math.sin(time * 0.04D + corner * 1.7D);
                    double px = 0.5D - 0.5D;
                    double yawPoint = yaw;
                    double rx2 = Math.toRadians(-pitch);
                    double p1y = Math.cos(rx2) * py - Math.sin(rx2) * (pz - 0.5D);
                    double p1z = Math.sin(rx2) * py + Math.cos(rx2) * (pz - 0.5D);
                    double p2x = Math.cos(yawPoint) * px + Math.sin(yawPoint) * p1z;
                    double p2z = -Math.sin(yawPoint) * px + Math.cos(yawPoint) * p1z;
                    close(p2x + tx, tip[0], "tip x " + since);
                    close(p1y + 0.6875D, tip[1], "tip y " + since);
                    close(p2z + tz, tip[2], "tip z " + since);
                }
            }
            double unfold = refEase((since - 14.0D) / 20.0D);
            close(unfold, ForgeAssembly.ringUnfold(since, true), "unfold " + since);
            close(0.72D * unfold, ForgeAssembly.ringSecondScale(unfold), "ring 2");
            close(Math.min(1.0D, since / 30.0D), ForgeAssembly.armFoldTicks(since, true), "fold ticks");
        }
        // Unformed tip is the pylon block top.
        double[] tip = new double[3];
        ForgeAssembly.tip(false, 2, 100.0D, false, 0, 0.0D, true, tip);
        close(1.5D, tip[0], "pylon tip x");
        close(1.92D, tip[1], "pylon tip y");
        close(1.5D, tip[2], "pylon tip z");
        // Ring and glow.
        double time = 12.5D;
        close(6.0D + 26.0D * 0.5D, ForgeAssembly.ringSpeedDegreesPerTick(true, 0.5D, true), "ring speed");
        close(1.2D, ForgeAssembly.ringSpeedDegreesPerTick(false, 0.5D, true), "ring idle speed");
        close(time * 19.0D % 360.0D, ForgeAssembly.ringYRotation(time, true, 0.5D, true), "ring yaw");
        close(12.0D + 6.0D * Math.sin(time * 0.03D), ForgeAssembly.ringXTilt(time, true), "ring tilt");
        int tier = 0xFF6A4E;
        close(
            AssemblyMath.scale(tier, 0.85F + 0.15F * (float) Math.sin(2.25D * 0.6D)),
            ForgeAssembly.glowColour(tier, 2.25D, true, -1000L),
            "glow charge");
        close(AssemblyMath.mix(tier, 0x3A7690, 0.5F), ForgeAssembly.glowColour(tier, 110.0D, false, 100L), "glow done");
        close(
            AssemblyMath.scale(0x63C8F0, 0.6F + 0.15F * (float) Math.sin(3.0D * 0.05D)),
            ForgeAssembly.glowColour(tier, 3.0D, false, -1000L),
            "glow idle");
    }

    @Test
    void forgeShockwaveAfterglowCollapseAndOrbsMatchTheOriginal() {
        for (double since : MOMENTS) {
            for (int k = 0; k < 2; k++) {
                double t = (since - k * 5.0D) / 13.0D;
                boolean active = since >= 0.0D && since < 18.0D && t >= 0.0D && t <= 1.0D;
                if (active) {
                    close(0.4D + 2.2D * refEase(t), ForgeAssembly.formationShockwaveRadius(t), "forge shock radius");
                    close(0.9D * (1.0D - t), ForgeAssembly.formationShockwaveAlpha(t), "forge shock alpha");
                }
            }
        }
        // Collapse black hole.
        for (double remaining : new double[] { 0.0D, 5.0D, 14.0D, 31.0D, 32.0D }) {
            double u = remaining / 32.0D;
            double v = 1.0D - u;
            double expectedRadius = v < 0.85D ? 0.35D + 0.75D * v : 0.99D * (1.0D - (v - 0.85D) / 0.15D);
            close(expectedRadius, ForgeAssembly.collapseHoleRadius(u), "collapse radius");
            double played = v * 32.0D;
            double animTime = played * 0.1D + played * played / 32.0D;
            close(animTime, ForgeAssembly.collapseAnimTime(u, true), "collapse anim");
            assertEquals((int) (Math.floor(animTime) % 32.0D), ForgeAssembly.collapseFrame(animTime), "frame");
            close(animTime - Math.floor(animTime), ForgeAssembly.collapseFrameBlend(animTime), 1.0E-6D, "frame blend");
            close(Math.min(1.0D, v * 2.5D), ForgeAssembly.collapseHoleAlpha(u), "hole alpha");
        }
        // Afterglow.
        for (double dt : new double[] { 0.0D, 1.5D, 9.99D, 10.0D, 20.0D, 39.9D, 40.0D }) {
            boolean active = dt >= 0.0D && dt < 40.0D;
            assertEquals(active, ForgeAssembly.afterglowActive(100.0D + dt, 100L, true), "afterglow active " + dt);
            if (dt < 10.0D) {
                close(
                    1.2D * (0.6D + 0.4D * (1.0D - dt / 10.0D)),
                    ForgeAssembly.afterglowFlashRadius(dt, ForgeAssembly.EVENT_NORMAL),
                    "flash normal " + dt);
                close(
                    3.5D * (0.6D + 0.4D * (1.0D - dt / 10.0D)),
                    ForgeAssembly.afterglowFlashRadius(dt, ForgeAssembly.EVENT_SUPERNOVA),
                    "flash super " + dt);
                close(1.0D - dt / 10.0D, ForgeAssembly.afterglowFlashAlpha(dt), "flash alpha " + dt);
            }
            close(0.5D + 7.0D * Math.sqrt(dt / 40.0D), ForgeAssembly.afterglowShockRadius(dt), "shock radius " + dt);
            close(Math.pow(1.0D - dt / 40.0D, 1.5D), ForgeAssembly.afterglowShockAlpha(dt), 1.0E-6D, "shock alpha");
        }
        // Upgrades.
        for (int index = 0; index < 5; index++) {
            int count = 5;
            double time = 12.3D;
            double angle = time * (0.09D + 0.1D * 0.25D) + index * (Math.PI * 2.0D / count);
            close(angle, ForgeAssembly.upgradeOrbAngle(time, true, 0.25D, true, index, count), "orb angle");
            close(
                0.3D * 1.25D * (0.85D + 0.15D * Math.sin(time * 0.3D + index)),
                ForgeAssembly.upgradeOrbRadius(true, time, index, true),
                "orb radius");
            close(1.2D + Math.sin(angle * 2.0D + index) * 0.08D, ForgeAssembly.upgradeOrbY(angle, index), "orb y");
            close(
                0.4D + index * (Math.PI * 2.0D / count),
                ForgeAssembly.upgradeOrbAngle(time, true, 0.25D, false, index, count),
                "orb off angle");
        }
        // Charge helpers.
        close(0.5D, ForgeAssembly.chargeProgress(50.0D, 0L, 100), "progress");
        close(0.45D, ForgeAssembly.chargeLead(0.5D, 400), "charge lead");
        close(2.6D, ForgeAssembly.supernovaFactor(0.0D), "supernova spike boost");
        close(1.0D, ForgeAssembly.supernovaFactor(14.0D), "supernova no boost");
        close(0.0D, ForgeAssembly.supernovaSpike(14.0D), "no spike");
        close(1.0D, ForgeAssembly.supernovaSpike(0.0D), "full spike");
    }

    @Test
    void crafterShockwaveOrbitsAndBoxMatchTheOriginal() {
        for (int size : new int[] { 3, 5 }) {
            int reach = size / 2;
            int pillar = size == 5 ? 2 : 1;
            double focus = size == 5 ? 2.15D : 1.65D;
            close(focus, CrafterAssembly.focusY(size), "focus");
            close(reach + 1.2D, CrafterAssembly.shockwaveRadius(size, 1.0D), "shock radius");
            close(0.8D, CrafterAssembly.shockwaveAlpha(0.0D), "shock alpha");
            assertTrue(CrafterAssembly.shockwaveActive(100L + 0L, 100L));
            assertFalse(CrafterAssembly.shockwaveActive(100L + 30L, 100L));
            assertFalse(CrafterAssembly.shockwaveActive(100L, Long.MIN_VALUE));
            close(((float) 29 + 0.5F) / 30.0D, CrafterAssembly.shockwaveProgress(29L, 0.5F), "shock partial");
            close(reach + 0.45D, CrafterAssembly.groundRingRadius(size), "ring radius");
            close(0.55D, CrafterAssembly.groundRingAlpha(true), "ring alpha on");
            close(0.28D, CrafterAssembly.groundRingAlpha(false), "ring alpha off");
            close(pillar + 1.05D, CrafterAssembly.cornerY(size), "corner y");
            for (int corner = 0; corner < 4; corner++) {
                int[] c = ForgeAssembly.CORNERS[corner];
                close(c[0] * reach + 0.5D, CrafterAssembly.cornerX(size, corner), "corner x");
                close(c[1] * reach + 0.5D, CrafterAssembly.cornerZ(size, corner), "corner z");
            }
            for (double time : new double[] { 0.0D, 0.5D, 5.0D, 12.5D, 23.9D, 24.0D, 30.0D, 71.25D }) {
                // Result item.
                close(focus + Math.sin(time * 0.07D) * 0.06D, CrafterAssembly.resultItemY(size, time), "result y");
                close(time * 3.0D, CrafterAssembly.resultItemRotation(time, true), "result rot");
                // Pattern orbit.
                double phase = time % 24.0D / 24.0D;
                double collapse = phase * phase;
                close(phase, CrafterAssembly.patternPhase(time), "pattern phase");
                close(collapse, CrafterAssembly.patternCollapse(time), "pattern collapse");
                close(
                    (size == 5 ? 1.15D : 0.8D) * (1.0D - collapse) + 0.08D,
                    CrafterAssembly.patternOrbitRadius(size, time),
                    "pattern radius");
                close(
                    focus + Math.sin(time * 0.1D + 2) * 0.05D,
                    CrafterAssembly.patternY(size, time, 2, true),
                    "pattern y");
                close(
                    (size == 5 ? 0.42D : 0.32D) * (1.0D - 0.6D * collapse),
                    CrafterAssembly.patternScale(size, time, true),
                    1.0E-6D,
                    "pattern scale");
                if (phase > 0.86D) {
                    double q = (phase - 0.86D) / 0.14D;
                    close(q, CrafterAssembly.patternFlashProgress(time, true), "flash p");
                    close(0.5D + 0.7D * q, CrafterAssembly.patternFlashRadius(q), 1.0E-6D, "flash radius");
                    close(0.8D * (1.0D - q), CrafterAssembly.patternFlashAlpha(q), 1.0E-6D, "flash alpha");
                } else {
                    assertTrue(Double.isNaN(CrafterAssembly.patternFlashProgress(time, true)), "no flash");
                }
                // Other job orbit.
                int count = 3;
                for (int k = 0; k < count; k++) {
                    double a = time * 0.035D + k * (Math.PI * 2.0D / count);
                    close(a, CrafterAssembly.otherItemAngle(time, k, count, true), "other angle");
                    close(
                        focus - 0.25D + Math.sin(time * 0.05D + k) * 0.12D,
                        CrafterAssembly.otherItemY(size, time, k, true),
                        "other y");
                    close(time * 2.0D + k * 40.0D, CrafterAssembly.otherItemRotation(time, k, true), "other rot");
                }
                close(
                    0.8D + 0.2D * Math.sin(time * 0.9D + 1 * 1.7D),
                    CrafterAssembly.cornerGlowPulse(time, 1),
                    "pulse");
            }
            double[] box = new double[6];
            CrafterAssembly.renderBox(size, box);
            close(-(reach + 0.5D), box[0], "box min x");
            close(0.0D, box[1], "box min y");
            close(1.0D + reach + 0.5D, box[3], "box max x");
            close(1.0D + 5.0D + reach, box[4], "box max y");
        }
        close(0.75D, CrafterAssembly.focusGlowRadius(3, 1.0D, true), "focus radius on");
        close(0.4D, CrafterAssembly.focusGlowRadius(3, 1.0D, false), "focus radius off");
        close(0.55D, CrafterAssembly.focusGlowAlpha(true), "focus alpha on");
        close(0.22D, CrafterAssembly.focusGlowAlpha(false), "focus alpha off");
    }

    @Test
    void quarryStarFrameFlightsAndCullingMatchTheOriginal() {
        double[] star = new double[3];
        QuarryAssembly.starPosition(10.0D, 17.0D, 20.0D, 27.0D, 70.0D, 5.0D, 64.0D, 15.0D, false, star);
        double height = 4.5D + Math.min(6.0D, Math.max(8.0D, 8.0D) / 10.0D);
        close((10.0D + 17.0D + 1.0D) / 2.0D - 5.0D, star[0], "quarry star x");
        close(70.0D + 1.0D + height - 64.0D, star[1], "quarry star y");
        close((20.0D + 27.0D + 1.0D) / 2.0D - 15.0D, star[2], "quarry star z");
        QuarryAssembly.starPosition(10.0D, 17.0D, 20.0D, 27.0D, 70.0D, 5.0D, 64.0D, 15.0D, true, star);
        close(0.5D, star[0], "orbital star x");
        close(3.5D, star[1], "orbital star y");
        close(0.5D, star[2], "orbital star z");
        // Flights at many elapsed values including fractional ticks.
        for (double elapsed : new double[] { -1.0D, 0.0D, 1.5D, 2.0D, 2.25D, 7.9D, 8.0D, 10.5D, 13.0D, 17.5D, 23.9D,
            24.0D, 29.5D, 30.0D, 31.0D }) {
            double p = Math.max(0.0D, Math.min(1.0D, (elapsed - 2.0D) / 22.0D));
            double pp = p * p;
            double bx = 1.5D;
            double by = 0.5D;
            double bz = -2.5D;
            double sx = 0.5D;
            double sy = 5.5D;
            double sz = 0.5D;
            double[] got = new double[3];
            QuarryAssembly.flightPosition(elapsed, bx, by, bz, sx, sy, sz, true, got);
            double x = bx + (sx - bx) * pp;
            double y = by + (sy - by) * pp;
            double z = bz + (sz - bz) * pp;
            // Only visible flights add the singularity spiral.
            if (QuarryAssembly.flightBlockVisible(elapsed)) {
                double angle = p * Math.PI * 4.0D;
                double radius = (1.0D - pp) * 0.9D;
                x += Math.cos(angle) * radius;
                z += Math.sin(angle) * radius;
            }
            close(x, got[0], "flight x " + elapsed);
            close(y, got[1], "flight y " + elapsed);
            close(z, got[2], "flight z " + elapsed);
            assertEquals(elapsed >= 0.0D && elapsed < 8.0D, QuarryAssembly.flightBeam(elapsed), "beam " + elapsed);
            boolean visible = elapsed >= 0.0D && elapsed <= 30.0D && p > 0.0D && p < 1.0D;
            assertEquals(visible, QuarryAssembly.flightBlockVisible(elapsed), "block visible " + elapsed);
            close(0.45D * (1.0D - pp) + 0.05D, QuarryAssembly.flightScale(elapsed, true), 1.0E-6D, "flight scale");
            close(
                (0.45D * (1.0D - pp) + 0.05D) * (1.0D + p * 1.5D),
                QuarryAssembly.flightScaleY(elapsed, true),
                1.0E-6D,
                "flight scale y");
            close(elapsed * 0.25D, QuarryAssembly.flightRotationY(elapsed), "flight rot y");
            close(elapsed * 0.17D, QuarryAssembly.flightRotationX(elapsed), "flight rot x");
            assertEquals(visible && p < 0.9D, QuarryAssembly.flightParticles(elapsed, true), "particles " + elapsed);
            assertFalse(QuarryAssembly.flightParticles(elapsed, false), "no particles normal");
        }
        // Frame geometry.
        double[] frame = new double[6];
        QuarryAssembly.frameTop(10.0D, 17.0D, 20.0D, 27.0D, 70.0D, 5.0D, 64.0D, 15.0D, frame);
        close(10.0D - 5.0D - 0.02D, frame[0], "frame x1");
        close(17.0D + 1.0D - 5.0D + 0.02D, frame[3], "frame x2");
        close(20.0D - 15.0D - 0.02D, frame[2], "frame z1");
        close(27.0D + 1.0D - 15.0D + 0.02D, frame[5], "frame z2");
        close(70.0D + 1.0D - 64.0D + 0.03D, frame[1], "frame y");
        close(0.75D + 0.25D * Math.sin(2.5D * 0.12D), QuarryAssembly.framePulse(2.5D), "frame pulse");
        close(0.55F * QuarryAssembly.framePulse(2.5D), QuarryAssembly.frameAlpha(false, 2.5D), 1.0E-6D, "frame alpha");
        close(0.9F * QuarryAssembly.framePulse(2.5D), QuarryAssembly.frameAlpha(true, 2.5D), 1.0E-6D, "frame preview");
        // Bounds and culling.
        double[] box = new double[6];
        double[] localStar = new double[3];
        QuarryAssembly.starPosition(10.0D, 17.0D, 20.0D, 27.0D, 70.0D, 5.0D, 64.0D, 15.0D, false, localStar);
        QuarryAssembly.renderBox(
            5.0D,
            64.0D,
            15.0D,
            10.0D,
            17.0D,
            40.0D,
            70.0D,
            20.0D,
            27.0D,
            localStar[0],
            localStar[1],
            localStar[2],
            false,
            box);
        close(4.0D, box[0], "box min x from core inflate");
        close(18.5D, box[3], "box max x area+0.5");
        assertTrue(
            QuarryAssembly
                .shouldRender(12.0D, 64.0D, 22.0D, 5.0D, 64.0D, 15.0D, 10.0D, 17.0D, 40.0D, 70.0D, 20.0D, 27.0D, false),
            "near area");
        assertFalse(
            QuarryAssembly.shouldRender(
                200.0D,
                64.0D,
                22.0D,
                5.0D,
                64.0D,
                15.0D,
                10.0D,
                17.0D,
                40.0D,
                70.0D,
                20.0D,
                27.0D,
                false),
            "far from area");
        // Orbital culling uses only the core block.
        assertFalse(
            QuarryAssembly
                .shouldRender(200.0D, 64.0D, 22.0D, 5.0D, 64.0D, 15.0D, 10.0D, 17.0D, 40.0D, 70.0D, 20.0D, 27.0D, true),
            "orbital far core");
        assertTrue(
            QuarryAssembly
                .shouldRender(100.0D, 64.0D, 22.0D, 5.0D, 64.0D, 15.0D, 10.0D, 17.0D, 40.0D, 70.0D, 20.0D, 27.0D, true),
            "orbital within 160 of core");
        QuarryAssembly.renderBox(
            5.0D,
            64.0D,
            15.0D,
            10.0D,
            17.0D,
            40.0D,
            70.0D,
            20.0D,
            27.0D,
            localStar[0],
            localStar[1],
            localStar[2],
            true,
            box);
        close(5.0D + localStar[0] + 4.0D, box[3], "orbital box max x");
        close(64.0D + localStar[1] + 4.0D + 96.0D, box[4], "orbital box +96 y");
    }
}
