package io.github.miguelsilvaporto.sccport.crafter;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.container.SccContainer;

/** 176×170 window container with no item slots; all data comes from the synced tile entity. */
public class ContainerGreatCrafter extends SccContainer {

    public static final int WIDTH = 176;
    public static final int HEIGHT = 170;

    private final TileEntityGreatCrafter tile;
    private final int x;
    private final int y;
    private final int z;

    public ContainerGreatCrafter(EntityPlayer player, TileEntityGreatCrafter tile, World world, int x, int y, int z) {
        this.tile = tile;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public TileEntityGreatCrafter tile() {
        return tile;
    }

    public int x() {
        return x;
    }

    public int y() {
        return y;
    }

    public int z() {
        return z;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        if (player == null || tile == null || player.worldObj == null) {
            return false;
        }
        World world = player.worldObj;
        if (!world.blockExists(x, y, z)) {
            return false;
        }
        if (!(world.getBlock(x, y, z) instanceof BlockGreatCrafter)) {
            return false;
        }
        double dx = player.posX - (x + 0.5D);
        double dy = player.posY - (y + 0.5D);
        double dz = player.posZ - (z + 0.5D);
        return dx * dx + dy * dy + dz * dz <= 64.0D;
    }
}
