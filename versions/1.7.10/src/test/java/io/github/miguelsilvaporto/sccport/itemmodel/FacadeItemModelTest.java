package io.github.miguelsilvaporto.sccport.itemmodel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;

import javax.imageio.ImageIO;

import net.minecraftforge.client.IItemRenderer.ItemRenderType;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;

import io.github.miguelsilvaporto.sccport.client.itemmodel.ItemModelRenderer;

/** Geometry and texture-coordinate checks for the original facade frame and stamped block cube. */
class FacadeItemModelTest {

    private static final ModelLibrary FACADE_LIBRARY = new ModelLibrary(new ModelResolver() {

        @Override
        public JsonObject load(String path) throws IOException {
            return ItemModelResourcesTest.loadResource(path, FacadeItemModelTest.class.getClassLoader());
        }
    }, java.util.Arrays.asList("item/facade_frame"));

    private static ModelNode frame() {
        ModelNode root = FACADE_LIBRARY.root("item/facade_frame");
        assertNotNull(root);
        return root;
    }

    @Test
    void facadeFrameModelIsInTheCatalogAndLoadsGeometry() {
        assertEquals(ItemModelCatalog.FACADE, ItemModelCatalog.byRootPath("item/facade_frame"));
        assertFalse(ItemModelCatalog.FACADE.flatGui);
        assertTrue(ItemModelRenderer.handlesEntry(ItemModelCatalog.FACADE, ItemRenderType.INVENTORY));
        assertTrue(ItemModelRenderer.handlesEntry(ItemModelCatalog.FACADE, ItemRenderType.ENTITY));
        assertTrue(ItemModelRenderer.handlesEntry(ItemModelCatalog.FACADE, ItemRenderType.EQUIPPED));
        assertTrue(ItemModelRenderer.handlesEntry(ItemModelCatalog.FACADE, ItemRenderType.EQUIPPED_FIRST_PERSON));
        ModelNode root = frame();
        assertEquals(120, totalVertices(root), "five facade frame boxes, six faces each");
    }

    @Test
    void frameGeometryMatchesTheOriginalFiveBoxes() {
        ModelNode root = frame();
        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE;
        float minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        float minZ = Float.MAX_VALUE, maxZ = -Float.MAX_VALUE;
        for (ModelBatch batch : root.batches) {
            for (int i = 0; i + 2 < batch.positions.length; i += 3) {
                minX = Math.min(minX, batch.positions[i]);
                maxX = Math.max(maxX, batch.positions[i]);
                minY = Math.min(minY, batch.positions[i + 1]);
                maxY = Math.max(maxY, batch.positions[i + 1]);
                minZ = Math.min(minZ, batch.positions[i + 2]);
                maxZ = Math.max(maxZ, batch.positions[i + 2]);
            }
        }
        assertEquals(2.5F / 16.0F, minX, 1.0E-5F);
        assertEquals(13.5F / 16.0F, maxX, 1.0E-5F);
        assertEquals(2.5F / 16.0F, minY, 1.0E-5F);
        assertEquals(13.5F / 16.0F, maxY, 1.0E-5F);
        assertEquals(7.3F / 16.0F, minZ, 1.0E-5F);
        assertEquals(8.7F / 16.0F, maxZ, 1.0E-5F);
    }

