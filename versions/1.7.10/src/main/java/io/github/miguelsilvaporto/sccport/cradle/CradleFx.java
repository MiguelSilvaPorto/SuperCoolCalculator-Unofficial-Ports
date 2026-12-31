/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Pure numbers of the Stellar Cradle renderer and window, adapted from Super Cool Calculator
 * 1.7.3 by XxRonaldxX (MIT), client/star/{StellarCradleRenderer,CradleShow,StarFx}.java and
 * client/screen/{StellarCradleScreen,StarForgeScreen,StarFx}.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

import java.util.Random;

import io.github.miguelsilvaporto.sccport.assembly.AssemblyMath;

/** Pure positions, colours, alphas and timelines of the Stellar Cradle. No GL, no Minecraft. */
public final class CradleFx {

    public static final int[][] CORNERS = CradleCore.CORNERS;
    public static final int EMPTY_GLOW = 6539504;
    public static final int BUILD_GLOW = 9429247;
    public static final int BARRIER_LOW = 16738906;
    public static final int BARRIER_OK = 9429247;
    public static final int HOLE_DARK = 16756312;
    public static final int PULSAR_GOLD = 12576511;
    public static final int BLACK_HOLE_BLUE = 11563263;
    public static final int WHITE = 16777215;
    public static final int SUPERNOVA_COLOUR = 15135999;
    public static final int SHOW_COLLAPSE_DISC = 16751164;

    public static final double FOCUS_Y = 2.55D;
    public static final double FOOT_TOP = 0.6875D;
    public static final double COIL_TIP_LIFT = 1.84375D;
    public static final double COIL_OUTER = 0.6875D;
    public static final double SHOCKWAVE_NEAR = 40.0D;
    public static final double SHOCKWAVE_DUST = 70.0D;
    public static final double SHOCKWAVE_CONSTELLATION = 60.0D;

    private static final double[] RING_SCALE = { 1.0D, 0.92D, 0.84D };
    private static final double[] RING_TILT = { 18.0D, 72.0D, 45.0D };
    private static final double[] RING_SPIN = { 1.0D, -1.35D, 0.8D };
    private static final double[][][] CONSTELLATION_NODES = new double[8][][];

    private CradleFx() {}

    // ------------------------------------------------------------------ render() and stage colours

    public static double focusY(int size) {
        return FOCUS_Y + (size - 3) * 0.35D;
    }

    public static double scaleOf(int size) {
        return size >= 7 ? 2.3D : (size >= 5 ? 1.7D : 1.0D);
    }

