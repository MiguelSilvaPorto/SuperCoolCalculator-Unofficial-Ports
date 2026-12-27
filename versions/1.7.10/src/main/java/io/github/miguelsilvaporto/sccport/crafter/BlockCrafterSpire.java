package io.github.miguelsilvaporto.sccport.crafter;

import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/** crafter_spire: the four corner spires (one above each corner of the lattice ring). */
public class BlockCrafterSpire extends BlockCrafterPart {

    public BlockCrafterSpire() {
        super("crafter_spire", "star_forge/trim");
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        int meta = 0;
        try {
            meta = world.getBlockMetadata(x, y, z);
        } catch (Throwable ignored) {}
        if (CrafterMeta.formed(meta)) {
            return AxisAlignedBB.getBoundingBox(x + 0.25D, y - 0.625D, z + 0.25D, x + 0.75D, y + 1.0D, z + 0.75D);
        }
        return AxisAlignedBB.getBoundingBox(x + 0.25D, y, z + 0.25D, x + 0.75D, y + 1.0D, z + 0.75D);
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        try {
            if (CrafterMeta.formed(world.getBlockMetadata(x, y, z))) {
                setBlockBounds(0.25F, -0.625F, 0.25F, 0.75F, 1.0F, 0.75F);
                return;
            }
        } catch (Throwable ignored) {}
        setBlockBounds(0.25F, 0.0F, 0.25F, 0.75F, 1.0F, 0.75F);
    }

    @Override
    protected int light(boolean formed) {
        return formed ? 12 : 0;
    }
}
