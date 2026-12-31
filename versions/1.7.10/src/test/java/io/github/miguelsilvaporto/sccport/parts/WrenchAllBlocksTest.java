package io.github.miguelsilvaporto.sccport.parts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.BlockEvent;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.eventhandler.Event;
import cpw.mods.fml.common.eventhandler.EventBus;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.IEventListener;
import cpw.mods.fml.common.eventhandler.ListenerList;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.BlockStorageConnector;
import io.github.miguelsilvaporto.sccport.block.BlockStorageTerminal;
import io.github.miguelsilvaporto.sccport.block.BlockTransferCalculator;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityStorageConnector;
import io.github.miguelsilvaporto.sccport.breaking.BlockBreakingCalculator;
import io.github.miguelsilvaporto.sccport.container.PlayerItems;
import io.github.miguelsilvaporto.sccport.gear.BlockStarlight;
import io.github.miguelsilvaporto.sccport.parts.WrenchTestSupport.Scenario;
import io.github.miguelsilvaporto.sccport.parts.WrenchTestSupport.TestPlayer;
import io.github.miguelsilvaporto.sccport.processing.BlockProcessingCalculator;
import io.github.miguelsilvaporto.sccport.sky.BlockStarQuarry;
import io.github.miguelsilvaporto.sccport.sky.TileEntityStarQuarry;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPanelState;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

class WrenchAllBlocksTest {

    @BeforeAll
    static void setup() {
        WrenchTestSupport.init();
    }

    @AfterAll
    static void cleanup() {
        WrenchTestSupport.restoreStatics();
    }

    @Test
    void theTestFixtureCoversEveryConcreteBlockClassInTheMod() {
        List<String> missing = new ArrayList<String>();
        for (Class<?> type : WrenchTestSupport.concreteBlockClasses()) {
            if (!WrenchTestSupport.coveredBlockClasses()
                .contains(type)) {
                missing.add(type.getName());
            }
        }
        assertTrue(missing.isEmpty(), "WrenchAllBlocksTest must cover every concrete Block class: " + missing);
        assertTrue(
            WrenchTestSupport.allBlocks()
                .size() >= 120,
            "the mod has many registered block instances");
        Set<Class<?>> classes = new TreeSet<Class<?>>(
            (a, b) -> a.getName()
                .compareTo(b.getName()));
        classes.addAll(WrenchTestSupport.coveredBlockClasses());
        assertTrue(classes.size() >= 35, "sanity check on fixture blocks: " + classes);
    }

    @Test
    void everyBlockDismantlesWithTheSameDropsAsBreakingItByHand() {
        for (Block block : WrenchTestSupport.allBlocks()) {
            String label = WrenchTestSupport.describe(block);
            if (block instanceof BlockStarlight) {
                Scenario scenario = WrenchTestSupport.scenario(block);
                assertFalse(
                    WrenchTestSupport.useWrench(scenario, true, 0, 0.5F, 0.5F, 0.5F),
                    "unbreakable block must refuse the wrench: " + label);
                assertSame(
                    block,
                    scenario.world.getBlock(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z),
                    "unbreakable block must stay: " + label);
                assertTrue(
                    WrenchTestSupport.received(scenario.player)
                        .isEmpty(),
                    "unbreakable block must not give anything: " + label);
                continue;
            }

            Scenario wrench = WrenchTestSupport.scenario(block);
            float hitY = block instanceof BlockCable ? 0.05F : 0.5F;
            boolean acted = WrenchTestSupport.useWrench(wrench, true, 0, 0.5F, hitY, 0.5F);
            assertTrue(acted, "shift-right-click with the wrench must dismantle " + label);
            assertNotEquals(
                block,
                wrench.world.getBlock(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z),
                "block must be removed: " + label);
            assertNull(
                wrench.world.getTileEntity(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z),
                "tile entity must be removed: " + label);
            assertTrue(
                wrench.world.spawned.isEmpty(),
                "wrench puts items into the inventory, not the ground: " + label + " spawned=" + wrench.world.spawned);
            List<ItemStack> wrenchDrops = WrenchTestSupport.received(wrench.player);

            Scenario hand = WrenchTestSupport.scenario(block);
            List<ItemStack> handDrops = WrenchTestSupport.breakByHand(hand);
            assertNotEquals(
                block,
                hand.world.getBlock(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z),
                "hand break must remove block: " + label);
            assertNull(
                hand.world.getTileEntity(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z),
                "hand break must remove tile: " + label);

            Map<String, Integer> expected = WrenchTestSupport.signature(handDrops);
            Map<String, Integer> actual = WrenchTestSupport.signature(wrenchDrops);
            assertEquals(expected, actual, "wrench drops differ from hand drops for " + label);
        }
    }

