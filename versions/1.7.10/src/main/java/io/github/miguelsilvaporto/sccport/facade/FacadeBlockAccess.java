/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Facade view adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * client/FacadeLevelView.java and network/FacadeShell.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.facade;

import net.minecraft.block.Block;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.util.ForgeDirection;

import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.TileEntityCable;

/**
 * Read-only world view in which every covered cable appears as its facade. It is created per
 * lookup and keeps no mutable shared state, so chunk rendering threads and chunk-border caches
 * can use it safely. Mods asking the world for icons, connected textures, opacity or a block
 * entity at a facade position see the facade instead of the cable underneath.
 */
public final class FacadeBlockAccess implements IBlockAccess {

    private final IBlockAccess delegate;

    private FacadeBlockAccess(IBlockAccess delegate) {
        this.delegate = delegate;
    }

    public static IBlockAccess of(IBlockAccess world) {
        if (world == null || world instanceof FacadeBlockAccess) {
            return world;
        }
        return new FacadeBlockAccess(world);
    }

    /** Finds the cable tile under a raw or already wrapped view. */
    public static TileEntityCable cableAt(IBlockAccess world, int x, int y, int z) {
        TileEntity tile = tileAt(world, x, y, z);
        return tile instanceof TileEntityCable ? (TileEntityCable) tile : null;
    }

    /**
     * Looks a tile entity up without ever creating a default one (World.getTileEntity would call
     * Chunk.func_150806_e). Light and chunk-loading lookups must stay side-effect free.
     */
    public static TileEntity tileAt(IBlockAccess world, int x, int y, int z) {
        IBlockAccess raw = world;
        while (raw instanceof FacadeBlockAccess) {
            raw = ((FacadeBlockAccess) raw).delegate;
        }
        if (raw == null) {
            return null;
        }
        if (raw instanceof World) {
            World owner = (World) raw;
            if (!owner.blockExists(x, y, z)) {
                return null;
            }
            try {
                Chunk chunk = owner.getChunkFromChunkCoords(x >> 4, z >> 4);
                if (chunk != null) {
                    TileEntity tile = chunk.getTileEntityUnsafe(x & 15, y, z & 15);
                    return tile != null && !tile.isInvalid() ? tile : null;
                }
            } catch (RuntimeException ignored) {
                // Headless worlds may have no chunk provider; fall back to their own lookup.
            }
        }
        try {
            return raw.getTileEntity(x, y, z);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private TileEntityCable cableWithFacade(Block raw, int x, int y, int z) {
        if (!(raw instanceof BlockCable)) {
            return null;
        }
        TileEntity tile = tileAt(delegate, x, y, z);
        if (!(tile instanceof TileEntityCable)) {
            return null;
        }
        TileEntityCable cable = (TileEntityCable) tile;
        return cable.hasFacade() ? cable : null;
    }

    @Override
    public Block getBlock(int x, int y, int z) {
        Block raw = delegate.getBlock(x, y, z);
        TileEntityCable cable = cableWithFacade(raw, x, y, z);
        return cable == null ? raw : cable.facadeBlock();
    }

    @Override
    public TileEntity getTileEntity(int x, int y, int z) {
        Block raw = delegate.getBlock(x, y, z);
        if (cableWithFacade(raw, x, y, z) != null) {
            return null;
        }
        return delegate.getTileEntity(x, y, z);
    }

    @Override
    public int getLightBrightnessForSkyBlocks(int x, int y, int z, int minBlockLight) {
        return delegate.getLightBrightnessForSkyBlocks(x, y, z, minBlockLight);
    }

    @Override
    public int getBlockMetadata(int x, int y, int z) {
        Block raw = delegate.getBlock(x, y, z);
        TileEntityCable cable = cableWithFacade(raw, x, y, z);
        return cable == null ? delegate.getBlockMetadata(x, y, z) : cable.facadeMeta();
    }

    @Override
    public int isBlockProvidingPowerTo(int x, int y, int z, int directionIn) {
        Block raw = delegate.getBlock(x, y, z);
        TileEntityCable cable = cableWithFacade(raw, x, y, z);
        if (cable != null) {
            try {
                return cable.facadeBlock()
                    .isProvidingWeakPower(this, x, y, z, directionIn);
            } catch (RuntimeException | LinkageError ignored) {
                return 0;
            }
        }
        return delegate.isBlockProvidingPowerTo(x, y, z, directionIn);
    }

    @Override
    public boolean isAirBlock(int x, int y, int z) {
        Block raw = delegate.getBlock(x, y, z);
        if (cableWithFacade(raw, x, y, z) != null) {
            return false;
        }
        return delegate.isAirBlock(x, y, z);
    }

    @Override
    public BiomeGenBase getBiomeGenForCoords(int x, int z) {
        return delegate.getBiomeGenForCoords(x, z);
    }

    @Override
    public int getHeight() {
        return delegate.getHeight();
    }

    @Override
    public boolean extendedLevelsInChunkCache() {
        return delegate.extendedLevelsInChunkCache();
    }

    @Override
    public boolean isSideSolid(int x, int y, int z, ForgeDirection side, boolean _default) {
        Block raw = delegate.getBlock(x, y, z);
        TileEntityCable cable = cableWithFacade(raw, x, y, z);
        if (cable != null) {
            try {
                return cable.facadeBlock()
                    .isSideSolid(this, x, y, z, side);
            } catch (RuntimeException | LinkageError ignored) {
                return true;
            }
        }
        return delegate.isSideSolid(x, y, z, side, _default);
    }
}
