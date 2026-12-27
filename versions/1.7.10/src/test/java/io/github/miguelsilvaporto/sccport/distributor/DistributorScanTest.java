package io.github.miguelsilvaporto.sccport.distributor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.controller.EnergyPolicy;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.TierItems;

class DistributorScanTest {

    static final Block TEST_BLOCK = foreign.test.DistributorTestBlocks.STONE;

    public static final class TileEntityMachine extends TileEntity {

        int energy;
        final int capacity = 1000;

        public int receiveEnergy(ForgeDirection side, int amount, boolean simulate) {
            int accepted = Math.min(Math.max(0, amount), Math.max(0, capacity - energy));
            if (!simulate) {
                energy += accepted;
            }
            return accepted;
        }

        public int extractEnergy(ForgeDirection side, int amount, boolean simulate) {
            int taken = Math.min(Math.max(0, amount), energy);
            if (!simulate) {
                energy -= taken;
            }
            return taken;
        }

        public int getEnergyStored(ForgeDirection side) {
            return energy;
        }

        public int getMaxEnergyStored(ForgeDirection side) {
            return capacity;
        }
    }

    public static final class TileEntityEnergyCell extends TileEntity {

        int energy;
        final int capacity = 5000;

        public int receiveEnergy(ForgeDirection side, int amount, boolean simulate) {
            int accepted = Math.min(Math.max(0, amount), Math.max(0, capacity - energy));
            if (!simulate) {
                energy += accepted;
            }
            return accepted;
        }

        public int extractEnergy(ForgeDirection side, int amount, boolean simulate) {
            int taken = Math.min(Math.max(0, amount), energy);
            if (!simulate) {
                energy -= taken;
            }
            return taken;
        }

        public int getEnergyStored(ForgeDirection side) {
            return energy;
        }

        public int getMaxEnergyStored(ForgeDirection side) {
            return capacity;
        }
    }

    public static final class TileEntityNoEnergy extends TileEntity {
    }

    @AfterEach
    void resetRules() {
        DistributorConfig.resetForTests();
    }

    private static DistributorRow rowAt(TileEntityStellarDistributor tile, int x, int y, int z) {
        for (DistributorRow row : tile.shown()) {
            if (row.x == x && row.y == y && row.z == z) {
                return row;
            }
        }
        return null;
    }

    private static int countStatus(TileEntityStellarDistributor tile, int status) {
        int count = 0;
        for (DistributorRow row : tile.shown()) {
            if (row.status == status) {
                count++;
            }
        }
        return count;
    }

