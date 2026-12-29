package io.github.miguelsilvaporto.sccport.cradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.structure.StructureKind;
import io.github.miguelsilvaporto.sccport.structure.StructurePartKind;
import io.github.miguelsilvaporto.sccport.structure.StructureRequirement;
import io.github.miguelsilvaporto.sccport.structure.StructureSurvey;
import io.github.miguelsilvaporto.sccport.structure.StructureView;

/** Shared cradle structure definition, ghost metadata and deck spot rules. */
class CradleStructureTest {

    private static final class FakeView implements StructureView {

        final Map<Long, Block> blocks = new HashMap<Long, Block>();
        final Set<Long> unloaded = new HashSet<Long>();

        void put(int x, int y, int z, Block block) {
            long key = key(x, y, z);
            unloaded.remove(Long.valueOf(key));
            if (block == null) {
                blocks.remove(Long.valueOf(key));
            } else {
                blocks.put(Long.valueOf(key), block);
            }
        }

        void unload(int x, int y, int z) {
            unloaded.add(Long.valueOf(key(x, y, z)));
        }

        @Override
        public boolean loaded(int x, int y, int z) {
            return !unloaded.contains(Long.valueOf(key(x, y, z)));
        }

        @Override
        public Block block(int x, int y, int z) {
            return loaded(x, y, z) ? blocks.get(Long.valueOf(key(x, y, z))) : null;
        }

        private static long key(int x, int y, int z) {
            return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | ((long) y & 0xFFFL);
        }
    }

    private static Block blockFor(StructurePartKind kind) {
        switch (kind) {
            case STAR_FORGE_FRAME:
                return new io.github.miguelsilvaporto.sccport.forge.BlockStarForgeFrame();
            case CONFINEMENT_COIL:
                return new BlockConfinementCoil();
            case CRADLE_DECK:
                return new BlockCradleDeck();
            case CRADLE_OBELISK:
                return new BlockCradleObelisk();
            default:
                throw new IllegalArgumentException(String.valueOf(kind));
        }
    }

    @Test
    void smallAndGreatRequirementsHaveOriginalCountsSupportAndAlpha() {
        assertEquals(3, CradleCore.normalizeSize(0));
        assertEquals(3, CradleCore.normalizeSize(3));
        assertEquals(3, CradleCore.normalizeSize(4));
        assertEquals(5, CradleCore.normalizeSize(5));
        assertEquals(7, CradleCore.normalizeSize(9));
        assertEquals(1, CradleMultiblock.reach(3));
        assertEquals(2, CradleMultiblock.reach(5));
        assertEquals(3, CradleMultiblock.reach(7));
        assertEquals(1, CradleMultiblock.pillarHeight(3));
        assertEquals(2, CradleMultiblock.pillarHeight(5));
        assertEquals(2, CradleMultiblock.pillarHeight(7));

        List<StructureRequirement> small = StructureKind.CRADLE.requirements(3, 0);
        assertEquals(12, small.size());
        assertEquals(8, count(small, StructurePartKind.STAR_FORGE_FRAME));
        assertEquals(4, count(small, StructurePartKind.CONFINEMENT_COIL));
        for (StructureRequirement requirement : small) {
            if (requirement.kind() == StructurePartKind.CONFINEMENT_COIL) {
                assertEquals(1, requirement.dy());
                assertEquals(0.8F, requirement.alphaScale(), 0.0001F);
                assertTrue(requirement.supportIndex() >= 0);
                StructureRequirement support = small.get(requirement.supportIndex());
                assertEquals(StructurePartKind.STAR_FORGE_FRAME, support.kind());
                assertEquals(requirement.dx(), support.dx());
                assertEquals(requirement.dz(), support.dz());
                assertEquals(0, support.dy());
            } else {
                assertEquals(1.0F, requirement.alphaScale(), 0.0001F);
            }
        }

        List<StructureRequirement> big = StructureKind.CRADLE.requirements(5, 0);
        assertEquals(32, big.size());
        assertEquals(24, count(big, StructurePartKind.CRADLE_DECK));
        assertEquals(8, count(big, StructurePartKind.CRADLE_OBELISK));
        for (StructureRequirement requirement : big) {
            if (requirement.kind() == StructurePartKind.CRADLE_OBELISK) {
                assertEquals(0.9F, requirement.alphaScale(), 0.0001F);
                if (requirement.dy() == 1) {
                    assertTrue(requirement.supportIndex() >= 0);
                    StructureRequirement support = big.get(requirement.supportIndex());
                    assertEquals(StructurePartKind.CRADLE_DECK, support.kind());
                    assertEquals(requirement.dx(), support.dx());
                    assertEquals(requirement.dz(), support.dz());
                } else {
                    assertEquals(2, requirement.dy());
                    assertEquals(-1, requirement.supportIndex());
                }
            }
        }

        List<StructureRequirement> huge = StructureKind.CRADLE.requirements(7, 0);
        assertEquals(56, huge.size());
        assertEquals(48, count(huge, StructurePartKind.CRADLE_DECK));
        assertEquals(8, count(huge, StructurePartKind.CRADLE_OBELISK));

        assertEquals(256.0D, StructureKind.CRADLE.maxDistanceSquared(3), 0.0D);
        assertEquals(576.0D, StructureKind.CRADLE.maxDistanceSquared(5), 0.0D);
        assertEquals(576.0D, StructureKind.CRADLE.maxDistanceSquared(7), 0.0D);
        assertEquals(1, StructureKind.CRADLE.reach(3));
        assertEquals(2, StructureKind.CRADLE.reach(5));
        assertEquals(3, StructureKind.CRADLE.reach(7));
    }

