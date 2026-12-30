package io.github.miguelsilvaporto.sccport.wormhole;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.ControllerCommandLogic;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

class WormholeGateAndStoreTest extends WormholeTestBase {

    @Test
    void gateRefreshSetsActiveMetadataRegistryAndLabel() {
        smallControllerConfig();
        WormholeTestWorld world = WormholeTestWorld.create(0);
        Fixture fixture = networkFixture(world, 100_000);
        assertEquals(GATE_Y, fixture.gateA.yCoord);
        assertTrue(BlockWormholeGate.active(world.getBlockMetadata(0, GATE_Y, 0)));
        assertTrue(BlockWormholeGate.active(world.getBlockMetadata(2, GATE_Y, 0)));
        assertEquals(7, WormholeTestWorld.GATE.getLightValue(world, 0, GATE_Y, 0));
        assertEquals(0, WormholeTestWorld.GATE.getLightValue());
        WormholeGates gates = WormholeGates.get(world);
        assertNotNull(gates);
        assertNotNull(gates.entry(0, 0, GATE_Y, 0));
        assertEquals(
            "0@1," + GATE_Y + ",0",
            gates.entry(0, 0, GATE_Y, 0)
                .network());
        assertNotNull(gates.entry(0, 2, GATE_Y, 0));
        assertEquals(
            "0@1," + GATE_Y + ",0",
            gates.entry(0, 2, GATE_Y, 0)
                .network());

        fixture.gateB.setLabel("  Base Gate  ");
        assertEquals("Base Gate", fixture.gateB.label());
        assertEquals(
            "Base Gate",
            gates.entry(0, 2, GATE_Y, 0)
                .label());
        fixture.gateB.setLabel(null);
        assertEquals("", fixture.gateB.label());

        world.removeBlock(1, GATE_Y, 0);
        NetworkCache.clear();
        fixture.gateA.refresh();
        assertFalse(BlockWormholeGate.active(world.getBlockMetadata(0, GATE_Y, 0)));
        assertEquals(0, WormholeTestWorld.GATE.getLightValue(world, 0, GATE_Y, 0));
        assertNotNull(gates.entry(0, 0, GATE_Y, 0), "unloaded/offline gates stay listed");
        assertEquals(
            "",
            gates.entry(0, 0, GATE_Y, 0)
                .network());
    }

    @Test
    void pulseDrivesRedstoneFifteenThenFallsBackAfterTwentyTicks() {
        smallControllerConfig();
        WormholeTestWorld world = WormholeTestWorld.create(0);
        Fixture fixture = networkFixture(world, 100_000);
        assertEquals(0, WormholeTestWorld.GATE.isProvidingWeakPower(world, 0, GATE_Y, 0, 1));
        assertEquals(0, WormholeTestWorld.GATE.isProvidingStrongPower(world, 0, GATE_Y, 0, 1));
        fixture.gateA.pulse();
        assertTrue(fixture.gateA.pulsing());
        assertEquals(15, WormholeTestWorld.GATE.isProvidingWeakPower(world, 0, GATE_Y, 0, 1));
        assertEquals(15, WormholeTestWorld.GATE.isProvidingStrongPower(world, 0, GATE_Y, 0, 1));
        world.time += 19;
        fixture.gateA.updateEntity();
        assertEquals(15, WormholeTestWorld.GATE.isProvidingWeakPower(world, 0, GATE_Y, 0, 1));
        world.time += 1;
        fixture.gateA.updateEntity();
        assertFalse(fixture.gateA.pulsing());
        assertEquals(0, WormholeTestWorld.GATE.isProvidingWeakPower(world, 0, GATE_Y, 0, 1));
        assertEquals(0, WormholeTestWorld.GATE.isProvidingStrongPower(world, 0, GATE_Y, 0, 1));
    }

