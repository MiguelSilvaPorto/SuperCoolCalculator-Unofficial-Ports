package io.github.miguelsilvaporto.sccport.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.GuiHandler;
import io.github.miguelsilvaporto.sccport.NetworkEvents;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.BlockStorageConnector;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.controller.BlockCalculatorController;
import io.github.miguelsilvaporto.sccport.controller.ControllerCommandLogic;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakePlayer;
import io.github.miguelsilvaporto.sccport.security.SecurityTestSupport.FakeWorld;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.BlockCraftingTerminal;
import io.github.miguelsilvaporto.sccport.terminal.BlockMonitor;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPanelState;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

class SecuritySystemTest {

    private static final UUID OWNER = UUID.fromString("10000000-0000-0000-0000-000000000001");
    private static final UUID STRANGER = UUID.fromString("10000000-0000-0000-0000-000000000002");
    private static final UUID TRUSTED = UUID.fromString("10000000-0000-0000-0000-000000000003");
    private static final UUID OP = UUID.fromString("10000000-0000-0000-0000-000000000004");

    private ControllerConfig oldConfig;
    private FakeWorld world;
    private BlockCable cable;
    private BlockSecurityTerminal terminalBlock;
    private TileEntityCable cableTile;
    private TileEntityCalculatorController controller;
    private FakePlayer owner;
    private FakePlayer stranger;
    private FakePlayer trusted;
    private FakePlayer op;

    @BeforeEach
    void setUp() {
        oldConfig = ControllerConfig.get();
        ControllerConfig config = oldConfig.copy();
        config.setSecurity(true);
        ControllerConfig.setGlobal(config);
        world = FakeWorld.create();
        cable = new BlockCable();
        cableTile = new TileEntityCable(true);
        terminalBlock = new BlockSecurityTerminal();
        TileEntitySecurityTerminal terminalTile = new TileEntitySecurityTerminal();
        controller = new TileEntityCalculatorController();
        controller.setOwner(OWNER, "Owner");
        world.put(0, 64, 0, new BlockCalculatorController(), 0, controller);
        world.put(1, 64, 0, cable, BlockCable.META_CABLE, cableTile);
        world.put(2, 64, 0, terminalBlock, 0, terminalTile);
        owner = FakePlayer.create(world, "Owner", OWNER.toString(), false)
            .at(1.5D, 65.0D, 0.5D);
        stranger = FakePlayer.create(world, "Stranger", STRANGER.toString(), false)
            .at(1.5D, 65.0D, 0.5D);
        trusted = FakePlayer.create(world, "Trusted", TRUSTED.toString(), false)
            .at(1.5D, 65.0D, 0.5D);
        op = FakePlayer.create(world, "Operator", OP.toString(), true)
            .at(1.5D, 65.0D, 0.5D);
    }

    @AfterEach
    void tearDown() {
        ControllerConfig.setGlobal(oldConfig);
        NetworkCache.invalidate(world);
    }

    @Test
    void rightBitsParseAndShowRoundTrip() {
        assertEquals(
            Arrays.asList(
                SccSecurity.Right.TAKE,
                SccSecurity.Right.PUT,
                SccSecurity.Right.ORDER,
                SccSecurity.Right.BUILD),
            Arrays.asList(SccSecurity.Right.values()));
        assertEquals(1, SccSecurity.Right.TAKE.bit());
        assertEquals(2, SccSecurity.Right.PUT.bit());
        assertEquals(4, SccSecurity.Right.ORDER.bit());
        assertEquals(8, SccSecurity.Right.BUILD.bit());
        assertEquals(15, SccSecurity.Right.ALL);
        assertEquals(SccSecurity.Right.TAKE, SccSecurity.Right.of("take"));
        assertEquals(SccSecurity.Right.ORDER, SccSecurity.Right.of(" ORDER "));
        assertNull(SccSecurity.Right.of("nope"));
        assertEquals(15, SccSecurity.parse(null));
        assertEquals(15, SccSecurity.parse("  "));
        assertEquals(5, SccSecurity.parse("take,order"));
        assertEquals(11, SccSecurity.parse("TAKE;PUT+BUILD"));
        assertEquals(15, SccSecurity.parse("nonsense"));
        assertEquals(8, SccSecurity.parse("build"));
        assertEquals("all", SccSecurity.show(15));
        assertEquals("none", SccSecurity.show(0));
        assertEquals("take,order", SccSecurity.show(5));
        assertEquals("build", SccSecurity.show(40));
    }

