package io.github.miguelsilvaporto.sccport.wormhole;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.EnumRarity;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.wireless.WirelessLink;

class WormholeRemoteTest extends WormholeTestBase {

    private static final int PLAYER_Y = 64;
    private static final double PLAYER_X = 10.5D;
    private static final double PLAYER_Z = 10.5D;

    private static final class Setup {

        final WormholeTestWorld world;
        final Fixture fixture;
        final WormholeTestWorld.PlayerMP player;
        final ItemStack remote;
        final FakeMover mover;
        long storedBefore;

        Setup(WormholeTestWorld world, Fixture fixture, WormholeTestWorld.PlayerMP player, ItemStack remote,
            FakeMover mover) {
            this.world = world;
            this.fixture = fixture;
            this.player = player;
            this.remote = remote;
            this.mover = mover;
        }
    }

    private static Setup setup(boolean floor) {
        smallControllerConfig();
        WormholeTestWorld world = WormholeTestWorld.create(0);
        Fixture fixture = networkFixture(world, 100_000);
        if (floor) {
            for (int x = -2; x <= 18; x++) {
                for (int z = -2; z <= 18; z++) {
                    world.putBlock(x, 63, z, WormholeTestWorld.STONE, 0);
                }
            }
        }
        WormholeNetworks.worldLookup = (current, dimension) -> dimension == 0 ? world : null;
        WormholeTestWorld.PlayerMP player = world.playerMP("Owner", PLAYER_X, PLAYER_Y, PLAYER_Z);
        player.rotationYaw = 0.0F;
        ItemStack remote = new ItemStack(new ItemWormholeRemote(), 1);
        WirelessLink.write(remote, 0, GATE_Y, 0, 0);
        player.hold(remote);
        FakeMover mover = new FakeMover();
        WormholeTravel.mover = mover;
        Setup setup = new Setup(world, fixture, player, remote, mover);
        setup.storedBefore = fixture.controller.energy()
            .stored();
        return setup;
    }

    private static WormholePortalEntity openPortal(Setup setup) {
        assertTrue(
            WormholeRemote.openPortal(setup.player, 0, 2, GATE_Y, 0),
            "portal should open: " + setup.player.lastMessageKey());
        WormholePortalEntity portal = onlyPortal(setup.world);
        assertNotNull(portal);
        return portal;
    }

    private static WormholePortalEntity onlyPortal(WormholeTestWorld world) {
        WormholePortalEntity found = null;
        for (Object each : world.entities) {
            if (each instanceof WormholePortalEntity && !((WormholePortalEntity) each).isDead) {
                assertNull(found, "more than one live portal");
                found = (WormholePortalEntity) each;
            }
        }
        return found;
    }

    private static void tickPortal(WormholePortalEntity portal, int ticks) {
        portal.ticksExisted = ticks;
        portal.onUpdate();
    }

    private static void placeInPortal(WormholeTestWorld.PlayerMP player, WormholePortalEntity portal) {
        player.setPosition(portal.posX, portal.posY, portal.posZ);
    }

    @Test
    void remoteItemLinksToGateAndRejectsClientOrOtherBlocks() {
        WormholeTestWorld world = WormholeTestWorld.create(0);
        world.putGate(0, GATE_Y, 0, 0);
        ItemWormholeRemote item = new ItemWormholeRemote();
        assertEquals(1, item.getItemStackLimit());
        assertEquals(EnumRarity.epic, item.getRarity(new ItemStack(item)));
        WormholeTestWorld.PlayerMP player = world.playerMP("Linker", 0.5D, GATE_Y + 1, 0.5D);
        ItemStack stack = new ItemStack(item, 1);
        assertFalse(item.onItemUseFirst(stack, player, world, 5, GATE_Y, 5, 1, 0.5F, 0.5F, 0.5F));
        assertNull(WirelessLink.read(stack));

        assertTrue(item.onItemUseFirst(stack, player, world, 0, GATE_Y, 0, 1, 0.5F, 0.5F, 0.5F));
        WirelessLink link = WirelessLink.read(stack);
        assertNotNull(link);
        assertTrue(link.matches(0, GATE_Y, 0, 0));
        assertEquals("scc.msg.wormhole_remote.linked", player.lastActionBarKey());

        ItemStack untouched = new ItemStack(item, 1);
        world.isRemote = true;
        assertFalse(item.onItemUseFirst(untouched, player, world, 0, GATE_Y, 0, 1, 0.5F, 0.5F, 0.5F));
        assertNull(WirelessLink.read(untouched));
        world.isRemote = false;
    }

