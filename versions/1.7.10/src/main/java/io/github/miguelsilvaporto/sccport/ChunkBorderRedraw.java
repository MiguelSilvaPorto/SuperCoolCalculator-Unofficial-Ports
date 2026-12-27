package io.github.miguelsilvaporto.sccport;

/**
 * Finds the cables standing on the four border bands of a loading chunk and asks for only those
 * blocks to be drawn again. Walking through chunks used to mark every chunk border over the full
 * height, even when no cable crossed it.
 */
public final class ChunkBorderRedraw {

    public interface CableProbe {

        boolean isCable(int x, int y, int z);
    }

    public interface Mark {

        void markRange(int x1, int y1, int z1, int x2, int y2, int z2);
    }

    private ChunkBorderRedraw() {}

    public static int markCableBorders(CableProbe probe, Mark mark, int chunkX, int chunkZ) {
        if (probe == null || mark == null) {
            return 0;
        }
        int minX = chunkX << 4;
        int minZ = chunkZ << 4;
        int maxX = minX + 15;
        int maxZ = minZ + 15;
        int marked = 0;
        int[] xColumns = { minX - 1, minX, maxX, maxX + 1 };
        for (int x : xColumns) {
            for (int z = minZ - 1; z <= maxZ + 1; z++) {
                marked += scanColumn(probe, mark, x, z);
            }
        }
        int[] zRows = { minZ - 1, minZ, maxZ, maxZ + 1 };
        for (int z : zRows) {
            for (int x = minX + 1; x <= maxX - 1; x++) {
                marked += scanColumn(probe, mark, x, z);
            }
        }
        return marked;
    }

    private static int scanColumn(CableProbe probe, Mark mark, int x, int z) {
        int count = 0;
        for (int y = 0; y < 256; y++) {
            if (probe.isCable(x, y, z)) {
                mark.markRange(x, y, z, x, y, z);
                count++;
            }
        }
        return count;
    }
}