    @Test
    void areaScanSortsNearestAppliesLimitAndSyncsRowsAndReasonsToClients() {
        DistributorTestWorld world = DistributorTestWorld.create();
        TileEntityStellarDistributor tile = new TileEntityStellarDistributor(SccTier.BASIC);
        world.putTile(0, 64, 0, DistributorBlocks.block(SccTier.BASIC), 0, tile);
        tile.setInventorySlotContents(0, new ItemStack(TierItems.RANGE_UPGRADE, 1));
        world.putTile(
            1,
            64,
            0,
            DistributorBlocks.block(SccTier.RED_DWARF),
            0,
            new TileEntityStellarDistributor(SccTier.RED_DWARF));
        world.putTile(2, 64, 0, TEST_BLOCK, 0, new TileEntityNoEnergy());
        world.putTile(3, 64, 0, TEST_BLOCK, 0, new TileEntityMachine());
        world.putTile(4, 64, 0, TEST_BLOCK, 0, new TileEntityEnergyCell());
        world.putTile(5, 64, 0, TEST_BLOCK, 0, new TileEntityMachine());
        tile.toggleExcluded(new DistributorPos(0, 5, 64, 0));
        world.putTile(20, 64, 0, TEST_BLOCK, 0, new TileEntityMachine());
        for (int i = 0; i < 17; i++) {
            world.putTile(8, 64 + i, 0, TEST_BLOCK, 0, new TileEntityMachine());
        }
        tile.updateEntity();
        assertEquals(DistributorRow.STATE_NO_MODULE, tile.state());
        assertEquals(16, tile.feTargets());
        assertTrue(tile.overLimit());
        assertEquals(16, countStatus(tile, DistributorRow.ST_SUPPLIED), "basic tier supplies 16 nearest machines");
        assertEquals(1, countStatus(tile, DistributorRow.ST_BATTERY), "energy cell is skipped as a battery");
        assertEquals(3, countStatus(tile, DistributorRow.ST_LIMIT), "the three furthest machines are over limit");
        assertEquals(1, countStatus(tile, DistributorRow.ST_EXCLUDED), "the excluded block stays listed");
        assertEquals(0, countStatus(tile, DistributorRow.ST_OWN), "own blocks are not listed in area mode");
        assertEquals(
            0,
            countStatus(tile, DistributorRow.ST_NO_FE),
            "blocks with no energy capability are not listed in area mode");
        assertEquals(
            21,
            tile.shown()
                .size());
        assertEquals(560, tile.powerCost(), "4 FE/t + 0.1 FE/t per supplied (16) block");

        DistributorRow near = rowAt(tile, 3, 64, 0);
        assertNotNull(near);
        assertEquals(DistributorRow.ST_SUPPLIED, near.status);
        assertEquals(0, near.loss);
        assertEquals(-1, near.linkIndex);
        assertFalse(near.linkedRow);
        assertTrue(near.canToggleExclude());
        assertFalse(near.canUnlink());
        assertEquals(new DistributorPos(0, 3, 64, 0).check(), near.check);

        DistributorRow battery = rowAt(tile, 4, 64, 0);
        assertNotNull(battery);
        assertEquals(DistributorRow.ST_BATTERY, battery.status);
        assertTrue(
            battery.reason.toLowerCase()
                .contains("battery"),
            battery.reason);

        DistributorRow excluded = rowAt(tile, 5, 64, 0);
        assertNotNull(excluded);
        assertEquals(DistributorRow.ST_EXCLUDED, excluded.status);
        assertTrue(excluded.canToggleExclude());
        assertTrue(
            excluded.reason.toLowerCase()
                .contains("excluded"),
            excluded.reason);

        DistributorRow furthest = rowAt(tile, 20, 64, 0);
        assertNotNull(furthest);
        assertEquals(DistributorRow.ST_LIMIT, furthest.status);
        assertEquals(1, furthest.loss, "20 blocks: one 16 block step beyond the free 16 gives 1%");

        // The tile packet carries settings, counts and rows to a client-side copy.
        S35PacketUpdateTileEntity packet = tile.getDescriptionPacket();
        assertNotNull(packet);
        DistributorTestWorld clientWorld = DistributorTestWorld.create();
        clientWorld.isRemote = true;
        TileEntityStellarDistributor client = new TileEntityStellarDistributor(SccTier.BASIC);
        clientWorld.putTile(0, 64, 0, DistributorBlocks.block(SccTier.BASIC), 0, client);
        client.setWorldObj(clientWorld);
        client.onDataPacket(null, packet);
        assertEquals(32, client.range(), "range comes from the module stack synced on the server");
        assertEquals(16, client.feTargets());
        assertTrue(client.overLimit());
        assertEquals(
            21,
            client.shown()
                .size());
        assertEquals(DistributorRow.STATE_NO_MODULE, client.state());
        assertEquals(560, client.powerCost());
        assertEquals(1, client.excludedCount());
        assertEquals(DistributorRow.ST_BATTERY, rowAt(client, 4, 64, 0).status);
        assertEquals(DistributorRow.ST_LIMIT, rowAt(client, 20, 64, 0).status);

        // Bring the excluded block back: it is near enough to become a target again.
        int excludedIndex = tile.shown()
            .indexOf(excluded);
        assertTrue(tile.toggleExcludedRow(excludedIndex, excluded.check));
        assertFalse(tile.isExcluded(new DistributorPos(0, 5, 64, 0)));
        assertFalse(tile.toggleExcludedRow(999, 0));
        tile.updateEntity();
        assertEquals(0, countStatus(tile, DistributorRow.ST_EXCLUDED));
        DistributorRow returned = rowAt(tile, 5, 64, 0);
        assertNotNull(returned);
        assertEquals(DistributorRow.ST_SUPPLIED, returned.status);
        assertEquals(0, tile.excludedCount());
        assertFalse(tile.toggleExcludedRow(0, 0xFFFF), "stale row check is refused");
    }

