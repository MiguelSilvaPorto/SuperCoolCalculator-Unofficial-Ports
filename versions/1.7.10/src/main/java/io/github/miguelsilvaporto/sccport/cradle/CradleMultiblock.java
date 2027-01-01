/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Cradle multiblock rules adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * files star/{StellarCradleBlock,GreatCradleBlock,Multiblock,StellarCradleBlockEntity}.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

import net.minecraft.block.Block;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.crafter.BlockGreatCrafter;
import io.github.miguelsilvaporto.sccport.facade.FacadeLight;
import io.github.miguelsilvaporto.sccport.forge.BlockStarForgeFrame;
import io.github.miguelsilvaporto.sccport.sky.BlockSkyHarvester;
import io.github.miguelsilvaporto.sccport.structure.StructureKind;
import io.github.miguelsilvaporto.sccport.structure.StructurePartKind;
import io.github.miguelsilvaporto.sccport.structure.StructureRequirement;
import io.github.miguelsilvaporto.sccport.structure.StructureSurvey;
import io.github.miguelsilvaporto.sccport.structure.StructureWorld;

/** Formation, coordinates and part metadata rules of the small and great Stellar Cradles. */
public final class CradleMultiblock {

    private CradleMultiblock() {}

    public static int reach(int size) {
        return CradleCore.normalizeSize(size) / 2;
    }

    public static int pillarHeight(int size) {
        return CradleCore.normalizeSize(size) >= 5 ? 2 : 1;
    }

    public static CradleWorld.Formation survey(World world, int x, int y, int z, int size) {
        int normalized = CradleCore.normalizeSize(size);
        StructureSurvey shared = StructureKind.CRADLE.survey(StructureWorld.of(world), x, y, z, normalized);
        if (shared.hasUnloaded()) {
            return CradleWorld.Formation.unknown();
        }
        int reach = normalized / 2;
        boolean blocked = normalized > 3 && blockedByOther(world, x, y, z, reach);
        int missingDecks = shared.missingCount(StructurePartKind.CRADLE_DECK);
        int missingPillars = shared.missingCount(StructurePartKind.CRADLE_OBELISK);
        boolean formed = shared.complete() && !blocked;
        boolean clear = isClear(
            world,
            x,
            y,
            z,
            CradleCore.normalizeSize(normalized) >= 7 ? 4 : (normalized >= 5 ? 3 : 2));
        return CradleWorld.Formation.of(formed, clear, missingDecks, missingPillars, blocked);
    }

    public static boolean isClear(World world, int x, int y, int z, int height) {
        if (world == null) {
            return false;
        }
        for (int dy = 1; dy <= height; dy++) {
            if (!world.blockExists(x, y + dy, z)) {
                return false;
            }
            Block block = world.getBlock(x, y + dy, z);
            if (block != null && block.getCollisionBoundingBoxFromPool(world, x, y + dy, z) != null) {
                return false;
            }
        }
        return true;
    }

