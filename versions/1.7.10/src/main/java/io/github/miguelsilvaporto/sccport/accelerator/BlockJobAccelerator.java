/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Job Accelerator block, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/JobAcceleratorBlock.java and x/assets/scc/models/block/job_accelerator*.json.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.accelerator;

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
import io.github.miguelsilvaporto.sccport.block.CableBoxes;
import io.github.miguelsilvaporto.sccport.block.CableWires;
import io.github.miguelsilvaporto.sccport.client.FacadeXray;
import io.github.miguelsilvaporto.sccport.facade.FacadeBlockAccess;
import io.github.miguelsilvaporto.sccport.facade.FacadeHost;
import io.github.miguelsilvaporto.sccport.facade.FacadeItem;
import io.github.miguelsilvaporto.sccport.facade.FacadeLight;
import io.github.miguelsilvaporto.sccport.parts.BlockRedstoneEmitter;
import io.github.miguelsilvaporto.sccport.settings.BlockSettings;
import io.github.miguelsilvaporto.sccport.settings.SettingsBlockContainer;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;

/**
 * Job Accelerator: a 10 x 10 x 10 network block at the centre of the block (3..13 pixels), same
 * 13-box shape as the redstone emitter, with cable ports on connected sides. Metadata bit 0 is
 * the glowing state while a job runs.
 */
public class BlockJobAccelerator extends SettingsBlockContainer {

    public static final int META_ACTIVE = 1;

    @SideOnly(Side.CLIENT)
    private IIcon iconSide;
    @SideOnly(Side.CLIENT)
    private IIcon iconSideActive;
    @SideOnly(Side.CLIENT)
    private IIcon iconTop;
    @SideOnly(Side.CLIENT)
    private IIcon iconTopActive;
    @SideOnly(Side.CLIENT)
    private IIcon iconBottom;

    public BlockJobAccelerator() {
        super(Material.iron);
        setHardness(2.0F);
        setResistance(6.0F);
        setStepSound(soundTypeMetal);
        setBlockName("job_accelerator");
        setBlockTextureName(SccPort.MODID + ":job_accelerator");
        setLightOpacity(0);
    }

    public static boolean isActive(int metadata) {
        return (metadata & META_ACTIVE) != 0;
    }

    public static int withActive(int metadata, boolean active) {
        return active ? metadata | META_ACTIVE : metadata & ~META_ACTIVE;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityJobAccelerator();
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
        return AcceleratorRendererIds.RENDER;
    }

    @Override
    public int getRenderBlockPass() {
        return 1;
    }

    @Override
    public boolean canRenderInPass(int pass) {
        return pass == 0 || pass == 1;
    }

    @Override
    public int getLightOpacity() {
        return 0;
    }

    @Override
    public int getLightOpacity(IBlockAccess world, int x, int y, int z) {
        TileEntity tile = FacadeBlockAccess.tileAt(world, x, y, z);
        if (tile instanceof FacadeHost) {
            FacadeHost host = (FacadeHost) tile;
            if (host.hasFacade()) {
                return FacadeLight.opacity(world, x, y, z, host.facadeBlock());
            }
        }
        return 0;
    }

    /** Glows while a job runs (original active block state and animated active texture). */
    @Override
    public int getLightValue() {
        return 0;
    }