    @Test
    void gateTileNbtRoundTripsColourLabelLastTargetAndFacade() {
        TileEntityWormholeGate gate = new TileEntityWormholeGate();
        gate.setPortalColor(6);
        gate.setLabel("Far Side");
        gate.rememberTarget(-1, 123, 64, -456);
        NBTTagCompound tag = new NBTTagCompound();
        gate.writeToNBT(tag);
        assertEquals("Far Side", tag.getString("SccLabel"));
        assertEquals(6, tag.getInteger("SccPortalColor"));
        assertEquals(-1, tag.getInteger("SccLastDim"));

        TileEntityWormholeGate loaded = new TileEntityWormholeGate();
        loaded.readFromNBT(tag);
        assertEquals(6, loaded.portalColor());
        assertEquals("Far Side", loaded.label());
        assertTrue(loaded.hasLastTarget());
        assertEquals(-1, loaded.lastDimension());
        assertEquals(123, loaded.lastX());
        assertEquals(64, loaded.lastY());
        assertEquals(-456, loaded.lastZ());
        assertTrue(loaded.lastTargetAt(-1, 123, 64, -456));

        tag.setInteger("SccPortalColor", 999);
        loaded.readFromNBT(tag);
        assertEquals(0, loaded.portalColor());

        NBTTagCompound sync = new NBTTagCompound();
        loaded.setPreviewEnabled(false);
        loaded.writeSync(sync);
        TileEntityWormholeGate synced = new TileEntityWormholeGate();
        synced.readSync(sync);
        assertEquals(0, synced.portalColor());
        assertFalse(synced.previewEnabled());
        assertFalse(synced.hasLastTarget());
    }

    @Test
    void gateItemKeepsItsCustomNameOnPlacementPickAndDrops() {
        smallControllerConfig();
        WormholeTestWorld world = WormholeTestWorld.create(0);
        world.putGate(0, GATE_Y, 0, 0);
        ItemStack named = new ItemStack(new ItemWormholeGate(WormholeTestWorld.GATE), 1);
        named.setStackDisplayName("Home Gate");
        WormholeTestWorld.GATE.onBlockPlacedBy(world, 0, GATE_Y, 0, null, named);
        assertEquals(
            "Home Gate",
            world.gate(0, GATE_Y, 0)
                .label());

        ItemStack picked = WormholeTestWorld.GATE.getPickBlock(
            new MovingObjectPosition(0, GATE_Y, 0, 1, Vec3.createVectorHelper(0, 1, 0)),
            world,
            0,
            GATE_Y,
            0,
            null);
        assertNotNull(picked);
        assertTrue(picked.hasDisplayName());
        assertEquals("Home Gate", displayName(picked));

        List<ItemStack> drops = WormholeTestWorld.GATE.getDrops(world, 0, GATE_Y, 0, 0, 0);
        for (ItemStack stack : drops) {
            if (stack != null && stack.getItem() == net.minecraft.item.Item.getItemFromBlock(WormholeTestWorld.GATE)) {
                assertTrue(stack.hasDisplayName());
                assertEquals("Home Gate", displayName(stack));
            }
        }
    }

    private static String displayName(ItemStack stack) {
        return stack.getTagCompound() == null ? ""
            : stack.getTagCompound()
                .getCompoundTag("display")
                .getString("Name");
    }

