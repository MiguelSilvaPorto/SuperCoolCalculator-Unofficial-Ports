package io.github.miguelsilvaporto.sccport.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.wireless.WirelessItems;
import io.github.miguelsilvaporto.sccport.wireless.WirelessLink;
import io.github.miguelsilvaporto.sccport.wireless.WirelessRange;
import io.github.miguelsilvaporto.sccport.wireless.WirelessTerminalItem;

class WirelessStateTest {

    static {
        TerminalTestSupport.ensureTileMappings();
    }

    @Test
    void antennaSavesAndRestoresItsRangeState() {
        TileEntityNetworkAntenna antenna = new TileEntityNetworkAntenna();
        antenna.rangeState()
            .addRangeUpgrade();
        antenna.rangeState()
            .addRangeUpgrade();
        antenna.rangeState()
            .addInfiniteUpgrade();
        NBTTagCompound tag = new NBTTagCompound();
        antenna.writeToNBT(tag);
        TileEntityNetworkAntenna loaded = new TileEntityNetworkAntenna();
        loaded.readFromNBT(tag);
        assertEquals(
            2,
            loaded.rangeState()
                .rangeUpgrades());
        assertTrue(
            loaded.rangeState()
                .infinite());
        assertFalse(
            loaded.rangeState()
                .dimensional());
        assertEquals(32 + 64, loaded.range());
        assertEquals(200 + 4000, loaded.powerCostHundredths());
        assertFalse(loaded.canUpdate());
    }

    @Test
    void transmitterSavesRangeAndReceiverListAndReachesWithinItsRange() {
        TileEntityWirelessTransmitter transmitter = new TileEntityWirelessTransmitter();
        transmitter.xCoord = 100;
        transmitter.yCoord = 64;
        transmitter.zCoord = -20;
        assertTrue(transmitter.addRangeUpgrade());
        assertTrue(transmitter.addDimensionalUpgrade());
        assertTrue(transmitter.rememberReceiver(0, 5, 60, 7));
        assertTrue(transmitter.rememberReceiver(-2, 6, 60, 8));
        assertEquals(
            2,
            transmitter.knownReceivers()
                .size());
        assertTrue(transmitter.reaches(0, 5.5D, 60.5D, 7.5D));
        assertTrue(transmitter.reaches(-2, 9999.5D, 0.5D, -9999.5D), "dimensional upgrade reaches all");

        NBTTagCompound tag = new NBTTagCompound();
        transmitter.writeToNBT(tag);
        TileEntityWirelessTransmitter loaded = new TileEntityWirelessTransmitter();
        loaded.readFromNBT(tag);
        assertEquals(100, loaded.xCoord);
        assertEquals(64, loaded.yCoord);
        assertEquals(-20, loaded.zCoord);
        assertEquals(1, loaded.rangeUpgrades());
        assertTrue(loaded.dimensional());
        assertEquals(
            2,
            loaded.knownReceivers()
                .size());
        assertTrue(
            loaded.knownReceivers()
                .contains(new WirelessLink(5, 60, 7, 0)));
        assertTrue(
            loaded.knownReceivers()
                .contains(new WirelessLink(6, 60, 8, -2)));

        assertTrue(transmitter.takeDimensionalUpgrade());
        assertFalse(transmitter.reaches(-2, 0.5D, 0.5D, 0.5D));
        assertTrue(transmitter.reaches(0, 100.5D + 64D, 64.5D, -19.5D));
        assertFalse(transmitter.reaches(0, 100.5D + 64.1D, 64.5D, -19.5D));
    }

    @Test
    void receiverSavesItsLinkAndOnlyResolvesTheTransmitterWithoutChunkLoads() {
        TileEntityWirelessReceiver receiver = new TileEntityWirelessReceiver();
        assertFalse(receiver.linked());
        assertNull(receiver.link());
        receiver.link(12, 70, -4, 3);
        assertTrue(receiver.linked());
        NBTTagCompound tag = new NBTTagCompound();
        receiver.writeToNBT(tag);
        assertEquals(3, tag.getInteger("scc_link_dim"));
        TileEntityWirelessReceiver loaded = new TileEntityWirelessReceiver();
        loaded.readFromNBT(tag);
        assertTrue(loaded.linked());
        assertEquals(new WirelessLink(12, 70, -4, 3), loaded.link());
        loaded.unlink();
        assertFalse(loaded.linked());
        assertNull(loaded.transmitter(null));

        ItemStack item = new ItemStack(new Item(), 1, 0);
        WirelessLink.writeReceiver(item, 1, 2, 3, 0);
        loaded.copyLinkFromItem(item);
        assertEquals(new WirelessLink(1, 2, 3, 0), loaded.link());

        ItemStack empty = new ItemStack(new Item(), 1, 0);
        loaded.copyLinkFromItem(empty);
        assertEquals(new WirelessLink(1, 2, 3, 0), loaded.link(), "unlinked item leaves old link");
    }

