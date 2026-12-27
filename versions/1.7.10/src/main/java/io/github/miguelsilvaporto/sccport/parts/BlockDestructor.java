/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Destructor block, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/DestructorBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

public class BlockDestructor extends BlockPartMachine {

    public BlockDestructor() {
        super("destructor");
    }

    @Override
    protected String texturePrefix() {
        return "destructor";
    }

    @Override
    protected int guiId() {
        return PartsMod.GUI_DESTRUCTOR;
    }

    @Override
    protected boolean acceptsTile(TileEntity tile) {
        return tile instanceof TileEntityDestructor;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityDestructor();
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, net.minecraft.block.Block block, int metadata) {
        if (world != null && !world.isRemote) {
            try {
                TileEntity tile = world.getTileEntity(x, y, z);
                if (tile instanceof TileEntityDestructor) {
                    ((TileEntityDestructor) tile).dropTool(world, x, y, z);
                }
            } catch (Throwable ignored) {
                // Never lose the block because a tool could not be read.
            }
        }
        super.breakBlock(world, x, y, z, block, metadata);
    }
}
