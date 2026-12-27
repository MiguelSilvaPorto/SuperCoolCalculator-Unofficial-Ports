package io.github.miguelsilvaporto.sccport.crafter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.block.Block;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.tier.SccTier;
import io.github.miguelsilvaporto.sccport.tier.TierUpgrades;

class CrafterTierTest {

    @Test
    void allTwentyBlocksAndNamesExistAcrossSixTiers() {
        assertEquals(20, CrafterBlocks.count());
        assertEquals("calculation_crafter", CrafterNames.calculation(SccTier.BASIC));
        assertEquals("calculation_crafter_red_dwarf", CrafterNames.calculation(SccTier.RED_DWARF));
        assertEquals("big_calculation_crafter", CrafterNames.big(SccTier.BASIC));
        assertEquals("big_calculation_crafter_singularity", CrafterNames.big(SccTier.SINGULARITY));
        assertEquals("huge_calculation_crafter", CrafterNames.huge(SccTier.BASIC));
        assertEquals("huge_calculation_crafter_neutron_star", CrafterNames.huge(SccTier.NEUTRON_STAR));
        for (SccTier tier : SccTier.values()) {
            BlockCalculationCrafter calc = new BlockCalculationCrafter(tier);
            BlockGreatCrafter big = new BlockGreatCrafter(tier, BlockGreatCrafter.BIG_SIZE);
            BlockGreatCrafter huge = new BlockGreatCrafter(tier, BlockGreatCrafter.HUGE_SIZE);
            assertEquals(tier, calc.tier());
            assertEquals(tier, big.tier());
            assertEquals(tier, huge.tier());
            assertEquals(3, big.latticeSide());
            assertEquals(5, huge.latticeSide());
            assertEquals(9, big.units());
            assertEquals(25, huge.units());
            assertEquals(9, big.upgradeCost());
            assertEquals(25, huge.upgradeCost());
            assertEquals("tile." + CrafterNames.calculation(tier), calc.getUnlocalizedName());
            assertEquals("tile." + CrafterNames.big(tier), big.getUnlocalizedName());
            assertEquals("tile." + CrafterNames.huge(tier), huge.getUnlocalizedName());
            assertTrue(!calc.isOpaqueCube());
            assertTrue(!calc.renderAsNormalBlock());
            assertNotNull(calc.createNewTileEntity(null, 0));
            assertTrue(calc.createNewTileEntity(null, 0) instanceof TileEntityCalculationCrafter);
            assertTrue(big.createNewTileEntity(null, 0) instanceof TileEntityGreatCrafter);
            assertTrue(huge.createNewTileEntity(null, 0) instanceof TileEntityGreatCrafter);
        }
        assertEquals("tile.crafter_lattice", new BlockCrafterLattice().getUnlocalizedName());
        assertEquals("tile.crafter_spire", new BlockCrafterSpire().getUnlocalizedName());
    }

    @Test
    void powerCostsAreTierScaledAndMultiblockWeighted() {
        int[] expected = { 200, 300, 400, 600, 800, 1200 };
        for (SccTier tier : SccTier.values()) {
            BlockCalculationCrafter calc = new BlockCalculationCrafter(tier);
            assertEquals(expected[tier.ordinal()], CrafterProxy.rawCost(calc, null), tier.id());
            BlockGreatCrafter big = new BlockGreatCrafter(tier, BlockGreatCrafter.BIG_SIZE);
            BlockGreatCrafter huge = new BlockGreatCrafter(tier, BlockGreatCrafter.HUGE_SIZE);
            assertEquals(0, CrafterProxy.rawCost(big, new TileEntityGreatCrafter(tier, 3)), "unformed costs nothing");
            assertEquals(0, CrafterProxy.rawCost(huge, null));
            TileEntityGreatCrafter formedBig = new TileEntityGreatCrafter(tier, 3);
            NBTTagCompound complete = new NBTTagCompound();
            complete.setBoolean("gcComplete", true);
            formedBig.readFromNBT(complete);
            assertEquals(expected[tier.ordinal()] * 9, CrafterProxy.rawCost(big, formedBig), tier.id());
            TileEntityGreatCrafter formedHuge = new TileEntityGreatCrafter(tier, 5);
            formedHuge.readFromNBT(complete);
            assertEquals(expected[tier.ordinal()] * 25, CrafterProxy.rawCost(huge, formedHuge), tier.id());
        }
    }

    @Test
    void crafterFamiliesUpgradeThroughTierStones() {
        for (SccTier tier : SccTier.values()) {
            if (!CrafterBlocks.CALCULATION.containsKey(tier)) {
                CrafterBlocks.CALCULATION.put(tier, new BlockCalculationCrafter(tier));
                CrafterBlocks.BIG.put(tier, new BlockGreatCrafter(tier, 3));
                CrafterBlocks.HUGE.put(tier, new BlockGreatCrafter(tier, 5));
            }
        }
        BlockCalculationCrafter basic = CrafterBlocks.CALCULATION.get(SccTier.BASIC);
        Block red = basic.upgradedBlock(SccTier.RED_DWARF);
        assertSame(CrafterBlocks.CALCULATION.get(SccTier.RED_DWARF), red);
        assertEquals(TierUpgrades.Result.OK, TierUpgrades.check(basic, SccTier.BASIC, SccTier.RED_DWARF, 1, false));
        assertSame(basic, basic.upgradedBlock(SccTier.BASIC));
        BlockGreatCrafter big = CrafterBlocks.BIG.get(SccTier.BASIC);
        assertSame(CrafterBlocks.BIG.get(SccTier.YELLOW_STAR), big.upgradedBlock(SccTier.YELLOW_STAR));
        BlockGreatCrafter huge = CrafterBlocks.HUGE.get(SccTier.BASIC);
        assertSame(CrafterBlocks.HUGE.get(SccTier.SINGULARITY), huge.upgradedBlock(SccTier.SINGULARITY));
        assertEquals(
            TierUpgrades.Result.NEED_MORE,
            TierUpgrades.check(big, SccTier.BASIC, SccTier.RED_DWARF, 8, false));
        assertEquals(TierUpgrades.Result.OK, TierUpgrades.check(big, SccTier.BASIC, SccTier.RED_DWARF, 9, false));
        assertEquals(
            TierUpgrades.Result.NEED_MORE,
            TierUpgrades.check(huge, SccTier.BASIC, SccTier.RED_DWARF, 24, false));
    }
}
