package io.github.miguelsilvaporto.sccport.itemmodel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

class ItemModelParserTest {

    private static ModelResolver resolver(final String... pairs) {
        final Map<String, JsonObject> models = new HashMap<String, JsonObject>();
        for (int i = 0; i < pairs.length; i += 2) {
            models.put(
                pairs[i],
                new JsonParser().parse(pairs[i + 1])
                    .getAsJsonObject());
        }
        return new ModelResolver() {

            @Override
            public JsonObject load(String path) {
                JsonObject json = models.get(path);
                if (json == null) {
                    throw new IllegalStateException("unexpected model load " + path);
                }
                return json;
            }
        };
    }

    @Test
    void parentChainTexturesRotationRescaleShadeEmissiveAndUvRotation() {
        String base = "{" + "\"textures\":{\"a\":\"scc:item/t0\",\"b\":\"#a\"},"
            + "\"elements\":["
            + "{\"from\":[8,8,8],\"to\":[16,16,16],"
            + "\"rotation\":{\"origin\":[8,8,8],\"axis\":\"y\",\"angle\":45,\"rescale\":true},"
            + "\"shade\":false,\"neoforge_data\":{\"block_light\":15,\"sky_light\":15},"
            + "\"faces\":{\"north\":{\"texture\":\"#b\",\"uv\":[0,0,16,16],\"rotation\":90}}},"
            + "{\"from\":[0,0,0],\"to\":[16,16,16],"
            + "\"rotation\":{\"origin\":[8,8,8],\"axis\":\"y\",\"angle\":22.5,\"rescale\":true},"
            + "\"faces\":{\"up\":{\"texture\":\"#a\",\"uv\":[0,0,8,8]},"
            + "\"down\":{\"texture\":\"#a\",\"uv\":[0,0,8,8]}}}]}";
        String child = "{\"parent\":\"scc:item/base\","
            + "\"display\":{\"gui\":{\"rotation\":[10,20,30],\"translation\":[1,2,3],\"scale\":[0.5,0.5,0.5]}}}";
        ModelLibrary library = new ModelLibrary(
            resolver("item/base", base, "item/child", child),
            Arrays.asList("item/child"));
        ModelNode node = library.root("item/child");
        assertNotNull(node);
        assertEquals(3, node.batches.size());
        ModelBatch emissive = null;
        ModelBatch up = null;
        ModelBatch down = null;
        for (ModelBatch batch : node.batches) {
            assertEquals("scc:item/t0", batch.texture);
            if (batch.emissive) {
                emissive = batch;
            } else if (batch.shaded && batch.shadeFactor == 1.0F) {
                up = batch;
            } else if (batch.shaded && batch.shadeFactor == 0.5F) {
                down = batch;
            }
        }
        assertNotNull(emissive);
        assertNotNull(up);
        assertNotNull(down);
        assertFalse(emissive.shaded);
        assertEquals(1.0F, emissive.shadeFactor, 1.0E-6F);
        // North face vertex 1 is (16,8,8) in JSON pixels; normalized (1, .5, .5), rotated 45 deg
        // around Y at (.5,.5,.5) and rescaled by 1/cos(45) gives exactly (1, .5, 0).
        assertEquals(1.0F, emissive.positions[3], 1.0E-4F);
        assertEquals(0.5F, emissive.positions[4], 1.0E-4F);
        assertEquals(0.0F, emissive.positions[5], 1.0E-4F);
        float len = (float) Math.sqrt(
            emissive.normals[3] * emissive.normals[3] + emissive.normals[4] * emissive.normals[4]
                + emissive.normals[5] * emissive.normals[5]);
        assertEquals(1.0F, len, 1.0E-4F);
        // UV rotation 90: north vertex 0 uses (u1, v2) = (0, 1), vertex 1 uses (u2, v2) = (1, 1).
        assertEquals(0.0F, emissive.uvs[0], 1.0E-5F);
        assertEquals(1.0F, emissive.uvs[1], 1.0E-5F);
        assertEquals(1.0F, emissive.uvs[2], 1.0E-5F);
        assertEquals(1.0F, emissive.uvs[3], 1.0E-5F);
        DisplayTransform gui = node.displayFor(ModelNode.CONTEXT_GUI);
        assertEquals(10.0F, gui.rotationX, 1.0E-5F);
        assertEquals(20.0F, gui.rotationY, 1.0E-5F);
        assertEquals(30.0F, gui.rotationZ, 1.0E-5F);
        assertEquals(1.0F, gui.translationX, 1.0E-5F);
        assertEquals(2.0F, gui.translationY, 1.0E-5F);
        assertEquals(3.0F, gui.translationZ, 1.0E-5F);
        assertEquals(0.5F, gui.scaleX, 1.0E-5F);
    }

