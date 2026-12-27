/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Timelines and positions adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * client/star/GreatCrafterRenderer.java and star/GreatCrafterBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.assembly;

/** Pure timelines, orbits and preview positions of the Big and Huge Calculation Crafters. */
public final class CrafterAssembly {

    public static final int BIG = 3;
    public static final int HUGE = 5;

    private CrafterAssembly() {}

    public static int normalizedSize(int size) {
        return size >= HUGE ? HUGE : BIG;
    }

    public static int reach(int size) {
        return normalizedSize(size) / 2;
    }

    public static int pillarHeight(int size) {
        return normalizedSize(size) >= HUGE ? 2 : 1;
    }

    public static double focusY(int size) {
        return normalizedSize(size) >= HUGE ? 2.15D : 1.65D;
    }

    public static boolean shockwaveActive(long sinceFormed, long formedAt) {
        long since = sinceFormed - formedAt;
        return formedAt != Long.MIN_VALUE && since >= 0L && since < 30L;
    }

    public static double shockwaveProgress(long since, float partialTicks) {
        return ((float) since + partialTicks) / 30.0D;
    }

    public static double shockwaveRadius(int size, double progress) {
        return (reach(size) + 1.2D) * progress;
    }

    public static double shockwaveAlpha(double progress) {
        return 0.8D * (1.0D - progress);
    }

    public static double groundRingRadius(int size) {
        return reach(size) + 0.45D;
    }

    public static double groundRingAlpha(boolean working) {
        return working ? 0.55D : 0.28D;
    }

    public static double groundRingRotation(double time, boolean working, boolean anim) {
        return anim ? time * (working ? 1.2D : 0.3D) : 0.0D;
    }

    public static double cornerX(int size, int corner) {
        int r = reach(size);
        return (corner == 0 || corner == 3 ? -r : r) + 0.5D;
    }

    public static double cornerZ(int size, int corner) {
        int r = reach(size);
        return (corner < 2 ? -r : r) + 0.5D;
    }

    public static double cornerY(int size) {
        return pillarHeight(size) + 1.05D;
    }

    public static double cornerBeamAlpha(boolean working) {
        return working ? 0.7D : 0.3D;
    }

    public static double cornerBeamU(double time, boolean anim) {
        return anim ? AssemblyMath.wrap(time) * 0.03D : 0.0D;
    }

    public static double cornerGlowPulse(double time, int corner) {
        return 0.8D + 0.2D * Math.sin(time * 0.9D + corner * 1.7D);
    }

    public static double cornerGlowRadius(double pulse, boolean working) {
        return working ? 0.42D * pulse : 0.26D;
    }

    public static double cornerGlowAlpha(boolean working) {
        return working ? 0.9D : 0.6D;
    }

    public static double cornerRibbonAlpha(double pulse, boolean working) {
        return working ? 0.75D * pulse : 0.8D * pulse;
    }

    public static double cornerRibbonU(double time, boolean anim) {
        return anim ? AssemblyMath.wrap(time) * 0.08D : 0.0D;
    }

    public static double focusGlowPulse(double time) {
        return 0.85D + 0.15D * Math.sin(time * 0.12D);
    }

    public static double focusGlowRadius(int size, double pulse, boolean working) {
        return (working ? 0.75D : 0.4D) * pulse;
    }

    public static double focusGlowAlpha(boolean working) {
        return working ? 0.55D : 0.22D;
    }

    public static double focusFlatAlpha(boolean working) {
        return working ? 0.5D : 0.2D;
    }

    public static double resultItemY(int size, double time) {
        return focusY(size) + Math.sin(time * 0.07D) * 0.06D;
    }

    public static float resultItemScale(int size) {
        return normalizedSize(size) >= HUGE ? 1.25F : 0.9F;
    }

    public static double resultItemRotation(double time, boolean anim) {
        return anim ? time * 3.0D : 0.0D;
    }

    public static float otherItemScale(int size) {
        return normalizedSize(size) >= HUGE ? 0.5F : 0.38F;
    }

    public static double otherItemOrbitRadius(int size) {
        return normalizedSize(size) >= HUGE ? 2.1D : 1.3D;
    }

    public static double otherItemAngle(double time, int index, int count, boolean anim) {
        double spin = anim ? time * 0.035D : 0.0D;
        return spin + index * (Math.PI * 2.0D / count);
    }

    public static double otherItemY(int size, double time, int index, boolean anim) {
        double bob = anim ? Math.sin(time * 0.05D + index) * 0.12D : 0.0D;
        return focusY(size) - 0.25D + bob;
    }

    public static double otherItemRotation(double time, int index, boolean anim) {
        return (anim ? time * 2.0D : 0.0D) + index * 40.0D;
    }

    public static double patternPhase(double time) {
        return AssemblyMath.frac(time % 24.0D / 24.0D);
    }

    public static double patternCollapse(double time) {
        double phase = patternPhase(time);
        return phase * phase;
    }

    public static double patternOrbitRadius(int size, double time) {
        double collapse = patternCollapse(time);
        return (normalizedSize(size) >= HUGE ? 1.15D : 0.8D) * (1.0D - collapse) + 0.08D;
    }

    public static double patternAngle(double time, int denseIndex, int count, boolean anim) {
        double spin = anim ? -time * 0.02D : 0.0D;
        return spin + denseIndex * (Math.PI * 2.0D / count);
    }

    public static double patternY(int size, double time, int denseIndex, boolean anim) {
        double bob = anim ? Math.sin(time * 0.1D + denseIndex) * 0.05D : 0.0D;
        return focusY(size) + bob;
    }

    public static float patternScale(int size, double time, boolean anim) {
        double collapse = anim ? patternCollapse(time) : 1.0D;
        return (float) ((normalizedSize(size) >= HUGE ? 0.42D : 0.32D) * (1.0D - 0.6D * collapse));
    }

    public static double patternRotation(double time, int denseIndex, boolean anim) {
        return (anim ? time * 4.0D : 0.0D) + denseIndex * 40.0D;
    }

    /** Pulse from the draw-in flash when the pattern phase passes 0.86; returns NaN when off. */
    public static double patternFlashProgress(double time, boolean anim) {
        if (!anim) {
            return Double.NaN;
        }
        double phase = patternPhase(time);
        if (phase <= 0.86D) {
            return Double.NaN;
        }
        return (phase - 0.86D) / 0.14D;
    }

    public static float patternFlashRadius(double progress) {
        return (float) (0.5D + 0.7D * progress);
    }

    public static float patternFlashAlpha(double progress) {
        return (float) (0.8D * (1.0D - progress));
    }

    public static float previewAlpha(double time) {
        return io.github.miguelsilvaporto.sccport.structure.StructureStyle.previewAlpha(time);
    }

    /** Relative render box of the original: inflate reach+0.5 in X/Z and 5+reach upward. */
    public static void renderBox(int size, double[] out6) {
        double inflate = reach(size) + 0.5D;
        out6[0] = -inflate;
        out6[1] = 0.0D;
        out6[2] = -inflate;
        out6[3] = 1.0D + inflate;
        out6[4] = 1.0D + 5.0D + reach(size);
        out6[5] = 1.0D + inflate;
    }
}
