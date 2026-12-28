/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Interface block adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/InterfaceBlock.java and network/InterfaceBlockEntity.java.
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
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.settings.SettingsBlockContainer;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.terminal.BlockTerminalPanel;

/** Interface: full metal block, facing the opposite of the placer's horizontal look. */
public class BlockInterface extends SettingsBlockContainer {

    @SideOnly(Side.CLIENT)
    private IIcon iconFront;
    @SideOnly(Side.CLIENT)
    private IIcon iconBack;
    @SideOnly(Side.CLIENT)
    private IIcon iconSide;
    @SideOnly(Side.CLIENT)
    private IIcon iconTop;

    public BlockInterface() {
        super(Material.iron);
        setHardness(2.0F);
        setResistance(6.0F);
        setStepSound(soundTypeMetal);
        setBlockName("scc_interface");
        setBlockTextureName(SccPort.MODID + ":interface_side");
        setLightOpacity(0);
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityInterface();
    }

    /** Horizontal facing 2..5 (north/east/south/west) from placement metadata. */
    public static int facingOf(int metadata) {
        int facing = metadata & 7;
        return facing >= 2 && facing <= 5 ? facing : ForgeDirection.NORTH.ordinal();
    }

    public static int facingForPlacer(EntityLivingBase placer) {
        if (placer == null) {
            return ForgeDirection.NORTH.ordinal();
        }
        int rotation = MathHelper.floor_double((double) (placer.rotationYaw * 4.0F / 360.0F) + 0.5D) & 3;
        switch (rotation) {
            case 0:
                return ForgeDirection.NORTH.ordinal();
            case 1:
                return ForgeDirection.EAST.ordinal();
            case 2:
                return ForgeDirection.SOUTH.ordinal();
            default:
                return ForgeDirection.WEST.ordinal();
        }
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void registerBlockIcons(IIconRegister register) {
        // Fresh icons every resource reload.
        String prefix = SccPort.MODID + ":interface_";
        iconFront = register.registerIcon(prefix + "front");
        iconBack = register.registerIcon(prefix + "back");
        iconSide = register.registerIcon(prefix + "side");
        iconTop = register.registerIcon(prefix + "top");
        blockIcon = iconSide;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(int side, int metadata) {
        int facing = facingOf(metadata);
        int model = BlockTerminalPanel.modelSideOf(side, facing);
        switch (model) {
            case 2:
                return iconFront;
            case 3:
                return iconBack;
            case 1:
                return iconTop;
            case 0:
                return iconBack;
            default:
                return iconSide;
        }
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
        int facing = facingForPlacer(placer);
        world.setBlockMetadataWithNotify(x, y, z, facing, 2);
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityInterface && placer instanceof EntityPlayer) {
            ((TileEntityInterface) tile).setPlacedBy(((EntityPlayer) placer).getUniqueID());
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
        if (world != null && !world.isRemote) {
            TileEntity tile = world.getTileEntity(x, y, z);
            if (tile instanceof TileEntityInterface) {
                ((TileEntityInterface) tile).dropContents();
            }
        }
        super.breakBlock(world, x, y, z, block, metadata);
        if (world != null && !world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (player == null || world == null || NetworkBlocks.placesPart(player)) {
            return false;
        }
        if (player.getCurrentEquippedItem() != null) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        if (!(world.getTileEntity(x, y, z) instanceof TileEntityInterface)) {
            return false;
        }
        player.openGui(PartsMod.instance, PartsMod.GUI_INTERFACE, world, x, y, z);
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