    @Test
    void blockActivationOpensTheGateWindowOnTheServer() {
        smallControllerConfig();
        WormholeTestWorld world = WormholeTestWorld.create(0);
        Fixture fixture = networkFixture(world, 100_000);
        WormholeTestWorld.PlayerMP player = world.playerMP("User", 0.5D, GATE_Y + 2, 0.5D);
        assertTrue(WormholeTestWorld.GATE.onBlockActivated(world, 0, GATE_Y, 0, player, 1, 0.5F, 0.5F, 0.5F));
        assertEquals(WormholeMod.GUI_GATE, player.openedGui);
        assertEquals(0, player.openedX);
        assertEquals(GATE_Y, player.openedY);
        assertEquals(0, player.openedZ);
        assertNull(player.lastMessageKey());

        player.sneaking = true;
        player.openedGui = -1;
        assertFalse(WormholeTestWorld.GATE.onBlockActivated(world, 0, GATE_Y, 0, player, 1, 0.5F, 0.5F, 0.5F));
        assertEquals(-1, player.openedGui);

        player.sneaking = false;
        world.removeBlock(1, GATE_Y, 0);
        NetworkCache.clear();
        player.openedGui = -1;
        assertTrue(WormholeTestWorld.GATE.onBlockActivated(world, 0, GATE_Y, 0, player, 1, 0.5F, 0.5F, 0.5F));
        assertEquals(WormholeMod.GUI_GATE, player.openedGui);
        assertEquals("scc.msg.wormhole.offline", player.lastMessageKey());
        assertFalse(fixture.gateA.pulsing());
    }

    @Test
    void holdingABlockOrTheRemoteItemDoesNotOpenTheGateWindow() {
        smallControllerConfig();
        WormholeTestWorld world = WormholeTestWorld.create(0);
        Fixture fixture = networkFixture(world, 100_000);
        WormholeTestWorld.PlayerMP player = world.playerMP("Holder", 0.5D, GATE_Y + 2, 0.5D);
        net.minecraft.block.Block block = new WormholeTestWorld.TestBlock(
            net.minecraft.block.material.Material.rock,
            false,
            "stone");
        player.hold(new ItemStack(new net.minecraft.item.ItemBlock(block), 1));
        assertFalse(WormholeTestWorld.GATE.onBlockActivated(world, 0, GATE_Y, 0, player, 1, 0.5F, 0.5F, 0.5F));
        assertEquals(-1, player.openedGui);
        player.hold(new ItemStack(new ItemWormholeRemote(), 1));
        assertFalse(WormholeTestWorld.GATE.onBlockActivated(world, 0, GATE_Y, 0, player, 1, 0.5F, 0.5F, 0.5F));
        assertEquals(-1, player.openedGui);
        assertFalse(fixture.gateA.isInvalid());
    }

    @Test
    void breakBlockRemovesTheGateFromTheSavedList() {
        smallControllerConfig();
        WormholeTestWorld world = WormholeTestWorld.create(0);
        Fixture fixture = networkFixture(world, 100_000);
        WormholeGates gates = WormholeGates.get(world);
        assertTrue(gates.entry(0, 2, GATE_Y, 0) != null);
        WormholeTestWorld.GATE.breakBlock(world, 2, GATE_Y, 0, WormholeTestWorld.GATE, 1);
        assertNull(gates.entry(0, 2, GATE_Y, 0));
        assertNotNull(gates.entry(0, 0, GATE_Y, 0));
        assertEquals(
            1,
            gates.ofNetwork("0@1," + GATE_Y + ",0")
                .size());
        assertFalse(fixture.gateB.hasLastTarget());
    }

    @Test
    void storeKeepsNegativeCoordinatesAndRoundTripsThroughNbt() {
        WormholeGateStore store = new WormholeGateStore();
        assertTrue(store.put(-1, -1234567, 64, 7654321, "Nether Gate", "0@1,64,0"));
        assertFalse(store.put(-1, -1234567, 64, 7654321, "Nether Gate", "0@1,64,0"));
        assertTrue(store.put(-1, -1234567, 64, 7654321, "Renamed", "0@1,64,0"));
        assertTrue(store.put(7, 10, 20, 30, "Spatial", "net"));
        assertEquals(2, store.size());
        assertEquals(
            1,
            store.ofNetwork("0@1,64,0")
                .size());
        assertEquals(
            "Renamed",
            store.entry(-1, -1234567, 64, 7654321)
                .label());

        NBTTagCompound tag = store.toNBT(store);
        WormholeGateStore loaded = WormholeGateStore.fromNBT(tag);
        assertEquals(2, loaded.size());
        assertTrue(
            loaded.entry(-1, -1234567, 64, 7654321)
                .isAt(-1, -1234567, 64, 7654321));
        assertEquals(
            "Renamed",
            loaded.entry(-1, -1234567, 64, 7654321)
                .label());
        assertEquals(
            "net",
            loaded.entry(7, 10, 20, 30)
                .network());
        assertTrue(store.remove(-1, -1234567, 64, 7654321));
        assertFalse(store.remove(-1, -1234567, 64, 7654321));
        store.clear();
        assertEquals(0, store.size());

        WormholeGateStore corrupt = WormholeGateStore.fromNBT(new NBTTagCompound());
        assertEquals(0, corrupt.size());
        assertEquals(
            0,
            WormholeGateStore.fromNBT(null)
                .size());
    }

