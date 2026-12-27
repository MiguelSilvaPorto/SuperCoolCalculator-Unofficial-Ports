package io.github.miguelsilvaporto.sccport.distributor.client;

import io.github.miguelsilvaporto.sccport.distributor.TileEntityStellarDistributor;

/** Client-only overlay state: which distributor window is open and which overlays are pinned. */
public final class DistributorClientState {

    public static boolean hasOpen;
    public static int openDim;
    public static int openX;
    public static int openY;
    public static int openZ;

    public static boolean hasPinnedLinks;
    public static int pinnedLinksDim;
    public static int pinnedLinksX;
    public static int pinnedLinksY;
    public static int pinnedLinksZ;

    public static boolean hasPinnedRange;
    public static int pinnedRangeDim;
    public static int pinnedRangeX;
    public static int pinnedRangeY;
    public static int pinnedRangeZ;

    private DistributorClientState() {}

    public static void open(TileEntityStellarDistributor tile) {
        if (tile == null) {
            return;
        }
        hasOpen = true;
        openDim = dimension(tile);
        openX = tile.xCoord;
        openY = tile.yCoord;
        openZ = tile.zCoord;
    }

    public static void close(TileEntityStellarDistributor tile) {
        if (tile == null || !matches(hasOpen, openDim, openX, openY, openZ, tile)) {
            return;
        }
        hasOpen = false;
    }

    public static boolean pinnedLinks(TileEntityStellarDistributor tile) {
        return tile != null && matches(hasPinnedLinks, pinnedLinksDim, pinnedLinksX, pinnedLinksY, pinnedLinksZ, tile);
    }

    public static boolean pinnedRange(TileEntityStellarDistributor tile) {
        return tile != null && matches(hasPinnedRange, pinnedRangeDim, pinnedRangeX, pinnedRangeY, pinnedRangeZ, tile);
    }

    public static void togglePinnedLinks(TileEntityStellarDistributor tile) {
        if (tile == null) {
            return;
        }
        if (pinnedLinks(tile)) {
            hasPinnedLinks = false;
            return;
        }
        hasPinnedLinks = true;
        pinnedLinksDim = dimension(tile);
        pinnedLinksX = tile.xCoord;
        pinnedLinksY = tile.yCoord;
        pinnedLinksZ = tile.zCoord;
    }

    public static void togglePinnedRange(TileEntityStellarDistributor tile) {
        if (tile == null) {
            return;
        }
        if (pinnedRange(tile)) {
            hasPinnedRange = false;
            return;
        }
        hasPinnedRange = true;
        pinnedRangeDim = dimension(tile);
        pinnedRangeX = tile.xCoord;
        pinnedRangeY = tile.yCoord;
        pinnedRangeZ = tile.zCoord;
    }

    private static boolean matches(boolean flag, int dim, int x, int y, int z, TileEntityStellarDistributor tile) {
        return flag && tile != null
            && tile.xCoord == x
            && tile.yCoord == y
            && tile.zCoord == z
            && dimension(tile) == dim;
    }

    private static int dimension(TileEntityStellarDistributor tile) {
        if (tile == null || tile.getWorldObj() == null || tile.getWorldObj().provider == null) {
            return 0;
        }
        return tile.getWorldObj().provider.dimensionId;
    }
}
