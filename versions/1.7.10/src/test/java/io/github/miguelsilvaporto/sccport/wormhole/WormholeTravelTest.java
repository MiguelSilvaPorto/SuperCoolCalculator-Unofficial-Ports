package io.github.miguelsilvaporto.sccport.wormhole;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.minecraft.entity.Entity;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;

class WormholeTravelTest extends WormholeTestBase {

    private static WormholeTestWorld crossTarget(WormholeTestWorld departure, int dimension, int gx, int gy, int gz,
        String label, String network) {
        WormholeTestWorld target = WormholeTestWorld.create(dimension);
        target.putGate(gx, gy, gz, 0);
        for (int x = gx - 2; x <= gx + 2; x++) {
            for (int z = gz - 2; z <= gz + 2; z++) {
                if (x == gx && z == gz) {
                    continue;
                }
                target.putBlock(x, gy, z, WormholeTestWorld.STONE, 0);
            }
        }
        WormholeGates.get(departure)
            .put(dimension, gx, gy, gz, label, network);
        return target;
    }

    private static void useWorlds(WormholeTestWorld... worlds) {
        WormholeNetworks.worldLookup = (current, dimension) -> {
            for (WormholeTestWorld world : worlds) {
                if (world != null && world.provider != null && world.provider.dimensionId == dimension) {
                    return world;
                }
            }
            return null;
        };
    }

    private static List<Entity> collect(Entity... entities) {
        return identities(entities);
    }

    @Test
    void jumpSameDimensionMovesPlayerCompanionsAndItemsAndChargesOnce() {
        smallControllerConfig();
        WormholeTestWorld world = WormholeTestWorld.create(0);
        Fixture fixture = networkFixture(world, 100_000);
        WormholeTestWorld.PlayerMP player = world.playerMP("Traveler", 0.5D, GATE_Y + 1, 0.5D);
        Entity carrierRoot = world.carrier(0.5D, GATE_Y + 1, 0.5D);
        Entity carrierChild = world.carrier(0.5D, GATE_Y + 1, 0.5D);
        carrierChild.mountEntity(carrierRoot);
        player.mountEntity(carrierChild);

        Entity leashed = world.creature(0.5D, GATE_Y + 1, 1.5D);
        ((net.minecraft.entity.EntityLiving) leashed).setLeashedToEntity(player, true);
        Entity loose = world.creature(5.5D, GATE_Y + 1, 0.5D);
        Entity inTunnel = world.item(0.5D, GATE_Y + 1.2D, 0.5D, WormholeTestWorld.TEST_ITEM, 4);
        Entity outside = world.item(0.5D, GATE_Y + 1, 5.5D, WormholeTestWorld.TEST_ITEM, 2);

        FakeMover mover = new FakeMover();
        WormholeTravel.mover = mover;
        long storedBefore = fixture.controller.energy()
            .stored();
        long cost = WormholeRules.gateCost(ControllerConfig.get(), 0, 0, GATE_Y, 0, 0, 2, GATE_Y, 0);
        assertEquals(1020L, cost);

        assertTrue(WormholeTravel.jump(player, 0, 0, GATE_Y, 0, 0, 2, GATE_Y, 0));
        assertEquals(1, player.closedScreens, "the window closes on the player's screen too");
        assertSame(world, player.worldObj);
        assertEquals(1, mover.playerMoves);
        assertEquals(4, mover.entityMoves); // carrier root, passenger child, leashed animal, tunnel item
        assertEquals(
            storedBefore - cost,
            fixture.controller.energy()
                .stored());
        assertEquals(1, world.getBlockMetadata(0, GATE_Y, 0) & 1);
        assertNotNull(player.lastActionBarKey());
        assertEquals("scc.msg.wormhole.jumped", player.lastActionBarKey());
        assertTrue(fixture.gateA.lastTargetAt(0, 2, GATE_Y, 0));
        assertTrue(fixture.gateA.pulsing());
        assertTrue(WormholeTravel.cooldownLeft(player) > 0);
        assertEquals(0, WormholeTravel.remoteCooldownLeft(player));

        // Everything is still in the same world exactly once and alive; only the chosen companions moved.
        assertConserved(collect(player, carrierRoot, carrierChild, leashed, loose, inTunnel, outside), world);
        assertConserved(collect(player, carrierRoot, carrierChild, leashed, inTunnel), world);
        assertFalse(player.isDead);
        assertFalse(leashed.isDead);
        assertFalse(inTunnel.isDead);
        assertTrue(world.hasEntity(loose));
        assertTrue(world.hasEntity(outside));
        assertTrue(player.posX > 1.0D, "player moved to the target gate");
        assertSame(carrierChild, player.ridingEntity);
        assertSame(carrierRoot, carrierChild.ridingEntity);
        assertTrue(leashed instanceof net.minecraft.entity.EntityLiving);
        assertSame(player, ((net.minecraft.entity.EntityLiving) leashed).getLeashedToEntity());
        assertEquals(4, ((net.minecraft.entity.item.EntityItem) inTunnel).getEntityItem().stackSize);
        assertEquals(2, ((net.minecraft.entity.item.EntityItem) outside).getEntityItem().stackSize);
        assertEquals(0.0F, player.fallDistance);
        assertEquals(0.0D, player.motionX);
        assertEquals(0.0D, player.motionY);
        assertEquals(0.0D, player.motionZ);
        assertEquals(0.0D, leashed.motionY);
        assertEquals(0, mover.entityAttempts - mover.entityMoves, "no failed moves in the happy path");
    }

