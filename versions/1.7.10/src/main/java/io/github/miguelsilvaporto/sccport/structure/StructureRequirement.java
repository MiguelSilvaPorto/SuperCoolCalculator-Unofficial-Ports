/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Structure part rule shared by the server survey and the client ghost preview, adapted
 * from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.structure;

/** One expected part of a multiblock, relative to the core block. */
public final class StructureRequirement {

    private final int index;
    private final StructurePartKind kind;
    private final int dx;
    private final int dy;
    private final int dz;
    private final boolean required;
    private final float alphaScale;
    private final int supportIndex;

    StructureRequirement(int index, StructurePartKind kind, int dx, int dy, int dz, boolean required, float alphaScale,
        int supportIndex) {
        this.index = index;
        this.kind = kind;
        this.dx = dx;
        this.dy = dy;
        this.dz = dz;
        this.required = required;
        this.alphaScale = alphaScale;
        this.supportIndex = supportIndex;
    }

    public int index() {
        return index;
    }

    public StructurePartKind kind() {
        return kind;
    }

    public int dx() {
        return dx;
    }

    public int dy() {
        return dy;
    }

    public int dz() {
        return dz;
    }

    /** False only for the optional Star Forge Focus Pylons. */
    public boolean required() {
        return required;
    }

    /** Multiplier applied to the shared pulsing ghost alpha (0.85 for masts/spires, 0.8 for pylons). */
    public float alphaScale() {
        return alphaScale;
    }

    /**
     * Index of the requirement that must be present before this part can be shown as a ghost,
     * or -1 when the part has no support condition. Used by the Star Forge pylon frame-below
     * rule of the original preview.
     */
    public int supportIndex() {
        return supportIndex;
    }
}
