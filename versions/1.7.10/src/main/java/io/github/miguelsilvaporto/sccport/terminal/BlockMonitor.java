/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Storage Monitor and Crafting Monitor blocks adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/StorageMonitorBlock.java and CraftingMonitorBlock.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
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
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;

/** Storage Monitor or Crafting Monitor wall block; can also be hosted on a cable by ItemMonitor. */
public class BlockMonitor extends BlockContainer {

    public static int renderId = 0;

    private final boolean crafting;

    public BlockMonitor(boolean crafting) {
        super(Material.iron);
        this.crafting = crafting;
        setHardness(1.5F);
        setResistance(4.0F);
        setStepSound(soundTypeMetal);
        setLightOpacity(0);
        setBlockName(crafting ? "crafting_monitor" : "storage_monitor");
        setBlockTextureName(SccPort.MODID + ":" + (crafting ? "crafting_monitor" : "storage_monitor") + "_side");
    }

    public boolean craftingMonitor() {
        return crafting;
    }

    public static int facingOf(int metadata) {
        return ConnectorState.normalizeFacing(metadata);
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityMonitor(crafting);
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
        blockIcon = crafting ? BlockIcons.craftingMonitorFront : BlockIcons.storageMonitorFront;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(int side, int meta) {
        int facing = facingOf(meta);
        int modelSide = BlockTerminalPanel.modelSideOf(side, facing);
        if (modelSide == 0) {
            return crafting ? BlockIcons.craftingMonitorBack : BlockIcons.storageMonitorBack;
        }
        if (modelSide == 1) {
            return crafting ? BlockIcons.craftingMonitorTop : BlockIcons.storageMonitorTop;
        }
        if (modelSide == 2) {
            return crafting ? BlockIcons.craftingMonitorFront : BlockIcons.storageMonitorFront;
        }
        if (modelSide == 3) {
            return crafting ? BlockIcons.craftingMonitorBack : BlockIcons.storageMonitorBack;
        }
        return crafting ? BlockIcons.craftingMonitorSide : BlockIcons.storageMonitorSide;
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
        TileEntityMonitor monitor = (TileEntityMonitor) tile;
        if (crafting) {
            MonitorActions.report(world, player, x, y, z);
        } else {
            MonitorActions.useStorage(world, player, monitor.monitorState(), x, y, z, new Runnable() {

                @Override
                public void run() {
                    monitor.markDirty();
                    world.markBlockForUpdate(x, y, z);
                }
            });
        }
        return true;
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
        return new ItemStack(this, 1, 0);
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
        int facing = world == null ? 2 : facingOf(world.getBlockMetadata(x, y, z));
        List<double[]> boxes = CableBoxes.monitorStandaloneBoxes(facing);
        List<AxisAlignedBB> result = new java.util.ArrayList<AxisAlignedBB>();
        for (double[] box : boxes) {
            result.add(CableBoxes.worldBox(box, x, y, z));
        }
        return result;
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        int facing = world == null ? 2 : facingOf(world.getBlockMetadata(x, y, z));
        return CableBoxes.union(CableBoxes.monitorStandaloneBoxes(facing), x, y, z);
    }

    @Override
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        return getCollisionBoundingBoxFromPool(world, x, y, z);
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        int facing = world == null ? 2 : facingOf(world.getBlockMetadata(x, y, z));
        AxisAlignedBB box = CableBoxes.union(CableBoxes.monitorStandaloneBoxes(facing), 0, 0, 0);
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
