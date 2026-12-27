/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Turning rule of the Constructor and Destructor, adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), network/FrontTurn.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import net.minecraft.block.Block;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.storage.NetworkCache;

/** Six-way front rotation of the Constructor and Destructor. */
public final class PartFrontTurn {

    private PartFrontTurn() {}

    public static int facingForPlacer(EntityLivingBase placer) {
        if (placer == null) {
            return 2;
        }
        float yaw = placer.rotationYaw;
        float pitch = placer.rotationPitch;
        if (pitch <= -60.0F) {
            return 1; // looking up -> front faces down
        }
        if (pitch >= 60.0F) {
            return 0; // looking down -> front faces up
        }
        int quadrant = net.minecraft.util.MathHelper.floor_double((double) (yaw * 4.0F / 360.0F) + 0.5D) & 3;
        // Look direction first, then opposite: front faces the player when placed.
        int look;
        switch (quadrant) {
            case 0:
                look = 3; // south
                break;
            case 1:
                look = 4; // west
                break;
            case 2:
                look = 2; // north
                break;
            default:
                look = 5; // east
                break;
        }
        return net.minecraftforge.common.util.ForgeDirection.getOrientation(look)
            .getOpposite()
            .ordinal();
    }

    public static int facingOf(int metadata) {
        int facing = metadata & 7;
        return facing >= 0 && facing <= 5 ? facing : 2;
    }

    public static int next(int facing, boolean reverse) {
        int value = facingOf(facing);
        return (value + (reverse ? 5 : 1)) % 6;
    }

    public static boolean turn(World world, int x, int y, int z, boolean reverse) {
        if (world == null) {
            return false;
        }
        Block block = world.getBlock(x, y, z);
        if (!(block instanceof BlockConstructor) && !(block instanceof BlockDestructor)) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        int metadata = world.getBlockMetadata(x, y, z);
        int facing = next(metadata, reverse);
        world.setBlockMetadataWithNotify(x, y, z, (metadata & ~7) | facing, 3);
        NetworkCache.invalidate(world);
        return true;
    }
}
