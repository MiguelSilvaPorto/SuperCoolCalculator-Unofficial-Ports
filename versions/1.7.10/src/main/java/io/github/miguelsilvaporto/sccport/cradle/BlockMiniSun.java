/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Mini Sun block adapted from Super Cool Calculator 1.7.3 by XxRonaldxX (MIT),
 * file gear/MiniSunBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

import java.util.ArrayList;

import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.facade.FacadeLight;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.notice.SccNotices;
import io.github.miguelsilvaporto.sccport.parts.WrenchDrops;
import io.github.miguelsilvaporto.sccport.sound.SccSoundEvents;
import io.github.miguelsilvaporto.sccport.sound.ServerSounds;

/** Mini Sun core block. Invisible itself: the tile entity renderer draws the tiny sun and ring. */
public class BlockMiniSun extends BlockContainer {

    public static final int META_LIT = 1;

    public BlockMiniSun() {
        super(Material.iron);
        setHardness(2.0F);
        setResistance(10.0F);
        setStepSound(soundTypeMetal);
        setLightOpacity(0);
        setLightLevel(3.0F / 15.0F);
        setBlockName("mini_sun");
        // Original block model particle is scc:item/mini_sun.
        setBlockTextureName(SccPort.MODID + ":mini_sun");
    }

    public static boolean isLit(int metadata) {
        return (metadata & META_LIT) != 0;
    }

    public static void setLit(World world, int x, int y, int z, boolean lit) {
        if (world == null || !world.blockExists(x, y, z)) {
            return;
        }
        Block block = world.getBlock(x, y, z);
        if (!(block instanceof BlockMiniSun)) {
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        int next = lit ? meta | META_LIT : meta & ~META_LIT;
        if (next != meta) {
            world.setBlockMetadataWithNotify(x, y, z, next, 2);
            FacadeLight.refresh(world, x, y, z);
        }
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityMiniSun();
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        super.onBlockPlacedBy(world, x, y, z, placer, stack);
        if (world == null || world.isRemote || stack == null) {
            return;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityMiniSun)) {
            return;
        }
        TileEntityMiniSun sun = (TileEntityMiniSun) tile;
        int energy = StellarGear.energy(stack);
        if (energy > 0) {
            sun.setEnergy(energy);
        }
        if (placer instanceof EntityPlayer) {
            sun.setOwner(((EntityPlayer) placer).getUniqueID());
        }
    }

    @Override
    public int getRenderType() {
        return -1;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        setBlockBounds(0.25F, 0.25F, 0.25F, 0.75F, 0.75F, 0.75F);
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return null;
    }

    @Override
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        return AxisAlignedBB.getBoundingBox(x + 0.25D, y + 0.25D, z + 0.25D, x + 0.75D, y + 0.75D, z + 0.75D);
    }

    @Override
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        return isLit(world.getBlockMetadata(x, y, z)) ? 15 : 3;
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (player == null || world == null) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityMiniSun)) {
            return false;
        }
        TileEntityMiniSun sun = (TileEntityMiniSun) tile;
        boolean on = sun.toggle();
        boolean redstone = on && world.isBlockIndirectlyGettingPowered(x, y, z);
        String key = redstone ? "scc.sun.redstone" : (on ? "scc.sun.on" : "scc.sun.off");
        ChatComponentTranslation message = new ChatComponentTranslation(
            key,
            StellarGear.fe(sun.energy()),
            StellarGear.fe(TileEntityMiniSun.CAPACITY));
        SccNotices.actionBar(player, on ? EnumChatFormatting.GOLD : EnumChatFormatting.GRAY, message);
        ServerSounds.playAt(
            world,
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            on ? SccSoundEvents.BEACON_ACTIVATE : SccSoundEvents.BEACON_DEACTIVATE,
            0.5F,
            1.8F);
        return true;
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (world != null && !world.isRemote) {
            TileEntity tile = world.getTileEntity(x, y, z);
            if (tile instanceof TileEntityMiniSun) {
                ((TileEntityMiniSun) tile).redstoneChanged();
            }
        }
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
        ArrayList<ItemStack> drops = new ArrayList<ItemStack>(1);
        Item item = Cradle.MINI_SUN_ITEM != null ? Cradle.MINI_SUN_ITEM : Item.getItemFromBlock(this);
        if (item == null) {
            return drops;
        }
        ItemStack stack = new ItemStack(item, 1, 0);
        if (world != null && world.blockExists(x, y, z)) {
            TileEntity tile = world.getTileEntity(x, y, z);
            if (tile instanceof TileEntityMiniSun) {
                int energy = ((TileEntityMiniSun) tile).energy();
                if (energy > 0) {
                    StellarGear.setEnergy(stack, energy);
                }
            }
        }
        drops.add(stack);
        return drops;
    }

    @Override
    public boolean removedByPlayer(World world, EntityPlayer player, int x, int y, int z, boolean willHarvest) {
        if (world != null && !world.isRemote
            && (player == null || player.capabilities == null || !player.capabilities.isCreativeMode)) {
            ArrayList<ItemStack> drops = getDrops(world, x, y, z, world.getBlockMetadata(x, y, z), 0);
            for (ItemStack stack : drops) {
                if (stack == null || stack.stackSize <= 0) {
                    continue;
                }
                if (!WrenchDrops.record(stack)) {
                    dropBlockAsItem(world, x, y, z, stack);
                }
            }
        }
        return super.removedByPlayer(world, player, x, y, z, willHarvest);
    }

    @Override
    public void harvestBlock(World world, EntityPlayer player, int x, int y, int z, int meta) {
        // removedByPlayer dropped the energy-carrying item while the tile still existed.
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        CradleBlockIcons.register(register);
        blockIcon = register.registerIcon(SccPort.MODID + ":mini_sun");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int metadata) {
        return blockIcon;
    }
}
