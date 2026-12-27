/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Timelines, arm transforms and collapse curve adapted from Super Cool Calculator 1.7.3 by
 * XxRonaldxX (MIT), client/star/StarForgeRenderer.java and client/star/ForgeClient.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.assembly;

/** Pure timelines, matrices and positions of the Star Forge. No GL and no Minecraft classes. */
public final class ForgeAssembly {

    public static final int EVENT_NORMAL = 0;
    public static final int EVENT_SUPERNOVA = 1;
    public static final int EVENT_COLLAPSE = 2;

    public static final double FOCUS_X = 0.5D;
    public static final double FOCUS_Y = 1.75D;
    public static final double FOCUS_Z = 0.5D;
    public static final double UNFOLD_TICKS = 30.0D;
    public static final int[][] CORNERS = { { -1, -1 }, { 1, -1 }, { 1, 1 }, { -1, 1 } };

    private ForgeAssembly() {}

    public static double armFoldTicks(double sinceFormed, boolean anim) {
        return anim ? AssemblyMath.clamp01(sinceFormed / UNFOLD_TICKS) : 1.0D;
    }

    public static double armBasePitchDegrees(double sinceFormed, boolean anim) {
        if (!anim) {
            return 24.0D;
        }
        double t = AssemblyMath.clamp01(sinceFormed / UNFOLD_TICKS);
        return -75.0D + 99.0D * AssemblyMath.easeBack(t);
    }

    /**
     * Arm pitch in degrees (passed to rotateX(-pitch)). Original:
     * -75 + 99*easeBack(clamp((time-formedAt)/30)) plus the charge or idle wobble.
     */
    public static double armPitchDegrees(double sinceFormed, boolean charging, int chargePermille, double time,
        int corner, boolean anim) {
        if (!anim) {
            return 24.0D;
        }
        double angle = armBasePitchDegrees(sinceFormed, true);
        if (charging) {
            angle += 5.0D * (chargePermille / 1000.0D) + 1.5D * Math.sin(time * 0.9D + corner * 1.3D);
        } else {
            angle += 1.2D * Math.sin(time * 0.04D + corner * 1.7D);
        }
        return angle;
    }

    public static double armYawRadians(int corner) {
        int[] point = CORNERS[corner & 3];
        double x = point[0] < 0 ? -0.75D : 1.75D;
        double z = point[1] < 0 ? -0.75D : 1.75D;
        return Math.atan2(-(0.5D - x), -(0.5D - z));
    }

    /** Applies the original arm matrix (translate, rotateY, rotateX, translate) to a model point. */
    public static void armTransformPoint(int corner, double pitchDegrees, double vx, double vy, double vz,
        double[] out3) {
        int[] point = CORNERS[corner & 3];
        double tx = point[0] < 0 ? -0.75D : 1.75D;
        double tz = point[1] < 0 ? -0.75D : 1.75D;
        double yaw = Math.atan2(-(0.5D - tx), -(0.5D - tz));
        // translate(-0.5, 0, -0.5)
        double x = vx - 0.5D;
        double y = vy;
        double z = vz - 0.5D;
        // rotateX(-pitch)
        double angleX = Math.toRadians(-pitchDegrees);
        double cx = Math.cos(angleX);
        double sx = Math.sin(angleX);
        double y1 = cx * y - sx * z;
        double z1 = sx * y + cx * z;
        // rotateY(yaw)
        double cy = Math.cos(yaw);
        double sy = Math.sin(yaw);
        double x2 = cy * x + sy * z1;
        double z2 = -sy * x + cy * z1;
        // translate(tx, 0.6875, tz)
        out3[0] = x2 + tx;
        out3[1] = y1 + 0.6875D;
        out3[2] = z2 + tz;
    }

    public static void pylonTip(int corner, double[] out3) {
        int[] point = CORNERS[corner & 3];
        out3[0] = 0.5D + point[0];
        out3[1] = 1.92D;
        out3[2] = 0.5D + point[1];
    }