    @Test
    void jumpAcrossDimensionMovesExactEntitiesConservesThemAndChargesDimensionPrice() {
        smallControllerConfig();
        WormholeTestWorld world = WormholeTestWorld.create(0);
        Fixture fixture = networkFixture(world, 100_000);
        WormholeTestWorld target = crossTarget(world, -1, 20, 70, 20, "Nether Side", "0@1," + GATE_Y + ",0");
        useWorlds(world, target);
        WormholeTestWorld.PlayerMP player = world.playerMP("Crosser", 0.5D, GATE_Y + 1, 0.5D);
        Entity root = world.carrier(0.5D, GATE_Y + 1, 0.5D);
        Entity child = world.carrier(0.5D, GATE_Y + 1, 0.5D);
        child.mountEntity(root);
        player.mountEntity(child);
        Entity leashed = world.creature(0.5D, GATE_Y + 1, 1.5D);
        ((net.minecraft.entity.EntityLiving) leashed).setLeashedToEntity(player, true);
        Entity tunnelItem = world.item(0.5D, GATE_Y + 1.2D, 0.5D, WormholeTestWorld.TEST_ITEM, 3);
        Entity outside = world.item(0.5D, GATE_Y + 1, 5.5D, WormholeTestWorld.TEST_ITEM, 1);
        FakeMover mover = new FakeMover();
        WormholeTravel.mover = mover;
        long before = fixture.controller.energy()
            .stored();
        long cost = WormholeRules.gateCost(ControllerConfig.get(), 0, 0, GATE_Y, 0, -1, 20, 70, 20);
        assertEquals(50_000L, cost);

        assertTrue(WormholeTravel.jump(player, 0, 0, GATE_Y, 0, -1, 20, 70, 20));
        assertSame(target, player.worldObj);
        assertSame(target, root.worldObj);
        assertSame(target, child.worldObj);
        assertSame(target, leashed.worldObj);
        assertSame(target, tunnelItem.worldObj);
        assertSame(world, outside.worldObj);
        assertConserved(collect(player, root, child, leashed, tunnelItem, outside), world, target);
        assertFalse(world.hasEntity(player));
        assertFalse(world.hasEntity(root));
        assertTrue(target.hasEntity(player));
        assertTrue(target.hasEntity(tunnelItem));
        assertSame(child, player.ridingEntity);
        assertSame(root, child.ridingEntity);
        assertSame(player, ((net.minecraft.entity.EntityLiving) leashed).getLeashedToEntity());
        assertEquals(
            before - cost,
            fixture.controller.energy()
                .stored());
        assertTrue(fixture.gateA.lastTargetAt(-1, 20, 70, 20));
        assertEquals(-1, player.dimension);
        assertEquals("scc.msg.wormhole.jumped", player.lastActionBarKey());
        assertTrue(WormholeTravel.cooldownLeft(player) > 0);
        assertFalse(outside.isDead);
    }

