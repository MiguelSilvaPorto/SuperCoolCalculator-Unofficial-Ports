package io.github.miguelsilvaporto.sccport.client;

import net.minecraft.block.Block;
import net.minecraft.world.IBlockAccess;

import io.github.miguelsilvaporto.sccport.facade.FacadeLook;

public final class FacadeGlass {

    private FacadeGlass() {}

    public static Block shownBlock(IBlockAccess world, int x, int y, int z) {
        return io.github.miguelsilvaporto.sccport.facade.FacadeGlass.shownBlock(world, x, y, z);
    }

    public static int shownMeta(IBlockAccess world, int x, int y, int z) {
        return io.github.miguelsilvaporto.sccport.facade.FacadeGlass.shownMeta(world, x, y, z);
    }

    public static FacadeLook shownLook(IBlockAccess world, int x, int y, int z) {
        return io.github.miguelsilvaporto.sccport.facade.FacadeGlass.shownLook(world, x, y, z);
    }

    public static boolean isFacadeHost(IBlockAccess world, int x, int y, int z) {
        return io.github.miguelsilvaporto.sccport.facade.FacadeGlass.isFacadeHost(world, x, y, z);
    }

    public static Block neighborBlock(IBlockAccess world, int x, int y, int z) {
        return io.github.miguelsilvaporto.sccport.facade.FacadeGlass.neighborBlock(world, x, y, z);
    }

    public static Block neighbourBlock(IBlockAccess world, int x, int y, int z) {
        return io.github.miguelsilvaporto.sccport.facade.FacadeGlass.neighbourBlock(world, x, y, z);
    }

    public static int neighborMeta(IBlockAccess world, int x, int y, int z) {
        return io.github.miguelsilvaporto.sccport.facade.FacadeGlass.neighborMeta(world, x, y, z);
    }

    public static int neighbourMeta(IBlockAccess world, int x, int y, int z) {
        return io.github.miguelsilvaporto.sccport.facade.FacadeGlass.neighbourMeta(world, x, y, z);
    }

    public static FacadeLook neighborLook(IBlockAccess world, int x, int y, int z) {
        return io.github.miguelsilvaporto.sccport.facade.FacadeGlass.neighborLook(world, x, y, z);
    }

    public static FacadeLook neighbourLook(IBlockAccess world, int x, int y, int z) {
        return io.github.miguelsilvaporto.sccport.facade.FacadeGlass.neighbourLook(world, x, y, z);
    }

    public static Block facadeBlockAt(IBlockAccess world, int x, int y, int z) {
        return io.github.miguelsilvaporto.sccport.facade.FacadeGlass.facadeBlockAt(world, x, y, z);
    }

    public static int facadeMetaAt(IBlockAccess world, int x, int y, int z) {
        return io.github.miguelsilvaporto.sccport.facade.FacadeGlass.facadeMetaAt(world, x, y, z);
    }
}