    /** Pylon tip when formed (pre-rotated model point passed through the arm matrix). */
    public static void tip(boolean formed, int corner, double sinceFormed, boolean charging, int chargePermille,
        double time, boolean anim, double[] out3) {
        if (!formed) {
            pylonTip(corner, out3);
            return;
        }
        double localY = 1.4375D - 1.3125D;
        double localZ = 0.01875D - 0.5D;
        double angle = Math.toRadians(-22.5D);
        double c = Math.cos(angle);
        double s = Math.sin(angle);
        double y = c * localY - s * localZ + 1.3125D;
        double z = s * localY + c * localZ + 0.5D;
        double pitch = armPitchDegrees(sinceFormed, charging, chargePermille, time, corner, anim);
        armTransformPoint(corner, pitch, 0.5D, y, z, out3);
    }

    public static double ringUnfold(double sinceFormed, boolean anim) {
        if (!anim) {
            return 1.0D;
        }
        return AssemblyMath.ease((sinceFormed - 14.0D) / 20.0D);
    }

    public static double ringSpeedDegreesPerTick(boolean charging, double progress, boolean anim) {
        if (!anim) {
            return 0.0D;
        }
        return charging ? 6.0D + 26.0D * progress : 1.2D;
    }

    public static double ringYRotation(double time, boolean charging, double progress, boolean anim) {
        return time * ringSpeedDegreesPerTick(charging, progress, anim) % 360.0D;
    }

    public static double ringXTilt(double time, boolean anim) {
        return 12.0D + (anim ? 6.0D * Math.sin(time * 0.03D) : 0.0D);
    }

    public static double ringSecondScale(double unfold) {
        return 0.72D * unfold;
    }

    public static int glowColour(int tierRgb, double time, boolean charging, double doneTick) {
        if (charging) {
            float factor = 0.85F + 0.15F * (float) Math.sin(time * 0.6D);
            return AssemblyMath.scale(tierRgb, factor);
        }
        double afterDone = time - doneTick;
        if (afterDone >= 0.0D && afterDone < 20.0D) {
            return AssemblyMath.mix(tierRgb, 0x3A7690, (float) (afterDone / 20.0D));
        }
        float factor = 0.6F + 0.15F * (float) Math.sin(time * 0.05D);
        return AssemblyMath.scale(0x63C8F0, factor);
    }

    // ------------------------------------------------------------------ formation shockwave

    public static boolean formationShockwaveActive(double sinceFormed, boolean anim) {
        return anim && sinceFormed >= 0.0D && sinceFormed < 18.0D;
    }

    public static double formationShockwaveT(double sinceFormed, int index) {
        return (sinceFormed - index * 5.0D) / 13.0D;
    }

    public static double formationShockwaveRadius(double t) {
        return 0.4D + 2.2D * AssemblyMath.ease(t);
    }

    public static double formationShockwaveAlpha(double t) {
        return 0.9D * (1.0D - t);
    }

    // ------------------------------------------------------------------ work item and idle glows

    public static double workItemY(boolean charging, double progress) {
        return charging ? 1.35D + progress * 0.4D : 1.3D;
    }

    public static double workItemBob(double time, boolean anim) {
        return anim ? Math.sin(time * 0.08D) * 0.04D : 0.0D;
    }

    public static double workItemSpin(double time, boolean charging, double progress, boolean anim) {
        if (!anim) {
            return 0.0D;
        }
        return time * (charging ? 4.0D + 14.0D * progress : 2.0D);
    }

    public static double idlePylonPulse(double time, int corner) {
        return 0.5D + 0.5D * Math.sin(time * 0.1D + corner * 1.7D);
    }

    public static double idleFocusPulse(double time) {
        return 0.5D + 0.5D * Math.sin(time * 0.07D);
    }

    public static double idleFocusRadius(double time) {
        return 0.22D + 0.06D * idleFocusPulse(time);
    }

    public static double idleFocusAlpha(double time) {
        return 0.45D + 0.2D * idleFocusPulse(time);
    }

    // ------------------------------------------------------------------ charge / collapse

    public static double chargeProgress(double time, long startTick, int duration) {
        return Math.max(0.0D, Math.min(1.0D, (time - startTick) / Math.max(1, duration)));
    }

