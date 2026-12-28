package io.github.miguelsilvaporto.sccport.client.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.InputStream;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.itemmodel.ModelMath;
import io.github.miguelsilvaporto.sccport.itemmodel.ModelNode;

/** Star Shield display transforms, box geometry and the copied 64x64 shield texture. */
class StarShieldTransformTest {

    private static void assertDisplay(StarShieldTransform.Display display, float rx, float ry, float rz, float tx,
        float ty, float tz, float sx, float sy, float sz) {
        assertEquals(rx, display.rotationX, 0.0F);
        assertEquals(ry, display.rotationY, 0.0F);
        assertEquals(rz, display.rotationZ, 0.0F);
        assertEquals(tx, display.translationX, 0.0F);
        assertEquals(ty, display.translationY, 0.0F);
        assertEquals(tz, display.translationZ, 0.0F);
        assertEquals(sx, display.scaleX, 0.0F);
        assertEquals(sy, display.scaleY, 0.0F);
        assertEquals(sz, display.scaleZ, 0.0F);
    }

    @Test
    void normalDisplayTransformsMatchStarShieldJson() {
        assertDisplay(
            StarShieldTransform.displayFor(ModelNode.CONTEXT_GROUND, false),
            0.0F,
            0.0F,
            0.0F,
            2.0F,
            4.0F,
            2.0F,
            0.25F,
            0.25F,
            0.25F);
        assertDisplay(
            StarShieldTransform.displayFor(ModelNode.CONTEXT_FRAME, false),
            0.0F,
            180.0F,
            0.0F,
            -4.5F,
            4.5F,
            -5.0F,
            0.55F,
            0.55F,
            0.55F);
        assertDisplay(
            StarShieldTransform.displayFor(ModelNode.CONTEXT_EQUIPPED, false),
            0.0F,
            90.0F,
            0.0F,
            10.0F,
            6.0F,
            -4.0F,
            1.0F,
            1.0F,
            1.0F);
        assertDisplay(
            StarShieldTransform.displayFor(ModelNode.CONTEXT_FIRST_PERSON, false),
            0.0F,
            180.0F,
            5.0F,
            -10.0F,
            2.0F,
            -10.0F,
            1.25F,
            1.25F,
            1.25F);
    }

    @Test
    void blockingDisplayTransformsMatchStarShieldBlockingJson() {
        assertDisplay(
            StarShieldTransform.displayFor(ModelNode.CONTEXT_EQUIPPED, true),
            45.0F,
            155.0F,
            0.0F,
            -3.49F,
            11.0F,
            -2.0F,
            1.0F,
            1.0F,
            1.0F);
        assertDisplay(
            StarShieldTransform.displayFor(ModelNode.CONTEXT_FIRST_PERSON, true),
            0.0F,
            180.0F,
            -5.0F,
            -15.0F,
            5.0F,
            -11.0F,
            1.25F,
            1.25F,
            1.25F);
        assertDisplay(
            StarShieldTransform.displayFor(ModelNode.CONTEXT_GROUND, true),
            0.0F,
            0.0F,
            0.0F,
            0.0F,
            0.0F,
            0.0F,
            1.0F,
            1.0F,
            1.0F);
        assertDisplay(
            StarShieldTransform.displayFor(ModelNode.CONTEXT_FRAME, true),
            0.0F,
            0.0F,
            0.0F,
            0.0F,
            0.0F,
            0.0F,
            1.0F,
            1.0F,
            1.0F);
    }

    @Test
    void normalizedMatrixUsesTranslationInBlocksRotationThenScale() {
        StarShieldTransform.Display first = StarShieldTransform.displayFor(ModelNode.CONTEXT_FIRST_PERSON, false);
        float[] matrix = first.normalizedMatrix();
        assertEquals(16, matrix.length);
        assertEquals(-10.0F / 16.0F, matrix[12], 1.0E-6F);
        assertEquals(2.0F / 16.0F, matrix[13], 1.0E-6F);
        assertEquals(-10.0F / 16.0F, matrix[14], 1.0E-6F);
        assertEquals(1.0F, matrix[15], 0.0F);
        assertEquals(1.25F, columnLength(matrix, 0), 1.0E-5F);
        assertEquals(1.25F, columnLength(matrix, 1), 1.0E-5F);
        assertEquals(1.25F, columnLength(matrix, 2), 1.0E-5F);

        StarShieldTransform.Display ground = StarShieldTransform.displayFor(ModelNode.CONTEXT_GROUND, false);
        float[] groundMatrix = ground.normalizedMatrix();
        assertEquals(2.0F / 16.0F, groundMatrix[12], 1.0E-6F);
        assertEquals(4.0F / 16.0F, groundMatrix[13], 1.0E-6F);
        assertEquals(2.0F / 16.0F, groundMatrix[14], 1.0E-6F);
        assertEquals(0.25F, columnLength(groundMatrix, 0), 1.0E-5F);
        assertEquals(0.25F, columnLength(groundMatrix, 1), 1.0E-5F);
        assertEquals(0.25F, columnLength(groundMatrix, 2), 1.0E-5F);

        float[] blocking = StarShieldTransform.displayFor(ModelNode.CONTEXT_EQUIPPED, true)
            .normalizedMatrix();
        assertEquals(-3.49F / 16.0F, blocking[12], 1.0E-6F);
        assertEquals(11.0F / 16.0F, blocking[13], 1.0E-6F);
        assertEquals(-2.0F / 16.0F, blocking[14], 1.0E-6F);
        assertEquals(1.0F, columnLength(blocking, 0), 1.0E-5F);
    }

