/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Multiblock survey for the Big and Huge Calculation Crafters, adapted from Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX), star/Multiblock.java, MultiblockDeckBlock.java and
 * MultiblockPillarBlock.java. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.crafter;

import net.minecraft.block.Block;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

/** Pure survey/apply rules; never loads chunks. */
public final class Multiblock {

    private Multiblock() {}

    /** Minimal read view so the survey can be unit-tested without a World. */
    public interface View {

        boolean loaded(int x, int y, int z);

        Block block(int x, int y, int z);

        int meta(int x, int y, int z);

        TileEntity tile(int x, int y, int z);
    }

    /** A view that can also write the FORMED bit back to the parts. */
    public interface MutableView extends View {

        void setMeta(int x, int y, int z, int meta);
    }

    public static View worldView(final World world) {
        return new View() {

            @Override
            public boolean loaded(int x, int y, int z) {
                return world != null && world.blockExists(x, y, z);
            }

            @Override
            public Block block(int x, int y, int z) {
                return loaded(x, y, z) ? world.getBlock(x, y, z) : null;
            }

            @Override
            public int meta(int x, int y, int z) {
                return loaded(x, y, z) ? world.getBlockMetadata(x, y, z) : 0;
            }

            @Override
            public TileEntity tile(int x, int y, int z) {
                return loaded(x, y, z) ? world.getTileEntity(x, y, z) : null;
            }
        };
    }

    public static MutableView worldMutableView(final World world) {
        return new MutableView() {

            @Override
            public boolean loaded(int x, int y, int z) {
                return world != null && world.blockExists(x, y, z);
            }

            @Override
            public Block block(int x, int y, int z) {
                return loaded(x, y, z) ? world.getBlock(x, y, z) : null;
            }

            @Override
            public int meta(int x, int y, int z) {
                return loaded(x, y, z) ? world.getBlockMetadata(x, y, z) : 0;
            }

            @Override
            public TileEntity tile(int x, int y, int z) {
                return loaded(x, y, z) ? world.getTileEntity(x, y, z) : null;
            }

            @Override
            public void setMeta(int x, int y, int z, int meta) {
                if (loaded(x, y, z)) {
                    world.setBlockMetadataWithNotify(x, y, z, meta, 2);
                }
            }
        };
    }

    public static int reach(int size) {
        return Math.max(1, size / 2);
    }

    public static int pillarHeight(int size) {
        return reach(size);
    }

    public static final class Survey {

        private final boolean complete;
        private final int latticePresent;
        private final int latticeTotal;
        private final int spirePresent;
        private final int spireTotal;
        private final boolean blocked;
        private final int missingX, missingY, missingZ;
        private final boolean hasMissing;

        private Survey(boolean complete, int latticePresent, int latticeTotal, int spirePresent, int spireTotal,
            boolean blocked, boolean hasMissing, int missingX, int missingY, int missingZ) {
            this.complete = complete;
            this.latticePresent = latticePresent;
            this.latticeTotal = latticeTotal;
            this.spirePresent = spirePresent;
            this.spireTotal = spireTotal;
            this.blocked = blocked;
            this.hasMissing = hasMissing;
            this.missingX = missingX;
            this.missingY = missingY;
            this.missingZ = missingZ;
        }

        public boolean complete() {
            return complete;
        }

        public int latticePresent() {
            return latticePresent;
        }

        public int latticeMissing() {
            return Math.max(0, latticeTotal - latticePresent);
        }

        public int latticeTotal() {
            return latticeTotal;
        }

        public int spirePresent() {
            return spirePresent;
        }

        public int spireMissing() {
            return Math.max(0, spireTotal - spirePresent);
        }

        public int spireTotal() {
            return spireTotal;
        }

        public boolean blocked() {
            return blocked;
        }

        public boolean hasMissing() {
            return hasMissing;
        }

        public int missingX() {
            return missingX;
        }

        public int missingY() {
            return missingY;
        }

        public int missingZ() {
            return missingZ;
        }

        public String missingText() {
            return hasMissing ? missingX + ", " + missingY + ", " + missingZ : "";
        }
    }