    public static double chargeLead(double progress, int chargePermille) {
        return Math.min(progress, chargePermille / 1000.0D + 0.05D);
    }

    public static double chargeOrbRadius(double charge) {
        return 0.12D + 0.38D * charge;
    }

    /** Supernova spike: multiplies the plasma size and mixes toward white in the last 14 ticks. */
    public static double supernovaSpike(double remainingTicks) {
        if (remainingTicks >= 14.0D) {
            return 0.0D;
        }
        return 1.0D - Math.max(0.0D, remainingTicks) / 14.0D;
    }

    /** Size factor applied to the focus plasma in the last 14 ticks before a supernova. */
    public static double supernovaFactor(double remainingTicks) {
        double spike = supernovaSpike(remainingTicks);
        return 1.0D + 1.6D * spike * spike;
    }

    /** Collapse hole radius from remaining fraction u = max(0, remaining)/32. */
    public static double collapseHoleRadius(double remainingFraction) {
        double v = 1.0D - remainingFraction;
        if (v < 0.85D) {
            return 0.35D + 0.75D * v;
        }
        return 0.99D * (1.0D - (v - 0.85D) / 0.15D);
    }

    public static double collapseGlowPhase(double remainingFraction) {
        return Math.max(0.0D, 1.0D - (1.0D - remainingFraction) * 1.4D);
    }

    public static double collapseAnimTime(double remainingFraction, boolean anim) {
        if (!anim) {
            return 0.0D;
        }
        double v = 1.0D - remainingFraction;
        double played = v * 32.0D;
        return played * 0.1D + played * played / 32.0D;
    }

    public static int collapseFrame(double animTime) {
        return (int) (Math.floor(animTime) % 32.0D);
    }

    public static float collapseFrameBlend(double animTime) {
        return (float) (animTime - Math.floor(animTime));
    }

    public static double collapseHoleAlpha(double remainingFraction) {
        return Math.min(1.0D, (1.0D - remainingFraction) * 2.5D);
    }

    // ------------------------------------------------------------------ afterglow

    public static boolean afterglowActive(double time, long doneTick, boolean anim) {
        double dt = time - doneTick;
        return anim && dt >= 0.0D && dt < 40.0D;
    }

    public static double afterglowFlashRadius(double dt, int event) {
        double base = event == EVENT_NORMAL ? 1.2D : 3.5D;
        double fade = 1.0D - dt / 10.0D;
        return base * (0.6D + 0.4D * fade);
    }

    public static double afterglowFlashAlpha(double dt) {
        return 1.0D - dt / 10.0D;
    }

    public static double afterglowShockRadius(double dt) {
        return 0.5D + 7.0D * Math.sqrt(dt / 40.0D);
    }

    public static float afterglowShockAlpha(double dt) {
        return (float) Math.pow(1.0D - dt / 40.0D, 1.5D);
    }

    // ------------------------------------------------------------------ upgrade orbs

    public static int upgradeOrbCount(int overclock, int regulator) {
        return overclock + regulator;
    }

    public static double upgradeOrbAngle(double time, boolean charging, double progress, boolean anim, int index,
        int count) {
        double speed = anim ? (charging ? 0.09D + 0.1D * progress : 0.035D) : 0.4D;
        double base = anim ? time * speed : 0.4D;
        return base + index * (Math.PI * 2.0D / count);
    }

    public static double upgradeOrbRadius(boolean charging, double time, int index, boolean anim) {
        double pulse = anim ? 0.85D + 0.15D * Math.sin(time * 0.3D + index) : 1.0D;
        return 0.3D * (charging ? 1.25D : 1.0D) * pulse;
    }

    public static double upgradeOrbY(double angle, int index) {
        return 1.2D + Math.sin(angle * 2.0D + index) * 0.08D;
    }

    // ------------------------------------------------------------------ preview alpha

    public static float previewAlpha(double time) {
        return io.github.miguelsilvaporto.sccport.structure.StructureStyle.previewAlpha(time);
    }
}
