package io.github.miguelsilvaporto.sccport.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.processing.BlockProcessingCalculator;

class ProcessingCalculatorModelTest {

    private static final float[][] WORLD = { { 0, -1, 0 }, { 0, 1, 0 }, { 0, 0, -1 }, { 0, 0, 1 }, { -1, 0, 0 },
        { 1, 0, 0 } };

    @Test
    void theFrontOfTheModelLooksWhereTheBlockLooks() {
        for (int facing = 0; facing < 6; facing++) {
            assertArrayEquals(
                WORLD[facing],
                TransferCalculatorRenderer.rotateNormal(0, 0, -1, facing),
                0.001F,
                "front " + facing);
            assertArrayEquals(
                WORLD[facing ^ 1],
                TransferCalculatorRenderer.rotateNormal(0, 0, 1, facing),
                0.001F,
                "back " + facing);
            assertEquals(0, BlockProcessingCalculator.modelSideOf(facing, facing));
            assertEquals(1, BlockProcessingCalculator.modelSideOf(facing ^ 1, facing));
        }
    }

    @Test
    void theModelIsClosedOnAllSixSides() {
        int[] area = new int[6];
        for (int[] face : ProcessingCalculatorRenderer.FACES) {
            int w = face[3] - face[0];
            int h = face[4] - face[1];
            int d = face[5] - face[2];
            if (face.length == 8) {
                area[face[6]] += face[6] < 2 ? w * d : face[6] < 4 ? w * h : h * d;
            }
        }
        assertArrayEquals(new int[] { 256, 256, 256, 256, 256, 256 }, area);
    }
}
