package io.github.miguelsilvaporto.sccport.orbit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.Random;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.gravity.LittleStarEntity;

class OrbitLittleStarLightTest {

    private OrbitTestWorld world;
    private OrbitTestWorld.TestPlayerMP owner;

    @BeforeEach
    void start() {
        OrbitTicker.clear();
        ControllerConfig.setGlobal(new ControllerConfig());
        OrbitProtection.guard = new OrbitProtection.Guard() {

            @Override
            public boolean allowsPlacing(net.minecraft.entity.player.EntityPlayer p, net.minecraft.world.World w, int x,
                int y, int z) {
                return true;
            }

            @Override
            public boolean allowsBreaking(net.minecraft.entity.player.EntityPlayer p, net.minecraft.world.World w,
                int x, int y, int z, net.minecraft.block.Block block, int meta) {
                return true;
            }
        };
        world = OrbitTestWorld.create();
        owner = world.playerMP("stargirl", 0.0D, 64.0D, 0.0D);
    }

    @AfterEach
    void stop() {
        OrbitTicker.clear();
        ControllerConfig.setGlobal(new ControllerConfig());
        OrbitProtection.guard = OrbitProtection.FORGE;
    }

    private static void setOwner(LittleStarEntity star, String uuid) {
        try {
            Method method = LittleStarEntity.class.getDeclaredMethod("setOwner", String.class);
            method.setAccessible(true);
            method.invoke(star, uuid);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private LittleStarEntity star(double x, double y, double z, int ticks) {
        LittleStarEntity star = new LittleStarEntity(world);
        star.setPosition(x, y, z);
        star.ticksExisted = ticks;
        setOwner(
            star,
            owner.getUniqueID()
                .toString());
        world.entities.add(star);
        return star;
    }

    @Test
    void littleStarPlacesALevelThirteenLightBlockEveryTenTicksOnlyWhenEnabled() {
        ControllerConfig.get()
            .setLittleStarLightBlocks(false);
        LittleStarEntity star = star(0.5D, 64.0D, 0.5D, 10);
        OrbitLightSupport.tickLittleStars(world);
        assertTrue(world.getBlock(0, 64, 0) == OrbitTestWorld.AIR);

        ControllerConfig.get()
            .setLittleStarLightBlocks(true);
        star.ticksExisted = 11;
        OrbitLightSupport.tickLittleStars(world);
        assertTrue(world.getBlock(0, 64, 0) == OrbitTestWorld.AIR);

        star.ticksExisted = 20;
        OrbitLightSupport.tickLittleStars(world);
        assertTrue(world.getBlock(0, 64, 0) == OrbitTestWorld.ORBIT_LIGHT);
        assertEquals(13, world.getBlockMetadata(0, 64, 0));
    }

    @Test
    void littleStarLightRespectsLightLevelBlocksDeadStarsOwnerAndProtection() {
        ControllerConfig.get()
            .setLittleStarLightBlocks(true);
        LittleStarEntity star = star(0.5D, 64.0D, 0.5D, 10);

        world.blockLight = 13;
        OrbitLightSupport.tickLittleStars(world);
        assertTrue(world.getBlock(0, 64, 0) == OrbitTestWorld.AIR);
        world.blockLight = 0;

        world.set(0, 64, 0, OrbitTestWorld.STONE);
        OrbitLightSupport.tickLittleStars(world);
        assertTrue(world.getBlock(0, 64, 0) == OrbitTestWorld.STONE);
        world.set(0, 64, 0, OrbitTestWorld.AIR);

        OrbitProtection.guard = new OrbitProtection.Guard() {

            @Override
            public boolean allowsPlacing(net.minecraft.entity.player.EntityPlayer p, net.minecraft.world.World w, int x,
                int y, int z) {
                return false;
            }

            @Override
            public boolean allowsBreaking(net.minecraft.entity.player.EntityPlayer p, net.minecraft.world.World w,
                int x, int y, int z, net.minecraft.block.Block block, int meta) {
                return false;
            }
        };
        OrbitLightSupport.tickLittleStars(world);
        assertTrue(world.getBlock(0, 64, 0) == OrbitTestWorld.AIR);
        OrbitProtection.guard = new OrbitProtection.Guard() {

            @Override
            public boolean allowsPlacing(net.minecraft.entity.player.EntityPlayer p, net.minecraft.world.World w, int x,
                int y, int z) {
                return true;
            }

            @Override
            public boolean allowsBreaking(net.minecraft.entity.player.EntityPlayer p, net.minecraft.world.World w,
                int x, int y, int z, net.minecraft.block.Block block, int meta) {
                return true;
            }
        };

        world.playerEntities.remove(owner);
        OrbitLightSupport.tickLittleStars(world);
        assertTrue(world.getBlock(0, 64, 0) == OrbitTestWorld.AIR);
        world.playerEntities.add(owner);

        star.setDead();
        OrbitLightSupport.tickLittleStars(world);
        assertTrue(world.getBlock(0, 64, 0) == OrbitTestWorld.AIR);
    }

    @Test
    void lightsHereConsidersOrbitLightsAndOptionalLittleStarGlow() {
        world.set(5, 65, 5, OrbitTestWorld.ORBIT_LIGHT);
        ControllerConfig.get()
            .setLittleStarLightBlocks(false);
        assertFalse(OrbitLightSupport.lightsHere(world, 5, 65, 5));
        LittleStarEntity star = star(5.5D, 65.0D, 5.5D, 1);
        assertFalse(OrbitLightSupport.lightsHere(world, 5, 65, 5));

        ControllerConfig.get()
            .setLittleStarLightBlocks(true);
        assertTrue(OrbitLightSupport.lightsHere(world, 5, 65, 5));
        star.setPosition(30.5D, 65.0D, 30.5D);
        assertFalse(OrbitLightSupport.lightsHere(world, 5, 65, 5));
        star.setPosition(5.5D, 65.0D, 5.5D);
        star.setDead();
        assertFalse(OrbitLightSupport.lightsHere(world, 5, 65, 5));

        star = star(5.5D, 65.0D, 5.5D, 2);
        assertTrue(OrbitLightSupport.lightsHere(world, 5, 65, 5));
        OrbitLightSupport.lightsHere(world, 5, 65, 5);
        OrbitTestWorld.ORBIT_LIGHT.updateTick(world, 5, 65, 5, new Random(1L));
        assertTrue(world.getBlock(5, 65, 5) == OrbitTestWorld.ORBIT_LIGHT);

        star.setDead();
        ControllerConfig.get()
            .setLittleStarLightBlocks(false);
        OrbitTestWorld.ORBIT_LIGHT.updateTick(world, 5, 65, 5, new Random(1L));
        assertTrue(world.getBlock(5, 65, 5) == OrbitTestWorld.AIR);
    }

    @Test
    void orbitLightBlockMetadataRules() {
        assertEquals(12, OrbitLightBlock.light(0));
        assertEquals(13, OrbitLightBlock.light(13));
        assertEquals(15, OrbitLightBlock.light(31));
        assertEquals(12, OrbitLightBlock.light(-16));
        assertTrue(OrbitTestWorld.ORBIT_LIGHT.isReplaceable(world, 0, 64, 0));
        assertEquals(-1, OrbitTestWorld.ORBIT_LIGHT.getRenderType());
        assertEquals(0, OrbitTestWorld.ORBIT_LIGHT.quantityDropped(new Random(1L)));
        assertNull(OrbitTestWorld.ORBIT_LIGHT.getItemDropped(0, new Random(1L), 0));
        assertNull(OrbitTestWorld.ORBIT_LIGHT.getCollisionBoundingBoxFromPool(world, 0, 64, 0));
        assertEquals(12, OrbitTestWorld.ORBIT_LIGHT.getLightValue(world, 0, 64, 0));
        world.set(0, 64, 0, OrbitTestWorld.ORBIT_LIGHT);
        world.setBlockMetadataWithNotify(0, 64, 0, 13, 3);
        assertEquals(13, OrbitTestWorld.ORBIT_LIGHT.getLightValue(world, 0, 64, 0));
    }
}