    @Test
    void frameUvsStayInsideTheTwoPaintedEightPixelPartsOfTheSheet() throws IOException {
        BufferedImage sheet;
        InputStream in = FacadeItemModelTest.class
            .getResourceAsStream("/assets/scc_unofficial/textures/items/facade_frame.png");
        assertNotNull(in, "facade_frame.png must be shipped");
        try {
            sheet = ImageIO.read(in);
        } finally {
            in.close();
        }
        assertNotNull(sheet);
        assertEquals(16, sheet.getWidth());
        assertEquals(16, sheet.getHeight());

        for (ModelBatch batch : frame().batches) {
            assertEquals("scc:item/facade_frame", batch.texture);
            assertEquals(0, batch.vertexCount() % 4);
            for (int vertex = 0; vertex < batch.vertexCount(); vertex += 4) {
                float minU = Float.MAX_VALUE, maxU = -Float.MAX_VALUE;
                float minV = Float.MAX_VALUE, maxV = -Float.MAX_VALUE;
                for (int corner = 0; corner < 4; corner++) {
                    float u = batch.uvs[(vertex + corner) * 2];
                    float v = batch.uvs[(vertex + corner) * 2 + 1];
                    minU = Math.min(minU, u);
                    maxU = Math.max(maxU, u);
                    minV = Math.min(minV, v);
                    maxV = Math.max(maxV, v);
                }
                assertEquals(0.0F, minU, 1.0E-5F, "a face leaves the painted left half of the sheet");
                assertEquals(0.5F, maxU, 1.0E-5F, "a face leaves the painted left half of the sheet");
                boolean topPart = Math.abs(minV) < 1.0E-5F && Math.abs(maxV - 0.5F) < 1.0E-5F;
                boolean bottomPart = Math.abs(minV - 0.5F) < 1.0E-5F && Math.abs(maxV - 1.0F) < 1.0E-5F;
                assertTrue(topPart || bottomPart, "face UV " + minV + ".." + maxV + " is not one 8x8 part");
                int x0 = 0;
                int x1 = 7;
                int y0 = topPart ? 0 : 8;
                int y1 = topPart ? 7 : 15;
                for (int y = y0; y <= y1; y++) {
                    for (int x = x0; x <= x1; x++) {
                        assertTrue(
                            (sheet.getRGB(x, y) >>> 24) > 0,
                            "UV rect uses transparent sheet pixel " + x + "," + y);
                    }
                }
            }
        }
    }

    @Test
    void facadeAndStampedCubeFitInsideTheSlotCenteredWithinOnePixel() {
        ModelNode root = frame();
        float[] matrix = root.matrix(ModelNode.CONTEXT_GUI);
        float[] point = new float[3];
        float[] min = { Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE };
        float[] max = { -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE };
        for (ModelBatch batch : root.batches) {
            for (int i = 0; i + 2 < batch.positions.length; i += 3) {
                ModelMath
                    .transformPoint(matrix, batch.positions[i], batch.positions[i + 1], batch.positions[i + 2], point);
                include(min, max, point);
            }
        }
        for (int i = 0; i + 2 < FacadeCube.POSITIONS.length; i += 3) {
            ModelMath.transformPoint(
                matrix,
                FacadeCube.POSITIONS[i],
                FacadeCube.POSITIONS[i + 1],
                FacadeCube.POSITIONS[i + 2],
                point);
            include(min, max, point);
        }
        assertTrue(min[0] >= -0.0005F && min[1] >= -0.0005F, "leaves slot at min " + min[0] + "," + min[1]);
        assertTrue(max[0] <= 16.0005F && max[1] <= 16.0005F, "leaves slot at max " + max[0] + "," + max[1]);
        float centerX = (min[0] + max[0]) / 2.0F;
        float centerY = (min[1] + max[1]) / 2.0F;
        assertTrue(Math.abs(centerX - 8.0F) <= 1.0F, "x center " + centerX + " is not the middle of the slot");
        assertTrue(Math.abs(centerY - 8.0F) <= 1.0F, "y center " + centerY + " is not the middle of the slot");
        assertTrue(max[0] - min[0] > 10.0F, "facade is too small in the slot");
        assertTrue(max[1] - min[1] > 10.0F, "facade is too small in the slot");
    }