    @Test
    void distanceLossRunsFromFreeBlocksToInfiniteRange() {
        DistributorTestWorld world = DistributorTestWorld.create();
        TileEntityStellarDistributor tile = new TileEntityStellarDistributor(SccTier.RED_DWARF);
        world.putTile(0, 64, 0, DistributorBlocks.block(SccTier.RED_DWARF), 0, tile);
        tile.setInventorySlotContents(0, new ItemStack(TierItems.INFINITE_RANGE_UPGRADE, 1));
        int[] xs = { 15, 16, 17, 33, 300 };
        int[] expected = { 0, 0, 1, 2, 15 };
        for (int x : xs) {
            world.putTile(x, 64, 0, TEST_BLOCK, 0, new TileEntityMachine());
        }
        tile.updateEntity();
        for (int i = 0; i < xs.length; i++) {
            DistributorRow row = rowAt(tile, xs[i], 64, 0);
            assertNotNull(row, "x=" + xs[i]);
            assertEquals(DistributorRow.ST_SUPPLIED, row.status, "x=" + xs[i]);
            assertEquals(expected[i], row.loss, "loss at x=" + xs[i]);
        }
    }

    @Test
    void linkedModeListsEveryLinkedBlockWithItsReasonAndUnlinkCheck() {
        DistributorTestWorld world = DistributorTestWorld.create();
        TileEntityStellarDistributor tile = new TileEntityStellarDistributor(SccTier.BASIC);
        world.putTile(0, 64, 0, DistributorBlocks.block(SccTier.BASIC), 0, tile);
        tile.setInventorySlotContents(0, new ItemStack(TierItems.RANGE_UPGRADE, 1));
        world.putTile(
            1,
            64,
            0,
            DistributorBlocks.block(SccTier.BASIC),
            0,
            new TileEntityStellarDistributor(SccTier.BASIC));
        world.putTile(2, 64, 0, TEST_BLOCK, 0, new TileEntityNoEnergy());
        world.putTile(3, 64, 0, TEST_BLOCK, 0, new TileEntityMachine());
        world.putTile(4, 64, 0, TEST_BLOCK, 0, new TileEntityEnergyCell());
        DistributorPos own = new DistributorPos(0, 1, 64, 0);
        DistributorPos noEnergy = new DistributorPos(0, 2, 64, 0);
        DistributorPos machine = new DistributorPos(0, 3, 64, 0);
        DistributorPos battery = new DistributorPos(0, 4, 64, 0);
        DistributorPos unloaded = new DistributorPos(0, 24, 64, 0);
        DistributorPos outOfRange = new DistributorPos(0, 40, 64, 0);
        tile.setLinkedMode(true);
        assertTrue(tile.addLink(own));
        assertTrue(tile.addLink(noEnergy));
        assertTrue(tile.addLink(machine));
        assertTrue(tile.addLink(battery));
        assertTrue(tile.addLink(unloaded));
        assertTrue(tile.addLink(outOfRange));
        assertEquals(6, tile.linkCount());
        tile.updateEntity();
        assertEquals(2, tile.feTargets(), "machine and linked battery are supplied");
        assertEquals(
            6,
            tile.shown()
                .size());
        for (DistributorRow row : tile.shown()) {
            assertTrue(row.linkedRow);
            assertTrue(row.canUnlink(), "every linked row has its x button");
        }
        assertEquals(DistributorRow.ST_OWN, rowAt(tile, own.x, own.y, own.z).status);
        assertEquals(DistributorRow.ST_NO_FE, rowAt(tile, noEnergy.x, noEnergy.y, noEnergy.z).status);
        DistributorRow machineRow = rowAt(tile, machine.x, machine.y, machine.z);
        assertEquals(DistributorRow.ST_SUPPLIED, machineRow.status);
        assertEquals(2, machineRow.linkIndex);
        DistributorRow batteryRow = rowAt(tile, battery.x, battery.y, battery.z);
        assertEquals(DistributorRow.ST_SUPPLIED, batteryRow.status, "a linked battery is a consumer, never drained");
        assertEquals(3, batteryRow.linkIndex);
        assertFalse(
            batteryRow.reason.toLowerCase()
                .contains("kept out"));
        assertEquals(DistributorRow.ST_UNLOADED, rowAt(tile, unloaded.x, unloaded.y, unloaded.z).status);
        assertEquals(DistributorRow.ST_RANGE, rowAt(tile, outOfRange.x, 64, 0).status);

        assertTrue(tile.unlinkIndex(2, machine.check()));
        assertEquals(5, tile.linkCount());
        assertFalse(tile.hasLink(machine));
        assertFalse(tile.unlinkIndex(2, machine.check()), "index no longer points at machine");
        assertFalse(tile.unlinkIndex(999, 0));
        assertFalse(tile.unlinkIndex(-1, 0));
        assertTrue(tile.unlinkIndex(0, own.check()));
        assertEquals(4, tile.linkCount());

        // Range upgrades change whether a linked block is out of range.
        DistributorPos far = new DistributorPos(0, 63, 64, 0);
        tile.setInventorySlotContents(0, new ItemStack(TierItems.RANGE_UPGRADE, 2));
        assertTrue(tile.inRange(far));
        assertFalse(tile.inRange(new DistributorPos(0, 65, 64, 0)));
        assertFalse(tile.inRange(new DistributorPos(1, 0, 64, 0)));
        tile.setInventorySlotContents(0, new ItemStack(TierItems.INFINITE_RANGE_UPGRADE, 1));
        assertTrue(tile.inRange(far));
        assertFalse(tile.inRange(new DistributorPos(1, 0, 64, 0)));
        tile.setInventorySlotContents(0, new ItemStack(TierItems.DIMENSIONAL_UPGRADE, 1));
        assertTrue(tile.inRange(far));
        assertTrue(tile.inRange(new DistributorPos(1, 0, 64, 0)));
        assertTrue(tile.inRange(new DistributorPos(-7, 1000, 64, -1000)));
    }

