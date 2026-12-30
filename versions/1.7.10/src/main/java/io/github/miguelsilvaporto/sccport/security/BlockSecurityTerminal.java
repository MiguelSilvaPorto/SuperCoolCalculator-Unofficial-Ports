/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Security Terminal wall block adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/SecurityTerminalBlock.java, network/WallPanel.java, network/PanelProps.java and the
 * x/assets/scc/models/block/security_terminal.json model.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.security;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.block.BlockCable;
import io.github.miguelsilvaporto.sccport.block.BlockIcons;
import io.github.miguelsilvaporto.sccport.block.CableBoxes;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.settings.SettingsBlockContainer;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.terminal.BlockTerminalPanel;
import io.github.miguelsilvaporto.sccport.terminal.PanelModel;

/** The Security Terminal as a 12x12 plate on a wall or on the side of a Network Cable. */
public class BlockSecurityTerminal extends SettingsBlockContainer implements PanelModel {

    public BlockSecurityTerminal() {
        super(Material.iron);
        setHardness(2.0F);
        setResistance(6.0F);
        setStepSound(soundTypeMetal);
        setLightOpacity(0);
        setBlockName("security_terminal");
        setBlockTextureName(SccPort.MODID + ":security_terminal_side_l");
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntitySecurityTerminal();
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
        return BlockTerminalPanel.renderId;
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
    public int getRenderBlockPass() {
        return 0;
    }

    @Override
    public boolean canRenderInPass(int pass) {
        return pass == 0;
    }

    @Override
    public int panelFacing(int metadata) {
        return ConnectorState.normalizeFacing(metadata);
    }

    public static int facingOf(int metadata) {
        return ConnectorState.normalizeFacing(metadata);
    }

    @Override
    public int modelSide(int worldSide, int facing) {
        return BlockTerminalPanel.modelSideOf(worldSide, facing);
    }

    @Override
    public int modelRotation(int facing) {
        return BlockTerminalPanel.rotationOf(facing);
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void registerBlockIcons(IIconRegister register) {
        BlockIcons.register(register);
        blockIcon = BlockIcons.securityTerminalFront;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(int side, int meta) {
        int facing = facingOf(meta);
        int modelSide = BlockTerminalPanel.modelSideOf(side, facing);
        switch (modelSide) {
            case 2:
                return BlockIcons.securityTerminalFront;
            case 3:
                return BlockIcons.securityTerminalBack;
            case 1:
                return BlockIcons.securityTerminalTop;
            case 0:
                return BlockIcons.securityTerminalBottom;
            case 4:
                return BlockIcons.securityTerminalSideL;
            default:
                return BlockIcons.securityTerminalSideR;
        }
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {
        return getIcon(side, world.getBlockMetadata(x, y, z));
    }

    /** Icon of one wall panel model face: 0 front, 1 back, 2 side_l, 3 side_r, 4 top, 5 bottom. */
    @SideOnly(Side.CLIENT)
    @Override
    public IIcon panelIcon(int texture) {
        switch (texture) {
            case 0:
                return BlockIcons.securityTerminalFront;
            case 1:
                return BlockIcons.securityTerminalBack;
            case 2:
                return BlockIcons.securityTerminalSideL;
            case 3:
                return BlockIcons.securityTerminalSideR;
            case 4:
                return BlockIcons.securityTerminalTop;
            default:
                return BlockIcons.securityTerminalBottom;
        }
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (NetworkBlocks.placesPart(player) || isHoldingSecurityTerminal(player)) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        if (player == null || !(world.getTileEntity(x, y, z) instanceof TileEntitySecurityTerminal)) {
            return false;
        }
        player.openGui(SccPort.instance, SccPort.GUI_SECURITY, world, x, y, z);
        return true;
    }

    private static boolean isHoldingSecurityTerminal(EntityPlayer player) {
        if (player == null) {
            return false;
        }
        ItemStack held = player.getCurrentEquippedItem();
        return held != null && held.getItem() instanceof ItemSecurityTerminal;
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        if (world != null && !world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbour) {
        if (world != null && !world.isRemote) {
            NetworkCache.invalidate(world);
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
    public ItemStack getPickBlock(MovingObjectPosition target, World world, int x, int y, int z, EntityPlayer player) {
        return new ItemStack(SccPort.securityTerminal, 1, 0);
    }

    private List<double[]> boxes(IBlockAccess world, int x, int y, int z) {
        int meta = world == null ? 0 : world.getBlockMetadata(x, y, z);
        int facing = facingOf(meta);
        return io.github.miguelsilvaporto.sccport.block.CableWires
            .withPlan(CableBoxes.panelBlockBoxes(facing, false, true), this, meta, world, x, y, z);
    }

    @Override
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List<AxisAlignedBB> list,
        Entity collider) {
        for (double[] box : boxes(world, x, y, z)) {
            AxisAlignedBB worldBox = CableBoxes.worldBox(box, x, y, z);
            if (mask.intersectsWith(worldBox)) {
                list.add(worldBox);
            }
        }
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return CableBoxes.union(boxes(world, x, y, z), x, y, z);
    }

    @Override
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        return getCollisionBoundingBoxFromPool(world, x, y, z);
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        AxisAlignedBB box = CableBoxes.union(boxes(world, x, y, z), 0, 0, 0);
        if (box == null) {
            setBlockBounds(0.125F, 0.125F, 0.0F, 0.875F, 0.875F, 0.125F);
        } else {
            setBlockBounds(
                (float) box.minX,
                (float) box.minY,
                (float) box.minZ,
                (float) box.maxX,
                (float) box.maxY,
                (float) box.maxZ);
        }
    }

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(2.0F / 16.0F, 2.0F / 16.0F, 0.0F, 14.0F / 16.0F, 14.0F / 16.0F, 2.0F / 16.0F);
    }

    /** True while the panel on this cable side is a Security Terminal. */
    public static boolean isCablePanel(World world, int x, int y, int z, int side) {
        if (world == null || side < 0 || side > 5 || !(world.getBlock(x, y, z) instanceof BlockCable)) {
            return false;
        }
        io.github.miguelsilvaporto.sccport.block.TileEntityCable cable = BlockCable.cableAt(world, x, y, z);
        if (cable == null) {
            return false;
        }
        io.github.miguelsilvaporto.sccport.terminal.TerminalPanelState panel = cable.getPanel(side);
        return panel != null && panel.security();
    }
}
