package io.github.miguelsilvaporto.sccport.assembly;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** The copied original models and effect textures must all be present in the built jar resources. */
class AssemblyModelAssetsTest {

    private static final List<String> PARTS = Arrays.asList(
        "star_forge",
        "star_forge_frame",
        "focus_pylon",
        "sky_harvester",
        "big_sky_harvester",
        "huge_sky_harvester",
        "harvester_mirror",
        "harvester_mast",
        "crafter_lattice",
        "crafter_lattice_formed",
        "crafter_spire",
        "crafter_spire_formed",
        "star_forge/base",
        "star_forge/arm",
        "star_forge/ring",
        "star_forge/frame_port",
        "star_forge/frame_port_up",
        "harvester/foot",
        "harvester/lattice",
        "harvester/lens",
        "harvester/petal",
        "harvester/strut",
        "harvester/spire",
        "harvester/crown",
        "harvester/rim",
        "harvester/corner",
        "harvester/deck");

    @Test
    void everyStarPartModelIsAPresentValidJsonModel() throws IOException {
        for (String part : PARTS) {
            String path = "/assets/scc_unofficial/models/star_parts/" + part + ".json";
            InputStream stream = getClass().getResourceAsStream(path);
            assertNotNull(stream, "missing " + path);
            try {
                InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8);
                JsonObject root = new JsonParser().parse(reader)
                    .getAsJsonObject();
                reader.close();
                JsonArray elements = root.getAsJsonArray("elements");
                assertNotNull(elements, path + " elements");
                assertFalse(elements.size() == 0, path + " has no elements");
                for (JsonElement element : elements) {
                    JsonObject faces = element.getAsJsonObject()
                        .getAsJsonObject("faces");
                    assertNotNull(faces, path + " faces");
                    assertTrue(
                        faces.entrySet()
                            .size() > 0,
                        path + " empty faces");
                }
                assertNotNull(root.getAsJsonObject("textures"), path + " textures");
            } finally {
                stream.close();
            }
        }
    }

    @Test
    void everyStarEffectTextureIsAPresentValidPng() throws IOException {
        String[] textures = { "star_effect_beam", "star_effect_glow", "star_effect_laser", "star_effect_plasma",
            "star_effect_shockwave", "star_effect_voxel", "star_black_hole" };
        for (String texture : textures) {
            String path = "/assets/scc_unofficial/textures/environment/" + texture + ".png";
            assertPng(path);
        }
        assertPng("/assets/scc_unofficial/textures/blocks/cable_socket.png");
    }

    private static void assertPng(String path) throws IOException {
        InputStream stream = AssemblyModelAssetsTest.class.getResourceAsStream(path);
        assertNotNull(stream, "missing " + path);
        try {
            BufferedImage image = ImageIO.read(stream);
            assertNotNull(image, "bad PNG " + path);
            assertTrue(image.getWidth() > 0 && image.getHeight() > 0, path);
        } finally {
            stream.close();
        }
    }
}