    @Test
    void cablePartsAndPanelsComeOffAloneAndLeaveTheCableInPlace() {
        Block cableBlock = SccPort.cable;
        Scenario scenario = WrenchTestSupport.scenario(cableBlock);
        TileEntityCable cable = (TileEntityCable) scenario.world
            .getTileEntity(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z);
        assertNotNull(cable);
        assertNotNull(cable.getPart(2), "fixture has a connector on the north side");
        TerminalPanelState crafting = cable.getPanel(1);
        assertNotNull(crafting);
        assertNotNull(crafting.gridState());

        // Hit the north connector plate (north is side 2, z in [0, 2/16]).
        boolean connectorTaken = WrenchTestSupport.useWrench(scenario, true, 2, 0.5F, 0.5F, 0.05F);
        assertTrue(connectorTaken, "connector part must come off the cable");
        assertSame(
            cableBlock,
            scenario.world.getBlock(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z),
            "the cable block must stay when a part is removed");
        assertSame(
            cable,
            scenario.world.getTileEntity(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z),
            "cable tile must stay when a part is removed");
        assertNull(cable.getPart(2), "connector part must be gone");
        assertNotNull(cable.getPanel(1), "the crafting panel must stay");
        assertTrue(cable.getPart(3) == null && cable.getPanel(3) != null, "other parts must stay");

        // Hit the up crafting panel plate (up is side 1, y in [14/16, 1]).
        int panelItemsBefore = WrenchTestSupport.inventoryItems(scenario.player)
            .size();
        boolean panelTaken = WrenchTestSupport.useWrench(scenario, true, 1, 0.5F, 0.95F, 0.5F);
        assertTrue(panelTaken, "crafting panel must come off the cable");
        assertSame(
            cableBlock,
            scenario.world.getBlock(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z),
            "the cable must stay when a panel is removed");
        assertSame(
            cable,
            scenario.world.getTileEntity(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z),
            "cable tile must stay when a panel is removed");
        assertNull(cable.getPanel(1), "crafting panel must be gone");
        List<ItemStack> afterPanel = WrenchTestSupport.inventoryItems(scenario.player);
        assertTrue(afterPanel.size() > panelItemsBefore, "connector and panel item must be given to the player");
        Map<String, Integer> itemCounts = WrenchTestSupport.signature(afterPanel);
        boolean foundConnector = false;
        boolean foundPanel = false;
        for (String key : itemCounts.keySet()) {
            if (key.contains("storage_connector")) {
                foundConnector = true;
            }
            if (key.contains("wall_crafting_terminal")) {
                foundPanel = true;
            }
        }
        assertTrue(foundConnector, "removed connector must be an item with its settings: " + itemCounts);
        assertTrue(foundPanel, "removed crafting panel must be an item: " + itemCounts);
        int gridUnits = 0;
        for (Map.Entry<String, Integer> entry : itemCounts.entrySet()) {
            if (entry.getKey()
                .startsWith("scc_wrench_test:sample_item@")) {
                gridUnits += entry.getValue()
                    .intValue();
            }
        }
        assertEquals(3, gridUnits, "the crafting grid contents must come with the removed panel");
        for (ItemStack stack : afterPanel) {
            assertFalse(
                WrenchTestSupport.itemName(stack.getItem())
                    .contains("tile.cable"),
                "the cable itself must still be on the cable block, not in the inventory");
        }

        // Click the down arm, away from every part box: now the whole cable comes down.
        boolean cableTaken = WrenchTestSupport.useWrench(scenario, true, 0, 0.5F, 0.05F, 0.5F);
        assertTrue(cableTaken, "empty side click must dismantle the cable itself");
        assertNotEquals(
            cableBlock,
            scenario.world.getBlock(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z),
            "the cable block must be removed by a core click");
        assertNull(scenario.world.getTileEntity(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z));
    }

