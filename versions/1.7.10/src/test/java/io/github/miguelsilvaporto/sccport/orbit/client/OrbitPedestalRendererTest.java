package io.github.miguelsilvaporto.sccport.orbit.client;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;

import org.junit.jupiter.api.Test;

class OrbitPedestalRendererTest {

    /** The first real game with a pedestal in sight crashed with "Already tesselating!". */
    @Test
    void drawsIntoTheChunkThatIsBeingDrawnAlready() {
        final IIcon icon = (IIcon) Proxy.newProxyInstance(
            IIcon.class.getClassLoader(),
            new Class<?>[] { IIcon.class },
            (proxy, method, args) -> method.getReturnType() == float.class ? (Object) Float.valueOf(0.5F)
                : method.getReturnType() == int.class ? (Object) Integer.valueOf(16) : "icon");
        Block block = new Block(Material.rock) {

            @Override
            public IIcon getIcon(int side, int metadata) {
                return icon;
            }

            @Override
            public int getMixedBrightnessForBlock(IBlockAccess world, int x, int y, int z) {
                return 0xF000F0;
            }
        };
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        try {
            assertTrue(new OrbitPedestalRenderer(1).renderWorldBlock(null, 1, 2, 3, block, 1, null));
            assertDoesNotThrow(() -> tessellator.addVertexWithUV(0, 0, 0, 0, 0), "the chunk goes on drawing");
        } finally {
            try {
                java.lang.reflect.Method reset = Tessellator.class.getDeclaredMethod("reset");
                reset.setAccessible(true);
                reset.invoke(tessellator);
                java.lang.reflect.Field drawing = Tessellator.class.getDeclaredField("isDrawing");
                drawing.setAccessible(true);
                drawing.setBoolean(tessellator, false);
            } catch (ReflectiveOperationException exception) {
                throw new AssertionError(exception);
            }
        }
    }
}
