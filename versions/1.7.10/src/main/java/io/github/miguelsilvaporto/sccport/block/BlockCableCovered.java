/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Covered cable block adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/FacadeShell.java and the COVERED block state of CableBlock/CableBusBlock.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.block;

import java.util.List;

import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * The same cable block while a facade covers it: an opaque full cube for light, culling and
 * hit boxes, while the tile entity, parts and panels stay untouched underneath. Registered
 * without an item; the item is always the plain cable.
 */
public class BlockCableCovered extends BlockCable {

    public BlockCableCovered() {
        super();
        setLightOpacity(15);
    }

    @Override
    public boolean isOpaqueCube() {
        return true;
    }

    @Override
    public boolean isNormalCube() {
        return true;
    }

    @Override
    public boolean isNormalCube(IBlockAccess world, int x, int y, int z) {
        return true;
    }

    @Override
    public int getLightOpacity() {
        return 15;
    }

    @Override
    public int getLightOpacity(IBlockAccess world, int x, int y, int z) {
        return 15;
    }

    @Override
    public boolean shouldSideBeRendered(IBlockAccess world, int x, int y, int z, int side) {
        return true;
    }

    @Override
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List<AxisAlignedBB> list,
        Entity collider) {
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + 1.0D, z + 1.0D);
        if (mask.intersectsWith(box)) {
            list.add(box);
        }
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + 1.0D, z + 1.0D);
    }

    @Override
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        return AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + 1.0D, z + 1.0D);
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
    }

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void registerBlockIcons(IIconRegister register) {
        BlockIcons.register(register);
        blockIcon = BlockIcons.cable;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(int side, int meta) {
        return BlockIcons.cable;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {
        TileEntityCable cable = BlockCable.cableAt(world, x, y, z);
        if (cable != null && cable.hasFacade()) {
            IIcon icon = cable.facadeBlock()
                .getIcon(side, cable.facadeMeta());
            if (icon != null) {
                return icon;
            }
        }
        return BlockIcons.cable;
    }
}
