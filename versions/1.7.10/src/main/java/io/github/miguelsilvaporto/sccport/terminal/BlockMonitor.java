/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Storage Monitor and Crafting Monitor blocks adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/StorageMonitorBlock.java and CraftingMonitorBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayList;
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
import io.github.miguelsilvaporto.sccport.block.BlockIcons;
import io.github.miguelsilvaporto.sccport.block.CableBoxes;
import io.github.miguelsilvaporto.sccport.block.CableWires;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.settings.SettingsBlockContainer;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;

/** Storage Monitor or Crafting Monitor wall block; can also be hosted on a cable by ItemMonitor. */
public class BlockMonitor extends SettingsBlockContainer {

    public static int renderId = 0;

    private final MonitorKind kind;

    public BlockMonitor(boolean crafting) {
        this(crafting ? MonitorKind.CRAFTING : MonitorKind.STORAGE);
    }

    public BlockMonitor(MonitorKind kind) {
        super(Material.iron);
        this.kind = kind == null ? MonitorKind.STORAGE : kind;
        setHardness(1.5F);
        setResistance(4.0F);
        setStepSound(soundTypeMetal);
        setLightOpacity(0);
        setBlockName(this.kind.blockName());
        setBlockTextureName(SccPort.MODID + ":" + this.kind.blockName() + "_side");
    }

    public MonitorKind monitorKind() {
        return kind;
    }

    public boolean craftingMonitor() {
        return kind == MonitorKind.CRAFTING;
    }

    public boolean calculatorMonitor() {
        return kind == MonitorKind.CALCULATOR;
    }

    public static int facingOf(int metadata) {
        return ConnectorState.normalizeFacing(metadata);
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityMonitor(kind);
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

    @SideOnly(Side.CLIENT)
    @Override
    public void registerBlockIcons(IIconRegister register) {
        BlockIcons.register(register);
        blockIcon = frontIcon();
    }

    @SideOnly(Side.CLIENT)
    private IIcon frontIcon() {
        if (kind == MonitorKind.CRAFTING) {
            return BlockIcons.craftingMonitorFront;
        }
        return kind == MonitorKind.CALCULATOR ? BlockIcons.calculatorMonitorFront : BlockIcons.storageMonitorFront;
    }

    @SideOnly(Side.CLIENT)
    private IIcon backIcon() {
        if (kind == MonitorKind.CRAFTING) {
            return BlockIcons.craftingMonitorBack;
        }
        return kind == MonitorKind.CALCULATOR ? BlockIcons.calculatorMonitorBack : BlockIcons.storageMonitorBack;
    }

    @SideOnly(Side.CLIENT)
    private IIcon sideIcon() {
        if (kind == MonitorKind.CRAFTING) {
            return BlockIcons.craftingMonitorSide;
        }
        return kind == MonitorKind.CALCULATOR ? BlockIcons.calculatorMonitorSide : BlockIcons.storageMonitorSide;
    }

    @SideOnly(Side.CLIENT)
    private IIcon topIcon() {
        if (kind == MonitorKind.CRAFTING) {
            return BlockIcons.craftingMonitorTop;
        }
        return kind == MonitorKind.CALCULATOR ? BlockIcons.calculatorMonitorTop : BlockIcons.storageMonitorTop;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(int side, int meta) {
        int facing = facingOf(meta);
        int modelSide;
        if (facing == 1) { // UP: model north becomes the top face.
            switch (side) {
                case 0:
                    modelSide = 3;
                    break;
                case 1:
                    modelSide = 2;
                    break;
                case 2:
                    modelSide = 0;
                    break;
                case 3:
                    modelSide = 1;
                    break;
                default:
                    modelSide = side;
                    break;
            }
        } else if (facing == 0) { // DOWN: model north becomes the bottom face.
            switch (side) {
                case 0:
                    modelSide = 2;
                    break;
                case 1:
                    modelSide = 3;
                    break;
                case 2:
                    modelSide = 1;
                    break;
                case 3:
                    modelSide = 0;
                    break;
                default:
                    modelSide = side;
                    break;
            }
        } else {
            modelSide = BlockTerminalPanel.modelSideOf(side, facing);
        }
        if (modelSide == 2) {
            return frontIcon();
        }
        if (modelSide == 1) {
            return topIcon();
        }
        if (modelSide == 0 || modelSide == 3) {
            return backIcon();
        }
        return sideIcon();
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {
        return getIcon(side, world.getBlockMetadata(x, y, z));
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (world == null || player == null || NetworkBlocks.placesPart(player)) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityMonitor)) {
            return false;
        }
        if (kind.crafting()) {
            MonitorActions.report(world, player, x, y, z);
            return true;
        }
        if (kind.calculator()) {
            MonitorActions.useCalculator(world, player, x, y, z, -1);
            return true;
        }
        MonitorActions.useStorage(world, player, x, y, z, -1, MonitorKind.STORAGE);
        return true;
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        MonitorWalls.changed();
        if (world != null && !world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbour) {
        MonitorWalls.changed();
        if (world != null && !world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int metadata) {
        super.breakBlock(world, x, y, z, block, metadata);
        MonitorWalls.changed();
        if (world != null && !world.isRemote) {
            NetworkCache.invalidate(world);
        }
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

    @Override
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List<AxisAlignedBB> list,
        Entity collider) {
        for (AxisAlignedBB box : monitorBoxes(world, x, y, z)) {
            if (mask.intersectsWith(box)) {
                list.add(box);
            }
        }
    }

    private List<AxisAlignedBB> monitorBoxes(IBlockAccess world, int x, int y, int z) {
        int meta = world == null ? 0 : world.getBlockMetadata(x, y, z);
        int facing = world == null ? 2 : facingOf(meta);
        List<double[]> boxes = CableBoxes.monitorStandaloneBoxes(facing);
        CableWires.withPlan(boxes, this, meta, world, x, y, z);
        List<AxisAlignedBB> result = new java.util.ArrayList<AxisAlignedBB>();
        for (double[] box : boxes) {
            result.add(CableBoxes.worldBox(box, x, y, z));
        }
        return result;
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        int meta = world == null ? 0 : world.getBlockMetadata(x, y, z);
        int facing = world == null ? 2 : facingOf(meta);
        return CableWires.includeWires(
            CableBoxes.union(CableBoxes.monitorStandaloneBoxes(facing), x, y, z),
            this,
            meta,
            world,
            x,
            y,
            z);
    }

    @Override
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        return getCollisionBoundingBoxFromPool(world, x, y, z);
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        int meta = world == null ? 0 : world.getBlockMetadata(x, y, z);
        int facing = world == null ? 2 : facingOf(meta);
        List<double[]> boxes = CableBoxes.monitorStandaloneBoxes(facing);
        CableWires.withPlan(boxes, this, meta, world, x, y, z);
        AxisAlignedBB box = CableBoxes.union(boxes, 0, 0, 0);
        if (box == null) {
            setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 3.0F / 16.0F);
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
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 3.0F / 16.0F);
    }
}