    @Test
    void gateStoreCapsEntriesAndNetworkKeys() {
        WormholeGateStore store = new WormholeGateStore();
        String longKey = new String(new char[WormholeGateStore.MAX_NETWORK_KEY + 50]).replace('\0', 'x');
        store.put(0, 1, 2, 3, "L", longKey);
        assertEquals(
            WormholeGateStore.MAX_NETWORK_KEY,
            store.entry(0, 1, 2, 3)
                .network()
                .length());
        for (int i = 0; i < WormholeGateStore.MAX_GATES + 25; i++) {
            store.put(0, i, 64, 0, "G" + i, "n");
        }
        assertEquals(WormholeGateStore.MAX_GATES, store.size());
        assertNull(store.entry(0, WormholeGateStore.MAX_GATES + 20, 64, 0));
        assertNotNull(store.entry(0, WormholeGateStore.MAX_GATES - 2, 64, 0));
    }

    @Test
    void windowMessageRoundTripsAndRejectsOversizedPayloads() {
        List<WormholeDestination> targets = new ArrayList<WormholeDestination>();
        targets.add(new WormholeDestination(0, 1, 64, 2, "One", 1020L, 2));
        targets.add(new WormholeDestination(-1, -10, 70, 20, "Nether", 50000L, -1));
        WormholeWindowMessage message = new WormholeWindowMessage(7, false, 10, 64, -5, "Gate", 123456L, 40, targets);
        ByteBuf buf = Unpooled.buffer();
        message.toBytes(buf);
        WormholeWindowMessage decoded = new WormholeWindowMessage();
        decoded.fromBytes(buf);
        assertTrue(decoded.isValid());
        assertEquals(7, decoded.windowId());
        assertFalse(decoded.remote());
        assertEquals(10, decoded.x());
        assertEquals(64, decoded.y());
        assertEquals(-5, decoded.z());
        assertEquals("Gate", decoded.label());
        assertEquals(123456L, decoded.stored());
        assertEquals(40, decoded.cooldown());
        assertEquals(
            2,
            decoded.targets()
                .size());
        assertEquals(
            -1,
            decoded.targets()
                .get(1)
                .dimension());
        assertEquals(
            50000L,
            decoded.targets()
                .get(1)
                .cost());
        assertEquals(
            "Nether",
            decoded.targets()
                .get(1)
                .label());

        List<WormholeDestination> many = new ArrayList<WormholeDestination>();
        for (int i = 0; i < WormholeWindowMessage.MAX_DESTINATIONS + 50; i++) {
            many.add(new WormholeDestination(0, i, 64, 0, "G", 1000L, 1));
        }
        StringBuilder hugeBuilder = new StringBuilder();
        for (int i = 0; i < WormholeWindowMessage.MAX_LABEL_BYTES + 40; i++) {
            hugeBuilder.append('\u00e9');
        }
        String huge = hugeBuilder.toString();
        WormholeWindowMessage limited = new WormholeWindowMessage(
            1,
            true,
            0,
            0,
            0,
            huge,
            Long.MAX_VALUE,
            Integer.MAX_VALUE,
            many);
        ByteBuf out = Unpooled.buffer();
        limited.toBytes(out);
        assertTrue(out.readableBytes() <= 32765, "payload must stay inside the 1.7.10 custom payload limit");
        WormholeWindowMessage readBack = new WormholeWindowMessage();
        readBack.fromBytes(out);
        assertTrue(readBack.isValid());
        assertEquals(
            WormholeWindowMessage.MAX_DESTINATIONS,
            readBack.targets()
                .size());
        assertTrue(
            readBack.label()
                .getBytes(StandardCharsets.UTF_8).length <= WormholeWindowMessage.MAX_LABEL_BYTES);

        ByteBuf badCount = Unpooled.buffer();
        badCount.writeInt(1);
        badCount.writeBoolean(false);
        badCount.writeInt(0);
        badCount.writeInt(0);
        badCount.writeInt(0);
        badCount.writeLong(0L);
        badCount.writeInt(0);
        badCount.writeInt(0);
        badCount.writeInt(WormholeWindowMessage.MAX_DESTINATIONS + 1);
        WormholeWindowMessage rejected = new WormholeWindowMessage();
        rejected.fromBytes(badCount);
        assertFalse(rejected.isValid());

        ByteBuf truncated = Unpooled.buffer();
        truncated.writeInt(1);
        WormholeWindowMessage truncatedMessage = new WormholeWindowMessage();
        truncatedMessage.fromBytes(truncated);
        assertFalse(truncatedMessage.isValid());
    }