    @Test
    void openPortalCreatesARiftChargesOnceSetsCooldownAndEnterTravels() {
        Setup setup = setup(true);
        WormholePortalEntity portal = openPortal(setup);
        long expectedCost = WormholeRules.costForJump(
            ControllerConfig.get(),
            0,
            (int) Math.floor(PLAYER_X),
            PLAYER_Y,
            (int) Math.floor(PLAYER_Z),
            0,
            2,
            GATE_Y,
            0,
            true);
        assertEquals(1695L, expectedCost);
        assertEquals(
            setup.storedBefore - expectedCost,
            setup.fixture.controller.energy()
                .stored());
        assertTrue(WormholeTravel.remoteCooldownLeft(setup.player) > 0);
        assertEquals("scc.msg.wormhole_remote.opened", setup.player.lastActionBarKey());
        assertEquals(setup.player.getUniqueID(), portal.owner());
        assertEquals(0, portal.targetDimension());
        assertEquals(2, portal.targetX());
        assertEquals(GATE_Y, portal.targetY());
        assertEquals(0, portal.targetZ());
        assertEquals(0, portal.linkDimension());
        assertEquals(0, portal.linkX());
        assertEquals(GATE_Y, portal.linkY());
        assertEquals(0, portal.linkZ());
        assertEquals(expectedCost, portal.cost());
        assertEquals(200, portal.life());
        assertFalse(portal.used());
        assertFalse(portal.closing());
        assertEquals(0, portal.portalColor());
        assertTrue(portal.posZ > PLAYER_Z + 2.0D && portal.posZ <= PLAYER_Z + 3.2D);

        placeInPortal(setup.player, portal);
        tickPortal(portal, WormholePortalEntity.OPEN_TICKS);
        assertTrue(portal.used(), "entering marks the rift used");
        assertTrue(setup.world.hasEntity(setup.player));
        assertEquals(1, setup.mover.playerMoves);
        assertTrue(setup.player.posX < 5.0D, "player moved to the target gate");
        assertEquals("scc.msg.wormhole_remote.arrived", setup.player.lastActionBarKey());
        assertTrue(WormholeTravel.cooldownLeft(setup.player) > 0);
        assertEquals(
            setup.storedBefore - expectedCost,
            setup.fixture.controller.energy()
                .stored());
    }

    @Test
    void portalCannotEnterBeforeTwelveTicks() {
        Setup setup = setup(true);
        WormholePortalEntity portal = openPortal(setup);
        placeInPortal(setup.player, portal);
        tickPortal(portal, WormholePortalEntity.OPEN_TICKS - 1);
        assertFalse(portal.used());
        assertEquals(0, setup.mover.playerMoves);
        assertEquals(PLAYER_X, setup.player.posX);
        assertEquals("scc.msg.wormhole_remote.opened", setup.player.lastActionBarKey());
    }