    @Test
    void surveyMatchesEveryPartAndNeverReadsUnloadedBlocks() {
        for (int size : new int[] { 3, 5, 7 }) {
            for (int orientation = 0; orientation < 4; orientation++) {
                List<StructureRequirement> requirements = StructureKind.CRADLE.requirements(size, orientation);
                FakeView view = new FakeView();
                for (StructureRequirement requirement : requirements) {
                    view.put(
                        10 + requirement.dx(),
                        64 + requirement.dy(),
                        -5 + requirement.dz(),
                        blockFor(requirement.kind()));
                }
                StructureSurvey complete = StructureKind.CRADLE.survey(view, 10, 64, -5, size, orientation);
                assertTrue(complete.complete());
                assertFalse(complete.hasUnloaded());
                assertTrue(
                    complete.missing()
                        .isEmpty());
                for (StructureRequirement requirement : requirements) {
                    assertTrue(complete.present(requirement.index()));
                }
                StructureRequirement first = requirements.get(0);
                int x = 10 + first.dx();
                int y = 64 + first.dy();
                int z = -5 + first.dz();
                view.put(x, y, z, null);
                StructureSurvey missing = StructureKind.CRADLE.survey(view, 10, 64, -5, size, orientation);
                assertFalse(missing.complete());
                assertEquals(
                    1,
                    missing.missing()
                        .size());
                assertSame(
                    first,
                    missing.missing()
                        .get(0));
                view.put(x, y, z, Blocks.stone);
                assertEquals(
                    1,
                    StructureKind.CRADLE.survey(view, 10, 64, -5, size, orientation)
                        .missing()
                        .size());
                view.put(x, y, z, blockFor(first.kind()));
                view.unload(x, y, z);
                StructureSurvey unloaded = StructureKind.CRADLE.survey(view, 10, 64, -5, size, orientation);
                assertTrue(unloaded.hasUnloaded());
                assertFalse(unloaded.complete());
            }
        }
    }