    public static boolean blockedByOther(World world, int x, int y, int z, int reach) {
        if (world == null) {
            return false;
        }
        int scan = reach + 2;
        for (int dx = -scan; dx <= scan; dx++) {
            for (int dz = -scan; dz <= scan; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                int bx = x + dx;
                int bz = z + dz;
                if (!world.blockExists(bx, y, bz)) {
                    continue;
                }
                Block block = world.getBlock(bx, y, bz);
                int otherSize = 0;
                if (block instanceof BlockStellarCradle) {
                    otherSize = ((BlockStellarCradle) block).size();
                } else if (block instanceof BlockGreatCrafter) {
                    otherSize = ((BlockGreatCrafter) block).size();
                } else if (block instanceof BlockSkyHarvester) {
                    int size = ((BlockSkyHarvester) block).harvesterSize();
                    if (size > 1) {
                        otherSize = size;
                    }
                }
                if (otherSize > 3) {
                    int limit = reach + CradleCore.normalizeSize(otherSize) / 2;
                    if (Math.abs(dx) <= limit && Math.abs(dz) <= limit) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    public static void applyFormed(World world, int x, int y, int z, int size, boolean formed) {
        applyFormed(world, x, y, z, size, formed, true);
    }

    /** Clears the formed bits of all parts without touching the core block (used when it breaks). */
    public static void unformParts(World world, int x, int y, int z, int size) {
        applyFormed(world, x, y, z, size, false, false);
    }

    private static void applyFormed(World world, int x, int y, int z, int size, boolean formed, boolean touchCore) {
        if (world == null) {
            return;
        }
        int normalized = CradleCore.normalizeSize(size);
        int reach = normalized / 2;
        int height = pillarHeight(normalized);
        for (StructureRequirement requirement : StructureKind.CRADLE.requirements(normalized)) {
            int bx = x + requirement.dx();
            int by = y + requirement.dy();
            int bz = z + requirement.dz();
            if (!world.blockExists(bx, by, bz)) {
                continue;
            }
            Block block = world.getBlock(bx, by, bz);
            StructurePartKind kind = requirement.kind();
            if (kind == StructurePartKind.STAR_FORGE_FRAME) {
                if (block instanceof BlockStarForgeFrame) {
                    int meta = world.getBlockMetadata(bx, by, bz);
                    int next = formed ? meta | BlockStarForgeFrame.META_FORMED
                        : meta & ~BlockStarForgeFrame.META_FORMED;
                    if (next != meta) {
                        world.setBlockMetadataWithNotify(bx, by, bz, next, 2);
                        io.github.miguelsilvaporto.sccport.storage.NetworkCache.invalidate(world);
                        FacadeLight.refresh(world, bx, by, bz);
                    }
                }
            } else if (kind == StructurePartKind.CONFINEMENT_COIL) {
                if (block instanceof BlockConfinementCoil) {
                    BlockConfinementCoil.setFormed(world, bx, by, bz, formed);
                }
            } else if (kind == StructurePartKind.CRADLE_DECK) {
                if (block instanceof BlockCradleDeck) {
                    CradleDeckRules.arrange(world, bx, by, bz, requirement.dx(), requirement.dz(), reach, formed);
                }
            } else if (kind == StructurePartKind.CRADLE_OBELISK) {
                if (block instanceof BlockCradleObelisk) {
                    BlockCradleObelisk.arrange(world, bx, by, bz, requirement.dy(), height, reach, formed);
                }
            }
        }
        if (touchCore) {
            BlockStellarCradle.setFormed(world, x, y, z, formed);
        }
    }

    /** Finds the cradle core within one block below and one block sideways (coils and frames). */
    public static int[] coreNear(World world, int x, int y, int z) {
        if (world == null) {
            return null;
        }
        for (int dy = 0; dy >= -1; dy--) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int cx = x + dx;
                    int cy = y + dy;
                    int cz = z + dz;
                    if (!world.blockExists(cx, cy, cz)) {
                        continue;
                    }
                    if (world.getBlock(cx, cy, cz) instanceof BlockStellarCradle) {
                        return new int[] { cx, cy, cz };
                    }
                }
            }
        }
        return null;
    }

    /** Core of the great cradle whose deck this formed deck block belongs to, or null. */
    public static int[] coreForDeck(World world, int x, int y, int z) {
        if (world == null || !world.blockExists(x, y, z)) {
            return null;
        }
        Block block = world.getBlock(x, y, z);
        if (!(block instanceof BlockCradleDeck) || !BlockCradleDeck.isFormed(world.getBlockMetadata(x, y, z))) {
            return null;
        }
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                int cx = x + dx;
                int cz = z + dz;
                if (!world.blockExists(cx, y, cz)) {
                    continue;
                }
                Block core = world.getBlock(cx, y, cz);
                if (core instanceof BlockGreatCradle) {
                    int reach = reach(((BlockStellarCradle) core).size());
                    if (Math.abs(dx) <= reach && Math.abs(dz) <= reach) {
                        return new int[] { cx, y, cz };
                    }
                }
            }
        }
        return null;
    }

    /** Core of the great cradle whose obelisk this formed obelisk block belongs to, or null. */
    public static int[] coreForPillar(World world, int x, int y, int z) {
        if (world == null || !world.blockExists(x, y, z)) {
            return null;
        }
        Block block = world.getBlock(x, y, z);
        if (!(block instanceof BlockCradleObelisk) || !BlockCradleObelisk.isFormed(world.getBlockMetadata(x, y, z))) {
            return null;
        }
        for (int dy = 1; dy <= 2; dy++) {
            for (int reach = 1; reach <= 3; reach++) {
                if (dy > pillarHeight(reach * 2 + 1)) {
                    continue;
                }
                for (int sx = -1; sx <= 1; sx += 2) {
                    for (int sz = -1; sz <= 1; sz += 2) {
                        int cx = x + sx * reach;
                        int cy = y - dy;
                        int cz = z + sz * reach;
                        if (!world.blockExists(cx, cy, cz)) {
                            continue;
                        }
                        Block core = world.getBlock(cx, cy, cz);
                        if (core instanceof BlockGreatCradle && reach(((BlockStellarCradle) core).size()) == reach) {
                            return new int[] { cx, cy, cz };
                        }
                    }
                }
            }
        }
        return null;
    }
}
