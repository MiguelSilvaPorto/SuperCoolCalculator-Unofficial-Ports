package io.github.miguelsilvaporto.sccport.orbit.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;

import org.junit.jupiter.api.Test;

/** A face whose corners run the wrong way round is not drawn at all: half of the pedestal was missing in the game. */
class OrbitPedestalRendererTest {

    @Test
    void everyFaceLooksOutwards() throws Exception {
        IIcon icon = (IIcon) Proxy
            .newProxyInstance(IIcon.class.getClassLoader(), new Class<?>[] { IIcon.class }, new InvocationHandler() {

                @Override
                public Object invoke(Object proxy, Method method, Object[] args) {
                    return method.getReturnType() == float.class ? (Object) Float.valueOf(0.0F)
                        : method.getReturnType() == int.class ? (Object) Integer.valueOf(16) : "icon";
                }
            });
        Tessellator tessellator = new Tessellator();
        tessellator.startDrawingQuads();
        Method draw = OrbitPedestalRenderer.class.getDeclaredMethod(
            "draw",
            Tessellator.class,
            IIcon.class,
            IIcon.class,
            IIcon.class,
            double.class,
            double.class,
            double.class,
            double.class,
            double.class);
        draw.setAccessible(true);
        draw.invoke(null, tessellator, icon, icon, icon, 0.0D, 0.0D, 0.0D, 1.0D, 1.0D);
        Field buffer = Tessellator.class.getDeclaredField("rawBuffer");
        buffer.setAccessible(true);
        int[] raw = (int[]) buffer.get(tessellator);
        Field used = Tessellator.class.getDeclaredField("rawBufferIndex");
        used.setAccessible(true);
        int quads = used.getInt(tessellator) / 32;
        assertEquals(18, quads, "three boxes with six faces");
        for (int quad = 0; quad < quads; quad++) {
            double[][] corner = new double[3][3];
            for (int i = 0; i < 3; i++) {
                for (int axis = 0; axis < 3; axis++) {
                    corner[i][axis] = Float.intBitsToFloat(raw[quad * 32 + i * 8 + axis]);
                }
            }
            double[] a = minus(corner[1], corner[0]);
            double[] b = minus(corner[2], corner[1]);
            int normal = raw[quad * 32 + 6];
            double facing = (a[1] * b[2] - a[2] * b[1]) * (byte) normal
                + (a[2] * b[0] - a[0] * b[2]) * (byte) (normal >> 8)
                + (a[0] * b[1] - a[1] * b[0]) * (byte) (normal >> 16);
            assertTrue(facing > 0.0D, "face " + quad + " looks inwards");
        }
    }

    private static double[] minus(double[] a, double[] b) {
        return new double[] { a[0] - b[0], a[1] - b[1], a[2] - b[2] };
    }
}
