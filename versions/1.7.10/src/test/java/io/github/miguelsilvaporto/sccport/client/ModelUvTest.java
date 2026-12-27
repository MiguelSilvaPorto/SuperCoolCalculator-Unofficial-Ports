package io.github.miguelsilvaporto.sccport.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.terminal.client.BlockModelRenderer;

class ModelUvTest {

    @Test
    void facesShowThePartOfTheTextureTheyCover() {
        double[][] uv = BlockModelRenderer.defaultUvs(new double[] { 0, 4, 0, 3, 16, 5 });
        assertArrayEquals(new double[] { 0, 11, 3, 16 }, uv[0]);
        assertArrayEquals(new double[] { 0, 0, 3, 5 }, uv[1]);
        assertArrayEquals(new double[] { 13, 0, 16, 12 }, uv[2]);
        assertArrayEquals(new double[] { 0, 0, 3, 12 }, uv[3]);
        assertArrayEquals(new double[] { 0, 0, 5, 12 }, uv[4]);
        assertArrayEquals(new double[] { 11, 0, 16, 12 }, uv[5]);
    }

    @Test
    void boxesOutsideTheBlockStayOnTheirTexture() {
        for (double[] face : BlockModelRenderer.defaultUvs(new double[] { 5, -10, 5, 11, 0, 11 })) {
            for (double value : face) {
                assertTrue(value >= 0.0D && value <= 16.0D);
            }
        }
    }
}