    @Test
    void compositeChildrenSeparateTransformsAndGeneratedGuiPerspective() {
        String display = "{\"display\":{\"gui\":{\"rotation\":[0,0,0],\"translation\":[0,0,0],\"scale\":[1,1,1]},"
            + "\"ground\":{\"rotation\":[0,0,0],\"translation\":[0,2,0],\"scale\":[0.5,0.5,0.5]}}}";
        String comp = "{\"parent\":\"scc:item/display\",\"loader\":\"neoforge:composite\","
            + "\"textures\":{\"particle\":\"scc:item/dummy\"},"
            + "\"item_render_order\":[\"solid\",\"glow\"],"
            + "\"children\":{"
            + "\"solid\":{\"render_type\":\"minecraft:cutout\",\"textures\":{\"atlas\":\"scc:item/solid\"},"
            + "\"elements\":[{\"from\":[0,0,0],\"to\":[16,16,16],\"faces\":{\"north\":{\"texture\":\"#atlas\",\"uv\":[0,0,16,16]}}}]},"
            + "\"glow\":{\"render_type\":\"minecraft:translucent\",\"textures\":{\"atlas\":\"scc:item/glow\"},"
            + "\"elements\":[{\"from\":[0,0,0],\"to\":[16,16,16],\"shade\":false,"
            + "\"neoforge_data\":{\"block_light\":15,\"sky_light\":15},"
            + "\"faces\":{\"north\":{\"texture\":\"#atlas\",\"uv\":[0,0,16,16]}}}]}}}";
        String sep = "{\"loader\":\"neoforge:separate_transforms\",\"gui_light\":\"front\","
            + "\"textures\":{\"particle\":\"scc:item/flat\"},"
            + "\"base\":{\"parent\":\"scc:item/comp\"},"
            + "\"perspectives\":{\"gui\":{\"parent\":\"minecraft:item/generated\","
            + "\"textures\":{\"layer0\":\"scc:item/flat\",\"layer1\":\"#layer0\"}}}}";
        ModelLibrary library = new ModelLibrary(
            resolver("item/display", display, "item/comp", comp, "item/sep", sep),
            Arrays.asList("item/sep"));
        ModelNode root = library.root("item/sep");
        assertTrue(root.separate);
        ModelNode groundView = root.resolveView(ModelNode.CONTEXT_GROUND);
        assertFalse(groundView.flat);
        assertTrue(root.is3DInContext(ModelNode.CONTEXT_GROUND));
        assertEquals(2, groundView.batches.size());
        assertFalse(groundView.batches.get(0).translucent);
        assertFalse(groundView.batches.get(0).emissive);
        assertEquals("scc:item/solid", groundView.batches.get(0).texture);
        assertTrue(groundView.batches.get(1).translucent);
        assertTrue(groundView.batches.get(1).emissive);
        assertEquals("scc:item/glow", groundView.batches.get(1).texture);
        assertEquals(2.0F, groundView.displayFor(ModelNode.CONTEXT_GROUND).translationY, 1.0E-5F);
        assertEquals(0.5F, groundView.displayFor(ModelNode.CONTEXT_GROUND).scaleX, 1.0E-5F);

        ModelNode guiView = root.resolveView(ModelNode.CONTEXT_GUI);
        assertTrue(guiView.flat);
        assertFalse(root.is3DInContext(ModelNode.CONTEXT_GUI));
        assertEquals(2, guiView.batches.size());
        assertEquals("scc:item/flat", guiView.batches.get(0).texture);
        assertEquals(0, guiView.batches.get(0).tintIndex);
        assertEquals(1, guiView.batches.get(1).tintIndex);
    }

