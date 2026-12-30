/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Logic Calculator block, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/LogicCalculatorBlock.java and network/LogicPayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.logic;

import java.util.ArrayList;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.settings.BlockSettings;
import io.github.miguelsilvaporto.sccport.settings.SettingsBlockContainer;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;

/** Logic Calculator block: one block, horizontal facing, per-side redstone output. */
public class BlockLogicCalculator extends SettingsBlockContainer {

    @SideOnly(Side.CLIENT)
    private IIcon[] icons;

    public BlockLogicCalculator() {
        super(Material.iron);
        setHardness(2.0F);
        setResistance(6.0F);
        setStepSound(soundTypeMetal);
        setLightOpacity(0);
        setBlockName("logic_calculator");
        setBlockTextureName(LogicMod.MODID + ":logic_calculator_side");
    }

    public static int facingOf(int metadata) {
        int facing = metadata & 7;
        if (facing == ForgeDirection.NORTH.ordinal() || facing == ForgeDirection.EAST.ordinal()
            || facing == ForgeDirection.SOUTH.ordinal()
            || facing == ForgeDirection.WEST.ordinal()) {
            return facing;
        }
        return ForgeDirection.NORTH.ordinal();
    }

    /** Yaw mapping of the original placement: 0->north, 1->east, 2->south, 3->west. */
    public static int facingFromYaw(float yaw) {
        int index = MathHelper.floor_double(yaw * 4.0F / 360.0F + 0.5D) & 3;
        switch (index) {
            case 1:
                return ForgeDirection.EAST.ordinal();
            case 2:
                return ForgeDirection.SOUTH.ordinal();
            case 3:
                return ForgeDirection.WEST.ordinal();
            default:
                return ForgeDirection.NORTH.ordinal();
        }
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityLogicCalculator();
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
    public boolean shouldSideBeRendered(IBlockAccess world, int x, int y, int z, int side) {
        return true;
    }

    @Override
    public int getRenderType() {
        return LogicRendererIds.RENDER;
    }

    @Override
    public int getLightOpacity() {
        return 0;
    }

    @Override
    public boolean canProvidePower() {
        return true;
    }

    @Override
    public boolean canConnectRedstone(IBlockAccess world, int x, int y, int z, int side) {
        return true;
    }

    @Override
    public int isProvidingWeakPower(IBlockAccess world, int x, int y, int z, int side) {
        try {
            TileEntity tile = world.getTileEntity(x, y, z);
            if (tile instanceof TileEntityLogicCalculator) {
                ForgeDirection direction = ForgeDirection.getOrientation(side);
                return ((TileEntityLogicCalculator) tile).signal(
                    direction.getOpposite()
                        .ordinal());
            }
        } catch (RuntimeException ignored) {
            // unloaded or foreign tile
        }
        return 0;
    }

    @Override
    public int isProvidingStrongPower(IBlockAccess world, int x, int y, int z, int side) {
        return isProvidingWeakPower(world, x, y, z, side);
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void registerBlockIcons(IIconRegister register) {
        String prefix = LogicMod.MODID + ":logic_calculator_";
        icons = new IIcon[4];
        icons[0] = register.registerIcon(prefix + "front");
        icons[1] = register.registerIcon(prefix + "back");
        icons[2] = register.registerIcon(prefix + "side");
        icons[3] = register.registerIcon(prefix + "top");
        blockIcon = icons[2];
    }

    /** Model face texture: 0 front, 1 back, 2 side, 3 top. */
    @SideOnly(Side.CLIENT)
    public IIcon modelIcon(int texture) {
        if (icons == null || texture < 0 || texture >= icons.length) {
            return blockIcon;
        }
        return icons[texture];
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(int side, int metadata) {
        if (icons == null) {
            return blockIcon;
        }
        int modelFace = modelSideOf(side, facingOf(metadata));
        if (modelFace == 0) {
            return icons[0];
        }
        if (modelFace == 1) {
            return icons[1];
        }
        if (modelFace == 4) {
            return icons[3];
        }
        return icons[2];
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {
        return getIcon(side, world.getBlockMetadata(x, y, z));
    }

    /** Maps a world face to the north-facing model face for the horizontal blockstate turns. */
    public static int modelSideOf(int worldSide, int facing) {
        if (worldSide == ForgeDirection.DOWN.ordinal()) {
            return 5;
        }
        if (worldSide == ForgeDirection.UP.ordinal()) {
            return 4;
        }
        int rotation = rotationOf(facing);
        int[] horizontal = { ForgeDirection.NORTH.ordinal(), ForgeDirection.EAST.ordinal(),
            ForgeDirection.SOUTH.ordinal(), ForgeDirection.WEST.ordinal() };
        int index = 0;
        for (int i = 0; i < horizontal.length; i++) {
            if (horizontal[i] == worldSide) {
                index = i;
                break;
            }
        }
        int model = horizontal[Math.floorMod(index - rotation, horizontal.length)];
        if (model == ForgeDirection.NORTH.ordinal()) {
            return 0;
        }
        if (model == ForgeDirection.SOUTH.ordinal()) {
            return 1;
        }
        if (model == ForgeDirection.WEST.ordinal()) {
            return 2;
        }
        return 3;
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

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        super.onBlockPlacedBy(world, x, y, z, placer, stack);
        if (world == null) {
            return;
        }
        int facing = placer == null ? ForgeDirection.NORTH.ordinal() : facingFromYaw(placer.rotationYaw);
        if (world.getBlockMetadata(x, y, z) != facing) {
            world.setBlockMetadataWithNotify(x, y, z, facing, 2);
        }
        if (!world.isRemote && placer instanceof EntityPlayer) {
            TileEntity tile = world.blockExists(x, y, z) ? world.getTileEntity(x, y, z) : null;
            if (tile instanceof TileEntityLogicCalculator) {
                ((TileEntityLogicCalculator) tile).setOwner(placer.getUniqueID());
            }
        }
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (player == null || world == null || NetworkBlocks.placesPart(player)) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        if (!world.blockExists(x, y, z)) {
            return false;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityLogicCalculator)) {
            return false;
        }
        TileEntityLogicCalculator calculator = (TileEntityLogicCalculator) tile;
        if (!LogicAccess.mayEdit(player, calculator)) {
            player.addChatMessage(new ChatComponentTranslation("scc.logic.err.rights"));
            return true;
        }
        if (player instanceof EntityPlayerMP) {
            EntityPlayerMP serverPlayer = (EntityPlayerMP) player;
            calculator.watch(serverPlayer);
            LogicNetwork.sendOpen(serverPlayer, x, y, z, calculator.planText(), calculator.openExtra());
        }
        return true;
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        if (world != null && !world.isRemote) {
            NetworkCache.invalidate(world);
            world.markBlockForUpdate(x, y, z);
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int metadata) {
        super.breakBlock(world, x, y, z, block, metadata);
        if (world != null && !world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
        ArrayList<ItemStack> drops = new ArrayList<ItemStack>();
        drops.add(BlockSettings.stackFor(this, world == null ? null : world.getTileEntity(x, y, z)));
        return drops;
    }

    @Override
    public ItemStack getPickBlock(MovingObjectPosition target, World world, int x, int y, int z, EntityPlayer player) {
        return BlockSettings.stackFor(this, world == null ? null : world.getTileEntity(x, y, z));
    }

    public static String tooltipKey() {
        return "scc.tip.logic_calculator";
    }
}