    public static double classRadius(Stage stage) {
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

    public static double radius(Stage stage, Stage igniteTarget, double since, int ignitePermille) {
        if (stage == Stage.IGNITING) {
            double time = Math.min(since / 60.0D, ignitePermille / 1000.0D + 0.05D);
            return 0.04D + classRadius(igniteTarget) * 0.8D * AssemblyMath.ease(time);
        }
        if (stage == Stage.SUPERNOVA) {
            double t = Math.min(1.0D, since / 200.0D);
            double r = classRadius(stage) * (1.0D + 0.35D * t);
            double left = 200.0D - since;
            if (left < 14.0D) {
                double f = 1.0D - Math.max(0.0D, left) / 14.0D;
                r *= 1.0D + 1.2D * f * f;
            }
            return r;
        }
        return classRadius(stage);
    }

    public static int colour(Stage stage, Stage igniteTarget, double since) {
        if (stage == Stage.IGNITING) {
            return igniteTarget.colour();
        }
        if (stage == Stage.SUPERNOVA) {
            double t = Math.min(1.0D, since / 200.0D);
            return AssemblyMath.mix(Stage.BLUE_GIANT.colour(), WHITE, (float) (t * t));
        }
        return stage.colour();
    }

    public static float stageOpacity(boolean formed) {
        return formed ? 1.0F : 0.45F;
    }

    public static float starRotation(double game, boolean anim) {
        return anim ? (float) (AssemblyMath.wrap(game) * 0.03D) : 0.0F;
    }

    public static float starPulse(double game, boolean anim) {
        return anim ? 1.0F + 0.04F * (float) Math.sin(game * 0.07D) : 1.0F;
    }

    public static float starAlpha(float opacity, Stage stage, boolean dying, double game, boolean anim) {
        float alpha = opacity;
        if (dying && stage != Stage.SUPERNOVA && anim) {
            alpha *= 0.75F + 0.25F * (float) Math.abs(Math.sin(game * 0.9D) * Math.sin(game * 0.37D));
        }
        return alpha;
    }

    public static int starMixColour(int rgb) {
        return AssemblyMath.mix(rgb, WHITE, 0.4F);
    }

    public static boolean supernovaBarrierLow(double since, int barrierPermille) {
        float barrier = barrierPermille / 1000.0F;
        return barrier < Math.min(1.0D, since / 160.0D);
    }

    public static int supernovaRingColour(boolean low) {
        return low ? BARRIER_LOW : BARRIER_OK;
    }

    public static float supernovaRingPulse(double game, boolean anim) {
        return anim ? 0.8F + 0.2F * (float) Math.sin(game * 1.3D) : 1.0F;
    }

    public static float supernovaRingAlpha(int barrierPermille, float pulse) {
        return (0.15F + 0.5F * (barrierPermille / 1000.0F)) * pulse;
    }

    public static float supernovaFlatAlpha(int barrierPermille, float pulse) {
        return 0.3F * (barrierPermille / 1000.0F) * pulse;
    }

    public static float pulsarWave(double game, boolean anim) {
        double phase = game % 40.0D / 40.0D;
        if (!anim) {
            return 0.5F;
        }
        return phase < 0.5D ? (float) Math.pow(1.0D - phase * 2.0D, 1.5D) : 0.0F;
    }

    public static void pulsarAxis(double game, boolean anim, double[] out) {
        double angle = anim ? game * 0.25D : 0.8D;
        double tilt = Math.toRadians(35.0D);
        double ax = Math.cos(angle) * Math.sin(tilt) + 0.15D;
        double ay = Math.cos(tilt);
        double az = Math.sin(angle) * Math.sin(tilt);
        double len = Math.sqrt(ax * ax + ay * ay + az * az);
        out[0] = ax / len;
        out[1] = ay / len;
        out[2] = az / len;
    }

    public static double pulsarGlowRadius(double scale, double wave) {
        return classRadius(Stage.PULSAR) * scale * 3.0D + wave * 1.6D * scale;
    }

    public static float pulsarGlowAlpha(float wave, float opacity) {
        return (0.3F + 0.5F * wave) * opacity;
    }

    public static double pulsarPlasmaRadius(double scale) {
        return classRadius(Stage.PULSAR) * scale * 1.3D;
    }

    public static double pulsarCoreRadius(double scale) {
        return classRadius(Stage.PULSAR) * scale;
    }

    // ------------------------------------------------------------------ hole, collapse, afterglow

    public static double holeRadius(int lifePermille, boolean merged, double scale) {
        return (1.55D + 0.45D * (lifePermille / 1000.0D)) * (merged ? 1.2D : 1.0D) * (1.0D + (scale - 1.0D) * 0.75D);
    }

    public static double holeRotation(double game, boolean anim) {
        return anim ? game * 0.35D : 0.0D;
    }

    public static int holeFrame(double rotation) {
        return (int) (Math.floor(rotation) % 32.0D);
    }

    public static float holeFrameBlend(double rotation) {
        return (float) (rotation - Math.floor(rotation));
    }

    public static float holeSpriteAlpha(float opacity, boolean dying, double game, boolean anim) {
        float alpha = opacity;
        if (dying && anim) {
            alpha *= 0.7F + 0.3F * (float) Math.abs(Math.sin(game * 0.6D));
        }
        return alpha;
    }

    public static float holeAlpha(int feedRate, float opacity, boolean dying, double game, boolean anim) {
        return (feedRate > 0 ? 0.45F : 0.2F) * holeSpriteAlpha(opacity, dying, game, anim);
    }

    public static double collapseRemaining(double since) {
        return Math.max(0.0D, 1.0D - since / 72.0D);
    }

    public static boolean afterglowActive(double elapsed, boolean anim) {
        return anim && elapsed >= 0.0D && elapsed <= 40.0D;
    }

    public static int afterglowColour(int kind, int stageColour) {
        switch (kind) {
            case 1:
                return AssemblyMath.mix(stageColour, WHITE, 0.5F);
            case 4:
                return 16742986;
            case 5:
            case 6:
            case 7:
                return HOLE_DARK;
            default:
                return SUPERNOVA_COLOUR;
        }
    }

    public static boolean afterglowBig(int kind) {
        return kind == 3 || kind == 4;
    }

    public static float afterglowFlashAlpha(double elapsed) {
        return (float) (1.0D - elapsed / 12.0D);
    }

    public static double afterglowFlashRadius(double elapsed, int kind) {
        float alpha = afterglowFlashAlpha(elapsed);
        return (afterglowBig(kind) ? 5.0D : 1.8D) * (0.6D + 0.4D * alpha);
    }

    public static double afterglowShockRadius(double elapsed, int kind) {
        double frac = elapsed / 40.0D;
        return 0.5D + (afterglowBig(kind) ? 9.0D : 5.0D) * Math.sqrt(frac);
    }

    public static float afterglowShockAlpha(double elapsed) {
        return (float) Math.pow(1.0D - elapsed / 40.0D, 1.5D);
    }

    // ------------------------------------------------------------------ small formed, beams, rings

    public static double coilFootX(int corner) {
        return CORNERS[corner & 3][0] < 0 ? -0.75D : 1.75D;
    }

    public static double coilFootZ(int corner) {
        return CORNERS[corner & 3][1] < 0 ? -0.75D : 1.75D;
    }

    public static double coilFootY() {
        return FOOT_TOP;
    }

    public static double coilTipX(int corner) {
        return coilFootX(corner);
    }

    public static double coilTipY() {
        return FOOT_TOP + COIL_TIP_LIFT;
    }

    public static double coilTipZ(int corner) {
        return coilFootZ(corner);
    }

    public static double greatTipX(int size, int corner) {
        return CORNERS[corner & 3][0] * CradleMultiblock.reach(size) + 0.5D;
    }

    public static double greatTipY(int size, int corner) {
        return CradleMultiblock.pillarHeight(size) + 1.02D;
    }

    public static double greatTipZ(int size, int corner) {
        return CORNERS[corner & 3][1] * CradleMultiblock.reach(size) + 0.5D;
    }

    public static double tipX(int size, int corner) {
        return size > 3 ? greatTipX(size, corner) : coilTipX(corner);
    }

    public static double tipY(int size, int corner) {
        return size > 3 ? greatTipY(size, corner) : coilTipY();
    }

    public static double tipZ(int size, int corner) {
        return size > 3 ? greatTipZ(size, corner) : coilTipZ(corner);
    }

    public static double crystalLift(int size) {
        return size >= 7 ? 3.2D : 2.2D;
    }

    public static double crystalX(int size, int corner) {
        return tipX(size, corner);
    }

    public static double crystalY(int size, int corner) {
        return tipY(size, corner) + crystalLift(size);
    }

    public static double crystalZ(int size, int corner) {
        return tipZ(size, corner);
    }

    /** Original formedAt timeline, separate from the stage timeline used by the star. */
    public static double formationSince(double game, long formedAt) {
        return game - formedAt;
    }

    /** Ease of the coil raise, formation shockwave and deck ring fade (from formedAt). */
    public static double formationEase(double formedSince, boolean anim) {
        return anim ? AssemblyMath.ease(Math.max(0.0D, Math.min(1.0D, formedSince / 24.0D))) : 1.0D;
    }

    public static double coilEase(double formedSince, boolean anim) {
        return formationEase(formedSince, anim);
    }

    public static double coilSpinDegrees(double game, int corner, boolean live, boolean anim) {
        return anim ? (game * (live ? 2.5D : 0.4D) + corner * 90.0D) % 360.0D : 0.0D;
    }

    public static int smallBaseTint(Stage stage, Stage igniteTarget, double since, boolean live, double game,
        boolean anim) {
        int base = colour(stage, igniteTarget, since);
        int rgb = live ? (stage != Stage.BLACK_HOLE && stage != Stage.COLLAPSE ? base : HOLE_DARK) : EMPTY_GLOW;
        float factor = live ? 0.85F + (anim ? 0.15F * (float) Math.sin(game * 0.2D) : 0.0F)
            : 0.6F + (anim ? 0.15F * (float) Math.sin(game * 0.05D) : 0.0F);
        return AssemblyMath.scale(rgb, factor);
    }

    public static int greatBaseTint(Stage stage, Stage igniteTarget, double since, boolean live) {
        if (!live) {
            return EMPTY_GLOW;
        }
        if (stage == Stage.BLACK_HOLE || stage == Stage.COLLAPSE) {
            return HOLE_DARK;
        }
        return colour(stage, igniteTarget, since);
    }

    public static boolean smallShockwaveActive(double since, boolean anim) {
        return anim && since >= 0.0D && since < 18.0D;
    }

    public static double smallShockwaveT(double since, int index) {
        return (since - index * 5.0D) / 13.0D;
    }

    public static double smallShockwaveRadius(double t) {
        return 0.4D + 2.4D * AssemblyMath.ease(t);
    }

    public static float smallShockwaveAlpha(double t) {
        return (float) (0.9D * (1.0D - t));
    }

    public static boolean greatShockwaveActive(double since, boolean anim) {
        return anim && since >= 0.0D && since < 30.0D;
    }

    public static double greatShockwaveT(double since, int index) {
        return (since - index * 7.0D) / 18.0D;
    }

    public static double greatShockwaveRadius(double t, int reach) {
        return 0.4D + (reach + 0.9D) * AssemblyMath.ease(t);
    }

    public static float greatShockwaveAlpha(double t) {
        return (float) (0.9D * (1.0D - t));
    }

    public static int beamColour(Stage stage, Stage igniteTarget, double since) {
        if (stage == Stage.BLACK_HOLE) {
            return BLACK_HOLE_BLUE;
        }
        return AssemblyMath.mix(colour(stage, igniteTarget, since), WHITE, 0.35F);
    }

    public static boolean beamActive(Stage stage) {
        return stage == Stage.IGNITING || stage == Stage.SUPERNOVA || stage == Stage.COLLAPSE;
    }

    public static float beamScroll(double game, boolean anim, Stage stage) {
        return anim ? (float) (-AssemblyMath.wrap(game) * (beamActive(stage) ? 0.3D : 0.08D)) : 0.0F;
    }

    public static float beamPulse(double game, int corner, boolean anim) {
        return anim ? 0.8F + 0.2F * (float) Math.sin(game * 1.7D + corner * 2.1D) : 1.0F;
    }

    public static float beamWidth(Stage stage) {
        return beamActive(stage) ? 0.12F : 0.05F;
    }

    public static float beamBillboardRadius(Stage stage) {
        return beamActive(stage) ? 0.34F : 0.2F;
    }

    public static double beamStopDistance(double length, double starRadius) {
        return Math.max(0.1D, length - starRadius * 0.8D);
    }

    public static double ringRadius(Stage stage, double radiusScaled, double scale) {
        double radius = stage.live() ? Math.max(0.55D * scale, Math.min(1.1D * scale, radiusScaled + 0.3D)) : 0.4D;
        if (stage == Stage.PULSAR) {
            radius = 0.7D * scale;
        }
        if (stage == Stage.BLACK_HOLE || stage == Stage.COLLAPSE) {
            radius = 1.8D * (1.0D + (scale - 1.0D) * 0.3D);
        }
        return radius;
    }

    public static double ringSpeed(Stage stage) {
        switch (stage) {
            case EMPTY:
                return 0.3D;
            case COLLAPSE:
            case BLACK_HOLE:
                return 2.5D;
            case PULSAR:
            case SUPERNOVA:
            case IGNITING:
                return 4.0D;
            default:
                return 1.2D;
        }
    }

    public static double ringTurn(double game, Stage stage, boolean anim) {
        return anim ? game * ringSpeed(stage) % 360.0D : 20.0D;
    }

    public static double ringScaleFactor(int index) {
        return RING_SCALE[index % 3];
    }

    public static double ringTiltDegrees(int index, double game, boolean anim) {
        return RING_TILT[index % 3] + (anim ? 5.0D * Math.sin(game * 0.03D + index) : 0.0D);
    }

    public static double ringYawDegrees(int index, double game, Stage stage, boolean anim) {
        return ringTurn(game, stage, anim) * RING_SPIN[index % 3] + index * 60.0D;
    }

    // ------------------------------------------------------------------ companions

    public static int companionCount(int mult) {
        return mult - 1;
    }

    public static double companionOrbitRadius(int reach, Stage stage, double since) {
        double radius = reach + 0.9D;
        if (stage == Stage.COLLAPSE) {
            radius *= 0.35D + 0.65D * Math.max(0.0D, 1.0D - since / 72.0D);
        }
        return radius;
    }

    public static double companionAngle(double game, Stage stage, boolean anim, int index, int count) {
        double base = anim ? game * (stage == Stage.PULSAR ? 0.05D : 0.022D) : 0.5D;
        return base + index * (Math.PI * 2.0D / count);
    }

    public static double companionY(double focusY, double angle, int index) {
        return focusY + Math.sin(angle + index) * 0.35D;
    }

    public static double companionX(double focusX, double angle, double orbit) {
        return focusX + Math.cos(angle) * orbit;
    }

    public static double companionZ(double focusZ, double angle, double orbit) {
        return focusZ + Math.sin(angle) * orbit;
    }

    public static double companionBaseRadius(Stage stage) {
        if (stage == Stage.BLACK_HOLE) {
            return 0.32D;
        }
        return Math.max(0.2D, classRadius(stage) * 0.5D);
    }

    public static int companionColour(Stage stage, Stage igniteTarget, double since, int colour) {
        if (stage == Stage.PULSAR) {
            return PULSAR_GOLD;
        }
        if (stage == Stage.COLLAPSE) {
            return HOLE_DARK;
        }
        return colour;
    }

    public static float companionRotation(double game, int index, boolean anim) {
        return anim ? (float) (AssemblyMath.wrap(game) * 0.04D + index) : 0.0F;
    }

    // ------------------------------------------------------------------ CradleShow

    public static int showColour(Stage stage, int colour, boolean live) {
        if (stage == Stage.BLACK_HOLE || stage == Stage.COLLAPSE) {
            return HOLE_DARK;
        }
        if (stage == Stage.PULSAR) {
            return PULSAR_GOLD;
        }
        return live ? colour : EMPTY_GLOW;
    }

    public static int showGlowColour(Stage stage, int showColour) {
        if (stage == Stage.BLACK_HOLE) {
            return BLACK_HOLE_BLUE;
        }
        return AssemblyMath.mix(showColour, WHITE, 0.2F);
    }

    public static float showOpacity(boolean live) {
        return live ? 1.0F : 0.35F;
    }

    public static int showShockCount(int size) {
        return size >= 7 ? 5 : 3;
    }

    public static double showShockBaseRadius(int reach, int size) {
        return reach + (size >= 7 ? 1.3D : 1.1D);
    }

    public static double showShockRadius(double base, int index) {
        return base * (1.0D - index * 0.12D) + index % 2 * 0.3D;
    }

    public static double showShockSpeed(Stage stage, boolean live, int index) {
        double speed = live ? (stage != Stage.PULSAR && stage != Stage.SUPERNOVA ? 0.014D : 0.045D) : 0.004D;
        return speed * (1.0D + index * 0.25D);
    }

    public static double showShockDirection(int index) {
        return index % 2 == 0 ? 1.0D : -1.4D;
    }

    public static double showShockYawDegrees(int index, int count) {
        return 360.0D * index / count;
    }

    public static double showShockSpinDegrees(double game, boolean anim, int index) {
        return anim ? AssemblyMath.wrap(game) * 0.1D * showShockDirection(index) : 0.0D;
    }

    public static double showShockTiltDegrees(int index, double game, boolean anim, boolean live) {
        double tilt = 24.0D + (26.0D * index) % 70.0D;
        if (anim && live) {
            tilt += 4.0D * Math.sin(game * 0.02D + index);
        }
        return tilt;
    }

    public static double showShockYawRadians(double game, boolean anim, Stage stage, boolean live, int index) {
        return anim ? AssemblyMath.wrap(game) * showShockSpeed(stage, live, index) * showShockDirection(index) + index
            : index;
    }

    public static double showPlasmaRadius(boolean big, boolean hole) {
        return big ? (hole ? 5.2D : 4.4D) : 3.3D;
    }

    public static int showPlasmaColour(boolean hole, int glowColour) {
        return hole ? SHOW_COLLAPSE_DISC : glowColour;
    }

    public static float showPlasmaAlpha(boolean hole) {
        return hole ? 0.75F : 0.4F;
    }

    public static double showPlasmaTiltXDegrees(boolean hole, int layer) {
        return hole ? 12.0D : 6.0D + layer * 3.0D;
    }

    public static double showPlasmaTiltZDegrees(boolean hole) {
        return hole ? 8.0D : 0.0D;
    }

    public static double showPlasmaYawRadians(double game, boolean anim, int layer) {
        return anim ? AssemblyMath.wrap(game) * (0.08D + layer * 0.05D) * (layer == 0 ? 1 : -1) : 0.0D;
    }

    public static double showCrystalRadius(boolean big, int layer) {
        return (big ? 0.75D : 0.55D) - layer * 0.1D;
    }

    public static double showCrystalYawRadians(double game, boolean anim, int corner, int layer) {
        double turn = anim ? game * 0.04D * (corner % 2 == 0 ? 1 : -1) : 0.0D;
        return turn * (layer == 0 ? 1.0D : -1.5D);
    }

    public static double showCrystalTiltDegrees(int layer) {
        return layer == 0 ? 0.0D : 70.0D;
    }

    public static double showCrystalPulse(double game, boolean anim) {
        return anim ? 1.0D + 0.07D * Math.sin(game * 0.11D) + 0.04D * Math.sin(game * 0.37D) : 1.0D;
    }

    public static double showCrystalGlowRadius(boolean big) {
        return big ? 1.0D : 0.75D;
    }

    public static double showOctaSize(boolean big) {
        return big ? 0.34D : 0.26D;
    }

    public static double showOctaRotation(double game, boolean anim, int corner) {
        return anim ? AssemblyMath.wrap(game) * 0.07D + corner : corner;
    }

    public static double showCrystalBob(double game, boolean anim, int corner) {
        return anim ? Math.sin(game * 0.06D + corner * 1.6D) * 0.12D : 0.0D;
    }

    public static int showDustCount(boolean near, boolean big) {
        if (near) {
            return big ? 90 : 44;
        }
        return big ? 36 : 18;
    }

    public static double showDustSpeed(Stage stage) {
        return stage == Stage.PULSAR ? 0.0045D : 0.0022D;
    }

    public static double showDustFrac(double game, boolean anim, int index, int count, Stage stage) {
        return ((anim ? game * showDustSpeed(stage) : 0.3D) + (double) index / count) % 1.0D;
    }

    public static double showDustOrbitRadius(int reach, double radiusScaled, int index, double frac) {
        double sq = frac * frac;
        return (reach + 1.2D + 0.6D * (index % 3)) * (1.0D - sq) + radiusScaled * 0.6D * sq;
    }

    public static double showDustAngle(int index, double frac) {
        return index * 2.399963D + frac * 7.5D + (index % 2 == 0 ? 0.0D : Math.PI);
    }

    public static double showDustY(double focusY, double frac, int index) {
        return 0.7D + (focusY - 0.7D) * Math.pow(frac, 0.65D) + Math.sin(index * 3.7D) * 0.35D * (1.0D - frac);
    }

    public static float showDustAlpha(double frac, Stage stage) {
        float alpha = (float) Math.sin(Math.PI * Math.min(1.0D, frac * 1.05D)) * 0.9F;
        return stage == Stage.BLACK_HOLE ? alpha * 0.7F : alpha;
    }

    public static double showDustHalf(int index) {
        return 0.07D + 0.05D * (index % 3);
    }

    public static int showDustColour(int index, int glowColour) {
        return index % 4 == 0 ? WHITE : glowColour;
    }

    public static int showConstellationCount(boolean big) {
        return big ? 22 : 12;
    }

    public static long showConstellationSeed(boolean big) {
        return big ? 7771L : 3331L;
    }

    public static double[][] showConstellationNodes(int size) {
        int normalized = CradleCore.normalizeSize(size);
        double[][] cached = CONSTELLATION_NODES[normalized];
        if (cached != null) {
            return cached;
        }
        boolean big = normalized >= 7;
        int count = showConstellationCount(big);
        double radius = CradleMultiblock.reach(normalized) + 0.35D;
        Random random = new Random(showConstellationSeed(big));
        double[][] nodes = new double[count][2];
        for (int i = 0; i < count; i++) {
            nodes[i][0] = (random.nextDouble() * 2.0D - 1.0D) * radius;
            nodes[i][1] = (random.nextDouble() * 2.0D - 1.0D) * radius;
            if (Math.abs(nodes[i][0]) < 0.7D && Math.abs(nodes[i][1]) < 0.7D) {
                nodes[i][0] += nodes[i][0] < 0.0D ? -1.0D : 1.0D;
            }
        }
        CONSTELLATION_NODES[normalized] = nodes;
        return nodes;
    }

    public static double showConstellationPulse(double game, boolean anim, int index) {
        return anim ? Math.sin(game * 0.06D - index * 0.7D) * 0.5D + 0.5D : 0.5D;
    }

    public static double showConstellationStarPulse(double game, boolean anim, int index) {
        return anim ? Math.sin(game * 0.06D - index * 0.7D + 1.0D) * 0.5D + 0.5D : 0.5D;
    }

    public static float showConstellationLineAlpha(double game, boolean anim, int index, float alpha) {
        double pulse = showConstellationPulse(game, anim, index);
        return (0.28F + 0.45F * (float) pulse) * alpha;
    }

    public static double showConstellationStarHalf(int index, double pulse) {
        return 0.1D + 0.08D * (index % 3) + 0.05D * pulse;
    }

    public static float showConstellationStarAlpha(double pulse) {
        return (float) (0.6D + 0.4D * pulse);
    }

    public static int showConstellationStarColour(int index, int colour) {
        return index % 4 == 0 ? WHITE : colour;
    }

    public static int showRayCount(boolean big) {
        return big ? 26 : 16;
    }

    public static double showRayFactor(Stage stage) {
        switch (stage) {
            case RED_DWARF:
                return 1.4D;
            case YELLOW_STAR:
                return 2.0D;
            case SUPERNOVA:
                return 3.6D;
            case PULSAR:
                return 1.2D;
            default:
                return 2.8D;
        }
    }

    public static double showRayTilt(int index, int count) {
        return 1.0D - 2.0D * (index + 0.5D) / count;
    }

    public static double showRayRing(int index, int count) {
        double tilt = showRayTilt(index, count);
        return Math.sqrt(1.0D - tilt * tilt);
    }

    public static double showRayAngle(double game, boolean anim, int index) {
        return index * 2.399963D + (anim ? game * 0.012D : 0.0D);
    }

    public static double showRayFlicker(double game, boolean anim, int index) {
        return anim ? 0.55D + 0.45D * Math.sin(game * 0.15D + index * 1.9D) : 0.8D;
    }

    public static double showRayLength(double radiusScaled, double factor, double flicker, int index) {
        return radiusScaled * (1.0D + factor * (0.5D + 0.5D * flicker) * (index % 3 == 0 ? 1.0D : 0.6D));
    }

    public static double showRayStartRadius(double radiusScaled) {
        return radiusScaled * 0.9D;
    }

    public static double showRayWidthStart(double radiusScaled) {
        return 0.3D * radiusScaled + 0.15D;
    }

    public static double showBoltEndDistance(double radiusScaled) {
        return radiusScaled * 0.8D;
    }

    public static long showBoltSeedBase(double game, boolean anim) {
        return anim ? (long) (game / 2.0D) : 0L;
    }

    public static long showBoltSeed(long base, int corner, int sub) {
        return base + corner * 7L + sub * 13L;
    }

    public static long showNeighbourBoltSeed(long base, int corner) {
        return base + corner * 31L;
    }

    public static boolean showNeighbourBolt(double base, int corner, boolean big, boolean near) {
        return near && (big || (base + corner) % 2L == 0L);
    }

    public static boolean showBoltVisible(double timeValue, long seed, Stage stage) {
        if (timeValue == 0.0D || stage == Stage.SUPERNOVA) {
            return true;
        }
        double wobble = Math.sin(timeValue * 0.31D + seed) + Math.sin(timeValue * 0.13D + seed * 2.0D);
        return !(wobble < -0.2D);
    }

    public static double showSkyBeamWidth(int size, Stage stage) {
        return (size >= 7 ? 2.4D : 1.5D) * (stage == Stage.SUPERNOVA ? 1.6D : 1.0D);
    }

    public static double showSkyBeamTop(double focusY) {
        return focusY + 220.0D;
    }

    public static double showSkyBeamStartY(double focusY, double radiusScaled) {
        return focusY + radiusScaled * 0.6D;
    }

    public static double showSkyBeamGlowEndY(double focusY) {
        return focusY + 120.0D;
    }

    public static float showSkyBeamScroll(double game, boolean anim) {
        return anim ? (float) (-AssemblyMath.wrap(game) * 0.04D) : 0.0F;
    }

    public static int showPulsarJetLength(int size) {
        return size >= 7 ? 12 : 8;
    }

    public static void showPulsarJetAxis(double game, double[] out) {
        double angle = game * 0.25D;
        double x = Math.cos(angle) * 0.55D + 0.15D;
        double y = 0.83D;
        double z = Math.sin(angle) * 0.55D;
        double len = Math.sqrt(x * x + y * y + z * z);
        out[0] = x / len;
        out[1] = y / len;
        out[2] = z / len;
    }

    public static float showPulsarJetScroll(double game) {
        return (float) (-AssemblyMath.wrap(game) * 0.1D);
    }

    public static boolean showLodNear(double distance) {
        return distance < SHOCKWAVE_NEAR;
    }

    public static boolean showLodDust(double distance) {
        return distance < SHOCKWAVE_DUST;
    }

    public static boolean showLodConstellation(double distance) {
        return distance < SHOCKWAVE_CONSTELLATION;
    }

    public static double cameraDistanceToCenter(double camX, double camY, double camZ) {
        double dx = camX - 0.5D;
        double dy = camY - 0.5D;
        double dz = camZ - 0.5D;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    // ------------------------------------------------------------------ window star

    public static long blockSeed(int x, int y, int z) {
        // Vanilla BlockPos.asLong: 26 bits of x, 12 bits of y, 26 bits of z.
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) y & 0xFFFL) << 26 | (long) z & 0x3FFFFFFL;
    }

