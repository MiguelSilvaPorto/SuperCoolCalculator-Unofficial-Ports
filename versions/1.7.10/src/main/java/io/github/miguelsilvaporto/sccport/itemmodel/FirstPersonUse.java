package io.github.miguelsilvaporto.sccport.itemmodel;

/**
 * The first person hand while an item is used. 1.7.10 turns a blocking or drawn item in its own way
 * before a renderer of a mod is asked; the display transforms of 1.21 expect other turns. These
 * matrices take the 1.7.10 pose back and put the 1.21.1 pose (ItemInHandRenderer) in its place.
 * Both replace ModelNode.FIRST_PERSON_BASE.
 */
public final class FirstPersonUse {

    private FirstPersonUse() {}

    /** 1.7.10 ItemRenderer, EnumAction.block. */
    static float[] oldBlock() {
        float[] m = ModelMath.translation(-0.5F, 0.2F, 0.0F);
        m = ModelMath.multiply(m, ModelMath.rotationY(30.0F));
        m = ModelMath.multiply(m, ModelMath.rotationX(-80.0F));
        return ModelMath.multiply(m, ModelMath.rotationY(60.0F));
    }

    /** 1.7.10 ItemRenderer, EnumAction.bow; used counts ticks with the part of the running one. */
    static float[] oldBow(float used) {
        float pull = pull(used);
        float[] m = ModelMath.rotationZ(-18.0F);
        m = ModelMath.multiply(m, ModelMath.rotationY(-12.0F));
        m = ModelMath.multiply(m, ModelMath.rotationX(-8.0F));
        m = ModelMath.multiply(m, ModelMath.translation(-0.9F, 0.2F, 0.0F));
        if (pull > 0.1F) {
            m = ModelMath.multiply(m, ModelMath.translation(0.0F, shake(used) * 0.01F * (pull - 0.1F), 0.0F));
        }
        m = ModelMath.multiply(m, ModelMath.translation(0.0F, 0.0F, pull * 0.1F));
        m = ModelMath.multiply(m, ModelMath.rotationZ(-335.0F));
        m = ModelMath.multiply(m, ModelMath.rotationY(-50.0F));
        m = ModelMath.multiply(m, ModelMath.translation(0.0F, 0.5F, 0.0F));
        m = ModelMath.multiply(m, ModelMath.scale(1.0F, 1.0F, 1.0F + pull * 0.2F));
        m = ModelMath.multiply(m, ModelMath.translation(0.0F, -0.5F, 0.0F));
        m = ModelMath.multiply(m, ModelMath.rotationY(50.0F));
        return ModelMath.multiply(m, ModelMath.rotationZ(335.0F));
    }

    /** 1.21.1 ItemInHandRenderer, UseAnim.BOW, right hand. */
    static float[] modernBow(float used) {
        float pull = pull(used);
        float[] m = ModelMath.translation(-0.2785682F, 0.18344387F, 0.15731531F);
        m = ModelMath.multiply(m, ModelMath.rotationX(-13.935F));
        m = ModelMath.multiply(m, ModelMath.rotationY(35.3F));
        m = ModelMath.multiply(m, ModelMath.rotationZ(-9.785F));
        if (pull > 0.1F) {
            m = ModelMath.multiply(m, ModelMath.translation(0.0F, shake(used) * (pull - 0.1F) * 0.004F, 0.0F));
        }
        m = ModelMath.multiply(m, ModelMath.translation(0.0F, 0.0F, pull * 0.04F));
        m = ModelMath.multiply(m, ModelMath.scale(1.0F, 1.0F, 1.0F + pull * 0.2F));
        return ModelMath.multiply(m, ModelMath.rotationY(-45.0F));
    }

    static float pull(float used) {
        float part = used / 20.0F;
        return Math.min(1.0F, (part * part + part * 2.0F) / 3.0F);
    }

    private static float shake(float used) {
        return (float) Math.sin((used - 0.1F) * 1.3F);
    }

    public static float[] blockBase() {
        return replace(oldBlock(), ModelMath.identity());
    }

    public static float[] bowBase(float used) {
        return replace(oldBow(used), modernBow(used));
    }

    /** The hand is at T * Ry(45) * S(0.4) * old * T(-0.5) and has to get to T * modern. */
    private static float[] replace(float[] old, float[] modern) {
        float[] m = ModelMath.translation(0.5F, 0.5F, 0.5F);
        m = ModelMath.multiply(m, ModelMath.inverse(old));
        m = ModelMath.multiply(m, ModelMath.scale(2.5F, 2.5F, 2.5F));
        m = ModelMath.multiply(m, ModelMath.rotationY(-45.0F));
        return ModelMath.multiply(m, modern);
    }
}
