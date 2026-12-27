package io.github.miguelsilvaporto.sccport.block;

import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;

/** Storage Terminal: opens the storage network screen. */
public class BlockStorageTerminal extends BlockContainer {

    @SideOnly(Side.CLIENT)
    private IIcon iconFront;
    @SideOnly(Side.CLIENT)
    private IIcon iconSide;

    public BlockStorageTerminal() {
        super(Material.rock);
        setStepSound(soundTypeMetal);
        setHardness(3.0F);
        setResistance(6.0F);
        setBlockName("storage_terminal");
        setBlockTextureName(SccPort.MODID + ":storage_terminal_side");
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityStorageTerminal();
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        int rotation = MathHelper.floor_double((double) (placer.rotationYaw * 4.0F / 360.0F) + 0.5D) & 3;
        int front;
        switch (rotation) {
            case 0:
                front = ForgeDirection.NORTH.ordinal();
                break;
            case 1:
                front = ForgeDirection.EAST.ordinal();
                break;
            case 2:
                front = ForgeDirection.SOUTH.ordinal();
                break;
            default:
                front = ForgeDirection.WEST.ordinal();
                break;
        }
        world.setBlockMetadataWithNotify(x, y, z, front, 2);
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void registerBlockIcons(IIconRegister register) {
        iconSide = register.registerIcon(SccPort.MODID + ":storage_terminal_side");
        iconFront = register.registerIcon(SccPort.MODID + ":storage_terminal_front");
        blockIcon = iconSide;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(int side, int meta) {
        int front = (meta >= ForgeDirection.NORTH.ordinal() && meta <= ForgeDirection.EAST.ordinal()) ? meta
            : ForgeDirection.NORTH.ordinal();
        return side == front ? iconFront : iconSide;
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (world.isRemote) {
            return true;
        }
        if (!(world.getTileEntity(x, y, z) instanceof TileEntityStorageTerminal)) {
            return false;
        }
        player.openGui(SccPort.instance, SccPort.GUI_TERMINAL, world, x, y, z);
        return true;
    }
}