    @Test
    void closeRefundsUnusedRiftOnceAndUsedRiftNothing() {
        Setup setup = setup(true);
        WormholePortalEntity portal = openPortal(setup);
        long afterOpen = setup.fixture.controller.energy()
            .stored();
        portal.close("scc.msg.wormhole_remote.target_gone", true);
        assertTrue(portal.closing());
        assertEquals(WormholePortalEntity.CLOSE_TICKS, portal.closeTimer());
        assertEquals(
            setup.storedBefore,
            setup.fixture.controller.energy()
                .stored());
        assertEquals("scc.msg.wormhole_remote.refund", setup.player.lastActionBarKey());
        assertEquals(1, countMessages(setup.player, "scc.msg.wormhole_remote.target_gone"));
        assertEquals(1, countActionBars(setup.player, "scc.msg.wormhole_remote.refund"));

        portal.close("scc.msg.wormhole_remote.target_gone", true);
        assertEquals(
            setup.storedBefore,
            setup.fixture.controller.energy()
                .stored(),
            "closing twice must not refund twice");
        assertTrue(
            setup.fixture.controller.energy()
                .stored() > afterOpen);

        for (int i = 0; i < WormholePortalEntity.CLOSE_TICKS; i++) {
            portal.onUpdate();
        }
        assertTrue(portal.isDead);
        assertFalse(portal.isEntityAlive());
    }

    @Test
    void timeoutClosesWithoutRefundAndUsedRiftDoesNotRefund() {
        Setup setup = setup(true);
        WormholePortalEntity unused = openPortal(setup);
        long afterOpen = setup.fixture.controller.energy()
            .stored();
        tickPortal(unused, unused.life());
        assertTrue(unused.closing());
        assertEquals(WormholePortalEntity.CLOSE_TICKS, unused.closeTimer());
        assertEquals(
            afterOpen,
            setup.fixture.controller.energy()
                .stored());

        Setup usedSetup = setup(true);
        WormholePortalEntity used = openPortal(usedSetup);
        placeInPortal(usedSetup.player, used);
        tickPortal(used, WormholePortalEntity.OPEN_TICKS);
        assertTrue(used.used());
        long afterTravel = usedSetup.fixture.controller.energy()
            .stored();
        used.close("scc.msg.wormhole_remote.target_gone", true);
        assertEquals(
            afterTravel,
            usedSetup.fixture.controller.energy()
                .stored());
        assertEquals(0, countActionBars(usedSetup.player, "scc.msg.wormhole_remote.refund"));
    }

    @Test
    void stillUsefulClosesAndRefundsWhenTargetDisappearsOrNetworkGoesOffline() {
        Setup gone = setup(true);
        WormholePortalEntity portal = openPortal(gone);
        gone.world.removeBlock(2, GATE_Y, 0);
        tickPortal(portal, WormholePortalEntity.WATCH_CLOSING - 1);
        assertFalse(portal.closing());
        tickPortal(portal, WormholePortalEntity.WATCH_CLOSING);
        assertTrue(portal.closing());
        assertEquals("scc.msg.wormhole_remote.refund", gone.player.lastActionBarKey());
        assertEquals(
            gone.storedBefore,
            gone.fixture.controller.energy()
                .stored());

        Setup offline = setup(true);
        WormholePortalEntity second = openPortal(offline);
        offline.world.setControllerOnline(offline.fixture.controller, false);
        NetworkCache.clear();
        tickPortal(second, WormholePortalEntity.WATCH_CLOSING);
        assertTrue(second.closing());
        assertEquals("scc.msg.wormhole_remote.refund", offline.player.lastActionBarKey());
        assertEquals(
            offline.storedBefore,
            offline.fixture.controller.energy()
                .stored());
    }

    @Test
    void privateRiftRefusesStrangersUntilShared() {
        Setup setup = setup(true);
        WormholePortalEntity portal = openPortal(setup);
        ControllerConfig.get()
            .setWormholeRemoteShared(false);
        WormholeTestWorld.PlayerMP stranger = setup.world.playerMP("Stranger", PLAYER_X, PLAYER_Y, PLAYER_Z);
        placeInPortal(stranger, portal);
        tickPortal(portal, WormholePortalEntity.OPEN_TICKS);
        assertFalse(portal.used());
        assertEquals(0, setup.mover.playerMoves);
        assertEquals("scc.msg.wormhole_remote.private", stranger.lastMessageKey());
        assertEquals(portal.posZ, stranger.posZ);
        assertEquals(
            setup.storedBefore - portal.cost(),
            setup.fixture.controller.energy()
                .stored());

        ControllerConfig.get()
            .setWormholeRemoteShared(true);
        tickPortal(portal, WormholePortalEntity.OPEN_TICKS + 60);
        assertTrue(portal.used());
        assertEquals(1, setup.mover.playerMoves);
        assertTrue(stranger.posX < 5.0D);
        assertEquals("scc.msg.wormhole_remote.arrived", stranger.lastActionBarKey());
    }

