/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Stellar Distributor block, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX)
 * StellarDistributorBlock.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.distributor;

import java.util.ArrayList;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.settings.SettingsBlockContainer;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/** One tier of the Stellar Distributor. Metadata bit 0 marks the working (active) state. */
public class BlockStellarDistributor extends SettingsBlockContainer {

    public static final int META_ACTIVE = 1;

    private final SccTier tier;
    private IIcon sideIcon;
    private IIcon sideActiveIcon;
    private IIcon topIcon;
    private IIcon topActiveIcon;
    private IIcon bottomIcon;
    private IIcon coreIcon;
    private IIcon coreActiveIcon;

    public BlockStellarDistributor(SccTier tier) {
        super(Material.iron);
        this.tier = tier == null ? SccTier.BASIC : tier;
        setHardness(2.0F);
        setResistance(10.0F);
        setStepSound(Block.soundTypeMetal);
        setLightOpacity(0);
        setBlockName(blockName(this.tier));
        setBlockTextureName(DistributorMod.MODID + ":stellar_distributor_" + this.tier.id());
    }

    public static String blockName(SccTier tier) {
        if (tier == null || tier == SccTier.BASIC) {
            return "stellar_distributor";
        }
        return "stellar_distributor_" + tier.id();
    }

    public SccTier tier() {
        return tier;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntityStellarDistributor(tier);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        String base = DistributorMod.MODID + ":stellar_distributor_" + tier.id();
        sideIcon = register.registerIcon(base);
        sideActiveIcon = register.registerIcon(base + "_active");
        topIcon = register.registerIcon(base + "_top");
        topActiveIcon = register.registerIcon(base + "_top_active");
        bottomIcon = register.registerIcon(base + "_bottom");
        coreIcon = register.registerIcon(base + "_core");
        coreActiveIcon = register.registerIcon(base + "_core_active");
        blockIcon = sideIcon;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int metadata) {
        boolean active = (metadata & META_ACTIVE) != 0;
        if (side == 0) {
            return bottomIcon != null ? bottomIcon : blockIcon;
        }
        if (side == 1) {
            IIcon icon = active ? topActiveIcon : topIcon;
            return icon != null ? icon : blockIcon;
        }
        IIcon icon = active ? sideActiveIcon : sideIcon;
        return icon != null ? icon : blockIcon;
    }

    @SideOnly(Side.CLIENT)
    public IIcon iconSide(boolean active) {
        IIcon icon = active ? sideActiveIcon : sideIcon;
        return icon != null ? icon : blockIcon;
    }

    @SideOnly(Side.CLIENT)
    public IIcon iconTop(boolean active) {
        IIcon icon = active ? topActiveIcon : topIcon;
        return icon != null ? icon : blockIcon;
    }

    @SideOnly(Side.CLIENT)
    public IIcon iconBottom() {
        return bottomIcon != null ? bottomIcon : blockIcon;
    }

    @SideOnly(Side.CLIENT)
    public IIcon iconCore(boolean active) {
        IIcon icon = active ? coreActiveIcon : coreIcon;
        return icon != null ? icon : iconSide(active);
    }

    @Override
    public int getRenderType() {
        return DistributorRendererIds.RENDER;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public int getLightValue() {
        return 3;
    }

    @Override
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        return (world.getBlockMetadata(x, y, z) & META_ACTIVE) != 0 ? 7 : 3;
    }

    @Override
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        return AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + 21.0D / 16.0D, z + 1.0D);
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
        if (!(world.getTileEntity(x, y, z) instanceof TileEntityStellarDistributor)) {
            return false;
        }
        player.openGui(DistributorMod.instance, DistributorMod.GUI_STELLAR_DISTRIBUTOR, world, x, y, z);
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
        if (world == null || world.isRemote) {
            return;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityStellarDistributor) {
            ((TileEntityStellarDistributor) tile).wake();
        }
        NetworkCache.invalidate(world);
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int metadata) {
        if (world != null && !world.isRemote) {
            TileEntity tile = world.getTileEntity(x, y, z);
            if (tile instanceof TileEntityStellarDistributor) {
                ((TileEntityStellarDistributor) tile).dropModules(world, x, y, z);
            }
        }
        super.breakBlock(world, x, y, z, block, metadata);
        if (world != null && !world.isRemote) {
            NetworkCache.invalidate(world);
        }
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
        ArrayList<ItemStack> drops = new ArrayList<ItemStack>();
        net.minecraft.item.Item item = DistributorBlocks.item(tier);
        if (item != null) {
            ItemStack stack = new ItemStack(item, 1, 0);
            io.github.miguelsilvaporto.sccport.settings.BlockSettings
                .attach(world == null ? null : world.getTileEntity(x, y, z), stack);
            drops.add(stack);
        }
        return drops;
    }

    @Override
    public int damageDropped(int metadata) {
        return 0;
    }

    /** Check used by the scanner: every block of this mod belongs to the network and is skipped. */
    public static boolean isOwnBlock(Block block) {
        if (block == null) {
            return false;
        }
        return block instanceof BlockStellarDistributor || block.getClass()
            .getName()
            .startsWith("io.github.miguelsilvaporto.sccport.");
    }

}