    @Test
    void partRemovalDropsTheConnectorWithItsSettingsOnce() {
        Scenario scenario = WrenchTestSupport.scenario(SccPort.cable);
        TileEntityCable cable = (TileEntityCable) scenario.tile;
        assertNotNull(cable);
        assertTrue(WrenchTestSupport.useWrench(scenario, true, 2, 0.5F, 0.5F, 0.05F));
        ItemStack connectorDrop = null;
        int connectorCount = 0;
        for (ItemStack stack : WrenchTestSupport.inventoryItems(scenario.player)) {
            if (WrenchTestSupport.itemName(stack.getItem())
                .contains("storage_connector")) {
                connectorDrop = stack;
                connectorCount += stack.stackSize;
            }
        }
        assertEquals(1, connectorCount, "the connector part must drop exactly once");
        assertNotNull(connectorDrop, "connector part item must be given");
        assertNotNull(connectorDrop.getTagCompound(), "connector part item must carry its settings");
        assertNull(cable.getPart(2));
    }

    @Test
    void fullInventoryDropsExactlyToTheGroundAndCreativeStillGivesDrops() {
        Scenario scenario = WrenchTestSupport.scenario(SccPort.storageConnector);
        TestPlayer player = scenario.player;
        for (int i = 0; i < player.inventory.mainInventory.length; i++) {
            player.inventory.mainInventory[i] = new ItemStack(WrenchTestSupport.SAMPLE, 64, 0);
        }
        player.inventory.currentItem = 0;
        assertTrue(WrenchTestSupport.useWrench(scenario, true, 0, 0.5F, 0.5F, 0.5F));
        assertNotEquals(
            scenario.block,
            scenario.world.getBlock(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z));
        assertTrue(player.dropped.size() == 1, "only the block drop goes to the ground: " + player.dropped);
        assertEquals(
            1,
            WrenchTestSupport.signature(player.dropped)
                .values()
                .stream()
                .mapToInt(Integer::intValue)
                .sum());
        assertTrue(
            WrenchTestSupport.itemName(
                player.dropped.get(0)
                    .getItem())
                .contains("storage_connector"));
        for (ItemStack stack : player.inventory.mainInventory) {
            assertEquals(WrenchTestSupport.SAMPLE, stack.getItem(), "inventory contents must stay untouched");
        }

        Scenario creative = WrenchTestSupport.scenario(SccPort.storageConnector);
        creative.player.capabilities.isCreativeMode = true;
        assertTrue(WrenchTestSupport.useWrench(creative, true, 0, 0.5F, 0.5F, 0.5F));
        assertNotEquals(
            creative.block,
            creative.world.getBlock(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z));
        List<ItemStack> creativeItems = WrenchTestSupport.received(creative.player);
        assertEquals(
            1,
            WrenchTestSupport.signature(creativeItems)
                .values()
                .stream()
                .mapToInt(Integer::intValue)
                .sum(),
            "creative mode must still yield the drop: " + creativeItems);

        Scenario creativeFull = WrenchTestSupport.scenario(SccPort.storageConnector);
        creativeFull.player.capabilities.isCreativeMode = true;
        for (int i = 0; i < creativeFull.player.inventory.mainInventory.length; i++) {
            creativeFull.player.inventory.mainInventory[i] = new ItemStack(WrenchTestSupport.SAMPLE, 64, 0);
        }
        assertTrue(WrenchTestSupport.useWrench(creativeFull, true, 0, 0.5F, 0.5F, 0.5F));
        List<ItemStack> creativeFullDrops = creativeFull.player.dropped;
        assertEquals(
            1,
            WrenchTestSupport.signature(creativeFullDrops)
                .values()
                .stream()
                .mapToInt(Integer::intValue)
                .sum(),
            "a full creative inventory must drop the remainder instead of losing it: " + creativeFullDrops);
        boolean foundCreativeBlockDrop = false;
        for (ItemStack stack : creativeFull.player.dropped) {
            if (WrenchTestSupport.itemName(stack.getItem())
                .contains("storage_connector")) {
                foundCreativeBlockDrop = true;
            }
        }
        assertTrue(foundCreativeBlockDrop, "full creative inventory must drop the block item");
    }