    /**
     * Surveys the structure around a core. Returns null when any needed chunk is not loaded, as
     * the original did; nothing must change in that case.
     */
    public static Survey survey(View world, int x, int y, int z, int size) {
        if (world == null || size < 3) {
            return null;
        }
        int reach = reach(size);
        int pillar = pillarHeight(size);
        // Check loaded chunks for the whole footprint first.
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                if (!world.loaded(x + dx, y, z + dz)) {
                    return null;
                }
            }
        }
        for (int cornerX = -reach; cornerX <= reach; cornerX += reach * 2) {
            for (int cornerZ = -reach; cornerZ <= reach; cornerZ += reach * 2) {
                for (int dy = 1; dy <= pillar; dy++) {
                    if (!world.loaded(x + cornerX, y + dy, z + cornerZ)) {
                        return null;
                    }
                }
            }
        }

        boolean blocked = false;
        int scan = reach + 2;
        for (int dx = -scan; dx <= scan && !blocked; dx++) {
            for (int dz = -scan; dz <= scan; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                int cx = x + dx;
                int cz = z + dz;
                if (!world.loaded(cx, y, cz)) {
                    continue;
                }
                Block block = world.block(cx, y, cz);
                if (block instanceof BlockGreatCrafter) {
                    int otherReach = reach(((BlockGreatCrafter) block).size());
                    if (Math.abs(dx) <= reach + otherReach && Math.abs(dz) <= reach + otherReach) {
                        blocked = true;
                        break;
                    }
                }
            }
        }

        int latticeTotal = (2 * reach + 1) * (2 * reach + 1) - 1;
        int latticePresent = 0;
        boolean hasMissing = false;
        int missX = 0, missY = 0, missZ = 0;
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                Block block = world.block(x + dx, y, z + dz);
                if (block instanceof BlockCrafterLattice) {
                    latticePresent++;
                } else if (!hasMissing) {
                    hasMissing = true;
                    missX = x + dx;
                    missY = y;
                    missZ = z + dz;
                }
            }
        }
        int spireTotal = pillar * 4;
        int spirePresent = 0;
        int[] corners = { -reach, reach };
        for (int cx : corners) {
            for (int cz : corners) {
                for (int dy = 1; dy <= pillar; dy++) {
                    Block block = world.block(x + cx, y + dy, z + cz);
                    if (block instanceof BlockCrafterSpire) {
                        spirePresent++;
                    } else if (!hasMissing) {
                        hasMissing = true;
                        missX = x + cx;
                        missY = y + dy;
                        missZ = z + cz;
                    }
                }
            }
        }
        boolean complete = !blocked && latticePresent == latticeTotal && spirePresent == spireTotal;
        return new Survey(
            complete,
            latticePresent,
            latticeTotal,
            spirePresent,
            spireTotal,
            blocked,
            hasMissing,
            missX,
            missY,
            missZ);
    }

    /** Sets or clears the FORMED bit on every lattice and spire of a structure. */
    public static void applyFormed(World world, int x, int y, int z, int size, boolean formed) {
        if (world == null) {
            return;
        }
        applyFormed(worldMutableView(world), x, y, z, size, formed);
    }

    /** Pure part of {@link #applyFormed(World, int, int, int, int, boolean)} for tests. */
    public static void applyFormed(MutableView world, int x, int y, int z, int size, boolean formed) {
        if (world == null || size < 3) {
            return;
        }
        int reach = reach(size);
        int pillar = pillarHeight(size);
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                setPartMeta(world, x + dx, y, z + dz, formed);
            }
        }
        int[] corners = { -reach, reach };
        for (int cx : corners) {
            for (int cz : corners) {
                for (int dy = 1; dy <= pillar; dy++) {
                    setPartMeta(world, x + cx, y + dy, z + cz, formed);
                }
            }
        }
    }

    private static void setPartMeta(MutableView world, int x, int y, int z, boolean formed) {
        if (!world.loaded(x, y, z)) {
            return;
        }
        Block block = world.block(x, y, z);
        if (!(block instanceof BlockCrafterLattice) && !(block instanceof BlockCrafterSpire)) {
            return;
        }
        int meta = world.meta(x, y, z);
        int next = formed ? meta | CrafterMeta.FORMED : meta & ~CrafterMeta.FORMED;
        if (next != meta) {
            world.setMeta(x, y, z, next);
        }
    }

    public static void soundFormed(World world, int x, int y, int z, boolean formed) {
        if (world == null || world.isRemote) {
            return;
        }
        float pitch = formed ? 0.8F : 1.3F;
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "random.levelup", 0.8F, pitch);
    }

    /** Finds the core controlling a formed lattice or spire, or null. Never loads chunks. */
    public static TileEntityGreatCrafter coreFor(World world, int x, int y, int z) {
        if (world == null || !world.blockExists(x, y, z)) {
            return null;
        }
        Block self = world.getBlock(x, y, z);
        int selfMeta = world.getBlockMetadata(x, y, z);
        if (!CrafterMeta.formed(selfMeta)) {
            return null;
        }
        if (self instanceof BlockCrafterLattice) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (dx == 0 && dz == 0) {
                        continue;
                    }
                    TileEntityGreatCrafter core = coreAt(world, x + dx, y, z + dz);
                    if (core == null) {
                        continue;
                    }
                    int reach = reach(core.size());
                    if (Math.abs(dx) <= reach && Math.abs(dz) <= reach) {
                        return core;
                    }
                }
            }
            return null;
        }
        if (self instanceof BlockCrafterSpire) {
            for (int dy = -1; dy >= -2; dy--) {
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        TileEntityGreatCrafter core = coreAt(world, x + dx, y + dy, z + dz);
                        if (core == null) {
                            continue;
                        }
                        int reach = reach(core.size());
                        int pillar = pillarHeight(core.size());
                        if (Math.abs(dx) == reach && Math.abs(dz) == reach && -dy >= 1 && -dy <= pillar) {
                            return core;
                        }
                    }
                }
            }
        }
        return null;
    }

    private static TileEntityGreatCrafter coreAt(World world, int x, int y, int z) {
        if (!world.blockExists(x, y, z)) {
            return null;
        }
        Block block = world.getBlock(x, y, z);
        if (!(block instanceof BlockGreatCrafter)) {
            return null;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        return tile instanceof TileEntityGreatCrafter ? (TileEntityGreatCrafter) tile : null;
    }
}