    @Test
    void forbiddenTargetAndDepartureDoNotMoveOrChargeOrLoadChunks() {
        smallControllerConfig();
        ControllerConfig config = ControllerConfig.get();
        config.setWormholeBlockedDimensions(new int[] { -1 });
        WormholeTestWorld world = WormholeTestWorld.create(0);
        Fixture fixture = networkFixture(world, 100_000);
        WormholeTestWorld target = crossTarget(world, -1, 20, 70, 20, "Nether Side", "0@1," + GATE_Y + ",0");
        target.unloadChunkAt(20, 20);
        useWorlds(world, target);
        WormholeTestWorld.PlayerMP player = world.playerMP("Blocked", 0.5D, GATE_Y + 1, 0.5D);
        long stored = fixture.controller.energy()
            .stored();
        assertFalse(WormholeTravel.jump(player, 0, 0, GATE_Y, 0, -1, 20, 70, 20));
        assertEquals("scc.msg.wormhole.forbidden", player.lastMessageKey());
        assertSame(world, player.worldObj);
        assertEquals(0.5D, player.posX);
        assertEquals(
            stored,
            fixture.controller.energy()
                .stored());
        assertFalse(target.chunkLoaded(1, 1));

        config.setWormholeBlockedDimensions(new int[] { 0 });
        player.messages.clear();
        assertFalse(WormholeTravel.jump(player, 0, 0, GATE_Y, 0, 0, 2, GATE_Y, 0));
        assertEquals("scc.msg.wormhole.forbidden", player.lastMessageKey());
        assertSame(world, player.worldObj);
        assertEquals(
            stored,
            fixture.controller.energy()
                .stored());
        assertEquals(0, WormholeTravel.cooldownLeft(player));
    }

    @Test
    void offlineNetworkAndMissingTargetDoNotMoveOrCharge() {
        smallControllerConfig();
        WormholeTestWorld world = WormholeTestWorld.create(0);
        Fixture fixture = networkFixture(world, 100_000);
        WormholeTestWorld.PlayerMP player = world.playerMP("Offline", 0.5D, GATE_Y + 1, 0.5D);
        long stored = fixture.controller.energy()
            .stored();
        world.removeBlock(1, GATE_Y, 0);
        NetworkCache.clear();
        assertFalse(WormholeTravel.jump(player, 0, 0, GATE_Y, 0, 0, 2, GATE_Y, 0));
        assertEquals("scc.msg.wormhole.offline", player.lastMessageKey());
        assertEquals(
            stored,
            fixture.controller.energy()
                .stored());
        assertSame(world, player.worldObj);

        WormholeTestWorld one = WormholeTestWorld.create(0);
        one.putGate(0, GATE_Y, 0, 0);
        one.putController(1, GATE_Y, 0, 100_000);
        NetworkCache.clear();
        one.gate(0, GATE_Y, 0)
            .refresh();
        WormholeTestWorld.PlayerMP solo = one.playerMP("Solo", 0.5D, GATE_Y + 1, 0.5D);
        long soloStored = one.rawTile(1, GATE_Y, 0) instanceof TileEntityCalculatorController
            ? ((TileEntityCalculatorController) one.rawTile(1, GATE_Y, 0)).energy()
                .stored()
            : 0L;
        solo.messages.clear();
        assertFalse(WormholeTravel.jump(solo, 0, 0, GATE_Y, 0, 0, 50, GATE_Y, 0));
        assertEquals("scc.msg.wormhole.gone", solo.lastMessageKey());
        assertEquals(
            soloStored,
            ((TileEntityCalculatorController) one.rawTile(1, GATE_Y, 0)).energy()
                .stored());
    }

