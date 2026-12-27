/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Item display transforms of the original 1.7.3 item models (MIT, XxRonaldxX),
 * x/assets/scc/models/item; rotation order and translation units match Minecraft 1.21.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.itemmodel;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** One display entry: rotation in degrees, translation in model pixels (1/16 block), scale. */
public final class DisplayTransform {

    public static final DisplayTransform IDENTITY = new DisplayTransform(
        new float[] { 0.0F, 0.0F, 0.0F },
        new float[] { 0.0F, 0.0F, 0.0F },
        new float[] { 1.0F, 1.0F, 1.0F });

    public final float rotationX;
    public final float rotationY;
    public final float rotationZ;
    public final float translationX;
    public final float translationY;
    public final float translationZ;
    public final float scaleX;
    public final float scaleY;
    public final float scaleZ;

    private DisplayTransform(float[] rotation, float[] translation, float[] scale) {
        this.rotationX = rotation[0];
        this.rotationY = rotation[1];
        this.rotationZ = rotation[2];
        this.translationX = translation[0];
        this.translationY = translation[1];
        this.translationZ = translation[2];
        this.scaleX = scale[0];
        this.scaleY = scale[1];
        this.scaleZ = scale[2];
    }

    public static DisplayTransform parse(JsonObject json) {
        if (json == null) {
            return IDENTITY;
        }
        float[] rotation = readVector(json, "rotation", 0.0F, 0.0F, 0.0F);
        float[] translation = readVector(json, "translation", 0.0F, 0.0F, 0.0F);
        float[] scale = readVector(json, "scale", 1.0F, 1.0F, 1.0F);
        // Minecraft clamps display translations to 5 blocks and scales to 4 after reading.
        for (int i = 0; i < 3; i++) {
            if (translation[i] < -80.0F) {
                translation[i] = -80.0F;
            } else if (translation[i] > 80.0F) {
                translation[i] = 80.0F;
            }
            if (scale[i] < -4.0F) {
                scale[i] = -4.0F;
            } else if (scale[i] > 4.0F) {
                scale[i] = 4.0F;
            }
        }
        return new DisplayTransform(rotation, translation, scale);
    }

    private static float[] readVector(JsonObject json, String name, float dx, float dy, float dz) {
        float[] out = new float[] { dx, dy, dz };
        if (!json.has(name) || json.get(name)
            .isJsonNull()) {
            return out;
        }
        JsonElement element = json.get(name);
        if (!element.isJsonArray()) {
            return out;
        }
        JsonArray array = element.getAsJsonArray();
        if (array.size() != 3) {
            return out;
        }
        for (int i = 0; i < 3; i++) {
            out[i] = array.get(i)
                .getAsFloat();
        }
        return out;
    }

    /**
     * Matrix on normalized model coordinates (0..1): T(t/16) * Rz * Ry * Rx * S. The translation is in
     * model pixels in the JSON; Minecraft divides it by 16 when the model is normalized.
     */
    public float[] normalizedMatrix() {
        float[] m = ModelMath.translation(translationX / 16.0F, translationY / 16.0F, translationZ / 16.0F);
        m = ModelMath.multiply(m, ModelMath.rotationXYZ(rotationX, rotationY, rotationZ));
        return ModelMath.multiply(m, ModelMath.scale(scaleX, scaleY, scaleZ));
    }
}