    @Test
    void heldPartRulesAndCoreSizeHelpers() {
        assertSame(StructureKind.CRADLE, StructureKind.ofCore(Cradle.STELLAR_CRADLE));
        assertSame(StructureKind.CRADLE, StructureKind.ofCore(Cradle.BIG_STELLAR_CRADLE));
        assertSame(StructureKind.CRADLE, StructureKind.ofCore(Cradle.HUGE_STELLAR_CRADLE));
        assertEquals(3, StructureKind.CRADLE.sizeOf(Cradle.STELLAR_CRADLE));
        assertEquals(5, StructureKind.CRADLE.sizeOf(Cradle.BIG_STELLAR_CRADLE));
        assertEquals(7, StructureKind.CRADLE.sizeOf(Cradle.HUGE_STELLAR_CRADLE));
        assertEquals(3, new BlockStellarCradle().size());
        assertEquals(5, new BlockGreatCradle(5).size());
        assertEquals(7, new BlockGreatCradle(7).size());
        Item coil = StructurePartKind.CONFINEMENT_COIL.item();
        Item deck = StructurePartKind.CRADLE_DECK.item();
        Item obelisk = StructurePartKind.CRADLE_OBELISK.item();
        assertNotNull(coil);
        assertNotNull(deck);
        assertNotNull(obelisk);
        assertTrue(StructureKind.CRADLE.holdsPart(coil, 3, Cradle.STELLAR_CRADLE));
        assertTrue(StructureKind.CRADLE.holdsPart(deck, 5, Cradle.BIG_STELLAR_CRADLE));
        assertTrue(StructureKind.CRADLE.holdsPart(obelisk, 7, Cradle.HUGE_STELLAR_CRADLE));
        assertFalse(StructureKind.CRADLE.holdsPart(Cradle.blockItem(Cradle.STELLAR_CRADLE), 3, Cradle.STELLAR_CRADLE));
        assertFalse(StructureKind.CRADLE.holdsPart(new Item(), 3, Cradle.STELLAR_CRADLE));
        assertFalse(StructureKind.CRADLE.holdsPart(null, 3, Cradle.STELLAR_CRADLE));
    }

    @Test
    void deckSpotsRotationsAndObeliskMetadataFollowTheOriginal() {
        assertEquals(CradleDeckRules.Spot.CORNER_NW, CradleDeckRules.spotAt(-2, -2, 2));
        assertEquals(CradleDeckRules.Spot.CORNER_NE, CradleDeckRules.spotAt(2, -2, 2));
        assertEquals(CradleDeckRules.Spot.CORNER_SE, CradleDeckRules.spotAt(2, 2, 2));
        assertEquals(CradleDeckRules.Spot.CORNER_SW, CradleDeckRules.spotAt(-2, 2, 2));
        assertEquals(CradleDeckRules.Spot.CROSS_N, CradleDeckRules.spotAt(0, -1, 2));
        assertEquals(CradleDeckRules.Spot.CROSS_S, CradleDeckRules.spotAt(0, 1, 2));
        assertEquals(CradleDeckRules.Spot.CROSS_W, CradleDeckRules.spotAt(-1, 0, 2));
        assertEquals(CradleDeckRules.Spot.CROSS_E, CradleDeckRules.spotAt(1, 0, 2));
        assertEquals(CradleDeckRules.Spot.DIAG, CradleDeckRules.spotAt(1, -1, 2));
        assertEquals(CradleDeckRules.Spot.EDGE_N, CradleDeckRules.spotAt(1, -2, 2));
        assertEquals(CradleDeckRules.Spot.EDGE_E, CradleDeckRules.spotAt(2, 1, 2));
        assertEquals(CradleDeckRules.Spot.EDGE_S, CradleDeckRules.spotAt(-1, 2, 2));
        assertEquals(CradleDeckRules.Spot.EDGE_W, CradleDeckRules.spotAt(-2, -1, 2));
        assertEquals(CradleDeckRules.Spot.GATE_N, CradleDeckRules.spotAt(0, -2, 2));
        assertEquals(CradleDeckRules.Spot.GATE_E, CradleDeckRules.spotAt(2, 0, 2));
        assertEquals(CradleDeckRules.Spot.GATE_S, CradleDeckRules.spotAt(0, 2, 2));
        assertEquals(CradleDeckRules.Spot.GATE_W, CradleDeckRules.spotAt(-2, 0, 2));
        assertEquals(CradleDeckRules.Spot.FIELD_A, CradleDeckRules.spotAt(0, 0, 3));
        assertEquals(CradleDeckRules.Spot.DIAG, CradleDeckRules.spotAt(1, 1, 3));
        assertEquals(CradleDeckRules.Spot.FIELD_A, CradleDeckRules.spotAt(0, 2, 3));
        assertEquals(CradleDeckRules.Spot.FIELD_B, CradleDeckRules.spotAt(1, 2, 3));

        assertEquals("cradle/deck_corner", CradleDeckRules.Spot.CORNER_NW.modelBase());
        assertEquals(0, CradleDeckRules.Spot.CORNER_NW.rotationQuarters());
        assertEquals(1, CradleDeckRules.Spot.CORNER_NE.rotationQuarters());
        assertEquals(2, CradleDeckRules.Spot.CORNER_SE.rotationQuarters());
        assertEquals(3, CradleDeckRules.Spot.CORNER_SW.rotationQuarters());
        assertEquals(3, CradleDeckRules.Spot.GATE_W.rotationQuarters());
        for (CradleDeckRules.Spot spot : CradleDeckRules.Spot.values()) {
            assertTrue(
                spot.modelBase()
                    .startsWith("cradle/deck_"));
            assertSame(spot, CradleDeckRules.Spot.byOrdinal(spot.ordinal()));
        }
        assertSame(CradleDeckRules.Spot.FIELD_A, CradleDeckRules.Spot.byOrdinal(-1));

        int meta = BlockCradleDeck.META_FORMED
            | ((CradleDeckRules.Spot.GATE_E.ordinal() + 1) << BlockCradleDeck.SPOT_SHIFT)
            | BlockCradleDeck.META_GRAND;
        assertTrue(BlockCradleDeck.isFormed(meta));
        assertTrue(BlockCradleDeck.isGrand(meta));
        assertEquals(CradleDeckRules.Spot.GATE_E, BlockCradleDeck.spot(meta));
        assertEquals(CradleDeckRules.Spot.FIELD_A, BlockCradleDeck.spot(0));

        assertTrue(BlockConfinementCoil.isFormed(1));
        assertFalse(BlockConfinementCoil.isFormed(0));
        assertTrue(BlockCradleObelisk.isFormed(1));
        assertTrue(BlockCradleObelisk.isGrand(BlockCradleObelisk.META_GRAND));
        assertEquals(
            BlockCradleObelisk.PART_LOWER,
            BlockCradleObelisk.part(BlockCradleObelisk.PART_LOWER << BlockCradleObelisk.META_PART_SHIFT));
        assertEquals(
            BlockCradleObelisk.PART_UPPER,
            BlockCradleObelisk.part(BlockCradleObelisk.PART_UPPER << BlockCradleObelisk.META_PART_SHIFT));
        assertEquals(BlockCradleObelisk.PART_SINGLE, BlockCradleObelisk.part(0));
    }