    @Test
    void rightsChecksUseOwnerOperatorConfigAndControllerRules() {
        NetworkView view = NetworkCache.view(world, 1, 64, 0);
        assertNotNull(view);
        assertTrue(SccSecurity.may(owner, view, SccSecurity.Right.ORDER));
        assertFalse(SccSecurity.may(stranger, view, SccSecurity.Right.TAKE));
        assertTrue(SccSecurity.may(op, view, SccSecurity.Right.BUILD));
        assertTrue(SccSecurity.may(null, view, SccSecurity.Right.TAKE));
        assertTrue(SccSecurity.may(owner, null, SccSecurity.Right.TAKE));
        assertFalse(SccSecurity.mayId(null, view, SccSecurity.Right.TAKE));
        assertTrue(SccSecurity.mayId(OWNER, view, SccSecurity.Right.BUILD));
        assertFalse(SccSecurity.mayId(STRANGER, view, SccSecurity.Right.ORDER));
        controller.trust(TRUSTED, "Trusted", SccSecurity.Right.TAKE.bit() | SccSecurity.Right.ORDER.bit());
        assertTrue(SccSecurity.may(trusted, view, SccSecurity.Right.TAKE));
        assertTrue(SccSecurity.mayId(TRUSTED, view, SccSecurity.Right.ORDER));
        assertFalse(SccSecurity.may(trusted, view, SccSecurity.Right.PUT));
        assertTrue(SccSecurity.mayManage(owner, controller));
        assertFalse(SccSecurity.mayManage(stranger, controller));
        assertTrue(SccSecurity.mayManage(op, controller));
        assertFalse(SccSecurity.mayManage(stranger, null));

        controller.setOwner(null, "");
        assertTrue(SccSecurity.may(stranger, view, SccSecurity.Right.TAKE));
        assertTrue(SccSecurity.mayManage(stranger, controller));

        ControllerConfig off = oldConfig.copy();
        off.setSecurity(false);
        ControllerConfig.setGlobal(off);
        controller.setOwner(OWNER, "Owner");
        assertTrue(SccSecurity.may(stranger, view, SccSecurity.Right.BUILD));
        assertFalse(SccSecurity.mayManage(stranger, controller), "security off only opens actions, not management");
        assertTrue(SccSecurity.check(stranger, view, SccSecurity.Right.BUILD));
        assertTrue(stranger.messages.isEmpty());
    }

    @Test
    void reachUsesBlockCoordinatesAndLoadedChunks() {
        FakePlayer atEdge = FakePlayer.create(world, "Edge", "10000000-0000-0000-0000-000000000011", false)
            .at(12.9D, 64.9D, 0.9D);
        assertTrue(SccSecurity.inReach(atEdge, world, 0, 64, 0));
        atEdge.at(13.0D, 64.0D, 0.0D);
        assertFalse(SccSecurity.inReach(atEdge, world, 0, 64, 0));
        atEdge.at(0.5D, 65.0D, 0.5D);
        world.unload(0, 64, 0);
        assertFalse(SccSecurity.inReach(atEdge, world, 0, 64, 0));
    }

    @Test
    void checkBreakAndMayJoinHonorControllerOwnershipAndBuild() {
        TileEntity controllerTile = world.getTileEntity(0, 64, 0);
        TileEntitySecurityTerminal terminalTile = (TileEntitySecurityTerminal) world.getTileEntity(2, 64, 0);
        assertTrue(SccSecurity.checkBreak(owner, world, 0, 64, 0, controllerTile));
        assertFalse(SccSecurity.checkBreak(stranger, world, 0, 64, 0, controllerTile));
        assertTrue(stranger.actionBars.contains("scc.msg.security.controller"));
        assertFalse(SccSecurity.checkBreak(stranger, world, 2, 64, 0, terminalTile));
        assertTrue(stranger.actionBars.contains("scc.msg.security.denied"));
        assertTrue(SccSecurity.checkBreak(op, world, 0, 64, 0, controllerTile));
        assertTrue(SccSecurity.checkBreak(owner, world, 2, 64, 0, terminalTile));

        NetworkView view = NetworkCache.view(world, 0, 64, 0);
        assertNotNull(view);
        assertFalse(SccSecurity.mayJoin(stranger, view, 3, 64, 0));
        assertTrue(SccSecurity.mayJoin(owner, view, 3, 64, 0));
        assertTrue(SccSecurity.mayJoin(op, view, 3, 64, 0));
        assertTrue(
            SccSecurity.mayJoin(stranger, view, 0, 64, 0),
            "the controller itself at the placed position is skipped");
        assertFalse(SccSecurity.mayJoin(stranger, world, 2, 65, 0));
        assertTrue(SccSecurity.mayJoin(owner, world, 2, 65, 0));
        controller.trust(STRANGER, "Stranger", SccSecurity.Right.BUILD.bit());
        assertTrue(SccSecurity.mayJoin(stranger, view, 3, 64, 0));
    }