    @Test
    void partialInventoryFillsWhatFitsAndDropsOnlyTheRemainder() {
        WrenchTestSupport.WorldTest world = WrenchTestSupport.WorldTest.create();
        TestPlayer player = TestPlayer.create(world);
        for (int i = 0; i < player.inventory.mainInventory.length; i++) {
            player.inventory.mainInventory[i] = new ItemStack(WrenchTestSupport.SAMPLE, 64, 0);
        }
        player.inventory.mainInventory[0] = new ItemStack(WrenchTestSupport.SAMPLE, 63, 0);
        PlayerItems.give(player, new ItemStack(WrenchTestSupport.SAMPLE, 5, 0));
        assertEquals(64, player.inventory.mainInventory[0].stackSize, "one item fits into the partial stack");
        assertEquals(1, player.dropped.size(), "only the remainder goes to the ground");
        assertEquals(4, player.dropped.get(0).stackSize, "the full remainder is dropped");
    }

    @Test
    void itemUseFirstInterceptsServerUsesAndOnlySpinsOnTheClient() {
        Scenario server = WrenchTestSupport.scenario(SccPort.storageConnector);
        server.player.setSneaking(false);
        ItemWrench wrench = new ItemWrench();
        ItemWrench.spinTick = Long.MIN_VALUE;
        assertTrue(
            wrench.onItemUseFirst(
                new ItemStack(wrench),
                server.player,
                server.world,
                WrenchTestSupport.X,
                WrenchTestSupport.Y,
                WrenchTestSupport.Z,
                0,
                0.5F,
                0.5F,
                0.5F),
            "server useFirst must consume the right click");
        assertNotEquals(
            new ItemStack(SccPort.storageConnector).getItemDamage(),
            server.world.getBlockMetadata(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z),
            "server useFirst must turn the block");
        assertEquals(Long.MIN_VALUE, ItemWrench.spinTick, "server useFirst must not change the client spin tick");

        Scenario client = WrenchTestSupport.scenario(SccPort.calculatorController);
        client.player.setSneaking(false);
        client.world.isRemote = true;
        assertFalse(
            wrench.onItemUseFirst(
                new ItemStack(wrench),
                client.player,
                client.world,
                WrenchTestSupport.X,
                WrenchTestSupport.Y,
                WrenchTestSupport.Z,
                0,
                0.5F,
                0.5F,
                0.5F),
            "client useFirst must not consume the click, so the server packet is sent");
        assertEquals(client.world.getTotalWorldTime(), ItemWrench.spinTick, "client useFirst sets the spin tick");
        assertSame(
            SccPort.calculatorController,
            client.world.getBlock(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z));
    }

    @Test
    void cancelledBreakEventLeavesTheBlockAndInventoryUntouched() throws Exception {
        final Scenario scenario = WrenchTestSupport.scenario(SccPort.storageConnector);
        final int[] events = { 0 };
        final EntityPlayer[] actor = new EntityPlayer[1];
        final IEventListener listener = new IEventListener() {

            @Override
            public void invoke(Event raw) {
                if (!(raw instanceof BlockEvent.BreakEvent)) {
                    return;
                }
                BlockEvent.BreakEvent event = (BlockEvent.BreakEvent) raw;
                if (event.world == scenario.world && event.x == WrenchTestSupport.X
                    && event.y == WrenchTestSupport.Y
                    && event.z == WrenchTestSupport.Z) {
                    events[0]++;
                    actor[0] = event.getPlayer();
                    event.setCanceled(true);
                }
            }
        };
        java.lang.reflect.Field busIdField = EventBus.class.getDeclaredField("busID");
        busIdField.setAccessible(true);
        int busId = busIdField.getInt(MinecraftForge.EVENT_BUS);
        // Headless JVMs do not run Forge's event transformer, so Event has one shared listener list.
        java.lang.reflect.Field listenersField = Event.class.getDeclaredField("listeners");
        listenersField.setAccessible(true);
        ListenerList list = (ListenerList) listenersField.get(null);
        list.register(busId, EventPriority.NORMAL, listener);
        try {
            assertFalse(WrenchTestSupport.useWrench(scenario, true, 0, 0.5F, 0.5F, 0.5F));
        } finally {
            list.unregister(busId, listener);
        }
        assertEquals(1, events[0], "exactly one break event must be posted");
        assertSame(scenario.player, actor[0], "the real player must be in the event");
        assertSame(
            scenario.block,
            scenario.world.getBlock(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z),
            "cancelled break must keep the block");
        assertSame(
            scenario.tile,
            scenario.world.getTileEntity(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z),
            "cancelled break must keep the tile entity");
        assertTrue(
            WrenchTestSupport.received(scenario.player)
                .isEmpty(),
            "cancelled break must not give items");
        assertTrue(scenario.world.spawned.isEmpty(), "cancelled break must not spawn items");
    }