    @Test
    void blockAndModRulesCycleFromTheWindowAndNeverWinsEvenForLinkedTargets() {
        DistributorTestWorld world = DistributorTestWorld.create();
        TileEntityStellarDistributor tile = new TileEntityStellarDistributor(SccTier.BASIC);
        world.putTile(0, 64, 0, DistributorBlocks.block(SccTier.BASIC), 0, tile);
        world.putTile(3, 64, 0, TEST_BLOCK, 0, new TileEntityMachine());
        world.putTile(4, 64, 0, TEST_BLOCK, 0, new TileEntityEnergyCell());
        tile.updateEntity();
        DistributorRow machineRow = rowAt(tile, 3, 64, 0);
        assertNotNull(machineRow);
        int index = tile.shown()
            .indexOf(machineRow);
        assertEquals("always machine", tile.cycleBlockRuleForRow(index, machineRow.check));
        assertEquals("always battery", tile.cycleBlockRuleForRow(index, machineRow.check));
        tile.updateEntity();
        assertEquals(DistributorRow.ST_BATTERY, rowAt(tile, 3, 64, 0).status);
        assertEquals(0, tile.feTargets());
        assertEquals("never", tile.cycleBlockRuleForRow(index, machineRow.check));
        tile.updateEntity();
        assertEquals(DistributorRow.ST_IGNORED, rowAt(tile, 3, 64, 0).status);
        assertTrue(
            rowAt(tile, 3, 64, 0).reason.toLowerCase()
                .contains("player chose never"));
        assertEquals(DistributorRow.ST_IGNORED, rowAt(tile, 4, 64, 0).status);
        assertEquals("auto", tile.cycleBlockRuleForRow(index, machineRow.check));
        tile.updateEntity();
        assertEquals(DistributorRow.ST_SUPPLIED, rowAt(tile, 3, 64, 0).status);
        assertEquals(1, tile.feTargets());
        assertEquals(DistributorRow.ST_BATTERY, rowAt(tile, 4, 64, 0).status);

        assertNull(tile.cycleBlockRuleForRow(index, 0xFFFF));
        assertNull(tile.cycleBlockRuleForRow(999, 0));
        DistributorRow row = rowAt(tile, 3, 64, 0);
        int freshIndex = tile.shown()
            .indexOf(row);
        String modName = row.blockName.contains(":") ? row.blockName.substring(0, row.blockName.indexOf(':'))
            : row.blockName;
        if (!"minecraft".equals(modName)) {
            assertEquals("always machine", tile.cycleModRuleForRow(freshIndex, row.check));
            assertEquals("always machine", DistributorConfig.currentModRuleText(modName));
        }

        // A linked block forced to never is not supplied and keeps its unlink button.
        tile.setLinkedMode(true);
        DistributorPos linked = new DistributorPos(0, 3, 64, 0);
        tile.addLink(linked);
        DistributorConfig.policy()
            .setClassRuleForBlock("block:" + row.blockName + ":" + row.meta, EnergyPolicy.ClassRule.NEVER);
        tile.updateEntity();
        DistributorRow linkedNever = rowAt(tile, 3, 64, 0);
        assertEquals(DistributorRow.ST_IGNORED, linkedNever.status);
        assertTrue(linkedNever.linkedRow);
        assertTrue(linkedNever.canUnlink());
    }

