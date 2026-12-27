package io.github.miguelsilvaporto.sccport.block;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.StatCollector;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.common.util.ForgeDirection;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.tier.SccTier;

class WallTransferCalculatorTest {

    private static final class MetadataWorld implements IBlockAccess {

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
    void sixWallBlocksKeepTheirOwnFamilyAndTier() {
        BlockTransferCalculator fullBasic = BlockTransferCalculator.forTier(SccTier.BASIC);
        List<String> names = new ArrayList<String>();
        for (SccTier tier : SccTier.values()) {
            BlockWallTransferCalculator wall = new BlockWallTransferCalculator(tier);
            assertEquals(tier, wall.tier());
            String expected = tier == SccTier.BASIC ? "wall_transfer_calculator"
                : "wall_transfer_calculator_" + tier.id();
            assertEquals(expected, BlockWallTransferCalculator.blockName(tier));
            assertEquals(
                expected,
                wall.getUnlocalizedName()
                    .replace("tile.", ""));
            assertSame(wall, BlockWallTransferCalculator.forTier(tier));
            assertTrue(wall instanceof BlockTransferCalculator);
            assertFalse(names.contains(expected), "duplicate wall name " + expected);
            names.add(expected);
            // The wall panel must not overwrite the full block family seen by upgraders.
            assertSame(fullBasic, BlockTransferCalculator.forTier(SccTier.BASIC));
        }
        assertEquals(6, names.size());
        for (SccTier tier : SccTier.values()) {
            BlockWallTransferCalculator wall = BlockWallTransferCalculator.forTier(tier);
            assertNotNull(wall);
            SccTier next = tier == SccTier.SINGULARITY ? SccTier.SINGULARITY : SccTier.values()[tier.ordinal() + 1];
            assertSame(BlockWallTransferCalculator.forTier(next), wall.upgradedBlock(next));
        }
        // Re-creating the basic wall must not change the family previously observed.
        BlockWallTransferCalculator recreated = new BlockWallTransferCalculator(SccTier.BASIC);
        assertSame(recreated, BlockWallTransferCalculator.forTier(SccTier.BASIC));
        assertSame(fullBasic, BlockTransferCalculator.forTier(SccTier.BASIC));
    }

    @Test
    void panelShapeMatchesOriginalModelForEveryFacing() {
        double eps = 1e-6D;
        // North is the original JSON element [2,2,0.2]-[14,14,2] in pixels.
        assertBox(ForgeDirection.NORTH.ordinal(), 2, 2, 0.2D, 14, 14, 2, eps);
        assertBox(ForgeDirection.SOUTH.ordinal(), 2, 2, 14, 14, 14, 15.8D, eps);
        assertBox(ForgeDirection.WEST.ordinal(), 0.2D, 2, 2, 2, 14, 14, eps);
        assertBox(ForgeDirection.EAST.ordinal(), 14, 2, 2, 15.8D, 14, 14, eps);
        assertBox(ForgeDirection.DOWN.ordinal(), 2, 0.2D, 2, 14, 2, 14, eps);
        assertBox(ForgeDirection.UP.ordinal(), 2, 14, 2, 14, 15.8D, 14, eps);
        for (int facing = 0; facing < 6; facing++) {
            double[] box = BlockWallTransferCalculator.panelBox(facing);
            double[] sizes = new double[] { box[3] - box[0], box[4] - box[1], box[5] - box[2] };
            Arrays.sort(sizes);
            assertEquals(1.8D / 16.0D, sizes[0], 1e-6D, "thickness facing " + facing);
            assertEquals(12.0D / 16.0D, sizes[1], 1e-6D, "width facing " + facing);
            assertEquals(12.0D / 16.0D, sizes[2], 1e-6D, "height facing " + facing);
            assertTrue(box[0] >= 0.0D && box[1] >= 0.0D && box[2] >= 0.0D);
            assertTrue(box[3] <= 1.0D && box[4] <= 1.0D && box[5] <= 1.0D);
        }
    }