    @Test
    void recipesMatchTheOriginalPatternsAndCounts() {
        List<io.github.miguelsilvaporto.sccport.forge.ForgeCrafting.Definition> definitions = WormholeRecipes
            .definitions(WormholeRecipes.GameItems.dummy());
        assertEquals(2, definitions.size());
        io.github.miguelsilvaporto.sccport.forge.ForgeCrafting.Definition gate = definitions.get(0);
        assertEquals("wormhole_gate", gate.id());
        assertEquals(Arrays.asList("EME", "CAC", "CDC"), gate.pattern());
        assertEquals(1, gate.outputCount());
        assertEquals(
            5,
            gate.key()
                .size());
        assertEquals(2, countSymbol(gate, 'E'));
        assertEquals(1, countSymbol(gate, 'M'));
        assertEquals(4, countSymbol(gate, 'C'));
        assertEquals(1, countSymbol(gate, 'A'));
        assertEquals(1, countSymbol(gate, 'D'));

        io.github.miguelsilvaporto.sccport.forge.ForgeCrafting.Definition remote = definitions.get(1);
        assertEquals("wormhole_remote", remote.id());
        assertEquals(Arrays.asList("MDM", "ETE", "CGC"), remote.pattern());
        assertEquals(1, remote.outputCount());
        assertEquals(
            6,
            remote.key()
                .size());
        assertEquals(2, countSymbol(remote, 'M'));
        assertEquals(1, countSymbol(remote, 'D'));
        assertEquals(2, countSymbol(remote, 'E'));
        assertEquals(1, countSymbol(remote, 'T'));
        assertEquals(2, countSymbol(remote, 'C'));
        assertEquals(1, countSymbol(remote, 'G'));
    }

    private static int countSymbol(io.github.miguelsilvaporto.sccport.forge.ForgeCrafting.Definition definition,
        char symbol) {
        int count = 0;
        for (String row : definition.pattern()) {
            for (int i = 0; i < row.length(); i++) {
                if (row.charAt(i) == symbol) {
                    count++;
                }
            }
        }
        return count;
    }

