package io.github.miguelsilvaporto.sccport.client.gear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.jupiter.api.Test;

/** Traps of the 1.7.10 client that no calculation shows: read from the sources of the effects. */
class GearEffectPlacesTest {

    private static final Path GEAR = Paths.get("src/main/java/io/github/miguelsilvaporto/sccport/client/gear");

    private static String source(String name) throws Exception {
        return new String(Files.readAllBytes(GEAR.resolve(name + ".java")), StandardCharsets.UTF_8);
    }

    /** posY of the own player is the height of his eyes: effects at the feet would float at the head. */
    @Test
    void effectsStartAtTheFeetNotAtPosY() throws Exception {
        for (String name : new String[] { "GearLook", "ExoFx", "ModuleHud", "HammerPreview", "StarSightClient" }) {
            String text = source(name);
            assertFalse(text.contains("player.posY"), name + " uses player.posY as the feet");
            assertTrue(text.contains("player.boundingBox.minY") || text.contains("ClientEyes."), name);
        }
    }

    /** A float translation by the camera makes lines tremble far away from the origin. */
    @Test
    void outlinesAreMovedByTheCameraInDoubles() throws Exception {
        for (String name : new String[] { "HammerPreview", "StarSightClient" }) {
            assertFalse(source(name).contains("(float) -camX"), name);
        }
    }

    /** Tall grass, torches and rails have no collision box, but the hammer breaks them. */
    @Test
    void thePreviewAsksForTheOutlineShape() throws Exception {
        String text = source("HammerPreview");
        assertTrue(text.contains("getSelectedBoundingBoxFromPool"));
        assertFalse(text.contains("getCollisionBoundingBoxFromPool"));
    }

    @Test
    void linesAreAsWideAsInTheOriginal() {
        assertEquals(2.5F, HammerPreview.lineWidth(854), 0.0F);
        assertEquals(2.5F, HammerPreview.lineWidth(1920), 0.0F);
        assertEquals(5.0F, HammerPreview.lineWidth(3840), 0.0F);
    }

    @Test
    void theFlashOfAnInstalledModuleLastsOneSecond() {
        assertEquals(1.0F, GearHologramRules.flash(0L), 0.0F);
        assertEquals(0.25F, GearHologramRules.flash(750L), 1.0E-6F);
        assertEquals(0.0F, GearHologramRules.flash(1000L), 0.0F);
        assertEquals(0.0F, GearHologramRules.flash(90000L), 0.0F);
    }
}
