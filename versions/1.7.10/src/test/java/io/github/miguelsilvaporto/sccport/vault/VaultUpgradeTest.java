package io.github.miguelsilvaporto.sccport.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;
import io.github.miguelsilvaporto.sccport.tier.TierUpgrades;

class VaultUpgradeTest {

    @BeforeAll
    static void mappings() {
        VaultTestSupport.ensureTileMappings();
    }

    @Test
    void storageBlocksAreUpgradableInTheirOwnKindFamily() {
        for (VaultKind kind : VaultKind.values()) {
            for (StorageTier tier : StorageTier.values()) {
                BlockVaultStorage block = VaultStorage.block(kind, tier);
                assertNotNull(block);
                assertSame(kind, block.vaultKind());
                assertSame(tier, block.storageTier());
                assertEquals(tier.tier(), block.tier());
                for (SccTier target : SccTier.values()) {
                    StorageTier matching = StorageTier.matching(target);
                    assertSame(VaultStorage.block(kind, matching), block.upgradedBlock(target));
                }
            }
            BlockVaultStorage basic = VaultStorage.block(kind, StorageTier.BASIC);
            BlockVaultStorage red = VaultStorage.block(kind, StorageTier.RED_DWARF);
            assertEquals(TierUpgrades.Result.OK, TierUpgrades.check(basic, SccTier.BASIC, SccTier.RED_DWARF, 1, false));
            assertEquals(
                TierUpgrades.Result.ALREADY,
                TierUpgrades.check(red, SccTier.BASIC, SccTier.RED_DWARF, 1, false));
            assertEquals(
                TierUpgrades.Result.WRONG_TIER,
                TierUpgrades.check(red, SccTier.YELLOW_STAR, SccTier.BLUE_GIANT, 1, false));
            assertEquals(
                TierUpgrades.Result.OK,
                TierUpgrades.check(basic, SccTier.BASIC, SccTier.SINGULARITY, 1, false));
        }
    }

    @Test
    void itemStorageUpgradeKeepsContentsSettingsFilterAndLargerCapacity() {
        Item item = VaultTestSupport.item(64);
        ItemKey key = ItemKey.of(VaultTestSupport.stack(item, 1, 2, "owner", 9));
        BlockVaultStorage basicBlock = VaultStorage.block(VaultKind.ITEM, StorageTier.BASIC);
        BlockVaultStorage redBlock = VaultStorage.block(VaultKind.ITEM, StorageTier.RED_DWARF);
        TileEntityItemVault source = (TileEntityItemVault) basicBlock.createNewTileEntity(null, 0);
        source.xCoord = 3;
        source.yCoord = 64;
        source.zCoord = -2;
        source.insertKey(key, 3500L, false);
        source.state()
            .setPriority(12);
        source.state()
            .setExtractPriority(-4);
        source.state()
            .setFlow(ConnectorState.Flow.IMPORT);
        source.state()
            .filter()
            .set(0, "t:ingot*");
        source.state()
            .setFilterReads(true);

        TileEntityItemVault target = (TileEntityItemVault) redBlock.createNewTileEntity(null, 0);
        assertTrue(TierUpgrades.copyTileData(source, target));
        assertEquals(3500L, target.stored());
        assertEquals(3500L, target.countOf(key));
        assertEquals(16000L, target.fillTotal());
        assertEquals(
            12,
            target.state()
                .priority());
        assertEquals(
            -4,
            target.state()
                .extractPriority());
        assertEquals(
            ConnectorState.Flow.IMPORT,
            target.state()
                .flow());
        assertTrue(
            target.state()
                .filterReads());
        assertEquals(
            "t:ingot*",
            target.state()
                .filter()
                .entry(0));
        // The higher tier has room for more than the old Basic capacity.
        assertEquals(12500L, target.insertKey(ItemKey.of(VaultTestSupport.stack(item, 1)), 20000L, false));
        assertEquals(16000L, target.stored());
    }

    @Test
    void fluidAndEnergyUpgradesKeepContentsAndSettings() {
        BlockVaultStorage basicFluid = VaultStorage.block(VaultKind.FLUID, StorageTier.BASIC);
        BlockVaultStorage yellowFluid = VaultStorage.block(VaultKind.FLUID, StorageTier.YELLOW_STAR);
        TileEntityFluidVault sourceFluid = new TileEntityFluidVault(StorageTier.BASIC, VaultTestFluids.FACTORY);
        assertEquals(
            5000,
            sourceFluid.fill(
                net.minecraftforge.common.util.ForgeDirection.UNKNOWN,
                VaultTestFluids.stack(VaultTestFluids.WATER, 5000, null),
                true));
        sourceFluid.state()
            .setPriority(5);
        TileEntityFluidVault targetFluid = new TileEntityFluidVault(StorageTier.YELLOW_STAR, VaultTestFluids.FACTORY);
        assertTrue(TierUpgrades.copyTileData(sourceFluid, targetFluid));
        assertEquals(5000L, targetFluid.totalAmount());
        assertEquals(8 * 16000L, targetFluid.fillTotal());
        assertEquals(
            5,
            targetFluid.state()
                .priority());
        assertEquals(16000, targetFluid.getTankInfo(net.minecraftforge.common.util.ForgeDirection.UNKNOWN)[0].capacity);

        BlockVaultStorage basicEnergy = VaultStorage.block(VaultKind.ENERGY, StorageTier.BASIC);
        BlockVaultStorage neutronEnergy = VaultStorage.block(VaultKind.ENERGY, StorageTier.NEUTRON_STAR);
        TileEntityEnergyVault sourceEnergy = (TileEntityEnergyVault) basicEnergy.createNewTileEntity(null, 0);
        sourceEnergy.giveEnergy(750000L, false);
        sourceEnergy.state()
            .filter()
            .setBlacklist(true);
        TileEntityEnergyVault targetEnergy = (TileEntityEnergyVault) neutronEnergy.createNewTileEntity(null, 0);
        assertTrue(TierUpgrades.copyTileData(sourceEnergy, targetEnergy));
        assertEquals(750000L, targetEnergy.storedExact());
        assertEquals(256000000L, targetEnergy.capacityExact());
        assertTrue(
            targetEnergy.state()
                .filter()
                .blacklist());
        assertFalse(targetEnergy.emptyStore());
    }
}
