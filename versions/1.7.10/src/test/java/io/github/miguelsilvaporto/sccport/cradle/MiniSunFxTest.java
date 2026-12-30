package io.github.miguelsilvaporto.sccport.cradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.assembly.AssemblyMath;

/** Pure Mini Sun voxel, colour, timing and asset checks against Super Cool Calculator 1.7.3. */
class MiniSunFxTest {

    @Test
    void sunAndRingVoxelsMatchTheOriginal() {
        assertEquals(136, MiniSunFx.sunCubeCount());
        assertEquals(40, MiniSunFx.ringCubeCount());
        assertEquals(192, MiniSunFx.sunFaces(true).length);
        assertEquals(192, MiniSunFx.sunFaces(false).length);
        assertEquals(192, MiniSunFx.ringFaces().length);
        assertEquals(0.08F, MiniSunFx.sunUnit(), 0.0F);
        assertEquals(0.064F, MiniSunFx.ringUnit(), 0.0F);
        assertEquals(0.55F, MiniSunFx.shade(0), 0.0F);
        assertEquals(1.0F, MiniSunFx.shade(1), 0.0F);
        assertEquals(0.82F, MiniSunFx.shade(2), 0.0F);
        assertEquals(0.82F, MiniSunFx.shade(3), 0.0F);
        assertEquals(0.68F, MiniSunFx.shade(4), 0.0F);
        assertEquals(0.68F, MiniSunFx.shade(5), 0.0F);

        // VoxelMesh.hash of the original.
        assertEquals(0.696452277409018D, MiniSunFx.hash(1, 2, 3), 1.0E-6D);
        assertEquals(0.9884336614023042D, MiniSunFx.hash(-2, 0, 1), 1.0E-6D);
        assertEquals(0.029053177691309988D, MiniSunFx.hash(4, 4, 4), 1.0E-6D);

        // Sphere(3.1, centered) colours: gradient, then hash highlights and lows.
        assertEquals(16747548, MiniSunFx.sunColour(-2.5F, -1.5F, -0.5F, true));
        assertEquals(16774856, MiniSunFx.sunColour(-2.5F, -0.5F, -1.5F, true));
        assertEquals(15751692, MiniSunFx.sunColour(-2.5F, -0.5F, -0.5F, true));
        assertEquals(AssemblyMath.mix(16747548, 5913122, 0.6F), MiniSunFx.sunColour(-2.5F, -1.5F, -0.5F, false));
        assertEquals(AssemblyMath.mix(16774856, 5913122, 0.6F), MiniSunFx.sunColour(-2.5F, -0.5F, -1.5F, false));

        // Ring 56 points radius 7.2, colours cycling every 7 / 2.
        assertEquals(16775382, MiniSunFx.ringColour(0));
        assertEquals(16762414, MiniSunFx.ringColour(2));
        assertEquals(12087820, MiniSunFx.ringColour(1));
        assertEquals(16775382, MiniSunFx.ringColour(7));
        assertEquals(16762414, MiniSunFx.ringColour(16));

        for (int[] face : MiniSunFx.sunFaces(true)) {
            assertTrue(face[3] >= 0 && face[3] < 6);
            assertTrue((face[4] & 0xFF000000) == 0);
        }
    }

    @Test
    void sunAnimationAndGlowMatchTheOriginal() {
        assertEquals(100.5F, MiniSunFx.timeOfDay(24000L + 100L, 0.5F), 0.0F);
        assertEquals(50.25F, MiniSunFx.timeOfDay(48050L, 0.25F), 0.0F);
        assertEquals((float) (Math.sin(10.0F * 0.05F) * 0.03F), MiniSunFx.bob(10.0F), 1.0E-7F);
        assertEquals(10.0F * 0.8F, MiniSunFx.sunYawDegrees(10.0F), 1.0E-6F);
        assertEquals(12.0F, MiniSunFx.sunTiltXDegrees(), 0.0F);
        assertEquals(22.0F, MiniSunFx.ringTiltZDegrees(), 0.0F);
        assertEquals(-10.0F * 1.6F, MiniSunFx.ringYawDegrees(10.0F), 1.0E-6F);
        assertEquals(-0.032F, MiniSunFx.ringOffset(), 0.0F);
        float pulse = 0.5F + 0.5F * (float) Math.sin(10.0F * 0.09F);
        assertEquals(pulse, MiniSunFx.glowPulse(10.0F), 1.0E-7F);
        assertEquals(0.95F + 0.08F * pulse, MiniSunFx.glowRadius(pulse), 1.0E-7F);
        assertEquals(0.55F + 0.15F * pulse, MiniSunFx.glowAlpha(pulse), 1.0E-7F);
        assertEquals(0.5F, MiniSunFx.glowCoreRadius(), 0.0F);
        assertEquals(0.9F, MiniSunFx.glowCoreAlpha(), 0.0F);
        assertEquals(10.0F * 0.01F, MiniSunFx.glowYawRadians(10.0F), 1.0E-7F);
        assertEquals(-10.0F * 0.015F, MiniSunFx.glowCoreYawRadians(10.0F), 1.0E-7F);
        assertEquals(0xF000F0, MiniSunFx.fullBright());
        assertEquals(0.6F, MiniSunFx.entityScale(), 0.0F);
    }

    @Test
    void blockParticleUsesTheMiniSunTextureLikeTheOriginal() {
        try (InputStream block = getClass()
            .getResourceAsStream("/assets/scc_unofficial/textures/blocks/mini_sun.png");
            InputStream item = getClass()
                .getResourceAsStream("/assets/scc_unofficial/textures/items/mini_sun.png")) {
            assertNotNull(item, "item texture must exist");
            assertNotNull(block, "block particle texture (original particle: scc:item/mini_sun) must exist");
            int a;
            int b;
            while ((a = block.read()) >= 0) {
                b = item.read();
                assertTrue(b >= 0, "block particle texture is longer than the item texture");
                assertEquals(a, b);
            }
            assertEquals(-1, item.read(), "block particle texture is the item texture");
        } catch (java.io.IOException error) {
            throw new AssertionError(error);
        }
    }
}
