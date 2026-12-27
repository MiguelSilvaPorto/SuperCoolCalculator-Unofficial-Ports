/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Gravity Lift block,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), cosmos/GravityLiftBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.gravity;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Solid for everybody but the player whose ride leads through it. */
public class BlockGravityLift extends BlockContainer {

    /** Set by the client; 0 is the ordinary cube. */
    public static int renderId;

    @SideOnly(Side.CLIENT)
    private IIcon top;
    @SideOnly(Side.CLIENT)
    private IIcon bottom;
    @SideOnly(Side.CLIENT)
    private IIcon side;

    public BlockGravityLift() {
        super(Material.iron);
        setBlockName("gravity_lift");
        setHardness(3.5F);
        setResistance(10.0F);
        setStepSound(Block.soundTypeMetal);
        setLightLevel(0.6F);
        setHarvestLevel("pickaxe", 0);
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new TileEntityGravityLift();
    }

    @Override
    public int getRenderType() {
        return renderId;
    }

    @SuppressWarnings("rawtypes")
    @Override
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List list,
        Entity entity) {
        if (!GravityLift.passesThrough(entity, x, y, z)) {
            super.addCollisionBoxesToList(world, x, y, z, mask, list, entity);
        }
    }

    /** Not "normal", or the game would push the rider out of the block, blind him and hurt him. */
    @Override
    public boolean isNormalCube() {
        return false;
    }

    /** Redstone still goes through, as through every full block. */
    @Override
    public boolean shouldCheckWeakPower(IBlockAccess world, int x, int y, int z, int side) {
        return true;
    }

    @Override
    public boolean isSideSolid(IBlockAccess world, int x, int y, int z, ForgeDirection side) {
        return true;
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (player.getCurrentEquippedItem() != null) {
            return false;
        }
        if (!world.isRemote) {
            TileEntity tile = world.getTileEntity(x, y, z);
            if (tile instanceof TileEntityGravityLift) {
                GravityLift.status(player, (TileEntityGravityLift) tile);
            }
        }
        return true;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void registerBlockIcons(IIconRegister register) {
        top = register.registerIcon(GravityMod.MODID + ":gravity_lift_top");
        bottom = register.registerIcon(GravityMod.MODID + ":gravity_lift_bottom");
        side = register.registerIcon(GravityMod.MODID + ":gravity_lift_side");
        blockIcon = side;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(int face, int meta) {
        return face == 1 ? top : face == 0 ? bottom : side;
    }
}