    @Test
    void forbiddenTargetDuringEnterRetriesAndDoesNotMove() {
        Setup setup = setup(true);
        WormholePortalEntity portal = openPortal(setup);
        placeInPortal(setup.player, portal);
        ControllerConfig.get()
            .setWormholeBlockedDimensions(new int[] { 0 });
        tickPortal(portal, WormholePortalEntity.OPEN_TICKS);
        assertFalse(portal.used());
        assertEquals(0, setup.mover.playerMoves);
        assertEquals("scc.msg.wormhole.forbidden", setup.player.lastMessageKey());
        assertEquals(portal.posZ, setup.player.posZ);
        assertEquals(
            setup.storedBefore - portal.cost(),
            setup.fixture.controller.energy()
                .stored());
    }

    @Test
    void cooldownBlocksEnteringTheRiftUntilItExpires() {
        Setup setup = setup(true);
        WormholePortalEntity portal = openPortal(setup);
        placeInPortal(setup.player, portal);
        WormholeTravel.setGateCooldown(setup.player);
        tickPortal(portal, WormholePortalEntity.OPEN_TICKS);
        assertFalse(portal.used());
        assertEquals(0, setup.mover.playerMoves);
        assertEquals(portal.posZ, setup.player.posZ);
        setup.world.time += 110;
        tickPortal(portal, WormholePortalEntity.OPEN_TICKS + 20);
        assertTrue(portal.used());
        assertEquals(1, setup.mover.playerMoves);
    }

    @Test
    void protectionAndNoRoomRefuseWithoutTakingPower() {
        Setup setup = setup(true);
        WormholeProtection.guard = (player, world, x, y, z) -> false;
        assertFalse(WormholeRemote.openPortal(setup.player, 0, 2, GATE_Y, 0));
        assertEquals("scc.msg.wormhole_remote.protected", setup.player.lastMessageKey());
        assertEquals(
            setup.storedBefore,
            setup.fixture.controller.energy()
                .stored());
        assertNull(onlyPortal(setup.world));
        WormholeProtection.guard = WormholeProtection.FORGE;

        Setup walled = setup(false);
        for (int y = PLAYER_Y; y <= PLAYER_Y + 2; y++) {
            walled.world.putBlock((int) PLAYER_X, y, (int) PLAYER_Z + 1, WormholeTestWorld.STONE, 0);
        }
        assertFalse(WormholeRemote.openPortal(walled.player, 0, 2, GATE_Y, 0));
        assertEquals("scc.msg.wormhole_remote.noroom", walled.player.lastMessageKey());
        assertEquals(
            walled.storedBefore,
            walled.fixture.controller.energy()
                .stored());
    }