    @Test
    void insufficientPowerLeavesEverythingAndUnloadedTargetUntouched() {
        smallControllerConfig();
        WormholeTestWorld world = WormholeTestWorld.create(0);
        Fixture fixture = networkFixture(world, 100_000);
        WormholeTestWorld target = crossTarget(world, -1, 20, 70, 20, "Far", "0@1," + GATE_Y + ",0");
        target.unloadChunkAt(20, 20);
        useWorlds(world, target);
        WormholeTestWorld.PlayerMP player = world.playerMP("Poor", 0.5D, GATE_Y + 1, 0.5D);
        Entity leashed = world.creature(0.5D, GATE_Y + 1, 1.5D);
        ((net.minecraft.entity.EntityLiving) leashed).setLeashedToEntity(player, true);
        Entity item = world.item(0.5D, GATE_Y + 1.2D, 0.5D, WormholeTestWorld.TEST_ITEM, 1);
        fixture.controller.energy()
            .consume(
                fixture.controller.energy()
                    .stored() - 50_000L);
        long stored = fixture.controller.energy()
            .stored();
        FakeMover mover = new FakeMover();
        WormholeTravel.mover = mover;
        assertFalse(WormholeTravel.jump(player, 0, 0, GATE_Y, 0, -1, 20, 70, 20));
        assertEquals("scc.msg.wormhole.nopower", player.lastMessageKey());
        assertEquals(
            stored,
            fixture.controller.energy()
                .stored());
        assertSame(world, player.worldObj);
        assertConserved(collect(player, leashed, item), world, target);
        assertEquals(0, mover.playerMoves);
        assertEquals(0, mover.entityMoves);
        assertFalse(target.chunkLoaded(1, 1));
        assertTrue(target.unloadCalls >= 1);
        assertEquals(0, WormholeTravel.cooldownLeft(player));
    }

    @Test
    void failedPlayerTransferRollsBackCompanionsMountsAndPower() {
        smallControllerConfig();
        WormholeTestWorld world = WormholeTestWorld.create(0);
        Fixture fixture = networkFixture(world, 100_000);
        WormholeTestWorld target = crossTarget(world, -1, 20, 70, 20, "Far", "0@1," + GATE_Y + ",0");
        target.unloadChunkAt(20, 20);
        useWorlds(world, target);
        WormholeTestWorld.PlayerMP player = world.playerMP("Failer", 0.5D, GATE_Y + 1, 0.5D);
        Entity root = world.carrier(0.5D, GATE_Y + 1, 0.5D);
        Entity child = world.carrier(0.5D, GATE_Y + 1, 0.5D);
        child.mountEntity(root);
        player.mountEntity(child);
        Entity leashed = world.creature(0.5D, GATE_Y + 1, 1.5D);
        ((net.minecraft.entity.EntityLiving) leashed).setLeashedToEntity(player, true);
        Entity item = world.item(0.5D, GATE_Y + 1.2D, 0.5D, WormholeTestWorld.TEST_ITEM, 2);
        FakeMover mover = new FakeMover();
        mover.failPlayerOnce = true;
        mover.failPlayerAfterMove = true;
        WormholeTravel.mover = mover;
        long before = fixture.controller.energy()
            .stored();
        assertFalse(WormholeTravel.jump(player, 0, 0, GATE_Y, 0, -1, 20, 70, 20));
        assertEquals("scc.msg.wormhole.refused", player.lastMessageKey());
        assertSame(world, player.worldObj);
        assertEquals(0.5D, player.posX);
        assertEquals(GATE_Y + 1.0D, player.posY);
        assertEquals(0.5D, player.posZ);
        assertConserved(collect(player, root, child, leashed, item), world, target);
        assertTrue(world.hasEntity(player));
        assertFalse(target.hasEntity(player));
        assertSame(child, player.ridingEntity);
        assertSame(root, child.ridingEntity);
        assertSame(player, ((net.minecraft.entity.EntityLiving) leashed).getLeashedToEntity());
        assertEquals(
            before,
            fixture.controller.energy()
                .stored());
        assertFalse(target.chunkLoaded(1, 1));
        assertTrue(target.unloadCalls >= 1);
        assertEquals(0, WormholeTravel.cooldownLeft(player));
        assertFalse(fixture.gateA.lastTargetAt(-1, 20, 70, 20));
        assertEquals(2, mover.playerMoves, "move to target then rollback");
    }

