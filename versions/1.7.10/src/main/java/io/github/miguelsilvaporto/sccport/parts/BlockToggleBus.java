/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Toggle Bus cable block, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/ToggleBusBlock.java and network/ToggleBusBlockEntity.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.parts;

import java.util.ArrayList;

import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;

/** A piece of cable that opens while a redstone signal reaches it. */
public class BlockToggleBus extends BlockCable {

    public static final int META_POWERED = 2;

    @SideOnly(Side.CLIENT)
    private IIcon iconClosed;
    @SideOnly(Side.CLIENT)
    private IIcon iconOpen;
    @SideOnly(Side.CLIENT)
    private IIcon[] ends;

    public BlockToggleBus() {
        super();
        setBlockName("toggle_bus");
        setBlockTextureName(SccPort.MODID + ":toggle_bus");
        setHardness(1.0F);
        setResistance(3.0F);
        setLightOpacity(0);
    }

    public static boolean isPoweredMeta(int metadata) {
        return (metadata & META_POWERED) != 0;
    }

    public static int metaFor(boolean powered) {
        return META_CABLE | (powered ? META_POWERED : 0);
    }

    /** A powered Toggle Bus stops conducting and splits the networks on both sides. */
    public static boolean conductsMeta(int metadata) {
        return !isPoweredMeta(metadata);
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityToggleBus();
    }

    @Override
    public int getRenderType() {
        return PartsRendererIds.emitter;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void registerBlockIcons(IIconRegister register) {
        String prefix = SccPort.MODID + ":";
        iconClosed = register.registerIcon(prefix + "toggle_bus");
        iconOpen = register.registerIcon(prefix + "toggle_bus_open");
        ends = new IIcon[] { register.registerIcon(prefix + "toggle_bus_bottom"),
            register.registerIcon(prefix + "toggle_bus_top"), register.registerIcon(prefix + "toggle_bus_open_bottom"),
            register.registerIcon(prefix + "toggle_bus_open_top"), register.registerIcon(prefix + "cable_port") };
        blockIcon = iconClosed;
    }

    @SideOnly(Side.CLIENT)
    public IIcon[] rendererIcons(int metadata) {
        IIcon icon = isPoweredMeta(metadata) ? iconOpen : iconClosed;
        if (icon == null) {
            icon = blockIcon;
        }
        int first = isPoweredMeta(metadata) ? 2 : 0;
        IIcon bottom = ends == null ? icon : ends[first];
        IIcon top = ends == null ? icon : ends[first + 1];
        return new IIcon[] { bottom, top, icon, icon, icon, icon, ends == null ? icon : ends[4] };
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(int side, int metadata) {
        return isPoweredMeta(metadata) ? iconOpen : iconClosed;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(net.minecraft.world.IBlockAccess world, int x, int y, int z, int side) {
        return getIcon(side, world.getBlockMetadata(x, y, z));
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        if (world == null || world.isRemote) {
            return;
        }
        boolean powered = world.isBlockIndirectlyGettingPowered(x, y, z);
        int wanted = metaFor(powered);
        if (world.getBlockMetadata(x, y, z) != wanted) {
            world.setBlockMetadataWithNotify(x, y, z, wanted, 2);
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityToggleBus) {
            ((TileEntityToggleBus) tile).setHasCable(true);
        }
        NetworkCache.invalidate(world);
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, net.minecraft.block.Block neighbour) {
        if (world == null) {
            return;
        }
        if (world.isRemote) {
            world.markBlockRangeForRenderUpdate(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1);
            return;
        }
        boolean powered = world.isBlockIndirectlyGettingPowered(x, y, z);
        int wanted = metaFor(powered);
        int current = world.getBlockMetadata(x, y, z);
        if (current != wanted) {
            world.setBlockMetadataWithNotify(x, y, z, wanted, 3);
        }
        NetworkCache.invalidate(world);
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        return false;
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
        ArrayList<ItemStack> drops = new ArrayList<ItemStack>();
        drops.add(new ItemStack(this, 1, 0));
        return drops;
    }

    @Override
    public ItemStack getPickBlock(MovingObjectPosition target, World world, int x, int y, int z, EntityPlayer player) {
        return new ItemStack(this, 1, 0);
    }
}
