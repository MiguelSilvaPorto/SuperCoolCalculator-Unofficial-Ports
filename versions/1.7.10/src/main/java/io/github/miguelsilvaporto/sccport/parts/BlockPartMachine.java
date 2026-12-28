/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Shared block of the Constructor and Destructor, adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), network/ConstructorBlock.java and network/DestructorBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.util.ArrayList;

import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.settings.SettingsBlockContainer;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;

/** Full-block machine with a six-way front face: Constructor and Destructor. */
public abstract class BlockPartMachine extends SettingsBlockContainer {

    @SideOnly(Side.CLIENT)
    private IIcon iconFront;
    @SideOnly(Side.CLIENT)
    private IIcon iconSide;
    @SideOnly(Side.CLIENT)
    private IIcon iconTop;
    @SideOnly(Side.CLIENT)
    private IIcon iconBottom;

    protected BlockPartMachine(String name) {
        super(Material.iron);
        setHardness(2.0F);
        setResistance(6.0F);
        setStepSound(soundTypeMetal);
        setBlockName(name);
        setBlockTextureName(SccPort.MODID + ":" + name);
        setLightOpacity(0);
    }

    protected abstract String texturePrefix();

    protected abstract int guiId();

    protected abstract boolean acceptsTile(TileEntity tile);

    @SideOnly(Side.CLIENT)
    @Override
    public void registerBlockIcons(IIconRegister register) {
        String prefix = SccPort.MODID + ":" + texturePrefix();
        iconFront = register.registerIcon(prefix + "_front");
        iconSide = register.registerIcon(prefix);
        iconTop = register.registerIcon(prefix + "_top");
        iconBottom = register.registerIcon(prefix + "_bottom");
        blockIcon = iconFront;
    }

    public static int facingFromMeta(int metadata) {
        return PartFrontTurn.facingOf(metadata);
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(int side, int metadata) {
        int facing = facingFromMeta(metadata);
        if (side == facing) {
            return iconFront;
        }
        if (side == 1) {
            return iconTop;
        }
        if (side == 0) {
            return iconBottom;
        }
        return iconSide;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {
        return getIcon(side, world.getBlockMetadata(x, y, z));
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        super.onBlockPlacedBy(world, x, y, z, placer, stack);
        if (world == null || world.isRemote) {
            return;
        }
        world.setBlockMetadataWithNotify(x, y, z, PartFrontTurn.facingForPlacer(placer), 2);
        if (placer instanceof EntityPlayer) {
            TileEntity tile = world.getTileEntity(x, y, z);
            EntityPlayer player = (EntityPlayer) placer;
            if (tile instanceof TileEntityDestructor) {
                ((TileEntityDestructor) tile).setOwner(player);
            } else if (tile instanceof TileEntityConstructor) {
                ((TileEntityConstructor) tile).setOwner(player);
            }
        }
        NetworkCache.invalidate(world);
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        if (world != null && !world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, net.minecraft.block.Block neighbour) {
        if (world != null && !world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, net.minecraft.block.Block block, int metadata) {
        super.breakBlock(world, x, y, z, block, metadata);
        if (world != null && !world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (player == null || world == null
            || player.isSneaking()
            || NetworkBlocks.placesPart(player)
            || player.getCurrentEquippedItem() != null) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile == null || !acceptsTile(tile)) {
            return false;
        }
        player.openGui(PartsMod.instance, guiId(), world, x, y, z);
        return true;
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
        ArrayList<ItemStack> drops = new ArrayList<ItemStack>();
        drops.add(
            io.github.miguelsilvaporto.sccport.settings.BlockSettings
                .stackFor(this, world == null ? null : world.getTileEntity(x, y, z)));
        return drops;
    }

    @Override
    public ItemStack getPickBlock(MovingObjectPosition target, World world, int x, int y, int z, EntityPlayer player) {
        return io.github.miguelsilvaporto.sccport.settings.BlockSettings
            .stackFor(this, world == null ? null : world.getTileEntity(x, y, z));
    }
}
