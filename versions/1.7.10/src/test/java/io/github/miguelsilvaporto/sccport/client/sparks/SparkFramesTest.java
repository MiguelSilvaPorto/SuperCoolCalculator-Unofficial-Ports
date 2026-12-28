package io.github.miguelsilvaporto.sccport.client.sparks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

/** No spark may be drawn as a filled square. */
class SparkFramesTest {

    /** Clouds 0-7, flame, crits and firework sparks: painted in part, and nothing half transparent. */
    @Test
    void everyFrameInUseHasEmptyPixels() throws Exception {
        int[] frames = { 0, 1, 2, 3, 4, 5, 6, 7, 48, 65, 66, 160, 161, 162, 163, 164, 165, 166, 167 };
        try (InputStream stream = SparkFramesTest.class
            .getResourceAsStream("/assets/minecraft/textures/particle/particles.png")) {
            assertNotNull(stream);
            BufferedImage image = ImageIO.read(stream);
            int cell = image.getWidth() / 16;
            for (int frame : frames) {
                int painted = 0;
                for (int i = 0; i < cell * cell; i++) {
                    int alpha = image.getRGB(frame % 16 * cell + i % cell, frame / 16 * cell + i / cell) >>> 24;
                    assertTrue(alpha == 0 || alpha == 255, "frame " + frame);
                    painted += alpha == 0 ? 0 : 1;
                }
                assertTrue(painted > 0 && painted <= cell * cell / 2, "frame " + frame + " paints " + painted);
            }
        }
    }

    /** All use layer 0, the particle picture: another layer would cut the frame out of the blocks. */
    @Test
    void ourParticlesStayOnTheParticleLayer() throws Exception {
        for (File file : new File("src/main/java/io/github/miguelsilvaporto/sccport/client/sparks").listFiles()) {
            String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            assertFalse(text.contains("return 1;") || text.contains("return 2;"), file.getName());
            assertFalse(text.contains("EntitySuspendFX"), "blue water specks are no ink: " + file.getName());
        }
    }

    @Test
    void inkFadesOnlyInItsSecondHalf() {
        assertEquals(1.0F, SquidInkFX.alpha(5, 10), 0.0F);
        assertEquals(0.5F, SquidInkFX.alpha(10, 10), 0.0F);
        assertEquals(30, SquidInkFX.lifetime(0.0F), 1);
        assertEquals(6, SquidInkFX.lifetime(1.0F), 1);
    }
}
