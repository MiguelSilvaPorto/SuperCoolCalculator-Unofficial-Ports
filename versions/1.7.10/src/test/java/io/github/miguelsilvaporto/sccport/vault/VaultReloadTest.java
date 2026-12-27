package io.github.miguelsilvaporto.sccport.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.tier.StorageTier;

/** A restart makes the tile entity without its block, so the saved tier has to be known before the content is read. */
class VaultReloadTest {

    static {
        try {
            TileEntity.addMapping(TileEntityEnergyVault.class, "scc_test_reload_energy");
        } catch (IllegalArgumentException alreadyThere) {
            // another test was faster
        }
    }

    @Test
    void energyOfEveryTierSurvivesARestart() {
        for (StorageTier tier : StorageTier.values()) {
            long full = tier.energy() < 0L ? 5000000000L : tier.energy();
            TileEntityEnergyVault before = new TileEntityEnergyVault(tier);
            before.energyStore();
            assertEquals(full, before.giveEnergy(full, false), tier.id());
            NBTTagCompound saved = new NBTTagCompound();
            before.writeToNBT(saved);
            TileEntityEnergyVault after = new TileEntityEnergyVault();
            after.readFromNBT(saved);
            assertEquals(
                full,
                after.energyStore()
                    .storedExact(),
                tier.id());
            assertEquals(tier, after.tier());
            assertEquals(Math.max(0L, tier.energy()), after.fillTotal(), tier.id());
        }
    }
}
