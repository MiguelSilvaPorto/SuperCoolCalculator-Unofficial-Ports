package io.github.miguelsilvaporto.sccport.cradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.util.AxisAlignedBB;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.structure.StructureKind;
import io.github.miguelsilvaporto.sccport.structure.StructurePartKind;
import io.github.miguelsilvaporto.sccport.structure.StructureRequirement;

/** Blockstate rotation, preview support, render bounds and render distances of the cradle and Mini Sun. */
class CradleRenderRulesTest {

    @Test
    void blockstateQuarterTurnsAreClockwiseFromNorthToEast() {
        // North edge middle (0.5, 0.0) goes to east (1.0, 0.5), then south, west, north.
        assertEquals(1.0D, CradleDeckRules.rotateX(0.5D, 0.0D, 1), 1.0E-9D);
        assertEquals(0.5D, CradleDeckRules.rotateZ(0.5D, 0.0D, 1), 1.0E-9D);
        assertEquals(0.5D, CradleDeckRules.rotateX(0.5D, 0.0D, 2), 1.0E-9D);
        assertEquals(1.0D, CradleDeckRules.rotateZ(0.5D, 0.0D, 2), 1.0E-9D);
        assertEquals(0.0D, CradleDeckRules.rotateX(0.5D, 0.0D, 3), 1.0E-9D);
        assertEquals(0.5D, CradleDeckRules.rotateZ(0.5D, 0.0D, 3), 1.0E-9D);
        assertEquals(0.5D, CradleDeckRules.rotateX(0.5D, 0.0D, 0), 1.0E-9D);
        assertEquals(0.0D, CradleDeckRules.rotateZ(0.5D, 0.0D, 0), 1.0E-9D);

        double[][] normals = { { 0.0D, -1.0D }, { 1.0D, 0.0D }, { 0.0D, 1.0D }, { -1.0D, 0.0D } };
        for (int q = 0; q < 4; q++) {
            assertEquals(normals[q][0], CradleDeckRules.rotateNormalX(0.0D, -1.0D, q), 1.0E-9D);
            assertEquals(normals[q][1], CradleDeckRules.rotateNormalZ(0.0D, -1.0D, q), 1.0E-9D);
        }
        // Blockstate y values divided by 90.
        assertEquals(0, CradleDeckRules.Spot.CROSS_N.rotationQuarters());
        assertEquals(1, CradleDeckRules.Spot.CROSS_E.rotationQuarters());
        assertEquals(2, CradleDeckRules.Spot.CROSS_S.rotationQuarters());
        assertEquals(3, CradleDeckRules.Spot.CROSS_W.rotationQuarters());
    }

    @Test
    void greatPreviewNeedsNoDeckBelowTheObeliskButSmallCoilNeedsItsFrame() {
        for (StructureRequirement requirement : StructureKind.CRADLE.requirements(5, 0)) {
            if (requirement.kind() == StructurePartKind.CRADLE_OBELISK) {
                assertEquals(-1, requirement.supportIndex());
            }
        }
        for (StructureRequirement requirement : StructureKind.CRADLE.requirements(3, 0)) {
            if (requirement.kind() == StructurePartKind.CONFINEMENT_COIL) {
                assertTrue(requirement.supportIndex() >= 0);
            }
        }
    }

    @Test
    void renderBoundsAndViewDistancesMatchTheOriginals() {
        TileEntityStellarCradle small = new TileEntityStellarCradle(3);
        small.xCoord = 10;
        small.yCoord = 64;
        small.zCoord = -5;
        AxisAlignedBB smallBox = small.getRenderBoundingBox();
        assertEquals(10 - 8, smallBox.minX, 0.0D);
        assertEquals(-5 - 8, smallBox.minZ, 0.0D);
        assertEquals(10 + 1 + 8, smallBox.maxX, 0.0D);
        assertEquals(-5 + 1 + 8, smallBox.maxZ, 0.0D);
        assertEquals(64 - 2, smallBox.minY, 0.0D);
        assertEquals(64 + 1 + 2 + 6, smallBox.maxY, 0.0D);
        assertEquals(128.0D * 128.0D, small.getMaxRenderDistanceSquared(), 0.0D);

        TileEntityStellarCradle huge = new TileEntityStellarCradle(7);
        huge.xCoord = 0;
        huge.yCoord = 70;
        huge.zCoord = 0;
        AxisAlignedBB hugeBox = huge.getRenderBoundingBox();
        assertEquals(-10.0D, hugeBox.minX, 0.0D);
        assertEquals(11.0D, hugeBox.maxX, 0.0D);
        assertEquals(70 - 2, hugeBox.minY, 0.0D);
        assertEquals(70 + 1 + 2 + 230, hugeBox.maxY, 0.0D);
        assertEquals(128.0D * 128.0D, huge.getMaxRenderDistanceSquared(), 0.0D);

        TileEntityMiniSun sun = new TileEntityMiniSun();
        sun.xCoord = 3;
        sun.yCoord = 80;
        sun.zCoord = 7;
        AxisAlignedBB sunBox = sun.getRenderBoundingBox();
        assertEquals(3 - 0.5D, sunBox.minX, 0.0D);
        assertEquals(80 - 0.5D, sunBox.minY, 0.0D);
        assertEquals(7 - 0.5D, sunBox.minZ, 0.0D);
        assertEquals(3 + 1 + 0.5D, sunBox.maxX, 0.0D);
        assertEquals(80 + 1 + 0.5D, sunBox.maxY, 0.0D);
        assertEquals(7 + 1 + 0.5D, sunBox.maxZ, 0.0D);
    }
}
