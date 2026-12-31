/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Panel block, facing, shapes and textures adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/WallTerminalBlock.java, WallCraftingTerminalBlock.java, WallPanel.java
 * and models/block/wall_terminal.json / wall_crafting_terminal.json.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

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
import io.github.miguelsilvaporto.sccport.block.CableWires;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.settings.SettingsBlockContainer;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;

/**
 * Terminal Panel: the Storage Terminal or Crafting Terminal as a 12x12 plate on a wall or on
 * the side of a Network Cable. The block is also a network node, so a panel placed next to a
 * cable joins that network without any chunk loading.
 */
public class BlockTerminalPanel extends SettingsBlockContainer implements PanelModel {

    /** Render id assigned by the client proxy before the game renders blocks. */
    public static int renderId = 0;

    private final boolean crafting;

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

    public BlockTerminalPanel(boolean crafting) {
        super(Material.iron);
        this.crafting = crafting;
        setHardness(1.5F);
        setResistance(4.0F);
        setStepSound(soundTypeMetal);
        setLightOpacity(0);
        setBlockName(crafting ? "wall_crafting_terminal" : "wall_terminal");
        setBlockTextureName(SccPort.MODID + ":" + (crafting ? "crafting_terminal" : "terminal") + "_side_l");
    }

    public boolean crafting() {
        return crafting;
    }

    public static int facingOf(int metadata) {
        return ConnectorState.normalizeFacing(metadata);
    }

    @Override
    public int panelFacing(int metadata) {
        return facingOf(metadata);
    }

    @Override
    public int modelSide(int worldSide, int facing) {
        return BlockTerminalPanel.modelSideOf(worldSide, facing);
    }

    @Override
    public int modelRotation(int facing) {
        return BlockTerminalPanel.rotationOf(facing);
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityTerminalPanel(crafting);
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
    public int getRenderBlockPass() {
        return 0;
    }

    @Override
    public boolean canRenderInPass(int pass) {
        return pass == 0;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void registerBlockIcons(IIconRegister register) {
        BlockIcons.register(register);
        String prefix = SccPort.MODID + ":" + (crafting ? "crafting_terminal_" : "terminal_");
        iconFront = register.registerIcon(prefix + "front");
        iconBack = register.registerIcon(prefix + "back");
        iconSideLeft = register.registerIcon(prefix + "side_l");
        iconSideRight = register.registerIcon(prefix + "side_r");
        iconTop = register.registerIcon(prefix + "top");
        iconBottom = register.registerIcon(prefix + "bottom");
        blockIcon = iconFront;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(int side, int meta) {
        int facing = facingOf(meta);
        int modelSide = modelSideOf(side, facing);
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

    /** Icon of one wall panel model face: 0 front, 1 back, 2 side_l, 3 side_r, 4 top, 5 bottom. */
    @SideOnly(Side.CLIENT)
    @Override
    public IIcon panelIcon(int texture) {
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

    public static int modelSideOf(int worldSide, int facing) {
        if (worldSide == 0 || worldSide == 1) {
            return worldSide;
        }
        int rotation = rotationOf(facing);
        int[] horizontal = { 2, 5, 3, 4 };
        int index = 0;
        for (int i = 0; i < horizontal.length; i++) {
            if (horizontal[i] == worldSide) {
                index = i;
                break;
            }
        }
        int model = horizontal[Math.floorMod(index - rotation, horizontal.length)];
        if (model == 2) {
            return 2;
        }
        if (model == 3) {
            return 3;
        }
        if (model == 4) {
            return 4;
        }
        return 5;
    }

    public static int rotationOf(int facing) {
        if (facing == 5) {
            return 1;
        }
        if (facing == 3) {
            return 2;
        }
        if (facing == 4) {
            return 3;
        }
        return 0;
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (NetworkBlocks.placesPart(player) || isHoldingPanel(player)) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        if (player == null || !(world.getTileEntity(x, y, z) instanceof TileEntityTerminalPanel)) {
            return false;
        }
        player.openGui(
            TerminalMod.instance,
            crafting ? TerminalMod.GUI_WALL_CRAFTING_TERMINAL : TerminalMod.GUI_WALL_TERMINAL,
            world,
            x,
            y,
            z);
        return true;
    }

    private static boolean isHoldingPanel(EntityPlayer player) {
        if (player == null) {
            return false;
        }
        ItemStack held = player.getCurrentEquippedItem();
        return held != null && held.getItem() instanceof ItemTerminalPanel;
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
        if (world != null && !world.isRemote) {
            TileEntity tile = world.getTileEntity(x, y, z);
            if (tile instanceof TileEntityTerminalPanel) {
                ((TileEntityTerminalPanel) tile).dropGrid(world, x, y, z);
            }
        }
        super.breakBlock(world, x, y, z, block, metadata);
        if (world != null && !world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }

    @Override
    public ItemStack getPickBlock(MovingObjectPosition target, World world, int x, int y, int z, EntityPlayer player) {
        return new ItemStack(this, 1, 0);
    }

    private List<double[]> boxes(IBlockAccess world, int x, int y, int z) {
        int meta = world == null ? 0 : world.getBlockMetadata(x, y, z);
        int facing = facingOf(meta);
        return CableWires.withPlan(CableBoxes.panelBlockBoxes(facing, false, true), this, meta, world, x, y, z);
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

    /** True when a cable with this block next to it can connect through the plate's back. */
    public static boolean connectsToCable(Block block) {
        return block instanceof BlockCable;
    }
}