    @Test
    void controllerStoresOwnerRightsAndPersistsThemWithoutAllowingOwnerAsTrusted() {
        controller.setOwner(OWNER, "Owner");
        controller.trust(OWNER, "Owner", 15);
        assertFalse(controller.trusts(OWNER));
        assertEquals(0, controller.rightsOf(OWNER));
        controller.trust(TRUSTED, "Trusted", SccSecurity.Right.TAKE.bit() | SccSecurity.Right.ORDER.bit());
        assertTrue(controller.trusts(TRUSTED));
        assertEquals(5, controller.rightsOf(TRUSTED));
        assertEquals(5, controller.effectiveRights(TRUSTED));
        assertEquals(
            "Trusted: take,order",
            controller.trustList()
                .get(0));
        assertEquals(
            1,
            controller.trusted()
                .size());
        controller.untrust(OWNER);
        assertTrue(controller.trusts(TRUSTED));
        controller.untrust(TRUSTED);
        assertFalse(controller.trusts(TRUSTED));

        controller.trust(TRUSTED, "Trusted", SccSecurity.Right.BUILD.bit());
        net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
        controller.writeToNBT(tag);
        TileEntityCalculatorController loaded = new TileEntityCalculatorController();
        loaded.readFromNBT(tag);
        assertEquals(OWNER, loaded.owner());
        assertEquals("Owner", loaded.ownerName());
        assertTrue(loaded.trusts(TRUSTED));
        assertEquals(SccSecurity.Right.BUILD.bit(), loaded.rightsOf(TRUSTED));
        loaded.setOwner(TRUSTED, "Trusted");
        assertFalse(loaded.trusts(TRUSTED), "promoting a trusted player to owner removes the old trust row");
        assertEquals(0, loaded.rightsOf(TRUSTED));
    }