    @Test
    void remoteListShowsTargetsStoredPowerAndCooldown() {
        Setup setup = setup(true);
        WormholeRemote.openList(setup.player, setup.remote);
        assertEquals(WormholeMod.GUI_REMOTE, setup.player.openedGui);
        WormholeRemote.WindowData data = WormholeRemote.windowData(setup.player);
        assertNotNull(data);
        assertEquals(
            setup.fixture.controller.energy()
                .spareEnergy(Long.MAX_VALUE / 4L, true),
            data.stored());
        assertEquals(0, data.cooldown());
        assertTrue(
            data.targets()
                .size() >= 2);
        boolean hasB = false;
        for (WormholeDestination target : data.targets()) {
            if (target.isAt(0, 2, GATE_Y, 0)) {
                hasB = true;
                assertEquals(1695L, target.cost());
                assertEquals(13, target.distance());
            }
        }
        assertTrue(hasB);
        assertEquals(
            data.targets()
                .size(),
            WormholeRemote.destinationsForTest(setup.player)
                .size());

        openPortal(setup);
        WormholeRemote.WindowData cooling = WormholeRemote.windowData(setup.player);
        assertNotNull(cooling);
        assertTrue(cooling.cooldown() > 0);
        assertFalse(WormholeRemote.openPortal(setup.player, 0, 2, GATE_Y, 0));
        assertEquals("scc.msg.wormhole_remote.cooldown", setup.player.lastMessageKey());
        assertEquals(1, countPortals(setup.world));
    }

    @Test
    void unlinkedOutOfRangeAndOfflineRemotesWarnWithoutOpening() {
        Setup setup = setup(true);
        ItemStack unlinked = new ItemStack(new ItemWormholeRemote(), 1);
        setup.player.hold(unlinked);
        setup.player.messages.clear();
        setup.player.actionBars.clear();
        WormholeRemote.openList(setup.player, unlinked);
        assertEquals("scc.msg.wormhole_remote.unlinked", setup.player.lastActionBarKey());
        assertEquals(-1, setup.player.openedGui);

        setup.player.hold(setup.remote);
        setup.player.setPosition(50.5D, PLAYER_Y, 50.5D);
        setup.world.putBlock(50, 63, 50, WormholeTestWorld.STONE, 0);
        setup.player.messages.clear();
        WormholeRemote.openList(setup.player, setup.remote);
        assertEquals("scc.msg.wormhole_remote.range", setup.player.lastMessageKey());
        assertEquals(-1, setup.player.openedGui);

        setup.player.setPosition(PLAYER_X, PLAYER_Y, PLAYER_Z);
        setup.world.removeBlock(1, GATE_Y, 0);
        setup.world.resetCache();
        setup.player.messages.clear();
        assertFalse(WormholeRemote.openPortal(setup.player, 0, 2, GATE_Y, 0));
        assertEquals("scc.msg.wormhole.offline", setup.player.lastMessageKey());
        assertEquals(
            setup.storedBefore,
            setup.fixture.controller.energy()
                .stored());
        assertNull(onlyPortal(setup.world));
    }

    @Test
    void openingANewRiftClosesTheOwnersOldRiftWithoutRefund() {
        Setup setup = setup(true);
        WormholePortalEntity first = openPortal(setup);
        assertFalse(first.closing());
        long afterFirst = setup.fixture.controller.energy()
            .stored();
        ControllerConfig.get()
            .setWormholeRemoteCooldown(0);
        assertTrue(WormholeRemote.openPortal(setup.player, 0, 2, GATE_Y, 0));
        assertTrue(first.closing());
        assertEquals(WormholePortalEntity.CLOSE_TICKS, first.closeTimer());
        assertEquals(
            afterFirst - 1695L,
            setup.fixture.controller.energy()
                .stored());
        assertEquals(2, countPortals(setup.world));
        assertEquals(1, countOpenPortals(setup.world));
    }

