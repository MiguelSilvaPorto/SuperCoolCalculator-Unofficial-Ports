/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Baked item model node of Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * x/assets/scc/models/item (parents, elements, composite, separate transforms, display, overrides).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.itemmodel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonArray;

/** One loaded model: its geometry, display transforms, overrides and separate-transform views. */
public final class ModelNode {

    public static final int CONTEXT_GUI = 0;
    public static final int CONTEXT_GROUND = 1;
    public static final int CONTEXT_EQUIPPED = 2;
    public static final int CONTEXT_FIRST_PERSON = 3;
    public static final int CONTEXT_FRAME = 4;

    public static final String[] CONTEXT_NAMES = { "gui", "ground", "thirdperson_righthand", "firstperson_righthand",
        "fixed" };

    /** Base correction for third person hand, derived in docs/research/item-models.md. */
    public static final float[] THIRD_PERSON_BASE;
    /** Base correction for first person hand, derived in docs/research/item-models.md. */
    public static final float[] FIRST_PERSON_BASE;
    /** Base correction for the item frame, derived in docs/research/item-models.md. */
    public static final float[] FRAME_BASE;
    public static final float[] GROUND_BASE;
    public static final float[] GUI_BASE;

    static {
        float[] center = ModelMath.translation(-0.5F, -0.5F, -0.5F);

        // 1.7.10 RenderPlayer with BLOCK_3D=true and Forge EQUIPPED_BLOCK=true:
        // arm * T(-1/16, 10/16, -4/16) * Rx(20) * Ry(45) * S(-0.375, -0.375, 0.375) * T(-0.5).
        float[] oldThird = ModelMath.translation(-1.0F / 16.0F, 10.0F / 16.0F, -4.0F / 16.0F);
        oldThird = ModelMath.multiply(oldThird, ModelMath.rotationX(20.0F));
        oldThird = ModelMath.multiply(oldThird, ModelMath.rotationY(45.0F));
        oldThird = ModelMath.multiply(oldThird, ModelMath.scale(-0.375F, -0.375F, 0.375F));
        oldThird = ModelMath.multiply(oldThird, center);
        // Modern ItemInHandLayer hand frame after the arm bone:
        // Rx(-90) * Ry(180) * T(1/16, 2/16, -10/16).
        float[] modernThird = ModelMath.rotationX(-90.0F);
        modernThird = ModelMath.multiply(modernThird, ModelMath.rotationY(180.0F));
        modernThird = ModelMath
            .multiply(modernThird, ModelMath.translation(1.0F / 16.0F, 2.0F / 16.0F, -10.0F / 16.0F));
        THIRD_PERSON_BASE = ModelMath.multiply(ModelMath.inverse(oldThird), modernThird);

        // 1.7.10 first person has T(0.56, -0.52, -0.72) * Ry(45) * S(0.4) * T(-0.5); modern has only
        // the same T(0.56, -0.52, -0.72) around the display transform and its inverse Ry(-45).
        float[] first = ModelMath.translation(0.5F, 0.5F, 0.5F);
        first = ModelMath.multiply(first, ModelMath.scale(2.5F, 2.5F, 2.5F));
        first = ModelMath.multiply(first, ModelMath.rotationY(-45.0F));
        FIRST_PERSON_BASE = first;

        // Item frame: 1.7.10 Forge scales the 3D model by 0.5 (BLOCK_3D=false), the same base scale as 1.21.
        FRAME_BASE = ModelMath.identity();

        // Ground: 1.7.10 Forge scales by 0.5; modern has no base scale, only the extra 0.25 * ground scale.y.
        GROUND_BASE = ModelMath.scale(2.0F, 2.0F, 2.0F);

        // GUI: Forge already translated to (x, y, -3 + zLevel); modern adds 8,8 and scales (16,-16,16).
        GUI_BASE = ModelMath.multiply(ModelMath.translation(8.0F, 8.0F, 0.0F), ModelMath.scale(16.0F, -16.0F, 16.0F));
    }

    public final String path;
    public final boolean separate;
    public final ModelNode base;
    public final Map<String, ModelNode> perspectives;
    public final List<ModelBatch> batches;
    public final Map<String, DisplayTransform> display;
    public final boolean frontGui;
    public final boolean flat;
    public final List<ModelOverride> overrides;

    /** Raw texture variables in effect at this node (used while baking child nodes). */
    Map<String, String> rawTextures = Collections.emptyMap();
    /** Raw elements in effect at this node (used while baking children). */
    JsonArray rawElements;