    @Test
    void securityActionAndViewMessagesValidateAndRoundTrip() {
        SecurityActionMessage refresh = SecurityActionMessage.refresh(1, 2, 3, -1);
        ByteBuf buf = Unpooled.buffer();
        refresh.toBytes(buf);
        assertEquals(20, buf.readableBytes(), "empty names must fit the wire bound");
        SecurityActionMessage decoded = new SecurityActionMessage();
        decoded.fromBytes(buf);
        assertTrue(decoded.isValid());
        assertEquals(SecurityActionMessage.REFRESH, decoded.action());
        assertEquals(-1, decoded.side());
        assertEquals("", decoded.name());

        UUID target = UUID.fromString("20000000-0000-0000-0000-000000000001");
        List<SecurityActionMessage> messages = Arrays.asList(
            SecurityActionMessage.claim(1, 2, 3, 4),
            SecurityActionMessage.add(1, 2, 3, 4, "Alex", 0),
            SecurityActionMessage.set(1, 2, 3, 4, target, 7),
            SecurityActionMessage.remove(1, 2, 3, 4, target));
        for (SecurityActionMessage original : messages) {
            ByteBuf data = Unpooled.buffer();
            original.toBytes(data);
            SecurityActionMessage copy = new SecurityActionMessage();
            copy.fromBytes(data);
            assertTrue(copy.isValid(), "action " + original.action());
            assertEquals(original.x(), copy.x());
            assertEquals(original.y(), copy.y());
            assertEquals(original.z(), copy.z());
            assertEquals(original.side(), copy.side());
            assertEquals(original.action(), copy.action());
            assertEquals(original.target(), copy.target());
            assertEquals(original.name(), copy.name());
            assertEquals(original.bits(), copy.bits());
        }

        ByteBuf shortBuffer = Unpooled.buffer();
        shortBuffer.writeInt(1);
        shortBuffer.writeInt(2);
        shortBuffer.writeInt(3);
        shortBuffer.writeByte(-1);
        shortBuffer.writeByte(0);
        shortBuffer.writeBoolean(false);
        shortBuffer.writeByte(0);
        shortBuffer.writeInt(0);
        SecurityActionMessage shortMessage = new SecurityActionMessage();
        shortMessage.fromBytes(shortBuffer.copy());
        assertTrue(shortMessage.isValid(), "a minimal wire message is valid");

        SecurityActionMessage badAction = new SecurityActionMessage(1, 2, 3, 9, 0, null, "", 0);
        ByteBuf badBuf = Unpooled.buffer();
        badAction.toBytes(badBuf);
        SecurityActionMessage badDecoded = new SecurityActionMessage();
        badDecoded.fromBytes(badBuf);
        assertFalse(badDecoded.isValid());
        SecurityActionMessage tooLong = new SecurityActionMessage(
            1,
            2,
            3,
            0,
            1,
            null,
            "123456789012345678901234567890123456789012345678901234567890123456789",
            0);
        ByteBuf longBuf = Unpooled.buffer();
        tooLong.toBytes(longBuf);
        SecurityActionMessage longDecoded = new SecurityActionMessage();
        longDecoded.fromBytes(longBuf);
        assertFalse(longDecoded.isValid());

        List<SccSecurity.Trusted> entries = new ArrayList<SccSecurity.Trusted>();
        entries.add(new SccSecurity.Trusted(UUID.randomUUID(), "Zed", 15));
        entries.add(new SccSecurity.Trusted(UUID.randomUUID(), "amy", 5));
        entries.add(new SccSecurity.Trusted(UUID.randomUUID(), "", 1));
        entries.add(new SccSecurity.Trusted(UUID.randomUUID(), "NameThatIsTooLongForView", 15));
        SecurityView view = new SecurityView(4, 5, 6, 2, true, "OwnerThatIsTooLong", entries);
        assertEquals(
            4,
            view.entries()
                .size());
        assertEquals(
            "amy",
            view.entries()
                .get(0)
                .name());
        assertEquals(
            "NameThatIsTooLon",
            view.entries()
                .get(1)
                .name());
        assertEquals(
            15,
            view.entries()
                .get(1)
                .bits());
        assertEquals(
            "Zed",
            view.entries()
                .get(2)
                .name());
        assertEquals(
            "",
            view.entries()
                .get(3)
                .name());
        assertEquals("OwnerThatIsTooLo", view.owner());
        SecurityViewMessage viewMessage = new SecurityViewMessage(view);
        ByteBuf viewBuf = Unpooled.buffer();
        viewMessage.toBytes(viewBuf);
        SecurityViewMessage viewCopy = new SecurityViewMessage();
        viewCopy.fromBytes(viewBuf);
        assertTrue(viewCopy.isValid());
        assertNotNull(viewCopy.view());
        assertEquals(
            4,
            viewCopy.view()
                .x());
        assertEquals(
            2,
            viewCopy.view()
                .side());
        assertEquals(
            "OwnerThatIsTooLo",
            viewCopy.view()
                .owner());
        assertEquals(
            4,
            viewCopy.view()
                .entries()
                .size());
        assertEquals(
            "amy",
            viewCopy.view()
                .entries()
                .get(0)
                .name());
        assertEquals(
            15,
            viewCopy.view()
                .entries()
                .get(1)
                .bits());
    }

