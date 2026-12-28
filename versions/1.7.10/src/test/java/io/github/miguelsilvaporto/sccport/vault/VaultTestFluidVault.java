package io.github.miguelsilvaporto.sccport.vault;

import io.github.miguelsilvaporto.sccport.tier.StorageTier;

/** A fluid vault that resolves the synthetic test fluids; public so Minecraft can create it from NBT. */
public final class VaultTestFluidVault extends TileEntityFluidVault {

    public VaultTestFluidVault() {
        super(VaultTestFluids.FACTORY);
    }

    public VaultTestFluidVault(StorageTier tier) {
        super(tier, VaultTestFluids.FACTORY);
    }
}
