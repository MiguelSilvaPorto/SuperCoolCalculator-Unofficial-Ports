package io.github.miguelsilvaporto.sccport.wormhole;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.material.Material;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class WormholeLandingTest extends WormholeTestBase {

    @AfterEach
    void clearCache() {
        resetWormholeGlobals();
    }

    @Test
    void safeSpotFindsStandingRoomAboveTheFloorAndNeverInsideBlocks() {
        WormholeTestWorld world = WormholeTestWorld.create(0);
        world.putGate(0, GATE_Y, 0, 0);
        WormholeTestWorld.PlayerMP player = world.playerMP("Arriver", 0.5D, GATE_Y + 1, 0.5D);
        // The guide promises arrival on top of the target gate; 1.7.10's default isNormalCube
        // excludes power sources, so the gate block overrides isSideSolid.
        Vec3 top = WormholeLanding.safeSpot(world, 0, GATE_Y, 0, player);
        assertNotNull(top);
        assertEquals(0.5D, top.xCoord, 0.001D);
        assertEquals(GATE_Y + 1.0D, top.yCoord, 0.001D);
        assertEquals(0.5D, top.zCoord, 0.001D);
    }

    @Test
    void safeSpotSkipsLavaAndFireButCanFallBackToWater() {
        WormholeTestWorld world = WormholeTestWorld.create(0);
        world.putBlock(-1, GATE_Y, 0, WormholeTestWorld.STONE, 0);
        world.putBlock(-1, GATE_Y + 1, 0, WormholeTestWorld.LAVA, 0);
        world.putBlock(1, GATE_Y, 0, WormholeTestWorld.STONE, 0);
        WormholeTestWorld.PlayerMP player = world.playerMP("Arriver", 0.5D, GATE_Y + 1, 0.5D);
        Vec3 spot = WormholeLanding.safeSpot(world, 0, GATE_Y, 0, player);
        assertNotNull(spot);
        assertTrue(spot.xCoord > 0.0D, "lava candidate must be skipped, got " + spot);

        WormholeTestWorld water = WormholeTestWorld.create(0);
        water.putBlock(-1, GATE_Y, 0, WormholeTestWorld.STONE, 0);
        water.putBlock(-1, GATE_Y + 1, 0, WormholeTestWorld.WATER, 0);
        Vec3 wet = WormholeLanding.safeSpot(water, 0, GATE_Y, 0, player);
        assertNotNull(wet);
        assertEquals(-1, (int) Math.floor(wet.xCoord));
        assertFalse(WormholeLanding.fits(water, -1, GATE_Y + 1, 0, player, false, null));
        assertTrue(WormholeLanding.fits(water, -1, GATE_Y + 1, 0, player, true, null));

        WormholeTestWorld lavaOnly = WormholeTestWorld.create(0);
        lavaOnly.putBlock(-1, GATE_Y, 0, WormholeTestWorld.STONE, 0);
        lavaOnly.putBlock(-1, GATE_Y + 1, 0, WormholeTestWorld.LAVA, 0);
        assertNull(WormholeLanding.safeSpot(lavaOnly, 0, GATE_Y, 0, player));

        WormholeTestWorld fireOnly = WormholeTestWorld.create(0);
        fireOnly.putBlock(-1, GATE_Y, 0, WormholeTestWorld.STONE, 0);
        fireOnly.putBlock(-1, GATE_Y + 1, 0, WormholeTestWorld.FIRE, 0);
        assertNull(WormholeLanding.safeSpot(fireOnly, 0, GATE_Y, 0, player));
    }

    @Test
    void fitsRejectsCeilingsWallsAndReservedBoxes() {
        WormholeTestWorld world = WormholeTestWorld.create(0);
        world.putBlock(0, 63, 0, WormholeTestWorld.STONE, 0);
        WormholeTestWorld.PlayerMP player = world.playerMP("Arriver", 0.5D, 64.0D, 0.5D);
        assertTrue(WormholeLanding.fits(world, 0, 64, 0, player, false, null));

        world.putBlock(0, 65, 0, WormholeTestWorld.STONE, 0);
        assertFalse(WormholeLanding.fits(world, 0, 64, 0, player, false, null));
        world.removeBlock(0, 65, 0);

        List<AxisAlignedBB> reserved = new ArrayList<AxisAlignedBB>();
        reserved.add(WormholeLanding.boxAt(0.5D, 64.0D, 0.5D, player));
        assertFalse(WormholeLanding.fits(world, 0, 64, 0, player, false, reserved));
        reserved.add(AxisAlignedBB.getBoundingBox(20, 20, 20, 21, 22, 21));
        assertEquals(2, reserved.size());
        assertFalse(WormholeLanding.fits(world, 0, 64, 0, player, false, reserved));

        world.unloadChunkAt(0, 0);
        assertFalse(WormholeLanding.fits(world, 0, 64, 0, player, false, null));
        assertNull(WormholeLanding.safeSpot(world, 0, 64, 0, player));
    }

    @Test
    void reservedBoxesPushCompanionsToDifferentSpots() {
        WormholeTestWorld world = WormholeTestWorld.create(0);
        world.putBlock(0, 63, 0, WormholeTestWorld.STONE, 0);
        world.putBlock(1, 63, 0, WormholeTestWorld.STONE, 0);
        WormholeTestWorld.PlayerMP player = world.playerMP("Arriver", 0.5D, 64.0D, 0.5D);
        Vec3 first = WormholeLanding.safeSpot(world, 0, 64, 0, player);
        assertNotNull(first);
        List<AxisAlignedBB> reserved = new ArrayList<AxisAlignedBB>();
        reserved.add(WormholeLanding.boxAt(first.xCoord, first.yCoord, first.zCoord, player));
        Vec3 second = WormholeLanding.safeSpot(world, 0, 64, 0, player, reserved);
        assertNotNull(second);
        assertFalse(
            reserved.get(0)
                .intersectsWith(WormholeLanding.boxAt(second.xCoord, second.yCoord, second.zCoord, player)));
        assertTrue(first.xCoord != second.xCoord || first.zCoord != second.zCoord);
    }

    @Test
    void portalSpotFliesInFrontOfThePlayerOnOpenGround() {
        WormholeTestWorld world = WormholeTestWorld.create(0);
        for (int x = -8; x <= 8; x++) {
            for (int z = -8; z <= 12; z++) {
                world.putBlock(x, 63, z, WormholeTestWorld.STONE, 0);
            }
        }
        WormholeTestWorld.PlayerMP player = world.playerMP("Opener", 0.5D, 64.0D, 0.5D);
        player.rotationYaw = 0.0F;
        player.rotationPitch = 30.0F;
        Vec3 spot = WormholeLanding.portalSpot(world, player);
        assertNotNull(spot);
        assertEquals(64.0D, spot.yCoord, 0.001D);
        assertTrue(Math.abs(spot.xCoord - 0.5D) < 0.001D);
        assertTrue(spot.zCoord > 2.0D && spot.zCoord <= 3.2D, "spot " + spot);
        assertTrue(WormholeLanding.room(world, (int) Math.floor(spot.xCoord), 64, (int) Math.floor(spot.zCoord)));
    }

    @Test
    void portalSpotRefusesAWallOrLavaBetweenEyesAndGround() {
        WormholeTestWorld world = WormholeTestWorld.create(0);
        for (int x = -8; x <= 8; x++) {
            for (int z = -8; z <= 12; z++) {
                world.putBlock(x, 63, z, WormholeTestWorld.STONE, 0);
            }
        }
        for (int y = 64; y <= 66; y++) {
            world.putBlock(0, y, 2, WormholeTestWorld.STONE, 0);
        }
        WormholeTestWorld.PlayerMP player = world.playerMP("Opener", 0.5D, 64.0D, 0.5D);
        player.rotationYaw = 0.0F;
        assertNull(WormholeLanding.portalSpot(world, player));

        WormholeTestWorld lava = WormholeTestWorld.create(0);
        for (int x = -8; x <= 8; x++) {
            for (int z = -8; z <= 12; z++) {
                lava.putBlock(x, 63, z, WormholeTestWorld.STONE, 0);
            }
        }
        // The four forward distances land in columns z=2 and z=3; lava in both rooms refuses all.
        lava.putBlock(0, 64, 2, WormholeTestWorld.LAVA, 0);
        lava.putBlock(0, 64, 3, WormholeTestWorld.LAVA, 0);
        assertNull(WormholeLanding.portalSpot(lava, player));
    }

    @Test
    void roomChecksTheOriginalBoxAndHazards() {
        WormholeTestWorld world = WormholeTestWorld.create(0);
        world.putBlock(0, 63, 0, WormholeTestWorld.STONE, 0);
        assertTrue(WormholeLanding.room(world, 0, 64, 0));
        world.putBlock(0, 66, 0, WormholeTestWorld.STONE, 0);
        assertTrue(WormholeLanding.room(world, 0, 64, 0), "y+2 is outside the 1.9 high room box");
        world.putBlock(0, 65, 0, WormholeTestWorld.STONE, 0);
        assertFalse(WormholeLanding.room(world, 0, 64, 0));
        world.removeBlock(0, 65, 0);
        world.putBlock(0, 64, 0, WormholeTestWorld.LAVA, 0);
        assertFalse(WormholeLanding.room(world, 0, 64, 0));
        world.putBlock(0, 64, 0, WormholeTestWorld.FIRE, 0);
        assertFalse(WormholeLanding.room(world, 0, 64, 0));
        world.putBlock(0, 64, 0, WormholeTestWorld.AIR, 0);
        world.unloadChunkAt(0, 0);
        assertFalse(WormholeLanding.room(world, 0, 64, 0));
    }

    @Test
    void lineClearStopsAtBlocksAndUnloadedChunksWithoutLoading() {
        WormholeTestWorld world = WormholeTestWorld.create(0);
        world.putBlock(0, 63, 0, WormholeTestWorld.STONE, 0); // loads chunk 0,0 only
        Vec3 eye = Vec3.createVectorHelper(0.5D, 65.0D, 0.5D);
        Vec3 near = Vec3.createVectorHelper(0.5D, 65.0D, 3.5D);
        assertTrue(WormholeLanding.lineClear(world, eye, near));

        world.putBlock(0, 65, 2, WormholeTestWorld.STONE, 0);
        assertFalse(WormholeLanding.lineClear(world, eye, near));
        world.putBlock(0, 65, 2, WormholeTestWorld.WATER, 0);
        assertTrue(WormholeLanding.lineClear(world, eye, near), "fluids do not block the original block clip");
        world.removeBlock(0, 65, 2);

        Vec3 far = Vec3.createVectorHelper(100.5D, 65.0D, 0.5D);
        assertFalse(world.chunkLoaded(1, 0));
        assertFalse(WormholeLanding.lineClear(world, eye, far));
        assertFalse(world.chunkLoaded(1, 0));
        assertFalse(world.chunkLoaded(6, 0));
    }

    @Test
    void hazardsIncludeFireLavaAndCampfires() {
        assertTrue(WormholeLanding.isHazard(WormholeTestWorld.FIRE));
        assertTrue(WormholeLanding.isHazard(WormholeTestWorld.LAVA));
        assertTrue(WormholeLanding.isHazard(new WormholeTestWorld.TestBlock(Material.wood, false, "campfire")));
        assertFalse(WormholeLanding.isHazard(WormholeTestWorld.STONE));
        assertFalse(WormholeLanding.isHazard(WormholeTestWorld.WATER));
        assertTrue(WormholeLanding.isHazard(null));
    }
}