    public static int windowStarColour(Stage stage, Stage igniteTarget) {
        return (stage == Stage.IGNITING ? igniteTarget : stage).colour();
    }

    public static double windowEmptyRadius(double pulse) {
        return 1.5D + pulse * 0.3D;
    }

    public static double windowStarRadius(Stage stage, Stage igniteTarget, int ignitePermille, double pulse) {
        if (stage == Stage.SUPERNOVA) {
            return 15.0D + pulse * 1.5D;
        }
        Stage shown = stage == Stage.IGNITING ? igniteTarget : stage;
        double radius;
        if (shown == Stage.RED_DWARF) {
            radius = 6.0D;
        } else if (shown == Stage.YELLOW_STAR) {
            radius = 9.0D;
        } else {
            radius = 13.0D;
        }
        if (stage == Stage.IGNITING) {
            radius = 1.5D + radius * ignitePermille / 1000.0D;
        }
        return radius;
    }

    public static boolean windowPulsarBurst(long gameTime) {
        return gameTime % 40L < 20L;
    }

    public static double windowPulsarDiscRadius(boolean burst) {
        return burst ? 7.0D : 4.5D;
    }

    public static int windowBarrierColour(int barrierPermille) {
        return ((int) (32.0D + 96.0D * barrierPermille / 1000.0D) << 24) | BARRIER_OK;
    }

    public static int windowGlowRadius(double radius) {
        return (int) Math.round(radius) + 8;
    }

    public static int windowRingRadius(double radius) {
        return (int) Math.round(radius) + 3;
    }

    public static int windowCornerColour(boolean formed) {
        return formed ? -7347969 : -14012096;
    }

    public static int windowEmptyColour() {
        return 1620041983;
    }

    public static int windowHoleOuterColour() {
        return 1090498136;
    }

    public static int windowHoleMidColour() {
        return -1056985512;
    }

    public static int windowHoleInnerColour() {
        return -16448758;
    }

    public static int windowHoleBandColour() {
        return -520108416;
    }

    public static int windowSpiralColour() {
        return -1058605825;
    }

    public static int windowPulsarColour() {
        return 1356393206;
    }

    public static int windowOuterDiscColour(int colour) {
        return 0x30000000 | colour & 0xFFFFFF;
    }

    public static int windowMidDiscColour(int colour) {
        return 0x70000000 | colour & 0xFFFFFF;
    }

    public static int windowCoreDiscColour(int colour) {
        return 0xFF000000 | colour & 0xFFFFFF;
    }
}