    @Test
    void ownBlockAndProbeRulesClassifyGtAndRfShapesThroughTheFactory() {
        // The factory itself is pure; it is also exercised by the scan above. Check its edge cases.
        TileEntityEnergyCell cell = new TileEntityEnergyCell();
        DistributorEndpointFactory.Probe cellProbe = DistributorEndpointFactory
            .probe(cell, "test:energy_cell", 0, "id", 360L);
        assertNotNull(cellProbe);
        assertTrue(cellProbe.info.canReceive);
        assertTrue(cellProbe.info.canExtract);
        assertEquals("test", cellProbe.modId);
        assertEquals("block:test:energy_cell:0", cellProbe.ruleBlockKey());

        TileEntityMachine machine = new TileEntityMachine();
        DistributorEndpointFactory.Probe machineProbe = DistributorEndpointFactory
            .probe(machine, "test:machine", 2, "id", 360L);
        assertNotNull(machineProbe);
        assertEquals("block:test:machine:2", machineProbe.ruleBlockKey());
        assertTrue(
            io.github.miguelsilvaporto.sccport.processing.DistributorClassifier.classify(
                new io.github.miguelsilvaporto.sccport.processing.DistributorEndpoint(
                    "block:test:machine:2",
                    "type:" + machineProbe.typeId,
                    machineProbe.modId,
                    machineProbe.ruleBlockKey(),
                    machineProbe.endpoint,
                    machineProbe.info,
                    false,
                    0,
                    false),
                new EnergyPolicy())
                == io.github.miguelsilvaporto.sccport.processing.DistributorClassifier.Kind.MACHINE);

        assertNull(DistributorEndpointFactory.probe(null, "test:x", 0, "id"));
        assertNull(DistributorEndpointFactory.probe(new TileEntityNoEnergy(), "test:none", 0, "id"));
    }

}
