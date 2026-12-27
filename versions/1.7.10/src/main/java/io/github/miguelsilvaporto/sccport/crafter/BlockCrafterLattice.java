package io.github.miguelsilvaporto.sccport.crafter;

import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/** crafter_lattice: the 3×3 / 5×5 deck ring of the Big and Huge Crafters. */
public class BlockCrafterLattice extends BlockCrafterPart {

    public BlockCrafterLattice() {
        super("crafter_lattice", "star_forge/plate");
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        int meta = 0;
        try {
            meta = world.getBlockMetadata(x, y, z);
        } catch (Throwable ignored) {}
        if (CrafterMeta.formed(meta)) {
            return AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + 0.375D, z + 1.0D);
        }
        return AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + 1.0D, z + 1.0D);
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        try {
            if (CrafterMeta.formed(world.getBlockMetadata(x, y, z))) {
                setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 0.375F, 1.0F);
                return;
            }
        } catch (Throwable ignored) {}
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
    }

    @Override
    protected int light(boolean formed) {
        return formed ? 3 : 0;
    }
}