    @Test
    void insufficientPowerForbiddenTargetAndMissingGateDoNotOpenOrCharge() {
        Setup poor = setup(true);
        poor.fixture.controller.energy()
            .consume(
                poor.fixture.controller.energy()
                    .stored() - 10_000L);
        long poorStored = poor.fixture.controller.energy()
            .stored();
        assertFalse(WormholeRemote.openPortal(poor.player, 0, 2, GATE_Y, 0));
        assertEquals("scc.msg.wormhole.nopower", poor.player.lastMessageKey());
        assertEquals(
            poorStored,
            poor.fixture.controller.energy()
                .stored());
        assertNull(onlyPortal(poor.world));

        Setup blocked = setup(true);
        ControllerConfig.get()
            .setWormholeBlockedDimensions(new int[] { -1 });
        assertFalse(WormholeRemote.openPortal(blocked.player, -1, 0, GATE_Y, 0));
        assertEquals("scc.msg.wormhole.forbidden", blocked.player.lastMessageKey());
        assertEquals(
            blocked.storedBefore,
            blocked.fixture.controller.energy()
                .stored());
        assertNull(onlyPortal(blocked.world));

        Setup ghost = setup(true);
        WormholeGates.get(ghost.world)
            .put(0, 50, GATE_Y, 0, "Ghost", "0@1," + GATE_Y + ",0");
        long beforeGhost = ghost.fixture.controller.energy()
            .stored();
        assertFalse(WormholeRemote.openPortal(ghost.player, 0, 50, GATE_Y, 0));
        assertEquals("scc.msg.wormhole.gone", ghost.player.lastMessageKey());
        assertEquals(
            beforeGhost,
            ghost.fixture.controller.energy()
                .stored());
        assertNull(onlyPortal(ghost.world));
        assertNull(
            WormholeGates.get(ghost.world)
                .entry(0, 50, GATE_Y, 0));
        assertFalse(ghost.world.chunkLoaded(3, 0));
        assertTrue(ghost.world.unloadCalls >= 1);
    }

    @Test
    void rightClickWithRemoteCallsOpenListOnlyOnTheServer() {
        Setup setup = setup(true);
        ItemWormholeRemote item = (ItemWormholeRemote) setup.remote.getItem();
        assertEquals(setup.remote, item.onItemRightClick(setup.remote, setup.world, setup.player));
        assertEquals(WormholeMod.GUI_REMOTE, setup.player.openedGui);

        WormholeTestWorld clientWorld = WormholeTestWorld.create(0);
        clientWorld.isRemote = true;
        WormholeTestWorld.PlayerMP clientPlayer = clientWorld.playerMP("Client", 0.5D, 64.0D, 0.5D);
        ItemStack clientStack = new ItemStack(new ItemWormholeRemote(), 1);
        assertEquals(clientStack, item.onItemRightClick(clientStack, clientWorld, clientPlayer));
        assertEquals(-1, clientPlayer.openedGui);
    }

    private static int countMessages(WormholeTestWorld.PlayerMP player, String key) {
        int count = 0;
        for (net.minecraft.util.IChatComponent message : player.messages) {
            if (hasKey(message, key)) {
                count++;
            }
        }
        return count;
    }

    private static int countActionBars(WormholeTestWorld.PlayerMP player, String key) {
        int count = 0;
        for (net.minecraft.util.IChatComponent message : player.actionBars) {
            if (hasKey(message, key)) {
                count++;
            }
        }
        return count;
    }

    private static boolean hasKey(net.minecraft.util.IChatComponent component, String key) {
        if (component instanceof net.minecraft.util.ChatComponentTranslation) {
            if (key.equals(((net.minecraft.util.ChatComponentTranslation) component).getKey())) {
                return true;
            }
        }
        for (Object sibling : component.getSiblings()) {
            if (sibling instanceof net.minecraft.util.IChatComponent
                && hasKey((net.minecraft.util.IChatComponent) sibling, key)) {
                return true;
            }
        }
        return false;
    }

    private static int countPortals(WormholeTestWorld world) {
        int count = 0;
        for (Object each : world.entities) {
            if (each instanceof WormholePortalEntity && !((WormholePortalEntity) each).isDead) {
                count++;
            }
        }
        return count;
    }

    private static int countOpenPortals(WormholeTestWorld world) {
        int count = 0;
        for (Object each : world.entities) {
            if (each instanceof WormholePortalEntity) {
                WormholePortalEntity portal = (WormholePortalEntity) each;
                if (!portal.isDead && !portal.closing()) {
                    count++;
                }
            }
        }
        return count;
    }
}
