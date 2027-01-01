package io.github.miguelsilvaporto.sccport.facade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.lang.reflect.Proxy;

import net.minecraft.world.IBlockAccess;

import org.junit.jupiter.api.Test;

class FacadeGlassTest {

    /** From a real crash while walking near ice: it asks for the sides 1 - 0 to 1 - 5. */
    @Test
    void everySideThatIceAsksForIsAnswered() {
        int[] asked = new int[1];
        IBlockAccess world = (IBlockAccess) Proxy.newProxyInstance(
            FacadeGlassTest.class.getClassLoader(),
            new Class<?>[] { IBlockAccess.class },
            (proxy, method, args) -> {
                asked[0]++;
                return method.getReturnType() == int.class ? Integer.valueOf(0) : null;
            });
        for (int side = 0; side < 6; side++) {
            assertFalse(FacadeGlass.hidesFace(world, 258, 62, 128, null, 1 - side));
        }
        int before = asked[0];
        assertFalse(FacadeGlass.hidesFace(world, 0, 64, 0, null, -1));
        assertFalse(FacadeGlass.hidesFace(world, 0, 64, 0, null, 6));
        assertEquals(before, asked[0], "no such face, so nothing is looked up");
    }
}