    @Test
    void wrenchLeavesForeignBlocksAlone() {
        Block foreign = new foreign.test.WrenchForeignBlock();
        Scenario scenario = WrenchTestSupport.scenario(foreign);
        assertFalse(
            WrenchTestSupport.useWrench(scenario, true, 0, 0.5F, 0.5F, 0.5F),
            "wrench must not dismantle another mod's block");
        assertSame(foreign, scenario.world.getBlock(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z));
        assertTrue(
            WrenchTestSupport.received(scenario.player)
                .isEmpty());
    }

    @Test
    void wrenchTurnsEveryBlockWithAFrontAndCyclesBackToStart() {
        for (Block block : WrenchTestSupport.allBlocks()) {
            String label = WrenchTestSupport.describe(block);
            if (!PartWrenchLogic.canTurn(block)) {
                Scenario scenario = WrenchTestSupport.scenario(block);
                int before = scenario.world
                    .getBlockMetadata(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z);
                boolean turned = PartWrenchLogic.turn(
                    scenario.world,
                    WrenchTestSupport.X,
                    WrenchTestSupport.Y,
                    WrenchTestSupport.Z,
                    scenario.player);
                assertFalse(turned, "block without a front must not turn: " + label);
                assertEquals(
                    before,
                    scenario.world.getBlockMetadata(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z),
                    "unturnable block metadata must stay: " + label);
                assertSame(
                    block,
                    scenario.world.getBlock(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z),
                    "unturnable block must stay in place: " + label);
                assertFalse(scenario.player.actionBars.isEmpty(), "unturnable block must explain itself: " + label);
                assertEquals(
                    "scc.msg.wrench.noturn",
                    WrenchTestSupport.messageKey(scenario.player.actionBars.get(scenario.player.actionBars.size() - 1)),
                    "wrong message for " + label);
                continue;
            }

            Scenario scenario = WrenchTestSupport.scenario(block);
            TileEntity tile = scenario.world
                .getTileEntity(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z);
            if (block instanceof BlockStorageConnector && tile instanceof TileEntityStorageConnector) {
                ((TileEntityStorageConnector) tile).setFacing(
                    ConnectorState.normalizeFacing(
                        scenario.world
                            .getBlockMetadata(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z)));
            }
            if (block instanceof BlockStarQuarry && tile instanceof TileEntityStarQuarry) {
                ((TileEntityStarQuarry) tile).core()
                    .setFacing(
                        scenario.world.getBlockMetadata(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z));
            }
            int start = scenario.world.getBlockMetadata(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z);
            int current = start;
            int expected = expectedCycle(block);
            for (int step = 1; step <= expected; step++) {
                boolean turned = PartWrenchLogic.turn(
                    scenario.world,
                    WrenchTestSupport.X,
                    WrenchTestSupport.Y,
                    WrenchTestSupport.Z,
                    scenario.player);
                assertTrue(turned, "turn #" + step + " must work for " + label);
                int next = scenario.world
                    .getBlockMetadata(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z);
                assertNotEquals(current, next, "each turn must change metadata for " + label + " at step " + step);
                assertSame(
                    block,
                    scenario.world.getBlock(WrenchTestSupport.X, WrenchTestSupport.Y, WrenchTestSupport.Z),
                    "turning must not remove " + label);
                current = next;
                assertFalse(scenario.player.actionBars.isEmpty());
                assertEquals(
                    "scc.msg.wrench.turned",
                    WrenchTestSupport.messageKey(scenario.player.actionBars.get(scenario.player.actionBars.size() - 1)),
                    "wrong turn message for " + label);
                if (block instanceof BlockStorageConnector && tile instanceof TileEntityStorageConnector) {
                    assertEquals(
                        current & 7,
                        ((TileEntityStorageConnector) tile).facing(),
                        "connector tile facing must follow block metadata for " + label);
                }
                if (block instanceof BlockStarQuarry && tile instanceof TileEntityStarQuarry) {
                    assertEquals(
                        PartWrenchLogic.facingOf(block, current),
                        BlockStarQuarry.facingSide(
                            ((TileEntityStarQuarry) tile).core()
                                .facing()),
                        "quarry facing must follow block metadata for " + label);
                }
            }
            assertEquals(start, current, label + " must return to its starting facing after " + expected + " turns");
        }
    }

