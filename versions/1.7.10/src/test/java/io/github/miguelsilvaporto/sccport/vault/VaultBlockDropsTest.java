package io.github.miguelsilvaporto.sccport.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;

/** Breaking a storage block must leave the contents in its dropped item, never vanish with the tile entity. */
class VaultBlockDropsTest {

    private static final class Capture {

        static List<ItemStack> run(Block block, Runnable action) throws Exception {
            Method capture = Block.class.getDeclaredMethod("captureDrops", boolean.class);
            capture.setAccessible(true);
            capture.invoke(block, Boolean.TRUE);
            try {
                action.run();
                @SuppressWarnings("unchecked")
                List<ItemStack> result = new ArrayList<ItemStack>(
                    (List<ItemStack>) capture.invoke(block, Boolean.FALSE));
                return result;
            } catch (Exception e) {
                capture.invoke(block, Boolean.FALSE);
                throw e;
            }
        }
    }

    @BeforeAll
    static void mappings() {
        VaultTestSupport.ensureTileMappings();
    }

    @Test
    void breakingByPlayerDropsTheStoredContentsOnce() throws Exception {
        BlockVaultStorage block = VaultStorage.block(VaultKind.ITEM, StorageTier.BASIC);
        Item item = VaultTestSupport.item(64);
        ItemKey key = ItemKey.of(VaultTestSupport.stack(item, 1, 2, "owner", 17));
        VaultBlockWorld world = VaultBlockWorld.create();
        TileEntityItemVault tile = (TileEntityItemVault) block.createNewTileEntity(world, 0);
        tile.insertKey(key, 1234L, false);
        world.put(0, 10, 0, block, tile);

        List<ItemStack> drops = Capture.run(block, new Runnable() {

            @Override
            public void run() {
                assertTrue(block.removedByPlayer(world, null, 0, 10, 0, true));
            }
        });
        assertFalse(world.blockExists(0, 10, 0), "the block must be removed");
        assertEquals(1, drops.size(), "the stored block item is dropped once");
        ItemStack drop = drops.get(0);
        assertNotNull(drop);
        assertEquals(1234L, VaultStorage.storedInItem(drop));

        // The later harvestBlock call must not drop a second, empty block item.
        List<ItemStack> afterHarvest = Capture.run(block, new Runnable() {

            @Override
            public void run() {
                block.harvestBlock(world, null, 0, 10, 0, 0);
            }
        });
        assertTrue(afterHarvest.isEmpty());

        TileEntityItemVault placed = (TileEntityItemVault) block.createNewTileEntity(world, 0);
        assertTrue(VaultStorage.applyItemStore(drop, placed));
        assertEquals(1234L, placed.stored());
        assertEquals(1234L, placed.countOf(key));
    }
}