    @Test
    void stampedCubeMatchesTheOriginalPlacementAndHasNoMissingSide() {
        assertEquals(0.34375F, FacadeCube.MIN_X, 0.0F);
        assertEquals(0.34375F, FacadeCube.MIN_Y, 0.0F);
        assertEquals(0.3125F, FacadeCube.MIN_Z, 0.0F);
        assertEquals(0.3125F, FacadeCube.SIZE, 0.0F);
        assertEquals(0.65625F, FacadeCube.MAX_X, 1.0E-6F);
        assertEquals(0.65625F, FacadeCube.MAX_Y, 1.0E-6F);
        assertEquals(0.625F, FacadeCube.MAX_Z, 1.0E-6F);
        assertEquals(6, FacadeCube.FACE_COUNT);

        Set<String> normals = new HashSet<String>();
        for (int face = 0; face < FacadeCube.FACE_COUNT; face++) {
            int first = face * FacadeCube.VERTICES_PER_FACE * 3;
            float nx = FacadeCube.NORMAL_VECTORS[first];
            float ny = FacadeCube.NORMAL_VECTORS[first + 1];
            float nz = FacadeCube.NORMAL_VECTORS[first + 2];
            normals.add(Math.round(nx) + "," + Math.round(ny) + "," + Math.round(nz));
            boolean allMinX = true, allMaxX = true, allMinY = true, allMaxY = true;
            boolean allMinZ = true, allMaxZ = true;
            for (int corner = 0; corner < FacadeCube.VERTICES_PER_FACE; corner++) {
                int p = (face * FacadeCube.VERTICES_PER_FACE + corner) * 3;
                float x = FacadeCube.POSITIONS[p];
                float y = FacadeCube.POSITIONS[p + 1];
                float z = FacadeCube.POSITIONS[p + 2];
                assertTrue(x == FacadeCube.MIN_X || x == FacadeCube.MAX_X);
                assertTrue(y == FacadeCube.MIN_Y || y == FacadeCube.MAX_Y);
                assertTrue(z == FacadeCube.MIN_Z || z == FacadeCube.MAX_Z);
                assertEquals(FacadeCube.NORMAL_VECTORS[first], FacadeCube.NORMAL_VECTORS[p], 0.0F);
                assertEquals(FacadeCube.NORMAL_VECTORS[first + 1], FacadeCube.NORMAL_VECTORS[p + 1], 0.0F);
                assertEquals(FacadeCube.NORMAL_VECTORS[first + 2], FacadeCube.NORMAL_VECTORS[p + 2], 0.0F);
                allMinX &= x == FacadeCube.MIN_X;
                allMaxX &= x == FacadeCube.MAX_X;
                allMinY &= y == FacadeCube.MIN_Y;
                allMaxY &= y == FacadeCube.MAX_Y;
                allMinZ &= z == FacadeCube.MIN_Z;
                allMaxZ &= z == FacadeCube.MAX_Z;
                float u = FacadeCube.UVS[(face * FacadeCube.VERTICES_PER_FACE + corner) * 2];
                float v = FacadeCube.UVS[(face * FacadeCube.VERTICES_PER_FACE + corner) * 2 + 1];
                assertTrue(u == 0.0F || u == 1.0F);
                assertTrue(v == 0.0F || v == 1.0F);
            }
            if (nx < 0.0F) {
                assertTrue(allMinX, "west face missing at min x");
            } else if (nx > 0.0F) {
                assertTrue(allMaxX, "east face missing at max x");
            } else if (ny < 0.0F) {
                assertTrue(allMinY, "down face missing at min y");
            } else if (ny > 0.0F) {
                assertTrue(allMaxY, "up face missing at max y");
            } else if (nz < 0.0F) {
                assertTrue(allMinZ, "north face missing at min z");
            } else if (nz > 0.0F) {
                assertTrue(allMaxZ, "south face missing at max z");
            } else {
                throw new AssertionError("zero face normal");
            }
        }
        assertEquals(6, normals.size(), "expected all six cube sides");
        assertTrue(normals.contains("0,-1,0"));
        assertTrue(normals.contains("0,1,0"));
        assertTrue(normals.contains("0,0,-1"));
        assertTrue(normals.contains("0,0,1"));
        assertTrue(normals.contains("-1,0,0"));
        assertTrue(normals.contains("1,0,0"));
    }

    private static int totalVertices(ModelNode node) {
        int count = 0;
        for (ModelBatch batch : node.batches) {
            count += batch.vertexCount();
        }
        return count;
    }

    private static void include(float[] min, float[] max, float[] point) {
        for (int i = 0; i < 3; i++) {
            min[i] = Math.min(min[i], point[i]);
            max[i] = Math.max(max[i], point[i]);
        }
    }
}
