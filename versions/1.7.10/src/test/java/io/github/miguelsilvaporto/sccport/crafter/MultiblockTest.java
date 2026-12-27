package io.github.miguelsilvaporto.sccport.crafter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.tier.SccTier;

class MultiblockTest {

    static {
        try {
            net.minecraft.tileentity.TileEntity.addMapping(TileEntityGreatCrafter.class, "scc_test_great_crafter");
        } catch (IllegalArgumentException alreadyMapped) {
            // another test registered the same mapping
        }
    }

    private static final class Fake implements Multiblock.MutableView {

        final Map<String, Block> blocks = new LinkedHashMap<String, Block>();
        final Map<String, Integer> metas = new LinkedHashMap<String, Integer>();
        final Map<String, Boolean> unloaded = new LinkedHashMap<String, Boolean>();
        int metaWrites;

        static String at(int x, int y, int z) {
            return x + "," + y + "," + z;
        }

        void put(int x, int y, int z, Block block) {
            blocks.put(at(x, y, z), block);
            metas.put(at(x, y, z), Integer.valueOf(0));
        }

        @Override
        public boolean loaded(int x, int y, int z) {
            Boolean state = unloaded.get(at(x, y, z));
            return state == null || state.booleanValue();
        }

        @Override
        public Block block(int x, int y, int z) {
            return blocks.get(at(x, y, z));
        }

        @Override
        public int meta(int x, int y, int z) {
            Integer value = metas.get(at(x, y, z));
            return value == null ? 0 : value.intValue();
        }

        @Override
        public TileEntity tile(int x, int y, int z) {
            return null;
        }

        @Override
        public void setMeta(int x, int y, int z, int meta) {
            metaWrites++;
            metas.put(at(x, y, z), Integer.valueOf(meta));
        }
    }

