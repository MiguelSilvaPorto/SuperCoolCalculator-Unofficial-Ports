/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Rights and network discovery of the Wormhole Gate and Remote in the joined tree.
 */
package io.github.miguelsilvaporto.sccport.wormhole;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;

/** Opening a gate window and using a remote ask for BUILD like every other third-version window. */
class FourthVersionWormholeTest extends WormholeTestBase {

    private static final UUID OWNER = UUID.fromString("91000000-0000-0000-0000-000000000001");

    private static ControllerConfig secureConfig() {
        ControllerConfig config = new ControllerConfig();
        config.setControllerCapacity(100_000);
        config.setControllerTransfer(100_000);
        config.setSecurity(true);
        ControllerConfig.setGlobal(config);
        return config;
    }

    @Test
    void gateWindowAsksForBuildBeforeOpening() {
        secureConfig();
        WormholeTestWorld world = WormholeTestWorld.create(0);
        Fixture fixture = networkFixture(world, 100_000);
        fixture.controller.setOwner(OWNER, "Owner");
        NetworkCache.clear();
        fixture.gateA.refresh();
        WormholeTestWorld.PlayerMP stranger = world.playerMP("Stranger", 0.5D, GATE_Y + 2, 0.5D);
        assertTrue(
            WormholeTestWorld.GATE.onBlockActivated(world, 0, GATE_Y, 0, stranger, 1, 0.5F, 0.5F, 0.5F),
            "the click is consumed");
        assertTrue(stranger.messages.size() > 0, "a refused gate window must tell the player");
        assertEquals("scc.msg.security.denied", stranger.lastMessageKey());
        assertEquals(-1, stranger.openedGui, "a refused gate window must not open");

        fixture.controller.trust(stranger.id, "Stranger", SccSecurity.Right.BUILD.bit());
        stranger.messages.clear();
        assertTrue(
            WormholeTestWorld.GATE.onBlockActivated(world, 0, GATE_Y, 0, stranger, 1, 0.5F, 0.5F, 0.5F));
        assertEquals(WormholeMod.GUI_GATE, stranger.openedGui);
        assertFalse(stranger.messages.contains("scc.msg.security.denied"));
    }

    @Test
    void wormholeChatSendsTheNumberInsteadOfEnglishGrouping() {
        smallControllerConfig();
        WormholeTestWorld world = WormholeTestWorld.create(0);
        networkFixture(world, 100_000);
        WormholeTestWorld.PlayerMP player = world.playerMP("Traveler", 0.5D, GATE_Y + 1, 0.5D);
        FakeMover mover = new FakeMover();
        WormholeTravel.mover = mover;
        assertTrue(WormholeTravel.jump(player, 0, 0, GATE_Y, 0, 0, 2, GATE_Y, 0));
        Object cost = null;
        for (net.minecraft.util.IChatComponent message : player.messages) {
            if (message instanceof net.minecraft.util.ChatComponentTranslation
                && "scc.msg.wormhole.jumped".equals(((net.minecraft.util.ChatComponentTranslation) message).getKey())) {
                Object[] args = ((net.minecraft.util.ChatComponentTranslation) message).getFormatArgs();
                cost = args.length > 1 ? args[1] : null;
            }
        }
        assertTrue(cost != null, "no jump message");
        String text = String.valueOf(cost);
        assertFalse(text.contains("1,020"), "the server baked English grouping into the chat: " + text);
        assertTrue(text.contains("1020"), "the raw cost number must travel to the client: " + text);
    }

    @Test
    void remoteWindowAsksForBuildBeforeOpening() {
        secureConfig();
        WormholeTestWorld world = WormholeTestWorld.create(0);
        Fixture fixture = networkFixture(world, 100_000);
        fixture.controller.setOwner(OWNER, "Owner");
        WormholeTestWorld.PlayerMP stranger = world.playerMP("Stranger", 0.5D, GATE_Y + 1, 0.5D);
        net.minecraft.item.ItemStack remote = new net.minecraft.item.ItemStack(WormholeMod.wormholeRemote == null
            ? new ItemWormholeRemote()
            : WormholeMod.wormholeRemote, 1);
        io.github.miguelsilvaporto.sccport.wireless.WirelessLink.write(remote, 0, GATE_Y, 0, 0);
        stranger.hold(remote);
        NetworkCache.clear();
        fixture.gateA.refresh();
        WormholeRemote.openList(stranger, remote);
        assertEquals(-1, stranger.openedGui);
        assertEquals("scc.msg.security.denied", stranger.lastMessageKey());
        fixture.controller.trust(stranger.id, "Stranger", SccSecurity.Right.BUILD.bit());
        stranger.messages.clear();
        WormholeRemote.openList(stranger, remote);
        assertEquals(WormholeMod.GUI_REMOTE, stranger.openedGui);
        assertNull(stranger.lastMessageKey());
    }
}
