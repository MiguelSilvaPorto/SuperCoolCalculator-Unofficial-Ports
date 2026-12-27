package io.github.miguelsilvaporto.sccport.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** A redstone pulse beside a cable keeps the cached view; a real network change drops it. */
class VaultNetworkCacheTest {

    @BeforeEach
    void clearCache() {
        NetworkCache.clear();
    }

    @Test
    void redstonePulseBesideACableDoesNotScanAgain() {
        VaultBlockWorld world = VaultBlockWorld.create();
        BlockCable cableBlock = new BlockCable();
        world.put(0, 0, 0, cableBlock, new TileEntityCable(true));
        world.setBlockMetadataWithNotify(0, 0, 0, BlockCable.META_CABLE, 2);
        NetworkView view = NetworkCache.view(world, 0, 0, 0);
        assertEquals(1L, NetworkCache.misses());
        assertEquals(0L, NetworkCache.hits());

        Block redstone = new Block(Material.rock) {};
        cableBlock.onNeighborBlockChange(world, 0, 0, 0, redstone);
        assertSame(view, NetworkCache.peek(world, 0, 0, 0), "redstone pulse must keep the cached network");
        assertSame(view, NetworkCache.view(world, 0, 0, 0));
        assertEquals(1L, NetworkCache.misses());
        assertEquals(1L, NetworkCache.hits());

        // A removed neighbour cable really changes the topology and must drop the view.
        cableBlock.onNeighborBlockChange(world, 0, 0, 0, cableBlock);
        assertNull(NetworkCache.peek(world, 0, 0, 0));
        NetworkCache.view(world, 0, 0, 0);
        assertEquals(2L, NetworkCache.misses());
    }
}
