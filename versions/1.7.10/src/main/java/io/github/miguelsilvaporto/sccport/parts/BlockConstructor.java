/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Constructor block, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/ConstructorBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

public class BlockConstructor extends BlockPartMachine {

    public BlockConstructor() {
        super("constructor");
    }

    @Override
    protected String texturePrefix() {
        return "constructor";
    }

    @Override
    protected int guiId() {
        return PartsMod.GUI_CONSTRUCTOR;
    }

    @Override
    protected boolean acceptsTile(TileEntity tile) {
        return tile instanceof TileEntityConstructor;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityConstructor();
    }
}