    @Test
    void wirelessTerminalItemsKnowTheirKind() {
        assertFalse(
            WirelessItems.WIRELESS_TERMINAL instanceof WirelessTerminalItem
                && ((WirelessTerminalItem) WirelessItems.WIRELESS_TERMINAL).crafting());
        assertTrue(WirelessItems.WIRELESS_CRAFTING_TERMINAL instanceof WirelessTerminalItem);
        assertTrue(((WirelessTerminalItem) WirelessItems.WIRELESS_CRAFTING_TERMINAL).crafting());
        assertEquals("item.wireless_terminal", WirelessItems.WIRELESS_TERMINAL.getUnlocalizedName());
        assertEquals("item.wireless_crafting_terminal", WirelessItems.WIRELESS_CRAFTING_TERMINAL.getUnlocalizedName());
        assertEquals(1, WirelessItems.WIRELESS_TERMINAL.getItemStackLimit());
        assertEquals(1, WirelessItems.WIRELESS_CRAFTING_TERMINAL.getItemStackLimit());
    }

    @Test
    void nbtListOfKnownReceiversIgnoresMalformedEntries() {
        TileEntityWirelessTransmitter transmitter = new TileEntityWirelessTransmitter();
        NBTTagCompound tag = new NBTTagCompound();
        NBTTagList list = new NBTTagList();
        NBTTagCompound good = new NBTTagCompound();
        good.setLong("pos", WirelessLink.packPosition(4, 5, 6));
        good.setInteger("dim", 7);
        list.appendTag(good);
        NBTTagCompound bad = new NBTTagCompound();
        bad.setString("pos", "not a long");
        list.appendTag(bad);
        tag.setTag("known", list);
        transmitter.readFromNBT(tag);
        assertEquals(
            1,
            transmitter.knownReceivers()
                .size());
        assertEquals(
            new WirelessLink(4, 5, 6, 7),
            transmitter.knownReceivers()
                .get(0));
    }

    @Test
    void newBlocksAreNetworkNodesAndUseExpectedNames() {
        BlockCraftingTerminal crafting = new BlockCraftingTerminal();
        BlockTerminalPanel wall = new BlockTerminalPanel(false);
        BlockTerminalPanel wallCrafting = new BlockTerminalPanel(true);
        BlockNetworkAntenna antenna = new BlockNetworkAntenna();
        BlockWirelessTransmitter transmitter = new BlockWirelessTransmitter();
        BlockWirelessReceiver receiver = new BlockWirelessReceiver();
        assertTrue(io.github.miguelsilvaporto.sccport.block.NetworkBlocks.isNetworkBlock(crafting));
        assertTrue(io.github.miguelsilvaporto.sccport.block.NetworkBlocks.isNetworkBlock(wall));
        assertTrue(io.github.miguelsilvaporto.sccport.block.NetworkBlocks.isNetworkBlock(wallCrafting));
        assertTrue(io.github.miguelsilvaporto.sccport.block.NetworkBlocks.isNetworkBlock(antenna));
        assertTrue(io.github.miguelsilvaporto.sccport.block.NetworkBlocks.isNetworkBlock(transmitter));
        assertTrue(io.github.miguelsilvaporto.sccport.block.NetworkBlocks.isNetworkBlock(receiver));
        assertFalse(io.github.miguelsilvaporto.sccport.block.NetworkBlocks.isNetworkBlock(null));
        assertEquals("tile.crafting_terminal", crafting.getUnlocalizedName());
        assertFalse(wall.crafting());
        assertTrue(wallCrafting.crafting());
        assertNotNull(antenna.createNewTileEntity(null, 0));
        assertNotNull(transmitter.createNewTileEntity(null, 0));
        assertNotNull(receiver.createNewTileEntity(null, 0));
        assertTrue(receiver.createNewTileEntity(null, 1) instanceof TileEntityWirelessReceiver);
        assertTrue(new WirelessRange().range() == 32);
    }
}