    @Test
    void failedCompanionTransferRollsBackAlreadyMovedEntitiesAndPower() {
        smallControllerConfig();
        WormholeTestWorld world = WormholeTestWorld.create(0);
        Fixture fixture = networkFixture(world, 100_000);
        WormholeTestWorld target = crossTarget(world, -1, 20, 70, 20, "Far", "0@1," + GATE_Y + ",0");
        target.unloadChunkAt(20, 20);
        useWorlds(world, target);
        WormholeTestWorld.PlayerMP player = world.playerMP("Failer", 0.5D, GATE_Y + 1, 0.5D);
        Entity leashed = world.creature(0.5D, GATE_Y + 1, 1.5D);
        ((net.minecraft.entity.EntityLiving) leashed).setLeashedToEntity(player, true);
        Entity item = world.item(0.5D, GATE_Y + 1.2D, 0.5D, WormholeTestWorld.TEST_ITEM, 2);
        FakeMover mover = new FakeMover();
        mover.failEntityAt = 2;
        WormholeTravel.mover = mover;
        long before = fixture.controller.energy()
            .stored();
        assertFalse(WormholeTravel.jump(player, 0, 0, GATE_Y, 0, -1, 20, 70, 20));
        assertEquals("scc.msg.wormhole.refused", player.lastMessageKey());
        assertSame(world, player.worldObj);
        assertConserved(collect(player, leashed, item), world, target);
        assertTrue(world.hasEntity(player));
        assertTrue(world.hasEntity(leashed));
        assertTrue(world.hasEntity(item));
        assertFalse(target.hasEntity(player));
        assertFalse(target.hasEntity(leashed));
        assertFalse(target.hasEntity(item));
        assertEquals(0.5D, player.posX);
        assertEquals(GATE_Y + 1.0D, player.posY);
        assertEquals(0.5D, player.posZ);
        assertSame(player, ((net.minecraft.entity.EntityLiving) leashed).getLeashedToEntity());
        assertEquals(
            before,
            fixture.controller.energy()
                .stored());
        assertEquals(0, WormholeTravel.cooldownLeft(player));
        assertFalse(target.chunkLoaded(1, 1));
        assertTrue(target.unloadCalls >= 1);
    }

    @Test
    void cooldownBlocksASecondJumpUntilTimePasses() {
        smallControllerConfig();
        WormholeTestWorld world = WormholeTestWorld.create(0);
        Fixture fixture = networkFixture(world, 100_000);
        WormholeTestWorld.PlayerMP player = world.playerMP("Spammer", 0.5D, GATE_Y + 1, 0.5D);
        FakeMover mover = new FakeMover();
        WormholeTravel.mover = mover;
        assertTrue(WormholeTravel.jump(player, 0, 0, GATE_Y, 0, 0, 2, GATE_Y, 0));
        long afterFirst = fixture.controller.energy()
            .stored();
        assertEquals(100, WormholeTravel.cooldownLeft(player));
        player.messages.clear();
        assertFalse(WormholeTravel.jump(player, 0, 0, GATE_Y, 0, 0, 2, GATE_Y, 0));
        assertEquals("scc.msg.wormhole.cooldown", player.lastMessageKey());
        assertEquals(
            afterFirst,
            fixture.controller.energy()
                .stored());
        assertEquals(1, mover.playerMoves);

        world.time += 100;
        player.messages.clear();
        assertTrue(WormholeTravel.jump(player, 0, 0, GATE_Y, 0, 0, 2, GATE_Y, 0));
        assertEquals(
            100_000L - 2L * 1020L,
            fixture.controller.energy()
                .stored());
        assertEquals(2, mover.playerMoves);
    }