    @Test
    void guiMatrixFitsAnOversizedModelInsideSixteenPixels() {
        String huge = "{\"display\":{\"gui\":{\"rotation\":[0,0,0],\"translation\":[0,0,0],\"scale\":[2,2,2]}},"
            + "\"elements\":[{\"from\":[0,0,0],\"to\":[16,16,16],"
            + "\"faces\":{\"north\":{\"texture\":\"scc:item/t\",\"uv\":[0,0,16,16]}}}]}";
        ModelLibrary library = new ModelLibrary(resolver("item/huge", huge), Arrays.asList("item/huge"));
        ModelNode node = library.root("item/huge");
        float[] matrix = node.matrix(ModelNode.CONTEXT_GUI);
        float[] point = new float[3];
        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (ModelBatch batch : node.batches) {
            for (int i = 0; i < batch.positions.length; i += 3) {
                ModelMath
                    .transformPoint(matrix, batch.positions[i], batch.positions[i + 1], batch.positions[i + 2], point);
                minX = Math.min(minX, point[0]);
                maxX = Math.max(maxX, point[0]);
                minY = Math.min(minY, point[1]);
                maxY = Math.max(maxY, point[1]);
            }
        }
        assertTrue(minX >= -1.0E-4F && minY >= -1.0E-4F);
        assertTrue(maxX <= 16.0001F && maxY <= 16.0001F);
        assertTrue(maxX - minX > 15.9F, "GUI fit must keep the icon as large as the slot allows");
        assertTrue(maxY - minY > 15.9F, "GUI fit must keep the icon as large as the slot allows");
    }

    @Test
    void thirdPersonCorrectionLandsOnTheModernHandFrame() {
        String empty = "{}";
        ModelLibrary library = new ModelLibrary(resolver("item/empty", empty), Arrays.asList("item/empty"));
        ModelNode node = library.root("item/empty");
        float[] center = ModelMath.translation(-0.5F, -0.5F, -0.5F);
        float[] oldThird = ModelMath.translation(-1.0F / 16.0F, 10.0F / 16.0F, -4.0F / 16.0F);
        oldThird = ModelMath.multiply(oldThird, ModelMath.rotationX(20.0F));
        oldThird = ModelMath.multiply(oldThird, ModelMath.rotationY(45.0F));
        oldThird = ModelMath.multiply(oldThird, ModelMath.scale(-0.375F, -0.375F, 0.375F));
        oldThird = ModelMath.multiply(oldThird, center);
        float[] total = ModelMath.multiply(oldThird, node.matrix(ModelNode.CONTEXT_EQUIPPED));
        float[] out = new float[3];
        // Center of the model after Rx(-90) * Ry(180) * T(1/16, 2/16, -10/16).
        ModelMath.transformPoint(total, 0.5F, 0.5F, 0.5F, out);
        assertEquals(-0.0625F, out[0], 1.0E-5F);
        assertEquals(0.625F, out[1], 1.0E-5F);
        assertEquals(-0.125F, out[2], 1.0E-5F);
        ModelMath.transformPoint(total, 1.0F, 0.5F, 0.5F, out);
        assertEquals(-0.5625F, out[0], 1.0E-5F);
        assertEquals(0.625F, out[1], 1.0E-5F);
        assertEquals(-0.125F, out[2], 1.0E-5F);
    }

    @Test
    void matrixMathUsesJomlRotationOrderAndInverts() {
        float[] m = ModelMath.rotationXYZ(90.0F, 90.0F, 0.0F);
        float[] out = new float[3];
        ModelMath.transformDirection(m, 1.0F, 0.0F, 0.0F, out);
        // rotationXYZ = Rx * Ry * Rz: Ry(90) maps X to -Z, then Rx(90) maps -Z to Y.
        assertEquals(0.0F, out[0], 1.0E-5F);
        assertEquals(1.0F, out[1], 1.0E-5F);
        assertEquals(0.0F, out[2], 1.0E-5F);

        // The vanilla block icon [30, 225, 0]: its upright edges stay upright on the screen.
        ModelMath.transformDirection(ModelMath.rotationXYZ(30.0F, 225.0F, 0.0F), 0.0F, 1.0F, 0.0F, out);
        assertEquals(0.0F, out[0], 1.0E-5F);
        assertTrue(out[1] > 0.8F);

        float[] transform = ModelMath.translation(3.0F, 4.0F, 5.0F);
        transform = ModelMath.multiply(transform, ModelMath.rotationY(37.0F));
        transform = ModelMath.multiply(transform, ModelMath.scale(0.5F, 2.0F, -1.0F));
        float[] inverse = ModelMath.inverse(transform);
        float[] product = ModelMath.multiply(transform, inverse);
        for (int i = 0; i < 16; i++) {
            float expected = i % 5 == 0 ? 1.0F : 0.0F;
            assertEquals(expected, product[i], 1.0E-4F, "inverse element " + i);
        }
    }
}
