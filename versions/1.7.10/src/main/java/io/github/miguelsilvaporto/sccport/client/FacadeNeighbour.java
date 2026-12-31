package io.github.miguelsilvaporto.sccport.client;

import net.minecraft.block.Block;
import net.minecraft.world.IBlockAccess;

import io.github.miguelsilvaporto.sccport.facade.FacadeGlass;
import io.github.miguelsilvaporto.sccport.facade.FacadeLook;

public final class FacadeNeighbour {

    private FacadeNeighbour() {}

    public static Block shownBlock(IBlockAccess world, int x, int y, int z) {
        return FacadeGlass.shownBlock(world, x, y, z);
    }

    public static int shownMeta(IBlockAccess world, int x, int y, int z) {
        return FacadeGlass.shownMeta(world, x, y, z);
    }

    public static FacadeLook shownLook(IBlockAccess world, int x, int y, int z) {
        return FacadeGlass.shownLook(world, x, y, z);
    }

    public static boolean isFacadeHost(IBlockAccess world, int x, int y, int z) {
        return FacadeGlass.isFacadeHost(world, x, y, z);
    }

    public static Block neighborBlock(IBlockAccess world, int x, int y, int z) {
        return FacadeGlass.neighborBlock(world, x, y, z);
    }

    public static Block neighbourBlock(IBlockAccess world, int x, int y, int z) {
        return FacadeGlass.neighbourBlock(world, x, y, z);
    }

    public static int neighborMeta(IBlockAccess world, int x, int y, int z) {
        return FacadeGlass.neighborMeta(world, x, y, z);
    }

    public static int neighbourMeta(IBlockAccess world, int x, int y, int z) {
        return FacadeGlass.neighbourMeta(world, x, y, z);
    }

    public static FacadeLook neighborLook(IBlockAccess world, int x, int y, int z) {
        return FacadeGlass.neighborLook(world, x, y, z);
    }

    public static FacadeLook neighbourLook(IBlockAccess world, int x, int y, int z) {
        return FacadeGlass.neighbourLook(world, x, y, z);
    }

    public static Block facadeBlockAt(IBlockAccess world, int x, int y, int z) {
        return FacadeGlass.facadeBlockAt(world, x, y, z);
    }

    public static int facadeMetaAt(IBlockAccess world, int x, int y, int z) {
        return FacadeGlass.facadeMetaAt(world, x, y, z);
    }
}