    private static void assertBox(int facing, double x1, double y1, double z1, double x2, double y2, double z2,
        double eps) {
        double[] box = BlockWallTransferCalculator.panelBox(facing);
        assertEquals(x1 / 16.0D, box[0], eps, "minX facing " + facing);
        assertEquals(y1 / 16.0D, box[1], eps, "minY facing " + facing);
        assertEquals(z1 / 16.0D, box[2], eps, "minZ facing " + facing);
        assertEquals(x2 / 16.0D, box[3], eps, "maxX facing " + facing);
        assertEquals(y2 / 16.0D, box[4], eps, "maxY facing " + facing);
        assertEquals(z2 / 16.0D, box[5], eps, "maxZ facing " + facing);
    }

    @Test
    void blockBoundsFollowTheStoredFacing() {
        BlockWallTransferCalculator wall = new BlockWallTransferCalculator(SccTier.BASIC);
        MetadataWorld world = new MetadataWorld();
        for (int facing = 0; facing < 6; facing++) {
            world.put(0, 0, 0, wall, BlockTransferCalculator.metadata(facing, false));
            wall.setBlockBoundsBasedOnState(world, 0, 0, 0);
            double[] box = BlockWallTransferCalculator.panelBox(facing);
            assertEquals((float) box[0], wall.getBlockBoundsMinX(), 1e-5F);
            assertEquals((float) box[1], wall.getBlockBoundsMinY(), 1e-5F);
            assertEquals((float) box[2], wall.getBlockBoundsMinZ(), 1e-5F);
            assertEquals((float) box[3], wall.getBlockBoundsMaxX(), 1e-5F);
            assertEquals((float) box[4], wall.getBlockBoundsMaxY(), 1e-5F);
            assertEquals((float) box[5], wall.getBlockBoundsMaxZ(), 1e-5F);
        }
        wall.setBlockBoundsForItemRender();
        double[] north = BlockWallTransferCalculator.panelBox(ForgeDirection.NORTH.ordinal());
        assertEquals((float) north[0], wall.getBlockBoundsMinX(), 1e-5F);
        assertEquals((float) north[5], wall.getBlockBoundsMaxZ(), 1e-5F);
    }

    @Test
    void wallBlockCreatesTheSameCalculatorTileAndItemTooltip() {
        for (SccTier tier : SccTier.values()) {
            BlockWallTransferCalculator wall = new BlockWallTransferCalculator(tier);
            TileEntity tile = wall.createNewTileEntity(null, 0);
            assertTrue(tile instanceof TileEntityTransferCalculator);
            assertEquals(((TileEntityTransferCalculator) tile).tier(), tier);
            assertFalse(wall.isOpaqueCube());
            assertFalse(wall.renderAsNormalBlock());
        }
        BlockWallTransferCalculator wall = new BlockWallTransferCalculator(SccTier.BASIC);
        ItemWallTransferCalculator item = new ItemWallTransferCalculator(wall);
        List<String> tooltip = new ArrayList<String>();
        item.addInformation(new ItemStack(item), (EntityPlayer) null, tooltip, false);
        assertEquals(1, tooltip.size());
        assertEquals(
            StatCollector.translateToLocal("scc.tip.wall_transfer_calculator"),
            tooltip.get(0),
            "wall item must use the wall tooltip");
        assertFalse(
            StatCollector.translateToLocal("scc.tip.transfer_calculator")
                .equals(tooltip.get(0)),
            "wall tooltip must not fall back to the full block tooltip");
    }

    @Test
    void conversionRecipesCoverEveryTierBothWays() {
        List<String> recipes = TransferBootstrap.conversionRecipeNames();
        assertEquals(12, recipes.size());
        assertEquals(12, new java.util.HashSet<String>(recipes).size());
        assertTrue(
            recipes.containsAll(
                Arrays.asList(
                    "wall_transfer_calculator",
                    "transfer_calculator_from_wall",
                    "wall_transfer_calculator_red_dwarf",
                    "transfer_calculator_red_dwarf_from_wall",
                    "wall_transfer_calculator_yellow_star",
                    "transfer_calculator_yellow_star_from_wall",
                    "wall_transfer_calculator_blue_giant",
                    "transfer_calculator_blue_giant_from_wall",
                    "wall_transfer_calculator_neutron_star",
                    "transfer_calculator_neutron_star_from_wall",
                    "wall_transfer_calculator_singularity",
                    "transfer_calculator_singularity_from_wall")));
    }
}