    private final float[][] matrices = new float[5][];

    private ModelNode(String path, boolean separate, ModelNode base, Map<String, ModelNode> perspectives,
        List<ModelBatch> batches, Map<String, DisplayTransform> display, boolean frontGui, boolean flat,
        List<ModelOverride> overrides) {
        this.path = path;
        this.separate = separate;
        this.base = base;
        this.perspectives = perspectives == null ? Collections.<String, ModelNode>emptyMap() : perspectives;
        this.batches = batches == null ? Collections.<ModelBatch>emptyList() : batches;
        this.display = display == null ? Collections.<String, DisplayTransform>emptyMap() : display;
        this.frontGui = frontGui;
        this.flat = flat;
        this.overrides = overrides == null ? Collections.<ModelOverride>emptyList() : overrides;
    }

    public static ModelNode regular(String path, List<ModelBatch> batches, Map<String, DisplayTransform> display,
        boolean frontGui, boolean flat, List<ModelOverride> overrides) {
        return new ModelNode(path, false, null, null, batches, display, frontGui, flat, overrides);
    }

    public static ModelNode separateTransforms(String path, ModelNode base, Map<String, ModelNode> perspectives,
        List<ModelOverride> overrides) {
        return new ModelNode(path, true, base, perspectives, null, null, false, false, overrides);
    }

    /** Selects the model used for a render context: the perspective (GUI) or base for separate transforms. */
    public ModelNode resolveView(int context) {
        if (!separate) {
            return this;
        }
        ModelNode chosen;
        if (context == CONTEXT_GUI && perspectives.containsKey("gui")) {
            chosen = perspectives.get("gui");
        } else {
            chosen = base;
        }
        if (chosen == null) {
            return this;
        }
        return chosen.resolveView(context);
    }

    /** True when the original model drawn for this context has 3D elements (not a flat generated icon). */
    public boolean is3DInContext(int context) {
        ModelNode view = resolveView(context);
        return !view.flat && !view.batches.isEmpty();
    }

    public DisplayTransform displayFor(int context) {
        DisplayTransform transform = display.get(CONTEXT_NAMES[context]);
        return transform == null ? DisplayTransform.IDENTITY : transform;
    }

    /**
     * Matrix that converts normalized (0..1) model coordinates to the local coordinates expected after
     * the 1.7.10 transforms already applied for this context, cached per model and context.
     */
    public float[] matrix(int context) {
        if (separate) {
            return resolveView(context).matrix(context);
        }
        float[] cached = matrices[context];
        if (cached != null) {
            return cached;
        }
        float[] result = computeMatrix(context);
        if (context == CONTEXT_GUI) {
            result = fitGui(result);
        }
        matrices[context] = result;
        return result;
    }

    private float[] computeMatrix(int context) {
        float[] center = ModelMath.translation(-0.5F, -0.5F, -0.5F);
        float[] displayMatrix = displayFor(context).normalizedMatrix();
        switch (context) {
            case CONTEXT_GUI: {
                float[] m = ModelMath.multiply(GUI_BASE, displayMatrix);
                return ModelMath.multiply(m, center);
            }
            case CONTEXT_GROUND: {
                DisplayTransform ground = displayFor(CONTEXT_GROUND);
                float lift = 0.25F * ground.scaleY;
                float[] m = ModelMath.multiply(GROUND_BASE, ModelMath.translation(0.0F, lift, 0.0F));
                m = ModelMath.multiply(m, displayMatrix);
                return ModelMath.multiply(m, center);
            }
            case CONTEXT_EQUIPPED: {
                float[] m = ModelMath.multiply(THIRD_PERSON_BASE, displayMatrix);
                return ModelMath.multiply(m, center);
            }
            case CONTEXT_FIRST_PERSON: {
                return firstPersonMatrix(FIRST_PERSON_BASE);
            }
            case CONTEXT_FRAME:
            default: {
                float[] m = ModelMath.multiply(FRAME_BASE, displayMatrix);
                return ModelMath.multiply(m, center);
            }
        }
    }

    /** First person matrix on another base than the resting hand, see {@link FirstPersonUse}. */
    public float[] firstPersonMatrix(float[] base) {
        if (separate) {
            return resolveView(CONTEXT_FIRST_PERSON).firstPersonMatrix(base);
        }
        float[] m = ModelMath.multiply(base, displayFor(CONTEXT_FIRST_PERSON).normalizedMatrix());
        return ModelMath.multiply(m, ModelMath.translation(-0.5F, -0.5F, -0.5F));
    }

