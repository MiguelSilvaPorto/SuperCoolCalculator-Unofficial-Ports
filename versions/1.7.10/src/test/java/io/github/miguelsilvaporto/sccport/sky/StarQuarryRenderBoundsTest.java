package io.github.miguelsilvaporto.sccport.sky;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.util.AxisAlignedBB;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.assembly.QuarryAssembly;

class StarQuarryRenderBoundsTest {

    @Test
    void renderBoxUnionsCoreStarAndAreaAndKeepsTheInternalViewDistance() {
        TileEntityStarQuarry tile = new TileEntityStarQuarry();
        tile.xCoord = 5;
        tile.yCoord = 64;
        tile.zCoord = 15;
        tile.core()
            .setPosition(5, 64, 15);
        tile.core()
            .setFacing(0);
        QuarryEngine.Area area = tile.core()
            .area();
        double[] star = new double[3];
        QuarryAssembly.starPosition(
            area.minX(),
            area.maxX(),
            area.minZ(),
            area.maxZ(),
            area.maxY(),
            5.0D,
            64.0D,
            15.0D,
            false,
            star);
        double[] expected = new double[6];
        QuarryAssembly.renderBox(
            5.0D,
            64.0D,
            15.0D,
            area.minX(),
            area.maxX(),
            area.minY(),
            area.maxY(),
            area.minZ(),
            area.maxZ(),
            star[0],
            star[1],
            star[2],
            false,
            expected);
        AxisAlignedBB box = tile.getRenderBoundingBox();
        assertEquals(expected[0], box.minX, 0.0D);
        assertEquals(expected[1], box.minY, 0.0D);
        assertEquals(expected[2], box.minZ, 0.0D);
        assertEquals(expected[3], box.maxX, 0.0D);
        assertEquals(expected[4], box.maxY, 0.0D);
        assertEquals(expected[5], box.maxZ, 0.0D);
        assertEquals(4096.0D * 4096.0D, tile.getMaxRenderDistanceSquared(), 0.0D);
        assertEquals(160.0D, QuarryAssembly.VIEW_DISTANCE, 0.0D);
    }
}
