/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Display transform numbers of the Star Shield item model, copied from Super Cool Calculator
 * 1.7.3 (MIT, XxRonaldxX) x/assets/scc/models/item/star_shield.json and
 * star_shield_blocking.json. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.gear;

import io.github.miguelsilvaporto.sccport.itemmodel.FirstPersonUse;
import io.github.miguelsilvaporto.sccport.itemmodel.ModelMath;
import io.github.miguelsilvaporto.sccport.itemmodel.ModelNode;

/**
 * Pure display matrices of the Star Shield for the 1.7.10 item renderer contexts. The shield
 * is drawn as in 1.21: ItemRenderer moves by T(-0.5) after the display transform and the shield
 * renderer only turns its boxes over; the display numbers of the shield count on that offset.
 */
public final class StarShieldTransform {

    private static final Display IDENTITY = new Display(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
    private static final Display NORMAL_GROUND = new Display(0.0F, 0.0F, 0.0F, 2.0F, 4.0F, 2.0F, 0.25F, 0.25F, 0.25F);
    private static final Display NORMAL_FIXED = new Display(
        0.0F,
        180.0F,
        0.0F,
        -4.5F,
        4.5F,
        -5.0F,
        0.55F,
        0.55F,
        0.55F);
    private static final Display NORMAL_THIRD = new Display(0.0F, 90.0F, 0.0F, 10.0F, 6.0F, -4.0F, 1.0F, 1.0F, 1.0F);
    private static final Display NORMAL_FIRST = new Display(
        0.0F,
        180.0F,
        5.0F,
        -10.0F,
        2.0F,
        -10.0F,
        1.25F,
        1.25F,
        1.25F);
    private static final Display BLOCKING_THIRD = new Display(
        45.0F,
        155.0F,
        0.0F,
        -3.49F,
        11.0F,
        -2.0F,
        1.0F,
        1.0F,
        1.0F);
    private static final Display BLOCKING_FIRST = new Display(
        0.0F,
        180.0F,
        -5.0F,
        -15.0F,
        5.0F,
        -11.0F,
        1.25F,
        1.25F,
        1.25F);

    private StarShieldTransform() {}

    /** Everything between the 1.7.10 item renderer and the boxes of the shield, in blocks. */
    public static float[] matrix(int context, boolean blocking) {
        // StarShieldRenderer.renderByItem: scale(1, -1, -1).
        return ModelMath.multiply(itemMatrix(context, blocking), ModelMath.scale(1.0F, -1.0F, -1.0F));
    }

    private static float[] itemMatrix(int context, boolean blocking) {
        Display display = displayFor(context, blocking);
        float[] displayMatrix = display.normalizedMatrix();
        if (context == ModelNode.CONTEXT_GROUND) {
            float[] m = ModelMath
                .multiply(ModelNode.GROUND_BASE, ModelMath.translation(0.0F, 0.25F * display.scaleY, 0.0F));
            m = ModelMath.multiply(m, displayMatrix);
            return ModelMath.multiply(m, ModelMath.translation(-0.5F, -0.5F, -0.5F));
        }
        if (context == ModelNode.CONTEXT_EQUIPPED) {
            float[] m = ModelMath.multiply(ModelNode.THIRD_PERSON_BASE, displayMatrix);
            return ModelMath.multiply(m, ModelMath.translation(-0.5F, -0.5F, -0.5F));
        }
        if (context == ModelNode.CONTEXT_FIRST_PERSON) {
            float[] m = ModelMath
                .multiply(blocking ? FirstPersonUse.blockBase() : ModelNode.FIRST_PERSON_BASE, displayMatrix);
            return ModelMath.multiply(m, ModelMath.translation(-0.5F, -0.5F, -0.5F));
        }
        float[] m = ModelMath.multiply(ModelNode.FRAME_BASE, displayMatrix);
        return ModelMath.multiply(m, ModelMath.translation(-0.5F, -0.5F, -0.5F));
    }

    /**
     * Display entry of star_shield.json or star_shield_blocking.json. The blocking model only
     * defines the two hand entries; its ground/fixed entries are the default identity.
     */
    public static Display displayFor(int context, boolean blocking) {
        if (blocking) {
            if (context == ModelNode.CONTEXT_EQUIPPED) {
                return BLOCKING_THIRD;
            }
            if (context == ModelNode.CONTEXT_FIRST_PERSON) {
                return BLOCKING_FIRST;
            }
            return IDENTITY;
        }
        if (context == ModelNode.CONTEXT_GROUND) {
            return NORMAL_GROUND;
        }
        if (context == ModelNode.CONTEXT_FRAME) {
            return NORMAL_FIXED;
        }
        if (context == ModelNode.CONTEXT_EQUIPPED) {
            return NORMAL_THIRD;
        }
        if (context == ModelNode.CONTEXT_FIRST_PERSON) {
            return NORMAL_FIRST;
        }
        return IDENTITY;
    }

    public static final class Display {

        public final float rotationX;
        public final float rotationY;
        public final float rotationZ;
        public final float translationX;
        public final float translationY;
        public final float translationZ;
        public final float scaleX;
        public final float scaleY;
        public final float scaleZ;

        Display(float rotationX, float rotationY, float rotationZ, float translationX, float translationY,
            float translationZ, float scaleX, float scaleY, float scaleZ) {
            this.rotationX = rotationX;
            this.rotationY = rotationY;
            this.rotationZ = rotationZ;
            this.translationX = translationX;
            this.translationY = translationY;
            this.translationZ = translationZ;
            this.scaleX = scaleX;
            this.scaleY = scaleY;
            this.scaleZ = scaleZ;
        }

        /** T(t/16) * Rx * Ry * Rz * S, the same order as DisplayTransform.normalizedMatrix. */
        public float[] normalizedMatrix() {
            float[] m = ModelMath.translation(translationX / 16.0F, translationY / 16.0F, translationZ / 16.0F);
            m = ModelMath.multiply(m, ModelMath.rotationXYZ(rotationX, rotationY, rotationZ));
            return ModelMath.multiply(m, ModelMath.scale(scaleX, scaleY, scaleZ));
        }
    }
}
