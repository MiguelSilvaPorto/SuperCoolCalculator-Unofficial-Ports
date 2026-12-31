package io.github.miguelsilvaporto.sccport.facade;

import net.minecraft.block.Block;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.IBlockAccess;

/**
 * What a block looks like to the glass beside it: a covered cable looks like its facade. Real glass asks
 * this, so that no frame stands between glass and a cable with a facade of the same glass.
 */
public final class FacadeGlass {

    private FacadeGlass() {}

    private static FacadeHost coveredAt(IBlockAccess world, int x, int y, int z) {
        Block block = world.getBlock(x, y, z);
        if (block == null || !block.hasTileEntity(world.getBlockMetadata(x, y, z))) {
            return null;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        return tile instanceof FacadeHost && ((FacadeHost) tile).hasFacade() ? (FacadeHost) tile : null;
    }

    /** The block shown at this place: the facade of a covered cable, otherwise the block itself. */
    public static Block shownBlock(IBlockAccess world, int x, int y, int z) {
        FacadeHost host = coveredAt(world, x, y, z);
        return host == null ? world.getBlock(x, y, z) : host.facadeBlock();
    }

    /** The metadata that belongs to {@link #shownBlock}. */
    public static int shownMeta(IBlockAccess world, int x, int y, int z) {
        FacadeHost host = coveredAt(world, x, y, z);
        return host == null ? world.getBlockMetadata(x, y, z) : host.facadeMeta();
    }

    /** True when a covered cable stands there and looks exactly like this block. */
    public static boolean looksLike(IBlockAccess world, int x, int y, int z, Block block, int meta) {
        FacadeHost host = coveredAt(world, x, y, z);
        return host != null && host.facadeBlock() == block && host.facadeMeta() == meta;
    }
}
