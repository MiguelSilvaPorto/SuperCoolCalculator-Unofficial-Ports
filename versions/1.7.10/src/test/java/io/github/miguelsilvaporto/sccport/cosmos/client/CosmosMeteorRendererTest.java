package io.github.miguelsilvaporto.sccport.cosmos.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.util.Vec3;

import org.junit.jupiter.api.Test;

/**
 * Records the Tessellator quads of the meteor: the whole block and the trailing ribbon in the real flight direction.
 */
class CosmosMeteorRendererTest {

    private static final class RecordingTessellator extends Tessellator {

        final List<List<double[]>> groups = new ArrayList<List<double[]>>();
        private List<double[]> current;

        @Override
        public void startDrawingQuads() {
            current = new ArrayList<double[]>();
        }

        @Override
        public void startDrawing(int mode) {
            current = new ArrayList<double[]>();
        }

        @Override
        public void addVertex(double x, double y, double z) {
            if (current != null) {
                current.add(new double[] { x, y, z });
            }
        }

        @Override
        public void addVertexWithUV(double x, double y, double z, double u, double v) {
            addVertex(x, y, z);
        }

        @Override
        public void setColorRGBA_F(float r, float g, float b, float a) {}

        @Override
        public void setColorOpaque_F(float r, float g, float b) {}

        @Override
        public void setColorRGBA(int r, int g, int b, int a) {}

        @Override
        public void setBrightness(int brightness) {}

        @Override
        public void setNormal(float x, float y, float z) {}

        @Override
        public int draw() {
            if (current != null) {
                groups.add(current);
                current = null;
            }
            return 0;
        }
    }

    private static IIcon icon() {
        return (IIcon) Proxy.newProxyInstance(
            IIcon.class.getClassLoader(),
            new Class<?>[] { IIcon.class },
            (proxy, method, args) -> method.getReturnType() == float.class ? (Object) Float.valueOf(0.5F)
                : method.getReturnType() == int.class ? (Object) Integer.valueOf(16) : "icon");
    }

    private static Set<String> corners(List<double[]> face) {
        Set<String> unique = new HashSet<String>();
        for (double[] vertex : face) {
            unique.add(
                Math.round(vertex[0] * 1000.0D) + ","
                    + Math.round(vertex[1] * 1000.0D)
                    + ","
                    + Math.round(vertex[2] * 1000.0D));
        }
        return unique;
    }

    private static Vec3 center(double[] a, double[] b) {
        return Vec3.createVectorHelper((a[0] + b[0]) * 0.5D, (a[1] + b[1]) * 0.5D, (a[2] + b[2]) * 0.5D);
    }

    @Test
    void theMeteoriteBlockIsAWholeCubeOfSixFacesWithFourDistinctCornersEach() {
        RecordingTessellator tessellator = new RecordingTessellator();
        CosmosMeteorRenderer.cube(tessellator, icon());
        assertEquals(1, tessellator.groups.size());
        List<double[]> vertices = tessellator.groups.get(0);
        assertEquals(24, vertices.size(), "six faces, four vertices each");
        Set<String> faces = new HashSet<String>();
        for (int face = 0; face < 6; face++) {
            List<double[]> corners = vertices.subList(face * 4, face * 4 + 4);
            assertEquals(4, corners(corners).size(), "face " + face + " has a repeated corner");
            double[] min = { Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE };
            double[] max = { -Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE };
            for (double[] vertex : corners) {
                for (int axis = 0; axis < 3; axis++) {
                    min[axis] = Math.min(min[axis], vertex[axis]);
                    max[axis] = Math.max(max[axis], vertex[axis]);
                }
            }
            int flatAxis = -1;
            for (int axis = 0; axis < 3; axis++) {
                double span = max[axis] - min[axis];
                if (span <= 1.0E-6D) {
                    assertEquals(1, flatAxis + 2, "a cube face is flat on one axis only");
                    flatAxis = axis;
                    assertEquals(0.5D, Math.abs(min[axis]), 1.0E-6D, "cube face plane");
                    faces.add(axis + ":" + Math.round(min[axis] * 100.0D));
                } else {
                    assertEquals(-0.5D, min[axis], 1.0E-6D, "cube face extent");
                    assertEquals(0.5D, max[axis], 1.0E-6D, "cube face extent");
                }
            }
            assertTrue(flatAxis >= 0, "face " + face + " is not an axis-aligned cube face");
            double[] a = corners.get(0);
            double[] b = corners.get(1);
            double[] c = corners.get(2);
            double ux = b[0] - a[0];
            double uy = b[1] - a[1];
            double uz = b[2] - a[2];
            double vx = c[0] - a[0];
            double vy = c[1] - a[1];
            double vz = c[2] - a[2];
            double nx = uy * vz - uz * vy;
            double ny = uz * vx - ux * vz;
            double nz = ux * vy - uy * vx;
            double centerX = (min[0] + max[0]) * 0.5D;
            double centerY = (min[1] + max[1]) * 0.5D;
            double centerZ = (min[2] + max[2]) * 0.5D;
            assertTrue(
                nx * centerX + ny * centerY + nz * centerZ > 0.0D,
                "face " + face + " corners are not in winding order round the face");
        }
        assertEquals(6, faces.size(), "all six cube faces must be drawn");
    }

