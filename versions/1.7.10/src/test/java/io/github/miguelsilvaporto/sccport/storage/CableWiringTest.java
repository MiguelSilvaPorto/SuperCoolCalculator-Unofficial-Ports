package io.github.miguelsilvaporto.sccport.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import net.minecraft.tileentity.TileEntityChest;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.CableBoxes;
import io.github.miguelsilvaporto.sccport.block.CableWiring;

class CableWiringTest {

    @Test
    void armsForAllSixtyFourNeighbourCombinations() {
        for (int mask = 0; mask < 64; mask++) {
            FakeStorageWorld world = new FakeStorageWorld().cable(0, 0, 0);
            for (int side = 0; side < 6; side++) {
                ForgeDirection direction = ForgeDirection.getOrientation(side);
                int nx = direction.offsetX;
                int ny = direction.offsetY;
                int nz = direction.offsetZ;
                if ((mask & (1 << side)) != 0) {
                    if ((side & 1) == 0) {
                        world.cable(nx, ny, nz);
                    } else {
                        world.putConnector(nx, ny, nz, ConnectorState.NORTH);
                    }
                } else {
                    world.chest(nx, ny, nz, 0, new TileEntityChest());
                }
            }
            assertEquals(mask, CableWiring.armMask(world, 0, 0, 0), "mask " + mask);
            for (int side = 0; side < 6; side++) {
                assertEquals(
                    (mask & (1 << side)) != 0,
                    CableWiring.connects(world, 0, 0, 0, side),
                    "mask " + mask + " side " + side);
            }
            List<double[]> boxes = CableBoxes.cableBlockBoxes(true, mask, new ConnectorState[6], true);
            assertEquals(1 + Integer.bitCount(mask), boxes.size(), "boxes for mask " + mask);
            for (double[] box : boxes) {
                assertTrue(box[0] >= 0.0D && box[3] <= 1.0D);
                assertTrue(box[1] >= 0.0D && box[4] <= 1.0D);
                assertTrue(box[2] >= 0.0D && box[5] <= 1.0D);
                assertTrue(box[0] < box[3] && box[1] < box[4] && box[2] < box[5]);
            }
        }
    }

    @Test
    void chestsNeverConnectAndUnloadedNeighboursAreNotRead() {
        FakeStorageWorld world = new FakeStorageWorld().cable(0, 0, 0);
        world.chest(1, 0, 0, 0, new TileEntityChest());
        world.cable(0, 0, 1);
        world.unload(0, 0, 1);
        assertEquals(0, CableWiring.armMask(world, 0, 0, 0));
        assertFalse(CableWiring.connects(world, 0, 0, 0, ForgeDirection.EAST.ordinal()));
        assertFalse(CableWiring.connects(world, 0, 0, 0, ForgeDirection.SOUTH.ordinal()));
        assertEquals(0, CableWiring.armMask(null, 0, 0, 0));
        assertEquals(0, CableWiring.armMask(new boolean[6]));
        assertEquals(63, CableWiring.armMask(new boolean[] { true, true, true, true, true, true }));
        assertEquals(3, CableWiring.armCount(0b101001));
    }

    @Test
    void cableAndConnectorBoxesMatchTheOriginalGeometry() {
        double[] core = CableBoxes.core();
        assertBox(core, 6, 6, 6, 10, 10, 10);
        assertBox(CableBoxes.arm(ForgeDirection.NORTH.ordinal()), 6, 6, 0, 10, 10, 6);
        assertBox(CableBoxes.arm(ForgeDirection.EAST.ordinal()), 10, 6, 6, 16, 10, 10);
        assertBox(CableBoxes.plate(ForgeDirection.NORTH.ordinal()), 1, 1, 0, 15, 15, 3);
        assertBox(CableBoxes.plate(ForgeDirection.DOWN.ordinal()), 1, 0, 1, 15, 3, 15);
        assertBox(CableBoxes.neck(ForgeDirection.NORTH.ordinal()), 6, 6, 2, 10, 10, 6);
        assertBox(CableBoxes.modelNeck(ForgeDirection.NORTH.ordinal()), 6, 6, 3, 10, 10, 6);

        ConnectorState[] parts = new ConnectorState[6];
        parts[ForgeDirection.NORTH.ordinal()] = new ConnectorState();
        List<double[]> hostBoxes = CableBoxes.cableBlockBoxes(false, 0, parts, true);
        assertEquals(1, hostBoxes.size());
        assertBox(hostBoxes.get(0), 1, 1, 0, 15, 15, 3);

        List<double[]> cableHostBoxes = CableBoxes
            .cableBlockBoxes(true, 1 << ForgeDirection.NORTH.ordinal(), parts, true);
        assertEquals(4, cableHostBoxes.size());
        List<double[]> standalone = CableBoxes.connectorBlockBoxes(ForgeDirection.WEST.ordinal());
        assertEquals(1, standalone.size());
        assertBox(standalone.get(0), 0, 1, 1, 3, 15, 15);
    }

    @Test
    void aLoneConnectorHasWiresToEverySideButItsPlate() {
        for (int facing = 0; facing < 6; facing++) {
            assertEquals(0x3f & ~(1 << facing), CableWiring.wiresBehind(0x3f, facing));
            assertEquals(0, CableWiring.wiresBehind(1 << facing, facing));
            assertEquals(1 << (facing ^ 1), CableWiring.wiresBehind(1 << (facing ^ 1), facing));
        }
    }

    private static void assertBox(double[] box, int x1, int y1, int z1, int x2, int y2, int z2) {
        assertEquals(x1 / 16.0D, box[0], 1e-9);
        assertEquals(y1 / 16.0D, box[1], 1e-9);
        assertEquals(z1 / 16.0D, box[2], 1e-9);
        assertEquals(x2 / 16.0D, box[3], 1e-9);
        assertEquals(y2 / 16.0D, box[4], 1e-9);
        assertEquals(z2 / 16.0D, box[5], 1e-9);
    }
}