    @Test
    void miniSunPlantAndBlockRules() {
        assertTrue(TileEntityMiniSun.plant(new net.minecraft.block.BlockCrops() {}));
        assertTrue(TileEntityMiniSun.plant(new net.minecraft.block.BlockReed() {}));
        assertTrue(TileEntityMiniSun.plant(new net.minecraft.block.BlockNetherWart() {}));
        assertTrue(TileEntityMiniSun.plant(new net.minecraft.block.BlockSapling() {}));
        assertFalse(
            TileEntityMiniSun.plant(new net.minecraft.block.Block(net.minecraft.block.material.Material.rock) {}));
        assertFalse(TileEntityMiniSun.plant(null));
        assertTrue(BlockMiniSun.isLit(BlockMiniSun.META_LIT));
        assertFalse(BlockMiniSun.isLit(0));
        assertEquals(250000, TileEntityMiniSun.CAPACITY);
        assertEquals(1000, TileEntityMiniSun.INPUT);
        assertEquals(20000, TileEntityMiniSun.NET_PER_SECOND);
        assertEquals(16, SunLights.SPAWN_RADIUS, 0.0D);
        assertFalse(SunLights.sunNear(null, 0, 0, 0, 1));
        assertFalse(SunLights.lightsHere(null, 0, 0, 0));
        assertNull(new BlockMiniSun().getCollisionBoundingBoxFromPool(null, 0, 0, 0));
    }

    private static int count(List<StructureRequirement> requirements, StructurePartKind kind) {
        int count = 0;
        for (StructureRequirement requirement : requirements) {
            if (requirement.kind() == kind) {
                count++;
            }
        }
        return count;
    }
}
