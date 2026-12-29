/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Shared multiblock definitions used by the server surveys and by the ghost preview, adapted
 * from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), star/{StarForgeBlockEntity,
 * GreatHarvester,SkyHarvesterBlockEntity,Multiblock,GreatCrafterBlockEntity}.java and
 * client/star/{StarForgeRenderer,GreatHarvesterRenderer,GreatCrafterRenderer}.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.structure;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.block.Block;
import net.minecraft.item.Item;

import io.github.miguelsilvaporto.sccport.assembly.CrafterAssembly;
import io.github.miguelsilvaporto.sccport.assembly.HarvesterAssembly;
import io.github.miguelsilvaporto.sccport.cradle.BlockStellarCradle;
import io.github.miguelsilvaporto.sccport.cradle.CradleCore;
import io.github.miguelsilvaporto.sccport.crafter.BlockGreatCrafter;
import io.github.miguelsilvaporto.sccport.forge.BlockStarForge;
import io.github.miguelsilvaporto.sccport.sky.BlockSkyHarvester;
import io.github.miguelsilvaporto.sccport.sky.Sky;

/**
 * One shared definition for every multiblock of the port's star machines. Server recognition
 * and the client ghost list both call {@link #survey(StructureView, int, int, int, int, int)},
 * so they can never disagree about which parts are missing.
 */
public enum StructureKind {