    @Test
    void arrivalMissingGateReleasesTheChunkLeaseAndWarns() {
        smallControllerConfig();
        WormholeTestWorld world = WormholeTestWorld.create(0);
        WormholeTestWorld.PlayerMP player = world.playerMP("Arriver", 0.5D, GATE_Y + 1, 0.5D);
        WormholeTestWorld target = WormholeTestWorld.create(-1);
        useWorlds(world, target);
        target.unloadChunkAt(5, 5);
        WormholeTravel.Arrival arrival = WormholeTravel.arrival(player, -1, 80, 70, 80);
        assertNull(arrival);
        assertEquals("scc.msg.wormhole.gone", player.lastMessageKey());
        assertTrue(target.unloadCalls >= 1, "failed arrival releases the loaded chunk");
        assertFalse(target.chunkLoaded(5, 5));
    }

    @Test
    void arrivalBlockedLandingReleasesChunkAndWarnsGateName() {
        smallControllerConfig();
        WormholeTestWorld world = WormholeTestWorld.create(0);
        WormholeTestWorld.PlayerMP player = world.playerMP("Arriver", 0.5D, GATE_Y + 1, 0.5D);
        WormholeTestWorld target = WormholeTestWorld.create(-1);
        useWorlds(world, target);
        TileEntityWormholeGate gate = target.putGate(40, 70, 40, 0);
        gate.setLabel("Vault");
        for (int x = 38; x <= 42; x++) {
            for (int z = 38; z <= 42; z++) {
                for (int y = 67; y <= 76; y++) {
                    if (x == 40 && z == 40 && y <= 70) {
                        continue;
                    }
                    target.putBlock(x, y, z, WormholeTestWorld.STONE, 0);
                }
            }
        }
        target.unloadChunkAt(40, 40);
        WormholeTravel.Arrival arrival = WormholeTravel.arrival(player, -1, 40, 70, 40);
        assertNull(arrival);
        assertEquals("scc.msg.wormhole.blocked", player.lastMessageKey());
        assertFalse(target.chunkLoaded(2, 2));
        assertTrue(target.unloadCalls >= 1);
    }

    @Test
    void reachCheckRejectsDistantUseWithoutCharging() {
        smallControllerConfig();
        WormholeTestWorld world = WormholeTestWorld.create(0);
        Fixture fixture = networkFixture(world, 100_000);
        WormholeTestWorld.PlayerMP player = world.playerMP("Distant", 20.5D, GATE_Y + 1, 20.5D);
        long stored = fixture.controller.energy()
            .stored();
        FakeMover mover = new FakeMover();
        WormholeTravel.mover = mover;
        assertFalse(WormholeTravel.jump(player, 0, 0, GATE_Y, 0, 0, 2, GATE_Y, 0));
        assertEquals(
            stored,
            fixture.controller.energy()
                .stored());
        assertEquals(0, mover.playerMoves);
        assertEquals(0, player.messages.size());
    }

