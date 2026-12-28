package io.github.miguelsilvaporto.sccport.itemmodel;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** While blocking or drawing, the own hand has to end where 1.21.1 puts it. */
class FirstPersonUseTest {

    private static float[] chain(float[]... parts) {
        float[] m = ModelMath.identity();
        for (float[] part : parts) {
            m = ModelMath.multiply(m, part);
        }
        return m;
    }

    /** What 1.7.10 and Forge do before the renderer of the mod is called. */
    private static float[] vanilla(float[] use) {
        return chain(
            ModelMath.translation(0.56F, -0.52F, -0.72F),
            ModelMath.rotationY(45.0F),
            ModelMath.scale(0.4F, 0.4F, 0.4F),
            use,
            ModelMath.translation(-0.5F, -0.5F, -0.5F));
    }

    @Test
    void blockingEndsInTheRestingModernHand() {
        float[] use = chain(
            ModelMath.translation(-0.5F, 0.2F, 0.0F),
            ModelMath.rotationY(30.0F),
            ModelMath.rotationX(-80.0F),
            ModelMath.rotationY(60.0F));
        assertArrayEquals(
            ModelMath.translation(0.56F, -0.52F, -0.72F),
            ModelMath.multiply(vanilla(use), FirstPersonUse.blockBase()),
            1.0E-4F);
    }

    @Test
    void theDrawnBowEndsInTheModernPoseAtEveryMoment() {
        for (float used = 0.0F; used <= 40.0F; used += 0.37F) {
            float[] modern = chain(ModelMath.translation(0.56F, -0.52F, -0.72F), FirstPersonUse.modernBow(used));
            assertArrayEquals(
                modern,
                ModelMath.multiply(vanilla(FirstPersonUse.oldBow(used)), FirstPersonUse.bowBase(used)),
                1.0E-3F,
                "used " + used);
        }
    }

    @Test
    void thePullIsFullAfterTwentyTicks() {
        assertEquals(0.0F, FirstPersonUse.pull(0.0F), 0.0F);
        assertEquals(1.25F / 3.0F, FirstPersonUse.pull(10.0F), 1.0E-6F);
        assertEquals(1.0F, FirstPersonUse.pull(20.0F), 1.0E-6F);
        assertEquals(1.0F, FirstPersonUse.pull(300.0F), 0.0F);
        // The bow gets longer towards the player while it is drawn.
        float[] start = FirstPersonUse.modernBow(0.0F);
        float[] full = FirstPersonUse.modernBow(20.0F);
        assertTrue(Math.abs(full[14] - start[14]) > 0.01F);
    }
}