    private static int expectedCycle(Block block) {
        if (block instanceof BlockStorageTerminal || block instanceof BlockBreakingCalculator
            || block instanceof BlockStarQuarry
            || block instanceof io.github.miguelsilvaporto.sccport.forge.BlockStarAnvil) {
            return 4;
        }
        if (block instanceof BlockInterface || block instanceof BlockRequester) {
            return 4;
        }
        return 6;
    }

    @Test
    void turnedMetadataIsBasedOnTheFrontForEveryTurnableFamily() {
        assertFalse(PartWrenchLogic.canTurn(SccPort.cable));
        assertTrue(PartWrenchLogic.canTurn(SccPort.storageConnector));
        assertFalse(PartWrenchLogic.canTurn(SccPort.calculatorController));
        assertTrue(PartWrenchLogic.canTurn(SccPort.transferCalculators[SccTier.BASIC.ordinal()]));
        assertFalse(
            PartWrenchLogic
                .canTurn(new io.github.miguelsilvaporto.sccport.crafter.BlockCalculationCrafter(SccTier.BASIC)));
    }

    @Test
    void activeBitIsPreservedWhenTurningCalculators() {
        int active = 8;
        int metal = BlockProcessingCalculator.metadata(2, true);
        int turned = PartWrenchLogic.turnedMeta(SccPort.processingCalculators[SccTier.BASIC.ordinal()], metal);
        assertTrue(turned >= 0);
        assertEquals(3, turned & 7);
        assertTrue((turned & active) != 0, "processing active bit must survive turning");

        int transfer = BlockTransferCalculator.metadata(2, true);
        int transferTurned = PartWrenchLogic.turnedMeta(SccPort.transferCalculators[SccTier.BASIC.ordinal()], transfer);
        assertEquals(3, transferTurned & 7);
        assertTrue((transferTurned & active) != 0, "transfer active bit must survive turning");

        int breaking = BlockBreakingCalculator.metadata(2, true);
        int breakingTurned = PartWrenchLogic
            .turnedMeta(io.github.miguelsilvaporto.sccport.breaking.BreakingBlocks.block(SccTier.BASIC), breaking);
        assertEquals(3, breakingTurned & 7);
        assertTrue((breakingTurned & active) != 0, "breaking active bit must survive turning");

        io.github.miguelsilvaporto.sccport.sky.BlockStarQuarry quarry = io.github.miguelsilvaporto.sccport.sky.Sky.STAR_QUARRIES[SccTier.BASIC
            .ordinal()];
        int quarryTurned = PartWrenchLogic
            .turnedMeta(quarry, 2 | io.github.miguelsilvaporto.sccport.sky.BlockStarQuarry.META_ACTIVE);
        assertEquals(3, quarryTurned & 3);
        assertTrue(
            (quarryTurned & io.github.miguelsilvaporto.sccport.sky.BlockStarQuarry.META_ACTIVE) != 0,
            "quarry active bit must survive turning");
    }
}