    @Test
    void randomJumpsNeverLoseDuplicateOrLeaveEntitiesBehind() {
        Random random = new Random(720720L);
        int successes = 0;
        int failures = 0;
        for (int round = 0; round < 24; round++) {
            smallControllerConfig();
            ControllerConfig config = ControllerConfig.get();
            config.setWormholeLeashed(random.nextBoolean());
            boolean cross = random.nextBoolean();
            int energy = random.nextInt(3) == 0 ? 45_000 : 100_000;
            if (random.nextInt(5) == 0) {
                config.setPower(false);
            }
            WormholeTestWorld world = WormholeTestWorld.create(0);
            Fixture fixture = networkFixture(world, energy);
            WormholeTestWorld target = null;
            int targetDim = 0;
            int targetX = 2;
            if (cross) {
                targetDim = -1;
                targetX = 20;
                target = crossTarget(world, -1, 20, 70, 20, "T" + round, "0@1," + GATE_Y + ",0");
                useWorlds(world, target);
                target.unloadChunkAt(20, 20);
            } else {
                useWorlds(world);
            }
            WormholeTestWorld.PlayerMP player = world.playerMP("P" + round, 0.5D, GATE_Y + 1, 0.5D);
            List<Entity> expected = new ArrayList<Entity>();
            expected.add(player);
            List<Entity> nonCompanions = new ArrayList<Entity>();
            int carriers = random.nextInt(3);
            Entity parent = null;
            for (int i = 0; i < carriers; i++) {
                Entity carrier = world.carrier(0.5D, GATE_Y + 1, 0.5D);
                if (parent != null) {
                    carrier.mountEntity(parent);
                }
                parent = carrier;
                expected.add(carrier);
            }
            if (parent != null) {
                player.mountEntity(parent);
            }
            int items = random.nextInt(4);
            for (int i = 0; i < items; i++) {
                expected.add(world.item(0.5D, GATE_Y + 1.2D, 0.5D, WormholeTestWorld.TEST_ITEM, 1 + random.nextInt(5)));
            }
            int leashed = random.nextInt(4);
            for (int i = 0; i < leashed; i++) {
                Entity creature = world.creature(0.5D, GATE_Y + 1, 1.0D + i * 0.2D);
                ((net.minecraft.entity.EntityLiving) creature).setLeashedToEntity(player, true);
                if (config.wormholeLeashed()) {
                    expected.add(creature);
                } else {
                    nonCompanions.add(creature);
                }
            }
            Entity loose = world.creature(5.5D, GATE_Y + 1, 5.5D);
            nonCompanions.add(loose);
            Entity outsideItem = world.item(0.5D, GATE_Y + 1, 5.5D, WormholeTestWorld.TEST_ITEM, 2);
            nonCompanions.add(outsideItem);

            FakeMover mover = new FakeMover();
            int failMode = random.nextInt(4);
            if (failMode == 1) {
                mover.failPlayerOnce = true;
                mover.failPlayerAfterMove = true;
            } else if (failMode == 2) {
                mover.failEntityAt = 1 + random.nextInt(Math.max(1, expected.size() - 1));
            }
            WormholeTravel.mover = mover;
            long storedBefore = fixture.controller.energy()
                .stored();
            long cost = WormholeRules.costForJump(
                config,
                0,
                0,
                GATE_Y,
                0,
                targetDim,
                targetX,
                targetDim == 0 ? GATE_Y : 70,
                targetDim == 0 ? 0 : 20,
                false);
            boolean ok = WormholeTravel.jump(
                player,
                0,
                0,
                GATE_Y,
                0,
                targetDim,
                targetX,
                targetDim == 0 ? GATE_Y : 70,
                targetDim == 0 ? 0 : 20);

            assertConserved(expected, world, target);
            assertConserved(nonCompanions, world);
            for (Entity each : nonCompanions) {
                if (!(each instanceof net.minecraft.entity.EntityLiving)
                    || ((net.minecraft.entity.EntityLiving) each).getLeashedToEntity() == null) {
                    assertSame(world, each.worldObj, "loose entity must stay: " + describe(each));
                }
            }
            if (ok) {
                successes++;
                assertSame(target != null ? target : world, player.worldObj);
                assertTrue(WormholeTravel.cooldownLeft(player) > 0);
                assertEquals(
                    storedBefore - cost,
                    fixture.controller.energy()
                        .stored());
                assertTrue(
                    fixture.gateA
                        .lastTargetAt(targetDim, targetX, targetDim == 0 ? GATE_Y : 70, targetDim == 0 ? 0 : 20));
                for (Entity each : expected) {
                    assertSame(player.worldObj, each.worldObj, "companion moved: " + describe(each));
                }
                if (parent != null) {
                    assertSame(parent, player.ridingEntity);
                }
            } else {
                failures++;
                assertSame(world, player.worldObj);
                assertEquals(0.5D, player.posX);
                assertEquals(GATE_Y + 1.0D, player.posY);
                assertEquals(0.5D, player.posZ);
                assertEquals(
                    storedBefore,
                    fixture.controller.energy()
                        .stored());
                assertEquals(0, WormholeTravel.cooldownLeft(player));
                for (Entity each : expected) {
                    assertSame(world, each.worldObj, "companion stayed: " + describe(each));
                }
                if (target != null) {
                    assertFalse(target.hasEntity(player));
                }
            }
        }
        assertTrue(successes > 0, "random rounds should include successful jumps");
        assertTrue(failures > 0, "random rounds should include failed jumps");
    }
}
