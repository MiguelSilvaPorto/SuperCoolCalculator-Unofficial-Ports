package io.github.miguelsilvaporto.sccport.block;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.storage.BlockAccessStorageWorld;

class BlockAccessArmTest {

    private static final class OtherBlock extends Block {

        OtherBlock() {
            super(Material.rock);
        }
    }

    private static final class BlocksAccess implements IBlockAccess {

        private final Map<String, Block> blocks = new HashMap<String, Block>();
        private final Map<String, Integer> metas = new HashMap<String, Integer>();

        void put(int x, int y, int z, Block block, int meta) {
            blocks.put(x + "," + y + "," + z, block);
            metas.put(x + "," + y + "," + z, Integer.valueOf(meta));
        }

        @Override
        public Block getBlock(int x, int y, int z) {
            return blocks.get(x + "," + y + "," + z);
        }

        @Override
        public TileEntity getTileEntity(int x, int y, int z) {
            return null;
        }

        @Override
        public int getLightBrightnessForSkyBlocks(int x, int y, int z, int light) {
            return 0;
        }

        @Override
        public int getBlockMetadata(int x, int y, int z) {
            Integer meta = metas.get(x + "," + y + "," + z);
            return meta == null ? 0 : meta.intValue();
        }

        @Override
        public int isBlockProvidingPowerTo(int x, int y, int z, int direction) {
            return 0;
        }

        @Override
        public boolean isAirBlock(int x, int y, int z) {
            return getBlock(x, y, z) == null;
        }

        @Override
        public BiomeGenBase getBiomeGenForCoords(int x, int z) {
            return null;
        }

        @Override
        public int getHeight() {
            return 256;
        }

        @Override
        public boolean extendedLevelsInChunkCache() {
            return false;
        }

        @Override
        public boolean isSideSolid(int x, int y, int z, ForgeDirection side, boolean def) {
            return false;
        }
    }

    @Test
    void chunkCacheStyleWorldUsesTheSameArmRuleForEveryNetworkBlockKind() {
        BlockCable cable = new BlockCable();
        BlockStorageConnector connector = new BlockStorageConnector();
        OtherBlock chest = new OtherBlock();
        for (int mask = 0; mask < 64; mask++) {
            BlocksAccess world = new BlocksAccess();
            world.put(0, 64, 0, cable, BlockCable.META_CABLE);
            for (int side = 0; side < 6; side++) {
                ForgeDirection direction = ForgeDirection.getOrientation(side);
                if ((mask & (1 << side)) != 0) {
                    if ((side & 1) == 0) {
                        // A cable without its own cable flag is still a network host.
                        world.put(direction.offsetX, 64 + direction.offsetY, direction.offsetZ, cable, 0);
                    } else {
                        world.put(direction.offsetX, 64 + direction.offsetY, direction.offsetZ, connector, 2);
                    }
                } else {
                    world.put(direction.offsetX, 64 + direction.offsetY, direction.offsetZ, chest, 0);
                }
            }
            assertEquals(mask, CableWiring.armMaskForRender(world, 0, 64, 0), "mask " + mask);
            assertEquals(
                mask,
                CableWiring.armMask(new BlockAccessStorageWorld(world), 0, 64, 0),
                "storage mask " + mask);
        }
    }

    @Test
    void blockAccessWrapperKnowsHostsAndCables() {
        BlocksAccess world = new BlocksAccess();
        BlockCable cable = new BlockCable();
        world.put(0, 0, 0, cable, BlockCable.META_CABLE);
        world.put(2, 0, 0, cable, 0);
        world.put(4, 0, 0, new BlockStorageConnector(), 0);
        world.put(6, 0, 0, new OtherBlock(), 0);
        BlockAccessStorageWorld storage = new BlockAccessStorageWorld(world);
        assertTrue(storage.isNetworkNode(0, 0, 0));
        assertTrue(storage.isCable(0, 0, 0));
        assertTrue(storage.isNetworkNode(2, 0, 0));
        assertFalse(storage.isCable(2, 0, 0));
        assertTrue(storage.isNetworkNode(4, 0, 0));
        assertFalse(storage.isCable(4, 0, 0));
        assertFalse(storage.isNetworkNode(6, 0, 0));
        assertFalse(storage.isLoaded(6, 300, 0));
    }
}
