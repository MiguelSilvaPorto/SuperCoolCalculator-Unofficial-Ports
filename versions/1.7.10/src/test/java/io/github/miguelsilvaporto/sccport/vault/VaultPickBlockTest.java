package io.github.miguelsilvaporto.sccport.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;

/** Creative pick-block takes settings only: it must never copy or empty the stored contents. */
class VaultPickBlockTest {

    @BeforeAll
    static void mappings() {
        VaultTestSupport.ensureTileMappings();
    }

    @Test
    void pickBlockDoesNotCopyContents() {
        BlockVaultStorage block = VaultStorage.block(VaultKind.ITEM, StorageTier.RED_DWARF);
        Item item = VaultTestSupport.item(64);
        ItemKey key = ItemKey.of(VaultTestSupport.stack(item, 1, 0, "kind", 3));
        VaultBlockWorld world = VaultBlockWorld.create();
        TileEntityItemVault tile = (TileEntityItemVault) block.createNewTileEntity(world, 0);
        tile.insertKey(key, 4321L, false);
        world.put(4, 65, -2, block, tile);

        ItemStack picked = block.getPickBlock(null, world, 4, 65, -2, null);
        assertNotNull(picked);
        assertEquals(0L, VaultStorage.storedInItem(picked), "picking must not copy contents");
        assertEquals(4321L, tile.stored(), "picking must not empty the block");
        assertFalse(picked.hasTagCompound() && picked.getTagCompound()
            .hasKey("BlockEntityTag") && picked.getTagCompound()
                .getCompoundTag("BlockEntityTag")
                .hasKey("store"), "picked item must not carry a saved store");

        VaultBlockWorld emptyWorld = VaultBlockWorld.create();
        TileEntityItemVault empty = (TileEntityItemVault) block.createNewTileEntity(emptyWorld, 0);
        emptyWorld.put(0, 0, 0, block, empty);
        ItemStack plain = block.getPickBlock(null, emptyWorld, 0, 0, 0, null);
        assertNotNull(plain);
        assertEquals(0L, VaultStorage.storedInItem(plain));
    }
}