    private static Fake structure(int size) {
        Fake world = new Fake();
        int reach = Multiblock.reach(size);
        int pillar = Multiblock.pillarHeight(size);
        Block lattice = new BlockCrafterLattice();
        Block spire = new BlockCrafterSpire();
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                world.put(dx, 0, dz, lattice);
            }
        }
        int[] corners = { -reach, reach };
        for (int cx : corners) {
            for (int cz : corners) {
                for (int dy = 1; dy <= pillar; dy++) {
                    world.put(cx, dy, cz, spire);
                }
            }
        }
        return world;
    }

    @Test
    void bigStructureNeedsEightLatticesAndFourSpires() {
        Fake world = structure(3);
        Multiblock.Survey survey = Multiblock.survey(world, 0, 0, 0, 3);
        assertNotNull(survey);
        assertTrue(survey.complete());
        assertEquals(8, survey.latticeTotal());
        assertEquals(8, survey.latticePresent());
        assertEquals(0, survey.latticeMissing());
        assertEquals(4, survey.spireTotal());
        assertEquals(4, survey.spirePresent());
        assertEquals(0, survey.spireMissing());
        assertFalse(survey.blocked());
        assertFalse(survey.hasMissing());
    }

    @Test
    void hugeStructureNeedsTwentyFourLatticesAndEightSpires() {
        Fake world = structure(5);
        Multiblock.Survey survey = Multiblock.survey(world, 0, 0, 0, 5);
        assertNotNull(survey);
        assertTrue(survey.complete());
        assertEquals(24, survey.latticePresent());
        assertEquals(8, survey.spirePresent());
        assertEquals(2, Multiblock.pillarHeight(5));
    }

    @Test
    void missingPartsAndUnloadedChunksAreReportedWithoutLoading() {
        Fake world = structure(3);
        world.blocks.remove(Fake.at(1, 0, 1));
        world.blocks.remove(Fake.at(-1, 1, -1));
        Multiblock.Survey survey = Multiblock.survey(world, 0, 0, 0, 3);
        assertNotNull(survey);
        assertFalse(survey.complete());
        assertEquals(7, survey.latticePresent());
        assertEquals(1, survey.latticeMissing());
        assertEquals(3, survey.spirePresent());
        assertEquals(1, survey.spireMissing());
        assertTrue(survey.hasMissing());
        assertFalse(
            survey.missingText()
                .isEmpty());

        Fake unloaded = structure(3);
        unloaded.unloaded.put(Fake.at(1, 0, 0), Boolean.FALSE);
        assertNull(Multiblock.survey(unloaded, 0, 0, 0, 3), "unloaded footprint makes the survey wait");
        Fake unloadedSpire = structure(3);
        unloadedSpire.unloaded.put(Fake.at(1, 1, 1), Boolean.FALSE);
        assertNull(Multiblock.survey(unloadedSpire, 0, 0, 0, 3));
    }

    @Test
    void overlappingMultiblockCoreBlocksFormation() {
        Fake world = structure(3);
        world.put(2, 0, 0, new BlockGreatCrafter(SccTier.BASIC, 3));
        Multiblock.Survey survey = Multiblock.survey(world, 0, 0, 0, 3);
        assertNotNull(survey);
        assertTrue(survey.blocked());
        assertFalse(survey.complete());

        Fake far = structure(3);
        far.put(3, 0, 0, new BlockGreatCrafter(SccTier.BASIC, 3));
        Multiblock.Survey notBlocked = Multiblock.survey(far, 0, 0, 0, 3);
        assertNotNull(notBlocked);
        assertFalse(notBlocked.blocked(), "adjacent but non-overlapping reaches are allowed");
        assertTrue(notBlocked.complete());
    }

    @Test
    void formedBitIsSetAndClearedOnLatticeAndSpireOnly() {
        Fake world = structure(3);
        world.put(0, 0, 0, new BlockGreatCrafter(SccTier.BASIC, 3));
        Multiblock.applyFormed(world, 0, 0, 0, 3, true);
        assertEquals(12, world.metaWrites, "eight lattices plus four spires");
        assertTrue(CrafterMeta.formed(world.meta(0, 0, 1)));
        assertTrue(CrafterMeta.formed(world.meta(-1, 0, -1)));
        assertTrue(CrafterMeta.formed(world.meta(1, 1, 1)));
        assertEquals(0, world.meta(0, 0, 0), "core bit belongs to the core block entity");

        Multiblock.applyFormed(world, 0, 0, 0, 3, false);
        assertFalse(CrafterMeta.formed(world.meta(0, 0, 1)));
        assertFalse(CrafterMeta.formed(world.meta(1, 1, 1)));
    }

    @Test
    void greatCrafterRenderBoxAndDistanceMatchTheOriginal() {
        TileEntityGreatCrafter big = new TileEntityGreatCrafter(SccTier.BASIC, 3);
        big.xCoord = 10;
        big.yCoord = 64;
        big.zCoord = -4;
        assertEquals(10.0D - 1.5D, big.getRenderBoundingBox().minX, 0.0D);
        assertEquals(64.0D, big.getRenderBoundingBox().minY, 0.0D);
        assertEquals(10.0D + 2.5D, big.getRenderBoundingBox().maxX, 0.0D);
        assertEquals(64.0D + 7.0D, big.getRenderBoundingBox().maxY, 0.0D);
        assertEquals(96.0D * 96.0D, big.getMaxRenderDistanceSquared(), 0.0D);
        TileEntityGreatCrafter huge = new TileEntityGreatCrafter(SccTier.BASIC, 5);
        huge.xCoord = 0;
        huge.yCoord = 64;
        huge.zCoord = 0;
        assertEquals(-2.5D, huge.getRenderBoundingBox().minX, 0.0D);
        assertEquals(3.5D, huge.getRenderBoundingBox().maxX, 0.0D);
        assertEquals(64.0D + 8.0D, huge.getRenderBoundingBox().maxY, 0.0D);
    }

    @Test
    void greatTileReloadKeepsSizePiecesAndCapacity() {
        TileEntityGreatCrafter huge = new TileEntityGreatCrafter(SccTier.YELLOW_STAR, 5);
        NBTTagCompound tag = new NBTTagCompound();
        huge.writeToNBT(tag);
        tag.setBoolean("gcComplete", true);
        tag.setInteger("gcDecks", 24);
        tag.setInteger("gcPillars", 8);
        tag.setInteger("gcHasMissing", 1);
        tag.setInteger("gcFirstX", 1);
        tag.setInteger("gcFirstY", 2);
        tag.setInteger("gcFirstZ", 3);
        TileEntityGreatCrafter loaded = new TileEntityGreatCrafter();
        loaded.readFromNBT(tag);
        assertEquals(SccTier.YELLOW_STAR, loaded.tier());
        assertEquals(5, loaded.size());
        assertTrue(loaded.isComplete());
        assertFalse(loaded.isBlocked());
        assertEquals(24, loaded.latticePresent());
        assertEquals(8, loaded.spirePresent());
        assertEquals(0, loaded.latticeMissing());
        assertEquals(0, loaded.spireMissing());
        assertEquals(25 * 4, loaded.capacity());
        assertEquals("1, 2, 3", loaded.missingText());
    }
}
