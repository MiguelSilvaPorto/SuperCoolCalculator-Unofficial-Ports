/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Helper for the mixin that lets real glass and facades read as one wall.
 * See docs/research/facades-security.md section 5.5.
 */
package io.github.miguelsilvaporto.sccport.facade;

import net.minecraft.block.Block;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.ChunkCache;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.accelerator.BlockJobAccelerator;
import io.github.miguelsilvaporto.sccport.block.BlockCableCovered;
import io.github.miguelsilvaporto.sccport.wormhole.BlockWormholeGate;

/** Answers which block a neighbour position really shows when it carries a facade. */
public final class FacadeGlass {

    private FacadeGlass() {}

    /** True when the block at the position is one of the blocks that can carry a facade. */
    public static boolean isFacadeHost(IBlockAccess world, int x, int y, int z) {
        Block block = blockAt(world, x, y, z);
        return block instanceof BlockCableCovered || block instanceof BlockJobAccelerator
            || block instanceof BlockWormholeGate;
    }

    /** The block that should be used for face culling and connected textures at this position. */
    public static Block shownBlock(IBlockAccess world, int x, int y, int z) {
        FacadeLook look = shownLook(world, x, y, z);
        return look == null ? null : look.block();
    }

    /** The metadata of the block that should be used at this position. */
    public static int shownMeta(IBlockAccess world, int x, int y, int z) {
        FacadeLook look = shownLook(world, x, y, z);
        return look == null ? 0 : look.meta();
    }

    /** The full block+metadata shown at this position, facade or the real block. */
    public static FacadeLook shownLook(IBlockAccess world, int x, int y, int z) {
        Block block = blockAt(world, x, y, z);
        if (block == null) {
            return null;
        }
        if (block instanceof BlockCableCovered || block instanceof BlockJobAccelerator
            || block instanceof BlockWormholeGate) {
            TileEntity tile = tileAt(world, x, y, z);
            if (tile instanceof FacadeHost) {
                FacadeHost host = (FacadeHost) tile;
                if (host.hasFacade()) {
                    return new FacadeLook(host.facadeBlock(), host.facadeMeta());
                }
            }
        }
        int meta = 0;
        try {
            meta = world.getBlockMetadata(x, y, z);
        } catch (Throwable ignored) {
            // Some test views do not implement metadata; fall back to zero.
        }
        return new FacadeLook(block, meta);
    }

    private static Block blockAt(IBlockAccess world, int x, int y, int z) {
        if (world == null) {
            return null;
        }
        try {
            return world.getBlock(x, y, z);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static TileEntity tileAt(IBlockAccess world, int x, int y, int z) {
        if (world instanceof World) {
            World w = (World) world;
            try {
                if (!w.blockExists(x, y, z)) {
                    return null;
                }
            } catch (Throwable ignored) {
                // Fall through and try the lookup.
            }
            try {
                return w.getTileEntity(x, y, z);
            } catch (Throwable ignored) {
                return null;
            }
        }
        if (world instanceof ChunkCache) {
            try {
                return ((ChunkCache) world).getTileEntity(x, y, z);
            } catch (Throwable ignored) {
                try {
                    return world instanceof net.minecraft.world.chunk.Chunk ? null : null;
                } catch (Throwable ignored2) {
                    return null;
                }
            }
        }
        try {
            java.lang.reflect.Method method = world.getClass()
                .getMethod("getTileEntity", int.class, int.class, int.class);
            Object result = method.invoke(world, x, y, z);
            return result instanceof TileEntity ? (TileEntity) result : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    // ---- compatibility aliases ----
    public static Block neighborBlock(IBlockAccess world, int x, int y, int z) {
        return shownBlock(world, x, y, z);
    }

    public static Block neighbourBlock(IBlockAccess world, int x, int y, int z) {
        return shownBlock(world, x, y, z);
    }

    public static int neighborMeta(IBlockAccess world, int x, int y, int z) {
        return shownMeta(world, x, y, z);
    }

    public static int neighbourMeta(IBlockAccess world, int x, int y, int z) {
        return shownMeta(world, x, y, z);
    }

    public static FacadeLook neighborLook(IBlockAccess world, int x, int y, int z) {
        return shownLook(world, x, y, z);
    }

    public static FacadeLook neighbourLook(IBlockAccess world, int x, int y, int z) {
        return shownLook(world, x, y, z);
    }

    public static Block facadeBlockAt(IBlockAccess world, int x, int y, int z) {
        return shownBlock(world, x, y, z);
    }

    public static int facadeMetaAt(IBlockAccess world, int x, int y, int z) {
        return shownMeta(world, x, y, z);
    }
}
