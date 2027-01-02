package io.github.miguelsilvaporto.sccport.itemmodel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import net.minecraftforge.client.IItemRenderer.ItemRenderType;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import io.github.miguelsilvaporto.sccport.client.itemmodel.ItemModelRenderer;

/**
 * Checks every port item using the copied original models: models and textures exist, original
 * 3D GUI models are not drawn as flat icons, and every GUI vertex stays inside the 16x16 slot.
 */
class ItemModelResourcesTest {

    private static final ModelLibrary LIBRARY = createLibrary();

    private static ModelLibrary createLibrary() {
        return new ModelLibrary(new ModelResolver() {

            @Override
            public JsonObject load(String path) throws IOException {
                return loadResource(path, ItemModelResourcesTest.class.getClassLoader());
            }
        });
    }

    static JsonObject loadResource(String path, ClassLoader loader) throws IOException {
        InputStream in = loader.getResourceAsStream("assets/scc_unofficial/models/" + path + ".json");
        if (in == null) {
            throw new FileNotFoundException("assets/scc_unofficial/models/" + path + ".json");
        }
        try {
            return new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8))
                .getAsJsonObject();
        } finally {
            in.close();
        }
    }

    @Test
    void everyNamedModelExistsAndEveryNamedTextureExists() throws IOException {
        assertTrue(ItemModelCatalog.ALL.length >= 8, "catalog is empty");
        assertTrue(
            LIBRARY.textures()
                .size() > 100,
            "only " + LIBRARY.textures()
                .size() + " textures named");
        for (ItemModelCatalog.Entry entry : ItemModelCatalog.ALL) {
            ModelNode root = LIBRARY.root(entry.rootPath);
            assertNotNull(root, "missing root model " + entry.rootPath);
            assertNotNull(entry.unlocalizedName);
            assertFalse(
                root.allNodes()
                    .isEmpty(),
                "no nodes for " + entry.rootPath);
        }
        assertTrue(
            LIBRARY.allNodes()
                .size() > 200,
            "expected the copied gear models, got " + LIBRARY.allNodes()
                .size());
        assertEquals(
            405,
            LIBRARY.loadedPaths()
                .size(),
            "every copied model file must be reachable");
        ClassLoader loader = ItemModelResourcesTest.class.getClassLoader();
        for (String texture : LIBRARY.textures()) {
            assertTrue(texture.startsWith("scc:item/"), "unexpected texture reference " + texture);
            String path = "assets/scc_unofficial/textures/items/" + texture.substring("scc:item/".length()) + ".png";
            InputStream in = loader.getResourceAsStream(path);
            assertNotNull(in, "missing texture " + path + " for " + texture);
            in.close();
        }
    }

    @Test
    void missingReferencedModelOrTextureFailsWrongly() {
        final ModelResolver missingModel = new ModelResolver() {

            @Override
            public JsonObject load(String path) throws IOException {
                if ("item/wireless_terminal_open2".equals(path)) {
                    throw new FileNotFoundException(path);
                }
                return loadResource(path, ItemModelResourcesTest.class.getClassLoader());
            }
        };
        assertThrows(IllegalStateException.class, () -> new ModelLibrary(missingModel));

        final ModelResolver missingTexture = new ModelResolver() {

            @Override
            public JsonObject load(String path) throws IOException {
                if ("item/bad".equals(path)) {
                    JsonObject model = new JsonParser().parse(
                        "{\"elements\":[{\"from\":[0,0,0],\"to\":[16,16,16],\"faces\":{\"north\":{\"texture\":\"#nope\",\"uv\":[0,0,16,16]}}}]}")
                        .getAsJsonObject();
                    return model;
                }
                throw new FileNotFoundException(path);
            }
        };
        assertThrows(
            IllegalStateException.class,
            () -> new ModelLibrary(missingTexture, java.util.Arrays.asList("item/bad")));
    }

    @Test
    void original3DGuiModelsAreNotDrawnAsFlatIcons() {
        for (ItemModelCatalog.Entry entry : ItemModelCatalog.ALL) {
            ModelNode root = LIBRARY.root(entry.rootPath);
            boolean original3D = root.is3DInContext(ModelNode.CONTEXT_GUI);
            if (entry.flatGui) {
                assertFalse(original3D, entry.unlocalizedName + " original GUI icon is flat, not 3D");
                assertFalse(
                    ItemModelRenderer.handlesEntry(entry, ItemRenderType.INVENTORY),
                    entry.unlocalizedName + " must keep the flat inventory icon");
            } else {
                assertTrue(original3D, entry.unlocalizedName + " original GUI model is 3D");
                assertTrue(
                    ItemModelRenderer.handlesEntry(entry, ItemRenderType.INVENTORY),
                    entry.unlocalizedName + " must draw its 3D model in the GUI, not a flat icon");
                assertTrue(ItemModelRenderer.handlesEntry(entry, ItemRenderType.ENTITY));
                assertTrue(ItemModelRenderer.handlesEntry(entry, ItemRenderType.EQUIPPED));
                assertTrue(ItemModelRenderer.handlesEntry(entry, ItemRenderType.EQUIPPED_FIRST_PERSON));
                assertFalse(ItemModelRenderer.handlesEntry(entry, ItemRenderType.FIRST_PERSON_MAP));
                for (ModelNode view : guiViews(root)) {
                    assertFalse(view.flat, entry.unlocalizedName + " GUI view is flat");
                    assertTrue(view.batches.size() >= 1, entry.unlocalizedName + " GUI view is empty");
                    assertTrue(totalVertices(view) > 4, entry.unlocalizedName + " GUI model has no depth");
                }
            }
        }
    }

    @Test
    void everyGuiVertexStaysInsideTheSixteenPixelSlot() {
        for (ItemModelCatalog.Entry entry : ItemModelCatalog.ALL) {
            ModelNode root = LIBRARY.root(entry.rootPath);
            for (ModelNode view : guiViews(root)) {
                float[] matrix = view.matrix(ModelNode.CONTEXT_GUI);
                float[] point = new float[3];
                float[] min = { Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE };
                float[] max = { -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE };
                for (ModelBatch batch : view.batches) {
                    for (int i = 0; i + 2 < batch.positions.length; i += 3) {
                        float x = batch.positions[i];
                        float y = batch.positions[i + 1];
                        float z = batch.positions[i + 2];
                        ModelMath.transformPoint(matrix, x, y, z, point);
                        for (int k = 0; k < 3; k++) {
                            if (point[k] < min[k]) min[k] = point[k];
                            if (point[k] > max[k]) max[k] = point[k];
                        }
                    }
                }
                assertTrue(
                    min[0] >= -0.0005F && min[1] >= -0.0005F,
                    entry.unlocalizedName + " leaves slot at min " + min[0] + "," + min[1]);
                assertTrue(
                    max[0] <= 16.0005F && max[1] <= 16.0005F,
                    entry.unlocalizedName + " leaves slot at max " + max[0] + "," + max[1]);
            }
        }
    }

    private static List<ModelNode> guiViews(ModelNode root) {
        List<ModelNode> out = new ArrayList<ModelNode>();
        List<ModelNode> add = new ArrayList<ModelNode>();
        add.add(root);
        for (ModelOverride override : root.overrides) {
            add.add(override.target);
        }
        for (ModelNode node : add) {
            out.add(node.resolveView(ModelNode.CONTEXT_GUI));
        }
        return out;
    }

    private static int totalVertices(ModelNode view) {
        int count = 0;
        for (ModelBatch batch : view.batches) {
            count += batch.vertexCount();
        }
        return count;
    }

    /** From play: without the numbers of its parent the Survey Tool stood a block large before the eye. */
    @Test
    void flatToolsAreHeldLikeTheOtherTools() {
        float[] wrench = held("item/wrench");
        for (String path : new String[] { "item/quarry_survey_tool", "item/star_chart", "item/star_logbook" }) {
            float[] flat = held(path);
            String text = path + " size "
                + flat[3]
                + " at "
                + flat[0]
                + " "
                + flat[1]
                + " "
                + flat[2]
                + ", wrench size "
                + wrench[3]
                + " at "
                + wrench[0]
                + " "
                + wrench[1]
                + " "
                + wrench[2];
            System.out.println("NA MAO " + text);
            assertTrue(flat[3] < wrench[3] * 1.6F && flat[3] > wrench[3] * 0.4F, text);
            for (int axis = 0; axis < 3; axis++) {
                assertTrue(Math.abs(flat[axis] - wrench[axis]) < 0.5F, text);
            }
        }
    }

    /** Middle and largest extent of a model in the right hand, seen by the player. */
    private static float[] held(String path) {
        ModelNode view = LIBRARY.root(path)
            .resolveView(ModelNode.CONTEXT_FIRST_PERSON);
        float[] matrix = view.matrix(ModelNode.CONTEXT_FIRST_PERSON);
        float[] min = { Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE };
        float[] max = { -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE };
        float[] point = new float[3];
        for (ModelBatch batch : view.batches) {
            for (int i = 0; i + 2 < batch.positions.length; i += 3) {
                ModelMath
                    .transformPoint(matrix, batch.positions[i], batch.positions[i + 1], batch.positions[i + 2], point);
                for (int k = 0; k < 3; k++) {
                    min[k] = Math.min(min[k], point[k]);
                    max[k] = Math.max(max[k], point[k]);
                }
            }
        }
        return new float[] { (min[0] + max[0]) / 2.0F, (min[1] + max[1]) / 2.0F, (min[2] + max[2]) / 2.0F,
            Math.max(max[0] - min[0], Math.max(max[1] - min[1], max[2] - min[2])) };
    }
}
