package io.github.miguelsilvaporto.sccport.mixin;

import net.minecraft.block.Block;
import net.minecraft.block.BlockBreakable;
import net.minecraft.init.Blocks;
import net.minecraft.util.Facing;
import net.minecraft.world.IBlockAccess;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.facade.FacadeGlass;

@Mixin(BlockBreakable.class)
public abstract class BlockBreakableMixin {

    @Shadow
    private boolean field_149996_a;

    @SideOnly(Side.CLIENT)
    @Overwrite
    public boolean shouldSideBeRendered(IBlockAccess world, int x, int y, int z, int side) {
        boolean host = FacadeGlass.isFacadeHost(world, x, y, z);
        Block block = host ? FacadeGlass.shownBlock(world, x, y, z) : world.getBlock(x, y, z);
        int neighbourMeta = host ? FacadeGlass.shownMeta(world, x, y, z) : world.getBlockMetadata(x, y, z);

        Block self = (Block) (Object) this;
        if (self == Blocks.glass || self == Blocks.stained_glass) {
            int selfMeta = world.getBlockMetadata(
                x - Facing.offsetsXForSide[side],
                y - Facing.offsetsYForSide[side],
                z - Facing.offsetsZForSide[side]);
            if (neighbourMeta != selfMeta) {
                return true;
            }
            if (block == self) {
                return false;
            }
        }
        if (host && block != null && block.isOpaqueCube()) {
            return false;
        }
        if (!field_149996_a && block == self) {
            return false;
        }
        return true;
    }
}
