/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Ghost colours, scale, light and pulse adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), client/star/StarForgeRenderer.java (ghost/renderPreview).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.structure;

/** Shared style constants of all ghost previews. */
public final class StructureStyle {

    /** Original vertex colour (0.6, 0.95, 1.0) converted to bytes. */
    public static final int GHOST_RGB = 0x99F2FF;
    public static final int FULL_BRIGHT = 0xF000F0;
    public static final float GHOST_SCALE = 0.96F;

    public static final double LINE_INFLATE = 0.002D;
    public static final float LINE_RED = 0.45F;
    public static final float LINE_GREEN = 0.90F;
    public static final float LINE_BLUE = 1.0F;
    public static final double LINE_ALPHA_FACTOR = 2.2D;

    private StructureStyle() {}

    /** Original pulse: {@code 0.32F + 0.14F * sin(time * 0.15)}. */
    public static float previewAlpha(double time) {
        return 0.32F + 0.14F * (float) Math.sin(time * 0.15D);
    }
}