    /** Keeps every GUI vertex inside the 16x16 slot, scaling and shifting only when needed. */
    private float[] fitGui(float[] matrix) {
        if (batches.isEmpty()) {
            return matrix;
        }
        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE;
        float minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        float[] out = new float[3];
        for (ModelBatch batch : batches) {
            float[] p = batch.positions;
            for (int i = 0; i < p.length; i += 3) {
                ModelMath.transformPoint(matrix, p[i], p[i + 1], p[i + 2], out);
                if (out[0] < minX) minX = out[0];
                if (out[0] > maxX) maxX = out[0];
                if (out[1] < minY) minY = out[1];
                if (out[1] > maxY) maxY = out[1];
            }
        }
        if (minX >= -0.0001F && minY >= -0.0001F && maxX <= 16.0001F && maxY <= 16.0001F) {
            return matrix;
        }
        float width = maxX - minX;
        float height = maxY - minY;
        float scale = 1.0F;
        if (width > 16.0F) {
            scale = Math.min(scale, 16.0F / width);
        }
        if (height > 16.0F) {
            scale = Math.min(scale, 16.0F / height);
        }
        float cx = (minX + maxX) * 0.5F;
        float cy = (minY + maxY) * 0.5F;
        float scaledMinX = cx + (minX - cx) * scale;
        float scaledMaxX = cx + (maxX - cx) * scale;
        float scaledMinY = cy + (minY - cy) * scale;
        float scaledMaxY = cy + (maxY - cy) * scale;
        float dx = 0.0F;
        if (scaledMinX < 0.0F) {
            dx = -scaledMinX;
        } else if (scaledMaxX > 16.0F) {
            dx = 16.0F - scaledMaxX;
        }
        float dy = 0.0F;
        if (scaledMinY < 0.0F) {
            dy = -scaledMinY;
        } else if (scaledMaxY > 16.0F) {
            dy = 16.0F - scaledMaxY;
        }
        float[] fit = ModelMath.translation(dx, dy, 0.0F);
        fit = ModelMath.multiply(fit, ModelMath.translation(cx, cy, 0.0F));
        fit = ModelMath.multiply(fit, ModelMath.scale(scale, scale, 1.0F));
        fit = ModelMath.multiply(fit, ModelMath.translation(-cx, -cy, 0.0F));
        return ModelMath.multiply(fit, matrix);
    }

    /** Collects every concrete texture reference used by this model and its children/overrides. */
    public void collectTextures(Set<String> out) {
        collectTextures(out, Collections.newSetFromMap(new IdentityHashMap<ModelNode, Boolean>()));
    }

    private void collectTextures(Set<String> out, Set<ModelNode> seen) {
        if (!seen.add(this)) {
            return;
        }
        for (ModelBatch batch : batches) {
            if (batch.texture != null && !batch.texture.isEmpty()) {
                out.add(batch.texture);
            }
        }
        for (String value : rawTextures.values()) {
            String resolved = value;
            int guard = 0;
            while (resolved != null && resolved.startsWith("#") && guard++ < 16) {
                resolved = rawTextures.get(resolved.substring(1));
            }
            if (resolved != null && !resolved.isEmpty() && !resolved.startsWith("#")) {
                out.add(resolved);
            }
        }
        if (base != null) {
            base.collectTextures(out, seen);
        }
        for (ModelNode perspective : perspectives.values()) {
            perspective.collectTextures(out, seen);
        }
        for (ModelOverride override : overrides) {
            override.target.collectTextures(out, seen);
        }
    }

    /** Collects every node reachable from this one, including separate views and override targets. */
    public List<ModelNode> allNodes() {
        List<ModelNode> out = new ArrayList<ModelNode>();
        Set<ModelNode> seen = Collections.newSetFromMap(new IdentityHashMap<ModelNode, Boolean>());
        collectNodes(out, seen);
        return out;
    }

    private void collectNodes(List<ModelNode> out, Set<ModelNode> seen) {
        if (!seen.add(this)) {
            return;
        }
        out.add(this);
        if (base != null) base.collectNodes(out, seen);
        for (ModelNode perspective : perspectives.values()) {
            perspective.collectNodes(out, seen);
        }
        for (ModelOverride override : overrides) {
            override.target.collectNodes(out, seen);
        }
    }

}