    @Test
    void glowDiscFacesTheViewer() {
        RecordingTessellator tessellator = new RecordingTessellator();
        Vec3 origin = Vec3.createVectorHelper(1.0D, 2.0D, 3.0D);
        Vec3 view = Vec3.createVectorHelper(0.2D, -0.5D, 0.8D)
            .normalize();
        CosmosMeteorRenderer.halo(tessellator, origin, view, 2.0F, 255, 240, 200, 210);
        assertEquals(1, tessellator.groups.size());
        List<double[]> vertices = tessellator.groups.get(0);
        assertEquals(40, vertices.size(), "ten glow segments of four vertices");
        int rim = 0;
        for (double[] vertex : vertices) {
            Vec3 point = Vec3.createVectorHelper(vertex[0], vertex[1], vertex[2]);
            if (point.distanceTo(origin) > 0.1D) {
                rim++;
                assertEquals(2.0D, point.distanceTo(origin), 1.0E-4D, "rim point radius");
                assertTrue(
                    Math.abs(
                        point.subtract(origin)
                            .dotProduct(view))
                        < 1.0E-4D,
                    "glow rim must lie in the plane facing the viewer");
            }
        }
        assertTrue(rim > 0, "glow needs rim points");
    }

    @Test
    void trailQuadsFollowTheRealThreeDimensionalHeading() {
        RecordingTessellator tessellator = new RecordingTessellator();
        Vec3 origin = Vec3.createVectorHelper(3.0D, 20.0D, -4.0D);
        Vec3 heading = Vec3.createVectorHelper(0.3D, -0.8D, 0.5D)
            .normalize();
        Vec3 view = Vec3.createVectorHelper(-2.0D, 1.0D, -3.0D)
            .normalize();
        CosmosMeteorRenderer.drawTrail(tessellator, origin, heading, view, 1.0F, null, 0.8F, 1.0F);
        assertTrue(tessellator.groups.size() >= 2, "two trail ribbons expected");
        double[] lengths = { 28.0D, 16.8D };
        for (int ribbon = 0; ribbon < 2; ribbon++) {
            List<double[]> vertices = tessellator.groups.get(ribbon);
            assertEquals(4, vertices.size(), "a ribbon quad has four corners");
            assertEquals(4, corners(vertices).size(), "a ribbon quad has four distinct corners");
            Vec3 start = center(vertices.get(0), vertices.get(1));
            Vec3 end = center(vertices.get(2), vertices.get(3));
            assertTrue(start.distanceTo(origin) < 1.0E-6D, "ribbon starts at the meteor");
            Vec3 axis = end.subtract(start);
            assertTrue(axis.lengthVector() > 0.0D);
            assertTrue(Math.abs(axis.yCoord) > 0.1D, "the trail must not be flat: " + axis);
            Vec3 unit = axis.normalize();
            assertTrue(
                Math.abs(unit.dotProduct(heading)) > 0.999999D,
                "the trail axis follows heading(): " + unit + " vs " + heading);
            assertEquals(lengths[ribbon], axis.lengthVector(), 1.0E-4D, "original ribbon length");
        }
    }
}
