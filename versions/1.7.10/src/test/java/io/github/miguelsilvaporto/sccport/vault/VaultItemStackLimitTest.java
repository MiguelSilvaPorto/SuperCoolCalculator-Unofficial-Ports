package io.github.miguelsilvaporto.sccport.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.tier.StorageTier;

/** A storage item carries a whole store in NBT, so two never stack or both would copy the same contents. */
class VaultItemStackLimitTest {

    @Test
    void everyStorageBlockItemStacksOnlyToOne() {
        for (VaultKind kind : VaultKind.values()) {
            for (StorageTier tier : StorageTier.values()) {
                BlockVaultStorage block = VaultStorage.block(kind, tier);
                ItemVaultStorage item = new ItemVaultStorage(block);
                assertEquals(1, item.getItemStackLimit(), kind + "/" + tier.id());
            }
        }
    }
}
