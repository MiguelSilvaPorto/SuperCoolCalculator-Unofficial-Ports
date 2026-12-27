/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Baked quads of one item model texture batch; vertices are normalized to 0..1.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.itemmodel;

/** Immutable vertex batch sharing texture, tint, shading and blending settings. */
public final class ModelBatch {

    /** Concrete texture reference as written in the original JSON, e.g. {@code scc:item/gear3d/blade_base}. */
    public final String texture;
    /** Face tint index (-1 for none; 1 is the paint design colour). */
    public final int tintIndex;
    /** Full brightness element (neoforge_data light 15). */
    public final boolean emissive;
    /** Rendered with alpha blending (render_type minecraft:translucent). */
    public final boolean translucent;
    /** Directional face factor for GUI side lighting and world shading (1 for shade=false). */
    public final float shadeFactor;
    /** True when the element honours face shading; false for shade=false. */
    public final boolean shaded;
    public final float[] positions;
    public final float[] normals;
    public final float[] uvs;

    public ModelBatch(String texture, int tintIndex, boolean emissive, boolean translucent, float shadeFactor,
        boolean shaded, float[] positions, float[] normals, float[] uvs) {
        this.texture = texture;
        this.tintIndex = tintIndex;
        this.emissive = emissive;
        this.translucent = translucent;
        this.shadeFactor = shadeFactor;
        this.shaded = shaded;
        this.positions = positions;
        this.normals = normals;
        this.uvs = uvs;
    }

    public int vertexCount() {
        return positions.length / 3;
    }
}
