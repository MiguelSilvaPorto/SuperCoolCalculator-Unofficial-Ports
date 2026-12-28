package io.github.miguelsilvaporto.sccport.block;

import net.minecraft.block.Block;
import io.github.miguelsilvaporto.sccport.settings.SettingsBlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;

/** Storage Terminal: opens the storage network screen. */
public class BlockStorageTerminal extends SettingsBlockContainer {

    /** Render id assigned by the client proxy before the game renders blocks. */
    public static int renderId = 0;

    @SideOnly(Side.CLIENT)
    private IIcon iconFront;
    @SideOnly(Side.CLIENT)
    private IIcon iconBack;
    @SideOnly(Side.CLIENT)
    private IIcon iconSideLeft;
    @SideOnly(Side.CLIENT)
    private IIcon iconSideRight;
    @SideOnly(Side.CLIENT)
    private IIcon iconTop;
    @SideOnly(Side.CLIENT)
    private IIcon iconBottom;

    public BlockStorageTerminal() {
        super(Material.rock);
        setStepSound(soundTypeMetal);
        setHardness(3.0F);
        setResistance(6.0F);
        setBlockName("storage_terminal");
        setBlockTextureName(SccPort.MODID + ":terminal_side_l");
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityStorageTerminal();
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    public int getRenderType() {
        return renderId;
    }

    @Override
    public boolean shouldSideBeRendered(IBlockAccess world, int x, int y, int z, int side) {
        return true;
    }

    @Override
    public int getLightOpacity() {
        return 0;
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        super.onBlockPlacedBy(world, x, y, z, placer, stack);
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
        iconFront = register.registerIcon(SccPort.MODID + ":terminal_front");
        iconBack = register.registerIcon(SccPort.MODID + ":terminal_back");
        iconSideLeft = register.registerIcon(SccPort.MODID + ":terminal_side_l");
        iconSideRight = register.registerIcon(SccPort.MODID + ":terminal_side_r");
        iconTop = register.registerIcon(SccPort.MODID + ":terminal_top");
        iconBottom = register.registerIcon(SccPort.MODID + ":terminal_bottom");
        blockIcon = iconSideLeft;
    }

    /** Icon for destroying particles, item frames and other vanilla side queries. */
    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(int side, int meta) {
        int front = facingOf(meta);
        int rotation = rotationOf(front);
        int modelSide = modelSideOf(side, rotation);
        switch (modelSide) {
            case 2:
                return iconFront;
            case 3:
                return iconBack;
            case 1:
                return iconTop;
            case 0:
                return iconBack;
            case 4:
                return iconSideLeft;
            default:
                return iconSideRight;
        }
    }

    /** Texture lookup used by the model renderer; texture ids match the original JSON. */
    @SideOnly(Side.CLIENT)
    public IIcon getModelIcon(int texture) {
        switch (texture) {
            case 0:
                return iconFront;
            case 1:
                return iconBack;
            case 2:
                return iconSideLeft;
            case 3:
                return iconSideRight;
            case 4:
                return iconTop;
            default:
                return iconBottom;
        }
    }

    public static int facingOf(int meta) {
        if (meta == ForgeDirection.NORTH.ordinal() || meta == ForgeDirection.EAST.ordinal()
            || meta == ForgeDirection.SOUTH.ordinal()
            || meta == ForgeDirection.WEST.ordinal()) {
            return meta;
        }
        return ForgeDirection.NORTH.ordinal();
    }

    public static int rotationOf(int facing) {
        if (facing == ForgeDirection.EAST.ordinal()) {
            return 1;
        }
        if (facing == ForgeDirection.SOUTH.ordinal()) {
            return 2;
        }
        if (facing == ForgeDirection.WEST.ordinal()) {
            return 3;
        }
        return 0;
    }

    private static int modelSideOf(int worldSide, int rotation) {
        if (worldSide == ForgeDirection.DOWN.ordinal() || worldSide == ForgeDirection.UP.ordinal()) {
            return worldSide;
        }
        int[] cycle = { ForgeDirection.NORTH.ordinal(), ForgeDirection.EAST.ordinal(), ForgeDirection.SOUTH.ordinal(),
            ForgeDirection.WEST.ordinal() };
        int index = 0;
        for (int i = 0; i < cycle.length; i++) {
            if (cycle[i] == worldSide) {
                index = i;
                break;
            }
        }
        int modelIndex = (index - rotation + cycle.length) % cycle.length;
        return cycle[modelIndex];
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        if (!world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int metadata) {
        super.breakBlock(world, x, y, z, block, metadata);
        if (!world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (NetworkBlocks.placesPart(player)) {
            return false;
        }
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