    @Override
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        try {
            return isActive(world.getBlockMetadata(x, y, z)) ? 7 : 0;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void registerBlockIcons(IIconRegister register) {
        String prefix = SccPort.MODID + ":";
        iconSide = register.registerIcon(prefix + "job_accelerator");
        iconSideActive = register.registerIcon(prefix + "job_accelerator_active");
        iconTop = register.registerIcon(prefix + "job_accelerator_top");
        iconTopActive = register.registerIcon(prefix + "job_accelerator_top_active");
        iconBottom = register.registerIcon(prefix + "job_accelerator_bottom");
        blockIcon = iconSide != null ? iconSide : blockIcon;
    }

    @SideOnly(Side.CLIENT)
    public IIcon[] rendererIcons(int metadata) {
        boolean active = isActive(metadata);
        IIcon side = active && iconSideActive != null ? iconSideActive : iconSide;
        IIcon top = active && iconTopActive != null ? iconTopActive : iconTop;
        IIcon bottom = iconBottom != null ? iconBottom : side;
        if (side == null) {
            side = blockIcon;
        }
        if (top == null) {
            top = side;
        }
        return new IIcon[] { bottom, top, side, side, side, side };
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(int side, int metadata) {
        IIcon[] icons = rendererIcons(metadata);
        return side >= 0 && side < icons.length ? icons[side] : blockIcon;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {
        TileEntity tile = FacadeBlockAccess.tileAt(world, x, y, z);
        if (tile instanceof FacadeHost && !FacadeXray.hidesFacade()) {
            FacadeHost host = (FacadeHost) tile;
            if (host.hasFacade()) {
                Block facade = host.facadeBlock();
                if (facade != null) {
                    IIcon icon = facade.getIcon(side, host.facadeMeta());
                    if (icon == null) {
                        icon = facade.getIcon(world, x, y, z, side);
                    }
                    if (icon != null) {
                        return icon;
                    }
                }
            }
        }
        return getIcon(side, world.getBlockMetadata(x, y, z));
    }

    private List<double[]> boxes(IBlockAccess world, int x, int y, int z) {
        int meta = world == null ? 0 : world.getBlockMetadata(x, y, z);
        return CableWires.withPlan(BlockRedstoneEmitter.fractionBoxes(), this, meta, world, x, y, z);
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        double minX = 1.0D;
        double minY = 1.0D;
        double minZ = 1.0D;
        double maxX = 0.0D;
        double maxY = 0.0D;
        double maxZ = 0.0D;
        for (double[] box : boxes(world, x, y, z)) {
            minX = Math.min(minX, box[0]);
            minY = Math.min(minY, box[1]);
            minZ = Math.min(minZ, box[2]);
            maxX = Math.max(maxX, box[3]);
            maxY = Math.max(maxY, box[4]);
            maxZ = Math.max(maxZ, box[5]);
        }
        setBlockBounds((float) minX, (float) minY, (float) minZ, (float) maxX, (float) maxY, (float) maxZ);
    }

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(3.0F / 16.0F, 3.0F / 16.0F, 3.0F / 16.0F, 13.0F / 16.0F, 13.0F / 16.0F, 13.0F / 16.0F);
    }

    @Override
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, java.util.List list,
        Entity collider) {
        if (list == null) {
            return;
        }
        for (double[] box : BlockRedstoneEmitter.fractionBoxes()) {
            AxisAlignedBB worldBox = CableBoxes.worldBox(box, x, y, z);
            if (mask == null || mask.intersectsWith(worldBox)) {
                list.add(worldBox);
            }
        }
        CableWires.addWireBoxes(list, mask, this, world == null ? 0 : world.getBlockMetadata(x, y, z), world, x, y, z);
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return null;
    }

    @Override
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        return CableBoxes.union(boxes(world, x, y, z), x, y, z);
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        if (world != null && !world.isRemote) {
            JobAccelerators.topologyChanged();
            NetworkCache.invalidate(world);
        }
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, net.minecraft.entity.EntityLivingBase placer,
        ItemStack stack) {
        super.onBlockPlacedBy(world, x, y, z, placer, stack);
        if (world != null && !world.isRemote) {
            JobAccelerators.topologyChanged();
            NetworkCache.invalidate(world);
        }
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbour) {
        if (world == null) {
            return;
        }
        if (world.isRemote) {
            world.markBlockRangeForRenderUpdate(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1);
        } else {
            NetworkCache.neighborChanged(world, x, y, z, neighbour);
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int metadata) {
        super.breakBlock(world, x, y, z, block, metadata);
        if (world != null && !world.isRemote) {
            JobAccelerators.topologyChanged();
            NetworkCache.invalidate(world);
        }
    }

    /** No window: the accelerator has no settings. Redstone does not change anything. */
    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        return false;
    }

    @Override
    public int damageDropped(int metadata) {
        return 0;
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
        ArrayList<ItemStack> drops = new ArrayList<ItemStack>();
        TileEntity tile = world == null ? null : world.getTileEntity(x, y, z);
        drops.add(BlockSettings.stackFor(this, tile));
        if (tile instanceof FacadeHost && ((FacadeHost) tile).hasFacade()) {
            FacadeHost host = (FacadeHost) tile;
            Block facade = host.facadeBlock();
            if (facade != null) {
                drops.add(FacadeItem.of(facade, host.facadeMeta()));
            }
        }
        return drops;
    }

    @Override
    public ItemStack getPickBlock(MovingObjectPosition target, World world, int x, int y, int z, EntityPlayer player) {
        return BlockSettings.stackFor(this, world == null ? null : world.getTileEntity(x, y, z));
    }
}