    @Test
    void securityServerOnlyOpensForTheOwnerOrOperatorAndValidatesTheContainer() {
        assertTrue(ContainerSecurity.isTerminal(world, 2, 64, 0, -1));
        assertFalse(ContainerSecurity.isTerminal(world, 1, 64, 0, -1));
        assertTrue(SecurityServer.openTerminal(owner, world, 2, 64, 0, -1) != null);
        assertNotNull(SecurityServer.openTerminal(op, world, 2, 64, 0, -1));
        assertNull(SecurityServer.openTerminal(stranger, world, 2, 64, 0, -1));
        assertTrue(stranger.messages.contains("scc.msg.security.notowner"));

        FakePlayer far = FakePlayer.create(world, "Far", "10000000-0000-0000-0000-000000000021", false)
            .at(30.0D, 65.0D, 0.5D);
        assertNull(SecurityServer.openTerminal(far, world, 2, 64, 0, -1));
        world.unload(2, 64, 0);
        assertNull(SecurityServer.openTerminal(owner, world, 2, 64, 0, -1));
        world.unloaded.clear();
        world.remove(0, 64, 0);
        NetworkCache.invalidate(world);
        FakePlayer noController = FakePlayer.create(world, "Owner", OWNER.toString(), false)
            .at(1.5D, 65.0D, 0.5D);
        assertNull(SecurityServer.openTerminal(noController, world, 2, 64, 0, -1));
        assertTrue(noController.messages.contains("scc.msg.security.nocontroller"));

        // Cable-hosted Security Terminal panel on side 0.
        FakeWorld panelWorld = FakeWorld.create();
        TileEntityCable panelCable = new TileEntityCable(true);
        panelCable.addPanel(0, new TerminalPanelState(TerminalPanelState.KIND_SECURITY));
        panelWorld.put(1, 64, 0, cable, BlockCable.META_CABLE, panelCable);
        TileEntityCalculatorController panelController = new TileEntityCalculatorController();
        panelController.setOwner(OWNER, "Owner");
        panelWorld.put(0, 64, 0, new BlockCalculatorController(), 0, panelController);
        FakePlayer panelOwner = FakePlayer.create(panelWorld, "Owner", OWNER.toString(), false)
            .at(1.5D, 65.0D, 0.5D);
        assertTrue(ContainerSecurity.isTerminal(panelWorld, 1, 64, 0, 0));
        assertNotNull(SecurityServer.openTerminal(panelOwner, panelWorld, 1, 64, 0, 0));
        assertNull(SecurityServer.openTerminal(panelOwner, panelWorld, 1, 64, 0, 1));
    }

    @Test
    void securityActionsRejectForgedPositionsWrongRightsAndMutateOnlyTrustedRows() {
        ContainerSecurity container = SecurityServer.openTerminal(owner, world, 2, 64, 0, -1);
        assertNotNull(container);
        owner.openContainer = container;
        SecurityServer.handleAction(owner, SecurityActionMessage.add(2, 64, 0, -1, "NeverSeen", 0));
        assertTrue(owner.messages.contains("scc.msg.security.unknown"));

        controller.trust(TRUSTED, "Trusted", SccSecurity.Right.TAKE.bit());
        SecurityServer.handleAction(
            owner,
            SecurityActionMessage
                .set(2, 64, 0, -1, TRUSTED, SccSecurity.Right.PUT.bit() | SccSecurity.Right.ORDER.bit()));
        assertEquals(SccSecurity.Right.PUT.bit() | SccSecurity.Right.ORDER.bit(), controller.rightsOf(TRUSTED));
        SecurityServer.handleAction(owner, SecurityActionMessage.remove(2, 64, 0, -1, TRUSTED));
        assertFalse(controller.trusts(TRUSTED));
        assertTrue(owner.actionBars.contains("scc.msg.security.untrusted"));

        // Forged positions, sides, foreign containers and remote players do nothing.
        controller.trust(TRUSTED, "Trusted", SccSecurity.Right.TAKE.bit());
        owner.openContainer = new ContainerSecurity(owner, world, 0, 64, 0, -1, true);
        SecurityServer.handleAction(owner, SecurityActionMessage.remove(2, 64, 0, -1, TRUSTED));
        assertTrue(controller.trusts(TRUSTED));
        owner.openContainer = new ContainerSecurity(owner, world, 2, 64, 0, 0, true);
        SecurityServer.handleAction(owner, SecurityActionMessage.remove(2, 64, 0, -1, TRUSTED));
        assertTrue(controller.trusts(TRUSTED));
        owner.openContainer = null;
        SecurityServer.handleAction(owner, SecurityActionMessage.remove(2, 64, 0, -1, TRUSTED));
        assertTrue(controller.trusts(TRUSTED));
        owner.openContainer = container;
        owner.at(50.0D, 65.0D, 0.5D);
        SecurityServer.handleAction(owner, SecurityActionMessage.remove(2, 64, 0, -1, TRUSTED));
        assertTrue(controller.trusts(TRUSTED));
        owner.at(1.5D, 65.0D, 0.5D);

        // A stranger can not mutate even with a forged matching container.
        stranger.openContainer = new ContainerSecurity(stranger, world, 2, 64, 0, -1, true);
        SecurityServer.handleAction(stranger, SecurityActionMessage.remove(2, 64, 0, -1, TRUSTED));
        assertTrue(controller.trusts(TRUSTED));
        assertTrue(stranger.messages.contains("scc.msg.security.notowner"));
    }