    @Test
    void coloursMatchTheOriginalHuesAndStayStableForClassic() {
        assertEquals(10, WormholeColors.COUNT);
        assertEquals("classic", WormholeColors.NAMES[0]);
        assertEquals("white", WormholeColors.NAMES[9]);
        assertEquals(0, WormholeColors.clamp(-1));
        assertEquals(9, WormholeColors.clamp(9));
        assertEquals(0, WormholeColors.clamp(10));
        assertEquals(5209087, WormholeColors.swatch(0));
        assertEquals(4156415, WormholeColors.shift(4156415, 228.0F, 0));
        assertEquals(0xFFFFFF, WormholeColors.shift(0xFFFFFF, 228.0F, 9));
        assertEquals(0x808080, WormholeColors.shift(0x808080, 270.0F, 7));
        assertEquals(4156415, WormholeColors.shift(4156415, 228.0F, 0));
        assertNotNull(Integer.toHexString(WormholeColors.swatch(1)));
    }

    @Test
    void commandsExposeAndValidateEveryWormholeSetting() {
        ControllerConfig config = new ControllerConfig();
        List<String> names = Arrays.asList(ControllerCommandLogic.names());
        assertTrue(
            names.containsAll(
                Arrays.asList(
                    "wormholeBase",
                    "wormholePerBlock",
                    "wormholeDimension",
                    "wormholeCooldown",
                    "wormholeLeashed",
                    "wormholeRemoteCost",
                    "wormholeRemoteCooldown",
                    "wormholeRemoteOpen",
                    "wormholeRemoteShared",
                    "wormholePreview",
                    "wormholeBlockedDimensions")));

        ControllerCommandLogic.Result changed = ControllerCommandLogic
            .handle(config, new String[] { "wormholeBase", "2500" }, true);
        assertTrue(changed.handled());
        assertTrue(changed.ok());
        assertEquals(2500, config.wormholeBase());
        assertEquals("2500", ControllerCommandLogic.value(config, "wormholeBase"));

        ControllerCommandLogic.Result invalid = ControllerCommandLogic
            .handle(config, new String[] { "wormholeBase", "-1" }, true);
        assertTrue(invalid.handled());
        assertFalse(invalid.ok());
        assertEquals("scc.cmd.controller.invalid", invalid.key());
        assertEquals(2500, config.wormholeBase());

        ControllerCommandLogic.Result dims = ControllerCommandLogic
            .handle(config, new String[] { "wormholeBlockedDimensions", "-28, 7" }, true);
        assertTrue(dims.ok(), dims.message());
        assertTrue(config.wormholeDimensionBlocked(-28));
        assertTrue(config.wormholeDimensionBlocked(7));
        assertFalse(config.wormholeDimensionBlocked(-29));
        assertEquals("-28,7", ControllerCommandLogic.value(config, "wormholeBlockedDimensions"));

        ControllerCommandLogic.Result badDims = ControllerCommandLogic
            .handle(config, new String[] { "wormholeBlockedDimensions", "not-a-dim" }, true);
        assertFalse(badDims.ok());
        assertEquals("scc.cmd.controller.invalid", badDims.key());

        ControllerCommandLogic.Result bool = ControllerCommandLogic
            .handle(config, new String[] { "wormholeLeashed", "off" }, true);
        assertTrue(bool.ok());
        assertFalse(config.wormholeLeashed());
        ControllerCommandLogic.Result status = ControllerCommandLogic
            .handle(config, new String[] { "wormholeLeashed", "status" }, true);
        assertTrue(status.ok());
        assertTrue(
            status.message()
                .contains("wormholeLeashed = off"),
            status.message());

        ControllerCommandLogic.Result denied = ControllerCommandLogic
            .handle(config, new String[] { "wormholePreview", "off" }, false);
        assertFalse(denied.ok());
        assertEquals("scc.cmd.controller.nopermission", denied.key());
        assertTrue(config.wormholePreview());

        assertTrue(ControllerCommandLogic.isSetting("wormholeBlockedDimensions"));
        assertEquals("comma-separated ids", ControllerCommandLogic.range("wormholeBlockedDimensions"));
    }
}