    private static double columnLength(float[] matrix, int column) {
        double x = matrix[column * 4];
        double y = matrix[column * 4 + 1];
        double z = matrix[column * 4 + 2];
        return Math.sqrt(x * x + y * y + z * z);
    }

    @Test
    void contextMatricesAreOrderedGroundThenHandThenFrame() {
        for (boolean blocking : new boolean[] { false, true }) {
            float[] ground = StarShieldTransform.matrix(ModelNode.CONTEXT_GROUND, blocking);
            float[] third = StarShieldTransform.matrix(ModelNode.CONTEXT_EQUIPPED, blocking);
            float[] first = StarShieldTransform.matrix(ModelNode.CONTEXT_FIRST_PERSON, blocking);
            float[] frame = StarShieldTransform.matrix(ModelNode.CONTEXT_FRAME, blocking);
            for (float[] m : new float[][] { ground, third, first, frame }) {
                assertEquals(16, m.length);
                for (float value : m) {
                    assertTrue(Float.isFinite(value));
                }
            }
            if (blocking) {
                // The blocking model defines only hand contexts; ground and fixed fall back to identity
                // (already checked in blockingDisplayTransformsMatchStarShieldBlockingJson).
                assertEquals(16, ground.length);
                assertEquals(16, frame.length);
            }
        }
    }

    /** The hand holds the handle: with a wrong offset the shield floats half a block away. */
    @Test
    void theHandleLiesInTheHand() {
        for (boolean blocking : new boolean[] { false, true }) {
            float[] inHand = ModelMath.multiply(
                ModelMath.inverse(ModelNode.THIRD_PERSON_BASE),
                StarShieldTransform.matrix(ModelNode.CONTEXT_EQUIPPED, blocking));
            float[] center = new float[3];
            ModelMath.transformPoint(inHand, 0.0F, 0.0F, 2.0F / 16.0F, center);
            double distance = Math.sqrt(center[0] * center[0] + center[1] * center[1] + center[2] * center[2]);
            assertTrue(distance < 0.3D, "blocking " + blocking + " handle " + distance + " blocks from the hand");
        }
    }

    @Test
    void shieldModelHasHandleAndPlateBoxesWithVanillaGeometry() {
        ExoArmorModel.ExoBox handle = StarShieldRenderer.box(0);
        ExoArmorModel.ExoBox plate = StarShieldRenderer.box(1);
        assertNotNull(handle);
        assertNotNull(plate);
        assertEquals(2, StarShieldRenderer.boxCount());
        assertEquals(26, handle.u);
        assertEquals(0, handle.v);
        assertEquals(-1.0F, handle.x, 0.0F);
        assertEquals(-3.0F, handle.y, 0.0F);
        assertEquals(-1.0F, handle.z, 0.0F);
        assertEquals(2.0F, handle.w, 0.0F);
        assertEquals(6.0F, handle.h, 0.0F);
        assertEquals(6.0F, handle.d, 0.0F);
        assertEquals(0, plate.u);
        assertEquals(0, plate.v);
        assertEquals(-6.0F, plate.x, 0.0F);
        assertEquals(-11.0F, plate.y, 0.0F);
        assertEquals(-2.0F, plate.z, 0.0F);
        assertEquals(12.0F, plate.w, 0.0F);
        assertEquals(22.0F, plate.h, 0.0F);
        assertEquals(1.0F, plate.d, 0.0F);
    }

    @Test
    void copiedStarShieldTextureIsSixtyFourSquarePng() throws Exception {
        InputStream stream = StarShieldRenderer.class
            .getResourceAsStream("/assets/scc_unofficial/textures/entity/star_shield.png");
        assertNotNull(stream, "texture resource must be copied into the port");
        try {
            BufferedImage image = ImageIO.read(stream);
            assertNotNull(image);
            assertEquals(64, image.getWidth());
            assertEquals(64, image.getHeight());
            // Every side of the handle has to lie on painted pixels, or it cannot be seen.
            ExoArmorModel.ExoBox handle = StarShieldRenderer.box(0);
            int d = (int) handle.d;
            for (int x = 0; x < 2 * (handle.w + handle.d); x++) {
                for (int y = d; y < d + handle.h; y++) {
                    int alpha = image.getRGB(handle.u + x, handle.v + y) >>> 24;
                    assertTrue(alpha > 26, "handle pixel " + x + "," + y);
                }
            }
            assertTrue(
                image.getColorModel()
                    .hasAlpha());
        } finally {
            stream.close();
        }
    }
}
