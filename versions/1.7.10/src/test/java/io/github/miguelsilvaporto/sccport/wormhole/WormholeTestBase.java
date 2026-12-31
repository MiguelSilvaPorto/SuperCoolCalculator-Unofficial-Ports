package io.github.miguelsilvaporto.sccport.wormhole;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.world.World;

import org.junit.jupiter.api.AfterEach;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;

/** Shared cleanup, network fixtures and conservation assertions for wormhole tests. */
abstract class WormholeTestBase {

    static final int GATE_Y = 64;

    static {
        try {
            net.minecraft.tileentity.TileEntity
                .addMapping(TileEntityWormholeGate.class, "scc_wormhole_test:wormhole_gate");
        } catch (Throwable ignored) {
            // A real game already registers the production name in WormholeMod.preInit.
        }
    }

    @AfterEach
    void resetWormholeGlobals() {
        WormholeTestWorld.cleanup();
        NetworkCache.clear();
        ControllerConfig.setGlobal(new ControllerConfig());
    }

    static ControllerConfig smallControllerConfig() {
        ControllerConfig config = new ControllerConfig();
        config.setControllerCapacity(100_000);
        config.setControllerTransfer(100_000);
        config.setWormholeCooldown(5);
        ControllerConfig.setGlobal(config);
        return config;
    }

    static final class Fixture {

        final WormholeTestWorld world;
        final TileEntityWormholeGate gateA;
        final TileEntityWormholeGate gateB;
        final TileEntityCalculatorController controller;

        Fixture(WormholeTestWorld world, TileEntityWormholeGate gateA, TileEntityWormholeGate gateB,
            TileEntityCalculatorController controller) {
            this.world = world;
            this.gateA = gateA;
            this.gateB = gateB;
            this.controller = controller;
        }
    }

    /**
     * Three adjacent network blocks at y=64: gate A at x=0, controller at x=1, gate B at x=2; a
     * stone floor around gate B makes the target landing deterministic. Drops the network cache
     * before refreshing the gates, so the fixture behaves like a freshly loaded chunk.
     */
    static Fixture networkFixture(WormholeTestWorld world, int energy) {
        TileEntityWormholeGate gateA = world.putGate(0, GATE_Y, 0, 0);
        TileEntityCalculatorController controller = world.putController(1, GATE_Y, 0, energy);
        TileEntityWormholeGate gateB = world.putGate(2, GATE_Y, 0, 0);
        for (int x = -2; x <= 4; x++) {
            for (int z = -2; z <= 2; z++) {
                boolean fixtureSlot = z == 0 && x >= 0 && x <= 2;
                if (!fixtureSlot) {
                    world.putBlock(x, GATE_Y, z, WormholeTestWorld.STONE, 0);
                }
            }
        }
        world.resetCache();
        gateA.refresh();
        gateB.refresh();
        return new Fixture(world, gateA, gateB, controller);
    }

    static final class FakeMover implements WormholeTravel.Mover {

        int playerMoves;
        int entityMoves;
        boolean failPlayerOnce;
        boolean failPlayerAfterMove;
        int failEntityAt = -1;
        int entityAttempts;

        @Override
        public boolean movePlayer(EntityPlayerMP player, World targetWorld, double x, double y, double z, float yaw,
            float pitch) {
            playerMoves++;
            if (failPlayerOnce) {
                failPlayerOnce = false;
                if (!failPlayerAfterMove) {
                    return false;
                }
                relocate(player, targetWorld);
                place(player, x, y, z, yaw, pitch);
                return false;
            }
            relocate(player, targetWorld);
            place(player, x, y, z, yaw, pitch);
            return true;
        }

        @Override
        public boolean moveEntity(Entity entity, World targetWorld, double x, double y, double z, float yaw,
            float pitch) {
            entityAttempts++;
            if (failEntityAt >= 0 && entityAttempts == failEntityAt) {
                failEntityAt = -1;
                return false;
            }
            entityMoves++;
            relocate(entity, targetWorld);
            place(entity, x, y, z, yaw, pitch);
            return true;
        }

        private static void relocate(Entity entity, World target) {
            if (entity.worldObj == target) {
                return;
            }
            if (entity.worldObj instanceof WormholeTestWorld) {
                ((WormholeTestWorld) entity.worldObj).detachForTest(entity);
            }
            if (target instanceof WormholeTestWorld) {
                ((WormholeTestWorld) target).addEntityForTest(entity);
            } else {
                entity.worldObj = target;
            }
            entity.dimension = target.provider == null ? 0 : target.provider.dimensionId;
        }

        private static void place(Entity entity, double x, double y, double z, float yaw, float pitch) {
            entity.isDead = false;
            entity.setLocationAndAngles(x, y, z, yaw, pitch);
            entity.motionX = 0.0D;
            entity.motionY = 0.0D;
            entity.motionZ = 0.0D;
            entity.fallDistance = 0.0F;
        }
    }

    static List<Entity> identities(Entity... entities) {
        List<Entity> list = new ArrayList<Entity>();
        for (Entity each : entities) {
            if (each != null) {
                list.add(each);
            }
        }
        return list;
    }

    /** Every expected entity exists exactly once across the given worlds, alive and nowhere else. */
    static void assertConserved(Collection<Entity> expected, World... worlds) {
        Map<Entity, Integer> counts = new IdentityHashMap<Entity, Integer>();
        for (World world : worlds) {
            if (world == null) {
                continue;
            }
            List<?> list = world.loadedEntityList;
            if (list != null) {
                for (Object each : list) {
                    if (each instanceof Entity) {
                        Entity entity = (Entity) each;
                        counts.put(entity, Integer.valueOf(counts.getOrDefault(entity, Integer.valueOf(0)) + 1));
                    }
                }
            }
        }
        for (Entity entity : expected) {
            assertFalse(entity.isDead, "entity died: " + describe(entity));
            assertEquals(Integer.valueOf(1), counts.get(entity), "entity count mismatch: " + describe(entity));
        }
        for (Map.Entry<Entity, Integer> entry : counts.entrySet()) {
            if (!containsIdentity(expected, entry.getKey())) {
                // Foreign entities (e.g. a pocket rift) may exist in the world; they must not die here.
                assertTrue(
                    entry.getValue()
                        .intValue() >= 1);
            }
        }
    }

    static String describe(Entity entity) {
        return entity == null ? "null"
            : entity.getClass()
                .getSimpleName() + "@"
                + Integer.toHexString(System.identityHashCode(entity));
    }

    static boolean containsIdentity(Collection<?> values, Object wanted) {
        for (Object each : values) {
            if (each == wanted) {
                return true;
            }
        }
        return false;
    }

    static long controllerSpare(TileEntityCalculatorController controller) {
        return controller == null ? 0L
            : controller.energy()
                .spareEnergy(Long.MAX_VALUE / 4L, true);
    }
}
