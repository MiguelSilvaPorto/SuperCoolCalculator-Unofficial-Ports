package io.github.miguelsilvaporto.sccport.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;

/** Creative pick-block copies the stored block with its contents, without emptying the original. */
class VaultPickBlockTest {

    @BeforeAll
    static void mappings() {
        VaultTestSupport.ensureTileMappings();
    }

    @Test
    void pickBlockKeepsTheStore() {
        BlockVaultStorage block = VaultStorage.block(VaultKind.ITEM, StorageTier.RED_DWARF);
        Item item = VaultTestSupport.item(64);
        ItemKey key = ItemKey.of(VaultTestSupport.stack(item, 1, 0, "kind", 3));
        VaultBlockWorld world = VaultBlockWorld.create();
        TileEntityItemVault tile = (TileEntityItemVault) block.createNewTileEntity(world, 0);
        tile.insertKey(key, 4321L, false);
        world.put(4, 65, -2, block, tile);

        ItemStack picked = block.getPickBlock(null, world, 4, 65, -2, null);
        assertNotNull(picked);
        assertEquals(4321L, VaultStorage.storedInItem(picked), "picked item carries the contents");
        assertEquals(4321L, tile.stored(), "picking must not empty the block");
        assertTrue(VaultStorage.storedInItem(picked) > 0L);

        TileEntityItemVault placed = (TileEntityItemVault) block.createNewTileEntity(world, 0);
        assertTrue(VaultStorage.applyItemStore(picked, placed));
        assertEquals(4321L, placed.stored());
        assertEquals(4321L, placed.countOf(key));

        VaultBlockWorld emptyWorld = VaultBlockWorld.create();
        TileEntityItemVault empty = (TileEntityItemVault) block.createNewTileEntity(emptyWorld, 0);
        emptyWorld.put(0, 0, 0, block, empty);
        ItemStack plain = block.getPickBlock(null, emptyWorld, 0, 0, 0, null);
        assertNotNull(plain);
        assertEquals(0L, VaultStorage.storedInItem(plain));
    }
}
