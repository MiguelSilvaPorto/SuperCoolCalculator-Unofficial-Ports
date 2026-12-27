/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Block, facing, model mapping and textures adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/CraftingTerminalBlock.java, block/crafting_terminal.json and the six
 * textures/blocks/crafting_terminal_*.png files.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.BlockStorageTerminal;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;

/** Crafting Terminal: a Storage Terminal block with a shared 3x3 crafting grid. */
public class BlockCraftingTerminal extends BlockStorageTerminal {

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

    public BlockCraftingTerminal() {
        super();
        setBlockName("crafting_terminal");
        setBlockTextureName(SccPort.MODID + ":crafting_terminal_side_l");
        setHardness(2.0F);
        setResistance(6.0F);
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityCraftingTerminal();
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void registerBlockIcons(IIconRegister register) {
        iconFront = register.registerIcon(SccPort.MODID + ":crafting_terminal_front");
        iconBack = register.registerIcon(SccPort.MODID + ":crafting_terminal_back");
        iconSideLeft = register.registerIcon(SccPort.MODID + ":crafting_terminal_side_l");
        iconSideRight = register.registerIcon(SccPort.MODID + ":crafting_terminal_side_r");
        iconTop = register.registerIcon(SccPort.MODID + ":crafting_terminal_top");
        iconBottom = register.registerIcon(SccPort.MODID + ":crafting_terminal_bottom");
        blockIcon = iconSideLeft;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(int side, int meta) {
        int front = facingOf(meta);
        int modelSide = BlockTerminalPanel.modelSideOf(side, front);
        switch (modelSide) {
            case 2:
                return iconFront;
            case 3:
                return iconBack;
            case 1:
                return iconTop;
            case 0:
                return iconBottom;
            case 4:
                return iconSideLeft;
            default:
                return iconSideRight;
        }
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {
        return getIcon(side, world.getBlockMetadata(x, y, z));
    }

    @SideOnly(Side.CLIENT)
    @Override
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

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (NetworkBlocks.placesPart(player)) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        if (!(world.getTileEntity(x, y, z) instanceof TileEntityCraftingTerminal) || player == null) {
            return false;
        }
        player.openGui(TerminalMod.instance, TerminalMod.GUI_CRAFTING_TERMINAL, world, x, y, z);
        return true;
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int metadata) {
        if (world != null && !world.isRemote) {
            TileEntity tile = world.getTileEntity(x, y, z);
            if (tile instanceof TileEntityCraftingTerminal) {
                ((TileEntityCraftingTerminal) tile).dropGrid(world, x, y, z);
            }
        }
        super.breakBlock(world, x, y, z, block, metadata);
    }
}