    @Test
    void claimGivesAnUnownedNetworkToTheFirstPlayerButNeverStealsOwnership() {
        FakeWorld fresh = FakeWorld.create();
        TileEntityCalculatorController openController = new TileEntityCalculatorController();
        fresh.put(0, 64, 0, new BlockCalculatorController(), 0, openController);
        fresh.put(1, 64, 0, cable, BlockCable.META_CABLE, new TileEntityCable(true));
        fresh.put(2, 64, 0, terminalBlock, 0, new TileEntitySecurityTerminal());
        FakePlayer first = FakePlayer.create(fresh, "First", STRANGER.toString(), false)
            .at(1.5D, 65.0D, 0.5D);
        FakePlayer second = FakePlayer.create(fresh, "Second", TRUSTED.toString(), false)
            .at(1.5D, 65.0D, 0.5D);
        ContainerSecurity container = SecurityServer.openTerminal(first, fresh, 2, 64, 0, -1);
        assertNotNull(container);
        first.openContainer = container;
        SecurityServer.handleAction(first, SecurityActionMessage.claim(2, 64, 0, -1));
        assertEquals(STRANGER, openController.owner());
        assertTrue(first.actionBars.contains("scc.msg.security.claimed"));

        // Even with the old container a second player cannot claim over an existing owner.
        second.openContainer = container;
        SecurityServer.handleAction(second, SecurityActionMessage.claim(2, 64, 0, -1));
        assertEquals(STRANGER, openController.owner());
    }

    @Test
    void guiHandlerAndConfigExposeSecurityToOwnersAndOperatorsOnly() {
        GuiHandler handler = new GuiHandler();
        assertNotNull(handler.getServerGuiElement(SccPort.GUI_SECURITY, owner, world, 2, 64, 0));
        assertNull(handler.getServerGuiElement(SccPort.GUI_SECURITY, stranger, world, 2, 64, 0));
        assertNotNull(handler.getServerGuiElement(SccPort.GUI_SECURITY, op, world, 2, 64, 0));
        assertNull(handler.getServerGuiElement(SccPort.GUI_SECURITY, owner, world, 1, 64, 0));

        cableTile.addPanel(4, new TerminalPanelState(TerminalPanelState.KIND_SECURITY));
        assertNotNull(handler.getServerGuiElement(SccPort.GUI_SECURITY_BASE + 4, owner, world, 1, 64, 0));
        assertNull(handler.getServerGuiElement(SccPort.GUI_SECURITY_BASE + 4, stranger, world, 1, 64, 0));
        assertNull(handler.getServerGuiElement(SccPort.GUI_SECURITY_BASE + 3, owner, world, 1, 64, 0));

        ControllerConfig defaults = new ControllerConfig();
        assertFalse(defaults.security(), "security defaults off");
        defaults.setSecurity(true);
        assertTrue(defaults.security());
        assertTrue(
            defaults.copy()
                .security());
        Properties saved = new Properties();
        defaults.save(saved);
        ControllerConfig loaded = ControllerConfig.load(saved);
        assertTrue(loaded.security());
        assertTrue(loaded.apply("security", "off"));
        assertFalse(loaded.security());
        assertTrue(
            loaded.show("security")
                .contains("off"));
        assertTrue(ControllerCommandLogic.isSetting("security"));
        assertTrue(
            ControllerCommandLogic.handle(loaded, new String[] { "security", "on" }, true)
                .ok());
        assertTrue(loaded.security());
        assertFalse(
            ControllerCommandLogic.handle(loaded, new String[] { "security", "off" }, false)
                .ok());
    }

