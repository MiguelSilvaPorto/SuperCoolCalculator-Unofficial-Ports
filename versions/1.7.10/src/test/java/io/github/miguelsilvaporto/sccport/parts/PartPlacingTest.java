package io.github.miguelsilvaporto.sccport.parts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.BlockStorageConnector;
import io.github.miguelsilvaporto.sccport.block.ItemCable;
import io.github.miguelsilvaporto.sccport.block.ItemStorageConnector;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;

/** Connector first, everything else after it into the same block, and never with the sneak key. */
class PartPlacingTest {

    private static final int X = WrenchTestSupport.X;
    private static final int Y = WrenchTestSupport.Y;
    private static final int Z = WrenchTestSupport.Z;
    private static final int UP = 1;
    private static final int NORTH = 2;
    private static final int SOUTH = 3;
    private static final int WEST = 4;

    @BeforeAll
    static void init() {
        WrenchTestSupport.init();
    }

    @AfterAll
    static void restore() {
        WrenchTestSupport.restoreStatics();
    }

    private final WrenchTestSupport.WorldTest world = WrenchTestSupport.WorldTest.create();
    private final WrenchTestSupport.TestPlayer player = WrenchTestSupport.TestPlayer.create(world);
    private final ItemStorageConnector connectorItem = new ItemStorageConnector(SccPort.storageConnector);
    private final ItemCable cableItem = new ItemCable(SccPort.cable);

    private ItemStack hold(net.minecraft.item.Item item) {
        ItemStack stack = new ItemStack(item, 10, 0);
        player.inventory.mainInventory[player.inventory.currentItem] = stack;
        return stack;
    }

    /** What the game does with a click: first the block, then the item in the hand. */
    private void click(ItemStack held, int x, int y, int z, int side) {
        assertFalse(
            world.getBlock(x, y, z)
                .onBlockActivated(world, x, y, z, player, side, 0.5F, 0.5F, 0.5F),
            "no window opens with a part in the hand");
        assertTrue(
            held.getItem()
                .onItemUse(held, player, world, x, y, z, side, 0.5F, 0.5F, 0.5F));
    }

    /** A chest stands north of the place; the connector goes onto its south side. */
    private ItemStack connectorOnChest() {
        ItemStack held = hold(connectorItem);
        world.putBlock(X, Y, Z - 1, SccPort.calculatorController, 0, null);
        assertTrue(connectorItem.onItemUse(held, player, world, X, Y, Z - 1, SOUTH, 0.5F, 0.5F, 0.5F));
        assertTrue(world.getBlock(X, Y, Z) instanceof BlockStorageConnector);
        assertEquals(
            NORTH,
            BlockStorageConnector.connectorAt(world, X, Y, Z)
                .facing());
        return held;
    }

    @Test
    void aConnectorAloneHasNoCableAndTheCableGoesIntoItsBlock() {
        connectorOnChest();
        ItemStack cables = hold(cableItem);
        click(cables, X, Y, Z, UP);
        assertTrue(world.getBlock(X, Y, Z) instanceof BlockCable);
        TileEntityCable tile = BlockCable.cableAt(world, X, Y, Z);
        assertTrue(tile.hasCable());
        assertNotNull(tile.getPart(NORTH));
        assertEquals(9, cables.stackSize);
    }

    @Test
    void moreConnectorsGoIntoTheSameBlock() {
        ItemStack held = connectorOnChest();
        click(held, X, Y, Z, WEST);
        click(held, X, Y, Z, UP);
        TileEntityCable tile = BlockCable.cableAt(world, X, Y, Z);
        assertNotNull(tile.getPart(NORTH));
        assertNotNull(tile.getPart(WEST));
        assertNotNull(tile.getPart(UP));
        assertFalse(tile.hasCable(), "nobody placed a cable");
        assertEquals(7, held.stackSize);
        ItemStack cables = hold(cableItem);
        click(cables, X, Y, Z, WEST);
        assertTrue(tile.hasCable());
        assertEquals(9, cables.stackSize);
    }

    @Test
    void aCableClickedOntoTheNeighbourAlsoJoinsTheConnector() {
        connectorOnChest();
        ItemStack cables = hold(cableItem);
        assertTrue(cableItem.onItemUse(cables, player, world, X, Y, Z - 1, SOUTH, 0.5F, 0.5F, 0.5F));
        assertTrue(
            BlockCable.cableAt(world, X, Y, Z)
                .hasCable());
    }

    @Test
    void theGameLetsTheClickThroughEvenWithNoRoomBeside() {
        connectorOnChest();
        world.putBlock(X, Y + 1, Z, SccPort.calculatorController, 0, null);
        assertTrue(NetworkBlocks.takesPart(world, X, Y, Z, UP));
        assertTrue(NetworkBlocks.takesPart(world, X, Y, Z - 1, SOUTH));
        assertFalse(NetworkBlocks.takesPart(world, X + 5, Y, Z, UP));
    }

    @Test
    void aPanelGoesIntoTheBlockOfTheConnectorButNotOverItsPlate() {
        connectorOnChest();
        ItemStorageConnector.makeRoom(player, world, X, Y, Z, NORTH);
        assertTrue(world.getBlock(X, Y, Z) instanceof BlockStorageConnector);
        ItemStorageConnector.makeRoom(player, world, X, Y, Z, UP);
        TileEntityCable tile = BlockCable.cableAt(world, X, Y, Z);
        assertNotNull(tile.getPart(NORTH));
        assertNull(tile.getPart(UP));
        assertFalse(tile.hasCable());
    }
}