    STAR_FORGE {

        @Override
        public int normalizedSize(int size) {
            return 0;
        }

        @Override
        public int reach(int size) {
            return 1;
        }

        @Override
        public double maxDistanceSquared(int size) {
            return 256.0D;
        }

        @Override
        boolean holdsCoreItem() {
            return false;
        }

        @Override
        List<StructureRequirement> build(int size, int orientation) {
            Builder builder = new Builder(orientation);
            int[][] corners = { { -1, -1 }, { 1, -1 }, { 1, 1 }, { -1, 1 } };
            int[] cornerFrame = new int[4];
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0) {
                        continue;
                    }
                    int index = builder.add(StructurePartKind.STAR_FORGE_FRAME, dx, 0, dz, true, 1.0F, -1);
                    for (int corner = 0; corner < corners.length; corner++) {
                        if (corners[corner][0] == dx && corners[corner][1] == dz) {
                            cornerFrame[corner] = index;
                        }
                    }
                }
            }
            for (int corner = 0; corner < corners.length; corner++) {
                builder.add(
                    StructurePartKind.FOCUS_PYLON,
                    corners[corner][0],
                    1,
                    corners[corner][1],
                    false,
                    0.8F,
                    cornerFrame[corner]);
            }
            return builder.list;
        }
    },

    SKY_HARVESTER {

        @Override
        public int normalizedSize(int size) {
            return HarvesterAssembly.normalizedSize(size);
        }

        @Override
        public int reach(int size) {
            return HarvesterAssembly.reach(normalizedSize(size));
        }

        @Override
        public double maxDistanceSquared(int size) {
            return 576.0D;
        }

        @Override
        boolean holdsCoreItem() {
            return true;
        }

        @Override
        List<StructureRequirement> build(int size, int orientation) {
            Builder builder = new Builder(orientation);
            int normalized = normalizedSize(size);
            if (normalized <= 1) {
                int masts = HarvesterAssembly.masts(normalized);
                for (int i = 1; i <= masts; i++) {
                    builder.add(StructurePartKind.HARVESTER_MAST, 0, i, 0, true, 0.85F, -1);
                }
                return builder.list;
            }
            int reach = HarvesterAssembly.reach(normalized);
            for (int dx = -reach; dx <= reach; dx++) {
                for (int dz = -reach; dz <= reach; dz++) {
                    if (dx == 0 && dz == 0) {
                        continue;
                    }
                    builder.add(StructurePartKind.HARVESTER_MIRROR, dx, 0, dz, true, 1.0F, -1);
                }
            }
            int masts = HarvesterAssembly.masts(normalized);
            for (int i = 1; i <= masts; i++) {
                builder.add(StructurePartKind.HARVESTER_MAST, 0, i, 0, true, 0.85F, -1);
            }
            return builder.list;
        }
    },

    GREAT_CRAFTER {

        @Override
        public int normalizedSize(int size) {
            return CrafterAssembly.normalizedSize(size);
        }

        @Override
        public int reach(int size) {
            return CrafterAssembly.reach(normalizedSize(size));
        }

        @Override
        public double maxDistanceSquared(int size) {
            return 576.0D;
        }

        @Override
        boolean holdsCoreItem() {
            return true;
        }

        @Override
        List<StructureRequirement> build(int size, int orientation) {
            Builder builder = new Builder(orientation);
            int normalized = normalizedSize(size);
            int reach = CrafterAssembly.reach(normalized);
            int pillarHeight = CrafterAssembly.pillarHeight(normalized);
            for (int dx = -reach; dx <= reach; dx++) {
                for (int dz = -reach; dz <= reach; dz++) {
                    if (dx == 0 && dz == 0) {
                        continue;
                    }
                    builder.add(StructurePartKind.CRAFTER_LATTICE, dx, 0, dz, true, 1.0F, -1);
                }
            }
            int[] corners = { -reach, reach };
            for (int cx : corners) {
                for (int cz : corners) {
                    for (int dy = 1; dy <= pillarHeight; dy++) {
                        builder.add(StructurePartKind.CRAFTER_SPIRE, cx, dy, cz, true, 0.85F, -1);
                    }
                }
            }
            return builder.list;
        }
    },

    CRADLE {

        @Override
        public int normalizedSize(int size) {
            return CradleCore.normalizeSize(size);
        }

        @Override
        public int reach(int size) {
            return CradleCore.normalizeSize(size) / 2;
        }

        @Override
        public double maxDistanceSquared(int size) {
            return CradleCore.normalizeSize(size) > 3 ? 576.0D : 256.0D;
        }

        @Override
        boolean holdsCoreItem() {
            return false;
        }

        @Override
        List<StructureRequirement> build(int size, int orientation) {
            Builder builder = new Builder(orientation);
            int normalized = CradleCore.normalizeSize(size);
            int reach = normalized / 2;
            if (normalized <= 3) {
                int[][] frameIndex = new int[3][3];
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dz == 0) {
                            continue;
                        }
                        frameIndex[dx + 1][dz + 1] = builder
                            .add(StructurePartKind.STAR_FORGE_FRAME, dx, 0, dz, true, 1.0F, -1);
                    }
                }
                for (int[] corner : new int[][] { { -1, -1 }, { 1, -1 }, { 1, 1 }, { -1, 1 } }) {
                    builder.add(
                        StructurePartKind.CONFINEMENT_COIL,
                        corner[0],
                        1,
                        corner[1],
                        true,
                        0.8F,
                        frameIndex[corner[0] + 1][corner[1] + 1]);
                }
                return builder.list;
            }
            int[][] deckIndex = new int[2 * reach + 1][2 * reach + 1];
            for (int dx = -reach; dx <= reach; dx++) {
                for (int dz = -reach; dz <= reach; dz++) {
                    if (dx == 0 && dz == 0) {
                        continue;
                    }
                    deckIndex[dx + reach][dz + reach] = builder
                        .add(StructurePartKind.CRADLE_DECK, dx, 0, dz, true, 1.0F, -1);
                }
            }
            int height = normalized >= 5 ? 2 : 1;
            for (int cx : new int[] { -reach, reach }) {
                for (int cz : new int[] { -reach, reach }) {
                    int support = deckIndex[cx + reach][cz + reach];
                    for (int dy = 1; dy <= height; dy++) {
                        builder.add(StructurePartKind.CRADLE_OBELISK, cx, dy, cz, true, 0.9F, dy == 1 ? support : -1);
                    }
                }
            }
            return builder.list;
        }
    };

    private final Map<Long, List<StructureRequirement>> requirementCache = new ConcurrentHashMap<Long, List<StructureRequirement>>();

    /** The kind whose core block this is, or null for a block that is not a multiblock core. */
    public static StructureKind ofCore(Block block) {
        if (block instanceof BlockStarForge) {
            return STAR_FORGE;
        }
        if (block instanceof BlockSkyHarvester) {
            return SKY_HARVESTER;
        }
        if (block instanceof BlockGreatCrafter) {
            return GREAT_CRAFTER;
        }
        if (block instanceof BlockStellarCradle) {
            return CRADLE;
        }
        return null;
    }

    /** Size needed by this kind for the placed core block; Star Forge has no size and returns 0. */
    public int sizeOf(Block block) {
        if (this == STAR_FORGE) {
            return 0;
        }
        if (this == SKY_HARVESTER) {
            return block instanceof BlockSkyHarvester ? ((BlockSkyHarvester) block).harvesterSize() : 1;
        }
        if (this == CRADLE) {
            return block instanceof BlockStellarCradle ? ((BlockStellarCradle) block).size() : 3;
        }
        return block instanceof BlockGreatCrafter ? ((BlockGreatCrafter) block).size() : 3;
    }

    public abstract int normalizedSize(int size);

    public abstract int reach(int size);

    public abstract double maxDistanceSquared(int size);

    abstract boolean holdsCoreItem();

    abstract List<StructureRequirement> build(int size, int orientation);

    /**
     * Requirements for one size and horizontal orientation (0..3, quarter turns clockwise around
     * Y). All ported structures are 4-fold symmetric and have no facing metadata, so the set of
     * offsets is identical for all orientations, but the rotation is applied to each offset.
     */
    public List<StructureRequirement> requirements(int size, int orientation) {
        int normalized = normalizedSize(size);
        int turns = orientation & 3;
        long key = ((long) normalized << 2) | (long) turns;
        Long boxed = Long.valueOf(key);
        List<StructureRequirement> cached = requirementCache.get(boxed);
        if (cached != null) {
            return cached;
        }
        List<StructureRequirement> built = Collections.unmodifiableList(build(normalized, turns));
        List<StructureRequirement> previous = requirementCache.putIfAbsent(boxed, built);
        return previous != null ? previous : built;
    }

    public List<StructureRequirement> requirements(int size) {
        return requirements(size, 0);
    }

    /** Unique part kinds in definition order; the held-item check and the tests use this set. */
    public List<StructurePartKind> partKinds(int size) {
        List<StructurePartKind> kinds = new ArrayList<StructurePartKind>();
        for (StructureRequirement requirement : requirements(size, 0)) {
            if (!kinds.contains(requirement.kind())) {
                kinds.add(requirement.kind());
            }
        }
        return kinds;
    }

    /** True when the held item is one of this kind's part items or (for Sky/Crafter) its core item. */
    public boolean holdsPart(Item held, int size, Block coreBlock) {
        if (held == null) {
            return false;
        }
        StructurePartKind lastKind = null;
        for (StructureRequirement requirement : requirements(size, 0)) {
            StructurePartKind kind = requirement.kind();
            if (kind == lastKind) {
                continue;
            }
            lastKind = kind;
            Item part = kind.item();
            if (part != null && part == held) {
                return true;
            }
        }
        if (!holdsCoreItem() || coreBlock == null) {
            return false;
        }
        Item coreItem = coreBlock instanceof BlockSkyHarvester ? Sky.blockItem(coreBlock)
            : Item.getItemFromBlock(coreBlock);
        return coreItem != null && coreItem == held;
    }

    public StructureSurvey survey(StructureView view, int x, int y, int z, int size) {
        return survey(view, x, y, z, size, 0);
    }

    /** Surveys the structure through the same definition used by the ghosts and the hint. */
    public StructureSurvey survey(StructureView view, int x, int y, int z, int size, int orientation) {
        int normalized = normalizedSize(size);
        List<StructureRequirement> requirements = requirements(normalized, orientation & 3);
        StructureView safeView = view == null ? StructureWorld.of(null) : view;
        boolean[] present = new boolean[requirements.size()];
        List<StructureRequirement> missing = new ArrayList<StructureRequirement>();
        int requiredMissing = 0;
        boolean hasUnloaded = false;
        for (StructureRequirement requirement : requirements) {
            int bx = x + requirement.dx();
            int by = y + requirement.dy();
            int bz = z + requirement.dz();
            boolean okay = false;
            if (!safeView.loaded(bx, by, bz)) {
                hasUnloaded = true;
            } else {
                Block block = safeView.block(bx, by, bz);
                okay = requirement.kind()
                    .matches(block);
            }
            if (okay) {
                present[requirement.index()] = true;
            } else {
                missing.add(requirement);
                if (requirement.required()) {
                    requiredMissing++;
                }
            }
        }
        return new StructureSurvey(requirements, present, missing, requiredMissing, hasUnloaded);
    }

    public static int rotateX(int dx, int dz, int orientation) {
        switch (orientation & 3) {
            case 1:
                return -dz;
            case 2:
                return -dx;
            case 3:
                return dz;
            default:
                return dx;
        }
    }

    public static int rotateZ(int dx, int dz, int orientation) {
        switch (orientation & 3) {
            case 1:
                return dx;
            case 2:
                return -dz;
            case 3:
                return -dx;
            default:
                return dz;
        }
    }

    private static final class Builder {

        private final int orientation;
        private final List<StructureRequirement> list = new ArrayList<StructureRequirement>();

        Builder(int orientation) {
            this.orientation = orientation & 3;
        }

        int add(StructurePartKind kind, int dx, int dy, int dz, boolean required, float alphaScale, int supportIndex) {
            int index = list.size();
            list.add(
                new StructureRequirement(
                    index,
                    kind,
                    rotateX(dx, dz, orientation),
                    dy,
                    rotateZ(dx, dz, orientation),
                    required,
                    alphaScale,
                    supportIndex));
            return index;
        }
    }
}