    @Test
    void networkEventsCheckTakeAndBuildRightsOnTheServer() {
        BlockCraftingTerminal crafting = new BlockCraftingTerminal();
        BlockStorageConnector connector = new BlockStorageConnector();
        BlockMonitor monitor = new BlockMonitor(io.github.miguelsilvaporto.sccport.terminal.MonitorKind.CALCULATOR);
        world.put(3, 64, 0, crafting, 0);
        world.put(4, 64, 0, connector, 0);
        world.put(5, 64, 0, monitor, 0);
        world.put(6, 64, 0, terminalBlock, 0);
        NetworkEvents events = new NetworkEvents();
        PlayerInteractEvent strangerCrafting = new PlayerInteractEvent(
            stranger,
            PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK,
            3,
            64,
            0,
            1,
            world);
        events.onRightClick(strangerCrafting);
        assertTrue(strangerCrafting.isCanceled(), "a stranger may not open a crafting terminal without TAKE");
        assertTrue(stranger.actionBars.contains("scc.msg.security.denied"));
        assertFalse(rightClick(events, owner, 3, 64, 0).isCanceled(), "the owner may open a crafting terminal");
        assertTrue(rightClick(events, stranger, 4, 64, 0).isCanceled(), "a connector needs BUILD");
        assertFalse(rightClick(events, owner, 4, 64, 0).isCanceled());
        assertTrue(rightClick(events, stranger, 5, 64, 0).isCanceled(), "a monitor needs TAKE");
        assertFalse(rightClick(events, owner, 5, 64, 0).isCanceled());
        assertFalse(
            rightClick(events, stranger, 6, 64, 0).isCanceled(),
            "the Security Terminal validates its own window");
        controller.trust(STRANGER, "Stranger", SccSecurity.Right.TAKE.bit());
        assertFalse(rightClick(events, stranger, 3, 64, 0).isCanceled(), "TAKE opens the terminal");
        assertTrue(rightClick(events, stranger, 4, 64, 0).isCanceled(), "TAKE is not BUILD");
        controller.trust(STRANGER, "Stranger", SccSecurity.Right.BUILD.bit());
        assertFalse(rightClick(events, stranger, 4, 64, 0).isCanceled(), "BUILD opens the connector");
    }

    @Test
    void controllerActionsRequireBuildAndStandingRulesNeedOrder() {
        assertFalse(controller.handleAction(stranger, "watch"));
        assertTrue(stranger.actionBars.contains("scc.msg.security.denied"));
        assertTrue(controller.handleAction(owner, "watch"));
        controller.trust(STRANGER, "Stranger", SccSecurity.Right.TAKE.bit());
        assertFalse(controller.handleAction(stranger, "watch"));
        controller.trust(STRANGER, "Stranger", SccSecurity.Right.BUILD.bit());
        assertTrue(controller.handleAction(stranger, "watch"));
        assertTrue(controller.handleAction(stranger, "unwatch"));
    }

    private static PlayerInteractEvent rightClick(NetworkEvents events, FakePlayer player, int x, int y, int z) {
        PlayerInteractEvent event = new PlayerInteractEvent(
            player,
            PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK,
            x,
            y,
            z,
            1,
            player.worldObj);
        events.onRightClick(event);
        return event;
    }

    @Test
    void securityPanelStateAndBlockMetadataStayConsistent() {
        TerminalPanelState security = new TerminalPanelState(TerminalPanelState.KIND_SECURITY);
        assertTrue(security.security());
        assertFalse(security.monitor());
        assertFalse(security.crafting());
        net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
        security.writeToNBT(tag, true);
        TerminalPanelState read = TerminalPanelState.readFromNBT(tag, true);
        assertNotNull(read);
        assertTrue(read.security());
        assertEquals(TerminalPanelState.KIND_SECURITY, read.kind());

        assertFalse(terminalBlock.isOpaqueCube());
        assertEquals(0, terminalBlock.getLightOpacity());
        assertEquals(0, BlockIds.renderType(terminalBlock));
        assertTrue(BlockIds.isNetworkBlock(terminalBlock));
    }

    private static final class BlockIds {

        private BlockIds() {}

        static int renderType(Block block) {
            return block.getRenderType();
        }

        static boolean isNetworkBlock(Block block) {
            return io.github.miguelsilvaporto.sccport.block.NetworkBlocks.isNetworkBlock(block);
        }
    }
}
